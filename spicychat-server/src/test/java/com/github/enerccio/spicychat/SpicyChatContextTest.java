package com.github.enerccio.spicychat;

import com.github.enerccio.joi.defaults.JoiDefaults;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.persona.JoiPromptField;
import com.github.enerccio.joi.domain.persona.PromptFields;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.joi.loc.J_L;
import com.github.enerccio.joi.ui.workspace.JoiWorkspace;
import com.github.enerccio.llm.commons.Configuration;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.defaults.SpicyDefaults;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.loc.SpicyLocalizationBundleEN;
import com.google.gson.JsonObject;
import com.vaadin.flow.component.UI;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** The application's wiring starts on its own migrations (Hibernate validates every entity against them), and a persona answers in it. */
class SpicyChatContextTest extends PlatformTestBase {

    @Autowired
    private Configuration configuration;
    @Autowired
    private Localization loc;
    @Autowired
    private ChatService chatService;
    @Autowired
    private JoiService joiService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private PromptFields promptFields;

    /** Held here: the current UI is only weakly referenced. */
    private UI ui;

    @AfterEach
    void tearDown() {
        ui = null;
        UI.setCurrent(null);
    }

    @Test
    void usesItsOwnSchemaAndDefaults() throws Exception {
        assertThat(configuration.getDatabaseSchema()).isEqualTo(SpicyChatDatabase.SCHEMA);
        assertThat(personaService.defaults()).isInstanceOf(SpicyDefaults.class);
    }

    @Test
    void theTextsAreTheApplications() {
        assertThat(loc.getValue(J_L.LABEL_APP_DESC)).isEqualTo("Chat with your personas");
        assertThat(loc.getValue(L.LABEL_USED_OUTSIDE_THIS_APPLICATION)).contains("SpicyChat");
        assertThat(S_L.values()).allSatisfy(key -> assertThat(new SpicyLocalizationBundleEN().getValue(key)).isNotBlank());
        // Joi is left only where a text is about its file formats
        assertThat(J_L.values()).filteredOn(key -> !key.name().contains("JOIM") && !key.name().contains("JOIA") && !loc.getValue(key).contains(".joim"))
                .allSatisfy(key -> assertThat(loc.getValue(key)).as(key.name()).doesNotContainPattern("\\bJois?\\b"));
    }

    /** The keys whose fields the core hides without privacy mode and with one model; every other text is seen and names neither. */
    @Test
    void theTextsNameNoHiddenFeature() {
        Pattern hidden = Pattern.compile("PRIVATE|PRIVACY|REASONING|AUXILIARY|SUMMARY_MODEL|TEXT_LLM_TYPE|SUMMARY_FULL_TEXT|SUMMARY_PUBLIC_TEXT");
        assertThat(J_L.values()).filteredOn(key -> !hidden.matcher(key.name()).find()).allSatisfy(key -> assertThat(loc.getValue(key)).as(key.name())
                .doesNotContainIgnoringCase("privacy", "private model", "reasoning model", "auxiliary model", "summary model", "marked for this use"));
    }

    @Test
    void theDefaultsSpeakOfNoAssistant() throws Exception {
        JoiDefaults defaults = personaService.defaults();
        Stream<String> prompts = Stream.of(Stream.of(defaults.masterTemplate()), defaults.moods().stream().map(mood -> mood.prompt()),
                defaults.personalities().stream().map(personality -> personality.prompt())).flatMap(texts -> texts);
        assertThat(prompts).allSatisfy(text -> assertThat(text.toLowerCase()).doesNotContain("assistant", "privacy"));
        assertThat(defaults.moods()).extracting(mood -> mood.key()).contains(defaults.defaultMood());
        assertThat(defaults.personalities()).extracting(personality -> personality.key()).contains(defaults.defaultPersonality());
    }

    @Test
    void aPersonaAnswersWithoutPrivacyMode() throws Exception {
        login();
        Joi mira = joiService.create("Mira");
        mira.setChatModel(createAI().getId());
        mira = joiService.save(mira);
        llm.enqueue(MockLLMResponse.text("*looks up* Oh, hello."));

        ChatService.Result result = chatService.chat(mira, new TurnInput("Hello", null, false, false), null).get(30, TimeUnit.SECONDS);

        assertThat(result.message().getResponse()).contains("Oh, hello.");
        JsonObject request = llm.getCompletionRequests().getFirst().getBody();
        assertThat(request.getAsJsonArray("messages").get(0).toString()).contains("You are Mira, a character", "You are only writing now")
                .doesNotContain("{{", "YOUR BODY RIGHT NOW");
        assertThat(request.get("tools").toString()).contains("\"remember\"").doesNotContain("set_privacy_mode");
        assertThat(promptFields.all()).doesNotContain(JoiPromptField.PRIVACY_PROMPT);
    }

    @Test
    void theWorkspaceOpens() throws Exception {
        loginAdmin();
        ui = new UI();
        UI.setCurrent(ui);
        JoiWorkspace workspace = new JoiWorkspace();
        assertThat(workspace.create()).isNotNull();
        workspace.refresh();
    }
}
