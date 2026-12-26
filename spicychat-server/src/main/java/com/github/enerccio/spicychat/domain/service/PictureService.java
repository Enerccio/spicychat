package com.github.enerccio.spicychat.domain.service;

import com.github.enerccio.joi.domain.chat.ChatImages;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import java.io.File;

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

    /** The picture the 3D model of the persona has of itself, from the front, as a new picture; null when she has no body or the model none. */
    String fromBody(Joi joi) throws Exception;

    /** The JPEG, null when there is none. */
    File file(String uuid) throws Exception;

    /** The entity has the picture now instead of {@code before}, which is deleted; either may be null. */
    void link(ExtendableEntity owner, String before, String now) throws Exception;
}
