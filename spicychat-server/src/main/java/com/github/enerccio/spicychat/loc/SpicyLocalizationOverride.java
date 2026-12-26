package com.github.enerccio.spicychat.loc;

import com.github.enerccio.joi.loc.J_L;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.LocalizationOverride;

/**
 * The texts of the platform and the core as this application shows them: its name where they say "this application", and personas where the
 * core speaks of Joi and assistants. A bean in {@code container-config.xml}, picked up by the platform's localization.
 */
public class SpicyLocalizationOverride extends LocalizationOverride {

    public static final String APP = "SpicyChat";

    public SpicyLocalizationOverride() {
        replace("en", "this application", APP);
        replace("en", "the application", APP);
        replace("en", "The application", APP);
        replace("en", "next application start", "next start of " + APP);
        // sentences of the core that name Joi in passing
        replace("en", "What Joi may use", "What " + APP + " may use");
        replace("en", "Only Joi uses", "Only " + APP + " uses");

        text("en", J_L.LABEL_APP_DESC, "Chat with your personas");
        text("en", J_L.LABEL_JOIS, "Personas");
        // who she is stands in the tab Persona, before it
        text("en", J_L.LABEL_ABOUT, "Model and voice");
        text("en", J_L.LABEL_CREATE_JOI, "Create persona");
        text("en", J_L.LABEL_ASSISTANT, "Persona");
        text("en", J_L.LABEL_ASSISTANT_NAME, "Persona's name");
        text("en", J_L.LABEL_JOI_MODEL_SETTINGS, APP);
        text("en", J_L.MSG_ASSISTANTS_IDLE, "No persona does anything now.");
        text("en", J_L.MSG_EXTENSIONS_HINT, "Extensions add model providers and features. Use the ones built from the same source as this server: an extension is "
                + "built for one version.");
        text("en", J_L.ERROR_EXTENSION_INCOMPATIBLE, "The extension %s does not fit this version of " + APP + ".");
        text("en", J_L.HELP_ASSISTANT_NAME, "What a new persona is called until you name her. Her prompt uses it as {{char}}.");
        text("en", J_L.HELP_USER_NAME, "What the persona calls you; empty for the name of your account. Her prompt uses it as {{user}}.");
        text("en", J_L.HELP_PERSONALITY, "How the persona behaves: her tone, her humour, how open she is.");
        text("en", J_L.HELP_ACTOR_DESCRIPTION, "How the voice sounds, in words (\"low and warm, a little husky\"). The persona reads it: it is in her system prompt.");
        text("en", J_L.MSG_NO_PREVIEW_BODIES, "No body to preview on yet: give a persona a body with a model.");
        text("en", J_L.DESC_TEMPLATE_MEMORIES, "What the persona remembers that matters now: facts and past episodes.");
        text("en", J_L.LABEL_WORKSPACE_LIMITS, "Files of a persona");
        text("en", J_L.HELP_WORKSPACE_LIMITS, "Each persona has files of her own with each profile: what the user sends her and what she writes. These limits are the same for all "
                + "of them (a size is in kilobytes). A value of 0 is the default.");
        text("en", J_L.LABEL_WORKSPACE_MAX_ARCHIVE, "Largest zip file, PDF or other file (KB)");
        text("en", J_L.HELP_FILES_TAB, "What you sent her in this chat and what she wrote. You can look at the files, download, add and delete them; she sees what you put here.");
        // one model does everything, and there is no privacy mode
        text("en", J_L.LABEL_CHAT_MODEL, "Model");
        text("en", J_L.HELP_CHAT_MODEL, "Does everything: the chat, the summaries, looking at images. Models are set up in the Models tab.");
        text("en", J_L.HELP_MASTER_TEMPLATE, "The system prompt of a chat. Sections such as {{#memories}}...{{/memories}} are left out when there is nothing to put in them.");
        text("en", J_L.DESC_TEMPLATE_PRIVACY, "Not used in " + APP + ": always empty.");
        text("en", J_L.MSG_CHATS_SUMMARIZE_HINT, "Summarize checks every message since the last summary, up to the last one you checked, and has the model write them down.");
        text("en", J_L.MSG_CHAT_NO_VISION, "She cannot look at images: her model does not take them. It is set in her Model and voice tab, or in your User Settings when hers is empty. Mark a model "
                + "Multimodal in the Models tab when it takes images.");
        text("en", J_L.MSG_OUTFIT_PHOTOSHOOT_NO_AI, "No model to look at the photos: her model does not take images. It is set in her Model and voice tab, or in your User Settings when hers is empty; "
                + "a model takes images when it is marked Multimodal in Models.");
        text("en", J_L.MSG_NO_VISION_MODEL, "Your model does not take images: mark it as multimodal in Models when it can.");
        text("en", J_L.MSG_SELF_IMAGE_HINT, "The snapshots, your images and notes go to your model when it takes images. It describes what never changes, and each toggle marked "
                + "Describe from its close-ups, shown and hidden. You review it before it is used.");
        text("en", L.MSG_NOTIFICATIONS_INFO, "Your browser tells you what a persona writes while you look at another tab or window; a click on it opens the chat. The check box turns this on for your "
                + "account. Each browser has to be registered once with the button, because the permission belongs to the browser. " + APP + " has to be open in a tab.");
        text("en", L.HELP_JOBS_ADMIN, "Every job that talks to an external AI (a chat turn, a summary, the description of a model, a speech) or converts a model with "
                + "Blender is logged here with the user, its start and end and each call it made. Only metadata is kept, never the text. Nothing is deleted "
                + "automatically: set the filter and delete the matching jobs.");
    }
}
