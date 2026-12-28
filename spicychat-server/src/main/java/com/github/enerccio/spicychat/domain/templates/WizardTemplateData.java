package com.github.enerccio.spicychat.domain.templates;

import com.github.enerccio.joi.domain.templates.JoiTemplateData;
import com.github.enerccio.spicychat.loc.S_L;

/** The data of the prompts of the wizards. Each prompt has only some of it. */
public class WizardTemplateData extends JoiTemplateData {

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_KIND)
    private String kind;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_WORLD)
    private String world;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_LORE)
    private String lore;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_OTHERS)
    private String others;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_NEIGHBOURS)
    private String neighbours;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_MEDIUM)
    private String medium;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_CHANGES)
    private String changes;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_LOCKS)
    private String locks;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_WORDS)
    private String words;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_FIELD)
    private String field;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_WISH)
    private String wish;

    @SpicyTemplateDescription(loc = S_L.DESC_TEMPLATE_NAMES)
    private String names;

    @SpicyTemplateDescription(loc = S_L.DESC_WIZARD_BODY)
    private String body;

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body;
    }

    public String getNames() {
        return names;
    }

    public void setNames(String names) {
        this.names = names;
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

    public String getNeighbours() {
        return neighbours;
    }

    public void setNeighbours(String neighbours) {
        this.neighbours = neighbours;
    }

    public String getMedium() {
        return medium;
    }

    public void setMedium(String medium) {
        this.medium = medium;
    }

    public String getChanges() {
        return changes;
    }

    public void setChanges(String changes) {
        this.changes = changes;
    }

    public String getLocks() {
        return locks;
    }

    public void setLocks(String locks) {
        this.locks = locks;
    }

    public String getWords() {
        return words;
    }

    public void setWords(String words) {
        this.words = words;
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

    /** The model writes the names as these two words, so they stay in the prompt. */
    @Override
    public String character() {
        return "{{char}}";
    }

    @Override
    public String user() {
        return "{{user}}";
    }
}
