package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** What the two templates of an action know ({@code ChatAction}). */
public class ActionTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_ACTION_ARG)
    private String arg;

    @SpicyTemplateDescription(loc = S_L.DESC_ACTION_FOLDER)
    private String folder;

    @SpicyTemplateDescription(loc = S_L.DESC_ACTION_MEDIUM)
    private String medium;

    public String getArg() {
        return arg;
    }

    /** The same under the other name one would think of. */
    @SpicyTemplateDescription(loc = S_L.DESC_ACTION_ARG)
    public String getArgs() {
        return arg;
    }

    public void setArg(String arg) {
        this.arg = arg;
    }

    public String getFolder() {
        return folder;
    }

    public void setFolder(String folder) {
        this.folder = folder;
    }

    public String getMedium() {
        return medium;
    }

    public void setMedium(String medium) {
        this.medium = medium;
    }
}
