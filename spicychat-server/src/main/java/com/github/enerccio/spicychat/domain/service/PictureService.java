package com.github.enerccio.spicychat.domain.service;

import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.joi.domain.chat.ChatImages;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import java.io.File;
import java.util.List;
import java.util.function.Consumer;

/** The pictures of personas, groups and profiles: images of the user, kept as the ones of the chat are (turned upright, scaled down, a JPEG). */
public interface PictureService {

    /** A new file for an upload being written; {@link #store} takes it. */
    File newUploadFile() throws Exception;

    /**
     * Keeps the image. Until {@link #link} gives it an owner it is an unused upload, which is deleted after an hour.
     *
     * @return its uuid
     * @throws ChatImages.BadImageException when it is no image the server reads, or too large
     */
    String store(File upload) throws Exception;

    /** The JPEG, null when there is none. */
    File file(String uuid) throws Exception;

    /** The entity has the picture now instead of {@code before}, which is deleted; either may be null. */
    void link(ExtendableEntity owner, String before, String now) throws Exception;

    /** The entity has these pictures now: those of {@code before} that are not among them are deleted. */
    void link(ExtendableEntity owner, List<String> before, List<String> now) throws Exception;

    /**
     * Calls the watcher, on the thread that changed it, with the entity that has another picture now, or other pictures. It is saved, and has the new one.
     */
    Registration watch(Consumer<ExtendableEntity> watcher);
}
