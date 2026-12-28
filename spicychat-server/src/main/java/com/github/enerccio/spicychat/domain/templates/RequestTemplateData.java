package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** What a persona is told of the user's answer to something a persona asked for ({@code SpicyPromptField.REQUEST_NOTE}). One of the last six is set. */
public class RequestTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_REQUEST_REQUEST)
    private String request;

    @SpicyTemplateDescription(loc = S_L.DESC_REQUEST_WHO)
    private String who;

    @SpicyTemplateDescription(loc = S_L.DESC_REQUEST_YES)
    private String yes;

    @SpicyTemplateDescription(loc = S_L.DESC_REQUEST_NO)
    private String no;

    @SpicyTemplateDescription(loc = S_L.DESC_REQUEST_TYPED)
    private String typed;

    @SpicyTemplateDescription(loc = S_L.DESC_REQUEST_DONE)
    private String done;

    @SpicyTemplateDescription(loc = S_L.DESC_REQUEST_REFUSED)
    private String refused;

    @SpicyTemplateDescription(loc = S_L.DESC_REQUEST_IGNORED)
    private String ignored;

    public String getRequest() {
        return request;
    }

    public void setRequest(String request) {
        this.request = request;
    }

    public String getWho() {
        return who;
    }

    public void setWho(String who) {
        this.who = who;
    }

    public String getYes() {
        return yes;
    }

    public void setYes(String yes) {
        this.yes = yes;
    }

    public String getNo() {
        return no;
    }

    public void setNo(String no) {
        this.no = no;
    }

    public String getTyped() {
        return typed;
    }

    public void setTyped(String typed) {
        this.typed = typed;
    }

    public String getDone() {
        return done;
    }

    public void setDone(String done) {
        this.done = done;
    }

    public String getRefused() {
        return refused;
    }

    public void setRefused(String refused) {
        this.refused = refused;
    }

    public String getIgnored() {
        return ignored;
    }

    public void setIgnored(String ignored) {
        this.ignored = ignored;
    }
}
