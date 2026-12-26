package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** What a persona is told in a group chat when she has the word ({@code SpicyPromptField.GROUP_TURN}). */
public class GroupTurnTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_GROUP_LINES)
    private String lines;

    @SpicyTemplateDescription(loc = S_L.DESC_GROUP_WAKE)
    private String wake;

    public String getLines() {
        return lines;
    }

    public void setLines(String lines) {
        this.lines = lines;
    }

    public String getWake() {
        return wake;
    }

    public void setWake(String wake) {
        this.wake = wake;
    }
}
