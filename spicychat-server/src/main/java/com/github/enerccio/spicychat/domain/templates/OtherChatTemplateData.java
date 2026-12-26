package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** What a persona knows from another chat of hers ({@code SpicyPromptField.OTHER_CHAT}). */
public class OtherChatTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_OTHER_GROUP)
    private String group;

    @SpicyTemplateDescription(loc = S_L.DESC_OTHER_SUMMARIES)
    private String before;

    @SpicyTemplateDescription(loc = S_L.DESC_OTHER_MESSAGES)
    private String messages;

    public String getGroup() {
        return group;
    }

    public void setGroup(String group) {
        this.group = group;
    }

    public String getBefore() {
        return before;
    }

    public void setBefore(String before) {
        this.before = before;
    }

    public String getMessages() {
        return messages;
    }

    public void setMessages(String messages) {
        this.messages = messages;
    }
}
