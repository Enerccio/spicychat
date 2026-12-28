package com.github.enerccio.spicychat.domain.service;

import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.repository.GroupChatRepository;
import java.io.File;
import java.util.List;
import java.util.Map;

/** The group chats of the user: who is in them and what was said. Who speaks, and the turns of the personas, are of {@code GroupTalk}. */
public interface GroupChatService extends ExtendableService<GroupChat, GroupChatRepository> {

    /** The kind of the core's conversation of a member. */
    String KIND = "group";

    /** How many personas one chat takes. */
    int MOST_MEMBERS = 12;

    /** A file the user sends, in their folder of resources ({@code ChatImageService.newUploadFile}): the line takes it. */
    record SentFile(String name, String mimeType, File file) {
    }

    /**
     * Stores a new chat and lets the personas in.
     *
     * @param chat with its name and profile, not stored yet
     */
    GroupChat create(GroupChat chat, List<PersonaCard> personas) throws Exception;

    /** The chats right in the group, null for the top, the oldest first. */
    List<GroupChat> findIn(PersonaGroup group) throws Exception;

    /** All chats of the user. */
    List<GroupChat> findChats() throws Exception;

    /** Puts the chat into the group, null for the top. */
    GroupChat move(GroupChat chat, PersonaGroup group) throws Exception;

    /** Everyone who is or was in the chat, in the order they first came; a deleted persona is not among them. */
    List<GroupMember> members(GroupChat chat) throws Exception;

    /** Those who are there now. */
    List<GroupMember> present(GroupChat chat) throws Exception;

    /** The member whose conversation it is; null when it is of no group chat. */
    GroupMember of(Conversation conversation) throws Exception;

    /** Where the persona is or was. */
    List<GroupMember> findAllOf(Joi joi) throws Exception;

    /** Her name. */
    String name(GroupMember member) throws Exception;

    /** Lets the persona in, null when she is there already. She hears what is said from now on. */
    GroupLine join(GroupChat chat, PersonaCard card) throws Exception;

    /** She is not there any more, null when she was not.
     *
     * @param reason why she left, null when the user sent her out */
    GroupLine leave(GroupMember member, String reason) throws Exception;

    /** She asks the user to let the persona in. */
    GroupLine invite(GroupMember member, PersonaCard card) throws Exception;

    /** What the user says to an invitation; the line of the one who came in, null for none. */
    GroupLine answer(GroupLine invitation, boolean accepted) throws Exception;

    /** What the user says. The images are uploads that no message uses, the files are taken. @param note what the personas are told before it, null for nothing */
    GroupLine say(GroupChat chat, String note, String text, List<String> images, List<SentFile> files) throws Exception;

    /** What the user does instead of writing. @param note what the personas are told before it, null for nothing @param told what they are told @param shown what the chat shows */
    GroupLine act(GroupChat chat, String note, String told, String shown) throws Exception;

    /** What she said in the turn, or that she stayed silent.
     *
     * @param heard the id of the last line she was told in it */
    GroupLine said(GroupMember member, ChatMessage message, long heard, boolean woke) throws Exception;

    /** The last lines, the oldest first. */
    List<GroupLine> findLatest(GroupChat chat, int limit) throws Exception;

    /** The lines before the one given, the oldest first. */
    List<GroupLine> findBefore(GroupLine line, int limit) throws Exception;

    /** The lines after the one given, the oldest first. */
    List<GroupLine> findAfter(GroupLine line) throws Exception;

    /** The line of the chat with the uuid, null for none. */
    GroupLine findLine(GroupChat chat, String uuid) throws Exception;

    /** Whether the user sent the file, a resource, into the chat. */
    boolean sentIn(GroupChat chat, String resource) throws Exception;

    /** The last line of the user, null for none. */
    GroupLine findLastOfUser(GroupChat chat) throws Exception;

    /** What she has not been told yet, the oldest first: from when she came in or last had the word, without her own lines. */
    List<GroupLine> unheard(GroupMember member) throws Exception;

    /** The user has seen the chat up to now. */
    void seen(GroupChat chat) throws Exception;

    /** How many lines of the personas the user has not seen, by the id of the chat; one without any is missing. */
    Map<Long, Long> countUnread() throws Exception;

    /** How many lines stand after the line. */
    int countAfter(GroupLine line) throws Exception;

    /**
     * Takes back everything after the line: nobody remembers it, and who came or left in it did not.
     *
     * @return the lines, the oldest first
     * @throws IllegalStateException while someone answers
     */
    List<GroupLine> rollBackTo(GroupLine line) throws Exception;

    /** Takes back the line and everything after it, as {@link #rollBackTo}. */
    List<GroupLine> takeBack(GroupLine first) throws Exception;

    /** Takes back the last line of the user and what followed; empty when they have said nothing yet. */
    List<GroupLine> undo(GroupChat chat) throws Exception;

    /** The part of {@link #rollBackTo} and {@link #undo} that is of the chat itself: the lines go, and who came or left in them did not. */
    void deleteLines(List<GroupLine> lines) throws Exception;

    /**
     * The persona tagged a line with an emoji in the turn of her line.
     *
     * @param hers the line she said, or was silent with
     * @param to   the line she reacted to
     * @return her line as it is stored now
     */
    GroupLine react(GroupLine hers, GroupLine to, String emoji) throws Exception;

    /** Deletes the chat (soft). What the personas wrote down for themselves in it stays theirs. */
    void deleteChat(GroupChat chat) throws Exception;

    /** Deletes the chats of the profile (soft). */
    void deleteOf(UserProfile profile) throws Exception;
}
