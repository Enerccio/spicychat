package com.github.enerccio.joi.api;

import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.joi.domain.chat.turn.TurnEvents;
import java.util.concurrent.CountDownLatch;
import com.github.enerccio.joi.api.ApiFixtures.Answer;
import com.github.enerccio.joi.domain.bodies.CharacterStages;
import com.github.enerccio.joi.domain.bodies.TestCharacter;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.service.*;
import com.github.enerccio.llm.commons.domain.security.model.ApiScope;
import com.github.enerccio.llm.commons.domain.security.service.ApiKeyService;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.domain.schedule.Timetable;
import com.github.enerccio.spicychat.api.ApiRecords;
import com.github.enerccio.spicychat.chat.Wakes;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.*;
import com.github.enerccio.spicychat.push.Apns;
import com.github.enerccio.spicychat.push.PushDevices;
import com.github.enerccio.spicychat.push.PushSettings;
import com.github.enerccio.spicychat.push.Pusher;
import com.github.enerccio.spicychat.ui.settings.PushFields;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.RecordComponent;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What the phone app calls, checked against the schemas, and the pushes it gets. In the package of the core's fixtures. */
class ChatsApiTest extends PlatformTestBase {

    @Autowired
    private com.github.enerccio.spicychat.domain.service.PictureService pictureService;
    @Autowired
    private JoiApi api;
    @Autowired
    private ApiKeyService apiKeyService;
    @Autowired
    private PersonaGroupService groups;
    @Autowired
    private PersonaCardService cards;
    @Autowired
    private UserProfileService profiles;
    @Autowired
    private PrivateChatService privateChats;
    @Autowired
    private GroupChatService groupChats;
    @Autowired
    private JoiService joiService;
    @Autowired
    private ChatService chatService;
    @Autowired
    private CharacterStages stages;
    @Autowired
    private ModelService modelService;
    @Autowired
    private BodyService bodyService;
    @Autowired
    private AnimationPackService packService;
    @Autowired
    private JoiAppSettingsService appSettings;
    @Autowired
    private InferenceServices inferenceServices;
    @Autowired
    private PushDevices pushDevices;
    @Autowired
    private Apns apns;
    @Autowired
    private Pusher pusher;

    private String token;
    private PersonaCard mira;
    private Live live;
    private HttpServer apple;

    @BeforeEach
    void setUp() throws Exception {
        loginAdmin();
        mira = persona("Mira");
        token = apiKeyService.issueDevice("Phone", "spicychat-ios").accessToken();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (live != null) {
            live.gone = true;
        }
        if (apple != null) {
            apple.stop(0);
        }
        apns.setServer(null);
        loginAdmin();
        appSettings.savePart(new PushSettings("", "", "", ""));
    }

    private PersonaCard persona(String name) throws Exception {
        PersonaCard card = cards.create(name, null);
        long ai = createAI().getId();
        joiService.update(card.getJoi(), joi -> joi.setChatModel(ai));
        return cards.findForUser(card.getUuid());
    }

    private Answer call(String method, String path, String body) throws IOException {
        return ApiFixtures.call(api, method, "/api/v1/" + path, "Bearer " + token, body);
    }

    /** The answer of a call that works, checked against its schema. */
    private JsonObject ok(String schema, String method, String path, String body) throws IOException {
        Answer answer = call(method, path, body);
        assertThat(answer.status).as(answer.body).isEqualTo(200);
        ApiFixtures.valid(schema, answer.body);
        return answer.json();
    }

    private String chat() throws IOException {
        return ok("Chat", "POST", "personas/" + mira.getUuid() + "/chat", null).get("id").getAsString();
    }

    private JsonArray entries(String chat) throws IOException {
        return ok("TalkPage", "GET", "chats/" + chat + "/entries", null).getAsJsonArray("entries");
    }

    private static void until(Callable<Boolean> condition) throws Exception {
        long end = System.currentTimeMillis() + 20_000;
        while (!condition.call()) {
            assertThat(System.currentTimeMillis()).as("it came in time").isLessThan(end);
            Thread.sleep(20);
        }
    }

    /** Nobody writes in the chat, and what a turn does after its reply is over too. */
    private boolean rests(String chat) throws IOException {
        return !ok("Chat", "GET", "chats/" + chat, null).get("busy").getAsBoolean() && chatService.running().isEmpty();
    }

    /** A stream the phone keeps open. */
    private final class Live implements ApiSink {
        final List<String[]> events = new CopyOnWriteArrayList<>();
        volatile boolean gone;
        volatile boolean over;
        volatile int status;

        Live(String path) {
            String authorization = "Bearer " + token;
            Thread.ofVirtual().start(() -> {
                try {
                    api.handle(new ApiCall("GET", "/api/v1/" + path, Map.of(), Map.of("authorization", authorization), new byte[0], "http://joi.test"), this);
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                } finally {
                    over = true;
                }
            });
        }

        @Override
        public void respond(int status, String contentType, byte[] body, Map<String, String> headers) {
            this.status = status;
        }

        @Override
        public void file(int status, String contentType, java.io.File file, Map<String, String> headers) {
        }

        @Override
        public EventStream events() {
            status = 200;
            return new EventStream() {
                @Override
                public void send(String event, String json) throws IOException {
                    if (gone) {
                        throw new IOException("gone");
                    }
                    events.add(new String[]{event, json});
                }

                @Override
                public void comment(String text) {
                }
            };
        }

        List<String> names() {
            return events.stream().map(event -> event[0]).toList();
        }

        JsonObject of(String name, String schema) {
            String json = events.stream().filter(event -> event[0].equals(name)).map(event -> event[1]).findFirst().orElseThrow();
            ApiFixtures.valid(schema, json);
            return JsonParser.parseString(json).getAsJsonObject();
        }
    }

    // --- the documents ---

    @Test
    void theRecordsAreWhatTheSchemasSay() throws Exception {
        for (Class<?> record : ApiRecords.class.getDeclaredClasses()) {
            try (InputStream in = getClass().getResourceAsStream("/joi-protocol/schemas/" + record.getSimpleName() + ".schema.json")) {
                assertThat(in).as(record.getSimpleName()).isNotNull();
                JsonObject schema = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                assertThat(schema.getAsJsonObject("properties").keySet()).as(record.getSimpleName())
                        .containsExactly(Arrays.stream(record.getRecordComponents()).map(RecordComponent::getName).toArray(String[]::new));
            }
        }
    }

    @Test
    void everyCallIsInTheDocument() throws Exception {
        String document;
        try (InputStream in = getClass().getResourceAsStream("/joi-protocol/openapi-spicychat.yaml")) {
            document = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        List<String> written = new ArrayList<>();
        String path = null;
        for (String line : document.lines().toList()) {
            if (line.startsWith("  /api/v1/")) {
                path = line.strip().replace("/api/v1/", "").replace(":", "").replaceAll("\\{\\w+}", "*");
            } else if (line.matches("    (get|put|post|delete):")) {
                written.add(line.strip().replace(":", "").toUpperCase() + " " + path);
            }
        }
        List<String> served = context.getBean(com.github.enerccio.spicychat.api.ChatsApi.class).endpoints().stream().map(call -> call.method() + " " + call.path()).toList();
        assertThat(written).containsExactlyInAnyOrderElementsOf(served);
    }

    @Autowired
    private org.springframework.context.ApplicationContext context;

    // --- the calls ---

    @Test
    void theFirstPageShowsGroupsPersonasAndChats() throws Exception {
        PersonaGroup outer = new PersonaGroup();
        outer.setName("Harbour");
        groups.save(outer);
        PersonaGroup inner = new PersonaGroup();
        inner.setName("Lighthouse");
        inner.setParent(outer);
        groups.save(inner);
        PersonaCard lena = cards.create("Lena", inner);
        lena.setSchedule(Timetable.parse("Daily 00:00-12:00 | Reading\nDaily 12:00-00:00 | Reading"));
        lena.setScheduled(true);
        cards.save(lena);
        JsonObject overview = ok("Overview", "GET", "overview", null);
        assertThat(overview.getAsJsonArray("groups")).extracting(group -> group.getAsJsonObject().get("name").getAsString()).containsExactly("Harbour", "Lighthouse");
        assertThat(overview.getAsJsonArray("groups").get(1).getAsJsonObject().get("parent").getAsString()).isEqualTo(outer.getUuid());
        assertThat(overview.getAsJsonArray("personas")).anySatisfy(persona -> {
            assertThat(persona.getAsJsonObject().get("id").getAsString()).isEqualTo(lena.getUuid());
            assertThat(persona.getAsJsonObject().get("group").getAsString()).isEqualTo(inner.getUuid());
            assertThat(persona.getAsJsonObject().get("now").getAsString()).isEqualTo("Reading");
        });
        assertThat(overview.getAsJsonArray("profiles")).isNotEmpty();
    }

    @Test
    void aPrivateChatIsLive() throws Exception {
        String chat = chat();
        assertThat(chat()).as("there is one").isEqualTo(chat);
        live = new Live("chats/" + chat + "/events");
        until(() -> live.names().contains("busy"));
        llm.enqueue(MockLLMResponse.text("The storm is over."), MockLLMResponse.text("Yes."));
        ok("Ok", "POST", "chats/" + chat + "/say", "{\"text\": \"Hello\"}");
        until(() -> live.names().contains("entries"));
        assertThat(live.of("typing", "Typing").getAsJsonObject("said").get("text").getAsString()).isEqualTo("Hello");
        live.of("text", "TalkText");
        JsonObject over = live.of("entries", "TalkEntries");
        assertThat(over.get("turn")).isEqualTo(live.of("typing", "Typing").get("turn"));
        assertThat(over.getAsJsonArray("entries")).extracting(entry -> entry.getAsJsonObject().get("kind").getAsString()).containsExactly("user", "persona");

        until(() -> rests(chat));
        String first = entries(chat).get(0).getAsJsonObject().get("exchange").getAsString();
        ok("Ok", "POST", "chats/" + chat + "/say", "{\"text\": \"Are you sure?\"}");
        until(() -> entries(chat).size() == 4 && rests(chat));
        JsonObject page = ok("TalkPage", "GET", "chats/" + chat + "/entries?limit=1", null);
        assertThat(page.get("more").getAsBoolean()).isTrue();
        String last = page.getAsJsonArray("entries").get(0).getAsJsonObject().get("exchange").getAsString();
        JsonObject older = ok("TalkPage", "GET", "chats/" + chat + "/entries?limit=1&before=" + last, null);
        assertThat(older.getAsJsonArray("entries").get(0).getAsJsonObject().get("exchange").getAsString()).isEqualTo(first);
        assertThat(older.get("more").getAsBoolean()).isFalse();

        assertThat(ok("TakenBack", "GET", "chats/" + chat + "/after/" + first, null).get("count").getAsInt()).isEqualTo(1);
        assertThat(call("POST", "chats/" + chat + "/regenerate", "{\"exchange\": \"" + first + "\"}").status).as("not the last one").isEqualTo(400);
        llm.enqueue(MockLLMResponse.text("Quite sure."));
        ok("Ok", "POST", "chats/" + chat + "/regenerate", "{\"exchange\": \"" + last + "\"}");
        until(() -> entries(chat).size() == 4 && "Quite sure.".equals(entries(chat).get(3).getAsJsonObject().get("text").getAsString()));
        until(() -> rests(chat));
        assertThat(ok("TakenBack", "POST", "chats/" + chat + "/undo", null).get("text").getAsString()).isEqualTo("Are you sure?");
        until(() -> live.names().contains("reload"));
        assertThat(entries(chat)).hasSize(2);
        assertThat(ok("TakenBack", "POST", "chats/" + chat + "/rollback", "{\"exchange\": \"" + first + "\"}").get("count").getAsInt()).isZero();
    }

    @Test
    void aPhoneThatComesBackIsToldWhatIsStillUnderWay() throws Exception {
        String chat = chat();
        CountDownLatch writes = new CountDownLatch(1);
        CountDownLatch speaks = new CountDownLatch(1);
        List<Registration> holds = List.of(chatService.addEventListener(TurnEvents.BEFORE_STORE, (_, chain) -> {
            writes.await(20, TimeUnit.SECONDS);
            chain.next();
        }), chatService.addEventListener(TurnEvents.AFTER_STORE, (_, chain) -> {
            speaks.await(20, TimeUnit.SECONDS);
            chain.next();
        }));
        try {
            llm.enqueue(MockLLMResponse.text("The storm is over."));
            ok("Ok", "POST", "chats/" + chat + "/say", "{\"text\": \"Hello\"}");
            until(() -> chatService.running().size() == 1 && ok("Chat", "GET", "chats/" + chat, null).get("busy").getAsBoolean());
            until(() -> llm.getCompletionRequests().size() == 1);
            // in the middle of the reply
            live = new Live("chats/" + chat + "/events");
            until(() -> live.names().contains("typing"));
            assertThat(live.of("busy", "Busy").get("busy").getAsBoolean()).isTrue();
            assertThat(live.of("typing", "Typing").getAsJsonObject("said").get("text").getAsString()).isEqualTo("Hello");
            Live first = live;
            writes.countDown();
            until(() -> first.names().contains("entries"));
            assertThat(live.of("entries", "TalkEntries").get("turn")).isEqualTo(live.of("typing", "Typing").get("turn"));
            live.gone = true;
            // the reply is there, and what comes after it (her voice) takes its time
            assertThat(chatService.running()).hasSize(1);
            assertThat(ok("Chat", "GET", "chats/" + chat, null).get("busy").getAsBoolean()).isFalse();
            live = new Live("chats/" + chat + "/events");
            until(() -> live.names().contains("busy"));
            assertThat(live.of("busy", "Busy").get("busy").getAsBoolean()).isFalse();
            speaks.countDown();
            until(() -> rests(chat));
            assertThat(live.names()).doesNotContain("typing", "entries");
        } finally {
            writes.countDown();
            speaks.countDown();
            holds.forEach(Registration::unregister);
        }
    }

    @Test
    void anotherPictureHasTheChatReadAnew() throws Exception {
        String chat = chat();
        live = new Live("chats/" + chat + "/events");
        until(() -> live.names().contains("busy"));
        PersonaCard card = cards.findForUser(ok("Chat", "GET", "chats/" + chat, null).get("persona").getAsString());
        pictureService.link(cards.create("Bram", null), null, "x");
        java.io.File file = pictureService.newUploadFile();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(6, 8, java.awt.image.BufferedImage.TYPE_INT_RGB), "jpg", file);
        String picture = pictureService.store(file);
        assertThat(live.names()).as("someone else").doesNotContain("reload");
        card.setPicture(picture);
        card = cards.save(card);
        pictureService.link(card, null, picture);
        until(() -> live.names().contains("reload"));
        assertThat(ok("Chat", "GET", "chats/" + chat, null).get("picture").getAsString()).isEqualTo(picture);
    }

    @Test
    void anActionIsDone() throws Exception {
        String chat = chat();
        PersonaCard card = cards.findForUser(ok("Chat", "GET", "chats/" + chat, null).get("persona").getAsString());
        card.setActions(List.of(new ChatAction("tip", "Tip", List.of(""), "You sent {{arg}} credits", "User {{user}} sent {{arg}} credits")));
        cards.save(card);
        JsonObject deed = ok("Chat", "GET", "chats/" + chat, null).getAsJsonArray("actions").get(0).getAsJsonObject();
        assertThat(deed.get("name").getAsString()).isEqualTo("Tip");
        assertThat(deed.get("argument").getAsBoolean()).isTrue();
        assertThat(call("POST", "chats/" + chat + "/act", "{\"action\": \"tip\"}").status).isEqualTo(400);
        live = new Live("chats/" + chat + "/events");
        until(() -> live.names().contains("busy"));
        llm.enqueue(MockLLMResponse.text("Oh!"));
        ok("Ok", "POST", "chats/" + chat + "/act", "{\"action\": \"tip\", \"argument\": \"50\"}");
        until(() -> entries(chat).size() == 2 && rests(chat));
        assertThat(live.of("typing", "Typing").getAsJsonObject("said").get("kind").getAsString()).isEqualTo("action");
        assertThat(entries(chat).get(0).getAsJsonObject().get("kind").getAsString()).isEqualTo("action");
        assertThat(entries(chat).get(0).getAsJsonObject().get("text").getAsString()).isEqualTo("You sent 50 credits");
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("sent 50 credits").doesNotContain("You sent");
        assertThat(ok("TakenBack", "POST", "chats/" + chat + "/undo", null).get("text").isJsonNull()).isTrue();

        card = cards.findForUser(card.getUuid());
        card.setActions(List.of(new ChatAction("gift", "Gift", List.of("Amount", "Message"), "You sent {{arg1}}: {{arg2}}", "{{user}} sent {{arg1}}: {{arg2}}")));
        cards.save(card);
        assertThat(ok("Chat", "GET", "chats/" + chat, null).getAsJsonArray("actions").get(0).getAsJsonObject().getAsJsonArray("arguments")).extracting(JsonElement::getAsString).containsExactly("Amount", "Message");
        assertThat(call("POST", "chats/" + chat + "/act", "{\"action\": \"gift\", \"argument\": \"5\"}").status).as("an app that knows only one").isEqualTo(400);
        llm.enqueue(MockLLMResponse.text("For me?"));
        ok("Ok", "POST", "chats/" + chat + "/act", "{\"action\": \"gift\", \"arguments\": [\"5\", \"For you\"]}");
        until(() -> entries(chat).size() == 2 && rests(chat));
        assertThat(entries(chat).get(0).getAsJsonObject().get("text").getAsString()).isEqualTo("You sent 5: For you");
    }

    @Test
    void aRequestIsAnswered() throws Exception {
        String chat = chat();
        PersonaCard card = cards.findForUser(ok("Chat", "GET", "chats/" + chat, null).get("persona").getAsString());
        card.setRequests(List.of(new PersonaRequest("dance", "Dance", PersonaRequest.Answer.YES_NO, List.of("Where"), "Dance with me {{arg}}?")));
        cards.save(card);
        live = new Live("chats/" + chat + "/events");
        until(() -> live.names().contains("busy"));
        llm.enqueue(MockLLMResponse.toolCall("ask_user_dance", "{\"where\": \"in the rain\"}"), MockLLMResponse.text("Come."));
        ok("Ok", "POST", "chats/" + chat + "/say", "{\"text\": \"Hello\"}");
        until(() -> entries(chat).size() == 2 && rests(chat));
        JsonObject asks = entries(chat).get(1).getAsJsonObject();
        assertThat(asks.get("kind").getAsString()).isEqualTo("persona");
        assertThat(asks.getAsJsonObject("request").get("text").getAsString()).isEqualTo("Dance with me in the rain?");
        assertThat(asks.getAsJsonObject("request").get("answer").getAsString()).isEqualTo("yes_no");
        String answer = "{\"exchange\": \"" + asks.get("exchange").getAsString() + "\", \"accepted\": true}";
        ok("Ok", "POST", "chats/" + chat + "/answer", answer);
        until(() -> entries(chat).size() == 4 && rests(chat));
        assertThat(entries(chat).get(2).getAsJsonObject().get("kind").getAsString()).isEqualTo("action");
        assertThat(entries(chat).get(2).getAsJsonObject().get("text").getAsString()).isEqualTo("Yes");
        assertThat(call("POST", "chats/" + chat + "/answer", answer).status).as("answered already").isEqualTo(400);
    }

    @Test
    void messagesAreTagged() throws Exception {
        String chat = chat();
        live = new Live("chats/" + chat + "/events");
        until(() -> live.names().contains("busy"));
        assertThat(ok("Chat", "GET", "chats/" + chat, null).get("reactions").getAsBoolean()).isTrue();
        llm.enqueue(MockLLMResponse.text("The storm is over.").andToolCall("react", "{\"emoji\":\"👍\"}"), MockLLMResponse.toolCall("only_react", "{\"emoji\":\"😂\"}"));
        ok("Ok", "POST", "chats/" + chat + "/say", "{\"text\": \"Hello\"}");
        until(() -> entries(chat).size() == 2 && rests(chat));
        JsonObject tagged = entries(chat).get(0).getAsJsonObject().getAsJsonArray("reactions").get(0).getAsJsonObject();
        assertThat(tagged.get("emoji").getAsString()).isEqualTo("👍");
        assertThat(tagged.get("mine").getAsBoolean()).isFalse();
        String exchange = entries(chat).get(1).getAsJsonObject().get("exchange").getAsString();
        ok("Ok", "POST", "chats/" + chat + "/react", "{\"exchange\": \"" + exchange + "\", \"emoji\": \"🔥\"}");
        until(() -> live.names().contains("reactions"));
        JsonObject told = live.of("reactions", "TalkReactions");
        assertThat(told.get("entry").getAsString()).isEqualTo(entries(chat).get(1).getAsJsonObject().get("id").getAsString());
        assertThat(told.getAsJsonArray("reactions").get(0).getAsJsonObject().get("mine").getAsBoolean()).isTrue();
        ok("Ok", "POST", "chats/" + chat + "/react", "{\"exchange\": \"" + exchange + "\"}");
        assertThat(entries(chat).get(1).getAsJsonObject().getAsJsonArray("reactions")).isEmpty();
        assertThat(call("POST", "chats/" + chat + "/react", "{\"exchange\": \"" + exchange + "\", \"emoji\": \"x\"}").status).isEqualTo(400);

        ok("Ok", "POST", "chats/" + chat + "/say", "{\"text\": \"A joke 😂 ❤️ 👨\u200D👩\u200D👧 👍🏽 🇨🇿\"}");
        until(() -> entries(chat).size() == 4);
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("A joke 😂 ❤️ 👨\u200D👩\u200D👧 👍🏽 🇨🇿");
        assertThat(entries(chat).get(3).getAsJsonObject().get("kind").getAsString()).isEqualTo("note");
        assertThat(entries(chat).get(3).getAsJsonObject().get("text").getAsString()).isEqualTo("Mira reacts with 😂");
    }

    @Test
    void whatIsNotThereOrWrongIsSaid() throws Exception {
        String chat = chat();
        assertThat(call("GET", "chats/nope", null).status).isEqualTo(404);
        assertThat(call("POST", "chats/" + chat + "/say", "{}").status).isEqualTo(400);
        assertThat(call("POST", "chats/" + chat + "/say", "{\"text\": \"a\", \"files\": [\"nope\"]}").status).isEqualTo(400);
        assertThat(call("POST", "chats/" + chat + "/talk", null).status).as("no group chat").isEqualTo(400);
        assertThat(call("POST", "chats/" + chat + "/rollback", "{\"exchange\": \"nope\"}").status).isEqualTo(404);
        assertThat(call("GET", "chats/" + chat + "/entries?limit=0", null).status).isEqualTo(400);
        assertThat(call("GET", "chats/" + chat + "/files/bm9wZQ", null).status).isEqualTo(404);
        assertThat(call("GET", "pictures/nope", null).status).isEqualTo(404);
        login();
        String other = apiKeyService.create("other", Set.of(ApiScope.READ, ApiScope.WRITE), null).token();
        assertThat(ApiFixtures.call(api, "GET", "/api/v1/chats/" + chat, "Bearer " + other, null).status).as("the chat of somebody else").isEqualTo(404);
        assertThat(ApiFixtures.call(api, "GET", "/api/v1/overview", null, null).status).isEqualTo(401);
    }

    @Test
    void aFileGoesWithAMessageAndComesBack() throws Exception {
        String chat = chat();
        JsonObject upload = ok("Uploaded", "POST", "uploads?name=notes.txt", "Gale warning");
        assertThat(upload.get("size").getAsInt()).isEqualTo(12);
        llm.enqueue(MockLLMResponse.text("I read it."));
        ok("Ok", "POST", "chats/" + chat + "/say", "{\"files\": [\"" + upload.get("id").getAsString() + "\"]}");
        until(() -> entries(chat).size() == 2);
        JsonObject file = entries(chat).get(0).getAsJsonObject().getAsJsonArray("files").get(0).getAsJsonObject();
        assertThat(file.get("name").getAsString()).isEqualTo("notes.txt");
        Answer answer = call("GET", "chats/" + chat + "/files/" + file.get("id").getAsString(), null);
        assertThat(answer.status).isEqualTo(200);
        assertThat(answer.headers.get("Content-Disposition")).contains("notes.txt");
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString("workspace:/../../etc/passwd".getBytes(StandardCharsets.UTF_8));
        assertThat(call("GET", "chats/" + chat + "/files/" + secret, null).status).isEqualTo(404);
    }

    @Test
    void rollBackTakesTheFilesToo() throws Exception {
        String chat = chat();
        llm.enqueue(MockLLMResponse.text("Good evening."));
        ok("Ok", "POST", "chats/" + chat + "/say", "{\"text\": \"Hello\"}");
        until(() -> entries(chat).size() == 2);
        String kept = entries(chat).get(1).getAsJsonObject().get("exchange").getAsString();
        until(() -> rests(chat));
        String upload = ok("Uploaded", "POST", "uploads?name=notes.txt", "Gale warning").get("id").getAsString();
        llm.enqueue(MockLLMResponse.text("I read it."));
        ok("Ok", "POST", "chats/" + chat + "/say", "{\"files\": [\"" + upload + "\"]}");
        until(() -> entries(chat).size() == 4);
        String file = entries(chat).get(2).getAsJsonObject().getAsJsonArray("files").get(0).getAsJsonObject().get("id").getAsString();
        until(() -> rests(chat));
        ok("TakenBack", "POST", "chats/" + chat + "/rollback", "{\"exchange\": \"" + kept + "\"}");
        assertThat(entries(chat)).hasSize(2);
        assertThat(call("GET", "chats/" + chat + "/files/" + file, null).status).isEqualTo(404);
    }

    @Test
    void aGroupChatIsLive() throws Exception {
        PersonaCard kairo = persona("Kairo");
        GroupChat group = new GroupChat();
        group.setName("Storm night");
        group.setProfile(profiles.preferred());
        group = groupChats.create(group, List.of(mira, kairo));
        String chat = group.getUuid();
        JsonObject info = ok("Chat", "GET", "chats/" + chat, null);
        assertThat(info.getAsJsonArray("members")).hasSize(2);
        live = new Live("chats/" + chat + "/events");
        until(() -> live.names().contains("busy"));
        llm.enqueue(MockLLMResponse.text("Hello from the harbour."));
        ok("Ok", "POST", "chats/" + chat + "/say", "{\"text\": \"Mira, are you there?\"}");
        until(() -> live.names().contains("typing"));
        live.of("typing", "Typing");
        ok("Ok", "POST", "chats/" + chat + "/stop", null);
        until(() -> rests(chat));
        live.of("entries", "TalkEntries");
        assertThat(entries(chat)).anySatisfy(entry -> assertThat(entry.getAsJsonObject().get("text").getAsString()).isEqualTo("Mira, are you there?"));
        assertThat(call("GET", "chats/" + chat + "/video", null).status).isEqualTo(400);
        ok("TakenBack", "POST", "chats/" + chat + "/undo", null);
    }

    @Test
    void wakesAreSet() throws Exception {
        String chat = chat();
        ok("WakeTimes", "GET", "chats/" + chat + "/wakes", null);
        JsonObject set = ok("WakeTimes", "PUT", "chats/" + chat + "/wakes",
                "{\"on\": true, \"shortest\": 30, \"longest\": 90, \"quietFrom\": 1320, \"quietTo\": 480, \"most\": 2, \"zone\": \"Europe/Prague\"}");
        assertThat(set.get("longest").getAsInt()).isEqualTo(90);
        assertThat(call("PUT", "chats/" + chat + "/wakes", "{\"on\": true, \"shortest\": 90, \"longest\": 30, \"most\": 2}").status).isEqualTo(400);
    }

    @Test
    void theVideoChatIsAStream() throws Exception {
        String chat = chat();
        assertThat(call("GET", "chats/" + chat + "/video", null).status).as("no body").isEqualTo(409);
        TestCharacter.embody(joiService.find(mira.getJoi().getId()), modelService, bodyService, packService);
        assertThat(ok("Chat", "GET", "chats/" + chat, null).get("video").getAsBoolean()).isTrue();
        live = new Live("chats/" + chat + "/video");
        until(() -> live.names().contains("face"));
        live.of("open", "VideoOpen");
        live.of("face", "VideoFace");
        ok("Ok", "POST", "chats/" + chat + "/hush", null);
        // the phone gets her animations as they are in the library, though nobody was in the dialog of her body
        until(() -> live.names().contains("body"));
        String joi = mira.getJoi().getUuid();
        JsonObject animations = ok("BodyInfo", "GET", "jois/" + joi + "/body", null).getAsJsonObject("animations");
        assertThat(animations.getAsJsonObject("joia").get("current").getAsBoolean()).isTrue();
    }

    @Test
    void aStreamEndsWithItsCredentials() throws Exception {
        live = new Live("events");
        until(() -> live.status == 200);
        apiKeyService.revoke(apiKeyService.findClientsForUser().getFirst().getUuid());
        // looked at when nothing happened for 15 seconds
        until(() -> live.over);
    }

    // --- pushes ---

    private record Pushed(String path, Map<String, List<String>> headers, JsonObject body) {
    }

    private List<Pushed> startApple(int status, String answer) throws Exception {
        List<Pushed> pushed = new CopyOnWriteArrayList<>();
        apple = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        apple.createContext("/", exchange -> {
            JsonObject body = JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            pushed.add(new Pushed(exchange.getRequestURI().getPath(), Map.copyOf(exchange.getRequestHeaders()), body));
            byte[] bytes = answer.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        apple.start();
        apns.setServer("http://127.0.0.1:" + apple.getAddress().getPort());
        pusher.setWait(50);
        return pushed;
    }

    private KeyPair enterKey() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair pair = generator.generateKeyPair();
        PushFields fields = new PushFields();
        fields.create();
        fields.refresh();
        fields.fillForTest("TEAM123456", "KEY1234567", "-----BEGIN PRIVATE KEY-----\n" + Base64.getMimeEncoder().encodeToString(pair.getPrivate().getEncoded()) + "\n-----END PRIVATE KEY-----");
        fields.save();
        return pair;
    }

    /** She writes on her own. */
    private void wake(String chat) throws Exception {
        llm.enqueue(MockLLMResponse.text("The storm is **over**."));
        PrivateChat stored = privateChats.findForUser(chat);
        chatService.chat(joiService.find(mira.getJoi().getId()), new TurnInput("(Time passed.)", null, false, false, Wakes.KIND).in(stored.getConversation()), null).get(20, TimeUnit.SECONDS);
    }

    private static final String DEVICE = "ab".repeat(32);
    private static final String KEY = Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    @Test
    void aWakeUpIsPushedToThePhone() throws Exception {
        List<Pushed> pushed = startApple(200, "");
        String chat = chat();
        assertThat(ok("PushState", "GET", "push", null).get("offered").getAsBoolean()).isFalse();
        KeyPair pair = enterKey();
        assertThat(PushDevices.settings(appSettings).protectedPushKey()).doesNotContain("PRIVATE KEY");
        JsonObject state = ok("PushState", "PUT", "push", "{\"key\": \"" + KEY + "\", \"token\": \"" + DEVICE + "\", \"environment\": \"sandbox\", \"replies\": false}");
        assertThat(state.get("offered").getAsBoolean() && state.get("registered").getAsBoolean() && !state.get("replies").getAsBoolean()).isTrue();

        wake(chat);
        until(() -> !pushed.isEmpty());
        Pushed push = pushed.getFirst();
        assertThat(push.path()).isEqualTo("/3/device/" + DEVICE);
        assertThat(push.headers().get("Apns-topic")).containsExactly(PushSettings.TOPIC);
        assertThat(push.body().get("chat").getAsString()).isEqualTo(chat);
        assertThat(push.body().toString()).as("nobody on the way reads it").doesNotContain("Mira", "storm");
        byte[] sealed = Base64.getDecoder().decode(push.body().get("text").getAsString());
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(Base64.getDecoder().decode(KEY), "AES"), new GCMParameterSpec(128, sealed, 0, 12));
        String text = new String(cipher.doFinal(sealed, 12, sealed.length - 12), StandardCharsets.UTF_8);
        ApiFixtures.valid("PushText", text);
        assertThat(text).contains("Mira", "The storm is over.");
        assertThat(push.body().getAsJsonObject("aps").get("badge").getAsInt()).isEqualTo(1);
        String[] signed = push.headers().get("Authorization").getFirst().substring("bearer ".length()).split("\\.");
        Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
        signature.initVerify(pair.getPublic());
        signature.update((signed[0] + "." + signed[1]).getBytes(StandardCharsets.UTF_8));
        assertThat(signature.verify(Base64.getUrlDecoder().decode(signed[2]))).isTrue();

        // a reply is not wanted, and one that was seen is not pushed
        pusher.setWait(700);
        wake(chat);
        ok("Ok", "POST", "chats/" + chat + "/seen", null);
        Thread.sleep(1200);
        assertThat(pushed).hasSize(1);
    }

    @Test
    void aPhoneThatIsGoneIsForgotten() throws Exception {
        List<Pushed> pushed = startApple(410, "{\"reason\": \"Unregistered\"}");
        String chat = chat();
        enterKey();
        ok("PushState", "PUT", "push", "{\"key\": \"" + KEY + "\", \"token\": \"" + DEVICE + "\"}");
        wake(chat);
        until(() -> !pushed.isEmpty());
        until(() -> !ok("PushState", "GET", "push", null).get("registered").getAsBoolean());

        ok("PushState", "PUT", "push", "{\"key\": \"" + KEY + "\", \"token\": \"" + DEVICE + "\"}");
        apiKeyService.revoke(apiKeyService.findClientsForUser().getFirst().getUuid());
        assertThat(pushDevices.findPaired(mira.getOwner().getId())).as("its pairing ended").isEmpty();
    }

    @Test
    void onlyAPairedPhoneIsPushedTo() throws Exception {
        assertThat(call("PUT", "push", "{\"token\": \"nope\"}").status).isEqualTo(400);
        token = apiKeyService.create("key", Set.of(ApiScope.READ, ApiScope.WRITE), null).token();
        assertThat(call("PUT", "push", "{\"key\": \"" + KEY + "\", \"token\": \"" + DEVICE + "\"}").status).isEqualTo(400);
        assertThatThrownBy(() -> Apns.key("secret")).isInstanceOf(IllegalArgumentException.class).hasMessageNotContaining("secret");
    }
}
