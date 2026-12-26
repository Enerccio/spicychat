package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** The request that asks the model who speaks next ({@code SpicyPromptField.GROUP_DIRECTOR}). */
public class GroupDirectorTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_GROUP_CHAT)
    private String chat;

    @SpicyTemplateDescription(loc = S_L.DESC_GROUP_PEOPLE)
    private String people;

    @SpicyTemplateDescription(loc = S_L.DESC_GROUP_LINES)
    private String lines;

    @SpicyTemplateDescription(loc = S_L.DESC_GROUP_MUST)
    private String must;

    public String getChat() {
        return chat;
    }

    public void setChat(String chat) {
        this.chat = chat;
    }

    public String getPeople() {
        return people;
    }

    public void setPeople(String people) {
        this.people = people;
    }

    public String getLines() {
        return lines;
    }

    public void setLines(String lines) {
        this.lines = lines;
    }

    public String getMust() {
        return must;
    }

    public void setMust(String must) {
        this.must = must;
    }
}
