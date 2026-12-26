package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.*;
import java.util.Date;

/**
 * A chat of the user, as one profile, with several personas. {@link GroupLine} is what the user sees; each {@link GroupMember} has a conversation of the
 * core made from it, with the summaries, the memories and the prompt of that persona.
 */
@Entity
@Table(name = "group_chats")
public class GroupChat extends ExtendableEntity implements WakesUp {

    /** How many lines the personas say between two of the user, unless the chat says otherwise. */
    public static final int MOST_LINES = 4;

    @Column(nullable = false)
    private String name;

    /** Who the user is in it. It never changes. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "profile_id", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private UserProfile profile;

    /** Where it stands in the overview and whose world it is in, null at the top. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "group_id")
    @CleanupReference(Policy.WEAK)
    private PersonaGroup group;

    /** Up to when the user has seen it. */
    @Column(nullable = false)
    private Date readAt;

    /** When a persona writes on her own next, null for never. */
    @Column
    private Date wakesAt;

    @ExtendedAttribute
    @Transient
    private String wakes;

    /** The uuid of its picture. */
    @ExtendedAttribute
    @Transient
    private String picture;

    /** Who decides who speaks next; null is the rules. */
    @ExtendedAttribute
    @Transient
    private SpeakerChoice choice;

    /** The id of the model all of them talk with here; null for each one's own. */
    @ExtendedAttribute
    @Transient
    private Long model;

    /** What the chat is in the story ({@code ChatMediumService}); null for the inherited one. */
    @ExtendedAttribute
    @Transient
    private String medium;

    /** How many lines the personas say between two of the user; null is {@link #MOST_LINES}. */
    @ExtendedAttribute
    @Transient
    private Integer mostLines;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public UserProfile getProfile() {
        return profile;
    }

    public void setProfile(UserProfile profile) {
        this.profile = profile;
    }

    public PersonaGroup getGroup() {
        return group;
    }

    public void setGroup(PersonaGroup group) {
        this.group = group;
    }

    public Date getReadAt() {
        return readAt;
    }

    public void setReadAt(Date readAt) {
        this.readAt = readAt;
    }

    public String getPicture() {
        return picture;
    }

    public void setPicture(String picture) {
        this.picture = picture;
    }

    public SpeakerChoice getChoice() {
        return choice;
    }

    public void setChoice(SpeakerChoice choice) {
        this.choice = choice;
    }

    public Integer getMostLines() {
        return mostLines;
    }

    public void setMostLines(Integer mostLines) {
        this.mostLines = mostLines;
    }

    public Long getModel() {
        return model;
    }

    public void setModel(Long model) {
        this.model = model;
    }

    public int linesInARow() {
        return mostLines == null ? MOST_LINES : mostLines;
    }

    @Override
    public String getWakes() {
        return wakes;
    }

    @Override
    public void setWakes(String wakes) {
        this.wakes = wakes;
    }

    @Override
    public Date getWakesAt() {
        return wakesAt;
    }

    @Override
    public void setWakesAt(Date wakesAt) {
        this.wakesAt = wakesAt;
    }

    public String getMedium() {
        return medium;
    }

    public void setMedium(String medium) {
        this.medium = medium;
    }
}
