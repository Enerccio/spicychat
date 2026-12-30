package com.github.enerccio.spicychat;

import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.service.ChatImageService;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.JoiWorkspaceService;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualPath;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMRequest;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.chat.GroupDirector;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.*;
import com.github.enerccio.spicychat.domain.service.GroupChatService.SentFile;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.random.RandomGenerator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Several personas in one chat: who speaks, what each is told, who comes and goes, and what is taken back. */
class GroupChatTest extends PlatformTestBase {

    @Autowired
    private GroupChatService groupChats;
    @Autowired
    private GroupTalk talk;
    @Autowired
    private GroupDirector director;
    @Autowired
    private PersonaGroupService groups;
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
    private ChatMessageService chatMessageService;
    @Autowired
    private ChatImageService chatImageService;
    @Autowired
    private JoiWorkspaceService workspaceService;

    private AI ai;
    private PersonaCard mira;
    private PersonaCard bram;
    private PersonaCard lena;
    private UserProfile alex;
    private GroupChat chat;

    @BeforeEach
    void setUp() throws Exception {
        login();
        ai = createAI();
        mira = persona("Mira", "Tall, with a scar");
        bram = persona("Bram", "A round man");
        lena = persona("Lena", null);
        alex = new UserProfile();
        alex.setName("Alex");
        alex = profiles.save(alex);
        chat = chat(SpeakerChoice.RULES, 1, mira, bram, lena);
        // the draw takes the first who can
        director.setRandom(() -> 0L);
    }

    @AfterEach
    void tearDown() {
        director.setRandom(RandomGenerator.getDefault());
    }

    private PersonaCard persona(String name, String looks) throws Exception {
        PersonaCard card = cards.create(name, null);
        card.setAbout("{{char}} keeps a secret from {{user}}.");
        card.setLooks(looks);
        card = cards.save(card);
        joiService.update(card.getJoi(), joi -> joi.setChatModel(ai.getId()));
        return cards.findForUser(card.getUuid());
    }

    private GroupChat chat(SpeakerChoice choice, int lines, PersonaCard... personas) throws Exception {
        GroupChat made = new GroupChat();
        made.setName("The table");
        made.setProfile(alex);
        made.setChoice(choice);
        made.setMostLines(lines);
        return groupChats.create(made, List.of(personas));
    }

    private void lines(int most) throws Exception {
        chat.setMostLines(most);
        chat = groupChats.save(chat);
    }

    private static void await(Callable<Boolean> what) throws Exception {
        long until = System.currentTimeMillis() + 20_000;
        while (!what.call()) {
            assertThat(System.currentTimeMillis()).as("waited too long").isLessThan(until);
            Thread.sleep(10);
        }
    }

    private void say(String text, MockLLMResponse... answers) throws Exception {
        llm.enqueue(answers);
        talk.say(chat, text, List.of(), List.of());
        await(() -> !talk.busy(chat));
    }

    /** The lines after the ones of who was there at the start. */
    private List<String> lines() throws Exception {
        return groupChats.findLatest(chat, 100).stream().filter(line -> !Boolean.TRUE.equals(line.getStart()))
                .map(line -> line.getKind() + " " + line.getName() + (line.getText() == null || line.getText().isEmpty() ? "" : ": " + line.getText())).toList();
    }

    private List<String> present() throws Exception {
        List<String> names = new java.util.ArrayList<>();
        for (GroupMember member : groupChats.present(chat)) {
            names.add(groupChats.name(member));
        }
        return names;
    }

    private GroupMember member(PersonaCard card) throws Exception {
        return groupChats.members(chat).stream().filter(member -> member.getConversation().getJoi().getId().equals(card.getJoi().getId())).findFirst().orElseThrow();
    }

    private MockLLMRequest request(int index) {
        return llm.getCompletionRequests().get(index);
    }

    private boolean hasFile(PersonaCard card) throws Exception {
        return !workspaceService.open(card.getJoi(), PrivateChatService.memoryScope(alex), JoiWorkspaceService.Access.ALL).list(VirtualPath.parse(JoiWorkspaceService.INBOX)).isEmpty();
    }

    private static MockLLMResponse text(String text) {
        return MockLLMResponse.text(text);
    }

    @Test
    void whoSpeaksIsAskedWithTheTemplateOfTheGroupOfTheChat() throws Exception {
        chat = chat(SpeakerChoice.DIRECTOR, 1, mira, bram, lena);
        PersonaGroup stage = groups.create("Stage", null);
        stage.setTemplate(SpicyPromptField.GROUP_DIRECTOR, "WHO IS NEXT? {{people}}");
        chat.setGroup(groups.save(stage));
        chat = groupChats.save(chat);
        say("Good evening", text("Lena"), text("Hi."));
        assertThat(request(0).getPromptText()).contains("WHO IS NEXT? - ");
        assertThat(lines()).endsWith("PERSONA Lena: Hi.");
    }

    @Test
    void eachIsToldWhatTheOthersSaid() throws Exception {
        lines(3);
        say("Good evening", text("Evening."), text("Hm."), text("Hello Alex"));
        // Lena never comes to it: the draw goes back to Mira, who hears of Bram only now
        assertThat(lines()).containsExactly("USER Alex: Good evening", "PERSONA Mira: Evening.", "PERSONA Bram: Hm.", "PERSONA Mira: Hello Alex");
        assertThat(request(0).getLastMessage().content()).contains("Alex: Good evening");
        assertThat(request(1).getLastMessage().content()).contains("Alex: Good evening\nMira: Evening.");
        assertThat(request(2).getLastMessage().content()).contains("Bram: Hm.").doesNotContain("Good evening");
        assertThat(request(2).getPromptText()).contains("Alex: Good evening", "Evening.");
        String system = request(1).getMessages().getFirst().content();
        assertThat(system).contains("THE GROUP CHAT", "The table", "- Mira: Tall, with a scar", "- Lena").doesNotContain("Mira keeps a secret", "- Bram", "joined");
        assertThat(request(0).getBody().get("tools").toString()).contains("stay_silent", "pass_to", "leave_chat", "invite").doesNotContain("play_animation");
        assertThat(request(0).getHeader("X-Session-ID")).isEqualTo(request(2).getHeader("X-Session-ID")).isNotEqualTo(request(1).getHeader("X-Session-ID"));
    }

    @Test
    void whoIsAddressedSpeaks() throws Exception {
        lines(2);
        say("Lena, how are you? And you, Bram?", text("Fine."), text("Me too."));
        assertThat(lines()).containsExactly("USER Alex: Lena, how are you? And you, Bram?", "PERSONA Lena: Fine.", "PERSONA Bram: Me too.");
        lines(3);
        say("So.", text("Bram, stop that."), text("Never."), text("Oh well."));
        assertThat(lines().subList(3, 7)).containsExactly("USER Alex: So.", "PERSONA Mira: Bram, stop that.", "PERSONA Bram: Never.", "PERSONA Mira: Oh well.");
    }

    @Test
    void sheHandsTheWordOn() throws Exception {
        lines(2);
        say("Good evening", text("Ask her.").andToolCall("pass_to", "{\"name\":\"Lena\"}"), text("Me?"));
        assertThat(lines()).containsExactly("USER Alex: Good evening", "PERSONA Mira: Ask her.", "PERSONA Lena: Me?");
        assertThat(llm.getCompletionRequests()).hasSize(2);
        // to the user: they have the word
        lines(4);
        say("Mira, and?", text("You tell me.").andToolCall("pass_to", "{\"name\":\"Alex\"}"));
        assertThat(lines()).endsWith("USER Alex: Mira, and?", "PERSONA Mira: You tell me.");
    }

    @Test
    void sheMayStaySilent() throws Exception {
        lines(2);
        say("Good evening", text("").andToolCall("stay_silent", "{}"), text("Evening."));
        assertThat(lines()).containsExactly("USER Alex: Good evening", "SILENT Mira", "PERSONA Bram: Evening.");
        assertThat(request(1).getLastMessage().content()).doesNotContain("Mira");
        lines(1);
        say("Mira?", text("Yes?"));
        // her silence is in her history
        assertThat(request(2).getBody().get("messages").toString()).contains("stay_silent");
        assertThat(groupChats.countUnread().values()).containsExactly(2L);
        Thread.sleep(5);
        groupChats.seen(chat);
        assertThat(groupChats.countUnread()).isEmpty();
    }

    @Test
    void sheLeavesByHerselfAndHearsNothingUntilSheIsBack() throws Exception {
        lines(2);
        say("Good evening", text("I'm off.").andToolCall("leave_chat", "{\"reason\":\"tired\"}"), text("Bye."));
        assertThat(lines()).containsExactly("USER Alex: Good evening", "PERSONA Mira: I'm off.", "LEFT Mira: tired", "PERSONA Bram: Bye.");
        assertThat(present()).containsExactly("Bram", "Lena");
        assertThat(request(1).getLastMessage().content()).contains("Mira: I'm off.\n(Mira has left the group chat: tired.)");
        lines(1);
        say("Mira, are you gone?", text("She is."));
        talk.join(chat, mira);
        assertThat(present()).containsExactly("Mira", "Bram", "Lena");
        say("Mira!", text("Back."));
        assertThat(request(3).getLastMessage().content()).contains("(You have joined the group chat.)\nAlex: Mira!").doesNotContain("are you gone", "She is");
        assertThat(request(3).getPromptText()).contains("I'm off.");
    }

    @Test
    void sheAsksForSomeoneAndTheUserDecides() throws Exception {
        PersonaCard odo = persona("Odo", null);
        say("Good evening", text("Odo should be here.").andToolCall("invite", "{\"name\":\"Odo\"}"));
        assertThat(lines()).containsExactly("USER Alex: Good evening", "PERSONA Mira: Odo should be here.", "INVITATION Mira: Odo");
        GroupLine invitation = groupChats.findLatest(chat, 1).getFirst();
        assertThat(present()).doesNotContain("Odo");
        talk.answer(invitation, true);
        talk.answer(invitation, true);
        assertThat(present()).containsExactly("Mira", "Bram", "Lena", "Odo");
        say("Odo, welcome", text("Thanks."));
        assertThat(request(1).getLastMessage().content()).contains("You have joined").doesNotContain("Good evening");
        assertThat(lines()).endsWith("JOINED Odo", "USER Alex: Odo, welcome", "PERSONA Odo: Thanks.");
        // one who is not there, or is there already, is no invitation: she goes on
        say("Mira, more?", text("").andToolCall("invite", "{\"name\":\"Nobody\"}"), text("No."));
        assertThat(lines()).endsWith("USER Alex: Mira, more?", "PERSONA Mira: No.");
    }

    @Test
    void sheKnowsHerOwnPrivateChatAndNoOneElses() throws Exception {
        lines(2);
        PrivateChat hers = privateChats.open(mira, alex);
        llm.enqueue(text("I won't tell."));
        chatService.chat(mira.getJoi(), new TurnInput("The key is under the stone", null, false, false).in(hers.getConversation()), null).get(20, TimeUnit.SECONDS);
        say("Good evening", text("Evening."), text("Hm."));
        assertThat(request(1).getMessages().getFirst().content()).contains("In private with Alex", "Alex: The key is under the stone", "Mira: I won't tell.");
        assertThat(request(2).getPromptText()).doesNotContain("under the stone", "In private");
        // and in private she knows the group chat
        llm.enqueue(text("Yes."));
        chatService.chat(mira.getJoi(), new TurnInput("You there?", null, false, false).in(hers.getConversation()), null).get(20, TimeUnit.SECONDS);
        assertThat(request(3).getMessages().getFirst().content()).contains("In the group chat The table", "Alex: Good evening", "Mira: Evening.").doesNotContain("In private with");
        // news of the other chat waits: the start of the prompt stays as it was
        String before = request(1).getMessages().getFirst().content();
        lines(1);
        say("Mira, still here?", text("Yes."));
        assertThat(request(4).getMessages().getFirst().content()).isEqualTo(before);
        // what is taken back there is not known here
        privateChats.undo(hers);
        privateChats.undo(hers);
        say("Mira, a key?", text("What key?"));
        assertThat(request(5).getPromptText()).doesNotContain("under the stone");
        // another profile of the user is someone else
        UserProfile sam = new UserProfile();
        sam.setName("Sam");
        PrivateChat other = privateChats.open(mira, profiles.save(sam));
        llm.enqueue(text("Hello Sam."));
        chatService.chat(mira.getJoi(), new TurnInput("Hello", null, false, false).in(other.getConversation()), null).get(20, TimeUnit.SECONDS);
        assertThat(request(6).getPromptText()).doesNotContain("Good evening", "The table");
    }

    @Test
    void theModelCanBeAskedWhoSpeaks() throws Exception {
        chat = chat(SpeakerChoice.DIRECTOR, 2, mira, bram, lena);
        say("Good evening", text("**Lena**"), text("Hi."), text("nobody"));
        assertThat(lines()).containsExactly("USER Alex: Good evening", "PERSONA Lena: Hi.");
        assertThat(request(0).getPromptText()).contains("Someone answers now", "- Bram: Bram keeps a secret from Alex.", "Alex: Good evening");
        assertThat(request(2).getPromptText()).contains("Nobody has to", "Lena: Hi.").doesNotContain("- Lena");
        // an answer of no use: the rules decide; who is addressed needs no question
        say("Well", text("I think it depends"), text("Hm."), text("Bram"), text("Yes."));
        assertThat(lines()).endsWith("USER Alex: Well", "PERSONA Mira: Hm.", "PERSONA Bram: Yes.");
        // the user should have the word
        say("Well", text("Mira"), text("Hm."), text("Alex"));
        assertThat(lines()).endsWith("USER Alex: Well", "PERSONA Mira: Hm.");
        chat.setMostLines(1);
        chat = groupChats.save(chat);
        int before = llm.getCompletionRequests().size();
        say("Mira, you?", text("Me."));
        assertThat(llm.getCompletionRequests()).hasSize(before + 1);
    }

    @Test
    void theChatCanHaveItsOwnModel() throws Exception {
        AI quick = createAI();
        chat.setModel(quick.getId());
        chat = groupChats.save(chat);
        say("Good evening", text("Evening."));
        assertThat(chatMessageService.findLatest(mira.getJoi(), member(mira).getConversation(), 1).getFirst().getModelUsed()).isEqualTo(quick.getName());
        assertThat(chatService.chatModel(mira.getJoi()).getId()).isEqualTo(ai.getId());
    }

    @Test
    void whatTheModelWritesInsteadOfDoingIsDone() throws Exception {
        lines(2);
        say("Good evening", text("[Day 1, 16:58]\n\nAsk her.\n\npass_to: Lena"), text("I'm off.\n<call:leave_chat{reason:<|\"|>tired<|\"|>} />"));
        assertThat(lines()).containsExactly("USER Alex: Good evening", "PERSONA Mira: Ask her.", "PERSONA Lena: I'm off.", "LEFT Lena: tired");
    }

    @Test
    void onlyHerOwnWordsAreKept() throws Exception {
        say("Good evening", text("Mira: Evening.\nBram: Evening!\nAlex: Hi you two."));
        assertThat(lines()).containsExactly("USER Alex: Good evening", "PERSONA Mira: Evening.");
        assertThat(chatMessageService.findLatest(mira.getJoi(), member(mira).getConversation(), 1).getFirst().getResponse()).isEqualTo("Evening.");
    }

    @Test
    void whatIsTakenBackNobodyRemembers() throws Exception {
        lines(2);
        say("Good evening", text("Evening."), text("Hm."));
        say("A secret: the well", text("I'm off.").andToolCall("leave_chat", "{\"reason\":\"scared\"}"), text("Oh."));
        assertThat(present()).containsExactly("Bram", "Lena");
        assertThat(talk.undo(chat)).hasSize(4);
        assertThat(present()).containsExactly("Mira", "Bram", "Lena");
        assertThat(lines()).containsExactly("USER Alex: Good evening", "PERSONA Mira: Evening.", "PERSONA Bram: Hm.");
        lines(1);
        say("Mira, hello", text("Hello."));
        assertThat(request(4).getPromptText()).contains("Good evening", "Bram: Hm.").doesNotContain("well", "scared");

        GroupLine first = groupChats.findLatest(chat, 100).stream().filter(line -> line.getKind() == GroupLineKind.USER).findFirst().orElseThrow();
        assertThat(groupChats.countAfter(first)).isEqualTo(4);
        talk.rollBackTo(first);
        assertThat(lines()).containsExactly("USER Alex: Good evening");
        assertThat(chatMessageService.findLatest(bram.getJoi(), member(bram).getConversation(), 5)).isEmpty();
        // the word is theirs: they answer what stands there
        llm.enqueue(text("Again: evening."));
        talk.letSpeak(member(bram));
        await(() -> !talk.busy(chat));
        assertThat(request(5).getLastMessage().content()).contains("Alex: Good evening").doesNotContain("Mira:");
    }

    @Test
    void theRoundIsStopped() throws Exception {
        lines(4);
        List<String> heard = new CopyOnWriteArrayList<>();
        var watching = talk.watch(chat, new GroupTalk.Feed() {
            @Override
            public void speaks(GroupMember member) {
                heard.add("speaks");
            }

            @Override
            public void line(GroupLine line) {
                heard.add(line.getKind().name());
                if (line.getKind() == GroupLineKind.PERSONA) {
                    try {
                        assertThatThrownBy(() -> talk.undo(chat)).isInstanceOf(IllegalStateException.class);
                        talk.stop(chat);
                    } catch (Exception e) {
                        throw new IllegalStateException(e);
                    }
                }
            }

            @Override
            public void rest() {
                heard.add("rest");
            }
        });
        try {
            say("Good evening", text("Evening."));
            await(() -> heard.contains("rest"));
            assertThat(heard).containsExactly("USER", "speaks", "PERSONA", "rest");
        } finally {
            watching.unregister();
        }
        llm.enqueue(text("Hm."), text("Hm hm."), text("Hm."), text("Well."));
        talk.letThemTalk(chat);
        await(() -> !talk.busy(chat));
        assertThat(lines()).hasSizeGreaterThan(2);
    }

    @Test
    void whatTheUserSendsReachesEveryone() throws Exception {
        File file = chatImageService.newUploadFile();
        Files.writeString(file.toPath(), "eggs, flour");
        llm.enqueue(text("A list."));
        GroupLine line = talk.say(chat, "Look", List.of(), List.of(new SentFile("list.txt", "text/plain", file)));
        await(() -> !talk.busy(chat));
        assertThat(line.getFiles()).hasSize(1);
        assertThat(groupChats.findLatest(chat, 2).getFirst().getFiles()).hasSize(1);
        assertThat(hasFile(mira)).isTrue();
        assertThat(request(0).getLastMessage().content()).contains("Alex: Look", "/inbox/list.txt");
        say("Bram, you too", text("Eggs."));
        assertThat(request(1).getLastMessage().content()).contains("/inbox/list.txt");
        for (PersonaCard card : List.of(mira, bram)) {
            assertThat(hasFile(card)).isTrue();
        }
        talk.undo(chat);
        assertThat(hasFile(bram)).isFalse();
        assertThat(hasFile(mira)).isTrue();
    }

    @Test
    void theChatIsInTheWorldOfItsGroup() throws Exception {
        PersonaGroup world = groups.create("Aldermoor", null);
        world.setLore("The old king vanished.");
        world = groups.save(world);
        PersonaGroup inn = groups.create("The Inn", world);
        inn.setLore("The cellar is haunted.");
        inn = groups.save(inn);
        PersonaGroup far = groups.create("Far away", null);
        far.setLore("There is no king.");
        far = groups.save(far);
        cards.move(mira, inn, false);
        cards.move(bram, far, false);
        chat = groupChats.move(chat, world);
        assertThat(groupChats.findIn(world)).hasSize(1);
        assertThat(groupChats.findIn(null)).isEmpty();
        lines(2);
        say("Good evening", text("Evening."), text("Hm."));
        assertThat(request(0).getPromptText()).contains("The old king vanished.", "The cellar is haunted.");
        assertThat(request(1).getPromptText()).contains("The old king vanished.").doesNotContain("There is no king", "haunted");

        assertThat(groups.content(world)).isEqualTo(new PersonaGroupService.Content(1, 1, 1));
        groups.ungroup(world);
        assertThat(groupChats.findIn(null)).hasSize(1);
        groupChats.move(chat, far);
        groups.deleteWithContent(far);
        assertThat(groupChats.findChats()).isEmpty();
        assertThat(cards.findPersonas()).extracting(PersonaCard::getId).containsExactlyInAnyOrder(mira.getId(), lena.getId());
    }

    @Test
    void itGoesWithItsProfileAndIsOnlyTheUsers() throws Exception {
        UserProfile sam = new UserProfile();
        sam.setName("Sam");
        profiles.save(sam);
        profiles.deleteProfile(alex);
        assertThat(groupChats.findChats()).isEmpty();
        assertThatThrownBy(() -> chat(SpeakerChoice.RULES, 0, mira)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> chat(SpeakerChoice.RULES, 1)).isInstanceOf(IllegalArgumentException.class);
        GroupChat hidden = chat;
        login();
        assertThatThrownBy(() -> groupChats.say(hidden, null, "Hello", List.of(), List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThat(groupChats.findChats()).isEmpty();
    }
}
