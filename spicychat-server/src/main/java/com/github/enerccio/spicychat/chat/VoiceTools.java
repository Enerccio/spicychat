package com.github.enerccio.spicychat.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.ClipWriter;
import com.github.enerccio.joi.domain.chat.MadeFiles;
import com.github.enerccio.joi.domain.chat.SpeechText;
import com.github.enerccio.joi.domain.chat.ToolUsage;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent;
import com.github.enerccio.joi.domain.chat.turn.TurnEvents;
import com.github.enerccio.joi.domain.chat.turn.TurnProperties;
import com.github.enerccio.joi.domain.chat.turn.TurnToolProvider;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.persona.Mood;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.JoiWorkspaceService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.joi.domain.service.TtsService;
import com.github.enerccio.joi.tts.audio.AudioKind;
import com.github.enerccio.joi.tts.audio.Ffmpeg;
import com.github.enerccio.joi.tts.model.Actor;
import com.github.enerccio.joi.tts.model.TtsModel;
import com.github.enerccio.joi.tts.text.Delivery;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualFileException;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualFileSystem;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualPath;
import com.github.enerccio.llm.commons.domain.service.function.FunctionContinuation;
import com.github.enerccio.llm.commons.domain.service.function.FunctionDefinition;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.spicychat.domain.model.ChatFeature;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.video.VideoChats;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * A persona sends a voice message instead of a written one, where the medium of the chat has it and she has a voice: the server speaks her words, and
 * the audio is a file of hers, so it stands in her message and goes with it when that is taken back. Her words are in the call, which stays in her history.
 */
public class VoiceTools implements TurnToolProvider, InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(VoiceTools.class);

    /** After the photos. */
    private static final int ORDER = 1045;
    /** The longest message in characters, about a minute and a half. */
    static final int LONGEST = 1500;
    /** A text up to this many characters is spoken in one piece, a longer one in pieces of whole sentences. */
    private static final int PIECE = 400;

    public static final String SEND_VOICE = "send_voice_message";
    static final String FOLDER = "/voice";
    static final String TEXT = "text";
    /** The property of the turn with what she said in voice messages ({@link Spoken}). */
    private static final String SPOKEN = "com.github.enerccio.spicychat.spoken";
    private static final Pattern SENT = Pattern.compile("(" + FOLDER + "/voice-\\w+\\.\\w+)");

    private record Spoken(List<String> words) {
    }

    @Autowired
    private TtsService ttsService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private JoiService joiService;
    @Autowired
    private JoiWorkspaceService workspaceService;
    @Autowired
    @Lazy
    private ChatService chatService;
    @Autowired
    @Lazy
    private VideoChats videoChats;
    @Autowired
    @Lazy
    private ChatMediumService chatMediumService;
    @Autowired
    @Lazy
    private PrivateChatService privateChatService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;

    private final ObjectMapper jackson = new ObjectMapper();

    @Override
    public void afterPropertiesSet() {
        chatService.addEventListener(TurnEvents.BEFORE_STORE, (event, chain) -> {
            withoutEcho(event);
            chain.next();
        });
    }

    /** A small model writes what it says in the voice message too: once is enough. */
    private static void withoutEcho(TurnControllerEvent event) {
        String reply = letters(event.getReply());
        if (!reply.isEmpty() && event.getProperties().get(SPOKEN) instanceof Spoken spoken && spoken.words().stream().anyMatch(words -> letters(words).equals(reply))) {
            event.setReply("");
        }
    }

    private static String letters(String text) {
        return StringUtils.defaultString(text).replaceAll("[^\\p{L}\\p{N}]+", "").toLowerCase(Locale.ROOT);
    }

    @Override
    public int order() {
        return ORDER;
    }

    @Override
    public void collect(TurnControllerEvent event) throws Exception {
        Conversation conversation = event.getInput() == null ? null : event.getInput().conversation();
        // in a video chat everything she says is heard
        if (conversation == null || !chatMediumService.has(conversation, ChatFeature.VOICE) || videoChats.isOpen(conversation)) {
            return;
        }
        Joi joi = event.getJoi();
        UserProfile profile = profile(conversation);
        TtsModel model = chatService.ttsModel(joi);
        Actor actor = model == null ? null : chatService.voiceActor(joi);
        if (profile == null || actor == null || StringUtils.isBlank(actor.pick(null, null))) {
            return;
        }
        VirtualFileSystem files = workspaceService.open(joi, PrivateChatService.memoryScope(profile), JoiWorkspaceService.Access.ALL);
        MadeFiles made = event.getProperties().get(TurnProperties.FILES_MADE) instanceof MadeFiles of ? of : null;
        Spoken spoken = new Spoken(new CopyOnWriteArrayList<>());
        event.getProperties().put(SPOKEN, spoken);
        event.setFunctions(event.getFunctions().and(FunctionSet.bind(List.of(sendVoice(joi, model, actor, files, made, spoken)), this)));
        // it stays in her history: she knows what she said
        TurnProperties.keep(event.getProperties(), Set.of(SEND_VOICE));
    }

    private UserProfile profile(Conversation conversation) throws Exception {
        PrivateChat chat = privateChatService.of(conversation);
        GroupMember member = chat == null ? groupChatService.of(conversation) : null;
        return chat != null ? chat.getProfile() : member == null ? null : member.getChat().getProfile();
    }

    /** The voice message is her answer. When it fails she can still write. */
    @Override
    public boolean endsTurn(String function) {
        return SEND_VOICE.equals(function);
    }

    private FunctionDefinition sendVoice(Joi joi, TtsModel model, Actor actor, VirtualFileSystem files, MadeFiles made, Spoken spoken) {
        ObjectNode schema = jackson.createObjectNode();
        schema.put("type", "object");
        schema.putObject("properties").putObject(TEXT).put("type", "string").put("description",
                "What you say, word for word, as you would speak it: no emojis, no formatting, no actions between asterisks.");
        schema.putArray("required").add(TEXT);
        return FunctionDefinition.dynamic(SEND_VOICE, "Sends a voice message, spoken with your voice, instead of a written one. For when you are asked for one, or when hearing you says more "
                + "than reading you; now and then, not every time. It is your whole answer: call it alone and don't write the words as well.", schema, (continuation, arguments) -> {
            Object given = arguments == null ? null : arguments.get(TEXT);
            String words = SpeechText.clean(given == null ? null : given.toString());
            if (words.isEmpty()) {
                continuation.fail("You said nothing. Give the words as " + TEXT + ".");
                return;
            }
            if (words.length() > LONGEST) {
                continuation.fail("That is too long for a voice message: at most " + LONGEST + " characters. Say it shorter.");
                return;
            }
            try {
                VirtualPath path = record(continuation, joi, model, actor, words, files);
                if (made != null) {
                    made.written(path);
                }
                spoken.words().add(words);
                continuation.complete("The voice message is sent: " + path);
            } catch (VirtualFileException e) {
                continuation.fail("The voice message could not be kept: " + e.getMessage() + " Write it instead.");
            } catch (Exception e) {
                log.warn("A voice message of a persona could not be made: {}", ExceptionUtils.getRootCauseMessage(e));
                continuation.fail("Your microphone does not work now, nothing was sent. Write your message instead.");
            }
        });
    }

    /** Few and long pieces: those of the core begin short, as somebody waits for the first one. */
    static List<String> pieces(String words) {
        List<String> pieces = new ArrayList<>();
        for (String piece : words.length() <= PIECE ? List.of(words) : SpeechText.pieces(words, PIECE)) {
            if (!pieces.isEmpty() && pieces.getLast().length() + 1 + piece.length() <= PIECE) {
                pieces.set(pieces.size() - 1, pieces.getLast() + " " + piece);
            } else {
                pieces.add(piece);
            }
        }
        return pieces;
    }

    private VirtualPath record(FunctionContinuation<?> continuation, Joi joi, TtsModel model, Actor actor, String words, VirtualFileSystem files) throws Exception {
        // she may have set it in this turn
        Mood mood = personaService.mood(joiService.find(joi.getId()).getMood());
        Delivery delivery = mood == null ? null : mood.delivery();
        String voice = actor.pick(delivery == null ? null : delivery.name(), null);
        File spoken = Files.createTempFile("spicychat-voice", null).toFile();
        Path smaller = null;
        ClipWriter clip = new ClipWriter(spoken);
        try {
            for (String piece : pieces(words)) {
                if (continuation.isCancelled()) {
                    throw new IllegalStateException("It was stopped");
                }
                CompletableFuture<byte[]> speech = ttsService.speak(model, voice, SpeechText.forModel(model, piece, delivery));
                continuation.onCancel(() -> speech.cancel(true));
                clip.add(speech.get(Math.max(60, model.getTimeoutSeconds()) + 60L, TimeUnit.SECONDS));
            }
            clip.close();
            if (!clip.hasAudio()) {
                throw new IllegalStateException("The voice server gave no audio");
            }
            Path audio = spoken.toPath();
            AudioKind kind = clip.kind();
            if (kind == AudioKind.WAV && Ffmpeg.available()) {
                // a tenth of the size, for a phone
                smaller = Files.createTempFile("spicychat-voice", ".mp3");
                try {
                    Ffmpeg.toMp3(Ffmpeg.Input.of(audio), smaller);
                    audio = smaller;
                    kind = AudioKind.MP3;
                } catch (Exception e) {
                    log.warn("A voice message stays a wav: {}", e.getMessage());
                }
            }
            // a name no message had before, also not one that was taken back: a phone keeps what it has loaded
            VirtualPath path = files.parse(FOLDER + "/voice-" + UUID.randomUUID().toString().substring(0, 8) + "." + kind.extension());
            files.writeFile(path, audio, files.getLimits().maxAnyFileBytes());
            return path;
        } finally {
            clip.discard();
            if (smaller != null) {
                Files.deleteIfExists(smaller);
            }
        }
    }

    private static String words(ToolUsage usage) {
        try {
            JsonObject arguments = JsonParser.parseString(usage.arguments()).getAsJsonObject();
            return arguments.has(TEXT) ? SpeechText.clean(arguments.get(TEXT).getAsString()) : "";
        } catch (RuntimeException e) {
            return "";
        }
    }

    /** The voice messages of a turn: the path of each file and what she says in it. */
    public static Map<String, String> of(ChatMessage message) {
        Map<String, String> all = new LinkedHashMap<>();
        if (message != null) {
            for (ToolUsage usage : ToolUsage.fromJson(message.getToolCalls())) {
                Matcher sent = SEND_VOICE.equals(usage.name()) && !usage.failed() ? SENT.matcher(StringUtils.defaultString(usage.result())) : null;
                if (sent != null && sent.find()) {
                    all.put(sent.group(1), words(usage));
                }
            }
        }
        return all;
    }

    /** The type the audio is served with. */
    public static String type(String path) {
        return AudioKind.ofName(StringUtils.substringAfterLast(path, ".")).mime();
    }
}
