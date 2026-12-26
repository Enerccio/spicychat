package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.llm.commons.utils.AppClock;
import com.github.enerccio.spicychat.chat.*;
import com.github.enerccio.spicychat.chat.NewMessages.NewMessage;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.random.RandomGenerator;

import static org.assertj.core.api.Assertions.assertThat;

/** Personas who write on their own, with a clock that the test moves. */
class WakesTest extends PlatformTestBase {

    private static final ZoneId ZONE = ZoneId.of("Europe/Prague");
    private static final MockLLMResponse SILENT = MockLLMResponse.text("").andToolCall("stay_silent", "{}");

    @Autowired
    private Wakes wakes;
    @Autowired
    private WakeStore wakeStore;
    @Autowired
    private NewMessages newMessages;
    @Autowired
    private PersonaCardService cards;
    @Autowired
    private UserProfileService profiles;
    @Autowired
    private PrivateChatService privateChats;
    @Autowired
    private GroupChatService groupChats;
    @Autowired
    private GroupTalk talk;
    @Autowired
    private GroupDirector director;
    @Autowired
    private JoiService joiService;
    @Autowired
    private ChatService chatService;
    @Autowired
    private ChatMessageService chatMessageService;
    @Autowired
    private User currentUser;

    private AI ai;
    private Instant now;
    private PersonaCard mira;
    private PrivateChat chat;
    private final List<NewMessage> told = new CopyOnWriteArrayList<>();
    private Registration watching;

    @BeforeEach
    void setUp() throws Exception {
        login();
        ai = createAI();
        clock("2026-12-26T12:00");
        mira = persona("Mira");
        chat = privateChats.open(mira, profiles.preferred());
        wakes.setRandom(() -> 0L);
        director.setRandom(() -> 0L);
        watching = newMessages.watch(currentUser.getId(), told::add);
    }

    @AfterEach
    void tearDown() {
        watching.unregister();
        wakes.setRandom(RandomGenerator.getDefault());
        director.setRandom(RandomGenerator.getDefault());
        AppClock.reset();
    }

    private PersonaCard persona(String name) throws Exception {
        PersonaCard card = cards.create(name, null);
        joiService.update(card.getJoi(), joi -> joi.setChatModel(ai.getId()));
        return cards.findForUser(card.getUuid());
    }

    private void clock(String local) {
        now = LocalDateTime.parse(local).atZone(ZONE).toInstant();
        AppClock.set(Clock.fixed(now, ZONE));
    }

    private void later(int minutes) {
        now = now.plus(Duration.ofMinutes(minutes));
        AppClock.set(Clock.fixed(now, ZONE));
    }

    /** Every hour to the minute, quiet from 22 to 8. */
    private static WakeSettings hourly(int most) {
        return new WakeSettings(true, 60, 60, 22 * 60, 8 * 60, most, ZONE.getId());
    }

    private Instant next(WakesUp of) throws Exception {
        var at = wakeStore.find(of).getWakesAt();
        return at == null ? null : at.toInstant();
    }

    private void check() throws Exception {
        wakes.check().get(20, TimeUnit.SECONDS);
        long until = System.currentTimeMillis() + 20_000;
        for (GroupChat group : groupChats.findChats()) {
            while (talk.busy(group)) {
                assertThat(System.currentTimeMillis()).isLessThan(until);
                Thread.sleep(10);
            }
        }
    }

    private void say(String text, String answer) throws Exception {
        llm.enqueue(MockLLMResponse.text(answer));
        chatService.chat(joiService.find(mira.getJoi().getId()), new TurnInput(text, null, false, false).in(chat.getConversation()), null).get(20, TimeUnit.SECONDS);
    }

    private List<String> replies() throws Exception {
        return chatMessageService.findLatest(mira.getJoi(), chat.getConversation(), 50).stream().map(ChatMessage::getResponse).toList();
    }

    private int requests() {
        return llm.getCompletionRequests().size();
    }

    @Test
    void sheWritesWhenHerTimeHasCome() throws Exception {
        say("Hello", "Hi.");
        assertThat(llm.getCompletionRequests().getLast().getBody().get("tools").toString()).doesNotContain("stay_silent");
        wakes.save(chat, hourly(2));
        assertThat(next(chat)).isEqualTo(now.plusSeconds(3600));
        told.clear();
        later(59);
        check();
        assertThat(replies()).containsExactly("Hi.");

        later(1);
        llm.enqueue(MockLLMResponse.text("The storm is over."));
        check();
        assertThat(replies()).containsExactly("Hi.", "The storm is over.");
        var request = llm.getCompletionRequests().getLast();
        assertThat(request.getLastMessage().content()).contains("about an hour since the last message", "stay silent", "reads what you write here").doesNotContain("has not answered", "2026", "group chat");
        assertThat(request.getBody().get("tools").toString()).contains("stay_silent");
        assertThat(told).singleElement().satisfies(message -> {
            assertThat(message.woke()).isTrue();
            assertThat(message.who()).isEqualTo("Mira");
            assertThat(message.chat()).isEqualTo(chat.getUuid());
        });
        assertThat(privateChats.countUnread()).containsEntry(mira.getJoi().getId(), 1L);
        assertThat(next(chat)).as("the next one").isEqualTo(now.plusSeconds(3600));
    }

    @Test
    void sheStopsWithoutAnAnswerAndBeginsAgainWithOne() throws Exception {
        wakes.save(chat, hourly(2));
        for (String text : List.of("One.", "Two.")) {
            later(60);
            llm.enqueue(MockLLMResponse.text(text));
            check();
        }
        assertThat(llm.getCompletionRequests().getLast().getLastMessage().content()).contains("has not answered", "don't press");
        int asked = requests();
        for (int i = 0; i < 3; i++) {
            later(60);
            check();
        }
        assertThat(replies()).containsExactly("One.", "Two.");
        assertThat(requests()).isEqualTo(asked);
        assertThat(next(chat)).isNull();

        say("Sorry, I was away", "There you are.");
        assertThat(next(chat)).isEqualTo(now.plusSeconds(3600));
        // taken back, she is where she was
        privateChats.undo(chat);
        assertThat(next(chat)).isNull();
        wakes.save(chat, hourly(3));
        assertThat(next(chat)).isNotNull();
        wakes.save(chat, WakeSettings.OFF);
        assertThat(next(chat)).isNull();
    }

    @Test
    void whatTheUserWritesPutsItOff() throws Exception {
        wakes.save(chat, hourly(2));
        later(50);
        say("Hello", "Hi.");
        assertThat(next(chat)).isEqualTo(now.plusSeconds(3600));
        later(10);
        check();
        assertThat(replies()).containsExactly("Hi.");
    }

    @Test
    void sheMaySayNothing() throws Exception {
        wakes.save(chat, hourly(2));
        for (int i = 0; i < 4; i++) {
            later(60);
            llm.enqueue(SILENT);
            check();
        }
        // silence counts too: an empty chat comes to rest
        assertThat(replies()).containsExactly("", "");
        assertThat(privateChats.countUnread()).isEmpty();
        assertThat(told).isEmpty();
        llm.reset();
        // whoever is written to answers
        llm.enqueue(SILENT, MockLLMResponse.text("Yes?"));
        chatService.chat(joiService.find(mira.getJoi().getId()), new TurnInput("Mira?", null, false, false).in(chat.getConversation()), null).get(20, TimeUnit.SECONDS);
        assertThat(replies().getLast()).isEqualTo("Yes?");
    }

    @Test
    void whatWasMissedIsOneAndNeverTwice() throws Exception {
        wakes.save(chat, hourly(5));
        // the server was down for a day
        later(24 * 60);
        llm.enqueue(MockLLMResponse.text("Long time."), MockLLMResponse.text("Not this one."));
        var first = wakes.check();
        var second = wakes.check();
        first.get(20, TimeUnit.SECONDS);
        second.get(20, TimeUnit.SECONDS);
        assertThat(replies()).containsExactly("Long time.");
        assertThat(next(chat)).isEqualTo(now.plusSeconds(3600));

        // a turn that fails is not tried again at once: the next time was stored before it
        later(60);
        llm.reset();
        llm.enqueue(MockLLMResponse.error(400, "no"));
        check();
        assertThat(replies()).containsExactly("Long time.");
        assertThat(next(chat)).isEqualTo(now.plusSeconds(3600));
    }

    @Test
    void sheIsQuietAtNight() throws Exception {
        clock("2026-12-26T21:30");
        wakes.save(chat, hourly(5));
        Instant morning = LocalDateTime.parse("2026-12-27T08:00").atZone(ZONE).toInstant();
        assertThat(next(chat)).isEqualTo(morning);
        // due at noon, but the server starts at night
        clock("2026-12-26T11:00");
        wakes.save(chat, hourly(5));
        clock("2026-12-27T02:00");
        check();
        assertThat(replies()).isEmpty();
        assertThat(next(chat)).isEqualTo(morning);
        clock("2026-12-27T08:00");
        llm.enqueue(MockLLMResponse.text("Good morning."));
        check();
        assertThat(replies()).containsExactly("Good morning.");
    }

    @Test
    void someoneWritesInAGroupChat() throws Exception {
        PersonaCard bram = persona("Bram");
        GroupChat table = new GroupChat();
        table.setName("The table");
        table.setProfile(profiles.preferred());
        table.setMostLines(2);
        table = groupChats.create(table, List.of(mira, bram));
        wakes.save(table, hourly(1));
        GroupChat old = groupChats.findForUser(table.getUuid());
        later(60);
        llm.enqueue(MockLLMResponse.text("Is anyone awake?"), MockLLMResponse.text("I am."));
        check();
        List<String> lines = new ArrayList<>();
        for (GroupLine line : groupChats.findLatest(table, 10)) {
            if (line.getKind() == GroupLineKind.PERSONA) {
                lines.add(line.getName() + ": " + line.getText() + " " + line.getWoke());
            }
        }
        assertThat(lines).containsExactly("Mira: Is anyone awake? true", "Bram: I am. null");
        assertThat(llm.getCompletionRequests().get(0).getLastMessage().content()).contains("You think of the group chat on your own").doesNotContain("Nobody has said anything since", "reads what you write here");
        assertThat(llm.getCompletionRequests().get(1).getLastMessage().content()).contains("Mira: Is anyone awake?").doesNotContain("on your own");
        assertThat(told).extracting(NewMessage::where).containsExactly("The table", "The table");
        assertThat(told).extracting(NewMessage::woke).containsExactly(true, false);

        // once without an answer was the limit
        later(60);
        check();
        assertThat(next(table)).isNull();
        // a dialog that was open meanwhile does not bring the old time back
        old.setName("The round table");
        groupChats.save(old);
        assertThat(next(table)).isNull();
        assertThat(wakes.settings(table)).isEqualTo(hourly(1));

        llm.reset();
        llm.enqueue(MockLLMResponse.text("Hello!"), SILENT);
        talk.say(table, "Good evening", List.of(), List.of());
        assertThat(next(table)).isEqualTo(now.plusSeconds(3600));
        check();
        // the one who spoke last may be the one who writes, and one who has nothing to say leaves the chat at rest
        later(60);
        int before = groupChats.findLatest(table, 50).size();
        llm.reset();
        llm.enqueue(SILENT, MockLLMResponse.text("Not this one."));
        check();
        assertThat(groupChats.findLatest(table, 50)).hasSize(before + 1).last().satisfies(line -> assertThat(line.getKind()).isEqualTo(GroupLineKind.SILENT));
    }

    @Test
    void aDeletedChatIsLeftAlone() throws Exception {
        wakes.save(chat, hourly(2));
        cards.deletePersona(mira);
        later(60);
        assertThat(wakeStore.findDue()).isEmpty();
    }
}
