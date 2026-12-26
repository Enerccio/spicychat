package com.github.enerccio.spicychat;

import java.time.ZonedDateTime;
import java.time.ZoneOffset;
import java.time.LocalDate;
import java.time.Clock;
import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.joi.domain.service.SummarizerService;
import com.github.enerccio.joi.domain.service.ConversationService;
import com.github.enerccio.joi.domain.persona.PromptField;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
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
    @Autowired
    private ConversationService conversationService;
    @Autowired
    private SummarizerService summarizerService;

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
        Pattern hidden = Pattern.compile("PRIVATE|PRIVACY|REASONING|AUXILIARY|SUMMARY_MODEL|TEXT_LLM_TYPE|SUMMARY_FULL_TEXT|SUMMARY_PUBLIC_TEXT|FILE_MAKE_PUBLIC");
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
        assertThat(request.getAsJsonArray("messages").get(0).toString()).contains("You are Mira, a character", "What you do is shown only by your words", "with a messaging app on your phones")
                .doesNotContain("{{", "YOUR BODY RIGHT NOW");
        assertThat(request.get("tools").toString()).contains("\"remember\"").doesNotContain("set_privacy_mode", "play_animation", "set_stance", "set_expression", "set_outfit");
        assertThat(promptFields.all()).doesNotContain(JoiPromptField.PRIVACY_PROMPT);
    }

    /** Every template of ours and the core's, with the clock of the server on a date that is easy to find. */
    @Test
    void noPromptNamesARealDate() throws Exception {
        login();
        ZonedDateTime day = ZonedDateTime.of(2031, 2, 26, 21, 47, 0, 0, ZoneOffset.UTC);
        Pattern real = Pattern.compile("\\b2031\\b|\\b0?2/26\\b|\\b26[./]0?2\\b|\\bFeb|\\bWed(nesday)?\\b|\\b0?9:47|\\b21:47");
        for (PromptField field : promptFields.all()) {
            JoiTemplateData data = (JoiTemplateData) field.dataClass().getDeclaredConstructor().newInstance();
            data.templateContext().setClock(Clock.fixed(day.toInstant(), day.getZone()));
            assertThat(personaService.render(field, data)).as(field.templateName()).doesNotContainPattern(real);
            assertThat(field.fallback(personaService.defaults())).as(field.templateName())
                    .doesNotContain("{{date", "{{weekday", "{{time", "{{isodate", "{{isotime", "plans with dates");
        }
    }

    @Test
    void aPersonaCountsTheDaysOfHerStory() throws Exception {
        login();
        Joi mira = joiService.create("Mira");
        mira.setChatModel(createAI().getId());
        mira = joiService.save(mira);
        Conversation first = conversationService.create(mira, "private");
        Conversation second = conversationService.create(mira, "private");
        llm.enqueue(MockLLMResponse.text("Hello."), MockLLMResponse.text("Hello again."), MockLLMResponse.text("They greeted each other."));
        ChatMessage said = chatService.chat(mira, new TurnInput("I am Alex", null, false, false).in(first), null).get(30, TimeUnit.SECONDS).message();
        chatService.chat(mira, new TurnInput("I am Sam", null, false, false).in(second), null).get(30, TimeUnit.SECONDS);
        summarizerService.summarize(mira, said);
        long until = System.currentTimeMillis() + 30_000;
        while (summarizerService.prompt(mira, first, false) == null && System.currentTimeMillis() < until) {
            Thread.sleep(25);
        }

        String year = String.valueOf(LocalDate.now().getYear());
        assertThat(llm.getCompletionRequests()).hasSize(3).allSatisfy(request -> assertThat(request.getPromptText()).contains("Day 1, ")
                .doesNotContain(year).doesNotContainPattern("(Mon|Tues|Wednes|Thurs|Fri|Satur|Sun)day"));
        assertThat(llm.getCompletionRequests().get(1).getPromptText()).contains("I am Sam").doesNotContain("I am Alex");
        assertThat(summarizerService.prompt(mira, first, false)).contains("Day 1", "They greeted each other.");
        assertThat(summarizerService.prompt(mira, second, false)).isNull();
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
