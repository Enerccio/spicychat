package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.bodies.TestCharacter;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.*;
import com.github.enerccio.joi.domain.service.impl.BodyCameraImpl;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.api.Entries;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.chat.PhotoTools;
import com.github.enerccio.spicychat.chat.PrivateTalk;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** Photos a persona sends of herself, with a script in place of the browser that draws them. */
class PhotosTest extends PlatformTestBase {

    @TempDir
    private Path folder;
    @Autowired
    private BodyCameraImpl camera;
    @Autowired
    private PersonaCardService cards;
    @Autowired
    private UserProfileService profiles;
    @Autowired
    private PrivateChatService chats;
    @Autowired
    private PrivateTalk privateTalk;
    @Autowired
    private GroupChatService groupChats;
    @Autowired
    private GroupTalk talk;
    @Autowired
    private JoiService joiService;
    @Autowired
    private ModelService modelService;
    @Autowired
    private BodyService bodyService;
    @Autowired
    private AnimationPackService packService;
    @Autowired
    private ChatMessageService messages;
    @Autowired
    private JoiWorkspaceService workspaces;
    @Autowired
    private Entries entries;

    private AI ai;
    private PersonaCard mira;
    private PrivateChat chat;

    @BeforeEach
    void setUp() throws Exception {
        login();
        ai = createAI();
        mira = persona("Mira");
        chat = chats.open(mira, profiles.preferred());
        Files.writeString(folder.resolve("photo.html"), "the page");
        ImageIO.write(new BufferedImage(6, 8, BufferedImage.TYPE_INT_RGB), "jpg", folder.resolve("a.jpg").toFile());
        browser("curl -s --data-binary @a.jpg \"${root}photo\"\nsleep 30\n");
        camera.setPage(folder.toString());
    }

    @AfterEach
    void tearDown() {
        camera.setPage(null);
        camera.setBrowser(null);
    }

    private void browser(String script) throws Exception {
        File browser = folder.resolve("browser").toFile();
        Files.writeString(browser.toPath(), "#!/bin/sh\nfor url; do :; done\nroot=\"${url%photo.html}\"\ncd '" + folder + "'\n" + script);
        assertThat(browser.setExecutable(true)).isTrue();
        camera.setBrowser(browser.getPath());
    }

    private PersonaCard persona(String name) throws Exception {
        PersonaCard card = cards.create(name, null);
        joiService.update(card.getJoi(), joi -> joi.setChatModel(ai.getId()));
        return cards.findForUser(card.getUuid());
    }

    private Joi joi() throws Exception {
        return joiService.find(mira.getJoi().getId());
    }

    private void embody() throws Exception {
        TestCharacter.embody(joi(), modelService, bodyService, packService);
    }

    private ChatMessage say(String text, MockLLMResponse... answers) throws Exception {
        llm.enqueue(answers);
        CompletableFuture<String> over = new CompletableFuture<>();
        privateTalk.say(chat, text, List.of(), List.of(), (_, why) -> over.complete(String.valueOf(why)));
        assertThat(over.get(30, TimeUnit.SECONDS)).isEqualTo("null");
        return messages.findLatest(mira.getJoi(), chat.getConversation(), 1).getLast();
    }

    private String body() {
        return llm.getCompletionRequests().getLast().getRawBody();
    }

    @Test
    void aPhotoStandsUnderHerMessageAndGoesWithIt() throws Exception {
        say("Hi", MockLLMResponse.text("Hello."));
        assertThat(body()).as("she has no body").doesNotContain("send_photo");
        embody();
        ChatMessage first = messages.findLatest(mira.getJoi(), chat.getConversation(), 1).getLast();
        ChatMessage sent = say("Show me!", MockLLMResponse.text("Here I am.").andToolCall("send_photo",
                "{\"description\":\"Me, waving\",\"shows\":\"half\",\"pose\":\"wave\",\"expression\":\"Happy\"}"));
        assertThat(body()).contains("send_photo", "Wave", "happy");
        assertThat(llm.getCompletionRequests()).as("her words were said: no other round").hasSize(2);
        assertThat(sent.madeFilePaths()).singleElement().asString().startsWith("/photos/photo-").endsWith(".jpg");
        assertThat(PhotoTools.descriptions(sent)).containsExactly("Me, waving");
        assertThat(entries.of(chat, sent).getLast().files()).singleElement().satisfies(file -> assertThat(file.image()).isTrue());

        say("Nice", MockLLMResponse.text("Thanks."));
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).as("she knows what she sent").contains("The photo is sent: " + sent.madeFilePaths().getFirst());
        var files = workspaces.open(joi(), PrivateChatService.memoryScope(chat.getProfile()), JoiWorkspaceService.Access.ALL);
        assertThat(files.stat(files.parse(sent.madeFilePaths().getFirst()))).isNotNull();
        chats.rollBackTo(first);
        assertThat(files.stat(files.parse(sent.madeFilePaths().getFirst()))).as("taken back").isNull();
    }

    @Test
    void sheIsToldThatThePhotoIsOfHerself() throws Exception {
        ai.setMultimodal(true);
        aiService.save(ai);
        embody();
        say("Show me!", MockLLMResponse.toolCall("send_photo", "{\"description\":\"Me\",\"shows\":\"face\"}"), MockLLMResponse.text("That's me."));
        assertThat(body()).contains("This is not from " + chat.getProfile().getName() + ". This is the photo you, Mira, just took of yourself", "image_url").doesNotContain("you asked to look at");
        say("More!", MockLLMResponse.toolCall("send_photo", "{\"description\":\"Me\",\"shows\":\"face\"}").andToolCall("send_photo", "{\"description\":\"Me\",\"shows\":\"full\"}"),
                MockLLMResponse.text("There."));
        assertThat(body()).contains("These are the photos you, Mira, just took of yourself", "They are sent already and stand under");
    }

    @Test
    void withoutACameraNothingIsPretended() throws Exception {
        embody();
        browser("echo broken; exit 1\n");
        ChatMessage said = say("Show me!", MockLLMResponse.toolCall("send_photo", "{\"description\":\"Me\",\"shows\":\"face\"}"), MockLLMResponse.text("It is broken."));
        assertThat(said.madeFilePaths()).isEmpty();
        assertThat(PhotoTools.descriptions(said)).isEmpty();
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("Your camera does not work now");
        say("Dance", MockLLMResponse.toolCall("send_photo", "{\"description\":\"Me\",\"shows\":\"face\",\"pose\":\"Tango\"}"), MockLLMResponse.text("I can't."));
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("You have no such pose. Yours: Wave");
        camera.setPage(null);
        say("And now?", MockLLMResponse.text("No."));
        assertThat(body()).doesNotContain("\"name\":\"send_photo\",\"description\"");
        mira = cards.findForUser(mira.getUuid());
        camera.setPage(folder.toString());
        mira.setMedium("letters");
        mira = cards.save(mira);
        say("Dear Mira", MockLLMResponse.text("Dear you."));
        assertThat(body()).as("no photos in a letter").doesNotContain("Takes a photo of you");
    }

    @Test
    void theOthersInAGroupChatAreToldWhatIsOnIt() throws Exception {
        embody();
        PersonaCard bram = persona("Bram");
        GroupChat made = new GroupChat();
        made.setName("The table");
        made.setProfile(chat.getProfile());
        made.setChoice(SpeakerChoice.RULES);
        made.setMostLines(1);
        GroupChat group = groupChats.create(made, List.of(mira, bram));
        round(group, "Mira, a photo?", MockLLMResponse.text("There.").andToolCall("send_photo", "{\"description\":\"Me at the lamp\",\"shows\":\"full\"}"));
        round(group, "Bram, and?", MockLLMResponse.text("Lovely."));
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("Mira: There. [sent a photo of herself: Me at the lamp]").doesNotContain("a file]");
    }

    private void round(GroupChat group, String text, MockLLMResponse... answers) throws Exception {
        llm.enqueue(answers);
        talk.say(group, text, List.of(), List.of());
        long until = System.currentTimeMillis() + 20_000;
        while (talk.busy(group)) {
            assertThat(System.currentTimeMillis()).isLessThan(until);
            Thread.sleep(10);
        }
    }
}
