package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.SummarizerService;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.joi.domain.model.impl.Summary;
import com.github.enerccio.joi.domain.service.SummaryService;
import com.github.enerccio.llm.commons.utils.AppClock;
import com.github.enerccio.spicychat.chat.Categories;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.chat.PrivateTalk;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.*;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** The categories of a world that a persona fills in: when she is told, and when they are open again. */
class CategoriesTest extends PlatformTestBase {

    private static final String NAMED = "===== WHAT CHANGES WITH YOU =====";
    private static final String TOLD = "(How it stands with you now";

    @Autowired
    private Categories categories;
    @Autowired
    private PersonaGroupService groups;
    @Autowired
    private SummaryService summaries;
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
    private ChatMessageService messages;
    @Autowired
    private SummarizerService summarizerService;

    private AI ai;
    private PersonaGroup house;
    private PersonaCard mira;
    private PrivateChat alex;

    @BeforeEach
    void setUp() throws Exception {
        login();
        ai = createAI();
        house = groups.create("House", null);
        house.setCategories(List.of(new NamedText("Location", "where you are right now"), new NamedText("Drink", "")));
        house = groups.save(house);
        mira = persona("Mira");
        alex = chat("Alex");
    }

    private PersonaCard persona(String name) throws Exception {
        PersonaCard card = cards.create(name, house);
        joiService.update(card.getJoi(), joi -> joi.setChatModel(ai.getId()));
        return cards.findForUser(card.getUuid());
    }

    private PrivateChat chat(String name) throws Exception {
        UserProfile profile = new UserProfile();
        profile.setName(name);
        return chats.open(mira, profiles.save(profile));
    }

    private ChatMessage say(PrivateChat chat, String text, MockLLMResponse... answers) throws Exception {
        llm.enqueue(answers);
        CompletableFuture<String> over = new CompletableFuture<>();
        privateTalk.say(chat, text, List.of(), List.of(), (_, why) -> over.complete(String.valueOf(why)));
        assertThat(over.get(30, TimeUnit.SECONDS)).isEqualTo("null");
        return messages.findLatest(mira.getJoi(), chat.getConversation(), 1).getLast();
    }

    @AfterEach
    void clock() {
        AppClock.reset();
    }

    private static MockLLMResponse sets(String words, String category, String value) {
        return MockLLMResponse.text(words).andToolCall("set_category", "{\"category\":\"" + category + "\",\"value\":\"" + value + "\"}");
    }

    private String prompt() {
        return llm.getCompletionRequests().getLast().getPromptText();
    }

    private String raw() {
        return llm.getCompletionRequests().getLast().getRawBody();
    }

    private String now(String category) throws Exception {
        return categories.filled(joiService.find(mira.getJoi().getId()), alex.getConversation()).stream().filter(one -> one.name().equals(category)).findFirst().orElseThrow().text();
    }

    /** A summary of the chat up to the message, or of the whole day. */
    private void summary(ChatMessage message, boolean day) throws Exception {
        Summary summary = new Summary();
        summary.setJoi(mira.getJoi());
        summary.setConversation(alex.getConversation());
        summary.setCoverFrom(new Date(message.getSentAt().getTime() - 60_000));
        summary.setCoverTo(new Date(System.currentTimeMillis() + (day ? 60_000 : 0)));
        summary.setPartial(!day);
        summary.setSummary("They talked.");
        summaries.save(summary);
    }

    private static void later(Duration by) {
        AppClock.set(Clock.offset(Clock.system(ZoneId.systemDefault()), by));
    }

    @Test
    void sheFillsOneInAndKnowsItFromHerCall() throws Exception {
        say(alex, "Hi", MockLLMResponse.text("Hello."));
        assertThat(prompt()).contains(NAMED, "- Location: where you are right now", "- Drink").doesNotContain(TOLD);
        say(alex, "Where are you?", sets("On the pier.", "location", "on the pier"));
        assertThat(llm.getCompletionRequests()).as("her words were said: no other round").hasSize(2);
        assertThat(now("Location")).isEqualTo("on the pier");
        assertThat(now("Drink")).isNull();
        say(alex, "Nice?", MockLLMResponse.text("Windy."));
        assertThat(raw()).contains("on the pier");
        assertThat(prompt()).doesNotContain(TOLD);
    }

    @Test
    void aSummaryDuringTheTalkKeepsIt() throws Exception {
        ChatMessage set = say(alex, "Where are you?", sets("On the pier.", "Location", "on the pier"));
        Thread.sleep(5);
        summary(set, false);
        ChatMessage told = say(alex, "Still there?", MockLLMResponse.text("Yes."));
        assertThat(prompt()).as("her call is summarized").contains("Still there?", TOLD, "- Location: on the pier");
        assertThat(told.getInput()).isEqualTo("Still there?");
        String system = llm.getCompletionRequests().getLast().getPromptText();
        say(alex, "Good", MockLLMResponse.text("Yes."));
        assertThat(prompt().split(java.util.regex.Pattern.quote(TOLD), -1)).as("once, where it stood").hasSize(2);
        assertThat(system).contains(NAMED);
    }

    @Test
    void aNightOpensItAgainButNotWhileTheyTalk() throws Exception {
        ChatMessage set = say(alex, "Where are you?", sets("On the pier.", "Location", "on the pier"));
        summary(set, true);
        assertThat(now("Location")).as("midnight passed while they talk").isEqualTo("on the pier");
        later(Duration.ofHours(9));
        assertThat(now("Location")).isNull();
        say(alex, "Morning", MockLLMResponse.text("Morning."));
        assertThat(prompt()).contains(NAMED).doesNotContain(TOLD);
        assertThat(raw()).doesNotContain("on the pier");
    }

    @Test
    void theFirstMessageAfterANightFindsItOpen() throws Exception {
        ChatMessage set = say(alex, "Where are you?", sets("On the pier.", "Location", "on the pier"));
        summary(set, true);
        later(Duration.ofHours(9));
        // nobody looked at the values before
        say(alex, "Morning", MockLLMResponse.text("Morning."));
        assertThat(prompt()).contains(NAMED).doesNotContain(TOLD);
        assertThat(now("Location")).isNull();
    }

    @Test
    void aPauseWithoutANightKeepsIt() throws Exception {
        ChatMessage set = say(alex, "Where are you?", sets("On the pier.", "Location", "on the pier"));
        Thread.sleep(5);
        summary(set, false);
        later(Duration.ofHours(3));
        assertThat(now("Location")).isEqualTo("on the pier");
    }

    @Test
    void undoBringsTheOneBeforeBack() throws Exception {
        say(alex, "Where are you?", sets("On the pier.", "Location", "on the pier"));
        say(alex, "And now?", sets("In the kitchen.", "Location", "in the kitchen"));
        assertThat(now("Location")).isEqualTo("in the kitchen");
        chats.undo(alex);
        assertThat(now("Location")).isEqualTo("on the pier");
        chats.undo(alex);
        assertThat(now("Location")).isNull();
    }

    @Test
    void whatTheUserChangesSheIsTold() throws Exception {
        say(alex, "Where are you?", sets("On the pier.", "Location", "on the pier"));
        categories.change(alex.getConversation(), "Location", " in  the tower ");
        say(alex, "Sure?", MockLLMResponse.text("Yes."));
        assertThat(prompt()).contains(TOLD, "- Location: in the tower");
        categories.change(alex.getConversation(), "Location", "");
        assertThat(now("Location")).isNull();
        say(alex, "Hm", MockLLMResponse.text("Yes."));
        assertThat(prompt()).contains("- Location: (open again)");
    }

    @Test
    void anUnknownOneIsRefusedAndWithoutAnyThereIsNoFunction() throws Exception {
        say(alex, "Mood?", sets("Hm.", "Shoes", "red"), MockLLMResponse.text("Well."));
        assertThat(raw()).contains("There is no such category, only: Location, Drink");
        house.setCategories(List.of());
        groups.save(house);
        say(alex, "Hi", MockLLMResponse.text("Hello."));
        assertThat(raw()).doesNotContain("\"set_category\"");
        assertThat(prompt()).doesNotContain(NAMED);
    }

    @Test
    void theNearestGroupSaysWhatItIsAbout() throws Exception {
        PersonaGroup room = groups.create("Room", house);
        room.setCategories(List.of(new NamedText("location", "the corner of the room")));
        room = groups.save(room);
        assertThat(groups.world(room).categories().values()).extracting(one -> one.name() + "|" + one.text()).containsExactly("location|the corner of the room", "Drink|");
    }

    @Test
    void eachChatHasItsOwnAndAGroupChatToo() throws Exception {
        say(alex, "Where are you?", sets("On the pier.", "Location", "on the pier"));
        PrivateChat kim = chat("Kim");
        assertThat(categories.filled(mira.getJoi(), kim.getConversation())).extracting(Categories.Filled::text).containsOnlyNulls();
        PersonaCard bram = persona("Bram");
        GroupChat made = new GroupChat();
        made.setName("The table");
        made.setProfile(alex.getProfile());
        made.setChoice(SpeakerChoice.RULES);
        made.setMostLines(1);
        GroupChat group = groupChats.create(made, List.of(mira, bram));
        llm.enqueue(sets("At the table.", "Location", "at the table"));
        talk.say(group, "Mira, where are you?", List.of(), List.of());
        long until = System.currentTimeMillis() + 20_000;
        while (talk.busy(group)) {
            assertThat(System.currentTimeMillis()).isLessThan(until);
            Thread.sleep(10);
        }
        GroupMember member = groupChats.members(group).stream().filter(one -> one.getConversation().getJoi().getId().equals(mira.getJoi().getId())).findFirst().orElseThrow();
        assertThat(categories.filled(mira.getJoi(), member.getConversation()).getFirst().text()).isEqualTo("at the table");
        assertThat(now("Location")).isEqualTo("on the pier");
        talk.undo(group);
        assertThat(categories.filled(mira.getJoi(), member.getConversation()).getFirst().text()).isNull();
    }
}
