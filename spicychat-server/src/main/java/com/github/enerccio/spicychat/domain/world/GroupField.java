package com.github.enerccio.spicychat.domain.world;

import com.github.enerccio.llm.commons.loc.LocalizationKey;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.loc.S_L;

import java.util.function.BiConsumer;
import java.util.function.Function;

/** The built-in properties of a group. The nearest value wins, but {@link #LORE} adds up from the outermost group inwards. */
public enum GroupField {

    LOCATION("Location", S_L.LABEL_GROUP_LOCATION, PersonaGroup::getLocation, PersonaGroup::setLocation),
    SETTING("World", S_L.LABEL_GROUP_SETTING, PersonaGroup::getSetting, PersonaGroup::setSetting),
    PERIOD("Period and calendar", S_L.LABEL_GROUP_PERIOD, PersonaGroup::getPeriod, PersonaGroup::setPeriod),
    TONE("Tone", S_L.LABEL_GROUP_TONE, PersonaGroup::getTone, PersonaGroup::setTone),
    RULES("Rules", S_L.LABEL_GROUP_RULES, PersonaGroup::getRules, PersonaGroup::setRules),
    RELATIONSHIPS("Relationships", S_L.LABEL_GROUP_RELATIONSHIPS, PersonaGroup::getRelationships, PersonaGroup::setRelationships),
    LORE("Lore", S_L.LABEL_GROUP_LORE, PersonaGroup::getLore, PersonaGroup::setLore);

    private final String promptName;
    private final S_L label;
    private final Function<PersonaGroup, String> get;
    private final BiConsumer<PersonaGroup, String> set;

    GroupField(String promptName, S_L label, Function<PersonaGroup, String> get, BiConsumer<PersonaGroup, String> set) {
        this.promptName = promptName;
        this.label = label;
        this.get = get;
        this.set = set;
    }

    /** What stands before the value in a prompt. */
    public String promptName() {
        return promptName;
    }

    public LocalizationKey label() {
        return label;
    }

    public String of(PersonaGroup group) {
        return get.apply(group);
    }

    public void set(PersonaGroup group, String value) {
        set.accept(group, value);
    }
}
