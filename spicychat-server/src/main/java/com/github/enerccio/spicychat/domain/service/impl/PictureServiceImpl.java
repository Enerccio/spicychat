package com.github.enerccio.spicychat.domain.service.impl;

import com.github.enerccio.joi.domain.model.impl.Body;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.model.impl.Model;
import com.github.enerccio.joi.domain.service.BodyService;
import com.github.enerccio.joi.domain.service.ChatImageService;
import com.github.enerccio.joi.domain.service.ModelService;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.spicychat.domain.service.PictureService;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

public class PictureServiceImpl implements PictureService {

    /** The shot of a model that shows all of it. */
    private static final String FRONT = "full-front";

    @Autowired
    private ChatImageService chatImageService;
    @Autowired
    private ResourceService resourceService;
    @Autowired
    private BodyService bodyService;
    @Autowired
    private ModelService modelService;

    @Override
    public File newUploadFile() throws Exception {
        return chatImageService.newUploadFile();
    }

    @Override
    public String store(File upload) throws Exception {
        return chatImageService.store(upload).id();
    }

    @Override
    public String fromBody(Joi joi) throws Exception {
        Body body = bodyService.active(joi);
        // the body has only a reference to its model
        Model model = body == null || body.getModel() == null ? null : modelService.find(body.getModel().getId());
        String shot = model == null ? null : model.getSnapshots().get(FRONT);
        // a snapshot is named by the number of its resource, not by the uuid as a picture is
        Resource resource = shot == null ? null : resourceService.find(Long.valueOf(shot));
        File file = resource == null ? null : resourceService.getResourceFile(resource);
        if (file == null || !file.isFile()) {
            return null;
        }
        File copy = newUploadFile();
        Files.copy(file.toPath(), copy.toPath(), StandardCopyOption.REPLACE_EXISTING);
        return store(copy);
    }

    @Override
    public File file(String uuid) throws Exception {
        Resource resource = StringUtils.isBlank(uuid) ? null : resourceService.findForUser(uuid);
        return resource == null ? null : resourceService.getResourceFile(resource);
    }

    @Override
    @CommonTx
    public void link(ExtendableEntity owner, String before, String now) throws Exception {
        if (Objects.equals(before, now)) {
            return;
        }
        Resource resource = StringUtils.isBlank(now) ? null : resourceService.findForUser(now);
        if (resource != null) {
            resourceService.link(resource, owner.getClass(), owner.getId());
        }
        if (StringUtils.isNotBlank(before)) {
            resourceService.softDelete(List.of(before));
        }
    }

    @Override
    @CommonTx
    public void link(ExtendableEntity owner, List<String> before, List<String> now) throws Exception {
        for (String added : now) {
            if (!before.contains(added)) {
                link(owner, null, added);
            }
        }
        for (String removed : before) {
            if (!now.contains(removed)) {
                link(owner, removed, null);
            }
        }
    }
}
