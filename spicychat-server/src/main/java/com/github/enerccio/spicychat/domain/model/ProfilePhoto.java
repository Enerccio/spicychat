package com.github.enerccio.spicychat.domain.model;

/** A photo in a profile of the user, for the personas who can see: the uuid of the picture, and what the user says is on it. */
public class ProfilePhoto {

    private String picture;
    private String description;

    public ProfilePhoto() {
    }

    public ProfilePhoto(String picture, String description) {
        this.picture = picture;
        this.description = description;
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
}
