package com.github.enerccio.spicychat.domain.model;

/** A property the user made up: its name and its text. */
public class NamedText {

    private String name;
    private String text;

    public NamedText() {
    }

    public NamedText(String name, String text) {
        this.name = name;
        this.text = text;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }
}
