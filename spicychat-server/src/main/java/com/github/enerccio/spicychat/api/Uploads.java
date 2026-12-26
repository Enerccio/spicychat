package com.github.enerccio.spicychat.api;

import com.github.enerccio.joi.domain.service.ChatImageService;
import com.github.enerccio.spicychat.domain.service.GroupChatService.SentFile;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLConnection;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

/** The files a phone sent that wait for the message they go with, on the disk, for an hour at most. */
public class Uploads {

    /** What one file may have; what a workspace takes of it is checked with the message. */
    public static final long MAX_BYTES = 200L * 1024 * 1024;
    private static final long KEPT_MS = 60L * 60 * 1000;
    private static final Logger log = LoggerFactory.getLogger(Uploads.class);

    private record Upload(Long user, SentFile file, long at) {
    }

    @Autowired
    private ChatImageService chatImageService;

    private final Map<String, Upload> uploads = new ConcurrentHashMap<>();

    /** Writes the stream to the disk; its id. */
    public ApiRecords.Uploaded receive(Long user, String name, InputStream in) throws Exception {
        forgetOld();
        if (StringUtils.isBlank(name) || name.length() > 255) {
            throw new IllegalArgumentException("The file has no name, or a too long one");
        }
        File file = chatImageService.newUploadFile();
        long total = 0;
        try (OutputStream out = Files.newOutputStream(file.toPath())) {
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = in.read(buffer)) > 0) {
                total += n;
                if (total > MAX_BYTES) {
                    throw new IllegalArgumentException("The file is larger than " + MAX_BYTES / 1024 / 1024 + " MB");
                }
                out.write(buffer, 0, n);
            }
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(file.toPath());
            throw e;
        }
        String id = UUID.randomUUID().toString();
        String type = StringUtils.defaultIfBlank(URLConnection.guessContentTypeFromName(name), "application/octet-stream");
        uploads.put(id, new Upload(user, new SentFile(name.strip(), type, file), System.currentTimeMillis()));
        return new ApiRecords.Uploaded(id, name.strip(), total);
    }

    /** The files of the ids, which are used with that. */
    public List<SentFile> take(Long user, List<String> ids) {
        List<SentFile> files = new ArrayList<>();
        for (String id : ids) {
            Upload upload = uploads.get(id);
            if (upload == null || !upload.user().equals(user) || !upload.file().file().isFile()) {
                throw new IllegalArgumentException("There is no upload " + id);
            }
            files.add(upload.file());
        }
        ids.forEach(uploads::remove);
        return files;
    }

    /** The files were not sent: they wait again under the same ids. */
    public void putBack(Long user, List<String> ids, List<SentFile> files) {
        for (int i = 0; i < ids.size(); i++) {
            if (files.get(i).file().isFile()) {
                uploads.put(ids.get(i), new Upload(user, files.get(i), System.currentTimeMillis()));
            }
        }
    }

    private void forgetOld() {
        long before = System.currentTimeMillis() - KEPT_MS;
        uploads.entrySet().removeIf(entry -> {
            if (entry.getValue().at() >= before) {
                return false;
            }
            try {
                Files.deleteIfExists(entry.getValue().file().file().toPath());
            } catch (IOException e) {
                log.warn("An upload could not be deleted", e);
            }
            return true;
        });
    }
}
