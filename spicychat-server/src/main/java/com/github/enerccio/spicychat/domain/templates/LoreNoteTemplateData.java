package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** What a persona is told of facts about her that are new to a chat. */
public class LoreNoteTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_LORE_FACTS)
    private String facts;

    public String getFacts() {
        return facts;
    }

    public void setFacts(String facts) {
        this.facts = facts;
    }
}
