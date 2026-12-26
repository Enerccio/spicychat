package com.github.enerccio.spicychat.ui.settings;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.ui.tabs.SettingsTabContributor;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.github.enerccio.spicychat.ui.dialogs.ProfileDialog;
import com.github.enerccio.spicychat.ui.widgets.Picture;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** User Settings → Profiles: who the user is in the chats, one of them the one a new chat starts with. */
@Configurable
public class ProfilesPanel implements SettingsTabContributor.Panel {

    @Autowired
    private Localization loc;
    @Autowired
    private UserProfileService userProfileService;

    private final Div tiles = new Div();

    @Override
    public Component create() {
        Span hint = new Span(loc.getValue(S_L.HELP_PROFILES));
        hint.addClassName(CssStyles.HINT_TEXT);
        Button add = new Button(loc.getValue(S_L.LABEL_NEW_PROFILE), Solid.PLUS.create(), e -> open(new UserProfile()));
        add.setThemeName("primary");
        tiles.addClassName(SpicyCssStyles.TILES);
        VerticalLayout layout = new VerticalLayout(hint, add, tiles);
        layout.setWidthFull();
        return layout;
    }

    @Override
    public void refresh() throws Exception {
        tiles.removeAll();
        List<UserProfile> profiles = userProfileService.findProfiles();
        for (UserProfile profile : profiles) {
            Div picture = new Div(new Picture(profile.getPicture(), profile.getHandle()));
            picture.addClassName(SpicyCssStyles.TILE_PICTURE);
            Span name = new Span(profile.getHandle());
            name.addClassName(SpicyCssStyles.TILE_NAME);
            Span about = new Span(StringUtils.abbreviate(StringUtils.normalizeSpace(StringUtils.defaultString(profile.getDescription())), 160));
            about.addClassName(SpicyCssStyles.TILE_BIO);
            Div body = new Div(name, about);
            if (!profile.getName().equals(profile.getHandle())) {
                body.addComponentAtIndex(1, new Span(String.format(loc.getValue(S_L.LABEL_PROFILE_NAME), profile.getName())));
            }
            body.addClassName(SpicyCssStyles.TILE_BODY);
            Button prefer = new Button(loc.getValue(profile.isPreferred() ? S_L.LABEL_PREFERRED_PROFILE : S_L.LABEL_PREFER_PROFILE), e -> run(() -> userProfileService.prefer(profile)));
            prefer.setThemeName("tertiary small");
            prefer.setEnabled(!profile.isPreferred());
            Button edit = icon(Solid.PEN.create(), L.LABEL_EDIT, () -> open(profile));
            Button delete = icon(Solid.TRASH.create(), L.LABEL_DELETE, () -> ConfirmDialog.show(loc.getValue(S_L.MSG_CONFIRM_DELETE_PROFILE), () -> run(() -> userProfileService.deleteProfile(profile))));
            delete.setEnabled(profiles.size() > 1);
            Div actions = new Div(prefer, edit, delete);
            actions.addClassName(SpicyCssStyles.TILE_ACTIONS);
            Div tile = new Div(picture, body, actions);
            tile.addClassNames(SpicyCssStyles.TILE, SpicyCssStyles.TILE_PERSONA);
            tiles.add(tile);
        }
    }

    private Button icon(Component icon, L label, Runnable action) {
        Button button = new Button(icon, e -> action.run());
        button.setThemeName("tertiary small");
        button.setTooltipText(loc.getValue(label));
        button.setAriaLabel(loc.getValue(label));
        return button;
    }

    private void open(UserProfile profile) {
        ProfileDialog dialog = new ProfileDialog(profile, () -> run(() -> {
        }));
        dialog.create();
        dialog.open();
    }

    private interface Action {
        void run() throws Exception;
    }

    private void run(Action action) {
        try {
            action.run();
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }
}
