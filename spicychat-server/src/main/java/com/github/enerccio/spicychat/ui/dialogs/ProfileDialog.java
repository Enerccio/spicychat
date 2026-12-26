package com.github.enerccio.spicychat.ui.dialogs;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogFocus;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.ResizableTextArea;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.ProfilePhoto;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.Ages;
import com.github.enerccio.spicychat.domain.service.PictureService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.widgets.PhotosField;
import com.github.enerccio.spicychat.ui.widgets.PictureField;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import java.util.List;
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
    private TextField handleField;
    private TextField nameField;
    private IntegerField ageField;
    private PhotosField photosField;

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
        handleField = new TextField(loc.getValue(S_L.LABEL_HANDLE));
        handleField.setValue(StringUtils.defaultString(profile.getHandle()));
        handleField.setRequiredIndicatorVisible(true);
        handleField.setHelperText(loc.getValue(S_L.HELP_HANDLE));
        nameField = new TextField(loc.getValue(L.LABEL_NAME));
        nameField.setValue(StringUtils.defaultString(profile.getGivenName()));
        nameField.setPlaceholder(handleField.getValue());
        handleField.addValueChangeListener(e -> nameField.setPlaceholder(e.getValue()));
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
        photosField = new PhotosField(profile.getPhotos());
        HorizontalLayout row = new HorizontalLayout(handleField, nameField, ageField, pronouns);
        row.setPadding(false);
        row.setWrap(true);
        VerticalLayout content = new VerticalLayout(row, new PictureField(picture, profile.getHandle(), null, uuid -> picture = uuid), description, photosField);
        content.setPadding(false);
        add(content);
        Button saveButton = new Button(loc.getValue(L.LABEL_SAVE), e -> save(pronouns.getValue(), description.getValue()));
        saveButton.setThemeName("primary");
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), saveButton);
        DialogFocus.onOpen(this, handleField);
        DialogShortcuts.submitWith(saveButton, handleField, nameField, ageField, pronouns);
    }

    private void save(String pronouns, String description) {
        if (StringUtils.isBlank(handleField.getValue())) {
            handleField.setErrorMessage(loc.getValue(S_L.ERROR_HANDLE_MISSING));
            handleField.setInvalid(true);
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
                List<String> photosBefore = stored.getPhotos().stream().map(ProfilePhoto::getPicture).toList();
                List<ProfilePhoto> photos = photosField.getPhotos();
                stored.setHandle(handleField.getValue());
                stored.setName(StringUtils.trimToNull(nameField.getValue()));
                stored.setAge(ageField.getValue());
                stored.setPronouns(StringUtils.trimToNull(pronouns));
                stored.setDescription(StringUtils.trimToNull(description));
                stored.setPicture(picture);
                stored.setPhotos(photos);
                UserProfile saved = userProfileService.save(stored);
                pictureService.link(saved, before, picture);
                pictureService.link(saved, photosBefore, photos.stream().map(ProfilePhoto::getPicture).toList());
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        close();
        onSave.run();
    }

    public PhotosField getPhotosField() {
        return photosField;
    }

    public void saveForTest() {
        save(profile.getPronouns(), profile.getDescription());
    }
}
