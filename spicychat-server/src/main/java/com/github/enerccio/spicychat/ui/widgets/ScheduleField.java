package com.github.enerccio.spicychat.ui.widgets;

import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.llm.commons.utils.AppClock;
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
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.timepicker.TimePicker;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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

    private final Checkbox on;
    private final Div week = new Div();
    private final Div list = new Div();
    private final List<Row> rows = new ArrayList<>();
    private final ComboBox<String> zone;
    private final BiConsumer<Boolean, List<ScheduleEntry>> onChange;

    /** An entry on the page. {@code stored} is how it was last, null for a new one that is not complete. */
    private final class Row extends Div {
        private ScheduleEntry stored;
        private final CheckboxGroup<DayOfWeek> days = new CheckboxGroup<>(loc.getValue(S_L.LABEL_SCHEDULE_DAYS));
        private final TimePicker from = time(S_L.LABEL_SCHEDULE_FROM, "09:00");
        private final TimePicker until = time(S_L.LABEL_SCHEDULE_UNTIL, "17:00");
        private final TextField what = text(S_L.LABEL_SCHEDULE_WHAT, S_L.PLACEHOLDER_SCHEDULE_WHAT);
        private final TextField where = text(S_L.LABEL_SCHEDULE_WHERE, S_L.PLACEHOLDER_SCHEDULE_WHERE);

        Row(ScheduleEntry entry) {
            stored = entry;
            days.setItems(DayOfWeek.values());
            days.setItemLabelGenerator(day -> day.getDisplayName(TextStyle.SHORT, getLocale() == null ? Locale.ENGLISH : getLocale()));
            if (entry != null) {
                days.setValue(entry.getDays().stream().map(DayOfWeek::valueOf).collect(Collectors.toSet()));
                from.setValue(LocalTime.parse(entry.getFrom()));
                until.setValue(LocalTime.parse(entry.getUntil()));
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
            add(days, from, until, what, where, remove);
            addClassNames(SpicyCssStyles.ACTION_ROW, SpicyCssStyles.SCHEDULE_ENTRY);
            days.addValueChangeListener(e -> changed(e.isFromClient()));
            from.addValueChangeListener(e -> changed(e.isFromClient()));
            until.addValueChangeListener(e -> changed(e.isFromClient()));
            what.addValueChangeListener(e -> changed(e.isFromClient()));
            where.addValueChangeListener(e -> changed(e.isFromClient()));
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
            boolean right = !days.isEmpty() && !what.isEmpty() && !from.isEmpty() && !until.isEmpty() && !from.getValue().equals(until.getValue());
            if (right) {
                stored = Timetable.checked(new ScheduleEntry(days.getValue().stream().map(DayOfWeek::name).toList(), from.getValue().toString(), until.getValue().toString(),
                        what.getValue(), where.getValue()));
            }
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
        ZoneId server = AppClock.INSTANCE.getZone();
        String now = AppClock.now().toInstant().atZone(server).format(DateTimeFormatter.ofPattern("EEE HH:mm", Locale.ENGLISH));
        week.addClassName(SpicyCssStyles.ACTIONS);
        list.addClassName(SpicyCssStyles.ACTIONS);
        week.add(hint(String.format(loc.getValue(S_L.HELP_SCHEDULE_CLOCK), now, server.getId())), list,
                new Button(loc.getValue(S_L.LABEL_ADD_SCHEDULE_ENTRY), Solid.PLUS.create(), e -> addRow(null).what.focus()));
        week.setVisible(card.isScheduled());
        card.getSchedule().forEach(this::addRow);
        zone = new ComboBox<>(loc.getValue(S_L.LABEL_TIME_ZONE));
        Set<String> zones = new TreeSet<>(ZoneId.getAvailableZoneIds().stream().filter(id -> id.contains("/") && !id.startsWith("Etc/") && !id.startsWith("SystemV/")).toList());
        zones.add("UTC");
        if (card.getTimeZone() != null) {
            zones.add(card.getTimeZone());
        }
        zone.setItems(zones);
        zone.setClearButtonVisible(true);
        zone.setValue(card.getTimeZone());
        zone.setHelperText(loc.getValue(S_L.HELP_TIME_ZONE));
        zone.setWidth("min(24rem, 100%)");
        zone.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                onZone.accept(e.getValue());
            }
        });
        add(new H4(loc.getValue(S_L.LABEL_SCHEDULE)), help, on, week, zone);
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
