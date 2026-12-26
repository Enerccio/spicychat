package com.github.enerccio.spicychat.ui.dialogs;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogFocus;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.ResizableTextArea;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.Ages;
import com.github.enerccio.spicychat.domain.service.PictureService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.widgets.PictureField;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** A profile of the user: who they are to the personas they chat with as it. */
@Configurable
public class ProfileDialog extends Dialog {

    @Autowired
    private Localization loc;
    @Autowired
    private UserProfileService userProfileService;
    @Autowired
    private PictureService pictureService;

    private final UserProfile profile;
    private final Runnable onSave;
    private String picture;
    private TextField nameField;
    private IntegerField ageField;

    /** @param profile one that is not stored yet is a new one */
    public ProfileDialog(UserProfile profile, Runnable onSave) {
        this.profile = profile;
        this.onSave = onSave;
        this.picture = profile.getPicture();
    }

    public void create() {
        setHeaderTitle(loc.getValue(profile.getId() == null ? S_L.LABEL_NEW_PROFILE : S_L.LABEL_PROFILE));
        setWidth("min(36em, 95vw)");
        setCloseOnOutsideClick(false);
        nameField = new TextField(loc.getValue(L.LABEL_NAME));
        nameField.setValue(StringUtils.defaultString(profile.getName()));
        nameField.setRequiredIndicatorVisible(true);
        nameField.setHelperText(loc.getValue(S_L.HELP_PROFILE_NAME));
        ageField = new IntegerField(loc.getValue(S_L.LABEL_AGE));
        ageField.setMin(Ages.LEAST);
        ageField.setValue(profile.getAge());
        ageField.setHelperText(loc.getValue(S_L.HELP_AGE));
        TextField pronouns = new TextField(loc.getValue(S_L.LABEL_PRONOUNS));
        pronouns.setValue(StringUtils.defaultString(profile.getPronouns()));
        TextArea description = new TextArea(loc.getValue(L.LABEL_DESCRIPTION));
        description.setWidthFull();
        description.setValue(StringUtils.defaultString(profile.getDescription()));
        description.setHelperText(loc.getValue(S_L.HELP_PROFILE_DESCRIPTION));
        ResizableTextArea.install(loc, description, "10em");
        HorizontalLayout row = new HorizontalLayout(nameField, ageField, pronouns);
        row.setPadding(false);
        row.setWrap(true);
        VerticalLayout content = new VerticalLayout(row, new PictureField(picture, profile.getName(), null, uuid -> picture = uuid), description);
        content.setPadding(false);
        add(content);
        Button saveButton = new Button(loc.getValue(L.LABEL_SAVE), e -> save(pronouns.getValue(), description.getValue()));
        saveButton.setThemeName("primary");
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), saveButton);
        DialogFocus.onOpen(this, nameField);
        DialogShortcuts.submitWith(saveButton, nameField, ageField, pronouns);
    }

    private void save(String pronouns, String description) {
        if (StringUtils.isBlank(nameField.getValue())) {
            nameField.setErrorMessage(loc.getValue(S_L.ERROR_NAME_MISSING));
            nameField.setInvalid(true);
            return;
        }
        try {
            Ages.check(ageField.getValue());
        } catch (IllegalArgumentException e) {
            ageField.setErrorMessage(loc.getValue(S_L.ERROR_AGE));
            ageField.setInvalid(true);
            return;
        }
        try {
            UserProfile stored = profile.getId() == null ? profile : userProfileService.findForUser(profile.getUuid());
            if (stored != null) {
                String before = stored.getPicture();
                stored.setName(nameField.getValue());
                stored.setAge(ageField.getValue());
                stored.setPronouns(StringUtils.trimToNull(pronouns));
                stored.setDescription(StringUtils.trimToNull(description));
                stored.setPicture(picture);
                pictureService.link(userProfileService.save(stored), before, picture);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        close();
        onSave.run();
    }
}
