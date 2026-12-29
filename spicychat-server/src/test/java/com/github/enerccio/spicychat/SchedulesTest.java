package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.joi.domain.persona.MoodSetting;
import com.github.enerccio.joi.domain.persona.Mood;
import java.util.Map;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.llm.commons.utils.AppClock;
import com.github.enerccio.spicychat.chat.Schedules;
import com.github.enerccio.spicychat.chat.Categories;
import com.github.enerccio.spicychat.chat.PrivateTalk;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.schedule.Timetable;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What a persona is told of her schedule and of the real time, and where the schedule puts her. 2026-12-28 is a Monday. */
class SchedulesTest extends PlatformTestBase {

    private static final ZoneId ZONE = ZoneId.of("Europe/Prague");
    private static final String PLAN = "Still planned for you today:";
    private static final String SOON = "This begins in ";
    private static final String BEGINS = "This begins now";
    private static final String OVER = "Over since you last wrote:";

    @Autowired
    private Categories categories;
    @Autowired
    private PersonaCardService cards;
    @Autowired
    private UserProfileService profiles;
    @Autowired
    private PrivateChatService chats;
    @Autowired
    private PrivateTalk privateTalk;
    @Autowired
    private JoiService joiService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private ChatMessageService messages;

    private PersonaCard mira;
    private PrivateChat alex;

    @BeforeEach
    void setUp() throws Exception {
        login();
        at("2026-12-28T08:00");
        long ai = createAI().getId();
        mira = cards.create("Mira", null);
        joiService.update(mira.getJoi(), joi -> joi.setChatModel(ai));
        mira = cards.findForUser(mira.getUuid());
        mira.setFirstMessage("Morning!");
        mira.setSchedule(Timetable.parse("Mon-Fri 09:00-17:00 | Work with {{user}}'s files | the archive\nMon 18:00-19:30 | Training | the gym"));
        mira.setScheduled(true);
        mira = cards.save(mira);
        UserProfile profile = new UserProfile();
        profile.setName("Alex");
        alex = chats.open(mira, profiles.save(profile));
    }

    @AfterEach
    void clock() {
        AppClock.reset();
    }

    private static void at(String time) {
        // it goes on, as the order of the messages goes by their time
        AppClock.set(Clock.offset(Clock.system(ZONE), Duration.between(Clock.systemUTC().instant(), LocalDateTime.parse(time).atZone(ZONE).toInstant())));
    }

    private ChatMessage say(String time, MockLLMResponse... answers) throws Exception {
        at(time);
        llm.enqueue(answers.length == 0 ? new MockLLMResponse[]{MockLLMResponse.text("Yes.")} : answers);
        CompletableFuture<String> over = new CompletableFuture<>();
        privateTalk.say(alex, "Hi at " + time, List.of(), List.of(), (_, why) -> over.complete(String.valueOf(why)));
        assertThat(over.get(30, TimeUnit.SECONDS)).isEqualTo("null");
        return messages.findLatest(mira.getJoi(), alex.getConversation(), 1).getLast();
    }

    private String place() throws Exception {
        return categories.filled(joiService.find(mira.getJoi().getId()), alex.getConversation()).stream().filter(one -> one.name().equals("Location")).findFirst().orElseThrow().text();
    }

    private String system() {
        return llm.getCompletionRequests().getLast().getPromptText().split("Hi at")[0];
    }

    @Test
    void aTalkStartsWhereTheScheduleHasHer() throws Exception {
        at("2026-12-28T10:00");
        assertThat(place()).as("the page shows it before the first word").isEqualTo("the archive");
        ChatMessage told = say("2026-12-28T10:00");
        assertThat(told.getAddition()).contains("- Location: the archive", PLAN, "- 09:00 to 17:00: Work with Alex's files (the archive) (now)", "- 18:00 to 19:30: Training (the gym)")
                .doesNotContain(SOON, BEGINS, OVER);
        assertThat(system()).contains("===== YOUR SCHEDULE =====", "- Location: where you are right now", "You know no other dates").doesNotContain("Your whole week", "Mon-Fri");
        assertThat(told.getInput()).isEqualTo("Hi at 2026-12-28T10:00");
        assertThat(say("2026-12-28T10:05").getAddition()).as("told once").isNull();
    }

    @Test
    void sheHearsOfWhatComesHalfAnHourBeforeAndWhenItBeginsAndEnds() throws Exception {
        assertThat(say("2026-12-28T08:20").getAddition()).contains(PLAN).doesNotContain(SOON);
        assertThat(place()).isNull();
        assertThat(say("2026-12-28T08:35").getAddition()).contains(SOON + "25 minutes", "09:00 to 17:00: Work").doesNotContain(PLAN, BEGINS);
        assertThat(say("2026-12-28T08:50").getAddition()).as("told once").isNull();
        ChatMessage begun = say("2026-12-28T09:02");
        assertThat(begun.getAddition()).contains(BEGINS).doesNotContain(SOON, PLAN);
        assertThat(place()).as("during a talk she goes there herself").isNull();
        // taken back, it is told again
        chats.undo(alex);
        assertThat(say("2026-12-28T09:03").getAddition()).contains(BEGINS);

        say("2026-12-28T16:50", MockLLMResponse.text("At my desk.").andToolCall("set_category", "{\"category\":\"Location\",\"value\":\"my desk\"}"));
        assertThat(place()).isEqualTo("my desk");
        assertThat(say("2026-12-28T17:10").getAddition()).contains(OVER + " Work with Alex's files").doesNotContain(PLAN, SOON);
        assertThat(place()).isEqualTo("my desk");
    }

    @Test
    void whatIsNewerThanThePlanStaysAndWhatIsOverIsOpen() throws Exception {
        say("2026-12-28T10:00", MockLLMResponse.text("Out for coffee.").andToolCall("set_category", "{\"category\":\"Location\",\"value\":\"a cafe\"}"));
        say("2026-12-28T12:00");
        assertThat(place()).isEqualTo("a cafe");
        assertThat(say("2026-12-28T21:00").getAddition()).as("nothing is planned any more").contains("- Location: (open again)").doesNotContain(PLAN);
        assertThat(place()).isNull();
    }

    @Test
    void withoutAScheduleNothingIsSaid() throws Exception {
        mira = cards.findForUser(mira.getUuid());
        mira.setScheduled(false);
        cards.save(mira);
        assertThat(say("2026-12-28T10:00").getAddition()).isNull();
        assertThat(system()).doesNotContain("YOUR SCHEDULE", "set_category", "WHAT CHANGES WITH YOU");
        assertThat(cards.findForUser(mira.getUuid()).getSchedule()).as("it is kept").hasSize(2);
    }

    @Test
    void herCardSaysWhatSheDoesNow() throws Exception {
        at("2026-12-28T10:00");
        assertThat(Schedules.now(mira, "Mira")).isEqualTo("Work with you's files · the archive");
        at("2026-12-28T17:30");
        assertThat(Schedules.now(mira, "Mira")).as("nothing is planned").isNull();
        at("2026-12-28T18:00");
        assertThat(Schedules.now(mira, "Mira")).isEqualTo("Training · the gym");
        mira.setTimeZone("Asia/Tokyo");
        mira = cards.save(mira);
        assertThat(Schedules.now(mira, "Mira")).as("the same moment").isEqualTo("Training · the gym");
        mira.setScheduled(false);
        assertThat(Schedules.now(mira, "Mira")).as("switched off").isNull();
    }

    @Test
    void withATimeZoneSheIsToldTheRealTimeWithEachMessage() throws Exception {
        mira = cards.findForUser(mira.getUuid());
        mira.setTimeZone("Asia/Tokyo");
        cards.save(mira);
        assertThat(say("2026-12-28T10:00").getAddition()).contains("(Where you are it is Monday, 28 December 2026, 18:00.)", "- 17:00 to 01:00: Work");
        assertThat(system()).contains("Your whole week:\nMon-Fri 17:00-01:00 | Work with Alex's files | the archive", "by the clock of Alex").doesNotContain("You know no other dates");
        String first = llm.getCompletionRequests().getLast().getPromptText();
        assertThat(say("2026-12-28T10:01").getAddition()).isEqualTo("(Where you are it is Monday, 28 December 2026, 18:01.)");
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).as("the cache holds").startsWith(first);

        mira = cards.findForUser(mira.getUuid());
        assertThat(Timetable.text(mira.getSchedule())).as("kept in her time").startsWith("Mon-Fri 17:00-01:00 | Work");
        // the clocks of the server go forward an hour, those in Tokyo stay
        assertThat(say("2027-07-05T10:30").getAddition()).contains("Monday, 5 July 2027, 17:30", "- 17:00 to 01:00: Work");
        mira = cards.findForUser(mira.getUuid());
        mira.setTimeZone(null);
        mira = cards.save(mira);
        assertThat(Timetable.text(mira.getSchedule())).as("the server's time in summer").startsWith("Mon-Fri 10:00-18:00 | Work");

        PersonaCard wrong = cards.findForUser(mira.getUuid());
        wrong.setTimeZone("Mars/Olympus");
        assertThatThrownBy(() -> cards.save(wrong)).isInstanceOf(IllegalArgumentException.class);
    }

    private String mood() throws Exception {
        return joiService.find(mira.getJoi().getId()).getMood();
    }

    /** Moods of which only one can be rolled, so that the roll is known. */
    private void moods(int entry, String mood) throws Exception {
        mira = cards.findForUser(mira.getUuid());
        mira.getSchedule().get(entry).setMoods(Map.of(mood, 1));
        mira = cards.save(mira);
    }

    @Test
    void herMoodIsRolledAfterARestByWhatShePlans() throws Exception {
        for (Mood mood : personaService.moods()) {
            MoodSetting setting = new MoodSetting(mood.key());
            setting.setWeight(mood.key().equals("happy") ? 1 : 0);
            personaService.saveMood(setting);
        }
        moods(0, "focused");
        moods(1, "playful");
        ChatMessage first = say("2026-12-28T08:05");
        assertThat(mood()).as("nothing is planned").isEqualTo("happy");
        assertThat(first.getMood()).isEqualTo("happy");
        say("2026-12-28T09:30");
        assertThat(mood()).as("in the middle of a talk").isEqualTo("happy");
        assertThat(say("2026-12-28T11:40").getMood()).as("two hours of rest, at work").isEqualTo("focused");
        say("2026-12-28T13:00");
        assertThat(mood()).isEqualTo("focused");
        say("2026-12-28T17:30");
        assertThat(mood()).as("the weights of any time").isEqualTo("happy");

        // one the user chose since the last talk stays
        at("2026-12-28T18:10");
        joiService.saveMood(joiService.find(mira.getJoi().getId()), "grumpy", AppClock.now());
        say("2026-12-28T19:40");
        assertThat(mood()).isEqualTo("grumpy");

        // a mood that is gone is not rolled
        moods(0, "gone");
        say("2026-12-29T10:00");
        assertThat(mood()).isEqualTo("happy");
        moods(0, "focused");
        mira.setScheduled(false);
        mira = cards.save(mira);
        say("2026-12-29T14:00");
        assertThat(mood()).as("switched off").isEqualTo("happy");
    }

    @Test
    void aTalkInAnotherChatIsNoRest() throws Exception {
        moods(0, "focused");
        moods(1, "playful");
        UserProfile profile = new UserProfile();
        profile.setName("Sam");
        PrivateChat sam = chats.open(mira, profiles.save(profile));
        PrivateChat alexs = alex;
        say("2026-12-28T16:00");
        assertThat(mood()).isEqualTo("focused");
        alex = sam;
        say("2026-12-28T17:30");
        alex = alexs;
        say("2026-12-28T18:30");
        assertThat(mood()).as("she talked with Sam an hour ago").isEqualTo("focused");
    }
}
