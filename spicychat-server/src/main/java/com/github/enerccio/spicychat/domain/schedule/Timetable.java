package com.github.enerccio.spicychat.domain.schedule;

import com.github.enerccio.spicychat.domain.model.ScheduleEntry;
import org.apache.commons.lang3.StringUtils;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The week of a persona: what of it is when, and its text form, a line for each entry: {@code Mon-Fri 09:00-17:00 | Work | the archive}. The times of the
 * entries are those of the zone of the timetable.
 */
public record Timetable(List<ScheduleEntry> entries, ZoneId zone) {

    public static final int MOST = 50;
    public static final int LONGEST = 200;
    /** The largest weight of a mood. */
    public static final int HEAVIEST = 100;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
    private static final Pattern LINE = Pattern.compile("^(.+?)\\s+(\\d{1,2}:\\d{2})\\s*(?:-|–|to)\\s*(\\d{1,2}:\\d{2})\\s*\\|([^|]*)(?:\\|([^|]*))?$", Pattern.CASE_INSENSITIVE);

    /** An entry on one day. */
    public record Occurrence(ScheduleEntry entry, Instant start, Instant end) {

        public boolean at(Instant moment) {
            return !start.isAfter(moment) && end.isAfter(moment);
        }
    }

    // --- when ---

    /** What is going on at some time from the one moment to the other, by its start. */
    public List<Occurrence> between(Instant from, Instant to) {
        List<Occurrence> all = new ArrayList<>();
        LocalDate last = to.atZone(zone).toLocalDate();
        // what began the day before may go past midnight
        for (LocalDate day = from.atZone(zone).toLocalDate().minusDays(1); !day.isAfter(last); day = day.plusDays(1)) {
            for (ScheduleEntry entry : entries) {
                if (!entry.getDays().contains(day.getDayOfWeek().name())) {
                    continue;
                }
                LocalTime begins = LocalTime.parse(entry.getFrom());
                LocalTime ends = LocalTime.parse(entry.getUntil());
                Instant start = day.atTime(begins).atZone(zone).toInstant();
                Instant end = (ends.isAfter(begins) ? day : day.plusDays(1)).atTime(ends).atZone(zone).toInstant();
                if (start.isBefore(to) && end.isAfter(from)) {
                    all.add(new Occurrence(entry, start, end));
                }
            }
        }
        all.sort(Comparator.comparing(Occurrence::start));
        return all;
    }

    /** What is going on; of several what began last. Null for nothing. */
    public Occurrence at(Instant moment) {
        return between(moment, moment.plusMillis(1)).stream().filter(one -> one.at(moment)).reduce((_, later) -> later).orElse(null);
    }

    /** The entries with the days and times of another zone, as far as the two are apart at the moment. */
    public List<ScheduleEntry> in(ZoneId other, Instant moment) {
        LocalDate monday = moment.atZone(zone).toLocalDate().with(DayOfWeek.MONDAY);
        ZoneOffset here = zone.getRules().getOffset(moment);
        ZoneOffset there = other.getRules().getOffset(moment);
        return entries.stream().map(entry -> {
            List<String> days = entry.getDays().stream().map(DayOfWeek::valueOf).map(day -> monday.with(day).atTime(LocalTime.parse(entry.getFrom())).atOffset(here)
                    .withOffsetSameInstant(there).getDayOfWeek().name()).toList();
            return new ScheduleEntry(days, moved(entry.getFrom(), here, there), moved(entry.getUntil(), here, there), entry.getWhat(), entry.getWhere()).with(entry.getMoods());
        }).toList();
    }

    private static String moved(String time, ZoneOffset from, ZoneOffset to) {
        return TIME.format(LocalTime.parse(time).plusSeconds(to.getTotalSeconds() - from.getTotalSeconds()));
    }

    // --- what is right ---

    /**
     * The entry as it is stored: its texts and times in their form.
     *
     * @throws IllegalArgumentException with what is wrong, in words for the model
     */
    public static ScheduleEntry checked(ScheduleEntry entry) {
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (String day : entry.getDays()) {
            days.add(DayOfWeek.valueOf(day));
        }
        String what = StringUtils.normalizeSpace(StringUtils.defaultString(entry.getWhat()));
        String where = StringUtils.trimToNull(StringUtils.normalizeSpace(entry.getWhere()));
        if (days.isEmpty()) {
            throw new IllegalArgumentException("An entry of the schedule needs a day");
        }
        if (what.isEmpty()) {
            throw new IllegalArgumentException("An entry of the schedule says what is done");
        }
        if (what.length() > LONGEST || where != null && where.length() > LONGEST) {
            throw new IllegalArgumentException("What is done and where are at most " + LONGEST + " characters each");
        }
        LocalTime from = time(entry.getFrom());
        LocalTime until = time(entry.getUntil());
        if (from.equals(until)) {
            throw new IllegalArgumentException("An entry of the schedule begins and ends at the same time");
        }
        // the line form divides with it
        return new ScheduleEntry(days.stream().map(DayOfWeek::name).toList(), TIME.format(from), TIME.format(until), what.replace('|', '/'), where == null ? null : where.replace('|', '/'))
                .with(moods(entry.getMoods()));
    }

    /** Those that can be rolled; null for none. */
    private static Map<String, Integer> moods(Map<String, Integer> moods) {
        Map<String, Integer> rolled = new LinkedHashMap<>();
        if (moods != null) {
            moods.forEach((key, weight) -> {
                if (weight != null && weight > 0) {
                    rolled.put(key, Math.min(weight, HEAVIEST));
                }
            });
        }
        return rolled.isEmpty() ? null : rolled;
    }

    /**
     * Entries that were read from lines, which say nothing of moods, with the moods of the entries they come from: the one with the same line, else one
     * that does the same.
     */
    public static List<ScheduleEntry> withMoodsOf(List<ScheduleEntry> read, List<ScheduleEntry> before) {
        for (ScheduleEntry entry : read) {
            String line = text(List.of(entry));
            before.stream().filter(old -> line.equals(text(List.of(old)))).findFirst()
                    .or(() -> before.stream().filter(old -> old.getMoods() != null && entry.getWhat().equalsIgnoreCase(old.getWhat())).findFirst())
                    .ifPresent(old -> entry.setMoods(old.getMoods()));
        }
        return read;
    }

    public static List<ScheduleEntry> checked(List<ScheduleEntry> entries) {
        if (entries.size() > MOST) {
            throw new IllegalArgumentException("A schedule has at most " + MOST + " entries");
        }
        return entries.stream().map(Timetable::checked).toList();
    }

    private static LocalTime time(String text) {
        try {
            String full = StringUtils.leftPad(StringUtils.defaultString(text).strip(), 5, '0');
            return "24:00".equals(full) ? LocalTime.MIDNIGHT : LocalTime.parse(full);
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("There is no time " + text + ": times go from 00:00 to 23:59");
        }
    }

    // --- as text ---

    private static String name(DayOfWeek day) {
        return day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH);
    }

    /** The days in short: {@code Mon-Fri, Sun}. */
    public static String days(List<String> names) {
        List<DayOfWeek> days = names.stream().map(DayOfWeek::valueOf).sorted().toList();
        if (days.size() == 7) {
            return "Daily";
        }
        List<String> parts = new ArrayList<>();
        for (int at = 0; at < days.size(); ) {
            int last = at;
            while (last + 1 < days.size() && days.get(last + 1).getValue() == days.get(last).getValue() + 1) {
                last++;
            }
            if (last - at >= 2) {
                parts.add(name(days.get(at)) + "-" + name(days.get(last)));
            } else {
                days.subList(at, last + 1).forEach(day -> parts.add(name(day)));
            }
            at = last + 1;
        }
        return String.join(", ", parts);
    }

    /** A line for each entry; null for none. */
    public static String text(List<ScheduleEntry> entries) {
        return entries.isEmpty() ? null : entries.stream().map(entry -> days(entry.getDays()) + " " + entry.getFrom() + "-" + entry.getUntil() + " | " + entry.getWhat()
                + (StringUtils.isBlank(entry.getWhere()) ? "" : " | " + entry.getWhere())).collect(Collectors.joining("\n"));
    }

    /**
     * Reads the lines of {@link #text}.
     *
     * @throws IllegalArgumentException with what is wrong, in words for the model
     */
    public static List<ScheduleEntry> parse(String text) {
        List<ScheduleEntry> entries = new ArrayList<>();
        for (String raw : StringUtils.defaultString(text).split("\\R")) {
            String line = raw.strip().replaceFirst("^[-*•]\\s+", "");
            if (line.isEmpty()) {
                continue;
            }
            Matcher read = LINE.matcher(line);
            if (!read.matches()) {
                throw new IllegalArgumentException("This line of the schedule can't be read: " + line + " (write it as: Mon-Fri 09:00-17:00 | what is done | where)");
            }
            entries.add(new ScheduleEntry(readDays(read.group(1)), read.group(2), read.group(3), read.group(4), read.group(5)));
        }
        return checked(entries);
    }

    private static List<String> readDays(String text) {
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (String part : text.toLowerCase(Locale.ROOT).split("\\s*(?:,|&|\\band\\b)\\s*")) {
            String one = StringUtils.removeEnd(part.strip(), ":");
            switch (one) {
                case "" -> {
                }
                case "daily", "every day", "everyday" -> days.addAll(EnumSet.allOf(DayOfWeek.class));
                case "weekdays" -> days.addAll(EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY));
                case "weekend", "weekends" -> days.addAll(EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY));
                default -> {
                    String[] range = one.split("\\s*(?:-|–|\\bto\\b)\\s*");
                    if (range.length > 2) {
                        throw new IllegalArgumentException("There are no days " + one);
                    }
                    DayOfWeek last = readDay(range[range.length - 1]);
                    for (DayOfWeek day = readDay(range[0]); ; day = day.plus(1)) {
                        days.add(day);
                        if (day == last) {
                            break;
                        }
                    }
                }
            }
        }
        return days.stream().map(DayOfWeek::name).toList();
    }

    private static DayOfWeek readDay(String text) {
        for (DayOfWeek day : DayOfWeek.values()) {
            if (text.length() >= 3 && StringUtils.removeEnd(text, ".").length() >= 3 && (day.name().toLowerCase(Locale.ROOT) + "s").startsWith(StringUtils.removeEnd(text, "."))) {
                return day;
            }
        }
        throw new IllegalArgumentException("There is no day " + text + ": the days are Mon, Tue, Wed, Thu, Fri, Sat, Sun");
    }
}
