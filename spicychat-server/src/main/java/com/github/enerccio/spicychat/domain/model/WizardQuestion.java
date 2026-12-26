package com.github.enerccio.spicychat.domain.model;

import java.util.ArrayList;
import java.util.List;

/** A question the model asks in the chat of a wizard. */
public class WizardQuestion {

    private String question;
    /** Answers to pick from. */
    private List<String> suggestions = new ArrayList<>();

    public WizardQuestion() {
    }

    public WizardQuestion(String question, List<String> suggestions) {
        this.question = question;
        this.suggestions = suggestions;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public List<String> getSuggestions() {
        return suggestions;
    }

    public void setSuggestions(List<String> suggestions) {
        this.suggestions = suggestions;
    }
}
