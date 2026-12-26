package com.github.enerccio.spicychat.chat;

import com.google.gson.Gson;
import java.time.DateTimeException;
import java.time.ZoneId;
import org.apache.commons.lang3.StringUtils;

/**
 * When the personas of a chat write on their own.
 *
 * @param shortest  the shortest wait, in minutes
 * @param longest   the longest wait, in minutes
 * @param quietFrom when the quiet hours begin, in minutes of the day
 * @param quietTo   when they end; the same as {@code quietFrom} for none
 * @param most      how many times they write without an answer of the user
 * @param zone      the time zone of the quiet hours, null for that of the server
 */
public record WakeSettings(boolean on, int shortest, int longest, int quietFrom, int quietTo, int most, String zone) {

    public static final int LEAST_MINUTES = 5;
    public static final int MOST_MINUTES = 60 * 24 * 60;
    public static final int MOST_WAKES = 10;
    private static final int DAY = 24 * 60;

    /** What a chat has until the user sets it up. */
    public static final WakeSettings OFF = new WakeSettings(false, 4 * 60, DAY, 22 * 60, 8 * 60, 2, null);

    private static final Gson GSON = new Gson();

    public static WakeSettings of(String json) {
        return StringUtils.isBlank(json) ? OFF : GSON.fromJson(json, WakeSettings.class);
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    /** @throws IllegalArgumentException with what is wrong */
    public WakeSettings check() {
        if (shortest < LEAST_MINUTES || longest > MOST_MINUTES || longest < shortest) {
            throw new IllegalArgumentException("The waits are from " + LEAST_MINUTES + " minutes to " + MOST_MINUTES / DAY + " days, the shortest before the longest");
        }
        if (quietFrom < 0 || quietFrom >= DAY || quietTo < 0 || quietTo >= DAY) {
            throw new IllegalArgumentException("The quiet hours are times of the day");
        }
        if (most < 1 || most > MOST_WAKES) {
            throw new IllegalArgumentException("From 1 to " + MOST_WAKES + " messages without an answer");
        }
        zoneId();
        return this;
    }

    public ZoneId zoneId() {
        try {
            return StringUtils.isBlank(zone) ? ZoneId.systemDefault() : ZoneId.of(zone);
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("There is no time zone " + zone, e);
        }
    }
}
