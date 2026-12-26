package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** What a persona is told of an emoji somebody tagged a message with ({@code SpicyPromptField.REACTION_NOTE}). */
public class ReactionTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_REACTION_WHO)
    private String who;

    @SpicyTemplateDescription(loc = S_L.DESC_REACTION_SELF)
    private String self;

    @SpicyTemplateDescription(loc = S_L.DESC_REACTION_EMOJI)
    private String emoji;

    @SpicyTemplateDescription(loc = S_L.DESC_REACTION_TO)
    private String to;

    @SpicyTemplateDescription(loc = S_L.DESC_REACTION_WORDS)
    private String words;

    public String getWho() {
        return who;
    }

    public void setWho(String who) {
        this.who = who;
    }

    public String getSelf() {
        return self;
    }

    public void setSelf(String self) {
        this.self = self;
    }

    public String getEmoji() {
        return emoji;
    }

    public void setEmoji(String emoji) {
        this.emoji = emoji;
    }

    public String getTo() {
        return to;
    }

    public void setTo(String to) {
        this.to = to;
    }

    public String getWords() {
        return words;
    }

    public void setWords(String words) {
        this.words = words;
    }
}
