package com.github.enerccio.spicychat.domain.model;

/** What a persona, or the user, filled a category of her world with in one chat. A later one of the same category replaces it, but it is kept: undo brings it back. */
public class CategoryValue {

    private String category;
    /** Blank when the user made it open again. */
    private String text;
    /** When it was written, in milliseconds. */
    private long since;
    /** The message of her turn it was written in, null when the user wrote it. */
    private Long message;

    public CategoryValue() {
    }

    public CategoryValue(String category, String text, long since, Long message) {
        this.category = category;
        this.text = text;
        this.since = since;
        this.message = message;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public long getSince() {
        return since;
    }

    public void setSince(long since) {
        this.since = since;
    }

    public Long getMessage() {
        return message;
    }

    public void setMessage(Long message) {
        this.message = message;
    }
}
