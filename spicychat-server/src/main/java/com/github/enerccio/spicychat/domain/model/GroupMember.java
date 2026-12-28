package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** A persona in a group chat, also one who left. She has one row and one conversation there, however often she comes and goes. */
@Entity
@Table(name = "group_members")
public class GroupMember extends ExtendableEntity implements KnowsElsewhere, FillsCategories {

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "chat_id", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private GroupChat chat;

    /** Hers in the core: what the others said since she last looked is the input, her line the reply. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "conversation_id", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private Conversation conversation;

    /** Whether she is there now: what her last line of the kinds JOINED and LEFT says. */
    @Column(nullable = false)
    private boolean present;

    @ExtendedAttribute
    @Transient
    private String elsewhere;

    @ExtendedAttribute
    @Transient
    private Date elsewhereAt;

    @ExtendedAttribute
    @Transient
    private Date elsewhereCovered;

    @ExtendedAttribute(inject = true, injectPrefix = "categoryValues")
    @Transient
    private List<CategoryValue> categoryValues = new ArrayList<>();

    public GroupChat getChat() {
        return chat;
    }

    public void setChat(GroupChat chat) {
        this.chat = chat;
    }

    public Conversation getConversation() {
        return conversation;
    }

    public void setConversation(Conversation conversation) {
        this.conversation = conversation;
    }

    public boolean isPresent() {
        return present;
    }

    public void setPresent(boolean present) {
        this.present = present;
    }

    @Override
    public String getElsewhere() {
        return elsewhere;
    }

    @Override
    public void setElsewhere(String elsewhere) {
        this.elsewhere = elsewhere;
    }

    @Override
    public Date getElsewhereAt() {
        return elsewhereAt;
    }

    @Override
    public void setElsewhereAt(Date elsewhereAt) {
        this.elsewhereAt = elsewhereAt;
    }

    @Override
    public Date getElsewhereCovered() {
        return elsewhereCovered;
    }

    @Override
    public void setElsewhereCovered(Date elsewhereCovered) {
        this.elsewhereCovered = elsewhereCovered;
    }

    @Override
    public List<CategoryValue> getCategoryValues() {
        if (categoryValues == null) {
            categoryValues = new ArrayList<>();
        }
        return categoryValues;
    }

    @Override
    public void setCategoryValues(List<CategoryValue> values) {
        this.categoryValues = values == null ? new ArrayList<>() : new ArrayList<>(values);
    }
}
