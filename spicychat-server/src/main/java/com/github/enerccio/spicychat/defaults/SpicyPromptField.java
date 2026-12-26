package com.github.enerccio.spicychat.defaults;

import com.github.enerccio.joi.domain.persona.PromptField;
import com.github.enerccio.llm.commons.domain.templates.TemplateData;
import com.github.enerccio.spicychat.domain.templates.FirstMessageTemplateData;
import com.github.enerccio.spicychat.domain.templates.GroupDirectorTemplateData;
import com.github.enerccio.spicychat.domain.templates.GroupNoteTemplateData;
import com.github.enerccio.spicychat.domain.templates.GroupTurnTemplateData;
import com.github.enerccio.spicychat.domain.templates.OtherChatTemplateData;
import com.github.enerccio.spicychat.domain.templates.WakeTemplateData;
import com.github.enerccio.spicychat.domain.templates.WizardTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

import java.util.function.Function;

/** The prompt templates of the application beside the core's. What the user changes is stored by the name of the template. */
public enum SpicyPromptField implements PromptField {

    FIRST_MESSAGE_NOTE(5000, "firstMessageNote", FirstMessageTemplateData.class, S_L.LABEL_PROMPT_FIRST_MESSAGE, SpicyDefaults::firstMessageNote),
    GROUP_TURN(5010, "groupTurn", GroupTurnTemplateData.class, S_L.LABEL_PROMPT_GROUP_TURN, SpicyDefaults::groupTurn),
    GROUP_NOTE(5020, "groupNote", GroupNoteTemplateData.class, S_L.LABEL_PROMPT_GROUP_NOTE, SpicyDefaults::groupNote),
    GROUP_DIRECTOR(5030, "groupDirector", GroupDirectorTemplateData.class, S_L.LABEL_PROMPT_GROUP_DIRECTOR, SpicyDefaults::groupDirector),
    OTHER_CHAT(5040, "otherChat", OtherChatTemplateData.class, S_L.LABEL_PROMPT_OTHER_CHAT, SpicyDefaults::otherChat),
    WAKE(5050, "wake", WakeTemplateData.class, S_L.LABEL_PROMPT_WAKE, SpicyDefaults::wake),
    WIZARD_SYSTEM(5100, "wizardSystem", WizardTemplateData.class, S_L.LABEL_PROMPT_WIZARD_SYSTEM, SpicyDefaults::wizardSystem),
    WIZARD_QUESTIONS(5200, "wizardQuestions", WizardTemplateData.class, S_L.LABEL_PROMPT_WIZARD_QUESTIONS, SpicyDefaults::wizardQuestions),
    WIZARD_DRAFT(5300, "wizardDraft", WizardTemplateData.class, S_L.LABEL_PROMPT_WIZARD_DRAFT, SpicyDefaults::wizardDraft),
    WIZARD_FIELD(5400, "wizardField", WizardTemplateData.class, S_L.LABEL_PROMPT_WIZARD_FIELD, SpicyDefaults::wizardField);

    private final Definition definition;

    SpicyPromptField(int order, String templateName, Class<? extends TemplateData> dataClass, S_L label, Function<SpicyDefaults, String> fallback) {
        definition = new Definition(order, templateName, dataClass, label, attributes -> attributes.getApplicationPrompts().get(templateName),
                (attributes, value) -> {
                    if (value == null) {
                        attributes.getApplicationPrompts().remove(templateName);
                    } else {
                        attributes.getApplicationPrompts().put(templateName, value);
                    }
                }, defaults -> fallback.apply((SpicyDefaults) defaults));
    }

    @Override
    public Definition definition() {
        return definition;
    }
}
