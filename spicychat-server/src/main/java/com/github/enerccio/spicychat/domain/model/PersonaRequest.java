package com.github.enerccio.spicychat.domain.model;

import java.util.ArrayList;
import java.util.List;

/** Something a persona can ask the user to do, set up at a persona or a group: she calls it as a function and writes the values that go into its text. */
public class PersonaRequest {

    /** How the user answers it. */
    public enum Answer {
        YES_NO,
        /** They write something: the next message is the answer. */
        TEXT,
        /** They do one of the actions of the chat. */
        ACTION
    }

    /** Stays the same when the request is changed. */
    private String key;
    private String name;
    /** What the persona is told of when to use it, null for nothing. */
    private String use;
    private Answer answer = Answer.YES_NO;
    /** What the persona writes, by name. */
    private List<String> arguments = new ArrayList<>();
    /** What the chat shows, null for the name. */
    private String shown;
    /** With {@link Answer#TEXT}: what the empty field says that the user writes into. */
    private String field;
    /** With {@link Answer#ACTION}: the key of the action, and its name, which finds the one that took its place. */
    private String action;
    private String actionName;

    public PersonaRequest() {
    }

    public PersonaRequest(String key, String name, Answer answer, List<String> arguments, String shown) {
        this.key = key;
        this.name = name;
        this.answer = answer;
        setArguments(arguments);
        this.shown = shown;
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

    public String getUse() {
        return use;
    }

    public void setUse(String use) {
        this.use = use;
    }

    public Answer getAnswer() {
        return answer == null ? Answer.YES_NO : answer;
    }

    public void setAnswer(Answer answer) {
        this.answer = answer;
    }

    public List<String> getArguments() {
        return arguments == null ? List.of() : arguments;
    }

    public void setArguments(List<String> arguments) {
        this.arguments = arguments == null ? new ArrayList<>() : new ArrayList<>(arguments);
    }

    public String getShown() {
        return shown;
    }

    public void setShown(String shown) {
        this.shown = shown;
    }

    public String getField() {
        return field;
    }

    public void setField(String field) {
        this.field = field;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getActionName() {
        return actionName;
    }

    public void setActionName(String actionName) {
        this.actionName = actionName;
    }
}
