package com.github.enerccio.spicychat.domain.model;

/** Something the user can do in a chat instead of writing, set up at a persona or a group: what the chat shows of it and what the personas are told are two templates. */
public class ChatAction {

    /** Stays the same when the action is changed. */
    private String key;
    private String name;
    /** Whether the user is asked for something that goes into the templates. */
    private boolean argument;
    /** What the chat shows, null for the name. */
    private String shown;
    /** What the personas are told, word for word. */
    private String told;

    public ChatAction() {
    }

    public ChatAction(String key, String name, boolean argument, String shown, String told) {
        this.key = key;
        this.name = name;
        this.argument = argument;
        this.shown = shown;
        this.told = told;
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public boolean isArgument() {
        return argument;
    }

    public void setArgument(boolean argument) {
        this.argument = argument;
    }

    public String getShown() {
        return shown;
    }

    public void setShown(String shown) {
        this.shown = shown;
    }

    public String getTold() {
        return told;
    }

    public void setTold(String told) {
        this.told = told;
    }
}
