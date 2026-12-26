package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** What a persona is told when she writes on her own ({@code SpicyPromptField.WAKE}). */
public class WakeTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_GROUP_CHAT)
    private String chat;

    @SpicyTemplateDescription(loc = S_L.DESC_WAKE_PASSED)
    private String passed;

    @SpicyTemplateDescription(loc = S_L.DESC_WAKE_WAITING)
    private String waiting;

    public String getChat() {
        return chat;
    }

    public void setChat(String chat) {
        this.chat = chat;
    }

    public String getPassed() {
        return passed;
    }

    public void setPassed(String passed) {
        this.passed = passed;
    }

    public String getWaiting() {
        return waiting;
    }

    public void setWaiting(String waiting) {
        this.waiting = waiting;
    }
}
