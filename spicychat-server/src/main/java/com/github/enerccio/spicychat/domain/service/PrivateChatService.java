package com.github.enerccio.spicychat.domain.service;

import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.model.impl.Memory;
import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.repository.PrivateChatRepository;
import java.util.List;
import java.util.Map;

/** The private chats: one for each persona and profile, see {@link PrivateChat}. */
public interface PrivateChatService extends ExtendableService<PrivateChat, PrivateChatRepository> {

    /** The kind of the core's conversation of a private chat. */
    String KIND = "private";

    /** The kind of the event a first message of hers is stored with. */
    String FIRST_MESSAGE = "first-message";

    /** The chat of the persona with the profile. When there is none it is made, with her first message when she has one. */
    PrivateChat open(PersonaCard card, UserProfile profile) throws Exception;

    /** The private chat the conversation is of; null when it is of none. */
    PrivateChat of(Conversation conversation) throws Exception;

    /** The chats of the persona, the oldest first. */
    List<PrivateChat> findAllOf(Joi joi) throws Exception;

    /** The scope of the memories made with the profile ({@link Memory#getScope}). */
    static String memoryScope(UserProfile profile) {
        return "profile:" + profile.getUuid();
    }

    /** The user has seen the chat up to now. */
    void seen(PrivateChat chat) throws Exception;

    /** How many replies the user has not seen, by the id of the persona's {@link Joi}; one without any is missing. */
    Map<Long, Long> countUnread() throws Exception;

    /** Deletes the chats of the profile (soft) and the memories made in them. */
    void deleteOf(UserProfile profile) throws Exception;

    /** How many exchanges follow the message in its chat: what {@link #rollBackTo} takes back. */
    int countAfter(ChatMessage message) throws Exception;

    /**
     * Takes back everything after the message: she does not remember it (see {@code SummarizerService.takeBack}).
     *
     * @return what was taken back, the oldest first
     * @throws IllegalStateException while she answers
     */
    List<ChatMessage> rollBackTo(ChatMessage message) throws Exception;

    /**
     * Takes back the message and everything after it.
     *
     * @return what was taken back, the oldest first
     * @throws IllegalStateException while she answers
     */
    List<ChatMessage> takeBack(ChatMessage first) throws Exception;

    /**
     * Takes back the last exchange the user began.
     *
     * @return what was taken back, the oldest first; empty when the user has said nothing yet
     * @throws IllegalStateException while she answers
     */
    List<ChatMessage> undo(PrivateChat chat) throws Exception;
}
