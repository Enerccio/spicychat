package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.JoiWorkspaceService;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.chat.Actions;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.chat.PrivateTalk;
import com.github.enerccio.spicychat.chat.Wakes;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.*;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.github.enerccio.spicychat.ui.chat.ChatView;
import com.github.enerccio.spicychat.video.VideoChats;
import com.google.gson.Gson;
import com.vaadin.flow.component.Component;
import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What the user does instead of writing, and what happens to a reply when the user says more before it is there. */
class ActionsTest extends PlatformTestBase {

    private static final ChatAction TIP = new ChatAction("tip", "Tip", List.of(""), "You sent {{args}} credits", "System message: User {{user}} sent you {{arg}} credits");

    @Autowired
    private Actions actions;
    @Autowired
    private PersonaCardService cards;
    @Autowired
    private PersonaGroupService groups;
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
    private ChatMessageService messages;
    @Autowired
    private JoiWorkspaceService workspaceService;
    @Autowired
    private VideoChats videoChats;

    private AI ai;
    private PersonaGroup city;
    private PersonaCard mira;
    private UserProfile alex;
    private PrivateChat chat;

    @BeforeEach
    void setUp() throws Exception {
        login();
        ai = createAI();
        city = groups.create("City", null);
        city.setActions(List.of(TIP, new ChatAction("wave", "Wave", List.of(), null, "({{user}} waves at {{char}} in {{folder}}, {{{medium}}})")));
        city = groups.save(city);
        mira = persona("Mira");
        alex = new UserProfile();
        alex.setName("Alex");
        alex = profiles.save(alex);
        chat = chats.open(mira, alex);
    }

    private PersonaCard persona(String name) throws Exception {
        PersonaCard card = cards.create(name, city);
        joiService.update(card.getJoi(), joi -> joi.setChatModel(ai.getId()));
        return cards.findForUser(card.getUuid());
    }

    private static void await(Callable<Boolean> what) throws Exception {
        long until = System.currentTimeMillis() + 20_000;
        while (!what.call()) {
            assertThat(System.currentTimeMillis()).as("waited too long").isLessThan(until);
            Thread.sleep(10);
        }
    }

    private ChatMessage act(String id, String argument, String answer) throws Exception {
        llm.enqueue(MockLLMResponse.text(answer));
        CompletableFuture<String> over = new CompletableFuture<>();
        privateTalk.act(chat, actions.perform(chat, id, List.of(argument)), (_, why) -> over.complete(String.valueOf(why)));
        assertThat(over.get(30, TimeUnit.SECONDS)).isEqualTo("null");
        return last();
    }

    private ChatMessage last() throws Exception {
        return messages.findLatest(mira.getJoi(), chat.getConversation(), 1).getLast();
    }

    private String told(int request) {
        return llm.getCompletionRequests().get(request).getLastMessage().content();
    }

    @Test
    void theModelIsToldOneThingAndTheChatShowsAnother() throws Exception {
        ChatMessage tip = act("tip", " 50 ", "Thank you!");
        assertThat(told(0)).contains("System message: User Alex sent you 50 credits").doesNotContain("You sent");
        assertThat(tip.getInput()).isEqualTo("System message: User Alex sent you 50 credits");
        assertThat(tip.shownParts()).singleElement().satisfies(part -> {
            assertThat(part.action()).isTrue();
            assertThat(part.text()).isEqualTo("You sent 50 credits");
        });
        ChatMessage wave = act("wave", "ignored", "Hello!");
        assertThat(wave.getInput()).startsWith("(Alex waves at Mira in City, ").doesNotContain("ignored");
        assertThat(wave.shownParts().getFirst().text()).as("the name when nothing else is shown").isEqualTo("Wave");
        // what the user enters is words, no template
        assertThat(act("tip", "{{user}} & \"5\"", "Hm.").getInput()).isEqualTo("System message: User Alex sent you {{user}} & \"5\" credits");

        assertThatThrownBy(() -> actions.perform(chat, "tip", List.of(" "))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> actions.perform(chat, "gone", List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThat(Actions.words(chats.undo(chat).getFirst())).as("nothing goes back into the field").isEmpty();
        assertThat(actions.wrong("{{user}} {{char}} {{arg}} {{args}} {{folder}} {{medium}} {{random::a::b}}", 1)).isNull();
        assertThat(actions.wrong("{{credits}}", 1)).contains("credits");
        assertThat(actions.wrong("{{#if}", 1)).isNotBlank();
    }

    @Test
    void theNearestActionOfANameCounts() throws Exception {
        PersonaGroup inn = groups.create("Inn", city);
        inn.setActions(List.of(new ChatAction("drink", "Buy a drink", List.of(), null, "A drink comes."), new ChatAction("wave2", "wave", List.of(), null, "Waves in the inn.")));
        inn = groups.save(inn);
        mira.setGroup(inn);
        mira.setActions(List.of(new ChatAction("own", "Tip", List.of(), null, "A coin.")));
        mira = cards.save(mira);
        assertThat(actions.offered(chat)).extracting(Actions.Offered::id).containsExactly("own", "drink", "wave2");
        assertThat(actions.inherited(inn)).extracting(ChatAction::getKey).containsExactly("drink", "wave2", "tip");

        GroupChat table = new GroupChat();
        table.setName("The table");
        table.setGroup(city);
        table.setProfile(alex);
        table = groupChats.create(table, List.of(mira, persona("Bram")));
        assertThat(actions.offered(table)).extracting(one -> one.id() + " " + one.persona()).containsExactly("tip null", "wave null", "own Mira");
        table.setMostLines(1);
        table = groupChats.save(table);
        GroupChat there = table;
        llm.enqueue(MockLLMResponse.text("Thanks."));
        GroupLine line = talk.act(there, actions.perform(there, "tip", List.of("5")));
        await(() -> !talk.busy(there));
        assertThat(line.getShown()).isEqualTo("You sent 5 credits");
        assertThat(told(0)).contains("System message: User Alex sent you 5 credits").doesNotContain("Alex: System");
        assertThat(talk.undo(there).getFirst().getShown()).isEqualTo("You sent 5 credits");
    }

    @Test
    void whatIsSaidMeanwhileGoesWithWhatWasSaidBefore() throws Exception {
        CountDownLatch gate = new CountDownLatch(1);
        List<String> over = new CopyOnWriteArrayList<>();
        llm.enqueue(MockLLMResponse.text("The first answer").waitFor(gate), MockLLMResponse.text("The second answer").waitFor(gate), MockLLMResponse.text("To all of it"));
        privateTalk.say(chat, "Hello", List.of(), List.of(), (stored, why) -> over.add("Hello " + stored + " " + why));
        await(() -> llm.getCompletionRequests().size() == 1);
        privateTalk.act(chat, actions.perform(chat, "tip", List.of("7")), (stored, why) -> over.add("tip " + stored + " " + why));
        await(() -> llm.getCompletionRequests().size() == 2);
        privateTalk.say(chat, "Are you there?", List.of(), List.of(), (stored, why) -> over.add("there " + stored + " " + why));
        await(() -> over.size() == 3);
        gate.countDown();
        assertThat(over).containsExactlyInAnyOrder("Hello true null", "tip true null", "there true null");
        assertThat(told(2)).contains("Hello\nSystem message: User Alex sent you 7 credits\nAre you there?");
        assertThat(llm.getCompletionRequests().get(2).getPromptText()).doesNotContain("first answer");
        assertThat(messages.findLatest(mira.getJoi(), chat.getConversation(), 10)).singleElement().satisfies(message -> {
            assertThat(message.getResponse()).isEqualTo("To all of it");
            assertThat(message.shownParts()).extracting(part -> part.action() + " " + part.text())
                    .containsExactly("false Hello", "true You sent 7 credits", "false Are you there?");
        });
        assertThat(Actions.words(chats.undo(chat).getFirst())).isEqualTo("Hello\nAre you there?");
    }

    @Test
    void messagesSentAtOnceAllArrive() throws Exception {
        for (int i = 0; i < 12; i++) {
            llm.enqueue(MockLLMResponse.text("Yes."));
        }
        List<Boolean> over = new CopyOnWriteArrayList<>();
        for (int i = 0; i < 6; i++) {
            privateTalk.say(chat, "Word " + i, List.of(), List.of(), (stored, _) -> over.add(stored));
        }
        await(() -> over.size() == 6);
        assertThat(over).containsOnly(true);
        String all = String.join("\n", messages.findLatest(mira.getJoi(), chat.getConversation(), 10).stream().map(ChatMessage::getInput).toList());
        assertThat(all).isEqualTo("Word 0\nWord 1\nWord 2\nWord 3\nWord 4\nWord 5");
    }

    @Test
    void aGroupChatBeginsAnewToo() throws Exception {
        GroupChat table = new GroupChat();
        table.setName("The table");
        table.setProfile(alex);
        table = groupChats.create(table, List.of(mira, persona("Bram")));
        table.setMostLines(1);
        GroupChat there = groupChats.save(table);
        CountDownLatch gate = new CountDownLatch(1);
        llm.enqueue(MockLLMResponse.text("Dropped").waitFor(gate), MockLLMResponse.text("To both"));
        talk.say(there, "Mira, hello", List.of(), List.of());
        await(() -> llm.getCompletionRequests().size() == 1);
        talk.say(there, "Mira, are you there?", List.of(), List.of());
        await(() -> !talk.busy(there));
        gate.countDown();
        assertThat(told(1)).contains("Alex: Mira, hello", "Alex: Mira, are you there?");
        assertThat(groupChats.findLatest(there, 3)).extracting(GroupLine::getText).containsExactly("Mira, hello", "Mira, are you there?", "To both");
    }

    private CompletableFuture<String> again(ChatMessage message) throws Exception {
        CompletableFuture<String> over = new CompletableFuture<>();
        privateTalk.regenerate(chat, message, (words, why) -> over.complete(words + "/" + why));
        return over;
    }

    @Test
    void theLastReplyIsWrittenAnew() throws Exception {
        ChatMessage first = act("tip", "5", "First");
        // something done and something said in one message, with a file
        File letter = File.createTempFile("letter", ".txt");
        Files.writeString(letter.toPath(), "Dear Mira");
        CountDownLatch gate = new CountDownLatch(1);
        llm.enqueue(MockLLMResponse.text("Dropped").waitFor(gate), MockLLMResponse.text("Second"));
        List<Boolean> over = new CopyOnWriteArrayList<>();
        privateTalk.act(chat, actions.perform(chat, "tip", List.of("7")), (stored, _) -> over.add(stored));
        await(() -> llm.getCompletionRequests().size() == 2);
        privateTalk.say(chat, "Read this", List.of(), List.of(new GroupChatService.SentFile("letter.txt", "text/plain", letter)), (stored, _) -> over.add(stored));
        gate.countDown();
        await(() -> over.size() == 2);
        ChatMessage second = last();
        assertThatThrownBy(() -> again(first)).as("not the last one").isInstanceOf(IllegalArgumentException.class);

        llm.enqueue(MockLLMResponse.text("Third"));
        assertThat(again(second).get(30, TimeUnit.SECONDS)).isEqualTo("null/null");
        ChatMessage third = last();
        assertThat(third.getResponse()).isEqualTo("Third");
        assertThat(third.getInput()).isEqualTo(second.getInput());
        assertThat(third.shownParts()).isEqualTo(second.shownParts());
        assertThat(third.sentFilePaths()).hasSize(1).isEqualTo(second.sentFilePaths());
        Joi joi = joiService.find(mira.getJoi().getId());
        var files = workspaceService.open(joi, PrivateChatService.memoryScope(alex), JoiWorkspaceService.Access.ALL);
        try (var in = files.open(files.parse(third.sentFilePaths().getFirst()))) {
            assertThat(new String(in.readAllBytes())).isEqualTo("Dear Mira");
        }
        var asked = llm.getCompletionRequests();
        assertThat(asked.getLast().getPromptText()).contains("First").doesNotContain("Second");
        assertThat(asked.getLast().getLastMessage().content()).isEqualTo(asked.get(asked.size() - 2).getLastMessage().content());
        assertThat(messages.findLatest(mira.getJoi(), chat.getConversation(), 10)).extracting(ChatMessage::getResponse).containsExactly("First", "Third");
        assertThatThrownBy(() -> again(second)).as("asked twice").isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void whatIsSaidMeanwhileGoesWithIt() throws Exception {
        llm.enqueue(MockLLMResponse.text("First"));
        CompletableFuture<Boolean> said = new CompletableFuture<>();
        privateTalk.say(chat, "Hello", List.of(), List.of(), (stored, _) -> said.complete(stored));
        assertThat(said.get(30, TimeUnit.SECONDS)).isTrue();
        CountDownLatch gate = new CountDownLatch(1);
        llm.enqueue(MockLLMResponse.text("Dropped").waitFor(gate), MockLLMResponse.text("To both"));
        CompletableFuture<String> again = again(last());
        await(() -> llm.getCompletionRequests().size() == 2);
        assertThatThrownBy(() -> again(messages.findLatest(mira.getJoi(), chat.getConversation(), 1).stream().findFirst().orElse(new ChatMessage()))).isInstanceOf(IllegalStateException.class);
        CompletableFuture<Boolean> more = new CompletableFuture<>();
        privateTalk.say(chat, "Are you there?", List.of(), List.of(), (stored, _) -> more.complete(stored));
        gate.countDown();
        assertThat(more.get(30, TimeUnit.SECONDS)).isTrue();
        assertThat(again.get(30, TimeUnit.SECONDS)).isEqualTo("null/null");
        assertThat(messages.findLatest(mira.getJoi(), chat.getConversation(), 10)).singleElement().satisfies(message -> {
            assertThat(message.getInput()).isEqualTo("Hello\nAre you there?");
            assertThat(message.getResponse()).isEqualTo("To both");
        });

        // without an answer the words are the user's again, as after Undo
        llm.enqueue(MockLLMResponse.error(400, "No"));
        assertThat(again(last()).get(30, TimeUnit.SECONDS)).startsWith("Hello\nAre you there?/").doesNotEndWith("/null");
        assertThat(messages.findLatest(mira.getJoi(), chat.getConversation(), 10)).isEmpty();
    }

    @Test
    void aLineOfAGroupChatIsSaidAnew() throws Exception {
        PersonaCard bram = persona("Bram");
        GroupChat table = new GroupChat();
        table.setName("The table");
        table.setProfile(alex);
        GroupChat there = groupChats.create(table, List.of(mira, bram));
        there.setMostLines(1);
        there = groupChats.save(there);
        GroupChat at = there;
        llm.enqueue(MockLLMResponse.text("Hello Alex"), MockLLMResponse.text("Evening"));
        talk.say(at, "Mira, hello", List.of(), List.of());
        await(() -> !talk.busy(at));
        GroupMember second = groupChats.members(at).stream().filter(member -> member.getConversation().getJoi().getId().equals(bram.getJoi().getId())).findFirst().orElseThrow();
        talk.letSpeak(second);
        await(() -> !talk.busy(at));
        at.setMostLines(3);
        groupChats.save(at);
        List<GroupLine> before = groupChats.findLatest(at, 9);
        GroupLine first = before.stream().filter(line -> "Hello Alex".equals(line.getText())).findFirst().orElseThrow();
        assertThatThrownBy(() -> talk.regenerate(first)).isInstanceOf(IllegalArgumentException.class);
        int asked = llm.getCompletionRequests().size();
        String told = told(asked - 1);
        llm.enqueue(MockLLMResponse.text("Good evening, all"));
        talk.regenerate(before.getLast());
        await(() -> !talk.busy(at));
        assertThat(llm.getCompletionRequests()).as("nobody speaks after it").hasSize(asked + 1);
        assertThat(told(asked)).isEqualTo(told);
        List<GroupLine> after = groupChats.findLatest(at, 9);
        assertThat(after).extracting(GroupLine::getText).endsWith("Mira, hello", "Hello Alex", "Good evening, all");
        assertThat(after.getLast().getName()).isEqualTo(before.getLast().getName());
    }

    @Test
    void whatSheWroteOnHerOwnIsWrittenAnew() throws Exception {
        Joi joi = joiService.find(mira.getJoi().getId());
        llm.enqueue(MockLLMResponse.text("Are you awake?"), MockLLMResponse.text("I thought of you."));
        videoChats.chat(joi, new TurnInput("You think of him.", null, false, false, Wakes.KIND).in(chat.getConversation())).get(30, TimeUnit.SECONDS);
        assertThat(again(last()).get(30, TimeUnit.SECONDS)).isEqualTo("null/null");
        assertThat(told(1)).isEqualTo(told(0));
        assertThat(messages.findLatest(joi, chat.getConversation(), 10)).singleElement().satisfies(message -> {
            assertThat(message.getEventKind()).isEqualTo(Wakes.KIND);
            assertThat(message.getResponse()).isEqualTo("I thought of you.");
        });

        // her first message is written by the user
        PersonaCard lena = persona("Lena");
        lena.setFirstMessage("Hi there.");
        lena = cards.save(lena);
        PrivateChat other = chats.open(lena, alex);
        ChatMessage first = messages.findLatest(lena.getJoi(), other.getConversation(), 1).getFirst();
        assertThatThrownBy(() -> privateTalk.regenerate(other, first, (_, _) -> {
        })).isInstanceOf(IllegalArgumentException.class);
        assertThat(messages.findLatest(lena.getJoi(), other.getConversation(), 1)).hasSize(1);
    }

    @Test
    void thePageHasTheButton() throws Exception {
        act("tip", "5", "First");
        ChatView view = new ChatView(mira, chat, _ -> {
        });
        view.load();
        assertThat(regenerateButtons(view)).as("the styles show the last one").isEqualTo(1);
        llm.enqueue(MockLLMResponse.text("Second"));
        view.regenerateForTest(last());
        await(() -> !messages.findLatest(mira.getJoi(), chat.getConversation(), 1).isEmpty() && "Second".equals(last().getResponse()));
        view.load();
        assertThat(view.getShown()).extracting(ChatMessage::getResponse).containsExactly("Second");
    }

    @Test
    void anActionAsksForSeveralThings() throws Exception {
        ChatAction gift = new ChatAction("gift", "Gift", List.of("Amount", "Message"), "You sent {{arg1}}: {{arg2}}", "{{user}} sent {{arg1}} credits and wrote: {{arg2}}");
        mira.setActions(List.of(gift));
        mira = cards.save(mira);
        assertThat(cards.findForUser(mira.getUuid()).getActions().getFirst().getArguments()).containsExactly("Amount", "Message");
        assertThat(actions.offered(chat).getFirst().arguments()).containsExactly("Amount", "Message");
        Actions.Done done = actions.perform(chat, "gift", List.of(" 5 ", "For {{arg1}} & you"));
        assertThat(done.shown()).isEqualTo("You sent 5: For {{arg1}} & you");
        assertThat(done.told()).isEqualTo("Alex sent 5 credits and wrote: For {{arg1}} & you");
        assertThatThrownBy(() -> actions.perform(chat, "gift", List.of("5"))).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Message");
        assertThatThrownBy(() -> actions.perform(chat, "gift", List.of(" ", "x"))).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Amount");

        assertThat(actions.wrong("{{arg1}} {{arg2}} {{user}} {{folder}}", 2)).isNull();
        assertThat(actions.wrong("{{arg}} {{arg3}}", 2)).contains("{{arg}}", "{{arg3}}");
        assertThat(actions.wrong("{{arg}} {{args}}", 1)).isNull();
        assertThat(actions.wrong("{{arg1}}", 1)).contains("{{arg1}}");
        assertThat(actions.wrong("{{#if arg10}}{{arg10}}{{/if}}", 10)).isNull();
    }

    @Test
    void anActionStoredBeforeArgumentsHadNamesAsksForOne() {
        ChatAction old = new Gson().fromJson("{\"key\": \"tip\", \"name\": \"Tip\", \"argument\": true, \"told\": \"{{arg}}\"}", ChatAction.class);
        assertThat(old.getArguments()).containsExactly("");
        assertThat(new Gson().fromJson("{\"argument\": false}", ChatAction.class).getArguments()).isEmpty();
    }

    private static long regenerateButtons(Component at) {
        return (at.getElement().getClassList().contains(SpicyCssStyles.TALK_REGENERATE) ? 1 : 0) + at.getChildren().mapToLong(ActionsTest::regenerateButtons).sum();
    }
}
