package com.github.enerccio.spicychat.domain.service.impl;

import com.github.enerccio.joi.domain.model.impl.settings.JoiUserSetting;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.spicychat.domain.model.Ability;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.service.AbilityService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;

/** The user's defaults are an attribute of the user's settings, by the keys of the abilities. */
public class AbilityServiceImpl implements AbilityService {

    private static final String ABILITIES = "spicychat.abilities";

    @Autowired
    private PersonaService personaService;
    @Autowired
    private SettingService settingService;
    @Autowired
    private PersonaGroupService personaGroupService;

    private static JsonObject own(JoiUserSetting setting) {
        return setting.getAttributes().get(ABILITIES) instanceof JsonObject chosen ? chosen : new JsonObject();
    }

    @Override
    @CommonTxReadOnly
    public boolean standard(Ability ability) throws Exception {
        JsonElement chosen = own(personaService.getUserSetting()).get(ability.key());
        return chosen == null || chosen.isJsonNull() ? ability.standard() : chosen.getAsBoolean();
    }

    @Override
    @CommonTx
    public void setStandard(Ability ability, boolean allowed) throws Exception {
        JoiUserSetting setting = personaService.getUserSetting();
        JsonObject chosen = own(setting).deepCopy();
        chosen.addProperty(ability.key(), allowed);
        setting.getAttributes().add(ABILITIES, chosen);
        settingService.save(setting);
    }

    private Inherited inherited(Ability ability, List<PersonaGroup> chain) throws Exception {
        // the nearest first
        for (PersonaGroup at : chain) {
            Boolean chosen = at.ability(ability);
            if (chosen != null) {
                return new Inherited(chosen, at);
            }
        }
        return new Inherited(standard(ability), null);
    }

    @Override
    @CommonTxReadOnly
    public Inherited inherited(Ability ability, PersonaGroup group) throws Exception {
        return inherited(ability, personaGroupService.chain(group));
    }

    private boolean allowed(PersonaCard card, Ability ability, List<PersonaGroup> chain) throws Exception {
        Boolean chosen = card.ability(ability);
        return chosen == null ? inherited(ability, chain).allowed() : chosen;
    }

    @Override
    @CommonTxReadOnly
    public boolean allowed(PersonaCard card, Ability ability) throws Exception {
        return allowed(card, ability, personaGroupService.chain(card.getGroup()));
    }

    @Override
    @CommonTxReadOnly
    public Set<String> withheld(PersonaCard card) throws Exception {
        List<PersonaGroup> chain = personaGroupService.chain(card.getGroup());
        Set<String> withheld = new HashSet<>();
        for (Ability ability : Ability.values()) {
            boolean allowed = allowed(card, ability, chain) && (ability != Ability.SORT_FILES || allowed(card, Ability.FILES, chain));
            if (!allowed) {
                withheld.addAll(ability.functions());
            }
        }
        return withheld;
    }
}
