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
 * What a wizard is making, a persona or a group: the chat with the model and the fields so far. Kept until it is made.
 */
@Entity
@Table(name = "persona_drafts")
public class PersonaDraft extends ExtendableEntity {

    /** The wizard it belongs to ({@code Wizard.kind}); null for the one of personas. */
    @ExtendedAttribute
    @Transient
    private String kind;

    /** The group she, or the group that is made, goes into; null for the top. */
    @ExtendedAttribute
    @Transient
    private String groupUuid;

    /** The persona that is reworked, null for a new one. */
    @ExtendedAttribute
    @Transient
    private String personaUuid;

    /** The group that is reworked, null for a new one. */
    @ExtendedAttribute
    @Transient
    private String reworkedGroupUuid;

    /** The 3D model the body of a new persona is made of, null for none. */
    @ExtendedAttribute
    @Transient
    private String modelUuid;

    /** The key of a built-in template, or the uuid of one of the user. */
    @ExtendedAttribute
    @Transient
    private String template;

    /** What the user has written and not sent yet. */
    @ExtendedAttribute
    @Transient
    private String idea;

    /** The chat, in order. */
    @ExtendedAttribute(inject = true, injectPrefix = "messages")
    @Transient
    private List<WizardMessage> messages = new ArrayList<>();

    /** The first message the model still reads; those before it did not fit any more. */
    @ExtendedAttribute
    @Transient
    private Integer since;

    /** The draft, by the key of the field. */
    @ExtendedAttribute(inject = true, injectPrefix = "fields")
    @Transient
    private Map<String, String> fields = new LinkedHashMap<>();

    /** The keys of the fields the model can not change. */
    @ExtendedAttribute(inject = true, injectPrefix = "locked")
    @Transient
    private List<String> locked = new ArrayList<>();

    /** The fields as the model knows them from the chat. */
    @ExtendedAttribute(inject = true, injectPrefix = "known")
    @Transient
    private Map<String, String> known = new LinkedHashMap<>();

    /** The locked fields as the model knows them. */
    @ExtendedAttribute(inject = true, injectPrefix = "knownLocked")
    @Transient
    private List<String> knownLocked = new ArrayList<>();

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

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

    public String getReworkedGroupUuid() {
        return reworkedGroupUuid;
    }

    public void setReworkedGroupUuid(String reworkedGroupUuid) {
        this.reworkedGroupUuid = reworkedGroupUuid;
    }

    public String getModelUuid() {
        return modelUuid;
    }

    public void setModelUuid(String modelUuid) {
        this.modelUuid = modelUuid;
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

    public List<WizardMessage> getMessages() {
        if (messages == null) {
            messages = new ArrayList<>();
        }
        return messages;
    }

    public void setMessages(List<WizardMessage> messages) {
        this.messages = messages == null ? new ArrayList<>() : new ArrayList<>(messages);
    }

    public Integer getSince() {
        return since;
    }

    public void setSince(Integer since) {
        this.since = since;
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

    public Map<String, String> getKnown() {
        if (known == null) {
            known = new LinkedHashMap<>();
        }
        return known;
    }

    public void setKnown(Map<String, String> known) {
        this.known = known == null ? new LinkedHashMap<>() : new LinkedHashMap<>(known);
    }

    public List<String> getKnownLocked() {
        if (knownLocked == null) {
            knownLocked = new ArrayList<>();
        }
        return knownLocked;
    }

    public void setKnownLocked(List<String> knownLocked) {
        this.knownLocked = knownLocked == null ? new ArrayList<>() : new ArrayList<>(knownLocked);
    }
}
