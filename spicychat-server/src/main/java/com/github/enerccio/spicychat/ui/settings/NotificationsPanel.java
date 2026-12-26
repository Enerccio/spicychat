package com.github.enerccio.spicychat.ui.settings;

import com.github.enerccio.joi.ui.tabs.SettingsTabContributor;
import com.github.enerccio.llm.commons.domain.service.NotificationService;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.notifications.NotificationSettingsEditor;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.Component;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** What the browser tells the user of while they look at something else. Every change is saved at once. */
@Configurable
public class NotificationsPanel implements SettingsTabContributor.Panel {

    @Autowired
    private Localization loc;
    @Autowired
    private NotificationService notificationService;

    private NotificationSettingsEditor editor;
    /** Whether they were on before the change. */
    private boolean before;

    @Override
    public Component create() {
        editor = new NotificationSettingsEditor(loc, notificationService);
        editor.setOnChange(() -> {
            boolean on = editor.getEnabledField().getValue();
            if (on && !before && editor.getCheckedKeys().isEmpty()) {
                // turned on without a choice: all of them, which comes back here
                before = true;
                editor.checkShown();
                return;
            }
            before = on;
            try {
                editor.save();
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
            }
        });
        return editor;
    }

    @Override
    public void refresh() throws Exception {
        editor.reload();
        before = editor.getEnabledField().getValue();
    }

    /** For tests. */
    public NotificationSettingsEditor getEditor() {
        return editor;
    }
}
