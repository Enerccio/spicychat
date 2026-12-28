package com.github.enerccio.spicychat.defaults;

import com.github.enerccio.joi.domain.persona.PromptField;
import com.github.enerccio.llm.commons.domain.templates.TemplateData;
import com.github.enerccio.spicychat.domain.templates.CategoryNoteTemplateData;
import com.github.enerccio.spicychat.domain.templates.ClockNoteTemplateData;
import com.github.enerccio.spicychat.domain.templates.ScheduleNoteTemplateData;
import com.github.enerccio.spicychat.domain.templates.FirstMessageTemplateData;
import com.github.enerccio.spicychat.domain.templates.GroupDirectorTemplateData;
import com.github.enerccio.spicychat.domain.templates.GroupNoteTemplateData;
import com.github.enerccio.spicychat.domain.templates.GroupTurnTemplateData;
import com.github.enerccio.spicychat.domain.templates.OtherChatTemplateData;
import com.github.enerccio.spicychat.domain.templates.PhotoNoteTemplateData;
import com.github.enerccio.spicychat.domain.templates.LoreNoteTemplateData;
import com.github.enerccio.spicychat.domain.templates.ReactionAnswerTemplateData;
import com.github.enerccio.spicychat.domain.templates.ReactionTemplateData;
import com.github.enerccio.spicychat.domain.templates.RequestTemplateData;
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
    REACTION_NOTE(5060, "reactionNote", ReactionTemplateData.class, S_L.LABEL_PROMPT_REACTION, SpicyDefaults::reactionNote),
    REACTION_ANSWER(5065, "reactionAnswer", ReactionAnswerTemplateData.class, S_L.LABEL_PROMPT_REACTION_ANSWER, SpicyDefaults::reactionAnswer),
    LORE_NOTE(5070, "loreNote", LoreNoteTemplateData.class, S_L.LABEL_PROMPT_LORE, SpicyDefaults::loreNote),
    CATEGORY_NOTE(5080, "categoryNote", CategoryNoteTemplateData.class, S_L.LABEL_PROMPT_CATEGORIES, SpicyDefaults::categoryNote),
    SCHEDULE_NOTE(5083, "scheduleNote", ScheduleNoteTemplateData.class, S_L.LABEL_PROMPT_SCHEDULE, SpicyDefaults::scheduleNote),
    CLOCK_NOTE(5086, "clockNote", ClockNoteTemplateData.class, S_L.LABEL_PROMPT_CLOCK, SpicyDefaults::clockNote),
    REQUEST_NOTE(5090, "requestNote", RequestTemplateData.class, S_L.LABEL_PROMPT_REQUEST, SpicyDefaults::requestNote),
    PHOTO_NOTE(5095, "photoNote", PhotoNoteTemplateData.class, S_L.LABEL_PROMPT_PHOTO, SpicyDefaults::photoNote),
    WIZARD_SYSTEM(5100, "wizardChatSystem", WizardTemplateData.class, S_L.LABEL_PROMPT_WIZARD_SYSTEM, SpicyDefaults::wizardSystem),
    WIZARD_GROUP_SYSTEM(5110, "wizardGroupSystem", WizardTemplateData.class, S_L.LABEL_PROMPT_WIZARD_GROUP_SYSTEM, SpicyDefaults::wizardGroupSystem),
    WIZARD_TURN(5200, "wizardTurn", WizardTemplateData.class, S_L.LABEL_PROMPT_WIZARD_TURN, SpicyDefaults::wizardTurn),
    WIZARD_ASK(5300, "wizardAsk", WizardTemplateData.class, S_L.LABEL_PROMPT_WIZARD_ASK, SpicyDefaults::wizardAsk),
    WIZARD_WRITE(5400, "wizardWrite", WizardTemplateData.class, S_L.LABEL_PROMPT_WIZARD_WRITE, SpicyDefaults::wizardWrite),
    WIZARD_REWRITE(5500, "wizardRewrite", WizardTemplateData.class, S_L.LABEL_PROMPT_WIZARD_REWRITE, SpicyDefaults::wizardRewrite);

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
