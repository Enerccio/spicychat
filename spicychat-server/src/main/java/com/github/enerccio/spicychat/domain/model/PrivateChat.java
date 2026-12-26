package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.joi.domain.model.impl.Conversation;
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
import java.util.Date;

/**
 * The chat of a persona with one profile of the user. The profile never changes.
 */
@Entity
@Table(name = "private_chats")
public class PrivateChat extends ExtendableEntity implements KnowsElsewhere {

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "conversation_id", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private Conversation conversation;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "profile_id", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private UserProfile profile;

    /** Up to when the user has seen it. */
    @Column(nullable = false)
    private Date readAt;

    @ExtendedAttribute
    @Transient
    private String elsewhere;

    @ExtendedAttribute
    @Transient
    private Date elsewhereAt;

    @ExtendedAttribute
    @Transient
    private Date elsewhereCovered;

    public Conversation getConversation() {
        return conversation;
    }

    public void setConversation(Conversation conversation) {
        this.conversation = conversation;
    }

    public UserProfile getProfile() {
        return profile;
    }

    public void setProfile(UserProfile profile) {
        this.profile = profile;
    }

    public Date getReadAt() {
        return readAt;
    }

    public void setReadAt(Date readAt) {
        this.readAt = readAt;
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
}
