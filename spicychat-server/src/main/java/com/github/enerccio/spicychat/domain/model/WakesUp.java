package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.llm.commons.domain.security.model.User;
import java.util.Date;

/** A chat whose personas write on their own from time to time. */
public interface WakesUp {

    String getUuid();

    User getOwner();

    /** The settings as they are stored ({@code WakeSettings.toJson}), null when they were never made. */
    String getWakes();

    void setWakes(String wakes);

    /** When a persona writes next; null when none does. */
    Date getWakesAt();

    void setWakesAt(Date wakesAt);
}
