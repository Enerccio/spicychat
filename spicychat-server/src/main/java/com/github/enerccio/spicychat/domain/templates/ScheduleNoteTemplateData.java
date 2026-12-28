package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** What a persona is told of her schedule after the words of the user. Each part is there only when it is due. */
public class ScheduleNoteTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_SCHEDULE_PLAN)
    private String plan;

    @SpicyTemplateDescription(loc = S_L.DESC_SCHEDULE_OVER)
    private String over;

    @SpicyTemplateDescription(loc = S_L.DESC_SCHEDULE_BEGINS)
    private String begins;

    @SpicyTemplateDescription(loc = S_L.DESC_SCHEDULE_SOON)
    private String soon;

    @SpicyTemplateDescription(loc = S_L.DESC_SCHEDULE_MINUTES)
    private String minutes;

    public String getPlan() {
        return plan;
    }

    public void setPlan(String plan) {
        this.plan = plan;
    }

    public String getOver() {
        return over;
    }

    public void setOver(String over) {
        this.over = over;
    }

    public String getBegins() {
        return begins;
    }

    public void setBegins(String begins) {
        this.begins = begins;
    }

    public String getSoon() {
        return soon;
    }

    public void setSoon(String soon) {
        this.soon = soon;
    }

    public String getMinutes() {
        return minutes;
    }

    public void setMinutes(String minutes) {
        this.minutes = minutes;
    }
}
