package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.SummarizerService;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.chat.PrivateTalk;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.*;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What a persona makes up about herself: where each of her chats has it, and when it goes. */
class LoreTest extends PlatformTestBase {

    private static final String MOTHER = "My mother is called Ilse.";
    private static final String SETTLED = "===== WHAT ELSE IS TRUE ABOUT YOU =====";
    private static final String FRESH = "(True about you or your world since you last wrote here";

    @Autowired
    private PersonaLoreService lore;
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
    private PersonaCard mira;
    private PrivateChat alex;
    private PrivateChat sam;

    @BeforeEach
    void setUp() throws Exception {
        login();
        ai = createAI();
        mira = persona("Mira");
        alex = chat("Alex");
        sam = chat("Sam");
    }

    private PersonaCard persona(String name) throws Exception {
        PersonaCard card = cards.create(name, null);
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

    private static MockLLMResponse makesUp(String words, String fact) {
        return MockLLMResponse.text(words).andToolCall("add_lore", "{\"fact\":\"" + fact + "\"}");
    }

    private String prompt() {
        return llm.getCompletionRequests().getLast().getPromptText();
    }

    private static int count(String text, String part) {
        return text.split(Pattern.quote(part), -1).length - 1;
    }

    private List<String> facts() throws Exception {
        return lore.findAllOf(mira.getJoi()).stream().map(PersonaLore::getText).toList();
    }

    @Test
    void sheWritesItDownAndHerOtherChatsAreToldOnce() throws Exception {
        say(sam, "Hi", MockLLMResponse.text("Hello."));
        ChatMessage made = say(alex, "What is your mother called?", makesUp("Ilse.", MOTHER));
        assertThat(llm.getCompletionRequests()).as("her words were said: no other round").hasSize(2);
        assertThat(facts()).containsExactly(MOTHER);
        assertThat(lore.findAllOf(mira.getJoi()).getFirst().getMessage().getId()).isEqualTo(made.getId());

        say(alex, "And your father?", MockLLMResponse.text("Never met him."));
        assertThat(llm.getCompletionRequests().getLast().getRawBody()).as("here she has her call").contains(MOTHER);
        assertThat(prompt()).doesNotContain(FRESH, SETTLED);

        ChatMessage told = say(sam, "How are you?", MockLLMResponse.text("Fine."));
        assertThat(prompt()).contains("How are you?", FRESH, "- " + MOTHER).doesNotContain(SETTLED);
        assertThat(told.getInput()).as("what the user sees they said").isEqualTo("How are you?");
        assertThat(told.getAddition()).contains(MOTHER);
        say(sam, "Good", MockLLMResponse.text("Yes."));
        assertThat(count(prompt(), FRESH)).as("once, where it stood").isEqualTo(1);

        // a chat that begins now has it settled
        say(chat("Kim"), "Hi", MockLLMResponse.text("Hello."));
        assertThat(prompt()).contains(SETTLED, "- " + MOTHER).doesNotContain(FRESH);
    }

    @Test
    void aSummarySettlesIt() throws Exception {
        ChatMessage made = say(alex, "What is your mother called?", makesUp("Ilse.", MOTHER));
        llm.enqueue(MockLLMResponse.text("They talked about her family."));
        Joi joi = joiService.find(mira.getJoi().getId());
        summarizerService.summarize(joi, made);
        long until = System.currentTimeMillis() + 20_000;
        while (summarizerService.prompt(joi, alex.getConversation(), false) == null) {
            assertThat(System.currentTimeMillis()).isLessThan(until);
            Thread.sleep(20);
        }
        say(alex, "Hello again", MockLLMResponse.text("Hello."), MockLLMResponse.text("Hello."));
        assertThat(prompt()).contains(SETTLED, "- " + MOTHER).doesNotContain(FRESH);
        assertThat(count(prompt(), MOTHER)).as("her call is summarized").isEqualTo(1);
    }

    @Test
    void itGoesWithWhatIsTakenBack() throws Exception {
        ChatMessage before = say(alex, "Hi", MockLLMResponse.text("Hello."));
        say(alex, "What is your mother called?", makesUp("Ilse.", MOTHER));
        chats.undo(alex);
        assertThat(facts()).isEmpty();

        say(alex, "Your mother?", makesUp("Ilse.", MOTHER));
        say(alex, "Your street?", makesUp("Rope Lane.", "I grew up in Rope Lane."));
        PersonaLore first = lore.findAllOf(mira.getJoi()).getFirst();
        assertThat(lore.change(first.getUuid(), " My mother is  called Greta. ").getMessage()).isNull();
        chats.rollBackTo(before);
        assertThat(facts()).as("what the user wrote stays").containsExactly("My mother is called Greta.");
        assertThatThrownBy(() -> lore.change(first.getUuid(), " ")).isInstanceOf(IllegalArgumentException.class);
        assertThat(lore.change("gone", "x")).isNull();
    }

    @Test
    void whatTheUserChangedIsToldInTheSameChat() throws Exception {
        say(alex, "Your mother?", makesUp("Ilse.", MOTHER));
        lore.change(lore.findAllOf(mira.getJoi()).getFirst().getUuid(), "My mother is called Greta.");
        say(alex, "What was her name?", MockLLMResponse.text("Greta."));
        assertThat(prompt()).contains(FRESH, "- My mother is called Greta.");
    }

    @Test
    void whatIsNoFactIsRefused() throws Exception {
        say(alex, "Your mother?", makesUp("Ilse.", MOTHER));
        say(alex, "Again?", makesUp("Ilse!", MOTHER.toUpperCase()));
        say(alex, "Hm?", makesUp("Oh.", " "), MockLLMResponse.text("Nothing."));
        say(alex, "All?", makesUp("Well.", "x".repeat(PersonaLoreService.LONGEST + 1)), MockLLMResponse.text("No."));
        assertThat(facts()).containsExactly(MOTHER);
    }

    @Test
    void onlyWhoMayMakesThingsUp() throws Exception {
        say(alex, "Your mother?", makesUp("Ilse.", MOTHER));
        assertThat(llm.getCompletionRequests().getLast().getRawBody()).contains("\"add_lore\"");
        assertThat(prompt()).contains("write it down with add_lore");
        PersonaCard card = cards.findForUser(mira.getUuid());
        card.setAbility(Ability.LORE, false);
        cards.save(card);
        say(chat("Kim"), "Hi", MockLLMResponse.text("Hello."));
        assertThat(llm.getCompletionRequests().getLast().getRawBody()).doesNotContain("\"add_lore\"");
        assertThat(prompt()).as("what is true stays true").contains(SETTLED, MOTHER).doesNotContain("with add_lore");
    }

    @Test
    void inAGroupChatToo() throws Exception {
        PersonaCard bram = persona("Bram");
        GroupChat made = new GroupChat();
        made.setName("The table");
        made.setProfile(alex.getProfile());
        made.setChoice(SpeakerChoice.RULES);
        made.setMostLines(1);
        GroupChat group = groupChats.create(made, List.of(mira, bram));
        say(alex, "Hi", MockLLMResponse.text("Hello."));
        llm.enqueue(makesUp("Ilse.", MOTHER));
        talk.say(group, "Mira, your mother's name?", List.of(), List.of());
        long until = System.currentTimeMillis() + 20_000;
        while (talk.busy(group)) {
            assertThat(System.currentTimeMillis()).isLessThan(until);
            Thread.sleep(10);
        }
        assertThat(facts()).containsExactly(MOTHER);
        assertThat(lore.findAllOf(bram.getJoi())).isEmpty();
        say(alex, "And now?", MockLLMResponse.text("Yes."));
        assertThat(prompt()).contains(MOTHER);
        talk.undo(group);
        assertThat(facts()).isEmpty();
    }
}
