package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.SaidPart;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatImageService;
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
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * What the user says in a private chat, on the web and on the phone. Her turn runs on its own; whoever watches the conversation sees it. When the user says more
 * before her reply is there, the reply is dropped and she is asked anew, with all of it as one message.
 */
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

    /** What the user said or did, until it is in the chat. Its files are in her workspace. */
    private record Said(String text, SaidPart part, List<SentFile> files, Outcome outcome) {
    }

    /** What is said in a conversation while a turn is on its way. Guarded by itself. */
    private static final class Talk {
        final List<Said> waiting = new ArrayList<>();
        /** What the turn that runs was asked. */
        List<Said> asked = List.of();
        boolean running;
        /** Done when more is said. */
        CompletableFuture<Void> more = new CompletableFuture<>();
    }

    /** By the id of the conversation. */
    private final Map<Long, Talk> talks = new ConcurrentHashMap<>();

    /**
     * Asks her, with the images and with the files put into her inbox. The files on the disk are deleted once the message is in the chat.
     *
     * @throws ChatService.NoVisionException  when there are images and she cannot see any
     * @throws ChatService.NoModelException   when she has no model
     * @throws com.github.enerccio.llm.commons.domain.service.agent.VirtualFileException when a file does not go into her workspace
     */
    public void say(PrivateChat chat, String text, List<String> images, List<SentFile> files, Outcome outcome) throws Exception {
        say(chat, text, null, images, files, outcome);
    }

    /** The user does one of {@link Actions#offered}. */
    public void act(PrivateChat chat, Actions.Done done, Outcome outcome) throws Exception {
        say(chat, done.told(), done.shown(), List.of(), List.of(), outcome);
    }

    private void say(PrivateChat chat, String text, String shown, List<String> images, List<SentFile> files, Outcome outcome) throws Exception {
        // as she is set up now
        Joi joi = joiService.find(chat.getConversation().getJoi().getId());
        User owner = userService.find(chat.getOwner().getId());
        Conversation conversation = chat.getConversation();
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
        Said said = new Said(text, new SaidPart(shown == null ? text : shown, shown != null, images, paths), files, outcome);
        Talk talk = talks.computeIfAbsent(conversation.getId(), _ -> new Talk());
        synchronized (talk) {
            talk.waiting.add(said);
            if (talk.running) {
                interrupt(talk, joi, conversation);
                return;
            }
            talk.running = true;
        }
        // in a request scope of the user that outlives the request
        Thread.ofVirtual().name("private-chat").start(() -> {
            try (ApiRequestAttributes attributes = new ApiRequestAttributes(owner, new SessionPoint()); InRequestScope _ = new InRequestScope(attributes)) {
                // what she writes on her own just now is dropped too: she answers the user
                chatService.withdraw(joi, conversation);
                talk(talk, joi, conversation, scope);
            }
        });
    }

    /** Drops the reply that is on its way when what waits goes into one message with what it answers. Holds the lock of the talk. */
    private void interrupt(Talk talk, Joi joi, Conversation conversation) {
        if (talk.waiting.isEmpty()) {
            return;
        }
        talk.more.complete(null);
        if (!talk.asked.isEmpty() && fits(talk.asked, talk.waiting.getFirst())) {
            chatService.withdraw(joi, conversation);
        }
    }

    /** A message has only so many images. */
    private static boolean fits(List<Said> said, Said more) {
        return said.stream().mapToInt(one -> one.part().images().size()).sum() + more.part().images().size() <= ChatImageService.MAX_IMAGES;
    }

    /** Asks her until nothing waits. */
    private void talk(Talk talk, Joi joi, Conversation conversation, String scope) {
        List<Said> batch = new ArrayList<>();
        while (true) {
            CompletableFuture<Void> more = new CompletableFuture<>();
            synchronized (talk) {
                talk.more = more;
                while (!talk.waiting.isEmpty() && (batch.isEmpty() || fits(batch, talk.waiting.getFirst()))) {
                    batch.add(talk.waiting.removeFirst());
                }
                talk.asked = List.copyOf(batch);
                if (batch.isEmpty()) {
                    talk.running = false;
                    return;
                }
            }
            Date at = new Date();
            TurnInput input = input(batch, conversation);
            Throwable failure = null;
            CompletableFuture<Void> replied = new CompletableFuture<>();
            try {
                CompletableFuture<ChatService.Result> turn = videoChats.chat(joi, input, () -> replied.complete(null));
                synchronized (talk) {
                    // said while the turn was being asked for
                    interrupt(talk, joi, conversation);
                }
                // her voice may still be made when her words are there: what is said then does not wait for it
                CompletableFuture.anyOf(turn, CompletableFuture.allOf(replied, more)).get();
            } catch (ExecutionException e) {
                failure = e.getCause() == null ? e : e.getCause();
            } catch (Exception e) {
                failure = e;
            }
            boolean stopped = failure instanceof CancellationException || failure instanceof InterruptedException;
            boolean stored = failure == null || stored(joi, input, at);
            synchronized (talk) {
                if (!stored && stopped && !talk.waiting.isEmpty() && fits(batch, talk.waiting.getFirst())) {
                    // the user said more: all of it together
                    continue;
                }
                talk.asked = List.of();
            }
            String why = failure == null || stopped ? null : StringUtils.defaultIfBlank(failure.getMessage(), failure.getClass().getSimpleName());
            // the last one first: each is put before what stands in the field already
            for (Said said : batch.reversed()) {
                try {
                    if (stored) {
                        said.files().forEach(PrivateTalk::discard);
                    } else {
                        takeOut(joi, scope, said.part().files());
                    }
                    // what failed is told once
                    said.outcome().over(stored, said == batch.getFirst() ? why : null);
                } catch (RuntimeException e) {
                    log.warn("Who said something could not be told how it went", e);
                }
            }
            batch.clear();
        }
    }

    private static TurnInput input(List<Said> batch, Conversation conversation) {
        String text = batch.stream().map(Said::text).filter(StringUtils::isNotBlank).collect(Collectors.joining("\n"));
        List<String> images = batch.stream().flatMap(said -> said.part().images().stream()).toList();
        List<String> files = batch.stream().flatMap(said -> said.part().files().stream()).toList();
        boolean plain = batch.size() == 1 && !batch.getFirst().part().action();
        return new TurnInput(text, null, true, false, null, images).in(conversation).withFiles(files).shownAs(plain ? List.of() : batch.stream().map(Said::part).toList());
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
