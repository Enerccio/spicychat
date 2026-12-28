package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** The real time a persona with a time zone is told with every message. */
public class ClockNoteTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_CLOCK_LOCAL)
    private String localTime;

    public String getLocalTime() {
        return localTime;
    }

    public void setLocalTime(String localTime) {
        this.localTime = localTime;
    }
}
