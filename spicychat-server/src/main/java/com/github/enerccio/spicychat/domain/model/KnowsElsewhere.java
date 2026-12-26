package com.github.enerccio.spicychat.domain.model;

import java.util.Date;

/**
 * A chat of a persona that keeps what she knows from her other chats. It stands early in her prompt, so it is a snapshot that is renewed seldom
 * ({@code Elsewhere}), and not made anew in every turn.
 */
public interface KnowsElsewhere {

    /** The text as her prompt has it, null for nothing. */
    String getElsewhere();

    void setElsewhere(String elsewhere);

    /** When it was made, null when it has to be made. */
    Date getElsewhereAt();

    void setElsewhereAt(Date elsewhereAt);

    /** Up to when this chat was summarized then. */
    Date getElsewhereCovered();

    void setElsewhereCovered(Date elsewhereCovered);
}
