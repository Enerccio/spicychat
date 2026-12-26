package com.github.enerccio.spicychat.domain.model;

/** What a line of a group chat is. */
public enum GroupLineKind {
    /** The user's words. */
    USER,
    /** What a persona said. */
    PERSONA,
    /** A persona had the word and chose to say nothing: the user sees it, the others are not told. */
    SILENT,
    /** A persona came in. */
    JOINED,
    /** A persona left, or the user sent them out. */
    LEFT,
    /** A persona would like another one to come in; the user answers. */
    INVITATION
}
