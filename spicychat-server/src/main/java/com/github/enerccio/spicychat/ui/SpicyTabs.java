package com.github.enerccio.spicychat.ui;

import com.github.enerccio.joi.domain.model.impl.settings.JoiUserSetting;
import com.github.enerccio.spicychat.ui.settings.AbilitiesPanel;
import com.github.enerccio.spicychat.ui.settings.PushFields;
import com.vaadin.flow.component.AbstractField;
import com.github.enerccio.joi.ui.tabs.JoiDialogContributor;
import com.github.enerccio.joi.ui.tabs.SettingsFieldsContributor;
import com.github.enerccio.joi.ui.tabs.SettingsTabContributor;
import com.github.enerccio.joi.ui.tabs.TabPlace;
import com.github.enerccio.joi.ui.tabs.WorkspaceContributor;
import com.github.enerccio.joi.ui.workspace.PartIcon;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.dialogs.PersonaCardPart;
import com.github.enerccio.spicychat.ui.settings.ChatMediaPanel;
import com.github.enerccio.spicychat.ui.settings.NotificationsPanel;
import com.github.enerccio.spicychat.ui.settings.ProfilesPanel;
import com.github.enerccio.spicychat.ui.settings.WizardTemplatesPanel;
import com.github.enerccio.spicychat.ui.workspace.PersonasPart;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;

/** The application's own tabs: the personas in the workspace, the card in the dialog of a persona, the profiles and the wizard's templates in User Settings. */
public class SpicyTabs implements WorkspaceContributor, JoiDialogContributor, SettingsTabContributor, SettingsFieldsContributor {

    @Autowired
    private Localization loc;

    /** Before every tab of the core. */
    @Override
    public int order() {
        return 50;
    }

    @Override
    public List<WorkspaceContributor.Tab> tabs() {
        return List.of(new WorkspaceContributor.Tab(PersonasPart.KEY, PartIcon.JOI, loc.getValue(S_L.LABEL_CHATS), new PersonasPart()));
    }

    @Override
    public List<JoiDialogContributor.Tab> dialogTabs() {
        return List.of(new JoiDialogContributor.Tab(50, dialog -> new PersonaCardPart()));
    }

    @Override
    public AppFields appFields() {
        return new PushFields();
    }

    /** None. */
    @Override
    public UserFields userFields() {
        return new UserFields() {
            @Override
            public List<AbstractField<?, ?>> create() {
                return List.of();
            }

            @Override
            public void load(JoiUserSetting setting) {
            }

            @Override
            public void store(JoiUserSetting setting) {
            }
        };
    }

    @Override
    public List<SettingsTabContributor.Tab> settingsTabs() {
        return List.of(new SettingsTabContributor.Tab(TabPlace.USER_SETTINGS, 50, S_L.LABEL_PROFILES, ProfilesPanel::new),
                new SettingsTabContributor.Tab(TabPlace.USER_SETTINGS, 150, S_L.LABEL_NOTIFICATIONS, NotificationsPanel::new),
                new SettingsTabContributor.Tab(TabPlace.USER_SETTINGS, 250, S_L.LABEL_WIZARD_TEMPLATES, WizardTemplatesPanel::new),
                new SettingsTabContributor.Tab(TabPlace.USER_SETTINGS, 260, S_L.LABEL_MEDIA, ChatMediaPanel::new),
                new SettingsTabContributor.Tab(TabPlace.USER_SETTINGS, 270, S_L.LABEL_ABILITIES, AbilitiesPanel::new));
    }
}
