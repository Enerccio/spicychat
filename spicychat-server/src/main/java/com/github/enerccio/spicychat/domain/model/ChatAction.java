package com.github.enerccio.spicychat.domain.model;

import java.util.ArrayList;
import java.util.List;

/** Something the user can do in a chat instead of writing, set up at a persona or a group: what the chat shows of it and what the personas are told are two templates. */
public class ChatAction {

    /** Stays the same when the action is changed. */
    private String key;
    private String name;
    /** Whether the user is asked for something that goes into the templates. */
    private boolean argument;
    /** What the user is asked for, by name; null in an action stored before they had names: then {@link #argument} says whether it is one. */
    private List<String> arguments;
    /** What the chat shows, null for the name. */
    private String shown;
    /** What the personas are told, word for word. */
    private String told;

    public ChatAction() {
    }

    public ChatAction(String key, String name, List<String> arguments, String shown, String told) {
        this.key = key;
        this.name = name;
        setArguments(arguments);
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

    /** What the user is asked for, in order. One alone may have an empty name. */
    public List<String> getArguments() {
        return arguments != null ? arguments : argument ? List.of("") : List.of();
    }

    public void setArguments(List<String> arguments) {
        this.arguments = arguments == null ? null : new ArrayList<>(arguments);
        if (arguments != null) {
            argument = !arguments.isEmpty();
        }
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
