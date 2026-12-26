package com.github.enerccio.spicychat.domain.model;

import java.util.ArrayList;
import java.util.List;

/** A message in the chat of a wizard: words of the user, or one round of the model with the functions it called. */
public class WizardMessage {

    private boolean fromUser;
    /** What the page shows. */
    private String text;
    /** What the model reads for a message of the user: the words with what the user changed in the draft. Kept, so it stays the same in every request. */
    private String sent;
    private String reasoning;
    private List<WizardCall> calls = new ArrayList<>();
    private List<WizardQuestion> questions = new ArrayList<>();
    /** The keys of the fields it wrote. */
    private List<String> written = new ArrayList<>();
    /** The keys of the fields it wanted to write and may not. */
    private List<String> kept = new ArrayList<>();

    public boolean isFromUser() {
        return fromUser;
    }

    public void setFromUser(boolean fromUser) {
        this.fromUser = fromUser;
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = text;
    }

    public String getSent() {
        return sent;
    }

    public void setSent(String sent) {
        this.sent = sent;
    }

    public String getReasoning() {
        return reasoning;
    }

    public void setReasoning(String reasoning) {
        this.reasoning = reasoning;
    }

    public List<WizardCall> getCalls() {
        return calls;
    }

    public void setCalls(List<WizardCall> calls) {
        this.calls = calls == null ? new ArrayList<>() : calls;
    }

    public List<WizardQuestion> getQuestions() {
        return questions;
    }

    public void setQuestions(List<WizardQuestion> questions) {
        this.questions = questions == null ? new ArrayList<>() : questions;
    }

    public List<String> getKept() {
        return kept;
    }

    public void setKept(List<String> kept) {
        this.kept = kept == null ? new ArrayList<>() : kept;
    }

    public List<String> getWritten() {
        return written;
    }

    public void setWritten(List<String> written) {
        this.written = written == null ? new ArrayList<>() : written;
    }
}
