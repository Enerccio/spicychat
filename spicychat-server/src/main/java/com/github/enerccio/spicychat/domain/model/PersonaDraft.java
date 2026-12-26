package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A persona the wizard is making: what the user gave it, the questions and answers, and the fields so far. Kept until she is made.
 */
@Entity
@Table(name = "persona_drafts")
public class PersonaDraft extends ExtendableEntity {

    /** The group she goes into, null for the top. */
    @ExtendedAttribute
    @Transient
    private String groupUuid;

    /** The persona that is reworked, null for a new one. */
    @ExtendedAttribute
    @Transient
    private String personaUuid;

    /** The key of a built-in template, or the uuid of one of the user. */
    @ExtendedAttribute
    @Transient
    private String template;

    @ExtendedAttribute
    @Transient
    private String idea;

    @ExtendedAttribute
    @Transient
    private String name;

    @ExtendedAttribute
    @Transient
    private String relation;

    @ExtendedAttribute
    @Transient
    private String tone;

    @ExtendedAttribute
    @Transient
    private Integer age;

    /** All that were asked, in order. */
    @ExtendedAttribute(inject = true, injectPrefix = "questions")
    @Transient
    private List<WizardQuestion> questions = new ArrayList<>();

    /** The draft, by the key of the field ({@code WizardField}). */
    @ExtendedAttribute(inject = true, injectPrefix = "fields")
    @Transient
    private Map<String, String> fields = new LinkedHashMap<>();

    /** The keys of the fields a new draft leaves as they are. */
    @ExtendedAttribute(inject = true, injectPrefix = "locked")
    @Transient
    private List<String> locked = new ArrayList<>();

    public String getGroupUuid() {
        return groupUuid;
    }

    public void setGroupUuid(String groupUuid) {
        this.groupUuid = groupUuid;
    }

    public String getPersonaUuid() {
        return personaUuid;
    }

    public void setPersonaUuid(String personaUuid) {
        this.personaUuid = personaUuid;
    }

    public String getTemplate() {
        return template;
    }

    public void setTemplate(String template) {
        this.template = template;
    }

    public String getIdea() {
        return idea;
    }

    public void setIdea(String idea) {
        this.idea = idea;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getRelation() {
        return relation;
    }

    public void setRelation(String relation) {
        this.relation = relation;
    }

    public String getTone() {
        return tone;
    }

    public void setTone(String tone) {
        this.tone = tone;
    }

    public Integer getAge() {
        return age;
    }

    public void setAge(Integer age) {
        this.age = age;
    }

    public List<WizardQuestion> getQuestions() {
        if (questions == null) {
            questions = new ArrayList<>();
        }
        return questions;
    }

    public void setQuestions(List<WizardQuestion> questions) {
        this.questions = questions == null ? new ArrayList<>() : new ArrayList<>(questions);
    }

    public Map<String, String> getFields() {
        if (fields == null) {
            fields = new LinkedHashMap<>();
        }
        return fields;
    }

    public void setFields(Map<String, String> fields) {
        this.fields = fields == null ? new LinkedHashMap<>() : new LinkedHashMap<>(fields);
    }

    public List<String> getLocked() {
        if (locked == null) {
            locked = new ArrayList<>();
        }
        return locked;
    }

    public void setLocked(List<String> locked) {
        this.locked = locked == null ? new ArrayList<>() : new ArrayList<>(locked);
    }
}
