package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/**
 * Who the user is in a chat. To a persona two profiles are two people.
 */
@Entity
@Table(name = "user_profiles")
public class UserProfile extends ExtendableEntity {

    @Column(nullable = false)
    private String name;

    /** The one a new chat starts with; one of a user is. */
    @Column(nullable = false)
    private boolean preferred;

    /** The uuid of the picture. */
    @ExtendedAttribute
    @Transient
    private String picture;

    @ExtendedAttribute
    @Transient
    private String description;

    /** Whole years, 18 or more; null when it is not given. */
    @ExtendedAttribute
    @Transient
    private Integer age;

    @ExtendedAttribute
    @Transient
    private String pronouns;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isPreferred() {
        return preferred;
    }

    public void setPreferred(boolean preferred) {
        this.preferred = preferred;
    }

    public String getPicture() {
        return picture;
    }

    public void setPicture(String picture) {
        this.picture = picture;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getAge() {
        return age;
    }

    public void setAge(Integer age) {
        this.age = age;
    }

    public String getPronouns() {
        return pronouns;
    }

    public void setPronouns(String pronouns) {
        this.pronouns = pronouns;
    }
}
