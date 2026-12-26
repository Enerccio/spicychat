package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * A template of the persona wizard that the user wrote: what kind of persona the model should make.
 */
@Entity
@Table(name = "persona_templates")
public class PersonaTemplate extends ExtendableEntity {

    @Column(nullable = false)
    private String name;

    @ExtendedAttribute
    @Transient
    private String text;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }
}
