package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.traits.ExtendedAttribute;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

/** A paired phone that is told by a push when a persona writes. It lasts as long as its pairing. */
@Entity
@Table(name = "push_devices")
public class PushDevice extends ExtendableEntity {

    /** The uuid of the credential of the pairing ({@code ApiKey}), which stays the same when its tokens are renewed. */
    @Column(nullable = false, length = 36)
    private String credential;

    /** Apple's token of the app on this phone, in hexadecimal digits. */
    @Transient
    @ExtendedAttribute
    private String token;

    /** The key its pushes are encrypted with, made by the phone; itself encrypted with the key of the installation. */
    @Transient
    @ExtendedAttribute
    private String protectedKey;

    /** Set for an app installed by Xcode, whose pushes go through Apple's test server. */
    @Transient
    @ExtendedAttribute
    private Boolean sandbox;

    /** Whether it is told of replies; null is yes. */
    @Transient
    @ExtendedAttribute
    private Boolean replies;

    /** Whether it is told of a persona who writes on her own; null is yes. */
    @Transient
    @ExtendedAttribute
    private Boolean wakes;

    public String getCredential() {
        return credential;
    }

    public void setCredential(String credential) {
        this.credential = credential;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getProtectedKey() {
        return protectedKey;
    }

    public void setProtectedKey(String protectedKey) {
        this.protectedKey = protectedKey;
    }

    public Boolean getSandbox() {
        return sandbox;
    }

    public void setSandbox(Boolean sandbox) {
        this.sandbox = sandbox;
    }

    public Boolean getReplies() {
        return replies;
    }

    public void setReplies(Boolean replies) {
        this.replies = replies;
    }

    public Boolean getWakes() {
        return wakes;
    }

    public void setWakes(Boolean wakes) {
        this.wakes = wakes;
    }
}
