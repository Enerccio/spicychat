package com.github.enerccio.spicychat.chat;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.random.RandomGenerator;

/** When a persona writes next, without anything of the application. */
public final class WakeRules {

    /** After the quiet hours not all chats write at once: they are spread over this time at most. */
    private static final int SPREAD_MINUTES = 60;

    private WakeRules() {
    }

    /** A time between the shortest and the longest wait from now, outside the quiet hours. */
    public static Instant next(WakeSettings settings, Instant now, RandomGenerator random) {
        long shortest = Duration.ofMinutes(settings.shortest()).toSeconds();
        long longest = Duration.ofMinutes(settings.longest()).toSeconds();
        return awake(settings, now.plusSeconds(shortest + (longest == shortest ? 0 : random.nextLong(longest - shortest + 1))), random);
    }

    public static boolean quiet(WakeSettings settings, Instant at) {
        ZonedDateTime local = at.atZone(settings.zoneId());
        int minute = local.getHour() * 60 + local.getMinute();
        return settings.quietFrom() <= settings.quietTo() ? minute >= settings.quietFrom() && minute < settings.quietTo()
                : minute >= settings.quietFrom() || minute < settings.quietTo();
    }

    /** The same time, or one soon after the quiet hours it is in. */
    public static Instant awake(WakeSettings settings, Instant at, RandomGenerator random) {
        if (!quiet(settings, at)) {
            return at;
        }
        ZonedDateTime local = at.atZone(settings.zoneId());
        ZonedDateTime end = local.with(LocalTime.of(settings.quietTo() / 60, settings.quietTo() % 60));
        if (!end.isAfter(local)) {
            end = end.plusDays(1);
        }
        int open = Math.floorMod(settings.quietFrom() - settings.quietTo(), 24 * 60);
        return end.toInstant().plusSeconds(random.nextLong(Math.min(SPREAD_MINUTES, open) * 60L));
    }

    /** A stretch of time as one says it: "about 3 hours". */
    public static String words(Duration time) {
        long minutes = Math.max(1, time.toMinutes());
        if (minutes < 60) {
            return minutes == 1 ? "1 minute" : minutes + " minutes";
        }
        long hours = Math.round(minutes / 60.0);
        if (hours < 24) {
            return hours == 1 ? "about an hour" : "about " + hours + " hours";
        }
        long days = Math.round(hours / 24.0);
        return days == 1 ? "about a day" : "about " + days + " days";
    }
}
