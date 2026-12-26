package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** What a persona is told of who comes and goes in a group chat ({@code SpicyPromptField.GROUP_NOTE}); one of the kinds is set. */
public class GroupNoteTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_GROUP_WHO)
    private String who;

    @SpicyTemplateDescription(loc = S_L.DESC_GROUP_JOINED)
    private String joined;

    @SpicyTemplateDescription(loc = S_L.DESC_GROUP_LEFT)
    private String left;

    @SpicyTemplateDescription(loc = S_L.DESC_GROUP_REASON)
    private String reason;

    @SpicyTemplateDescription(loc = S_L.DESC_GROUP_INVITES)
    private String invites;

    @SpicyTemplateDescription(loc = S_L.DESC_GROUP_SELF)
    private String self;

    public String getWho() {
        return who;
    }

    public void setWho(String who) {
        this.who = who;
    }

    public String getJoined() {
        return joined;
    }

    public void setJoined(String joined) {
        this.joined = joined;
    }

    public String getLeft() {
        return left;
    }

    public void setLeft(String left) {
        this.left = left;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getInvites() {
        return invites;
    }

    public void setInvites(String invites) {
        this.invites = invites;
    }

    public String getSelf() {
        return self;
    }

    public void setSelf(String self) {
        this.self = self;
    }
}
