package com.github.enerccio.spicychat;

import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.model.impl.OpenAICompatible;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMRequest;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.domain.schedule.Timetable;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.WizardCall;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaDraftService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.wizard.PersonaWizard;
import com.github.enerccio.spicychat.domain.wizard.WizardField;
import com.github.enerccio.spicychat.domain.model.NamedText;
import com.github.enerccio.spicychat.domain.model.WizardMessage;
import com.github.enerccio.spicychat.domain.wizard.GroupWizard;
import com.github.enerccio.spicychat.domain.wizard.Wizard;
import com.github.enerccio.spicychat.domain.wizard.WizardBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The wizards: a chat in which the model asks and fills the draft, with what it may and may not do on the way. */
class WizardTest extends PlatformTestBase {

    @Autowired
    private PersonaWizard wizard;
    @Autowired
    private GroupWizard groupWizard;
    @Autowired
    private PersonaDraftService drafts;
    @Autowired
    private PersonaCardService cards;
    @Autowired
    private PersonaGroupService groups;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private SettingService settingService;

    @Autowired
    private AIService aiService;

    private PersonaGroup world;
    private PersonaDraft draft;

    @BeforeEach
    void setUp() throws Exception {
        login();
        var setting = personaService.getUserSetting();
        setting.setChatModel(createAI().getId());
        settingService.save(setting);
        world = groups.create("Aldermoor", null);
        world.setRules("Magic is forbidden");
        world.setLore("The tower burned.");
        world = groups.save(world);
        PersonaCard kairo = cards.create("Kairo", world);
        kairo.setAbout("{{char}} is the smith.");
        cards.save(kairo);
        draft = new PersonaDraft();
        draft.setGroupUuid(world.getUuid());
        draft = drafts.save(draft);
    }

    /** Runs the turn and stores the draft after it, as the page does. */
    private void run(Wizard of, Wizard.Request request) throws Exception {
        of.run(request, (message, written) -> of.take(draft, request, message, written), new CancellationToken());
        assertThat(of.end(draft)).isNull();
        draft = drafts.findForUser(drafts.save(draft).getUuid());
    }

    private void say(String words) throws Exception {
        run(wizard, wizard.say(draft, words));
    }

    private static MockLLMResponse fields(String json) {
        return MockLLMResponse.toolCall("write_fields", json);
    }

    private MockLLMRequest last() {
        return llm.getCompletionRequests().getLast();
    }

    @Test
    void theTemplatesOfTheGroupCount() throws Exception {
        world.setTemplate(SpicyPromptField.WIZARD_SYSTEM, "ONLY SAILORS HERE");
        world.setTemplate(SpicyPromptField.WIZARD_ASK, "Ask about the sea.");
        world = groups.save(world);
        llm.enqueue(MockLLMResponse.text("Which ship?"));
        run(wizard, wizard.ask(draft));
        assertThat(last().getPromptText()).contains("ONLY SAILORS HERE", "Ask about the sea.");
    }

    @Test
    void aChatMakesAPersona() throws Exception {
        llm.enqueue(MockLLMResponse.toolCall("ask_user", "{\"questions\":[{\"question\":\"What does she hide?\",\"suggestions\":[\"A wreck\",\"A letter\"]}]}"));
        say("A lighthouse keeper");
        assertThat(llm.getCompletionRequests()).as("a question ends the turn").hasSize(1);
        assertThat(last().getPromptText()).contains("A lighthouse keeper", "Magic is forbidden", "Kairo is the smith.", "HOW THEY WILL TALK", "messaging app on your phones",
                "use {{char}} for the persona and {{user}} for the user");
        assertThat(draft.getMessages()).hasSize(2);
        assertThat(draft.getMessages().getLast().getQuestions().getFirst().getSuggestions()).containsExactly("A wreck", "A letter");

        llm.enqueue(fields("{\"name\":\"Mira\",\"age\":34,\"about\":\"{{char}} keeps the light.\",\"examples\":[\"Go away.\",\"Stay.\"],\"talkativeness\":2}"));
        llm.enqueue(MockLLMResponse.text("She is there. What about her past?"));
        say("What does she hide?\nA wreck");
        assertThat(draft.getMessages()).hasSize(5);
        assertThat(draft.getMessages().get(3).getWritten()).containsExactly("name", "age", "about", "examples", "talkativeness");
        assertThat(draft.getMessages().getLast().getText()).isEqualTo("She is there. What about her past?");
        // the same start for every request of the draft
        List<MockLLMRequest> requests = llm.getCompletionRequests();
        assertThat(requests.getLast().getMessages("system")).isEqualTo(requests.getFirst().getMessages("system"));
        assertThat(requests.getLast().getBody().get("tools")).isEqualTo(requests.getFirst().getBody().get("tools"));
        assertThat(requests.getLast().getRawBody()).contains("The user sees the questions", "Written: name, age, about, examples, talkativeness.");

        wizard.finish(draft);
        PersonaCard mira = cards.findPersonas().stream().filter(card -> "Mira".equals(name(card))).findFirst().orElseThrow();
        assertThat(mira.getAge()).isEqualTo(34);
        assertThat(mira.getAbout()).isEqualTo("{{char}} keeps the light.");
        assertThat(mira.getExamples()).isEqualTo("Go away.\nStay.");
        assertThat(mira.getTalkativeness()).isEqualTo(2);
        assertThat(mira.getGroup().getName()).isEqualTo("Aldermoor");
        assertThat(drafts.findAllForUser()).isEmpty();
    }

    private String name(PersonaCard card) {
        try {
            return cards.name(card);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void theModelIsToldWhatTheUserChangedByHand() throws Exception {
        llm.enqueue(fields("{\"name\":\"Mira\",\"about\":\"Old.\"}"), MockLLMResponse.text("Done."));
        say("Begin");
        assertThat(last().getPromptText()).doesNotContain("changed the draft by hand");
        draft.getFields().put("about", "Mine.");
        draft.getFields().remove("name");
        draft.getLocked().add("about");
        llm.enqueue(MockLLMResponse.text("I see."));
        say("Look");
        String sent = draft.getMessages().get(3).getSent();
        assertThat(sent).contains("changed the draft by hand", "about: Mine.", "name: (empty now)", "locked, which you can't change: about", "Look");
        assertThat(draft.getMessages().get(3).getText()).isEqualTo("Look");
        llm.enqueue(MockLLMResponse.text("Yes."));
        say("And now");
        assertThat(draft.getMessages().get(5).getSent()).as("told once").isEqualTo("And now");
        assertThat(last().getRawBody()).as("and kept in the history").contains("about: Mine.");
    }

    @Test
    void thePersonasOfTheGroupCanBeRead() throws Exception {
        PersonaCard kairo = cards.findIn(world).getFirst();
        kairo.setAge(41);
        kairo.setLooks("A burned hand.");
        kairo.setBackstory("{{char}} lost his brother in the tower. " + "x".repeat(3000));
        cards.save(kairo);
        cards.create("Kairona", world);
        cards.create("Stranger", null);
        llm.enqueue(MockLLMResponse.toolCall("read_persona", "{\"name\":\"kairo\"}"));
        llm.enqueue(MockLLMResponse.toolCall("read_persona", "{\"name\":\"Kai\"}"));
        llm.enqueue(MockLLMResponse.toolCall("read_persona", "{\"name\":\"Stranger\"}"));
        llm.enqueue(MockLLMResponse.text("She could be his sister."));
        say("Someone who knows Kairo");
        assertThat(llm.getCompletionRequests().getFirst().getPromptText()).contains("- Kairo, 41: Kairo is the smith. Looks: A burned hand.", "- Kairona").doesNotContain("lost his brother", "Stranger");
        List<WizardCall> calls = draft.getMessages().stream().flatMap(message -> message.getCalls().stream()).toList();
        assertThat(calls.getFirst().getResult()).startsWith("Name: Kairo\nAge: 41\n\nAbout:\nKairo is the smith.\n\nPast:\nKairo lost his brother in the tower.").endsWith("Looks:\nA burned hand.").hasSizeLessThan(2300);
        assertThat(calls.get(1).getResult()).contains("may be more than one. There are: Kairo, Kairona");
        assertThat(calls.get(2).getResult()).contains("There is no persona Stranger");
        assertThat(calls).extracting(WizardCall::isFailed).containsExactly(false, true, true);
        assertThat(WizardBase.readIn(draft.getMessages().get(1))).containsExactly("Kairo");
        assertThat(draft.getMessages()).noneMatch(WizardBase::lookedUpIn);
    }

    @Test
    void whatIsLockedStaysAndOneFieldIsOneField() throws Exception {
        draft.getFields().put("looks", "Tall.");
        draft.getLocked().add("looks");
        llm.enqueue(fields("{\"name\":\"Mira\",\"about\":\"New.\",\"looks\":\"Short.\"}"), MockLLMResponse.text("Done."));
        run(wizard, wizard.write(draft));
        assertThat(draft.getFields()).containsEntry("name", "Mira").containsEntry("looks", "Tall.").containsEntry("about", "New.");
        assertThat(last().getRawBody()).contains("Left as the user wants them: looks.");
        assertThat(draft.getMessages().get(1).getKept()).as("the page says it").containsExactly("looks");

        llm.enqueue(fields("{\"backstory\":\"Lost at sea.\",\"about\":\"Other.\"}"), MockLLMResponse.text("Done."));
        run(wizard, wizard.rewrite(draft, WizardField.BACKSTORY.key(), "sadder"));
        assertThat(draft.getFields()).containsEntry("backstory", "Lost at sea.").containsEntry("about", "New.");
        assertThat(last().getPromptText()).contains("sadder", "backstory");
    }

    @Test
    void theModelIsToldWhatIsWrongAndTriesAgain() throws Exception {
        llm.enqueue(fields("{\"name\":\"Mira\",\"age\":16,\"about\":\"Young.\"}"), fields("{\"name\":\"Mira\",\"age\":26,\"about\":\"Grown.\"}"), MockLLMResponse.text("Done."));
        say("Make her");
        assertThat(draft.getFields()).containsEntry("age", "26").containsEntry("about", "Grown.");
        assertThat(draft.getMessages().get(1).getCalls().getFirst().isFailed()).isTrue();
        assertThat(draft.getMessages().get(1).getWritten()).isEmpty();
        assertThat(last().getRawBody()).contains("18");
    }

    @Test
    void aCallWrittenAsTextIsMade() throws Exception {
        llm.enqueue(MockLLMResponse.text("Here she is. <call:write_fields{name:<|\"|>Mira<|\"|>} />"), MockLLMResponse.text("Done."));
        say("Make her");
        assertThat(draft.getFields()).containsEntry("name", "Mira");
        assertThat(draft.getMessages().get(1).getText()).isEqualTo("Here she is.");
    }

    @Test
    void aTurnWithoutAnAnswerLeavesNothingBehind() throws Exception {
        CancellationToken token = new CancellationToken();
        token.cancel();
        Wizard.Request request = wizard.say(draft, "Hello");
        assertThatThrownBy(() -> wizard.run(request, (_, _) -> {
        }, token)).isInstanceOf(CancellationException.class);
        assertThat(llm.getCompletionRequests()).isEmpty();
        assertThat(wizard.end(draft)).isEqualTo("Hello");
        assertThat(draft.getMessages()).isEmpty();
    }

    @Test
    void aChatThatIsTooLongIsCutAndTheDraftIsToldAgain() throws Exception {
        var ai = createAI();
        ai.setMaxContext(8000);
        ai.setMaxCompletionTokens(500);
        ai = (OpenAICompatible) aiService.save(ai);
        var setting = personaService.getUserSetting();
        setting.setChatModel(ai.getId());
        settingService.save(setting);
        draft.getFields().put("name", "Mira");
        for (int n = 0; n < 6; n++) {
            llm.enqueue(MockLLMResponse.text("word ".repeat(900)));
            say("Message " + n);
        }
        assertThat(draft.getMessages()).as("the page keeps all").hasSize(12);
        assertThat(draft.getSince()).isPositive();
        assertThat(last().getRawBody()).doesNotContain("Message 0").contains("Message 5", "name: Mira");
        assertThat(draft.getMessages().get(draft.getSince()).isFromUser()).isTrue();
    }

    @Test
    void aPersonaIsReworkedWithHerOwnMediumAndNothingChangesBeforeTheEnd() throws Exception {
        PersonaCard kairo = cards.findPersonas().getFirst();
        kairo.setMedium("letters");
        kairo = cards.save(kairo);
        draft = new PersonaDraft();
        draft.setPersonaUuid(kairo.getUuid());
        wizard.fill(draft);
        draft = drafts.save(draft);
        llm.enqueue(fields("{\"name\":\"Kai\",\"about\":\"{{char}} was the smith.\"}"), MockLLMResponse.text("Done."));
        say("He is retired now");
        assertThat(last().getPromptText()).contains("letters to each other by hand", "about: {{char}} is the smith.").doesNotContain("messaging app");
        assertThat(cards.findForUser(kairo.getUuid()).getAbout()).isEqualTo("{{char}} is the smith.");
        wizard.finish(draft);
        assertThat(cards.findPersonas()).hasSize(1);
        assertThat(cards.name(cards.findForUser(kairo.getUuid()))).isEqualTo("Kai");
        assertThat(cards.findForUser(kairo.getUuid()).getAbout()).isEqualTo("{{char}} was the smith.");
    }

    @Test
    void theScheduleIsWrittenAsLinesAndSwitchedOn() throws Exception {
        PersonaCard kairo = cards.findPersonas().getFirst();
        draft = new PersonaDraft();
        draft.setPersonaUuid(kairo.getUuid());
        wizard.fill(draft);
        draft = drafts.save(draft);
        llm.enqueue(fields("{\"schedule\":\"He works a lot\"}"), fields("{\"schedule\":[\"Mon-Fri 8:00-16:00 | Works the forge | the smithy\",\"Sun 10:00-11:00 | Church\"]}"),
                MockLLMResponse.text("Done."));
        say("He works in the mornings");
        assertThat(draft.getMessages().stream().flatMap(message -> message.getCalls().stream()).filter(call -> call.isFailed())).as("it is told how a line looks").singleElement()
                .satisfies(call -> assertThat(call.getResult()).contains("He works a lot", "Mon-Fri 09:00-17:00 |"));
        String lines = "Mon-Fri 08:00-16:00 | Works the forge | the smithy\nSun 10:00-11:00 | Church";
        assertThat(draft.getFields()).containsEntry("schedule", lines);
        wizard.finish(draft);
        kairo = cards.findForUser(kairo.getUuid());
        assertThat(kairo.isScheduled()).isTrue();
        assertThat(Timetable.text(kairo.getSchedule())).isEqualTo(lines);

        // switched off by hand, it stays so while its lines stay
        kairo.setScheduled(false);
        kairo = cards.save(kairo);
        draft = new PersonaDraft();
        draft.setPersonaUuid(kairo.getUuid());
        wizard.fill(draft);
        assertThat(draft.getFields()).containsEntry("schedule", lines);
        wizard.finish(drafts.save(draft));
        assertThat(cards.findForUser(kairo.getUuid()).isScheduled()).isFalse();
    }

    @Test
    void aChatMakesAGroupInsideAnother() throws Exception {
        groups.create("The Mill", world);
        llm.enqueue(fields("{\"name\":\"The Inn\",\"location\":\"By the bridge.\",\"world\":\"Low ceilings.\"}"),
                MockLLMResponse.toolCall("write_property", "{\"name\":\"Currency\",\"text\":\"Copper.\"}"), MockLLMResponse.text("Done."));
        run(groupWizard, groupWizard.say(draft, "An inn"));
        assertThat(last().getPromptText()).contains("Magic is forbidden", "The tower burned.", "- The Mill");
        assertThat(draft.getFields()).containsEntry("own:Currency", "Copper.");
        groupWizard.finish(draft);
        PersonaGroup inn = groups.findChildren(world).stream().filter(group -> group.getName().equals("The Inn")).findFirst().orElseThrow();
        assertThat(inn.getLocation()).isEqualTo("By the bridge.");
        assertThat(inn.getSetting()).isEqualTo("Low ceilings.");
        assertThat(inn.getRules()).isNull();
        assertThat(inn.getCustom()).extracting(NamedText::getName, NamedText::getText).containsExactly(org.assertj.core.groups.Tuple.tuple("Currency", "Copper."));
        assertThat(drafts.findAllForUser()).isEmpty();
    }

    @Test
    void aGroupIsReworkedAndKeepsWhatTheWizardDoesNotKnow() throws Exception {
        world.setMedium("letters");
        world.setCustom(new ArrayList<>(List.of(new NamedText("Currency", "Copper."), new NamedText("Drink", "Ale."))));
        world = groups.save(world);
        draft = new PersonaDraft();
        draft.setReworkedGroupUuid(world.getUuid());
        groupWizard.fill(draft);
        draft = drafts.save(draft);
        llm.enqueue(MockLLMResponse.toolCall("write_property", "{\"name\":\"currency\",\"text\":\"Silver.\"}"),
                MockLLMResponse.toolCall("write_property", "{\"name\":\"Drink\",\"text\":\"\"}"), MockLLMResponse.text("Done."));
        run(groupWizard, groupWizard.say(draft, "They are rich now and don't drink"));
        assertThat(last().getPromptText()).contains("Kairo is the smith.", "Currency: Copper.").doesNotContain("THE WORLD AROUND IT");
        groupWizard.finish(draft);
        PersonaGroup stored = groups.findForUser(world.getUuid());
        assertThat(stored.getCustom()).extracting(NamedText::getName, NamedText::getText).containsExactly(org.assertj.core.groups.Tuple.tuple("Currency", "Silver."));
        assertThat(stored.getMedium()).isEqualTo("letters");
        assertThat(stored.getRules()).isEqualTo("Magic is forbidden");
        assertThat(stored.getLore()).isEqualTo("The tower burned.");
    }

    @Test
    void withoutAModelItSaysSo() throws Exception {
        var setting = personaService.getUserSetting();
        setting.setChatModel(null);
        settingService.save(setting);
        assertThatThrownBy(() -> wizard.say(draft, "Hello")).isInstanceOf(Wizard.NoModelException.class);
        assertThat(draft.getMessages()).isEmpty();
    }
}
