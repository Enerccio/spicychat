package com.github.enerccio.spicychat.domain.model;

import java.util.ArrayList;
import java.util.List;

/** A question of the persona wizard. */
public class WizardQuestion {

    private String question;
    /** Answers to pick from. */
    private List<String> suggestions = new ArrayList<>();
    /** Null until it is answered; blank leaves it to the model. */
    private String answer;

    public WizardQuestion() {
    }

    public WizardQuestion(String question, List<String> suggestions, String answer) {
        this.question = question;
        this.suggestions = suggestions;
        this.answer = answer;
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

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }
}
