package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** What a persona is told when she answers the emojis of the user, who wrote nothing. */
public class ReactionAnswerTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_REACTION_TAGS)
    private String tags;

    public String getTags() {
        return tags;
    }

    public void setTags(String tags) {
        this.tags = tags;
    }
}
