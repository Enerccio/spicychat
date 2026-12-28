package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference;
import com.github.enerccio.llm.commons.domain.traits.CleanupReference.Policy;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import jakarta.persistence.*;
import java.util.Date;
import java.util.ArrayList;
import java.util.List;

/** One line of a group chat, in the order of the ids. */
@Entity
@Table(name = "group_lines")
public class GroupLine extends ExtendableEntity {

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "chat_id", nullable = false)
    @CleanupReference(Policy.OWNED_BY)
    private GroupChat chat;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private GroupLineKind kind;

    /** Whose line it is, or who came or left; null for the user. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "member_id")
    @CleanupReference(Policy.WEAK)
    private GroupMember member;

    /** Her turn in the core that said it. */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "message_id")
    @CleanupReference(Policy.WEAK)
    private ChatMessage message;

    @Column(nullable = false)
    private Date sentAt;

    /** The name of who it is about, as it was then. */
    @ExtendedAttribute
    @Transient
    private String name;

    /** What was said, or why she left. */
    @ExtendedAttribute
    @Transient
    private String text;

    /** What the chat shows in place of the text, for something the user did rather than wrote; the text is what the personas are told then. */
    @ExtendedAttribute
    @Transient
    private String shown;

    /** What the personas are told before the text: how it answers what one of them asked for; null for nothing. */
    @ExtendedAttribute
    @Transient
    private String note;

    /** The uuids of the images the user sent. */
    @ExtendedAttribute(inject = true, injectPrefix = "images")
    @Transient
    private List<String> images = new ArrayList<>();

    /** The uuids of the other files the user sent, resources with their names. */
    @ExtendedAttribute(inject = true, injectPrefix = "files")
    @Transient
    private List<String> files = new ArrayList<>();

    /** The id of the last line she had been told when she said this. */
    @ExtendedAttribute
    @Transient
    private Long heard;

    /** The emoji she tagged another line with when she said this, and the uuid of that line. */
    @ExtendedAttribute
    @Transient
    private String reaction;

    @ExtendedAttribute
    @Transient
    private String reactedTo;

    /** What the personas tagged this line with, see {@link #reactions()}. */
    @ExtendedAttribute
    @Transient
    private String reactions;

    /** Set when she wrote on her own, not because the user did. */
    @ExtendedAttribute
    @Transient
    private Boolean woke;

    /** Set on the lines of those who were there from the start: nobody is told of them. */
    @ExtendedAttribute
    @Transient
    private Boolean start;

    /** The uuid of the persona she would like to invite. */
    @ExtendedAttribute
    @Transient
    private String invited;

    /** What the user answered to an invitation, null while it is open. */
    @ExtendedAttribute
    @Transient
    private Boolean accepted;

    /** An emoji a persona tagged the line with. @param line the uuid of the line she did it in: it goes with that one */
    public record Reaction(String line, String name, String emoji) {
    }

    /** What the personas tagged the line with, the first one first. */
    public List<Reaction> reactions() {
        return reactions == null ? List.of() : new Gson().fromJson(reactions, new TypeToken<List<Reaction>>() {
        }.getType());
    }

    public void react(List<Reaction> reactions) {
        this.reactions = reactions.isEmpty() ? null : new Gson().toJson(reactions);
    }

    public String getReactions() {
        return reactions;
    }

    public void setReactions(String reactions) {
        this.reactions = reactions;
    }

    public String getReaction() {
        return reaction;
    }

    public void setReaction(String reaction) {
        this.reaction = reaction;
    }

    public String getReactedTo() {
        return reactedTo;
    }

    public void setReactedTo(String reactedTo) {
        this.reactedTo = reactedTo;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    public String getShown() {
        return shown;
    }

    public void setShown(String shown) {
        this.shown = shown;
    }

    public GroupChat getChat() {
        return chat;
    }

    public void setChat(GroupChat chat) {
        this.chat = chat;
    }

    public GroupLineKind getKind() {
        return kind;
    }

    public void setKind(GroupLineKind kind) {
        this.kind = kind;
    }

    public GroupMember getMember() {
        return member;
    }

    public void setMember(GroupMember member) {
        this.member = member;
    }

    public ChatMessage getMessage() {
        return message;
    }

    public void setMessage(ChatMessage message) {
        this.message = message;
    }

    public Date getSentAt() {
        return sentAt;
    }

    public void setSentAt(Date sentAt) {
        this.sentAt = sentAt;
    }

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

    public List<String> getImages() {
        return images;
    }

    public void setImages(List<String> images) {
        this.images = images == null ? new ArrayList<>() : new ArrayList<>(images);
    }

    public List<String> getFiles() {
        return files;
    }

    public void setFiles(List<String> files) {
        this.files = files == null ? new ArrayList<>() : new ArrayList<>(files);
    }

    public Long getHeard() {
        return heard;
    }

    public void setHeard(Long heard) {
        this.heard = heard;
    }

    public Boolean getStart() {
        return start;
    }

    public void setStart(Boolean start) {
        this.start = start;
    }

    public String getInvited() {
        return invited;
    }

    public void setInvited(String invited) {
        this.invited = invited;
    }

    public Boolean getAccepted() {
        return accepted;
    }

    public void setAccepted(Boolean accepted) {
        this.accepted = accepted;
    }

    public Boolean getWoke() {
        return woke;
    }

    public void setWoke(Boolean woke) {
        this.woke = woke;
    }
}
