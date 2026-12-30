package com.github.enerccio.spicychat;

import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.joi.domain.persona.JoiPromptField;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Memory;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.MemoryService;
import com.github.enerccio.joi.domain.service.SummarizerService;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.domain.model.NamedText;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.Ages;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.domain.world.GroupField;
import com.github.enerccio.spicychat.domain.world.World;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Groups, persona cards, the user's profiles and the private chats, and what of them reaches the model. */
class PersonasTest extends PlatformTestBase {

    private static final long DAY = 24L * 60 * 60 * 1000;

    @Autowired
    private SettingService settingService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private PersonaGroupService groups;
    @Autowired
    private PersonaCardService cards;
    @Autowired
    private UserProfileService profiles;
    @Autowired
    private PrivateChatService chats;
    @Autowired
    private JoiService joiService;
    @Autowired
    private ChatService chatService;
    @Autowired
    private ChatMessageService chatMessageService;
    @Autowired
    private MemoryService memoryService;
    @Autowired
    private SummarizerService summarizerService;

    private PersonaGroup world;
    private PersonaGroup inn;

    @BeforeEach
    void setUp() throws Exception {
        login();
        world = groups.create("Aldermoor", null);
        world.setTone("Cosy");
        world.setRules("Magic is forbidden");
        world.setLore("The old king vanished.");
        world.setCustom(List.of(new NamedText("Currency", "Silver marks")));
        world = groups.save(world);
        inn = groups.create("The Inn", world);
        inn.setTone("Rowdy");
        inn.setLore("The cellar is haunted.");
        inn = groups.save(inn);
    }

    private PersonaCard mira(PersonaGroup group) throws Exception {
        PersonaCard card = cards.create("Mira", group);
        card.setAbout("{{char}} runs the bar and never trusts {{user}} at first.");
        card.setAge(34);
        card = cards.save(card);
        long ai = createAI().getId();
        joiService.update(card.getJoi(), joi -> joi.setChatModel(ai));
        return cards.findForUser(card.getUuid());
    }

    private UserProfile profile(String name, String description) throws Exception {
        UserProfile profile = new UserProfile();
        profile.setName(name);
        profile.setDescription(description);
        return profiles.save(profile);
    }

    private ChatMessage say(PersonaCard card, PrivateChat chat, String text) throws Exception {
        return chatService.chat(card.getJoi(), new TurnInput(text, null, false, false).in(chat.getConversation()), null).get(30, TimeUnit.SECONDS).message();
    }

    private String prompt(int request) {
        return llm.getCompletionRequests().get(request).getPromptText();
    }

    @Test
    void aTemplateComesFromTheNearestGroupThatHasOne() throws Exception {
        PersonaCard card = mira(inn);
        PrivateChat chat = chats.open(card, profiles.preferred());
        var field = JoiPromptField.MASTER_TEMPLATE;
        var setting = personaService.getUserSetting();
        field.setOfUser(setting, "OF THE USER");
        settingService.save(setting);
        world.setTemplate(field, "OF THE WORLD for {{char}}");
        world = groups.save(world);
        for (int i = 0; i < 5; i++) {
            llm.enqueue(MockLLMResponse.text("Yes."));
        }
        say(card, chat, "One");
        assertThat(prompt(0)).as("over the group between").contains("OF THE WORLD for Mira").doesNotContain("OF THE USER");
        inn = groups.findForUser(inn.getUuid());
        inn.setTemplate(field, "OF THE INN");
        inn = groups.save(inn);
        say(card, chat, "Two");
        assertThat(prompt(1)).contains("OF THE INN").doesNotContain("OF THE WORLD");
        joiService.update(card.getJoi(), joi -> field.setOf(joi, "HER OWN"));
        card = cards.findForUser(card.getUuid());
        say(card, chat, "Three");
        assertThat(prompt(2)).contains("HER OWN").doesNotContain("OF THE INN");
        assertThat(personaService.inherited(card.getJoi(), field)).as("what her empty one stands for").isEqualTo("OF THE INN");
        // empty is not set: the next one is asked
        joiService.update(card.getJoi(), joi -> field.setOf(joi, " "));
        inn = groups.findForUser(inn.getUuid());
        inn.setTemplate(field, " ");
        groups.save(inn);
        card = cards.findForUser(card.getUuid());
        say(card, chat, "Four");
        assertThat(prompt(3)).contains("OF THE WORLD for Mira");
        card = cards.move(card, null, false);
        say(card, chat, "Five");
        assertThat(prompt(4)).as("in no group").contains("OF THE USER");
    }

    @Test
    void theNearestValueWinsAndTheLoreAddsUp() throws Exception {
        World lived = groups.world(inn);
        assertThat(lived.fields().get(GroupField.TONE).text()).isEqualTo("Rowdy");
        assertThat(lived.fields().get(GroupField.RULES).group().getId()).isEqualTo(world.getId());
        assertThat(lived.text()).contains("Rules: Magic is forbidden", "Tone: Rowdy", "Currency: Silver marks").doesNotContain("Cosy");
        assertThat(lived.loreText()).isEqualTo("The old king vanished.\n\nThe cellar is haunted.");
        assertThat(groups.world(null).text()).isNull();
    }

    @Test
    void aGroupCanNotGoBelowItself() throws Exception {
        assertThatThrownBy(() -> groups.move(world, inn, false)).isInstanceOf(PersonaGroupService.CycleException.class);
        assertThatThrownBy(() -> groups.move(world, world, false)).isInstanceOf(PersonaGroupService.CycleException.class);
        assertThat(groups.paths(null).values()).containsExactly("Aldermoor", "Aldermoor / The Inn");
        assertThat(groups.paths(world)).isEmpty();
        PersonaGroup other = groups.create("Other", null);
        groups.shift(other, -1);
        assertThat(groups.findChildren(null)).extracting(PersonaGroup::getName).containsExactly("Other", "Aldermoor");
        groups.move(inn, null, false);
        assertThat(groups.findChildren(null)).extracting(PersonaGroup::getName).containsExactly("Other", "Aldermoor", "The Inn");
        assertThat(groups.findChildren(world)).isEmpty();
    }

    @Test
    void aDeletedGroupGivesItsContentUpOrTakesItAlong() throws Exception {
        PersonaCard mira = cards.create("Mira", inn);
        assertThat(groups.content(world)).isEqualTo(new PersonaGroupService.Content(1, 1, 0));
        groups.ungroup(inn);
        assertThat(cards.findIn(world)).extracting(PersonaCard::getId).containsExactly(mira.getId());
        groups.deleteWithContent(world);
        assertThat(groups.findChildren(null)).isEmpty();
        assertThat(cards.findPersonas()).isEmpty();
        // back from the trash she is at the top
        var joi = joiService.find(mira.getJoi().getId());
        joi.setDeleted(false);
        joiService.save(joi);
        assertThat(cards.findIn(null)).extracting(PersonaCard::getId).containsExactly(mira.getId());
    }

    @Test
    void everyoneIsAnAdult() throws Exception {
        PersonaCard card = cards.create("Mira", null);
        card.setAge(17);
        assertThatThrownBy(() -> cards.save(card)).isInstanceOf(Ages.UnderageException.class);
        UserProfile profile = profiles.preferred();
        profile.setAge(17);
        assertThatThrownBy(() -> profiles.save(profile)).isInstanceOf(Ages.UnderageException.class);
        profile.setAge(18);
        assertThat(profiles.save(profile).getAge()).isEqualTo(18);
    }

    @Test
    void nestedGroupsShapeThePrompt() throws Exception {
        PersonaCard mira = mira(inn);
        PrivateChat chat = chats.open(mira, profile("Alex", "A sailor."));
        llm.enqueue(MockLLMResponse.text("What will it be?"));
        say(mira, chat, "Hello");
        assertThat(prompt(0)).contains("You are Mira, a character", "34 years old", "Mira runs the bar and never trusts Alex at first.", "Tone: Rowdy", "Magic is forbidden",
                "Silver marks", "The old king vanished.", "The cellar is haunted.", "A sailor.").doesNotContain("Cosy", "{{", "YOUR PAST");
    }

    @Test
    void aPersonaIsToldTheNameAndNotTheHandle() throws Exception {
        PersonaCard mira = mira(null);
        UserProfile secret = new UserProfile();
        secret.setHandle(" Work me ");
        secret.setDescription("{{user}} is a baker.");
        secret = profiles.save(secret);
        assertThat(secret.getName()).as("without a name it is the handle").isEqualTo("Work me");
        secret.setName("Sam");
        secret = profiles.findForUser(profiles.save(secret).getUuid());
        assertThat(secret.getHandle()).isEqualTo("Work me");
        assertThat(profiles.findProfiles()).extracting(UserProfile::getHandle).contains("Work me");
        llm.enqueue(MockLLMResponse.text("Hello Sam."));
        say(mira, chats.open(mira, secret), "Hi");
        assertThat(prompt(0)).contains("a chat with Sam", "Sam is a baker.").doesNotContain("Work me");
        assertThat(profile("Alex", null).getHandle()).as("a name alone is shown, too").isEqualTo("Alex");
    }

    @Test
    void twoProfilesAreTwoPeople() throws Exception {
        PersonaCard mira = mira(null);
        UserProfile alex = profile("Alex", "A sailor.");
        UserProfile sam = profile("Sam", "A baker.");
        PrivateChat first = chats.open(mira, alex);
        PrivateChat second = chats.open(mira, sam);
        assertThat(chats.open(mira, alex).getId()).isEqualTo(first.getId());
        llm.enqueue(MockLLMResponse.toolCall("remember", "{\"text\":\"Alex fears cats\",\"keywords\":\"cats\",\"importance\":\"important\"}"),
                MockLLMResponse.text("Noted."), MockLLMResponse.text("Hello Sam."), MockLLMResponse.text("Hello Alex."));
        say(mira, first, "I fear cats");
        say(mira, second, "Hi");
        say(mira, first, "Hi again");
        assertThat(prompt(2)).contains("A baker.", "Sam").doesNotContain("Alex", "sailor", "cats");
        assertThat(prompt(3)).contains("A sailor.", "Alex fears cats").doesNotContain("Sam", "baker");

        profiles.deleteProfile(alex);
        assertThat(chats.findAllOf(mira.getJoi())).extracting(PrivateChat::getId).containsExactly(second.getId());
        assertThat(memoryService.findAll(mira.getJoi())).extracting(Memory::getText).isEmpty();
    }

    @Test
    void sheWritesFirstAndIsUnreadUntilSeen() throws Exception {
        PersonaCard mira = mira(null);
        mira.setFirstMessage("Oh, {{user}}. You again.");
        mira = cards.save(mira);
        PrivateChat chat = chats.open(mira, profile("Alex", null));
        List<ChatMessage> begun = chatMessageService.findLatest(mira.getJoi(), chat.getConversation(), 5);
        assertThat(begun).singleElement().satisfies(message -> assertThat(message.getResponse()).isEqualTo("Oh, Alex. You again."));
        assertThat(chats.countUnread()).isEmpty();
        llm.enqueue(MockLLMResponse.text("Still here?"));
        Thread.sleep(5);
        say(mira, chat, "Hello");
        assertThat(prompt(0)).contains("The chat with Alex begins here", "Oh, Alex. You again.");
        assertThat(chats.countUnread()).isEqualTo(Map.of(mira.getJoi().getId(), 1L));
        Thread.sleep(5);
        chats.seen(chat);
        assertThat(chats.countUnread()).isEmpty();
    }

    @Test
    void theDayIsTheOneOfTheWorld() throws Exception {
        world.setCreation(new Date(System.currentTimeMillis() - 11 * DAY));
        world = groups.save(world);
        PersonaCard mira = mira(inn);
        PrivateChat chat = chats.open(mira, profile("Alex", null));
        llm.enqueue(MockLLMResponse.text("Hm."), MockLLMResponse.text("Hm."), MockLLMResponse.text("Hm."));
        say(mira, chat, "Hello");
        assertThat(prompt(0)).contains("Day 12, ");
        cards.move(mira, null, false);
        assertThat(cards.storyStart(cards.findForUser(mira.getUuid()))).isEqualTo(world.getCreation());
        PersonaCard moved = cards.move(mira, null, true);
        assertThat(cards.storyStart(moved)).isEqualTo(moved.getJoi().getCreation());
    }

    @Test
    void theLastProfileStays() throws Exception {
        UserProfile only = profiles.preferred();
        assertThatThrownBy(() -> profiles.deleteProfile(only)).isInstanceOf(IllegalStateException.class);
        UserProfile alex = profile("Alex", null);
        profiles.deleteProfile(only);
        assertThat(profiles.preferred().getId()).isEqualTo(alex.getId());
    }

    @Test
    void anotherUserSeesNothingOfIt() throws Exception {
        PersonaCard mira = cards.create("Mira", inn);
        login();
        assertThat(cards.findPersonas()).isEmpty();
        assertThat(groups.findChildren(null)).isEmpty();
        assertThatThrownBy(() -> cards.create("Eve", inn)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> cards.move(mira, null, false)).isInstanceOf(IllegalArgumentException.class);
    }
}
