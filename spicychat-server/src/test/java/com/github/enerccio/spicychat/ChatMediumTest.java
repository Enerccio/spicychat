package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.domain.model.ChatFeature;
import com.github.enerccio.spicychat.domain.model.GroupChat;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.model.SpeakerChoice;
import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.service.ChatMediumService.Medium;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.ui.settings.ChatMediaPanel;
import com.github.enerccio.spicychat.ui.widgets.MediumSelect;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** What a chat is in the story: which medium counts, and that the persona is told. */
class ChatMediumTest extends PlatformTestBase {

    @Autowired
    private ChatMediumService media;
    @Autowired
    private PersonaGroupService groups;
    @Autowired
    private PersonaCardService cards;
    @Autowired
    private PrivateChatService chats;
    @Autowired
    private GroupChatService groupChats;
    @Autowired
    private GroupTalk talk;
    @Autowired
    private UserProfileService profiles;
    @Autowired
    private JoiService joiService;
    @Autowired
    private ChatService chatService;

    private PersonaGroup world;
    private PersonaGroup inn;
    private AI ai;

    @BeforeEach
    void setUp() throws Exception {
        login();
        ai = createAI();
        world = groups.create("Aldermoor", null);
        inn = groups.create("The Inn", world);
    }

    private PersonaCard persona(String name) throws Exception {
        PersonaCard card = cards.create(name, inn);
        joiService.update(card.getJoi(), joi -> joi.setChatModel(ai.getId()));
        return cards.findForUser(card.getUuid());
    }

    private String key(String own) throws Exception {
        return media.effective(own, inn).key();
    }

    @Test
    void theNearestChoiceCounts() throws Exception {
        assertThat(key(null)).isEqualTo("phone");
        media.setDefault("radio");
        assertThat(key(null)).isEqualTo("radio");
        world.setMedium("letters");
        world = groups.save(world);
        assertThat(key(null)).isEqualTo("letters");
        inn = groups.findForUser(inn.getUuid());
        inn.setMedium("terminal");
        inn = groups.save(inn);
        assertThat(key(null)).isEqualTo("terminal");
        assertThat(media.inherited(inn).group().getId()).isEqualTo(inn.getId());
        assertThat(key("in-person")).isEqualTo("in-person");
        assertThat(media.effective(null, null).key()).isEqualTo("radio");
        MediumSelect select = new MediumSelect(null, inn);
        assertThat(select.getKey()).isNull();
        assertThat(select.getEmptySelectionCaption()).isEqualTo("Terminal (from The Inn)");
    }

    @Test
    void theUserWritesTheirOwn() throws Exception {
        Medium dreams = media.create(" Dreams ", "You meet in a dream of {{user}}.", List.of(ChatFeature.REACTIONS));
        media.change(dreams.key(), "Shared dreams", null);
        assertThat(media.findMedia().getLast()).isEqualTo(new Medium(dreams.key(), "Shared dreams", "You meet in a dream of {{user}}.", List.of(ChatFeature.REACTIONS), false));
        media.setDefault(dreams.key());
        inn.setMedium(dreams.key());
        inn = groups.save(inn);
        ChatMediaPanel panel = new ChatMediaPanel();
        var shown = panel.create();
        panel.refresh();
        assertThat(shown.getElement().getOuterHTML()).contains("Shared dreams", "Astral projection (built-in)", "vaadin-checkbox-group");
        // one that is gone: what is inherited counts
        media.delete(dreams.key());
        assertThat(key(dreams.key())).isEqualTo("phone");
        assertThat(media.defaultMedium().key()).isEqualTo("phone");
    }

    @Test
    void sheIsToldInAPrivateChatAndInAGroupChat() throws Exception {
        PersonaCard mira = persona("Mira");
        mira.setMedium("terminal");
        mira = cards.save(mira);
        llm.enqueue(MockLLMResponse.text("> hello"));
        chatService.chat(mira.getJoi(), new TurnInput("Hi", null, false, false).in(chats.open(mira, profiles.preferred()).getConversation()), null).get(30, TimeUnit.SECONDS);
        assertThat(llm.getCompletionRequests().getFirst().getPromptText()).contains("WHERE YOU ARE TALKING", "a text terminal").doesNotContain("messaging app");

        // the persona's own choice is for her private chats
        GroupChat made = new GroupChat();
        made.setName("The table");
        made.setProfile(profiles.preferred());
        made.setChoice(SpeakerChoice.RULES);
        made.setMostLines(1);
        made.setGroup(inn);
        made.setMedium("in-person");
        GroupChat chat = groupChats.create(made, List.of(mira, persona("Bram")));
        llm.enqueue(MockLLMResponse.text("Sit down."));
        talk.say(chat, "Mira, hello", List.of(), List.of());
        long until = System.currentTimeMillis() + 20_000;
        while (talk.busy(chat) && System.currentTimeMillis() < until) {
            Thread.sleep(10);
        }
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("together in the same place").doesNotContain("a text terminal");
    }
}
