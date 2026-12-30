package com.github.enerccio.spicychat.domain.world;

import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.persona.JoiPromptField;
import com.github.enerccio.joi.domain.persona.PromptField;
import com.github.enerccio.joi.domain.persona.PromptFields;
import com.github.enerccio.joi.domain.persona.PromptInheritance;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.loc.LocalizationKey;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.loc.S_L;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/** The prompt templates of the groups: a persona without her own uses that of the nearest group around her, before the user's. */
public class GroupTemplates implements PromptInheritance {

    /** They describe a 3D model, which belongs to the user and not to a persona or a group. */
    private static final Set<PromptField> OF_MODELS = Set.of(JoiPromptField.SELF_IMAGE_PROMPT, JoiPromptField.PART_IMAGE_PROMPT, JoiPromptField.OUTFIT_IMAGE_PROMPT);

    /** A template and the group it is set in. */
    public record Found(String text, PersonaGroup group) {
    }

    @Autowired
    @Lazy
    private PersonaCardService personaCardService;
    @Autowired
    @Lazy
    private PersonaGroupService personaGroupService;
    @Autowired
    @Lazy
    private PromptFields promptFields;

    /** The templates a group can have. */
    public List<PromptField> fields() {
        return promptFields.all().stream().filter(field -> !OF_MODELS.contains(field)).toList();
    }

    /** The template of the nearest group that sets it, null for none. The groups are those of {@link PersonaGroupService#chain}. */
    public static Found nearest(List<PersonaGroup> chain, PromptField field) {
        for (PersonaGroup group : chain) {
            String text = group.template(field);
            if (text != null) {
                return new Found(text, group);
            }
        }
        return null;
    }

    /** What the group and those around it set for the template, null for nothing or no group. */
    @CommonTx
    public String of(PersonaGroup group, PromptField field) throws Exception {
        Found found = nearest(personaGroupService.chain(group), field);
        return found == null ? null : found.text();
    }

    @Override
    @CommonTx
    public String inherited(Joi joi, PromptField field) throws Exception {
        return of(personaCardService.of(joi).getGroup(), field);
    }

    @Override
    public LocalizationKey hint() {
        return S_L.HELP_PERSONA_TEMPLATES;
    }
}
