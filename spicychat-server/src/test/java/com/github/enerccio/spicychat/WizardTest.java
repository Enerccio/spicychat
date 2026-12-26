package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMRequest;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaDraftService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.wizard.PersonaWizard;
import com.github.enerccio.spicychat.domain.wizard.WizardField;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.concurrent.CancellationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The persona wizard: from an idea and a few answers to a persona, with what the model may and may not do on the way. */
class WizardTest extends PlatformTestBase {

    @Autowired
    private PersonaWizard wizard;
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

    private PersonaDraft draft;

    @BeforeEach
    void setUp() throws Exception {
        login();
        var setting = personaService.getUserSetting();
        setting.setChatModel(createAI().getId());
        settingService.save(setting);
        PersonaGroup world = groups.create("Aldermoor", null);
        world.setRules("Magic is forbidden");
        groups.save(world);
        PersonaCard kairo = cards.create("Kairo", world);
        kairo.setAbout("{{char}} is the smith.");
        cards.save(kairo);
        draft = new PersonaDraft();
        draft.setGroupUuid(world.getUuid());
        draft.setIdea("A lighthouse keeper");
        draft = drafts.save(draft);
    }

    private void take(PersonaWizard.Answer answer) {
        wizard.take(draft, answer);
    }

    private static MockLLMResponse fields(String json) {
        return MockLLMResponse.toolCall("write_fields", json);
    }

    @Test
    void anIdeaAndAFewAnswersMakeAPersona() throws Exception {
        llm.enqueue(MockLLMResponse.toolCall("ask_user", "{\"questions\":[{\"question\":\"What does she hide?\",\"suggestions\":[\"A wreck\",\"A letter\"]}]}"));
        take(wizard.ask(draft, new CancellationToken()));
        assertThat(draft.getQuestions()).hasSize(1);
        assertThat(draft.getQuestions().getFirst().getSuggestions()).containsExactly("A wreck", "A letter");
        draft.getQuestions().getFirst().setAnswer("A wreck");
        assertThat(llm.getCompletionRequests().getFirst().getPromptText()).contains("A lighthouse keeper", "Magic is forbidden", "Kairo is the smith.");

        llm.enqueue(fields("{\"name\":\"Mira\",\"age\":34,\"about\":\"{{char}} keeps the light.\",\"examples\":[\"Go away.\",\"Stay.\"],\"talkativeness\":2,\"first_message\":\"Who is there, {{user}}?\"}"));
        take(wizard.write(draft, new CancellationToken()));
        List<MockLLMRequest> requests = llm.getCompletionRequests();
        assertThat(requests.getLast().getPromptText()).contains("What does she hide?", "A wreck");
        // the same start for every request of the draft
        assertThat(requests.getLast().getMessages("system")).isEqualTo(requests.getFirst().getMessages("system"));
        assertThat(requests.getLast().getBody().get("tools")).isEqualTo(requests.getFirst().getBody().get("tools"));

        PersonaCard mira = wizard.finish(drafts.save(draft));
        assertThat(cards.name(mira)).isEqualTo("Mira");
        assertThat(mira.getAge()).isEqualTo(34);
        assertThat(mira.getAbout()).isEqualTo("{{char}} keeps the light.");
        assertThat(mira.getExamples()).isEqualTo("Go away.\nStay.");
        assertThat(mira.getTalkativeness()).isEqualTo(2);
        assertThat(mira.getGroup().getName()).isEqualTo("Aldermoor");
        assertThat(drafts.findAllForUser()).isEmpty();
    }

    @Test
    void theModelKnowsHowTheyWillTalk() throws Exception {
        llm.enqueue(fields("{\"name\":\"Mira\",\"about\":\"New.\"}"));
        wizard.write(draft, new CancellationToken());
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("HOW THEY WILL TALK", "messaging app on your phones");

        PersonaCard kairo = cards.findPersonas().getFirst();
        kairo.setMedium("letters");
        kairo = cards.save(kairo);
        PersonaDraft rework = new PersonaDraft();
        wizard.fill(rework, kairo);
        llm.enqueue(fields("{\"about\":\"New.\"}"));
        wizard.write(drafts.save(rework), new CancellationToken());
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("letters to each other by hand").doesNotContain("messaging app");
    }

    @Test
    void theModelIsToldWhatIsWrongAndTriesAgain() throws Exception {
        llm.enqueue(MockLLMResponse.text("Sure, here she is."));
        llm.enqueue(fields("{\"name\":\"Mira\",\"age\":16,\"about\":\"Young.\"}"));
        llm.enqueue(fields("{\"name\":\"Mira\",\"age\":26,\"about\":\"Grown.\"}"));
        PersonaWizard.Answer answer = wizard.write(draft, new CancellationToken());
        assertThat(answer.fields()).containsEntry("age", "26").containsEntry("about", "Grown.");
        assertThat(llm.getCompletionRequests()).hasSize(3);
        assertThat(llm.getCompletionRequests().getLast().getRawBody()).contains("18");
    }

    @Test
    void aModelThatNeverAnswersWithAFunctionIsGivenUp() throws Exception {
        for (int n = 0; n < 4; n++) {
            llm.enqueue(MockLLMResponse.text("No."));
        }
        assertThatThrownBy(() -> wizard.ask(draft, new CancellationToken())).isInstanceOf(IllegalStateException.class).hasMessageContaining("ask_user");
        assertThat(llm.getCompletionRequests()).hasSize(4);
    }

    @Test
    void whatIsLockedOrGivenStays() throws Exception {
        draft.setName("Mira");
        draft.getFields().put("looks", "Tall.");
        draft.getLocked().add("looks");
        llm.enqueue(fields("{\"name\":\"Bob\",\"about\":\"New.\",\"looks\":\"Short.\"}"));
        take(wizard.write(draft, new CancellationToken()));
        assertThat(draft.getFields()).containsEntry("name", "Mira").containsEntry("looks", "Tall.").containsEntry("about", "New.");

        llm.enqueue(fields("{\"backstory\":\"Lost at sea.\",\"about\":\"Other.\"}"));
        take(wizard.rewrite(draft, WizardField.BACKSTORY, "sadder", new CancellationToken()));
        assertThat(draft.getFields()).containsEntry("backstory", "Lost at sea.").containsEntry("about", "New.");
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("sadder", "backstory");
    }

    @Test
    void aPersonaIsReworkedAndNothingChangesBeforeTheEnd() throws Exception {
        PersonaCard kairo = cards.findPersonas().getFirst();
        PersonaDraft rework = new PersonaDraft();
        wizard.fill(rework, kairo);
        rework = drafts.save(rework);
        rework.getFields().put("name", "Kai");
        rework.getFields().put("about", "{{char}} was the smith.");
        assertThat(cards.findForUser(kairo.getUuid()).getAbout()).isEqualTo("{{char}} is the smith.");
        PersonaCard done = wizard.finish(rework);
        assertThat(done.getId()).isEqualTo(kairo.getId());
        assertThat(cards.findPersonas()).hasSize(1);
        assertThat(cards.name(cards.findForUser(kairo.getUuid()))).isEqualTo("Kai");
        assertThat(cards.findForUser(kairo.getUuid()).getAbout()).isEqualTo("{{char}} was the smith.");
    }

    @Test
    void aStoppedRequestEnds() throws Exception {
        CancellationToken token = new CancellationToken();
        token.cancel();
        assertThatThrownBy(() -> wizard.write(draft, token)).isInstanceOf(CancellationException.class);
        assertThat(llm.getCompletionRequests()).isEmpty();
    }

    @Test
    void withoutAModelItSaysSo() throws Exception {
        var setting = personaService.getUserSetting();
        setting.setChatModel(null);
        settingService.save(setting);
        assertThatThrownBy(() -> wizard.ask(draft, new CancellationToken())).isInstanceOf(PersonaWizard.NoModelException.class);
    }
}
