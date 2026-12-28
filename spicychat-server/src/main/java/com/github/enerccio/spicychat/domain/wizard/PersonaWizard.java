package com.github.enerccio.spicychat.domain.wizard;

import com.github.enerccio.joi.domain.model.impl.Model;
import java.util.List;

/** The wizard of the personas; the fields are {@link WizardField}. */
public interface PersonaWizard extends Wizard {

    String KIND = "persona-wizard";

    /** A kind of persona to make. */
    record Template(String key, String name, String text, boolean builtIn) {
    }

    /** The built-in templates and the user's own. */
    List<Template> templates() throws Exception;

    /** The 3D models of the user a new persona can have as her body, by name. */
    List<Model> bodies() throws Exception;
}
