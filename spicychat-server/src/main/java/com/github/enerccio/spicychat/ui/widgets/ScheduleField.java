package com.github.enerccio.spicychat.ui.widgets;

import com.github.enerccio.joi.domain.persona.Mood;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.llm.commons.utils.AppClock;
import com.github.enerccio.spicychat.chat.Schedules;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.ScheduleEntry;
import com.github.enerccio.spicychat.domain.schedule.Timetable;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.timepicker.TimePicker;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** The week a persona lives by, and the time zone whose real time she is told. */
@Configurable(preConstruction = true)
public class ScheduleField extends Div {

    @Autowired
    private Localization loc;

    @Autowired
    private PersonaService personaService;

    private final List<Mood> known;
    private final Checkbox on;
    private final Span clock = hint("");
    private final Div week = new Div();
    private final Div list = new Div();
    private final List<Row> rows = new ArrayList<>();
    private final ComboBox<String> zone;
    private final BiConsumer<Boolean, List<ScheduleEntry>> onChange;

    /** The moods of an entry: those of any time, or a choice of them with weights of its own. */
    private final class Moods extends Div {
        private final Map<String, Checkbox> ticks = new LinkedHashMap<>();
        private final Map<String, IntegerField> weights = new LinkedHashMap<>();
        private final Map<String, Span> chances = new LinkedHashMap<>();
        private final Checkbox own;
        private final Div table = new Div();
        private final Span help = hint(loc.getValue(S_L.HELP_SCHEDULE_MOODS));
        private final Span error = new Span(loc.getValue(S_L.ERROR_SCHEDULE_MOODS));

        Moods(Map<String, Integer> stored) {
            addClassName(SpicyCssStyles.SCHEDULE_MOODS);
            own = new Checkbox(loc.getValue(S_L.LABEL_SCHEDULE_MOODS), stored != null);
            own.addValueChangeListener(e -> {
                show();
                if (e.isFromClient()) {
                    ScheduleField.this.changed();
                }
            });
            for (Mood mood : known) {
                Integer weight = stored == null ? Integer.valueOf(mood.weight()) : stored.get(mood.key());
                Checkbox tick = new Checkbox(mood.name(), weight != null && weight > 0);
                IntegerField number = new IntegerField();
                number.setAriaLabel(String.format(loc.getValue(S_L.LABEL_MOOD_WEIGHT), mood.name()));
                number.setMin(1);
                number.setMax(Timetable.HEAVIEST);
                number.setStepButtonsVisible(true);
                number.setValue(weight != null && weight > 0 ? weight : Math.max(1, mood.weight()));
                Span chance = new Span();
                chance.addClassName(CssStyles.HINT_TEXT);
                tick.addValueChangeListener(e -> picked(e.isFromClient()));
                number.addValueChangeListener(e -> picked(e.isFromClient()));
                ticks.put(mood.key(), tick);
                weights.put(mood.key(), number);
                chances.put(mood.key(), chance);
                table.add(tick, number, chance);
            }
            error.addClassNames(CssStyles.HINT_TEXT, SpicyCssStyles.SCHEDULE_ERROR);
            add(own, help, table, error);
            show();
        }

        private void picked(boolean fromClient) {
            show();
            if (fromClient) {
                ScheduleField.this.changed();
            }
        }

        private Map<String, Integer> picked() {
            Map<String, Integer> picked = new LinkedHashMap<>();
            ticks.forEach((key, tick) -> {
                Integer weight = weights.get(key).getValue();
                if (tick.getValue() && weight != null && weight > 0) {
                    picked.put(key, Math.min(weight, Timetable.HEAVIEST));
                }
            });
            return picked;
        }

        private void show() {
            Map<String, Integer> picked = picked();
            int all = picked.values().stream().mapToInt(Integer::intValue).sum();
            weights.forEach((key, number) -> number.setEnabled(ticks.get(key).getValue()));
            chances.forEach((key, chance) -> chance.setText(picked.containsKey(key) ? Math.round(100f * picked.get(key) / all) + " %" : ""));
            help.setVisible(own.getValue());
            table.setVisible(own.getValue());
            error.setVisible(own.getValue() && picked.isEmpty());
        }

        /** Null for the moods of any time; {@code before} while no mood is ticked. */
        private Map<String, Integer> take(Map<String, Integer> before) {
            if (!own.getValue()) {
                return null;
            }
            Map<String, Integer> picked = picked();
            return picked.isEmpty() ? before : picked;
        }
    }

    /** An entry on the page. {@code stored} is how it was last, null for a new one that is not complete. */
    private final class Row extends Div {
        private ScheduleEntry stored;
        private final CheckboxGroup<DayOfWeek> days = new CheckboxGroup<>(loc.getValue(S_L.LABEL_SCHEDULE_DAYS));
        private final TimePicker from = time(S_L.LABEL_SCHEDULE_FROM, "09:00");
        private final TimePicker until = time(S_L.LABEL_SCHEDULE_UNTIL, "17:00");
        private final TextField what = text(S_L.LABEL_SCHEDULE_WHAT, S_L.PLACEHOLDER_SCHEDULE_WHAT);
        private final TextField where = text(S_L.LABEL_SCHEDULE_WHERE, S_L.PLACEHOLDER_SCHEDULE_WHERE);

        /** When it is by the clock of the server, for a persona with another. */
        private final Span server = hint("");
        private final Moods moods;

        Row(ScheduleEntry entry) {
            stored = entry;
            moods = new Moods(entry == null ? null : entry.getMoods());
            days.setItems(DayOfWeek.values());
            days.setItemLabelGenerator(day -> day.getDisplayName(TextStyle.SHORT, getLocale() == null ? Locale.ENGLISH : getLocale()));
            if (entry != null) {
                times(entry);
                what.setValue(entry.getWhat());
                where.setValue(StringUtils.defaultString(entry.getWhere()));
            }
            Button remove = new Button(Solid.TRASH.create(), e -> {
                rows.remove(this);
                list.remove(this);
                ScheduleField.this.changed();
            });
            remove.setThemeName("error tertiary");
            remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
            remove.setAriaLabel(loc.getValue(L.LABEL_REMOVE));
            add(days, from, until, what, where, remove, server, moods);
            server.addClassName(SpicyCssStyles.SCHEDULE_SERVER);
            showServer();
            addClassNames(SpicyCssStyles.ACTION_ROW, SpicyCssStyles.SCHEDULE_ENTRY);
            days.addValueChangeListener(e -> changed(e.isFromClient()));
            from.addValueChangeListener(e -> changed(e.isFromClient()));
            until.addValueChangeListener(e -> changed(e.isFromClient()));
            what.addValueChangeListener(e -> changed(e.isFromClient()));
            where.addValueChangeListener(e -> changed(e.isFromClient()));
        }

        private void times(ScheduleEntry entry) {
            days.setValue(entry.getDays().stream().map(DayOfWeek::valueOf).collect(Collectors.toSet()));
            from.setValue(LocalTime.parse(entry.getFrom()));
            until.setValue(LocalTime.parse(entry.getUntil()));
        }

        /** The same moments by another clock. One that is not complete keeps what stands there. */
        private void move(ZoneId before, ZoneId after) {
            if (right()) {
                ScheduleEntry moved = in(before, after, entry());
                times(moved);
                stored = stored == null ? null : moved;
            }
            showServer();
        }

        private boolean right() {
            return !days.isEmpty() && !what.isEmpty() && !from.isEmpty() && !until.isEmpty() && !from.getValue().equals(until.getValue());
        }

        private ScheduleEntry entry() {
            return Timetable.checked(new ScheduleEntry(days.getValue().stream().map(DayOfWeek::name).toList(), from.getValue().toString(), until.getValue().toString(),
                    what.getValue(), where.getValue()).with(moods.take(stored == null ? null : stored.getMoods())));
        }

        private void showServer() {
            boolean other = !sameClock() && right();
            server.setVisible(other);
            if (other) {
                ScheduleEntry there = in(shown(), server(), entry());
                DateTimeFormatter time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(getLocale() == null ? Locale.ENGLISH : getLocale());
                server.setText(String.format(loc.getValue(S_L.LABEL_SCHEDULE_SERVER), Timetable.days(there.getDays()), time.format(LocalTime.parse(there.getFrom())),
                        time.format(LocalTime.parse(there.getUntil()))));
            }
        }

        private TimePicker time(S_L label, String value) {
            TimePicker field = new TimePicker(loc.getValue(label), LocalTime.parse(value));
            field.setStep(Duration.ofMinutes(30));
            return field;
        }

        private TextField text(S_L label, S_L placeholder) {
            TextField field = new TextField(loc.getValue(label));
            field.setPlaceholder(loc.getValue(placeholder));
            field.setMaxLength(Timetable.LONGEST);
            return field;
        }

        private void changed(boolean fromClient) {
            if (fromClient) {
                ScheduleField.this.changed();
            }
        }

        /** Takes what is on the page when it is complete. A new entry that nobody has finished yet is not marked. */
        private void take() {
            boolean right = right();
            if (right) {
                stored = entry();
            }
            showServer();
            days.setErrorMessage(loc.getValue(S_L.ERROR_SCHEDULE_ENTRY));
            days.setInvalid(!right && (stored != null || !days.isEmpty() && !what.isEmpty()));
        }
    }

    /**
     * @param onChange whether she lives by it, and the entries that are complete
     * @param onZone   the id of the chosen zone, null for none
     */
    public ScheduleField(PersonaCard card, BiConsumer<Boolean, List<ScheduleEntry>> onChange, Consumer<String> onZone) {
        this.onChange = onChange;
        known = moods();
        addClassName(SpicyCssStyles.ACTIONS);
        Span help = hint(loc.getValue(S_L.HELP_SCHEDULE));
        on = new Checkbox(loc.getValue(S_L.LABEL_SCHEDULE_ON), card.isScheduled());
        on.addValueChangeListener(e -> {
            week.setVisible(e.getValue());
            if (e.getValue() && rows.isEmpty()) {
                addRow(null);
            }
            if (e.isFromClient()) {
                changed();
            }
        });
        week.addClassName(SpicyCssStyles.ACTIONS);
        list.addClassName(SpicyCssStyles.ACTIONS);
        week.add(clock, list,
                new Button(loc.getValue(S_L.LABEL_ADD_SCHEDULE_ENTRY), Solid.PLUS.create(), e -> addRow(null).what.focus()));
        week.setVisible(card.isScheduled());
        zone = new ComboBox<>(loc.getValue(S_L.LABEL_TIME_ZONE));
        Set<String> zones = new TreeSet<>(ZoneId.getAvailableZoneIds().stream().filter(id -> id.contains("/") && !id.startsWith("Etc/") && !id.startsWith("SystemV/")).toList());
        zones.add("UTC");
        if (card.getTimeZone() != null) {
            zones.add(card.getTimeZone());
        }
        zone.setItems(zones);
        zone.setClearButtonVisible(true);
        zone.setValue(card.getTimeZone());
        Schedules.written(card).forEach(this::addRow);
        showClock();
        zone.setHelperText(loc.getValue(S_L.HELP_TIME_ZONE));
        zone.setWidth("min(24rem, 100%)");
        zone.addValueChangeListener(e -> {
            ZoneId before = zone(e.getOldValue());
            rows.forEach(row -> row.move(before, shown()));
            showClock();
            if (e.isFromClient()) {
                onZone.accept(e.getValue());
            }
        });
        add(new H4(loc.getValue(S_L.LABEL_SCHEDULE)), help, on, week, zone);
    }

    private static ZoneId server() {
        return AppClock.INSTANCE.getZone();
    }

    private static ZoneId zone(String id) {
        return StringUtils.isBlank(id) ? server() : ZoneId.of(id);
    }

    /** The zone of the times on the page. */
    private ZoneId shown() {
        return zone(zone.getValue());
    }

    private boolean sameClock() {
        Instant now = AppClock.now().toInstant();
        return shown().getRules().getOffset(now).equals(server().getRules().getOffset(now));
    }

    private static ScheduleEntry in(ZoneId from, ZoneId to, ScheduleEntry entry) {
        return new Timetable(List.of(entry), from).in(to, AppClock.now().toInstant()).getFirst();
    }

    private static String now(ZoneId zone) {
        return AppClock.now().toInstant().atZone(zone).format(DateTimeFormatter.ofPattern("EEE HH:mm", Locale.ENGLISH));
    }

    private void showClock() {
        clock.setText(zone.isEmpty() ? String.format(loc.getValue(S_L.HELP_SCHEDULE_CLOCK), now(server()), server().getId())
                : String.format(loc.getValue(S_L.HELP_SCHEDULE_ZONE), shown().getId(), now(shown()), now(server()), server().getId()));
    }

    private List<Mood> moods() {
        try {
            return personaService.moods();
        } catch (Exception e) {
            throw new IllegalStateException("The moods could not be read", e);
        }
    }

    private static Span hint(String text) {
        Span hint = new Span(text);
        hint.addClassName(CssStyles.HINT_TEXT);
        return hint;
    }

    private Row addRow(ScheduleEntry entry) {
        Row row = new Row(entry);
        rows.add(row);
        list.add(row);
        return row;
    }

    private void changed() {
        rows.forEach(Row::take);
        onChange.accept(on.getValue(), rows.stream().map(row -> row.stored).filter(Objects::nonNull).toList());
    }

    /** The field of the zone, for tests. */
    public ComboBox<String> getZone() {
        return zone;
    }

    /** What stands below the times of an entry, null for nothing; for tests. */
    public String serverForTest(int index) {
        Span server = rows.get(index).server;
        return server.isVisible() ? server.getText() : null;
    }

    /** Gives an entry moods as the user does, for tests; none for those of any time. */
    public void moodsForTest(int index, Map<String, Integer> moods) {
        Moods of = rows.get(index).moods;
        of.own.setValue(!moods.isEmpty());
        of.ticks.forEach((key, tick) -> tick.setValue(moods.containsKey(key)));
        of.weights.forEach((key, number) -> number.setValue(moods.getOrDefault(key, 1)));
        changed();
    }

    /** Adds one as the user does, for tests. */
    public void addForTest(Set<DayOfWeek> days, String from, String until, String what, String where) {
        on.setValue(true);
        Row row = addRow(null);
        row.days.setValue(days);
        row.from.setValue(LocalTime.parse(from));
        row.until.setValue(LocalTime.parse(until));
        row.what.setValue(what);
        row.where.setValue(where);
        changed();
    }
}
