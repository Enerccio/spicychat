package com.github.enerccio.spicychat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.ToolService;
import com.github.enerccio.llm.commons.domain.service.function.FunctionDefinition;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.llm.commons.domain.service.tool.ToolItem;
import com.github.enerccio.llm.commons.domain.service.tool.ToolProvider;
import com.github.enerccio.llm.commons.domain.service.tool.ToolRequest;
import com.github.enerccio.llm.commons.domain.service.tool.ToolSelection;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.chat.NameTools;
import com.github.enerccio.spicychat.chat.PrivateTalk;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.*;
import com.github.enerccio.spicychat.domain.wizard.PersonaWizard;
import com.github.enerccio.spicychat.domain.wizard.Wizard;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** Names and places of the installed extensions: in the wizards, and for a persona who may look them up. */
class NamesTest extends PlatformTestBase {

    private static final String REF = "test.names/names";

    @Autowired
    private ToolService tools;
    @Autowired
    private NameTools names;
    @Autowired
    private PersonaWizard wizard;
    @Autowired
    private PersonaDraftService drafts;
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
    private SettingService settingService;

    private PersonaCard mira;
    private PrivateChat chat;

    @BeforeEach
    void setUp() throws Exception {
        login();
        AI ai = createAI();
        var setting = personaService.getUserSetting();
        setting.setChatModel(ai.getId());
        settingService.save(setting);
        mira = cards.create("Mira", null);
        joiService.update(mira.getJoi(), joi -> joi.setChatModel(ai.getId()));
        mira = cards.findForUser(mira.getUuid());
        UserProfile profile = new UserProfile();
        profile.setName("Alex");
        chat = chats.open(mira, profiles.save(profile));
        tools.registerProvider("test.names", "names", "Names", new Names());
    }

    @AfterEach
    void unload() {
        tools.unregisterAll("test.names");
    }

    /** What an extension registers. */
    private static final class Names implements ToolProvider {

        @Override
        public List<ToolItem> items() {
            return List.of(new ToolItem("Norse"), new ToolItem("Czech"));
        }

        @Override
        public String defaultHint() {
            return "[Pick with pick_names.]";
        }

        @Override
        public FunctionSet functions(Collection<String> items, ToolRequest request) {
            var schema = new ObjectMapper().createObjectNode().put("type", "object");
            schema.putObject("properties").putObject("list").put("type", "string");
            return FunctionSet.bind(List.of(FunctionDefinition.dynamic("pick_names", "Picks names.", schema, (done, arguments) -> {
                String list = String.valueOf(arguments.get("list"));
                if ("all".equals(list)) {
                    done.complete("x".repeat(50_000));
                } else if (!items.contains(list)) {
                    done.fail("Unknown list, only: " + String.join(", ", items));
                } else {
                    done.complete(List.of("Sigrun", "Ylva"));
                }
            })), this);
        }
    }

    private static MockLLMResponse picks(String list) {
        return MockLLMResponse.toolCall("pick_names", "{\"list\":\"" + list + "\"}");
    }

    private String raw() {
        return llm.getCompletionRequests().getLast().getRawBody();
    }

    private void say(String text, MockLLMResponse... answers) throws Exception {
        llm.enqueue(answers);
        CompletableFuture<String> over = new CompletableFuture<>();
        privateTalk.say(chat, text, List.of(), List.of(), (_, why) -> over.complete(String.valueOf(why)));
        assertThat(over.get(30, TimeUnit.SECONDS)).isEqualTo("null");
    }

    private void allow() throws Exception {
        PersonaCard card = cards.findForUser(mira.getUuid());
        card.setAbility(Ability.NAMES, true);
        cards.save(card);
    }

    @Test
    void aWizardLooksThemUp() throws Exception {
        PersonaDraft draft = drafts.save(new PersonaDraft());
        llm.enqueue(picks("Norse"), picks("Elvish"), picks("all"), MockLLMResponse.toolCall("write_fields", "{\"name\":\"Ylva\",\"about\":\"Quiet.\"}"),
                MockLLMResponse.text("There."));
        Wizard.Request request = wizard.say(draft, "Someone from the north");
        wizard.run(request, (message, written) -> wizard.take(draft, request, message, written), new CancellationToken());
        assertThat(llm.getCompletionRequests().getFirst().getPromptText()).contains("===== NAMES AND PLACES =====", "[Pick with pick_names.]");
        assertThat(raw()).contains("\"pick_names\"", "\"ask_user\"", "Sigrun", "Unknown list, only: Norse, Czech", "This is only the beginning");
        assertThat(raw().length()).as("cut").isLessThan(40_000);
        assertThat(draft.getFields()).containsEntry("name", "Ylva");
        assertThat(draft.getMessages().getLast().getText()).isEqualTo("There.");
    }

    @Test
    void aPersonaOnlyWhenSheMay() throws Exception {
        say("Hi", MockLLMResponse.text("Hello."));
        assertThat(raw()).doesNotContain("pick_names");
        allow();
        say("Who was your aunt?", picks("Norse"), MockLLMResponse.text("Ylva."));
        assertThat(raw()).contains("\"pick_names\"", "[Pick with pick_names.]", "Sigrun", "A looked up name is made up as well");
    }

    @Test
    void theUserChoosesTheLists() throws Exception {
        allow();
        assertThat(names.selection().get(REF).getItems()).as("all at first").containsExactly("Norse", "Czech");
        names.select(new ToolSelection().withItems(REF, List.of("Czech")));
        assertThat(names.selection().get(REF).getItems()).containsExactly("Czech");
        say("Aunt?", picks("Norse"), MockLLMResponse.text("No idea."));
        assertThat(raw()).contains("Unknown list, only: Czech");
        names.select(new ToolSelection());
        assertThat(names.tools().isEmpty()).isTrue();
        say("Uncle?", MockLLMResponse.text("No idea."));
        assertThat(raw()).doesNotContain("[Pick with pick_names.]");
    }
}
