package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.*;
import com.github.enerccio.joi.tts.model.Actor;
import com.github.enerccio.joi.tts.model.TtsModel;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.api.Entries;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.chat.PrivateTalk;
import com.github.enerccio.spicychat.chat.Requests;
import com.github.enerccio.spicychat.chat.VoiceTools;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.*;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** Voice messages of a persona, with a small server in place of the one that speaks. */
class VoiceMessagesTest extends PlatformTestBase {

    private static final String OFFERED = "Sends a voice message, spoken with your voice";

    @Autowired
    private ChatService chatService;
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
    private TtsService ttsService;
    @Autowired
    private ChatMessageService messages;
    @Autowired
    private JoiWorkspaceService workspaces;
    @Autowired
    private Entries entries;

    private final List<String> spoken = new CopyOnWriteArrayList<>();
    private volatile boolean broken;
    private HttpServer speech;
    private AI ai;
    private PersonaCard mira;
    private PrivateChat chat;

    @BeforeEach
    void setUp() throws Exception {
        // a speech server on this machine is an administrator's to use
        loginAdmin();
        ai = createAI();
        mira = persona("Mira");
        chat = chats.open(mira, profiles.preferred());
    }

    @AfterEach
    void tearDown() {
        if (speech != null) {
            speech.stop(0);
        }
    }

    private PersonaCard persona(String name) throws Exception {
        PersonaCard card = cards.create(name, null);
        joiService.update(card.getJoi(), joi -> joi.setChatModel(ai.getId()));
        return cards.findForUser(card.getUuid());
    }

    private Joi joi() throws Exception {
        return joiService.find(mira.getJoi().getId());
    }

    private void giveVoice() throws Exception {
        ByteArrayOutputStream wav = new ByteArrayOutputStream();
        AudioFormat format = new AudioFormat(24000, 16, 1, true, false);
        AudioSystem.write(new AudioInputStream(new ByteArrayInputStream(new byte[24000]), format, 12000), AudioFileFormat.Type.WAVE, wav);
        speech = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        speech.createContext("/", exchange -> {
            String asked = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            boolean tts = "/tts".equals(exchange.getRequestURI().getPath());
            if (tts) {
                spoken.add(asked);
            }
            byte[] answer = tts ? wav.toByteArray() : "{\"loaded\": true, \"model_loaded\": true, \"type\": \"turbo\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", tts ? "audio/wav" : "application/json");
            exchange.sendResponseHeaders(tts && broken ? 400 : 200, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        speech.start();
        TtsModel model = new TtsModel();
        model.setName("Fake");
        model.setBaseUrl("http://127.0.0.1:" + speech.getAddress().getPort());
        model.setLocal(true);
        ttsService.saveModel(model);
        Actor actor = new Actor();
        actor.setName("Voice");
        actor.setVoice("predefined:Henry.wav");
        ttsService.saveActor(actor);
        joiService.update(joi(), joi -> {
            joi.setTtsModel(model.getId());
            joi.setVoiceActor(actor.getId());
        });
    }

    private static MockLLMResponse voice(String text) {
        return MockLLMResponse.toolCall(VoiceTools.SEND_VOICE, arguments(text));
    }

    private static String arguments(String text) {
        JsonObject arguments = new JsonObject();
        arguments.addProperty("text", text);
        return arguments.toString();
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
    void whatSheWritesIsNotSpoken() throws Exception {
        giveVoice();
        ChatMessage written = say("Hello", MockLLMResponse.text("Hello Alex."));
        long end = System.currentTimeMillis() + 20_000;
        while (chatService.busy(joi(), chat.getConversation()) && System.currentTimeMillis() < end) {
            Thread.sleep(10);
        }
        assertThat(spoken).isEmpty();
        assertThat(messages.find(written.getId()).getClipResourceId()).isNull();
    }

    @Test
    void aVoiceMessageIsHerWholeAnswerAndGoesWithIt() throws Exception {
        ChatMessage first = say("Hi", MockLLMResponse.text("Hello."));
        assertThat(body()).as("she has no voice").doesNotContain(OFFERED);
        giveVoice();
        ChatMessage sent = say("Let me hear you", voice("Can you hear the *sea*? 🌊"));
        assertThat(body()).contains(OFFERED);
        assertThat(llm.getCompletionRequests()).as("nothing is said after it").hasSize(2);
        assertThat(spoken).singleElement().asString().contains("Can you hear the sea?").doesNotContain("🌊");
        assertThat(sent.getResponse()).isNullOrEmpty();
        assertThat(sent.madeFilePaths()).singleElement().asString().matches("/voice/voice-\\w{8}\\.(mp3|wav)");
        String path = sent.madeFilePaths().getFirst();
        assertThat(VoiceTools.of(sent)).containsOnlyKeys(path).containsValue("Can you hear the sea?");
        assertThat(Requests.silent(sent)).isFalse();
        assertThat(Requests.words(sent)).as("a notification says it").isEqualTo("🎤 Can you hear the sea?");
        assertThat(entries.of(chat, sent).getLast().files()).singleElement().satisfies(file -> {
            assertThat(file.voice()).isEqualTo("Can you hear the sea?");
            assertThat(file.image()).isFalse();
        });

        say("Nice", MockLLMResponse.text("Thanks."));
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).as("she knows what she sent").contains("The voice message is sent: " + path);
        var files = workspaces.open(joi(), PrivateChatService.memoryScope(chat.getProfile()), JoiWorkspaceService.Access.ALL);
        assertThat(files.stat(files.parse(path)).size()).isPositive();
        chats.rollBackTo(first);
        assertThat(files.stat(files.parse(path))).as("taken back").isNull();
    }

    @Test
    void whatSheWritesBesideItStaysUnlessItIsTheSame() throws Exception {
        giveVoice();
        assertThat(say("Hi", MockLLMResponse.text("Listen:").andToolCall(VoiceTools.SEND_VOICE, arguments("Hello there."))).getResponse()).isEqualTo("Listen:");
        ChatMessage twice = say("Hi", MockLLMResponse.text("*Hello* there! 😀").andToolCall(VoiceTools.SEND_VOICE, arguments("Hello there.")));
        assertThat(twice.getResponse()).isNullOrEmpty();
        assertThat(VoiceTools.of(twice)).hasSize(1);
    }

    @Test
    void aLongOneIsSpokenInPiecesAndOneFile() throws Exception {
        giveVoice();
        ChatMessage sent = say("Tell me", voice("The storm was long and loud, and it went on for the whole of the night. ".repeat(12)));
        assertThat(spoken).as("852 characters, at most 400 in a piece").hasSize(3);
        assertThat(sent.madeFilePaths()).hasSize(1);
        say("More", voice("a ".repeat(2000)), MockLLMResponse.text("Never mind."));
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("too long for a voice message");
    }

    @Test
    void whenItFailsSheWrites() throws Exception {
        giveVoice();
        broken = true;
        ChatMessage said = say("Let me hear you", voice("Hello"), MockLLMResponse.text("I can only write now."));
        assertThat(said.getResponse()).isEqualTo("I can only write now.");
        assertThat(said.madeFilePaths()).isEmpty();
        assertThat(VoiceTools.of(said)).isEmpty();
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("Your microphone does not work now");
        mira = cards.findForUser(mira.getUuid());
        mira.setMedium("letters");
        mira = cards.save(mira);
        say("Dear Mira", MockLLMResponse.text("Dear you."));
        assertThat(body()).as("no voice in a letter").doesNotContain(OFFERED);
    }

    @Test
    void theOthersInAGroupChatHearIt() throws Exception {
        giveVoice();
        PersonaCard bram = persona("Bram");
        GroupChat made = new GroupChat();
        made.setName("The table");
        made.setProfile(chat.getProfile());
        made.setChoice(SpeakerChoice.RULES);
        made.setMostLines(1);
        GroupChat group = groupChats.create(made, List.of(mira, bram));
        round(group, "Mira, say something", voice("The lamp is lit."));
        GroupLine line = groupChats.findLatest(group, 1).getLast();
        assertThat(line.getKind()).isEqualTo(GroupLineKind.PERSONA);
        assertThat(entries.of(line).files()).singleElement().satisfies(file -> assertThat(file.voice()).isEqualTo("The lamp is lit."));
        round(group, "Bram, and?", MockLLMResponse.text("Lovely."));
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("Mira: [in a voice message:] The lamp is lit.").doesNotContain("a file]");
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
