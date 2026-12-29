package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.joi.domain.model.impl.Joi;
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
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the application knows of a persona beside the core: who she is, where she belongs and how she looks on the grid. One for each
 * {@link Joi}, which has her name, model, voice, moods, memories and bodies.
 */
@Entity
@Table(name = "persona_cards")
public class PersonaCard extends ExtendableEntity {

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "joi_id", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private Joi joi;

    /** Null at the top. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "group_id")
    @CleanupReference(Policy.WEAK)
    private PersonaGroup group;

    @Column(nullable = false)
    private int sortOrder;

    /** Who she is and how she talks. */
    @ExtendedAttribute
    @Transient
    private String about;

    @ExtendedAttribute
    @Transient
    private String backstory;

    /** Whole years, 18 or more; null when it is not given. */
    @ExtendedAttribute
    @Transient
    private Integer age;

    /** How she looks, while she has no body. */
    @ExtendedAttribute
    @Transient
    private String looks;

    /** Lines as she would say them. */
    @ExtendedAttribute
    @Transient
    private String examples;

    /** What a new chat starts with, blank when the user writes first. */
    @ExtendedAttribute
    @Transient
    private String firstMessage;

    /** The uuid of her picture. */
    @ExtendedAttribute
    @Transient
    private String picture;

    /** How often she speaks up in a group chat, 1 to 5; null is 3. */
    @ExtendedAttribute
    @Transient
    private Integer talkativeness;

    /** What the chat is in the story ({@code ChatMediumService}); null for the inherited one. */
    @ExtendedAttribute
    @Transient
    private String medium;

    /** What she may do by herself, by the key of the {@link Ability}: true or false; one that is missing is inherited. */
    @ExtendedAttribute(inject = true, injectPrefix = "abilities")
    @Transient
    private Map<String, String> abilities = new LinkedHashMap<>();

    /** What the user can do in her chats instead of writing. */
    @ExtendedAttribute(inject = true, injectPrefix = "actions")
    @Transient
    private List<ChatAction> actions = new ArrayList<>();

    /** What she can ask the user to do in a chat. */
    @ExtendedAttribute(inject = true, injectPrefix = "requests")
    @Transient
    private List<PersonaRequest> requests = new ArrayList<>();

    /** Whether she lives by {@link #schedule}: it may be written and switched off. */
    @ExtendedAttribute
    @Transient
    private Boolean scheduled;

    /** What she does every week, in the time of {@link #scheduleZone}. */
    @ExtendedAttribute(inject = true, injectPrefix = "schedule")
    @Transient
    private List<ScheduleEntry> schedule = new ArrayList<>();

    /** The id of the time zone the times of {@link #schedule} are those of, null for the server's. The service moves them when {@link #timeZone} becomes another. */
    @ExtendedAttribute
    @Transient
    private String scheduleZone;

    /** The id of the time zone whose real time she is told with every message; null when she knows only the days of her story. */
    @ExtendedAttribute
    @Transient
    private String timeZone;

    /** When Day 1 of her story was; null is when she was made. */
    @ExtendedAttribute
    @Transient
    private Date epoch;

    public Joi getJoi() {
        return joi;
    }

    public void setJoi(Joi joi) {
        this.joi = joi;
    }

    public PersonaGroup getGroup() {
        return group;
    }

    public void setGroup(PersonaGroup group) {
        this.group = group;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getAbout() {
        return about;
    }

    public void setAbout(String about) {
        this.about = about;
    }

    public String getBackstory() {
        return backstory;
    }

    public void setBackstory(String backstory) {
        this.backstory = backstory;
    }

    public Integer getAge() {
        return age;
    }

    public void setAge(Integer age) {
        this.age = age;
    }

    public String getLooks() {
        return looks;
    }

    public void setLooks(String looks) {
        this.looks = looks;
    }

    public String getExamples() {
        return examples;
    }

    public void setExamples(String examples) {
        this.examples = examples;
    }

    public String getFirstMessage() {
        return firstMessage;
    }

    public void setFirstMessage(String firstMessage) {
        this.firstMessage = firstMessage;
    }

    public String getPicture() {
        return picture;
    }

    public void setPicture(String picture) {
        this.picture = picture;
    }

    public Integer getTalkativeness() {
        return talkativeness;
    }

    public void setTalkativeness(Integer talkativeness) {
        this.talkativeness = talkativeness;
    }

    public Date getEpoch() {
        return epoch;
    }

    public void setEpoch(Date epoch) {
        this.epoch = epoch;
    }

    public String getMedium() {
        return medium;
    }

    public void setMedium(String medium) {
        this.medium = medium;
    }

    public boolean isScheduled() {
        return Boolean.TRUE.equals(scheduled);
    }

    public void setScheduled(boolean scheduled) {
        this.scheduled = scheduled;
    }

    public List<ScheduleEntry> getSchedule() {
        if (schedule == null) {
            schedule = new ArrayList<>();
        }
        return schedule;
    }

    public void setSchedule(List<ScheduleEntry> schedule) {
        this.schedule = schedule == null ? new ArrayList<>() : new ArrayList<>(schedule);
    }

    public String getScheduleZone() {
        return scheduleZone;
    }

    public void setScheduleZone(String scheduleZone) {
        this.scheduleZone = scheduleZone;
    }

    public String getTimeZone() {
        return timeZone;
    }

    public void setTimeZone(String timeZone) {
        this.timeZone = timeZone;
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
