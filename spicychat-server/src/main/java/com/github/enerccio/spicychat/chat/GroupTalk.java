package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.GroupChatService.SentFile;
import java.util.List;

/**
 * The talk in the group chats. What the user says begins a round: one persona after another speaks, until nobody wants to, or the most lines between
 * two of the user were said. The user may write at any time: what is being written is dropped, and the
 * round begins anew with all the user said. One round of a chat at a
 * time; it runs on its own, also when no page shows it.
 */
public interface GroupTalk {

    /** What a chat shows from the outside. Called on any thread; it returns quickly. */
    interface Feed {
        /** She has the word: she thinks, or writes. */
        default void speaks(GroupMember member) {
        }

        /** A piece of what she thinks. */
        default void reasoning(GroupMember member, String delta) {
        }

        /** A piece of what she says. */
        default void text(GroupMember member, String delta) {
        }

        /** Her turn is over; what she said came before as a line, when she said anything. */
        default void done(GroupMember member) {
        }

        /** There is a new line. */
        default void line(GroupLine line) {
        }

        /** The round is over: nobody speaks until the user does. */
        default void rest() {
        }

        /** A turn failed, and the round with it. */
        default void failed(GroupMember member, Throwable failure) {
        }

        /** Lines were taken back, or an invitation was answered: the chat is to be read again. */
        default void changed() {
        }
    }

    Registration watch(GroupChat chat, Feed feed);

    /** The user says something, and the personas answer. */
    GroupLine say(GroupChat chat, String text, List<String> images, List<SentFile> files) throws Exception;

    /** The user does one of {@link Actions#offered}, and the personas answer. */
    GroupLine act(GroupChat chat, Actions.Done done) throws Exception;

    /** The user answers yes or no to what a persona asked in the line with the id, and the personas answer. */
    GroupLine answer(GroupChat chat, String line, boolean yes) throws Exception;

    /** The personas go on by themselves. */
    void letThemTalk(GroupChat chat) throws Exception;

    /** She alone says something to the emoji the user left at what she said. @return false when a round runs already */
    boolean answerReaction(GroupMember member) throws Exception;

    /** The member speaks next. */
    void letSpeak(GroupMember member) throws Exception;

    /** Someone writes on her own, and the others may answer. Nothing happens while a round runs. */
    void wake(GroupChat chat) throws Exception;

    /** Ends the round now. What she had already written stays. */
    void stop(GroupChat chat) throws Exception;

    /** Whether a round runs. */
    boolean busy(GroupChat chat);

    /** Who has the word now, null for nobody. */
    GroupMember speaking(GroupChat chat);

    GroupLine join(GroupChat chat, PersonaCard card) throws Exception;

    /** The user sends her out. */
    GroupLine sendOut(GroupMember member) throws Exception;

    void answer(GroupLine invitation, boolean accepted) throws Exception;

    /**
     * Takes back the last line a persona said, with what followed it, and she says it anew. Nobody else speaks after it.
     *
     * @throws IllegalStateException    while someone answers
     * @throws IllegalArgumentException when it is not the last line that was said, or the user's
     */
    void regenerate(GroupLine line) throws Exception;

    /** @throws IllegalStateException while someone answers */
    List<GroupLine> undo(GroupChat chat) throws Exception;

    /** @throws IllegalStateException while someone answers */
    List<GroupLine> rollBackTo(GroupLine line) throws Exception;
}
