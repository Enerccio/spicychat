package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.chat.PrivateTalk;
import com.github.enerccio.spicychat.chat.ReactionAnswers;
import com.github.enerccio.spicychat.chat.Reactions;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.*;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Messages tagged with an emoji: by a persona, by the user, what each is told, and where the medium has it. */
class ReactionsTest extends PlatformTestBase {

    @Autowired
    private Reactions reactions;
    @Autowired
    private ReactionAnswers answers;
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
    private ChatMediumService media;
    @Autowired
    private JoiService joiService;
    @Autowired
    private ChatMessageService messages;

    private AI ai;
    private PersonaCard mira;
    private PrivateChat chat;

    @BeforeEach
    void setUp() throws Exception {
        login();
        ai = createAI();
        mira = persona("Mira");
        UserProfile alex = new UserProfile();
        alex.setName("Alex");
        chat = chats.open(mira, profiles.save(alex));
    }

    private PersonaCard persona(String name) throws Exception {
        PersonaCard card = cards.create(name, null);
        joiService.update(card.getJoi(), joi -> joi.setChatModel(ai.getId()));
        return cards.findForUser(card.getUuid());
    }

    private ChatMessage say(String text, MockLLMResponse... answers) throws Exception {
        llm.enqueue(answers);
        CompletableFuture<String> over = new CompletableFuture<>();
        privateTalk.say(chat, text, List.of(), List.of(), (_, why) -> over.complete(String.valueOf(why)));
        assertThat(over.get(30, TimeUnit.SECONDS)).isEqualTo("null");
        return last();
    }

    private ChatMessage last() throws Exception {
        return messages.findLatest(mira.getJoi(), chat.getConversation(), 1).getLast();
    }

    private String prompt() {
        return llm.getCompletionRequests().getLast().getPromptText();
    }

    @Test
    void anEmojiIsTakenOutOfWhatTheModelWrites() {
        assertThat(Reactions.emoji("👍")).isEqualTo("👍");
        assertThat(Reactions.emoji("❤️")).isEqualTo("❤️");
        assertThat(Reactions.emoji(" 😂😂 ")).isEqualTo("😂");
        assertThat(Reactions.emoji("👩‍🚀")).isEqualTo("👩‍🚀");
        assertThat(Reactions.emoji("👍🏽 yes")).isEqualTo("👍🏽");
        assertThat(Reactions.OFFERED).allSatisfy(one -> assertThat(Reactions.emoji(one)).isEqualTo(one));
        for (String none : new String[]{null, "", "1", "#", "heart", ":heart:", "é", "日"}) {
            assertThat(Reactions.emoji(none)).as(String.valueOf(none)).isNull();
        }
    }

    @Test
    void sheTagsAMessageBesideHerWordsOrInsteadOfThem() throws Exception {
        ChatMessage with = say("I got the job!", MockLLMResponse.text("Congratulations!").andToolCall("react", "{\"emoji\":\"🎉\"}"));
        assertThat(with.getResponse()).isEqualTo("Congratulations!");
        assertThat(Reactions.onUsers(with, "Mira")).containsExactly(new Reactions.Reaction("Mira", "🎉", false));
        assertThat(llm.getCompletionRequests()).as("her words were said: no other round").hasSize(1);

        ChatMessage only = say("Good night", MockLLMResponse.toolCall("only_react", "{\"emoji\":\"❤️\"}"));
        assertThat(only.getResponse()).isEmpty();
        assertThat(Reactions.ofPersona(only)).isEqualTo("❤️");
        assertThat(llm.getCompletionRequests()).hasSize(2);

        // it went wrong: nothing stands there
        ChatMessage wrong = say("Hm", MockLLMResponse.toolCall("react", "{\"emoji\":\"smile\"}"), MockLLMResponse.text("Yes?"));
        assertThat(Reactions.ofPersona(wrong)).isNull();
        assertThat(prompt()).as("she knows what she did before").contains("Your 🎉 stands at the message.", "Your ❤️ stands at the message.");
    }

    @Test
    void aLongMessageIsNotCutThroughAnEmoji() throws Exception {
        String words = "x".repeat(79);
        for (String emoji : List.of("😂", "👨\u200D👩\u200D👧", "👍🏽", "🇨🇿")) {
            ChatMessage said = say("Hi", MockLLMResponse.text(words + emoji + " and more"));
            reactions.react(chat, said, "👍");
            say("And?", MockLLMResponse.text("Yes."));
            assertThat(prompt()).contains("\"" + words + "…\"");
            assertThat(prompt().codePoints().noneMatch(point -> point >= 0xD800 && point <= 0xDFFF || point == 0xFFFD)).as(emoji).isTrue();
        }
    }

    @Test
    void sheIsToldOnceWhatTheUserDid() throws Exception {
        ChatMessage first = say("Hi", MockLLMResponse.text("The storm's over."));
        reactions.react(chat, first, "🔥");
        reactions.react(chat, first, "👍");
        assertThat(Reactions.onHers(last(), chat.getProfile())).extracting(Reactions.Reaction::emoji).containsExactly("👍");
        String note = "(Alex tagged your message \"The storm's over.\" with the emoji 👍. That is a tag at your message, nothing Alex wrote";
        ChatMessage second = say("And now?", MockLLMResponse.text("Breakfast."));
        assertThat(prompt()).contains("And now?", note).doesNotContain("🔥");
        assertThat(second.getInput()).as("what the user sees they said").isEqualTo("And now?");
        assertThat(second.getAddition()).contains(note);
        say("Good", MockLLMResponse.text("Yes."));
        assertThat(prompt().split(java.util.regex.Pattern.quote(note), -1)).as("once, where it stood").hasSize(2);

        // the turn that told her is taken back: she is told anew
        chats.rollBackTo(first);
        say("Again", MockLLMResponse.text("Hm."));
        assertThat(prompt()).contains(note);
        // taken back
        reactions.react(chat, messages.find(first.getId()), null);
        assertThat(Reactions.ofUser(messages.find(first.getId()))).isNull();
        assertThatThrownBy(() -> reactions.react(chat, first, "no")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sheAnswersAnEmojiWhenTheUserWritesNothing() throws Exception {
        Long mine = chat.getConversation().getId();
        ChatMessage first = say("Hi", MockLLMResponse.text("The storm's over."));
        assertThat(answers.answer(chat, mine)).as("nothing to answer").isTrue();
        assertThat(llm.getCompletionRequests()).hasSize(1);

        reactions.react(chat, first, "🔥");
        llm.enqueue(MockLLMResponse.text("Right? You should have seen the waves."));
        answers.answer(chat, mine);
        ChatMessage answer = last();
        assertThat(answer.getResponse()).isEqualTo("Right? You should have seen the waves.");
        assertThat(answer.getEventKind()).isEqualTo(ReactionAnswers.KIND);
        assertThat(prompt()).contains("(Alex wrote nothing just now, but left an emoji at what you wrote:\n🔥 at \"The storm's over.\"\n").doesNotContain("nothing Alex wrote");
        answers.answer(chat, mine);
        assertThat(llm.getCompletionRequests()).as("once").hasSize(2);

        // written anew, she is told the same
        llm.enqueue(MockLLMResponse.text("Ha."));
        CompletableFuture<String> over = new CompletableFuture<>();
        privateTalk.regenerate(chat, answer, (_, why) -> over.complete(String.valueOf(why)));
        assertThat(over.get(30, TimeUnit.SECONDS)).isEqualTo("null");
        assertThat(last().getEventKind()).isEqualTo(ReactionAnswers.KIND);
        assertThat(prompt()).contains("🔥 at \"The storm's over.\"").doesNotContain("nothing Alex wrote");

        // the user wrote, or took it back: nothing is left to answer
        reactions.react(chat, last(), "👍");
        say("What waves?", MockLLMResponse.text("Big ones."));
        reactions.react(chat, last(), "😂");
        reactions.react(chat, last(), null);
        int asked = llm.getCompletionRequests().size();
        answers.answer(chat, mine);
        assertThat(llm.getCompletionRequests()).hasSize(asked);
    }

    @Test
    void theWaitIsKept() throws Exception {
        ChatMessage first = say("Hi", MockLLMResponse.text("Hello."));
        llm.enqueue(MockLLMResponse.text("So you like that."));
        try {
            answers.setWait(Duration.ofMillis(700));
            reactions.react(chat, first, "🔥");
            Thread.sleep(400);
            reactions.react(chat, first, "👍");
            Thread.sleep(400);
            assertThat(llm.getCompletionRequests()).as("the second emoji began the wait anew").hasSize(1);
            long until = System.currentTimeMillis() + 20_000;
            while (!"So you like that.".equals(last().getResponse())) {
                assertThat(System.currentTimeMillis()).isLessThan(until);
                Thread.sleep(20);
            }
            assertThat(prompt()).contains("👍 at \"Hello.\"").doesNotContain("🔥");
        } finally {
            answers.setWait(Duration.ZERO);
        }
    }

    @Test
    void theMediumDecides() throws Exception {
        ChatMessage said = say("Hi", MockLLMResponse.text("Hello."));
        assertThat(llm.getCompletionRequests().getLast().getRawBody()).contains("\"react\"", "\"only_react\"");
        mira = cards.findForUser(mira.getUuid());
        mira.setMedium("letters");
        mira = cards.save(mira);
        say("Dear Mira", MockLLMResponse.text("Dear Alex."));
        assertThat(llm.getCompletionRequests().getLast().getRawBody()).doesNotContain("\"react\"", "\"only_react\"");
        assertThatThrownBy(() -> reactions.react(chat, said, "👍")).hasMessageContaining("medium");
        ChatMediumService.Medium own = media.create("Chat app", "You write.", List.of());
        mira.setMedium(own.key());
        mira = cards.save(mira);
        assertThat(media.has(chat.getConversation(), ChatFeature.REACTIONS)).isFalse();
        media.setFeatures(own.key(), List.of(ChatFeature.REACTIONS));
        assertThat(media.has(chat.getConversation(), ChatFeature.REACTIONS)).isTrue();
        media.setFeatures("phone", List.of());
        assertThat(media.findMedia().getFirst().has(ChatFeature.REACTIONS)).as("a built-in one stays").isTrue();
    }

    private List<GroupLine> round(GroupChat group, String text, MockLLMResponse... answers) throws Exception {
        llm.enqueue(answers);
        talk.say(group, text, List.of(), List.of());
        return rested(group);
    }

    private List<GroupLine> rested(GroupChat group) throws Exception {
        long until = System.currentTimeMillis() + 20_000;
        while (talk.busy(group)) {
            assertThat(System.currentTimeMillis()).isLessThan(until);
            Thread.sleep(10);
        }
        return groupChats.findLatest(group, 50).stream().filter(line -> line.getStart() == null).toList();
    }

    @Test
    void inAGroupChatTheOneWhoWasTaggedAnswers() throws Exception {
        PersonaCard bram = persona("Bram");
        GroupChat made = new GroupChat();
        made.setName("The table");
        made.setProfile(chat.getProfile());
        made.setChoice(SpeakerChoice.RULES);
        made.setMostLines(1);
        GroupChat group = groupChats.create(made, List.of(mira, bram));
        GroupLine joke = round(group, "Mira, a joke?", MockLLMResponse.text("Two fish in a tank.")).getLast();
        round(group, "Bram, funny?", MockLLMResponse.text("No."));
        Long hers = joke.getMember().getConversation().getId();

        reactions.react(joke, "😂");
        llm.enqueue(MockLLMResponse.text("One of us has taste."));
        assertThat(answers.answer(group, hers)).isTrue();
        List<GroupLine> lines = rested(group);
        assertThat(lines.getLast().getName()).isEqualTo("Mira");
        assertThat(lines.getLast().getText()).isEqualTo("One of us has taste.");
        assertThat(lines).as("only she").hasSize(5);
        assertThat(prompt()).contains("Bram: No.", "😂 at \"Two fish in a tank.\"").doesNotContain("nothing Alex wrote");

        // the user wrote to somebody else since
        reactions.react(lines.getLast(), "👍");
        round(group, "Bram, really?", MockLLMResponse.text("Really."));
        int asked = llm.getCompletionRequests().size();
        answers.answer(group, hers);
        rested(group);
        assertThat(llm.getCompletionRequests()).hasSize(asked);
    }

    @Test
    void inAGroupChatEveryoneIsTold() throws Exception {
        PersonaCard bram = persona("Bram");
        GroupChat made = new GroupChat();
        made.setName("The table");
        made.setProfile(chat.getProfile());
        made.setChoice(SpeakerChoice.RULES);
        made.setMostLines(1);
        GroupChat group = groupChats.create(made, List.of(mira, bram));
        round(group, "Mira, a joke?", MockLLMResponse.text("Two fish in a tank."));
        List<GroupLine> lines = round(group, "Bram, funny?", MockLLMResponse.toolCall("only_react", "{\"emoji\":\"😂\",\"to\":\"Mira\"}"));
        assertThat(lines).extracting(GroupLine::getKind).containsExactly(GroupLineKind.USER, GroupLineKind.PERSONA, GroupLineKind.USER, GroupLineKind.SILENT);
        assertThat(Reactions.on(lines.get(1))).containsExactly(new Reactions.Reaction("Bram", "😂", false));
        assertThat(lines.get(3).getReaction()).isEqualTo("😂");

        reactions.react(lines.get(1), "👍");
        assertThat(Reactions.on(groupChats.findLine(group, lines.get(1).getUuid()))).extracting(Reactions.Reaction::emoji).containsExactly("😂", "👍");
        assertThatThrownBy(() -> reactions.react(lines.getFirst(), "👍")).isInstanceOf(IllegalArgumentException.class);
        round(group, "Mira, another?", MockLLMResponse.text("No.").andToolCall("react", "{\"emoji\":\"😢\",\"to\":\"Alex\"}"));
        assertThat(prompt()).contains("(Bram tagged your message \"Two fish in a tank.\" with the emoji 😂.", "(Alex tagged your message \"Two fish in a tank.\" with the emoji 👍.");
        round(group, "Bram, and you?", MockLLMResponse.text("Hm."));
        assertThat(prompt()).contains("(Mira tagged the message of Alex \"Mira, another?\" with the emoji 😢.)");

        // it goes with the line it was done in
        talk.rollBackTo(groupChats.findLine(group, lines.get(2).getUuid()));
        assertThat(Reactions.on(groupChats.findLine(group, lines.get(1).getUuid()))).extracting(Reactions.Reaction::emoji).containsExactly("👍");
    }
}
