package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.chat.Actions;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.chat.PrivateTalk;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.*;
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

    private static final ChatAction TIP = new ChatAction("tip", "Tip", true, "You sent {{args}} credits", "System message: User {{user}} sent you {{arg}} credits");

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
        city.setActions(List.of(TIP, new ChatAction("wave", "Wave", false, null, "({{user}} waves at {{char}} in {{folder}}, {{{medium}}})")));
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
        privateTalk.act(chat, actions.perform(chat, id, argument), (_, why) -> over.complete(String.valueOf(why)));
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

        assertThatThrownBy(() -> actions.perform(chat, "tip", " ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> actions.perform(chat, "gone", null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Actions.words(chats.undo(chat).getFirst())).as("nothing goes back into the field").isEmpty();
        assertThat(actions.wrong("{{user}} {{char}} {{arg}} {{args}} {{folder}} {{medium}} {{random::a::b}}")).isNull();
        assertThat(actions.wrong("{{credits}}")).contains("credits");
        assertThat(actions.wrong("{{#if}")).isNotBlank();
    }

    @Test
    void theNearestActionOfANameCounts() throws Exception {
        PersonaGroup inn = groups.create("Inn", city);
        inn.setActions(List.of(new ChatAction("drink", "Buy a drink", false, null, "A drink comes."), new ChatAction("wave2", "wave", false, null, "Waves in the inn.")));
        inn = groups.save(inn);
        mira.setGroup(inn);
        mira.setActions(List.of(new ChatAction("own", "Tip", false, null, "A coin.")));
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
        GroupLine line = talk.act(there, actions.perform(there, "tip", "5"));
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
        privateTalk.act(chat, actions.perform(chat, "tip", "7"), (stored, why) -> over.add("tip " + stored + " " + why));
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
}
