package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** The data of the requests of the persona wizard. */
public class WizardTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_KIND)
    private String kind;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_WORLD)
    private String world;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_LORE)
    private String lore;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_OTHERS)
    private String others;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_MEDIUM)
    private String medium;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_GIVEN)
    private String given;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_ANSWERS)
    private String answers;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_DRAFT)
    private String draft;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_LOCKED)
    private String locked;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_FIELD)
    private String field;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_WISH)
    private String wish;

    public String getMedium() {
        return medium;
    }

    public void setMedium(String medium) {
        this.medium = medium;
    }

    public String getKind() {
        return kind;
    }

    public void setKind(String kind) {
        this.kind = kind;
    }

    public String getWorld() {
        return world;
    }

    public void setWorld(String world) {
        this.world = world;
    }

    public String getLore() {
        return lore;
    }

    public void setLore(String lore) {
        this.lore = lore;
    }

    public String getOthers() {
        return others;
    }

    public void setOthers(String others) {
        this.others = others;
    }

    public String getGiven() {
        return given;
    }

    public void setGiven(String given) {
        this.given = given;
    }

    public String getAnswers() {
        return answers;
    }

    public void setAnswers(String answers) {
        this.answers = answers;
    }

    public String getDraft() {
        return draft;
    }

    public void setDraft(String draft) {
        this.draft = draft;
    }

    public String getLocked() {
        return locked;
    }

    public void setLocked(String locked) {
        this.locked = locked;
    }

    public String getField() {
        return field;
    }

    public void setField(String field) {
        this.field = field;
    }

    public String getWish() {
        return wish;
    }

    public void setWish(String wish) {
        this.wish = wish;
    }

    /** The names stay macros: the model writes the texts with them, and the persona has no name yet. */
    @Override
    public String character() {
        return "{{char}}";
    }

    @Override
    public String user() {
        return "{{user}}";
    }
}
