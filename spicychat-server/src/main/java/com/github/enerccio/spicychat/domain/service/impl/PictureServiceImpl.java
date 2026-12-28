package com.github.enerccio.spicychat.domain.service.impl;

import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.joi.domain.service.ChatImageService;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.spicychat.domain.service.PictureService;
import java.io.File;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

public class PictureServiceImpl implements PictureService {

    private static final Logger log = LoggerFactory.getLogger(PictureServiceImpl.class);

    @Autowired
    private ChatImageService chatImageService;
    @Autowired
    private ResourceService resourceService;

    private final List<Consumer<ExtendableEntity>> watchers = new CopyOnWriteArrayList<>();

    @Override
    public File newUploadFile() throws Exception {
        return chatImageService.newUploadFile();
    }

    @Override
    public String store(File upload) throws Exception {
        return chatImageService.store(upload).id();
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
        for (Consumer<ExtendableEntity> watcher : watchers) {
            try {
                watcher.accept(owner);
            } catch (Exception e) {
                log.debug("A page could not be told of a picture", e);
            }
        }
    }

    @Override
    public Registration watch(Consumer<ExtendableEntity> watcher) {
        watchers.add(watcher);
        return () -> watchers.remove(watcher);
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
