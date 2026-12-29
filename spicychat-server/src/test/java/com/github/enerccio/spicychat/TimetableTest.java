package com.github.enerccio.spicychat;

import java.util.Map;
import com.github.enerccio.spicychat.domain.model.ScheduleEntry;
import com.github.enerccio.spicychat.domain.schedule.Timetable;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The week of a persona without a database: what is when, and its lines. 2026-12-28 is a Monday. */
class TimetableTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Prague");
    private static final String WEEK = "Mon-Fri 09:00-17:00 | Work | the archive\nFri, Sat 22:00-02:00 | Bar shift";

    private final Timetable timetable = new Timetable(Timetable.parse(WEEK), ZONE);

    private static Instant at(String time) {
        return LocalDateTime.parse(time).atZone(ZONE).toInstant();
    }

    private String now(String time) {
        Timetable.Occurrence one = timetable.at(at(time));
        return one == null ? null : one.entry().getWhat();
    }

    @Test
    void theLinesAreReadAndWritten() {
        assertThat(Timetable.text(timetable.entries())).isEqualTo(WEEK);
        assertThat(Timetable.text(Timetable.parse("- Monday to Wednesday 9:00 - 17:00 | Work |\nweekends 10:00-24:00|Sleep\nevery day 08:00-08:30 | Run | park\nSun-Mon 1:00-2:00 | Read")))
                .isEqualTo("Mon-Wed 09:00-17:00 | Work\nSat, Sun 10:00-00:00 | Sleep\nDaily 08:00-08:30 | Run | park\nMon, Sun 01:00-02:00 | Read");
        assertThat(Timetable.parse(null)).isEmpty();
        assertThat(Timetable.text(List.of())).isNull();
        for (String wrong : List.of("Work from nine", "Foo 09:00-10:00 | Work", "Mon 25:00-26:00 | Work", "Mon 09:00-09:00 | Work", "Mon 09:00-10:00 | ")) {
            assertThatThrownBy(() -> Timetable.parse(wrong)).as(wrong).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void whatIsWhen() {
        assertThat(now("2026-12-28T08:59")).isNull();
        assertThat(now("2026-12-28T09:00")).isEqualTo("Work");
        assertThat(now("2026-12-28T17:00")).isNull();
        assertThat(now("2027-01-02T01:30")).as("from Friday into Saturday").isEqualTo("Bar shift");
        assertThat(now("2027-01-04T01:30")).as("Sunday has none that goes into Monday").isNull();
        assertThat(timetable.between(at("2027-01-01T10:00"), at("2027-01-02T00:00"))).extracting(one -> one.entry().getWhat()).containsExactly("Work", "Bar shift");
    }

    @Test
    void anotherZoneMayBeOnAnotherDay() {
        List<ScheduleEntry> there = timetable.in(ZoneId.of("Asia/Tokyo"), at("2026-12-28T12:00"));
        assertThat(Timetable.text(there)).isEqualTo("Mon-Fri 17:00-01:00 | Work | the archive\nSat, Sun 06:00-10:00 | Bar shift");
    }

    @Test
    void theLinesOfTheWizardKeepTheMoods() {
        List<ScheduleEntry> before = Timetable.parse("Mon 09:00-17:00 | Work | the archive\nTue 18:00-19:00 | Training\nWed 09:00-10:00 | Rest");
        before.get(0).setMoods(Map.of("focused", 2));
        before.get(1).setMoods(Map.of("playful", 1));
        List<ScheduleEntry> after = Timetable.withMoodsOf(Timetable.parse("Mon 09:00-17:00 | Work | the archive\nThu 18:00-19:00 | training\nFri 09:00-10:00 | Church"), before);
        assertThat(after).extracting(ScheduleEntry::getMoods).containsExactly(Map.of("focused", 2), Map.of("playful", 1), null);
        assertThat(Timetable.checked(after.getFirst()).getMoods()).containsOnly(Map.entry("focused", 2));
        assertThat(Timetable.checked(after.getFirst().with(Map.of("focused", 0))).getMoods()).as("none can be rolled").isNull();
    }
}
