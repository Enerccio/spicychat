package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.joi.domain.persona.PromptField;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;

/**
 * A group of personas and of other groups: a world, a place, a household. What is set here is inherited by the groups below it
 * ({@link com.github.enerccio.spicychat.domain.world.GroupField}).
 */
@Entity
@Table(name = "persona_groups")
public class PersonaGroup extends ExtendableEntity {

    @Column(nullable = false)
    private String name;

    /** The group it is in, null at the top. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    @CleanupReference(Policy.WEAK)
    private PersonaGroup parent;

    /** Its place among the groups beside it. */
    @Column(nullable = false)
    private int sortOrder;

    /** The uuid of its icon. */
    @ExtendedAttribute
    @Transient
    private String picture;

    @ExtendedAttribute
    @Transient
    private String location;

    /** The world. */
    @ExtendedAttribute
    @Transient
    private String setting;

    /** When it plays, and its calendar. */
    @ExtendedAttribute
    @Transient
    private String period;

    @ExtendedAttribute
    @Transient
    private String tone;

    @ExtendedAttribute
    @Transient
    private String rules;

    @ExtendedAttribute
    @Transient
    private String relationships;

    /** Adds to the lore of the groups above, all the others replace theirs. */
    @ExtendedAttribute
    @Transient
    private String lore;

    /** What a chat of those in it is in the story ({@code ChatMediumService}); null for the inherited one. */
    @ExtendedAttribute
    @Transient
    private String medium;

    /** What those in it may do by themselves, by the key of the {@link Ability}: true or false; one that is missing is inherited. */
    @ExtendedAttribute(inject = true, injectPrefix = "abilities")
    @Transient
    private Map<String, String> abilities = new LinkedHashMap<>();

    /** What the user can do instead of writing in the chats of all in the group. */
    @ExtendedAttribute(inject = true, injectPrefix = "actions")
    @Transient
    private List<ChatAction> actions = new ArrayList<>();

    /** What the personas in it can ask the user to do in a chat. */
    @ExtendedAttribute(inject = true, injectPrefix = "requests")
    @Transient
    private List<PersonaRequest> requests = new ArrayList<>();

    /** The user's own properties. */
    @ExtendedAttribute(inject = true, injectPrefix = "custom")
    @Transient
    private List<NamedText> custom = new ArrayList<>();

    /** What the personas in it fill in themselves in each chat, such as where they are: the name, and what it is about. */
    @ExtendedAttribute(inject = true, injectPrefix = "categories")
    @Transient
    private List<NamedText> categories = new ArrayList<>();

    /** The prompt templates of all in the group, by the name of the template; one that is missing is inherited. */
    @ExtendedAttribute(inject = true, injectPrefix = "templates")
    @Transient
    private Map<String, String> templates = new LinkedHashMap<>();

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public PersonaGroup getParent() {
        return parent;
    }

    public void setParent(PersonaGroup parent) {
        this.parent = parent;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getPicture() {
        return picture;
    }

    public void setPicture(String picture) {
        this.picture = picture;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getSetting() {
        return setting;
    }

    public void setSetting(String setting) {
        this.setting = setting;
    }

    public String getPeriod() {
        return period;
    }

    public void setPeriod(String period) {
        this.period = period;
    }

    public String getTone() {
        return tone;
    }

    public void setTone(String tone) {
        this.tone = tone;
    }

    public String getRules() {
        return rules;
    }

    public void setRules(String rules) {
        this.rules = rules;
    }

    public String getRelationships() {
        return relationships;
    }

    public void setRelationships(String relationships) {
        this.relationships = relationships;
    }

    public String getLore() {
        return lore;
    }

    public void setLore(String lore) {
        this.lore = lore;
    }

    public List<NamedText> getCustom() {
        if (custom == null) {
            custom = new ArrayList<>();
        }
        return custom;
    }

    public void setCustom(List<NamedText> custom) {
        this.custom = custom == null ? new ArrayList<>() : new ArrayList<>(custom);
    }

    public List<NamedText> getCategories() {
        if (categories == null) {
            categories = new ArrayList<>();
        }
        return categories;
    }

    public void setCategories(List<NamedText> categories) {
        this.categories = categories == null ? new ArrayList<>() : new ArrayList<>(categories);
    }

    public String getMedium() {
        return medium;
    }

    public void setMedium(String medium) {
        this.medium = medium;
    }

    public Map<String, String> getAbilities() {
        if (abilities == null) {
            abilities = new LinkedHashMap<>();
        }
        return abilities;
    }

    public void setAbilities(Map<String, String> abilities) {
        this.abilities = abilities == null ? new LinkedHashMap<>() : new LinkedHashMap<>(abilities);
    }

    /** What is chosen here for the ability, null for the inherited choice. */
    public Boolean ability(Ability ability) {
        String chosen = getAbilities().get(ability.key());
        return chosen == null ? null : Boolean.valueOf(chosen);
    }

    /** Chooses for the ability, null for the inherited choice. */
    public void setAbility(Ability ability, Boolean allowed) {
        if (allowed == null) {
            getAbilities().remove(ability.key());
        } else {
            getAbilities().put(ability.key(), allowed.toString());
        }
    }

    public Map<String, String> getTemplates() {
        if (templates == null) {
            templates = new LinkedHashMap<>();
        }
        return templates;
    }

    public void setTemplates(Map<String, String> templates) {
        this.templates = templates == null ? new LinkedHashMap<>() : new LinkedHashMap<>(templates);
    }

    /** What is set here for the template, null for the inherited one. */
    public String template(PromptField field) {
        return StringUtils.defaultIfBlank(getTemplates().get(field.templateName()), null);
    }

    /** Sets the template; a blank one is inherited. */
    public void setTemplate(PromptField field, String text) {
        if (StringUtils.isBlank(text)) {
            getTemplates().remove(field.templateName());
        } else {
            getTemplates().put(field.templateName(), text);
        }
    }

    public List<ChatAction> getActions() {
        if (actions == null) {
            actions = new ArrayList<>();
        }
        return actions;
    }

    public void setActions(List<ChatAction> actions) {
        this.actions = actions == null ? new ArrayList<>() : new ArrayList<>(actions);
    }

    public List<PersonaRequest> getRequests() {
        if (requests == null) {
            requests = new ArrayList<>();
        }
        return requests;
    }

    public void setRequests(List<PersonaRequest> requests) {
        this.requests = requests == null ? new ArrayList<>() : new ArrayList<>(requests);
    }
}
