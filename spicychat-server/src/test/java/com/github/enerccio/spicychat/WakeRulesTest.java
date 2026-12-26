package com.github.enerccio.spicychat;

import com.github.enerccio.spicychat.chat.WakeRules;
import com.github.enerccio.spicychat.chat.WakeSettings;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.random.RandomGenerator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** When a persona writes next. */
class WakeRulesTest {

    private static final ZoneId PRAGUE = ZoneId.of("Europe/Prague");

    private static WakeSettings settings(int shortest, int longest, int from, int to) {
        return new WakeSettings(true, shortest, longest, from * 60, to * 60, 2, PRAGUE.getId()).check();
    }

    private static Instant at(String local) {
        return java.time.LocalDateTime.parse(local).atZone(PRAGUE).toInstant();
    }

    @Test
    void theWaitIsBetweenItsLimitsAndNeverEndsInTheQuietHours() {
        WakeSettings settings = settings(60, 36 * 60, 22, 8);
        RandomGenerator random = new java.util.Random(7);
        Instant now = at("2026-12-26T18:00");
        boolean moved = false;
        for (int i = 0; i < 2000; i++) {
            Instant next = WakeRules.next(settings, now, random);
            assertThat(Duration.between(now, next)).isBetween(Duration.ofMinutes(60), Duration.ofHours(36 + 11));
            assertThat(WakeRules.quiet(settings, next)).as("%s", next.atZone(PRAGUE)).isFalse();
            moved |= next.atZone(PRAGUE).getHour() == 8;
        }
        assertThat(moved).isTrue();
        assertThat(WakeRules.next(settings(60, 60, 22, 8), now, random)).isEqualTo(at("2026-12-26T19:00"));
    }

    @Test
    void theQuietHoursAreThoseOfTheUsersZone() {
        WakeSettings night = settings(60, 60, 22, 8);
        assertThat(WakeRules.quiet(night, at("2026-12-26T22:00"))).isTrue();
        assertThat(WakeRules.quiet(night, at("2026-12-27T07:59"))).isTrue();
        assertThat(WakeRules.quiet(night, at("2026-12-27T08:00"))).isFalse();
        assertThat(WakeRules.awake(night, at("2026-12-26T23:30"), () -> 0L)).isEqualTo(at("2026-12-27T08:00"));
        assertThat(WakeRules.awake(night, at("2026-12-27T03:00"), () -> 0L)).isEqualTo(at("2026-12-27T08:00"));
        WakeSettings noon = settings(60, 60, 12, 14);
        assertThat(WakeRules.quiet(noon, at("2026-12-27T13:00"))).isTrue();
        assertThat(WakeRules.quiet(noon, at("2026-12-27T14:00"))).isFalse();
        assertThat(WakeRules.quiet(settings(60, 60, 0, 0), at("2026-12-27T00:00"))).as("none").isFalse();
        // the clocks go forward in this night
        assertThat(WakeRules.awake(night, at("2026-03-28T23:00"), () -> 0L)).isEqualTo(at("2026-03-29T08:00"));
    }

    @Test
    void whatMakesNoSenseIsRefused() {
        assertThatThrownBy(() -> settings(1, 60, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> settings(120, 60, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> settings(60, 60, 24, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new WakeSettings(true, 60, 60, 0, 0, 0, null).check()).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new WakeSettings(true, 60, 60, 0, 0, 1, "Nowhere/Town").check()).isInstanceOf(IllegalArgumentException.class);
        assertThat(WakeSettings.of(settings(60, 90, 1, 2).toJson())).isEqualTo(settings(60, 90, 1, 2));
        assertThat(WakeSettings.of(null).on()).isFalse();
    }

    @Test
    void aTimeIsSaidAsPeopleDo() {
        assertThat(WakeRules.words(Duration.ofMinutes(25))).isEqualTo("25 minutes");
        assertThat(WakeRules.words(Duration.ofMinutes(65))).isEqualTo("about an hour");
        assertThat(WakeRules.words(Duration.ofHours(5))).isEqualTo("about 5 hours");
        assertThat(WakeRules.words(Duration.ofHours(26))).isEqualTo("about a day");
        assertThat(WakeRules.words(Duration.ofDays(9))).isEqualTo("about 9 days");
    }
}
