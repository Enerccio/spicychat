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
import com.github.enerccio.spicychat.chat.Requests;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.model.PersonaRequest.Answer;
import com.github.enerccio.spicychat.domain.service.*;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.github.enerccio.spicychat.ui.chat.ChatView;
import com.github.enerccio.spicychat.ui.widgets.RequestsField;
import com.vaadin.flow.component.Component;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What a persona asks the user to do, and what she is told of the answer. */
class RequestsTest extends PlatformTestBase {

    private static final String CASH = "ask_user_send_cash";
    private static final String TRUTH = "ask_user_truth";
    private static final String KISS = "ask_user_kiss_me";

    @Autowired
    private Actions actions;
    @Autowired
    private Requests requests;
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
        city.setActions(List.of(new ChatAction("tip", "Tip", List.of("Amount", "Message"), "You sent {{arg1}}$", "{{user}} sent {{arg1}}$: {{arg2}}"),
                new ChatAction("wave", "Wave", List.of(), null, "{{user}} waves.")));
        PersonaRequest cash = new PersonaRequest("r1", "Send cash", Answer.ACTION, List.of("Amount"), "Send me {{arg}}$ in cash");
        cash.setUse("When you are short of money.");
        cash.setAction("tip");
        cash.setActionName("Tip");
        PersonaRequest gone = new PersonaRequest("r2", "Gone", Answer.ACTION, List.of(), null);
        gone.setAction("nothing");
        gone.setActionName("Nothing");
        city.setRequests(List.of(cash, gone));
        city = groups.save(city);
        mira = persona("Mira");
        PersonaRequest truth = new PersonaRequest("r3", "Truth", Answer.TEXT, List.of("Question", "Hint"), "Tell me the truth: {{arg1}}");
        truth.setField("Your answer, {{user}} ({{arg2}})");
        mira.setRequests(List.of(truth, new PersonaRequest("r4", "Kiss me", Answer.YES_NO, List.of(), null)));
        mira = cards.save(mira);
        alex = new UserProfile();
        alex.setName("Alex");
        alex = profiles.save(alex);
        chat = chats.open(mira, alex);
        // what comes in the millisecond the chat was opened in is not unread
        Thread.sleep(2);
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

    private interface Doing {
        void with(PrivateTalk.Outcome outcome) throws Exception;
    }

    private ChatMessage after(Doing doing, MockLLMResponse answer) throws Exception {
        llm.enqueue(answer);
        CompletableFuture<String> over = new CompletableFuture<>();
        doing.with((_, why) -> over.complete(String.valueOf(why)));
        assertThat(over.get(30, TimeUnit.SECONDS)).isEqualTo("null");
        return messages.findLatest(mira.getJoi(), chat.getConversation(), 1).getLast();
    }

    private ChatMessage say(String text, MockLLMResponse answer) throws Exception {
        return after(outcome -> privateTalk.say(chat, text, List.of(), List.of(), outcome), answer);
    }

    private String told() {
        return llm.getCompletionRequests().getLast().getLastMessage().content();
    }

    @Test
    void anActionIsAskedForAndDoneOrRefused() throws Exception {
        ChatMessage asks = say("Hello", MockLLMResponse.text("I am broke.").andToolCall(CASH, "{\"amount\": \"250\"}"));
        assertThat(asks.getResponse()).isEqualTo("I am broke.");
        assertThat(Requests.of(asks)).isEqualTo(new Requests.Asked("Send me 250$ in cash", Answer.ACTION, null, "tip", "Tip", List.of("250", "")));
        assertThat(llm.getCompletionRequests()).as("the call ends the turn").hasSize(1);
        String prompt = llm.getCompletionRequests().getFirst().getBody().toString();
        assertThat(prompt).contains(CASH, TRUTH, KISS, "When you are short of money.", "Send me <amount>$ in cash", "Tell me the truth: <question>").contains("What you can ask Alex for with a function").doesNotContain("ask_user_gone");
        assertThat(told()).as("nothing was asked before").endsWith("]\nHello");

        ChatMessage paid = after(outcome -> privateTalk.act(chat, actions.perform(chat, "tip", List.of("250", "Here")), outcome), MockLLMResponse.toolCall(CASH, "{\"amount\": \"9\"}"));
        assertThat(told()).endsWith("(Alex does what you asked for: \"Send me 250$ in cash\")\nAlex sent 250$: Here");
        assertThat(llm.getCompletionRequests().getLast().getBody().toString()).as("she knows what she asked").contains("Send me 250$ in cash");
        assertThat(paid.getResponse()).isEmpty();
        assertThat(paid.shownParts().getFirst().text()).isEqualTo("You sent 250$");
        assertThat(Requests.of(paid).shown()).as("alone, without words").isEqualTo("Send me 9$ in cash");
        assertThat(chats.countUnread().values()).as("something to read").containsExactly(2L);

        ChatMessage no = say("No way", MockLLMResponse.text("Pity."));
        assertThat(told()).endsWith("(Alex refused what you asked for: \"Send me 9$ in cash\")\nNo way");
        assertThat(Actions.words(no)).as("the chat shows only the words").isEqualTo("No way");
        say("Well", MockLLMResponse.text("Yes?"));
        assertThat(told()).as("told once").endsWith("Well").doesNotContain("refused");
    }

    @Test
    void yesAndNoAreClicked() throws Exception {
        ChatMessage asks = say("Hello", MockLLMResponse.toolCall(KISS, "{}"));
        assertThat(Requests.of(asks).shown()).as("the name when nothing else is shown").isEqualTo("Kiss me");
        assertThatThrownBy(() -> privateTalk.answer(chat, "other", true, (_, _) -> {
        })).isInstanceOf(IllegalArgumentException.class);
        ChatMessage yes = after(outcome -> privateTalk.answer(chat, asks.getUuid(), true, outcome), MockLLMResponse.toolCall(KISS, "{}"));
        assertThat(told()).endsWith("(Alex says YES to what you asked for: \"Kiss me\")");
        assertThat(yes.shownParts()).singleElement().satisfies(part -> {
            assertThat(part.action()).isTrue();
            assertThat(part.text()).isEqualTo("Yes");
        });
        assertThatThrownBy(() -> privateTalk.answer(chat, asks.getUuid(), false, (_, _) -> {
        })).as("answered already").isInstanceOf(IllegalArgumentException.class);
        // taken back, it waits again
        chats.undo(chat);
        after(outcome -> privateTalk.answer(chat, asks.getUuid(), false, outcome), MockLLMResponse.toolCall(KISS, "{}"));
        assertThat(told()).contains("Alex says NO to");
        after(outcome -> privateTalk.act(chat, actions.perform(chat, "wave", List.of()), outcome), MockLLMResponse.text("Hm."));
        assertThat(told()).endsWith("(Alex did not answer what you asked for: \"Kiss me\")\nAlex waves.");
    }

    @Test
    void theNextMessageIsTheAnswerThatIsToBeWritten() throws Exception {
        ChatMessage asks = say("Hello", MockLLMResponse.toolCall(TRUTH, "{\"question\": \"Where were you?\", \"hint\": \"be honest\"}"));
        assertThat(Requests.of(asks).field()).isEqualTo("Your answer, Alex (be honest)");
        assertThatThrownBy(() -> privateTalk.act(chat, actions.perform(chat, "wave", List.of()), (_, _) -> {
        })).as("nothing else before it").isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Tell me the truth");
        ChatMessage answered = say("At home", MockLLMResponse.text("I believe you."));
        assertThat(told()).endsWith("(Below is the answer of Alex to what you asked for: \"Tell me the truth: Where were you?\")\nAt home");
        assertThat(Actions.words(answered)).isEqualTo("At home");
        // said anew with the same
        String before = told();
        after(outcome -> privateTalk.regenerate(chat, answered, (words, why) -> outcome.over(true, why)), MockLLMResponse.text("Liar."));
        assertThat(told()).isEqualTo(before);
    }

    @Test
    void aCallWithoutItsValueFailsAndOneRequestIsMade() throws Exception {
        llm.enqueue(MockLLMResponse.toolCall(CASH, "{}"));
        ChatMessage asks = say("Hello", MockLLMResponse.toolCall(CASH, "{\"amount\": \"5\"}").andToolCall(KISS, "{}"));
        assertThat(llm.getCompletionRequests()).hasSize(2);
        assertThat(Requests.of(asks).shown()).isEqualTo("Send me 5$ in cash");
        assertThat(Requests.openIn(List.of(asks))).hasSize(1);
    }

    @Test
    void inAGroupChatTheOneWhoAskedIsAnswered() throws Exception {
        PersonaCard bram = persona("Bram");
        GroupChat table = new GroupChat();
        table.setName("The table");
        table.setGroup(city);
        table.setProfile(alex);
        table = groupChats.create(table, List.of(mira, bram));
        table.setMostLines(4);
        GroupChat there = groupChats.save(table);
        llm.enqueue(MockLLMResponse.toolCall(KISS, "{}"));
        talk.say(there, "Mira, hello", List.of(), List.of());
        await(() -> !talk.busy(there));
        assertThat(llm.getCompletionRequests()).as("the word is the user's").hasSize(1);
        GroupLine asks = groupChats.findLatest(there, 1).getLast();
        assertThat(asks.getKind()).isEqualTo(GroupLineKind.PERSONA);

        there.setMostLines(1);
        groupChats.save(there);
        llm.enqueue(MockLLMResponse.text("At last"));
        GroupLine yes = talk.answer(there, asks.getUuid(), true);
        await(() -> !talk.busy(there));
        assertThat(yes.getShown()).isEqualTo("Yes");
        assertThat(groupChats.findLatest(there, 1).getLast().getName()).isEqualTo("Mira");
        assertThat(told()).contains("(Alex says YES to what Mira asked for: \"Kiss me\")");
        llm.enqueue(MockLLMResponse.text("Well, well"));
        talk.say(there, "Bram, did you see?", List.of(), List.of());
        await(() -> !talk.busy(there));
        assertThat(told()).contains("Mira: [asks Alex: Kiss me]", "(Alex says YES to what Mira asked for: \"Kiss me\")").doesNotContain("Alex: \n");
    }

    @Test
    void theyAreSetUpBesideTheActions() throws Exception {
        assertThat(requests.inherited(city)).extracting(PersonaRequest::getName).containsExactly("Send cash", "Gone");
        List<ChatAction> own = List.of(new ChatAction("mine", "Gift", List.of(), null, "A gift."));
        RequestsField field = new RequestsField(List.of(), city, () -> own, () -> {
        });
        field.addForTest("Give", List.of("What"), "Give me {{arg}}", Answer.ACTION, null, "Gift");
        field.addForTest("Say", List.of(), "", Answer.TEXT, "Anything", null);
        assertThat(field.allOrNull()).extracting(PersonaRequest::getAction).containsExactly("mine", null);
        field.addForTest("Tell", List.of(), "", Answer.TEXT, "", null);
        assertThat(field.allOrNull()).as("what is to be written is not said").isNull();
        assertThat(field.usable()).hasSize(2);
        RequestsField wrong = new RequestsField(List.of(), null, List::of, () -> {
        });
        wrong.addForTest("Give", List.of(), "Give me {{arg3}}", Answer.YES_NO, null, null);
        assertThat(wrong.allOrNull()).isNull();
    }

    @Test
    void thePageShowsThem() throws Exception {
        say("Hello", MockLLMResponse.toolCall(TRUTH, "{\"question\": \"Where were you?\", \"hint\": \"be honest\"}"));
        ChatView view = new ChatView(mira, chat, _ -> {
        });
        view.load();
        assertThat(count(view, SpicyCssStyles.TALK_REQUEST)).isEqualTo(1);
        assertThat(view.getMessageField().getPlaceholder()).isEqualTo("Your answer, Alex (be honest)");
        say("At home", MockLLMResponse.text("Fine."));
        view.load();
        assertThat(count(view, SpicyCssStyles.TALK_REQUEST)).isEqualTo(1);
        assertThat(view.getMessageField().getPlaceholder()).contains("Mira");
    }

    private static long count(Component at, String style) {
        return (at.getElement().getClassList().contains(style) ? 1 : 0) + at.getChildren().mapToLong(child -> count(child, style)).sum();
    }
}
