package com.github.enerccio.spicychat.ui.widgets;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.domain.chat.ChatImages;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.ProfilePhoto;
import com.github.enerccio.spicychat.domain.service.PictureService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.github.enerccio.spicychat.ui.SpicyJavascriptLibrary;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.UploadHandler;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** The photos of a profile, each with what the user says is on it. An upload has no owner until the profile is saved. */
@Configurable(preConstruction = true)
public class PhotosField extends Div {

    /** How many photos a profile has at most: the list of them is read by the model. */
    public static final int MOST = 30;
    private static final int DESCRIPTION = 500;

    @Autowired
    private Localization loc;
    @Autowired
    private PictureService pictureService;

    private record Row(String picture, TextArea description) {
    }

    private final List<Row> rows = new ArrayList<>();
    private final Div list = new Div();
    private final Upload upload;

    public PhotosField(List<ProfilePhoto> photos) {
        addClassName(SpicyCssStyles.PHOTOS);
        UploadHandler handler = UploadHandler.toFile((metadata, file) -> uploaded(UI.getCurrent(), file), metadata -> {
            try {
                return pictureService.newUploadFile();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        upload = new Upload(handler);
        upload.addClassName(SpicyCssStyles.UPLOAD_BUTTON);
        upload.setAcceptedFileTypes("image/*");
        upload.setMaxFileSize((int) ChatImages.MAX_BYTES);
        upload.setMaxFiles(MOST);
        upload.setDropAllowed(false);
        upload.setUploadButton(new Button(loc.getValue(S_L.LABEL_ADD_PHOTOS), Solid.IMAGES.create()));
        upload.addAllFinishedListener(e -> upload.clearFileList());
        upload.addFileRejectedListener(e -> Notification.warning(String.format(loc.getValue(S_L.MSG_PICTURE_FAILED), e.getErrorMessage())));
        Span help = new Span(loc.getValue(S_L.HELP_PROFILE_PHOTOS));
        help.addClassName(CssStyles.HINT_TEXT);
        list.addClassName(SpicyCssStyles.PHOTOS_LIST);
        add(new NativeLabel(loc.getValue(S_L.LABEL_PROFILE_PHOTOS)), help, list, upload);
        photos.forEach(this::add);
        addClassName(SpicyCssStyles.PASTES_PICTURES);
        getElement().setAttribute("tabindex", "0");
        addAttachListener(e -> SpicyJavascriptLibrary.pastePictures(this, upload));
    }

    private void add(ProfilePhoto photo) {
        TextArea description = new TextArea(loc.getValue(L.LABEL_DESCRIPTION));
        description.setPlaceholder(loc.getValue(S_L.HELP_PHOTO_DESCRIPTION));
        description.setMaxLength(DESCRIPTION);
        description.setValue(StringUtils.defaultString(photo.getDescription()));
        Row row = new Row(photo.getPicture(), description);
        Div picture = new Div(new Picture(photo.getPicture(), ""));
        picture.addClassName(SpicyCssStyles.PHOTOS_PICTURE);
        Div line = new Div(picture, description);
        line.addClassName(SpicyCssStyles.PHOTOS_ROW);
        Button remove = new Button(Solid.TRASH.create(), e -> {
            rows.remove(row);
            list.remove(line);
            upload.setVisible(rows.size() < MOST);
        });
        remove.setThemeName("error tertiary");
        remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
        remove.setAriaLabel(loc.getValue(L.LABEL_REMOVE));
        line.add(remove);
        rows.add(row);
        list.add(line);
        upload.setVisible(rows.size() < MOST);
    }

    private void uploaded(UI ui, File file) {
        try {
            String uuid = pictureService.store(file);
            ui.access(() -> {
                if (rows.size() < MOST) {
                    add(new ProfilePhoto(uuid, null));
                }
            });
        } catch (ChatImages.BadImageException e) {
            ui.access(() -> Notification.warning(String.format(loc.getValue(S_L.MSG_PICTURE_FAILED), e.getMessage())));
        } catch (Exception e) {
            ui.access(() -> UIUtils.internalServerError(loc, e));
        }
    }

    /** The photos as they are in the field now. */
    public List<ProfilePhoto> getPhotos() {
        return rows.stream().map(row -> new ProfilePhoto(row.picture(), StringUtils.trimToNull(row.description().getValue()))).toList();
    }

    /** As an upload that was stored, for tests. */
    public void addForTest(String picture, String description) {
        add(new ProfilePhoto(picture, description));
    }
}
