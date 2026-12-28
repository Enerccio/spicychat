package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.*;
import java.util.Date;

/** A fact about herself or her world that a persona made up in a chat and wrote down. It holds in all her chats. */
@Entity
@Table(name = "persona_lore")
public class PersonaLore extends ExtendableEntity {

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "joi_id", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private Joi joi;

    /** Her turn that made it up, and is taken back with it; null once the user changed it. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "message_id")
    @CleanupReference(Policy.WEAK)
    private ChatMessage message;

    /** Since when it is so: when it was made up, or changed by the user. */
    @Column(nullable = false)
    private Date since;

    @ExtendedAttribute
    @Transient
    private String text;

    public Joi getJoi() {
        return joi;
    }

    public void setJoi(Joi joi) {
        this.joi = joi;
    }

    public ChatMessage getMessage() {
        return message;
    }

    public void setMessage(ChatMessage message) {
        this.message = message;
    }

    public Date getSince() {
        return since;
    }

    public void setSince(Date since) {
        this.since = since;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }
}
