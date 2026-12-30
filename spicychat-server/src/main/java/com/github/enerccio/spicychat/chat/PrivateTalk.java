package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.SaidPart;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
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
import com.github.enerccio.llm.commons.domain.service.agent.VirtualFileException;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualFileSystem;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.service.GroupChatService.SentFile;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.video.VideoChats;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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

    /** How saying it anew went, told on any thread. */
    public interface Again {

        /**
         * The turn is over.
         *
         * @param words what the user had said when it is no longer in the chat because nothing was answered; null when it is, or they had said nothing
         * @param why   what failed, null when nothing did or she was stopped
         */
        void over(String words, String why);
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
    @Autowired
    private ChatImageService chatImageService;
    @Autowired
    private PrivateChatService privateChatService;
    @Autowired
    @Lazy
    private Requests requests;

    /** How many of the latest messages are looked through for the last exchange. */
    private static final int LOOK_BACK = 50;
    /** How long the end of a turn is waited for before the last reply is written anew. */
    private static final Duration ENDING = Duration.ofSeconds(1);

    /** What the user said or did, until it is in the chat. Its files are in her workspace. */
    private record Said(String text, List<SaidPart> parts, List<SentFile> files, Outcome outcome) {

        List<String> images() {
            return parts.stream().flatMap(part -> part.images().stream()).toList();
        }

        List<String> paths() {
            return parts.stream().flatMap(part -> part.files().stream()).toList();
        }
    }

    /** What is said in a conversation while a turn is on its way. Guarded by itself. */
    private static final class Talk {
        final List<Said> waiting = new ArrayList<>();
        /** What the turn that runs was asked. */
        List<Said> asked = List.of();
        boolean running;
        /** She writes anew what she wrote on her own. */
        boolean waking;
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
        say(chat, text, null, requests.written(chat, text), images, files, outcome);
    }

    /** The user does one of {@link Actions#offered}. */
    public void act(PrivateChat chat, Actions.Done done, Outcome outcome) throws Exception {
        say(chat, done.told(), done.shown(), requests.done(chat, done.id()), List.of(), List.of(), outcome);
    }

    /**
     * The user answers yes or no to what she asked.
     *
     * @throws IllegalArgumentException when nothing at the exchange waits for that
     */
    public void answer(PrivateChat chat, String exchange, boolean yes, Outcome outcome) throws Exception {
        Requests.Clicked clicked = requests.clicked(chat, exchange, yes);
        say(chat, "", clicked.shown(), clicked.reply(), List.of(), List.of(), outcome);
    }

    /** @param reply what she is told before the text, when it answers something she asked for */
    private void say(PrivateChat chat, String text, String shown, Requests.Reply reply, List<String> images, List<SentFile> files, Outcome outcome) throws Exception {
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
        List<SaidPart> parts = List.of(new SaidPart(shown == null ? text : shown, shown != null, images, paths));
        Talk talk = talks.computeIfAbsent(conversation.getId(), _ -> new Talk());
        synchronized (talk) {
            // what was said just before and is not answered yet is the answer to it already
            boolean answers = talk.waiting.isEmpty() && talk.asked.isEmpty();
            if (!answers && text.isEmpty() && images.isEmpty() && paths.isEmpty()) {
                throw new IllegalArgumentException("This was answered already");
            }
            Said said = new Said(answers ? reply.before(text) : text, parts, files, outcome);
            talk.waiting.add(said);
            if (talk.running) {
                interrupt(talk, joi, conversation);
                return;
            }
            talk.running = true;
        }
        inBackground(owner, () -> {
            // what she writes on her own just now is dropped too: she answers the user
            chatService.withdraw(joi, conversation);
            talk(talk, joi, conversation, scope);
        });
    }

    /** In a request scope of the user that outlives the request. */
    private static void inBackground(User owner, Runnable what) {
        Thread.ofVirtual().name("private-chat").start(() -> {
            try (ApiRequestAttributes attributes = new ApiRequestAttributes(owner, new SessionPoint()); InRequestScope _ = new InRequestScope(attributes)) {
                what.run();
            }
        });
    }

    /** Whether she can say it anew: a reply to the user, or what she wrote on her own. */
    public static boolean canRegenerate(ChatMessage message) {
        return message.getType() == ChatMessageType.USER || Wakes.onHerOwn(message);
    }

    /** The last exchange the user sees: notes, and that she thought of writing and did not, are none. */
    private ChatMessage last(Conversation conversation) throws Exception {
        for (ChatMessage message : chatMessageService.findLatest(conversation.getJoi(), conversation, LOOK_BACK).reversed()) {
            boolean silent = Wakes.onHerOwn(message) && Requests.silent(message);
            if (message.getType() != ChatMessageType.LOG && !silent) {
                return message;
            }
        }
        return null;
    }

    /**
     * Takes the last exchange back and asks her the same again: what the user said and did, with its images and files, or to write on her own.
     *
     * @throws IllegalStateException              while she answers
     * @throws IllegalArgumentException           when it is not the last exchange, or she did not write it
     * @throws ChatService.NoModelException       when she has no model; the reply stays
     * @throws ChatService.NoVisionException      when there are images and she cannot see any; the reply stays
     */
    public void regenerate(PrivateChat chat, ChatMessage message, Again again) throws Exception {
        Conversation conversation = chat.getConversation();
        Joi joi = joiService.find(conversation.getJoi().getId());
        User owner = userService.find(chat.getOwner().getId());
        String scope = PrivateChatService.memoryScope(chat.getProfile());
        Talk talk = talks.computeIfAbsent(conversation.getId(), _ -> new Talk());
        synchronized (talk) {
            // a turn that is over for the user has a moment of its own to end
            long until = System.nanoTime() + ENDING.toNanos();
            while (talk.running && !chatService.busy(joi, conversation) && System.nanoTime() < until) {
                talk.wait(10);
            }
            if (talk.running || chatService.busy(joi, conversation)) {
                throw new IllegalStateException("She is answering in this conversation");
            }
            // what is said from now on waits
            talk.running = true;
        }
        TurnInput[] woken = new TurnInput[1];
        try {
            ChatMessage last = last(conversation);
            if (last == null || !last.getId().equals(message.getId()) || !canRegenerate(last)) {
                throw new IllegalArgumentException("Only the last reply can be written anew");
            }
            if (chatService.chatModel(joi, conversation) == null) {
                throw new ChatService.NoModelException("She has no chat model");
            }
            if (last.getType() == ChatMessageType.USER) {
                chatService.checkImages(joi, last.imageUuids());
                Said said = takeOut(joi, scope, last, again);
                synchronized (talk) {
                    talk.waiting.addFirst(said);
                }
            } else {
                woken[0] = new TurnInput(last.getInput(), null, false, false, last.getEventKind()).in(conversation);
                privateChatService.takeBack(last);
            }
        } finally {
            // also when it failed: something may have been said meanwhile
            inBackground(owner, () -> {
                if (woken[0] != null) {
                    write(talk, joi, conversation, woken[0], again);
                }
                talk(talk, joi, conversation, scope);
            });
        }
    }

    /** Takes the exchange back. @return what the user had said, with copies of its images and files: those of the exchange go with it */
    private Said takeOut(Joi joi, String scope, ChatMessage message, Again again) throws Exception {
        List<File> copies = new ArrayList<>();
        try {
            VirtualFileSystem files = workspaceService.open(joi, scope, JoiWorkspaceService.Access.ALL);
            Map<String, File> kept = new LinkedHashMap<>();
            for (String path : message.sentFilePaths()) {
                File copy = File.createTempFile("spicychat-again", null);
                copies.add(copy);
                try (InputStream in = files.open(files.parse(path))) {
                    Files.copy(in, copy.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    kept.put(path, copy);
                } catch (VirtualFileException e) {
                    log.debug("A file of the message is not there any more: {}", path);
                }
            }
            Map<String, String> images = new HashMap<>();
            for (String uuid : message.imageUuids()) {
                File image = chatImageService.file(uuid);
                if (image != null && image.isFile()) {
                    File copy = chatImageService.newUploadFile();
                    Files.copy(image.toPath(), copy.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    images.put(uuid, chatImageService.store(copy).id());
                }
            }
            privateChatService.takeBack(message);
            Map<String, String> paths = new HashMap<>();
            for (Map.Entry<String, File> one : kept.entrySet()) {
                try {
                    paths.put(one.getKey(), workspaceService.receive(joi, scope, StringUtils.substringAfterLast(one.getKey(), "/"), one.getValue().toPath()).toString());
                } catch (VirtualFileException e) {
                    // the exchange is gone already: she gets the rest
                    log.warn("A file of a message that is said again could not be put back: {}", one.getKey(), e);
                }
            }
            List<SaidPart> parts = message.shownParts().stream().map(part -> new SaidPart(part.text(), part.action(),
                    part.images().stream().map(images::get).filter(Objects::nonNull).toList(), part.files().stream().map(paths::get).filter(Objects::nonNull).toList())).toList();
            String words = StringUtils.trimToNull(Actions.words(message));
            return new Said(message.getInput(), parts, List.of(), (stored, why) -> again.over(stored ? null : words, why));
        } finally {
            for (File copy : copies) {
                Files.deleteIfExists(copy.toPath());
            }
        }
    }

    /** She writes on her own again, unless the user says something meanwhile. */
    private void write(Talk talk, Joi joi, Conversation conversation, TurnInput input, Again again) {
        String why = null;
        synchronized (talk) {
            talk.waking = true;
        }
        try {
            CompletableFuture<ChatService.Result> turn = videoChats.chat(joi, input);
            synchronized (talk) {
                interrupt(talk, joi, conversation);
            }
            turn.get();
        } catch (ExecutionException e) {
            why = e.getCause() instanceof CancellationException ? null : reason(e.getCause() == null ? e : e.getCause());
        } catch (Exception e) {
            why = reason(e);
        } finally {
            synchronized (talk) {
                talk.waking = false;
            }
        }
        again.over(null, why);
    }

    private static String reason(Throwable failure) {
        return StringUtils.defaultIfBlank(failure.getMessage(), failure.getClass().getSimpleName());
    }

    /** Drops the reply that is on its way when what waits goes into one message with what it answers. Holds the lock of the talk. */
    private void interrupt(Talk talk, Joi joi, Conversation conversation) {
        if (talk.waiting.isEmpty()) {
            return;
        }
        talk.more.complete(null);
        if (talk.waking || !talk.asked.isEmpty() && fits(talk.asked, talk.waiting.getFirst())) {
            chatService.withdraw(joi, conversation);
        }
    }

    /** A message has only so many images. */
    private static boolean fits(List<Said> said, Said more) {
        return said.stream().mapToInt(one -> one.images().size()).sum() + more.images().size() <= ChatImageService.MAX_IMAGES;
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
            String why = failure == null || stopped ? null : reason(failure);
            // the last one first: each is put before what stands in the field already
            for (Said said : batch.reversed()) {
                try {
                    if (stored) {
                        said.files().forEach(PrivateTalk::discard);
                    } else {
                        takeOut(joi, scope, said.paths());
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
        List<String> images = batch.stream().flatMap(said -> said.images().stream()).toList();
        List<String> files = batch.stream().flatMap(said -> said.paths().stream()).toList();
        List<SaidPart> parts = batch.stream().flatMap(said -> said.parts().stream()).toList();
        boolean plain = parts.size() == 1 && !parts.getFirst().action() && text.equals(parts.getFirst().text());
        // a written reply is not spoken: she sends a voice message when she wants to be heard, and the video chat speaks by itself
        return new TurnInput(text, null, false, false, null, images).in(conversation).withFiles(files).shownAs(plain ? List.of() : parts);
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
