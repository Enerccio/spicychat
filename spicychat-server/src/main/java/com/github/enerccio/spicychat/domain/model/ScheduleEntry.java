package com.github.enerccio.spicychat.domain.model;

import java.util.ArrayList;
import java.util.List;

/** Something a persona does every week at the same time ({@code Timetable} reads it): on these days, from one time of the server to another. */
public class ScheduleEntry {

    /** The days it begins on, by the name of the {@link java.time.DayOfWeek}. */
    private List<String> days = new ArrayList<>();
    /** As 09:00. */
    private String from;
    /** As 17:00; not after {@link #from} means on the next day. */
    private String until;
    private String what;
    /** Where she is then, null when it is not said. */
    private String where;

    public ScheduleEntry() {
    }

    public ScheduleEntry(List<String> days, String from, String until, String what, String where) {
        this.days = new ArrayList<>(days);
        this.from = from;
        this.until = until;
        this.what = what;
        this.where = where;
    }

    public List<String> getDays() {
        return days == null ? List.of() : days;
    }

    public void setDays(List<String> days) {
        this.days = days == null ? new ArrayList<>() : new ArrayList<>(days);
    }

    public String getFrom() {
        return from;
    }

    public void setFrom(String from) {
        this.from = from;
    }

    public String getUntil() {
        return until;
    }

    public void setUntil(String until) {
        this.until = until;
    }

    public String getWhat() {
        return what;
    }

    public void setWhat(String what) {
        this.what = what;
    }

    public String getWhere() {
        return where;
    }

    public void setWhere(String where) {
        this.where = where;
    }
}
