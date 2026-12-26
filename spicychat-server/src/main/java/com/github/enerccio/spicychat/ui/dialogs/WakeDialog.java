package com.github.enerccio.spicychat.ui.dialogs;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogFocus;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.chat.WakeSettings;
import com.github.enerccio.spicychat.chat.Wakes;
import com.github.enerccio.spicychat.domain.model.GroupChat;
import com.github.enerccio.spicychat.domain.model.WakesUp;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.page.ExtendedClientDetails;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.NumberField;
import com.vaadin.flow.component.timepicker.TimePicker;
import java.time.Duration;
import java.time.LocalTime;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** Whether and when the personas of a chat write on their own. */
@Configurable
public class WakeDialog extends Dialog {

    @Autowired
    private Localization loc;
    @Autowired
    private Wakes wakes;

    private final WakesUp chat;
    private final Runnable onSave;
    private WakeSettings before;
    private Checkbox on;
    private NumberField shortest;
    private NumberField longest;
    private TimePicker quietFrom;
    private TimePicker quietTo;
    private IntegerField most;

    public WakeDialog(WakesUp chat, Runnable onSave) {
        this.chat = chat;
        this.onSave = onSave;
    }

    public void create() throws Exception {
        before = wakes.settings(chat);
        setHeaderTitle(loc.getValue(S_L.LABEL_WAKES));
        setWidth("min(32em, 95vw)");
        on = new Checkbox(loc.getValue(chat instanceof GroupChat ? S_L.LABEL_WAKES_ON_GROUP : S_L.LABEL_WAKES_ON), before.on());
        shortest = hours(S_L.LABEL_WAKE_SHORTEST, before.shortest());
        longest = hours(S_L.LABEL_WAKE_LONGEST, before.longest());
        longest.setHelperText(loc.getValue(S_L.HELP_WAKE_WAIT));
        quietFrom = time(S_L.LABEL_QUIET_FROM, before.quietFrom());
        quietTo = time(S_L.LABEL_QUIET_TO, before.quietTo());
        quietTo.setHelperText(loc.getValue(S_L.HELP_QUIET));
        most = new IntegerField(loc.getValue(S_L.LABEL_WAKE_MOST));
        most.setHelperText(loc.getValue(S_L.HELP_WAKE_MOST));
        most.setMin(1);
        most.setMax(WakeSettings.MOST_WAKES);
        most.setStepButtonsVisible(true);
        most.setValue(before.most());
        Div wait = new Div(shortest, longest);
        Div quiet = new Div(quietFrom, quietTo);
        wait.addClassName(SpicyCssStyles.FIELD_ROW);
        quiet.addClassName(SpicyCssStyles.FIELD_ROW);
        VerticalLayout fields = new VerticalLayout(wait, quiet, most);
        fields.setPadding(false);
        fields.setEnabled(before.on());
        on.addValueChangeListener(e -> fields.setEnabled(e.getValue()));
        VerticalLayout content = new VerticalLayout(on, fields);
        content.setPadding(false);
        add(content);
        Button save = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        save.setThemeName("primary");
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), save);
        DialogFocus.onOpen(this, on);
        DialogShortcuts.submitWith(save, on, shortest, longest, most);
    }

    private NumberField hours(S_L label, int minutes) {
        NumberField field = new NumberField(loc.getValue(label));
        field.setMin(WakeSettings.LEAST_MINUTES / 60.0);
        field.setMax(WakeSettings.MOST_MINUTES / 60.0);
        field.setValue(Math.round(minutes / 6.0) / 10.0);
        return field;
    }

    private TimePicker time(S_L label, int minutes) {
        TimePicker field = new TimePicker(loc.getValue(label), LocalTime.of(minutes / 60, minutes % 60));
        field.setStep(Duration.ofMinutes(30));
        return field;
    }

    private static int minutes(LocalTime time) {
        return time.getHour() * 60 + time.getMinute();
    }

    private void save() {
        WakeSettings settings;
        if (!on.getValue()) {
            settings = new WakeSettings(false, before.shortest(), before.longest(), before.quietFrom(), before.quietTo(), before.most(), before.zone());
        } else {
            if (shortest.getValue() == null || longest.getValue() == null || quietFrom.getValue() == null || quietTo.getValue() == null || most.getValue() == null) {
                Notification.warning(loc.getValue(S_L.ERROR_WAKES_EMPTY));
                return;
            }
            settings = new WakeSettings(true, (int) Math.round(shortest.getValue() * 60), (int) Math.round(longest.getValue() * 60), minutes(quietFrom.getValue()), minutes(quietTo.getValue()),
                    most.getValue(), zone());
        }
        try {
            wakes.save(chat, settings);
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
            return;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        close();
        onSave.run();
    }

    /** The quiet hours are those of the user, wherever the server stands. */
    private String zone() {
        UI ui = UI.getCurrent();
        ExtendedClientDetails details = ui == null ? null : ui.getPage().getExtendedClientDetails();
        String zone = details == null ? null : details.getTimeZoneId();
        return StringUtils.defaultIfBlank(zone, before.zone());
    }

    /** For tests: the switch, the waits in hours, and what Save does. */
    public void saveForTest(boolean on, double shortest, double longest) {
        this.on.setValue(on);
        this.shortest.setValue(shortest);
        this.longest.setValue(longest);
        save();
    }
}
