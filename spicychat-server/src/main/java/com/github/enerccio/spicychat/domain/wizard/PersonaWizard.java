package com.github.enerccio.spicychat.domain.wizard;

import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.model.WizardQuestion;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

/**
 * Makes a persona with the model: it asks the user questions, writes the fields of the draft, and writes one of them again. It answers through two
 * functions, so nothing is read out of prose. Every request of a draft has the same system prompt and functions, and a session of its own on the model
 * server. The draft is the caller's: what the model answered is given back, and {@link #take} puts it into the draft.
 */
public interface PersonaWizard {

    /** The kind of its requests: the first part of their cache session. */
    String ACTION = "persona-wizard";

    /** A kind of persona to make. */
    record Template(String key, String name, String text, boolean builtIn) {
    }

    /**
     * What the model answered.
     *
     * @param questions the new questions, empty when it wrote fields
     * @param fields    the fields it wrote, by their key; empty when it asked
     */
    record Answer(List<WizardQuestion> questions, Map<String, String> fields) {
    }

    /** The user has no model to ask. */
    class NoModelException extends IllegalStateException {
        public NoModelException() {
            super("There is no model: choose one in User Settings");
        }
    }

    /** The built-in templates and the user's own. */
    List<Template> templates() throws Exception;

    /** Asks a few questions about what is not known yet. Waits for the model; {@code token} stops it (a {@link CancellationException}). */
    Answer ask(PersonaDraft draft, CancellationToken token) throws Exception;

    /** Writes all fields that are not locked. */
    Answer write(PersonaDraft draft, CancellationToken token) throws Exception;

    /** Writes one field again. @param wish what the user wants of it, may be blank */
    Answer rewrite(PersonaDraft draft, WizardField field, String wish, CancellationToken token) throws Exception;

    /** Puts the answer into the draft; a locked field stays as it is. */
    void take(PersonaDraft draft, Answer answer);

    /** Fills the draft with the persona it reworks. */
    void fill(PersonaDraft draft, PersonaCard card) throws Exception;

    /**
     * Makes the persona from the draft, or changes the one it reworks, and deletes the draft.
     *
     * @throws IllegalArgumentException when a field is wrong or she has no name
     */
    PersonaCard finish(PersonaDraft draft) throws Exception;
}
