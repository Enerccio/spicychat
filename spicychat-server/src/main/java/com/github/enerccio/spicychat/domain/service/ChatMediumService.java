package com.github.enerccio.spicychat.domain.service;

import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.spicychat.domain.model.ChatFeature;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import java.util.Collection;
import java.util.List;

/**
 * What a chat is in the story: messages on the phone, a terminal, two people in one room. The persona or the group chat may have one of its own,
 * else that of the nearest group with one counts, else the user's default.
 */
public interface ChatMediumService {

    /**
     * @param key      the key of a built-in one, the uuid of one of the user
     * @param features what can be done in its chats beside writing
     */
    record Medium(String key, String name, String text, List<ChatFeature> features, boolean builtIn) {

        public boolean has(ChatFeature feature) {
            return features.contains(feature);
        }
    }

    /** @param group the group it comes from, null for the user's default */
    record Inherited(Medium medium, PersonaGroup group) {
    }

    /** The built-in ones, then the user's by name. */
    List<Medium> findMedia() throws Exception;

    /** The one of a chat with no choice of its own, in no group that has one. */
    Medium defaultMedium() throws Exception;

    void setDefault(String key) throws Exception;

    /** What counts where nothing is chosen, in the group or at the top (null). */
    Inherited inherited(PersonaGroup group) throws Exception;

    /** The one that counts: {@code own} when there is still such a one, else the {@link #inherited} one. */
    Medium effective(String own, PersonaGroup group) throws Exception;

    /** The one of a private or a group chat, by a conversation in it; null for a conversation in neither. */
    Medium of(Conversation conversation) throws Exception;

    /** Whether the chat the conversation is in has the feature. */
    boolean has(Conversation conversation, ChatFeature feature) throws Exception;

    /** A new one of the user. */
    Medium create(String name, String text, Collection<ChatFeature> features) throws Exception;

    /** Changes what can be done in the chats of one of the user. Nothing happens to one that is gone or built in. */
    void setFeatures(String key, Collection<ChatFeature> features) throws Exception;

    /** Changes one of the user; a value that is null stays. Nothing happens to one that is gone or built in. */
    void change(String key, String name, String text) throws Exception;

    /** Deletes one of the user. Where it was chosen, what is inherited counts. */
    void delete(String key) throws Exception;
}
