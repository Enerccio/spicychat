package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.bodies.CharacterStages;
import com.github.enerccio.joi.domain.bodies.TestCharacter;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.persona.MoodFace;
import com.github.enerccio.joi.domain.service.*;
import com.github.enerccio.joi.tts.model.Actor;
import com.github.enerccio.joi.tts.model.TtsModel;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.*;
import com.github.enerccio.spicychat.ui.chat.ChatView;
import com.github.enerccio.spicychat.ui.video.VideoStage;
import com.github.enerccio.spicychat.video.VideoChats;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** The open video chats as the stage of the core, with a speech server of the test. */
class VideoChatsTest extends PlatformTestBase {

    @Autowired
    private PictureService pictures;
    @Autowired
    private VideoChats videoChats;
    @Autowired
    private CharacterStages stages;
    @Autowired
    private PersonaCardService cards;
    @Autowired
    private UserProfileService profiles;
    @Autowired
    private PrivateChatService privateChats;
    @Autowired
    private JoiService joiService;
    @Autowired
    private ChatService chatService;
    @Autowired
    private ModelService modelService;
    @Autowired
    private BodyService bodyService;
    @Autowired
    private AnimationPackService packService;
    @Autowired
    private TtsService ttsService;

    private HttpServer speech;
    private final List<String> spoken = new CopyOnWriteArrayList<>();
    private PersonaCard mira;
    private PrivateChat chat;

    /** Writes down what it is told. */
    private static final class Seen implements VideoChats.Screen {
        final List<String> told = new CopyOnWriteArrayList<>();

        @Override
        public void animate(String animation) {
            told.add("animate");
        }

        @Override
        public void express(String expression, Double weight, Double seconds) {
            told.add("express " + expression);
        }

        @Override
        public void bodyChanged() {
            told.add("body");
        }

        @Override
        public void face(MoodFace face) {
            told.add("face");
        }

        @Override
        public void stance(String animation) {
            told.add("stance");
        }

        @Override
        public void voice(byte[] audio) {
            told.add("voice " + audio.length);
        }

        @Override
        public void spoken() {
            told.add("spoken");
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        // a speech server on this machine is an administrator's to use
        loginAdmin();
        PersonaCard card = cards.create("Mira", null);
        long ai = createAI().getId();
        joiService.update(card.getJoi(), joi -> joi.setChatModel(ai));
        mira = cards.findForUser(card.getUuid());
        chat = privateChats.open(mira, profiles.preferred());
    }

    @AfterEach
    void tearDown() {
        if (speech != null) {
            speech.stop(0);
        }
    }

    private Joi joi() throws Exception {
        return joiService.find(mira.getJoi().getId());
    }

    private void giveBody() throws Exception {
        TestCharacter.embody(joi(), modelService, bodyService, packService);
    }

    @Test
    void herPictureIsTakenFromHerModel() throws Exception {
        assertThat(pictures.fromBody(joi())).as("no body").isNull();
        giveBody();
        assertThat(pictures.fromBody(joi())).as("no snapshots yet").isNull();
        ByteArrayOutputStream jpg = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(6, 8, BufferedImage.TYPE_INT_RGB), "jpg", jpg);
        modelService.storeSnapshots(modelService.findAllByName().getFirst(), Map.of("full-front", jpg.toByteArray()));

        String picture = pictures.fromBody(cards.findForUser(mira.getUuid()).getJoi());
        assertThat(picture).isNotNull();
        assertThat(ImageIO.read(pictures.file(picture)).getHeight()).isEqualTo(8);
    }

    private void giveVoice() throws Exception {
        speech = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        speech.createContext("/", exchange -> {
            String asked = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            boolean tts = "/tts".equals(exchange.getRequestURI().getPath());
            if (tts) {
                spoken.add(asked);
            }
            byte[] answer = tts ? new byte[100] : "{\"loaded\": true, \"model_loaded\": true, \"type\": \"turbo\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", tts ? "audio/wav" : "application/json");
            exchange.sendResponseHeaders(200, answer.length);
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

    private ChatService.Result say(PrivateChat to, String text) throws Exception {
        return videoChats.chat(joi(), new TurnInput(text, null, false, false).in(to.getConversation())).get(20, TimeUnit.SECONDS);
    }

    @Test
    void sheIsHeardInPiecesWhereHerVideoIsOpen() throws Exception {
        giveVoice();
        String reply = "The storm was long and loud, and it went on for the whole of the night until the morning came. "
                + "After it the sea was flat as a plate, and I walked down to the boats to see what was left of them.";
        llm.enqueue(MockLLMResponse.text(reply), MockLLMResponse.text(reply), MockLLMResponse.text(reply));
        say(chat, "Hello");
        assertThat(spoken).as("nobody watches").isEmpty();

        Seen seen = new Seen();
        Registration open = videoChats.open(joi(), chat.getConversation(), seen);
        say(chat, "And then?");
        assertThat(spoken).hasSizeGreaterThan(1);
        assertThat(seen.told.stream().filter("voice 100"::equals)).hasSize(spoken.size());
        assertThat(seen.told).endsWith("spoken");

        open.unregister();
        spoken.clear();
        say(chat, "Bye");
        assertThat(spoken).isEmpty();
    }

    @Test
    void whatWasCutOffIsNotHeard() throws Exception {
        giveVoice();
        Seen seen = new Seen();
        videoChats.open(joi(), chat.getConversation(), seen);
        llm.enqueue(MockLLMResponse.text("Hi."), MockLLMResponse.text("Hi again."));
        // cut off when the first piece is asked for
        speech.removeContext("/");
        speech.createContext("/", exchange -> {
            if ("/tts".equals(exchange.getRequestURI().getPath())) {
                spoken.add("asked");
                videoChats.hush(chat.getConversation());
            }
            byte[] answer = "/tts".equals(exchange.getRequestURI().getPath()) ? new byte[7] : "{\"loaded\": true}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", answer.length == 7 ? "audio/wav" : "application/json");
            exchange.sendResponseHeaders(200, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        ChatService.Result result = say(chat, "Hello");
        assertThat(spoken).containsExactly("asked");
        assertThat(seen.told).doesNotContain("voice 7", "spoken");
        assertThat(result.message().getResponse()).as("what she wrote stays").contains("Hi.");
        spoken.clear();
        // the next one is heard: it is cut off only by what comes after it
        speech.removeContext("/");
        speech.createContext("/", exchange -> {
            boolean tts = "/tts".equals(exchange.getRequestURI().getPath());
            byte[] answer = tts ? new byte[7] : "{\"loaded\": true}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", tts ? "audio/wav" : "application/json");
            exchange.sendResponseHeaders(200, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        say(chat, "Again");
        assertThat(seen.told).contains("voice 7").endsWith("spoken");
    }

    @Test
    void aGestureIsSeenOnlyInTheChatSheMakesItIn() throws Exception {
        giveBody();
        Seen here = new Seen();
        Seen other = new Seen();
        UserProfile anna = new UserProfile();
        anna.setName("Anna");
        anna.setAge(30);
        PrivateChat hers = privateChats.open(mira, profiles.save(anna));
        videoChats.open(joi(), chat.getConversation(), here);
        videoChats.open(joi(), hers.getConversation(), other);
        llm.enqueue(MockLLMResponse.text("").andToolCall("set_expression", "{\"expression\": \"happy\"}").andToolCall("play_animation", "{\"animation\": \"Wave\"}"),
                MockLLMResponse.text("Hello!"));
        say(chat, "Hello");
        assertThat(here.told).contains("express happy", "animate");
        assertThat(other.told).doesNotContain("express happy", "animate");
        // her body is one in all of her chats
        stages.bodyChanged(joi(), null);
        assertThat(here.told).contains("body");
        assertThat(other.told).contains("body");
    }

    @Test
    void sheMovesOnlyWhileSheIsSeen() throws Exception {
        giveBody();
        for (int i = 0; i < 3; i++) {
            llm.enqueue(MockLLMResponse.text("Yes."));
        }
        say(chat, "Hello");
        Registration open = videoChats.open(joi(), chat.getConversation(), new Seen());
        say(chat, "And now?");
        open.unregister();
        say(chat, "And again?");
        String[] moves = {"play_animation", "set_stance", "end_stance", "set_expression"};
        for (int request : new int[]{0, 2}) {
            var written = llm.getCompletionRequests().get(request);
            assertThat(written.getBody().get("tools").toString()).doesNotContain(moves).contains("set_outfit", "set_mood");
            assertThat(written.getPromptText()).doesNotContain(moves).doesNotContain("sees you while you talk", "Expressions your face can show", "and your stance")
                    .contains("shown only by your words", "[Your body now:");
        }
        assertThat(llm.getCompletionRequests().get(0).getBody().get("tools")).as("the same as before the video").isEqualTo(llm.getCompletionRequests().get(2).getBody().get("tools"));
        var seen = llm.getCompletionRequests().get(1);
        assertThat(seen.getBody().get("tools").toString()).contains(moves);
        assertThat(seen.getPromptText()).contains("sees you while you talk", "Expressions your face can show", "Use play_animation").doesNotContain("shown only by your words");
    }

    @Test
    void theChatOffersTheVideoToAPersonaWithABody() throws Exception {
        ChatView view = new ChatView(mira, chat, _ -> {
        });
        view.load();
        assertThat(view.getVideoButton().isVisible()).isFalse();
        giveBody();
        view.load();
        assertThat(view.getVideoButton().isVisible()).isTrue();
        assertThat(VideoStage.shows(joi(), bodyService, modelService)).isTrue();
        assertThat(view.toggleVideoForTest()).isNotNull();
        assertThat(view.toggleVideoForTest()).isNull();
    }
}
