package com.github.enerccio.spicychat.domain.wizard;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.model.WizardMessage;
import com.github.enerccio.spicychat.loc.S_L;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A chat in which the model and the user make something together. The model talks, asks with suggested answers, and fills the fields of the draft through
 * functions. The system prompt and the functions are the same for every request of a draft, which has a session of its own on the model server.
 * <p>
 * The draft is the caller's. A turn is {@link #say} (or {@link #ask}, {@link #write}, {@link #rewrite}), which puts the message of the user into it and
 * makes the request, then {@link #run} on another thread, and {@link #take} for each message that comes. {@link #end} closes the turn.
 */
public interface Wizard {

    /** What stands before the name of a property the user made up, in the key of its field. */
    String OWN = "own:";

    /**
     * A field of the draft.
     *
     * @param label  null for a property the user made up, whose name is in the key
     * @param number whether it is a whole number
     * @param line   whether it is short, a line at most
     */
    record Field(String key, S_L label, String description, boolean number, boolean line) {
    }

    /**
     * A turn that is ready to be run. It holds copies, so the draft can be drawn meanwhile.
     *
     * @param only the only fields the model may write, null for all
     * @param people the personas the model can read in full, by name
     */
    record Request(String draft, AI ai, String system, List<WizardMessage> messages, Map<String, String> fields, Set<String> locked, Set<String> only, Map<String, String> people) {
    }

    /** Told on the thread of the request. */
    interface Listener {

        /** What the model has thought in this round so far. */
        default void onReasoning(String soFar) {
        }

        /** What the model has written in this round so far. */
        default void onText(String soFar) {
        }

        /** A round is over. @param written the fields it wrote, an empty text for one it removed */
        void onMessage(WizardMessage message, Map<String, String> written);
    }

    /** The user has no model to ask. */
    class NoModelException extends IllegalStateException {
        public NoModelException() {
            super("There is no model: choose one in User Settings");
        }
    }

    /** The kind of its drafts and requests: also the first part of their cache session. */
    String kind();

    /** The fields of the draft in their order, with the properties the user made up. */
    List<Field> fields(PersonaDraft draft);

    /** @throws IllegalArgumentException when the value is wrong for the field; @return it as the draft keeps it, null for none */
    String check(String key, String value);

    /** Whether something that exists is reworked. */
    boolean reworks(PersonaDraft draft) throws Exception;

    /** Fills the fields with those of what is reworked. */
    void fill(PersonaDraft draft) throws Exception;

    /** A turn with the words of the user. @throws NoModelException when there is no model */
    Request say(PersonaDraft draft, String words) throws Exception;

    /** A turn in which the model shall ask questions. */
    Request ask(PersonaDraft draft) throws Exception;

    /** A turn in which the model shall write everything that is not locked. */
    Request write(PersonaDraft draft) throws Exception;

    /** A turn in which the model writes one field again. @param wish what the user wants of it, may be blank */
    Request rewrite(PersonaDraft draft, String key, String wish) throws Exception;

    /**
     * Runs the turn: the model answers in rounds until it calls nothing or asks the user something. What it wrote before it failed or was stopped is told.
     *
     * @throws java.util.concurrent.CancellationException when the token was cancelled
     */
    void run(Request request, Listener listener, CancellationToken token) throws Exception;

    /** Puts a message of the model and what it wrote into the draft. */
    void take(PersonaDraft draft, Request request, WizardMessage message, Map<String, String> written);

    /** Ends a turn. When nothing was answered, the message of the user leaves the chat. @return its words then, else null */
    String end(PersonaDraft draft);

    /**
     * Makes what the draft describes, or changes what it reworks, and deletes the draft.
     *
     * @throws IllegalArgumentException when a field is wrong or the name is missing
     */
    void finish(PersonaDraft draft) throws Exception;
}
