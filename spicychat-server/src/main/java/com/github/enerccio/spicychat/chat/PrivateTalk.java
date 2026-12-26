package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.JoiWorkspaceService;
import com.github.enerccio.llm.commons.bound.ApiRequestAttributes;
import com.github.enerccio.llm.commons.bound.SessionPoint;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.service.GroupChatService.SentFile;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.video.VideoChats;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/** What the user says in a private chat, on the web and on the phone. Her turn runs on its own; whoever watches the conversation sees it. */
public class PrivateTalk {

    private static final Logger log = LoggerFactory.getLogger(PrivateTalk.class);

    /** How it went, told on any thread. */
    public interface Outcome {

        /**
         * The turn is over.
         *
         * @param stored whether what the user said is in the chat; when it is not, the words and the files are the caller's again
         * @param why    what failed, null when nothing did or she was stopped
         */
        void over(boolean stored, String why);
    }

    @Autowired
    @Lazy
    private ChatService chatService;
    @Autowired
    @Lazy
    private VideoChats videoChats;
    @Autowired
    private JoiService joiService;
    @Autowired
    private UserService userService;
    @Autowired
    private ChatMessageService chatMessageService;
    @Autowired
    private JoiWorkspaceService workspaceService;

    /**
     * Asks her, with the images and with the files put into her inbox. The files on the disk are deleted once the message is in the chat.
     *
     * @throws ChatService.NoVisionException  when there are images and she cannot see any
     * @throws ChatService.NoModelException   when she has no model
     * @throws com.github.enerccio.llm.commons.domain.service.agent.VirtualFileException when a file does not go into her workspace
     */
    public void say(PrivateChat chat, String text, List<String> images, List<SentFile> files, Outcome outcome) throws Exception {
        // as she is set up now
        Joi joi = joiService.find(chat.getConversation().getJoi().getId());
        User owner = userService.find(chat.getOwner().getId());
        chatService.checkImages(joi, images);
        String scope = PrivateChatService.memoryScope(chat.getProfile());
        List<String> paths = new ArrayList<>();
        try {
            for (SentFile file : files) {
                paths.add(workspaceService.receive(joi, scope, file.name(), file.file().toPath()).toString());
            }
        } catch (Exception e) {
            takeOut(joi, scope, paths);
            throw e;
        }
        Date at = new Date();
        TurnInput input = new TurnInput(text, null, true, false, null, images).in(chat.getConversation()).withFiles(paths);
        // in a request scope of the user that outlives the request
        Thread.ofVirtual().name("private-chat").start(() -> {
            try (ApiRequestAttributes attributes = new ApiRequestAttributes(owner, new SessionPoint()); InRequestScope _ = new InRequestScope(attributes)) {
                Throwable failure = null;
                try {
                    videoChats.chat(joi, input).get();
                } catch (ExecutionException e) {
                    failure = e.getCause() == null ? e : e.getCause();
                } catch (Exception e) {
                    failure = e;
                }
                boolean stored = failure == null || stored(joi, input, at);
                if (stored) {
                    files.forEach(PrivateTalk::discard);
                } else {
                    takeOut(joi, scope, paths);
                }
                boolean stopped = failure instanceof CancellationException || failure instanceof InterruptedException;
                outcome.over(stored, failure == null || stopped ? null : StringUtils.defaultIfBlank(failure.getMessage(), failure.getClass().getSimpleName()));
            }
        });
    }

    private void takeOut(Joi joi, String scope, List<String> paths) {
        try {
            workspaceService.delete(joi, scope, paths);
        } catch (Exception e) {
            log.warn("The files of a message that was not sent could not be deleted", e);
        }
    }

    /** Whether the message is in the chat, though its turn failed or was stopped. */
    private boolean stored(Joi joi, TurnInput input, Date at) {
        try {
            return chatMessageService.findLatest(joi, input.conversation(), 10).stream().anyMatch(message -> message.getType() == ChatMessageType.USER
                    && !message.getSentAt().before(at) && StringUtils.defaultString(message.getInput()).endsWith(input.text())
                    && message.sentFilePaths().equals(input.files()));
        } catch (Exception e) {
            log.warn("The chat could not be read", e);
            return true;
        }
    }

    private static void discard(SentFile file) {
        try {
            Files.deleteIfExists(file.file().toPath());
        } catch (IOException e) {
            log.warn("The uploaded file {} could not be deleted", file.file(), e);
        }
    }
}
