package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.ToolUsage;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.joi.domain.chat.turn.TurnEvents;
import com.github.enerccio.joi.domain.chat.turn.TurnProperties;
import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.utils.AppClock;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.templates.ReactionAnswerTemplateData;
import com.github.enerccio.spicychat.domain.templates.ReactionTemplateData;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.text.BreakIterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * The emojis messages are tagged with ({@link ChatFeature#REACTIONS}). What a persona did is in the calls of her turn ({@link ReactionTools}), in a
 * group chat also on the line; what the user did is kept with her message, and she is told in her next turn.
 */
public class Reactions implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(Reactions.class);

    /** Those the user can choose with one click. */
    public static final List<String> OFFERED = List.of("\uD83D\uDC4D", "\u2764\uFE0F", "\uD83D\uDE02", "\uD83D\uDE2E", "\uD83D\uDE22", "\uD83D\uDE21", "\uD83D\uDD25", "\uD83C\uDF89");

    /** The attribute of her message with what the user tagged it with. */
    private static final String ATTRIBUTE = "spicychat.reaction";
    private static final String EMOJI = "emoji";
    private static final String AT = "at";
    /** How far back a message is that she is told of. */
    private static final int LOOKED_AT = 30;
    private static final int WORDS = 80;
    private static final int LONGEST = 32;
    private static final Pattern CLUSTER = Pattern.compile("\\X");

    /** @param mine whether it is the user's own */
    public record Reaction(String name, String emoji, boolean mine) {
    }

    @Autowired
    @Lazy
    private ChatService chatService;
    @Autowired
    @Lazy
    private ChatMessageService chatMessageService;
    @Autowired
    @Lazy
    private PersonaService personaService;
    @Autowired
    @Lazy
    private ChatMediumService chatMediumService;
    @Autowired
    @Lazy
    private PrivateChatService privateChatService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;

    @Autowired
    @Lazy
    private ReactionAnswers reactionAnswers;

    private final Map<String, List<Consumer<String>>> watchers = new ConcurrentHashMap<>();

    /** The first emoji of the text, null for none. */
    public static String emoji(String text) {
        Matcher clusters = CLUSTER.matcher(StringUtils.defaultString(text));
        while (clusters.find()) {
            String cluster = clusters.group();
            // digits, # and * are emojis too, as Unicode has it, when a keycap follows them
            if (cluster.length() <= LONGEST && cluster.codePoints().anyMatch(point -> point > 0xA8 && (Character.isEmoji(point) || point == 0x20E3))) {
                return cluster;
            }
        }
        return null;
    }

    // --- what the user does ---

    /** The user tags what she said in a private chat. @param emoji null takes it back */
    public void react(PrivateChat chat, ChatMessage message, String emoji) throws Exception {
        react(chat, chat.getConversation(), message, message.getUuid(), emoji);
    }

    /** The user tags what a persona said in a group chat. @param emoji null takes it back */
    public void react(GroupLine line, String emoji) throws Exception {
        boolean hers = line.getKind() == GroupLineKind.PERSONA && line.getMember() != null;
        react(line.getChat(), hers ? line.getMember().getConversation() : null, hers ? line.getMessage() : null, line.getUuid(), emoji);
    }

    private void react(WakesUp chat, Conversation conversation, ChatMessage message, String exchange, String text) throws Exception {
        if (message == null || Requests.silent(message)) {
            throw new IllegalArgumentException("Only what a persona said can be tagged");
        }
        if (text != null && !chatMediumService.has(conversation, ChatFeature.REACTIONS)) {
            throw new IllegalArgumentException("The medium of this chat has no reactions");
        }
        String emoji = text == null ? null : emoji(text);
        if (text != null && emoji == null) {
            throw new IllegalArgumentException("This is no emoji");
        }
        ChatMessage stored = chatMessageService.find(message.getId());
        if (stored == null || stored.isDeleted()) {
            throw new IllegalArgumentException("The message is not there any more");
        }
        if (emoji == null) {
            stored.getAttributes().remove(ATTRIBUTE);
        } else {
            JsonObject reaction = new JsonObject();
            reaction.addProperty(EMOJI, emoji);
            reaction.addProperty(AT, AppClock.now().getTime());
            stored.getAttributes().add(ATTRIBUTE, reaction);
        }
        chatMessageService.save(stored);
        tell(chat, exchange);
        reactionAnswers.reacted(chat, conversation);
    }

    // --- what is shown ---

    /** What the user tagged her message with, null for nothing. */
    public static String ofUser(ChatMessage message) {
        return message != null && message.getAttributes().get(ATTRIBUTE) instanceof JsonObject reaction ? reaction.get(EMOJI).getAsString() : null;
    }

    /** What stands at her message. */
    public static List<Reaction> onHers(ChatMessage message, UserProfile profile) {
        String emoji = ofUser(message);
        return emoji == null ? List.of() : List.of(new Reaction(profile.getHandle(), emoji, true));
    }

    /** What stands at the user's words in a private chat. @param name of the persona */
    public static List<Reaction> onUsers(ChatMessage message, String name) {
        String emoji = ofPersona(message);
        return emoji == null ? List.of() : List.of(new Reaction(name, emoji, false));
    }

    /** What stands at a line of a group chat, of the personas and of the user. */
    public static List<Reaction> on(GroupLine line) {
        List<Reaction> all = new ArrayList<>();
        line.reactions().forEach(reaction -> all.add(new Reaction(reaction.name(), reaction.emoji(), false)));
        if (line.getKind() == GroupLineKind.PERSONA) {
            all.addAll(onHers(line.getMessage(), line.getChat().getProfile()));
        }
        return all;
    }

    /** The emoji she chose in the turn, null for none. */
    public static String ofPersona(ChatMessage message) {
        JsonObject call = call(message);
        return call == null || !call.has(ReactionTools.EMOJI) ? null : emoji(call.get(ReactionTools.EMOJI).getAsString());
    }

    /** What she gave the last function of {@link ReactionTools} that worked, null when she called none. */
    static JsonObject call(ChatMessage message) {
        return message == null ? null : ToolUsage.fromJson(message.getToolCalls()).reversed().stream().filter(usage -> ReactionTools.NAMES.contains(usage.name()) && !usage.failed())
                .findFirst().map(usage -> JsonParser.parseString(usage.arguments()).getAsJsonObject()).orElse(null);
    }

    // --- what the personas are told ---

    @Override
    public void afterPropertiesSet() {
        chatService.addEventListener(TurnEvents.AFTER_PREPARE_PAYLOAD, (event, chain) -> {
            try {
                tellHer(event);
            } catch (Exception e) {
                log.warn("A persona could not be told of the reactions: {}", e.getMessage(), e);
            }
            chain.next();
        });
    }

    /** What the user tagged since her last turn goes after the words of this one, and is kept with them: her prompts stay the same. */
    private void tellHer(TurnControllerEvent event) throws Exception {
        Conversation conversation = event.getInput().conversation();
        if (conversation == null || event.getPayload().isEmpty()) {
            return;
        }
        String answers = toAnswer(event.getJoi(), conversation);
        if (answers != null && StringUtils.contains(event.getInput().text(), answers)) {
            // it is what she was woken for
            return;
        }
        List<String> notes = new ArrayList<>();
        for (Tag tag : untold(event.getJoi(), conversation)) {
            notes.add(note(event.getJoi(), userName(conversation), false, tag.emoji(), null, tag.words()));
        }
        if (notes.isEmpty()) {
            return;
        }
        String told = String.join("\n", notes);
        LLMChatMessage said = event.getPayload().getLast();
        said.setContent(StringUtils.isBlank(said.getContent()) ? told : said.getContent() + "\n" + told);
        event.getProperties().merge(TurnProperties.ADDITION, told, (earlier, more) -> earlier + "\n" + more);
    }

    /** An emoji of the user she was not told of. @param words what she had said */
    record Tag(String emoji, String words, long at) {
    }

    /** What the user tagged since her last turn in the conversation, the oldest message first. */
    List<Tag> untold(Joi joi, Conversation conversation) throws Exception {
        List<ChatMessage> latest = chatMessageService.findLatest(joi, conversation, LOOKED_AT);
        long since = latest.reversed().stream().filter(message -> message.getType() != ChatMessageType.LOG).findFirst().map(message -> message.getSentAt().getTime()).orElse(0L);
        List<Tag> tags = new ArrayList<>();
        for (ChatMessage message : latest) {
            if (message.getAttributes().get(ATTRIBUTE) instanceof JsonObject reaction && reaction.get(AT).getAsLong() > since) {
                tags.add(new Tag(reaction.get(EMOJI).getAsString(), Requests.words(message), reaction.get(AT).getAsLong()));
            }
        }
        return tags;
    }

    /** What she is told when she is to answer the emojis she does not know of yet, null when there are none. */
    String toAnswer(Joi joi, Conversation conversation) throws Exception {
        List<Tag> tags = untold(joi, conversation);
        if (tags.isEmpty()) {
            return null;
        }
        ReactionAnswerTemplateData data = new ReactionAnswerTemplateData();
        data.talkingTo(userName(conversation));
        data.setTags(String.join("\n", tags.stream().map(tag -> {
            String words = StringUtils.trimToNull(shortened(StringUtils.normalizeSpace(tag.words())));
            return tag.emoji() + (words == null ? "" : " at \"" + words + "\"");
        }).toList()));
        return personaService.render(joi, SpicyPromptField.REACTION_ANSWER, data).strip();
    }

    private String userName(Conversation conversation) throws Exception {
        PrivateChat chat = privateChatService.of(conversation);
        return chat != null ? chat.getProfile().getName() : groupChatService.of(conversation).getChat().getProfile().getName();
    }

    /** The beginning of a message, cut between two characters as they are seen: half an emoji would reach the model as rubbish. */
    static String shortened(String words) {
        if (words == null || words.length() <= WORDS) {
            return words;
        }
        BreakIterator characters = BreakIterator.getCharacterInstance(Locale.ROOT);
        characters.setText(words);
        int end = characters.isBoundary(WORDS) ? WORDS : characters.preceding(WORDS);
        return words.substring(0, Math.max(end, 0)).strip() + "…";
    }

    /**
     * @param self whether the one who reads it reacted
     * @param to   whose message it was, null for one of the reader
     */
    String note(Joi joi, String who, boolean self, String emoji, String to, String words) throws Exception {
        ReactionTemplateData data = new ReactionTemplateData();
        data.setWho(who);
        data.setSelf(self ? "yes" : null);
        data.setEmoji(emoji);
        data.setTo(to);
        data.setWords(StringUtils.trimToNull(shortened(StringUtils.normalizeSpace(words))));
        return personaService.render(joi, SpicyPromptField.REACTION_NOTE, data).strip();
    }

    // --- who watches ---

    /** Calls the watcher, on any thread, with the id of the exchange (the uuid of the message or the line) whose reactions changed. */
    public Registration watch(WakesUp chat, Consumer<String> watcher) {
        List<Consumer<String>> list = watchers.computeIfAbsent(chat.getUuid(), _ -> new CopyOnWriteArrayList<>());
        list.add(watcher);
        return () -> list.remove(watcher);
    }

    void tell(WakesUp chat, String exchange) {
        for (Consumer<String> watcher : watchers.getOrDefault(chat.getUuid(), List.of())) {
            try {
                watcher.accept(exchange);
            } catch (Exception e) {
                log.debug("A page could not be told of a reaction", e);
            }
        }
    }
}
