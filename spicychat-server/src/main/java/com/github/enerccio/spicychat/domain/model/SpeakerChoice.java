package com.github.enerccio.spicychat.domain.model;

/** Who decides who speaks next in a group chat. */
public enum SpeakerChoice {
    /** Whoever is addressed, else by how talkative each is and how long they have been silent. */
    RULES,
    /** The model is asked. */
    DIRECTOR
}
