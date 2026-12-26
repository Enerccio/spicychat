package com.github.enerccio.spicychat.domain.model;

/** A function the model called in the chat of a wizard, with what it got back. */
public class WizardCall {

    private String name;
    private String arguments;
    /** What some providers want back with the call. */
    private String signature;
    private String result;
    private boolean failed;

    public WizardCall() {
    }

    public WizardCall(String name, String arguments, String signature, String result, boolean failed) {
        this.name = name;
        this.arguments = arguments;
        this.signature = signature;
        this.result = result;
        this.failed = failed;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getArguments() {
        return arguments;
    }

    public void setArguments(String arguments) {
        this.arguments = arguments;
    }

    public String getSignature() {
        return signature;
    }

    public void setSignature(String signature) {
        this.signature = signature;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public boolean isFailed() {
        return failed;
    }

    public void setFailed(boolean failed) {
        this.failed = failed;
    }
}
