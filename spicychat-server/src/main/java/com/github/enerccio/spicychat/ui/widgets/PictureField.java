package com.github.enerccio.spicychat.ui.widgets;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.domain.chat.ChatImages;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.BodyService;
import com.github.enerccio.joi.domain.service.ModelService;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.service.PictureService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.github.enerccio.spicychat.ui.SpicyJavascriptLibrary;
import com.github.enerccio.spicychat.ui.dialogs.ModelPhotoDialog;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.UploadHandler;
import java.io.File;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** Chooses a picture: uploads one, takes one of the 3D model where there is one, or removes it. The owner is told of every change. */
@Configurable(preConstruction = true)
public class PictureField extends Div {

    @Autowired
    private Localization loc;
    @Autowired
    private PictureService pictureService;
    @Autowired
    private BodyService bodyService;
    @Autowired
    private ModelService modelService;

    private final Div shown = new Div();
    private final Consumer<String> onChange;
    private final Button removeButton;
    private String name;
    private String value;

    /**
     * @param joi      the persona whose 3D model may give a picture, null for none
     * @param onChange gets the uuid of the new picture, null when it was removed
     */
    public PictureField(String value, String name, Joi joi, Consumer<String> onChange) {
        this.value = value;
        this.name = name;
        this.onChange = onChange;
        addClassName(SpicyCssStyles.PICTURE_FIELD);
        shown.addClassName(SpicyCssStyles.PICTURE_FIELD_PICTURE);

        UploadHandler handler = UploadHandler.toFile((metadata, file) -> uploaded(UI.getCurrent(), file), metadata -> {
            try {
                return pictureService.newUploadFile();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        Upload upload = new Upload(handler);
        upload.addClassName(SpicyCssStyles.UPLOAD_BUTTON);
        upload.setAcceptedFileTypes("image/*");
        upload.setMaxFileSize((int) ChatImages.MAX_BYTES);
        upload.setDropAllowed(false);
        upload.setUploadButton(new Button(loc.getValue(S_L.LABEL_UPLOAD_PICTURE), Solid.IMAGE.create()));
        upload.addAllFinishedListener(e -> upload.clearFileList());
        upload.addFileRejectedListener(e -> Notification.warning(String.format(loc.getValue(S_L.MSG_PICTURE_FAILED), e.getErrorMessage())));

        VerticalLayout buttons = new VerticalLayout(upload);
        buttons.setPadding(false);
        buttons.setSpacing(false);
        if (joi != null) {
            buttons.add(new Button(loc.getValue(S_L.LABEL_PICTURE_FROM_MODEL), Solid.PERSON.create(), e -> fromBody(joi)));
        }
        removeButton = new Button(loc.getValue(L.LABEL_REMOVE), Solid.XMARK.create(), e -> change(null));
        buttons.add(removeButton);
        Span paste = new Span(loc.getValue(S_L.HELP_PASTE_PICTURE));
        paste.addClassName(CssStyles.HINT_TEXT);
        buttons.add(paste);
        add(shown, buttons);
        addClassName(SpicyCssStyles.PASTES_PICTURES);
        getElement().setAttribute("data-one-picture", true);
        shown.getElement().setAttribute("tabindex", "0");
        shown.getElement().setAttribute("aria-label", loc.getValue(S_L.HELP_PASTE_PICTURE));
        addAttachListener(e -> SpicyJavascriptLibrary.pastePictures(this, upload));
        draw();
    }

    public void setName(String name) {
        this.name = name;
        draw();
    }

    private void draw() {
        shown.removeAll();
        shown.add(new Picture(value, name));
        removeButton.setVisible(value != null);
    }

    private void change(String uuid) {
        value = uuid;
        draw();
        onChange.accept(uuid);
    }

    private void fromBody(Joi joi) {
        try {
            if (ModelPhotoDialog.shows(joi, bodyService, modelService)) {
                new ModelPhotoDialog(joi, this::uploaded).open();
            } else {
                Notification.warning(loc.getValue(S_L.MSG_NO_MODEL_PICTURE));
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void uploaded(UI ui, File file) {
        try {
            String uuid = pictureService.store(file);
            ui.access(() -> change(uuid));
        } catch (ChatImages.BadImageException e) {
            ui.access(() -> Notification.warning(String.format(loc.getValue(S_L.MSG_PICTURE_FAILED), e.getMessage())));
        } catch (Exception e) {
            ui.access(() -> UIUtils.internalServerError(loc, e));
        }
    }
}
