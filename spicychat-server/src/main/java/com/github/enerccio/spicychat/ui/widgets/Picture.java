package com.github.enerccio.spicychat.ui.widgets;

import com.github.enerccio.spicychat.domain.service.PictureService;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.server.StreamResource;
import java.io.File;
import java.io.InputStream;
import java.util.Objects;
import java.nio.file.Files;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** The picture of a persona, a group or a profile; the first letters of the name when it has none. */
@Configurable(preConstruction = true)
public class Picture extends Div {

    @Autowired
    private PictureService pictureService;

    private final String name;
    private String uuid;

    /** @param uuid null for none */
    public Picture(String uuid, String name) {
        this.name = name;
        addClassName(SpicyCssStyles.PICTURE);
        show(uuid);
    }

    /** Shows the other picture in each {@link Picture} in the component that has the one before, and is of the one with the name. */
    public static void replace(Component in, String name, String before, String now) {
        replace(in.getElement(), name, before, now);
    }

    /** By the elements: a widget may not tell of all components in it. */
    private static void replace(Element in, String name, String before, String now) {
        if (in.getComponent().orElse(null) instanceof Picture picture) {
            if (Objects.equals(picture.uuid, before) && Objects.equals(picture.name, name)) {
                picture.show(now);
            }
            return;
        }
        in.getChildren().toList().forEach(child -> replace(child, name, before, now));
    }

    private void show(String uuid) {
        this.uuid = uuid;
        removeAll();
        File file = null;
        try {
            file = pictureService.file(uuid);
        } catch (Exception e) {
            LoggerFactory.getLogger(Picture.class).debug("A picture could not be read", e);
        }
        if (file == null || !file.isFile()) {
            Span letters = new Span(letters(name));
            letters.addClassName(SpicyCssStyles.PICTURE_LETTERS);
            letters.getElement().setAttribute("aria-hidden", "true");
            add(letters);
            return;
        }
        File shown = file;
        StreamResource resource = new StreamResource("picture-" + uuid + ".jpg", () -> {
            try {
                return Files.newInputStream(shown.toPath());
            } catch (java.io.IOException e) {
                return InputStream.nullInputStream();
            }
        });
        resource.setContentType("image/jpeg");
        Image image = new Image(resource, StringUtils.defaultString(name));
        image.getElement().setAttribute("loading", "lazy");
        add(image);
    }

    static String letters(String name) {
        StringBuilder letters = new StringBuilder();
        for (String word : StringUtils.split(StringUtils.defaultString(name))) {
            if (letters.length() < 2 && Character.isLetterOrDigit(word.codePointAt(0))) {
                letters.appendCodePoint(Character.toUpperCase(word.codePointAt(0)));
            }
        }
        return letters.isEmpty() ? "?" : letters.toString();
    }
}
