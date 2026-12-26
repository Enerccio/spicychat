package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMRequest;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.chat.ProfilePhotoTools;
import com.github.enerccio.spicychat.domain.model.GroupChat;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.ProfilePhoto;
import com.github.enerccio.spicychat.domain.model.SpeakerChoice;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PictureService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.ui.dialogs.ProfileDialog;
import com.vaadin.flow.component.UI;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** The photos of a profile: kept with it, listed to a persona who can see, and shown to her when she asks. */
class ProfilePhotosTest extends PlatformTestBase {

    @Autowired
    private PersonaCardService cards;
    @Autowired
    private UserProfileService profiles;
    @Autowired
    private PictureService pictures;
    @Autowired
    private PrivateChatService chats;
    @Autowired
    private GroupChatService groupChats;
    @Autowired
    private GroupTalk talk;
    @Autowired
    private JoiService joiService;
    @Autowired
    private ChatService chatService;
    @Autowired
    private AIService aiService;

    private AI ai;
    private PersonaCard mira;
    private UserProfile alex;
    /** Vaadin holds the current one weakly. */
    private UI ui;

    @BeforeEach
    void setUp() throws Exception {
        login();
        ai = createAI();
        mira = persona("Mira");
        alex = new UserProfile();
        alex.setName("Alex");
        alex = profiles.save(alex);
    }

    private PersonaCard persona(String name) throws Exception {
        PersonaCard card = cards.create(name, null);
        joiService.update(card.getJoi(), joi -> joi.setChatModel(ai.getId()));
        return cards.findForUser(card.getUuid());
    }

    private void seeing(boolean sees) throws Exception {
        ai = aiService.find(ai.getId());
        ai.setMultimodal(sees);
        ai = aiService.save(ai);
    }

    private String photo() throws Exception {
        File file = pictures.newUploadFile();
        ImageIO.write(new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB), "png", file);
        return pictures.store(file);
    }

    private void photos(String... descriptions) throws Exception {
        List<ProfilePhoto> photos = new java.util.ArrayList<>();
        for (String description : descriptions) {
            photos.add(new ProfilePhoto(photo(), description));
        }
        alex.setPhotos(photos);
        alex = profiles.save(alex);
        pictures.link(alex, List.of(), photos.stream().map(ProfilePhoto::getPicture).toList());
    }

    private void say(String text, MockLLMResponse... answers) throws Exception {
        PrivateChat chat = chats.open(mira, alex);
        llm.enqueue(answers);
        chatService.chat(mira.getJoi(), new TurnInput(text, null, false, false).in(chat.getConversation()), null).get(30, TimeUnit.SECONDS);
    }

    private MockLLMRequest request(int index) {
        return llm.getCompletionRequests().get(index);
    }

    private static MockLLMResponse view(String number) {
        return MockLLMResponse.toolCall(ProfilePhotoTools.VIEW, "{\"number\":" + number + "}");
    }

    private static int images(MockLLMRequest request) {
        return request.getRawBody().split("\"type\":\"image_url\"", -1).length - 1;
    }

    @Test
    void sheListsThePhotosAndLooksAtOne() throws Exception {
        seeing(true);
        photos("Me at the beach", null);
        say("Hi", MockLLMResponse.toolCall(ProfilePhotoTools.LIST, "{}"), view("1"), MockLLMResponse.text("Nice beach."), MockLLMResponse.text("Yes."));
        assertThat(request(1).getPromptText()).contains("The photos in the profile of Alex:", "1. Me at the beach", "2. (nothing is written about it)");
        assertThat(images(request(1))).isZero();
        assertThat(request(2).getPromptText()).contains("Photo 1, Me at the beach");
        assertThat(images(request(2))).isEqualTo(1);
        say("You saw it?");
        assertThat(images(request(3))).as("the photo is shown in the turn that asked for it").isZero();
    }

    @Test
    void aWrongNumberAndAnEmptyProfileAreAnswered() throws Exception {
        seeing(true);
        say("Hi", MockLLMResponse.toolCall(ProfilePhotoTools.LIST, "{}"), MockLLMResponse.text("None."));
        assertThat(request(1).getPromptText()).contains("Alex has no photos in the profile.");
        photos("Me at the beach");
        say("Now?", view("2"), MockLLMResponse.text("Hm."));
        assertThat(request(3).getPromptText()).contains("they go from 1 to 1");
        assertThat(images(request(3))).isZero();
        // the functions stand at the start of the prompt: the same with and without photos
        assertThat(request(2).getBody().get("tools")).isEqualTo(request(0).getBody().get("tools"));
    }

    @Test
    void aModelThatDoesNotSeeIsNotOfferedThem() throws Exception {
        seeing(false);
        photos("Me at the beach");
        say("Hi", MockLLMResponse.text("Hello."));
        assertThat(request(0).getRawBody()).doesNotContain(ProfilePhotoTools.LIST, ProfilePhotoTools.VIEW);
    }

    @Test
    void inAGroupChatTheyAreThoseOfItsProfile() throws Exception {
        seeing(true);
        photos("Me at the beach");
        GroupChat made = new GroupChat();
        made.setName("The table");
        made.setProfile(alex);
        made.setChoice(SpeakerChoice.RULES);
        made.setMostLines(1);
        GroupChat chat = groupChats.create(made, List.of(mira, persona("Bram")));
        llm.enqueue(view("1"), MockLLMResponse.text("Nice beach."));
        talk.say(chat, "Mira, look at my photo", List.of(), List.of());
        long until = System.currentTimeMillis() + 20_000;
        while (talk.busy(chat) && System.currentTimeMillis() < until) {
            Thread.sleep(10);
        }
        assertThat(images(request(1))).isEqualTo(1);
    }

    @Test
    void theDialogKeepsThePhotosAndDeletesTheRemovedOnes() throws Exception {
        photos("Me at the beach");
        String first = alex.getPhotos().getFirst().getPicture();
        ProfileDialog dialog = new ProfileDialog(alex, () -> {
        });
        String second = photo();
        ui = new UI();
        UI.setCurrent(ui);
        try {
            dialog.create();
            dialog.getPhotosField().addForTest(second, " On a boat ");
            dialog.saveForTest();
        } finally {
            UI.setCurrent(null);
        }
        alex = profiles.findForUser(alex.getUuid());
        assertThat(alex.getPhotos()).extracting(ProfilePhoto::getDescription).containsExactly("Me at the beach", "On a boat");

        alex.setPhotos(List.of(alex.getPhotos().getLast()));
        pictures.link(profiles.save(alex), List.of(first, second), List.of(second));
        assertThat(pictures.file(first)).isNull();
        assertThat(pictures.file(second)).isFile();
    }
}
