package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.util.ArrayList;
import java.util.List;

/**
 * Who the user is in a chat. To a persona two profiles are two people.
 */
@Entity
@Table(name = "user_profiles")
public class UserProfile extends ExtendableEntity {

    /** What the user sees in the application; no persona is told. */
    @Column(name = "name", nullable = false)
    private String handle;

    /** What the personas call the user; blank for the handle. */
    @ExtendedAttribute
    @Transient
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

    /** What a persona who can see may look at, in the order of the user. */
    @ExtendedAttribute(inject = true, injectPrefix = "photos")
    @Transient
    private List<ProfilePhoto> photos = new ArrayList<>();

    public String getHandle() {
        return handle;
    }

    public void setHandle(String handle) {
        this.handle = handle;
    }

    /** What the personas call the user: the name, or the handle when none is given. */
    public String getName() {
        return name == null || name.isBlank() ? handle : name;
    }

    /** The name as the user gave it, null for none. */
    public String getGivenName() {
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

    public List<ProfilePhoto> getPhotos() {
        if (photos == null) {
            photos = new ArrayList<>();
        }
        return photos;
    }

    public void setPhotos(List<ProfilePhoto> photos) {
        this.photos = photos == null ? new ArrayList<>() : new ArrayList<>(photos);
    }
}
