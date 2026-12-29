package com.github.enerccio.spicychat.chat;

import java.util.stream.Collectors;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.joi.domain.chat.ToolUsage;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent;
import com.github.enerccio.joi.domain.chat.turn.TurnProperties;
import com.github.enerccio.joi.domain.chat.turn.TurnToolProvider;
import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.service.function.FunctionDefinition;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.model.PersonaRequest.Answer;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.templates.ActionArgumentsTemplateData;
import com.github.enerccio.spicychat.domain.templates.ActionTemplateData;
import com.github.enerccio.spicychat.domain.templates.RequestTemplateData;
import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * What a persona asks the user to do ({@link PersonaRequest}), the reverse of {@link Actions}. Each request is a function of hers, whose arguments are the values of its
 * text; the call ends her turn, with her words beside it or without any. The result of the call is the request as it is shown, so it stands with her message, stays in her
 * history and goes when the message is taken back. It is open until the user says or does something: that is the answer, and she is told what it means.
 */
public class Requests implements TurnToolProvider {

    private static final Logger log = LoggerFactory.getLogger(Requests.class);

    /** After the categories. */
    private static final int ORDER = 1080;
    /** What the names of her functions begin with. */
    static final String PREFIX = "ask_user_";
    private static final int MAX_NAME = 40;
    /** How far back a request can be that is still open. */
    private static final int LOOK_BACK = 60;
    private static final Gson GSON = new Gson();

    /** What the chat shows when the user answers with a click. */
    private static final String YES = "Yes";
    private static final String NO = "No";

    /**
     * A request as it stands in the chat.
     *
     * @param shown      what the user reads
     * @param field      with {@link Answer#TEXT} what the empty field says
     * @param action     with {@link Answer#ACTION} the id of the action, see {@link Actions.Offered}
     * @param actionName and its name
     * @param values     what she proposes for the values the action asks for, in their order; empty ones for nothing
     */
    public record Asked(String shown, Answer answer, String field, String action, String actionName, List<String> values) {
    }

    /**
     * A request the user has not answered.
     *
     * @param exchange the id of the message or line it stands at
     * @param member   who asks in a group chat, null in a private one
     */
    public record Open(String exchange, Asked asked, GroupMember member) {
    }

    /**
     * What goes to the personas with what the user says or does while requests are open.
     *
     * @param note  null when none was
     * @param asker whose request it answers in a group chat, null for nobody's
     */
    public record Reply(String note, GroupMember asker) {

        static final Reply NONE = new Reply(null, null);

        /** The note before the words. */
        String before(String words) {
            return note == null ? words : StringUtils.isBlank(words) ? note : note + "\n" + words;
        }
    }

    /** @param told the note, all the personas are told @param shown what the chat shows */
    public record Clicked(Reply reply, String shown) {
    }

    @Autowired
    @Lazy
    private Actions actions;
    @Autowired
    @Lazy
    private JoiService joiService;
    @Autowired
    @Lazy
    private PersonaService personaService;
    @Autowired
    @Lazy
    private PersonaCardService personaCardService;
    @Autowired
    @Lazy
    private PersonaGroupService personaGroupService;
    @Autowired
    @Lazy
    private PrivateChatService privateChatService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;
    @Autowired
    @Lazy
    private ChatMessageService chatMessageService;

    private final ObjectMapper jackson = new ObjectMapper();

    // --- her functions ---

    @Override
    public int order() {
        return ORDER;
    }

    @Override
    public boolean endsTurn(String function) {
        return isRequest(function);
    }

    /** Whether a function of hers is a request. */
    public static boolean isRequest(String function) {
        return function != null && function.startsWith(PREFIX);
    }

    @Override
    public void collect(TurnControllerEvent event) throws Exception {
        Conversation conversation = event.getInput() == null ? null : event.getInput().conversation();
        if (conversation == null) {
            return;
        }
        WakesUp chat = privateChatService.of(conversation);
        if (chat == null) {
            GroupMember member = groupChatService.of(conversation);
            if (member == null) {
                return;
            }
            chat = member.getChat();
        }
        Joi joi = joiService.find(conversation.getJoi().getId());
        PersonaCard card = personaCardService.of(joi);
        Map<PersonaRequest, PersonaGroup> requests = of(card, chat instanceof GroupChat group ? group.getGroup() : card.getGroup());
        if (requests.isEmpty()) {
            return;
        }
        List<Actions.Offered> offered = actions.offered(chat);
        String user = profile(chat).getName();
        // one thing at a time: the user has one answer
        AtomicBoolean asked = new AtomicBoolean();
        Set<String> names = new HashSet<>();
        List<FunctionDefinition> functions = new ArrayList<>();
        for (Map.Entry<PersonaRequest, PersonaGroup> one : requests.entrySet()) {
            PersonaRequest request = one.getKey();
            Actions.Offered action = request.getAnswer() == Answer.ACTION ? action(offered, request) : null;
            if (request.getAnswer() == Answer.ACTION && action == null) {
                // the action is gone, or is not one of this chat
                continue;
            }
            functions.add(function(unique(names, PREFIX, request.getName()), request, action, user, conversation, personaCardService.name(card), one.getValue(), asked));
        }
        if (functions.isEmpty()) {
            return;
        }
        event.setFunctions(event.getFunctions().and(FunctionSet.bind(functions, this)));
        // she knows what she asked for, and a turn without words is no gap
        TurnProperties.keep(event.getProperties(), names);
    }

    /** The requests of the persona and those of the group and the groups above it, each with the group it is in. Of two with the same name the nearer one counts. */
    private Map<PersonaRequest, PersonaGroup> of(PersonaCard card, PersonaGroup group) throws Exception {
        Map<PersonaRequest, PersonaGroup> all = new LinkedHashMap<>();
        Set<String> names = new HashSet<>();
        for (PersonaRequest request : card.getRequests()) {
            if (names.add(request.getName().toLowerCase(Locale.ROOT))) {
                all.put(request, card.getGroup());
            }
        }
        for (PersonaGroup at : personaGroupService.chain(group)) {
            for (PersonaRequest request : at.getRequests()) {
                if (names.add(request.getName().toLowerCase(Locale.ROOT))) {
                    all.put(request, at);
                }
            }
        }
        return all;
    }

    /** The requests a persona or a group in the group has without its own. */
    public List<PersonaRequest> inherited(PersonaGroup group) throws Exception {
        return List.copyOf(of(new PersonaCard(), group).keySet());
    }

    /** Whether the persona has any request in this chat. @param member null in her private chat */
    public boolean has(PersonaCard card, GroupMember member) throws Exception {
        return !of(card, member == null ? card.getGroup() : member.getChat().getGroup()).isEmpty();
    }

    private static Actions.Offered action(List<Actions.Offered> offered, PersonaRequest request) {
        return offered.stream().filter(one -> one.id().equals(request.getAction())).findFirst()
                .or(() -> offered.stream().filter(one -> one.name().equalsIgnoreCase(request.getActionName())).findFirst()).orElse(null);
    }

    /** A name a model can write, which none of the others has. */
    private static String unique(Set<String> names, String prefix, String text) {
        String plain = StringUtils.stripAccents(StringUtils.defaultString(text)).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
        String name = prefix + StringUtils.defaultIfEmpty(StringUtils.strip(StringUtils.left(plain, MAX_NAME), "_"), "value");
        String free = name;
        for (int i = 2; !names.add(free); i++) {
            free = name + "_" + i;
        }
        return free;
    }

    private FunctionDefinition function(String name, PersonaRequest request, Actions.Offered action, String user, Conversation conversation, String persona, PersonaGroup folder,
                                        AtomicBoolean asked) {
        ObjectNode schema = jackson.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        ArrayNode required = schema.putArray("required");
        Set<String> names = new HashSet<>();
        List<String> keys = new ArrayList<>();
        for (String argument : request.getArguments()) {
            String key = unique(names, "", argument);
            keys.add(key);
            properties.putObject(key).put("type", "string").put("description", StringUtils.defaultIfBlank(argument, "What goes into it") + ". Only what goes into the text.");
            required.add(key);
        }
        // she sees what stands around her values
        String shown = StringUtils.defaultString(request.getShown()).strip();
        for (int i = 0; i < keys.size(); i++) {
            shown = shown.replace("{{" + (keys.size() == 1 ? "arg" : ActionArgumentsTemplateData.name(i)) + "}}", "<" + keys.get(i) + ">");
        }
        shown = keys.size() == 1 ? shown.replace("{{args}}", "<" + keys.getFirst() + ">") : shown;
        shown = shown.replace("{{user}}", user).replace("{{char}}", persona);
        String how = switch (request.getAnswer()) {
            case YES_NO -> "buttons for yes and no";
            case TEXT -> "a field to write the answer into";
            case ACTION -> "a button to do it (" + action.name() + ")";
        };
        String description = "Asks " + user + ": " + request.getName() + ". " + (shown.isEmpty() ? "" : "The text is: \"" + shown + "\". ") + (StringUtils.isBlank(request.getUse()) ? "" : request.getUse().strip() + " ")
                + "Call it every time you ask for this or name what you need: " + user + " sees the request with " + how + ", and can do nothing with a request that is only in your words. "
                + "Write what you say first and call it in the same answer, or call it alone. It ends your turn; the next message tells you the answer.";
        return FunctionDefinition.dynamic(name, description, schema, (continuation, arguments) -> {
            try {
                List<String> values = new ArrayList<>();
                for (String key : keys) {
                    Object value = arguments == null ? null : arguments.get(key);
                    String text = value == null ? "" : StringUtils.strip(value.toString());
                    if (text.isEmpty() || text.length() > Actions.MAX_ARGUMENT) {
                        continuation.fail(text.isEmpty() ? "\"" + key + "\" is missing." : "\"" + key + "\" is longer than " + Actions.MAX_ARGUMENT + " characters.");
                        return;
                    }
                    values.add(text);
                }
                Asked made = asked(request, action, values, conversation, persona, user, folder);
                if (!asked.compareAndSet(false, true)) {
                    continuation.fail("You have asked for something in this turn already.");
                    return;
                }
                continuation.complete(GSON.toJson(made));
            } catch (Exception e) {
                log.warn("{} failed: {}", name, e.getMessage(), e);
                continuation.fail("It failed: " + StringUtils.defaultIfBlank(e.getMessage(), e.getClass().getSimpleName()));
            }
        });
    }

    private Asked asked(PersonaRequest request, Actions.Offered action, List<String> values, Conversation conversation, String persona, String user, PersonaGroup folder) throws Exception {
        ActionTemplateData data = actions.data(values, conversation, persona, user, folder);
        String shown = StringUtils.isBlank(request.getShown()) ? "" : actions.render(request.getName(), request.getShown(), data);
        String field = request.getAnswer() != Answer.TEXT ? null : StringUtils.trimToNull(actions.render(request.getName(), StringUtils.defaultString(request.getField()), data));
        return new Asked(shown.isEmpty() ? request.getName() : shown, request.getAnswer(), field, action == null ? null : action.id(), action == null ? null : action.name(),
                action == null ? null : proposed(request, action, values));
    }

    /** Her values where the action asks for one of the same name, or where both have only one. */
    private static List<String> proposed(PersonaRequest request, Actions.Offered action, List<String> values) {
        List<String> proposed = new ArrayList<>();
        for (String asked : action.arguments()) {
            int at = values.size() == 1 && action.arguments().size() == 1 ? 0 : -1;
            for (int i = 0; at < 0 && i < values.size(); i++) {
                at = !asked.isBlank() && asked.equalsIgnoreCase(request.getArguments().get(i)) ? i : -1;
            }
            proposed.add(at < 0 ? "" : values.get(at));
        }
        return proposed;
    }

    // --- what stands in the chat ---

    /** What she asks for in the message, null for nothing. */
    public static Asked of(ChatMessage message) {
        if (message == null || !StringUtils.contains(message.getToolCalls(), PREFIX)) {
            return null;
        }
        return ToolUsage.fromJson(message.getToolCalls()).stream().filter(usage -> isRequest(usage.name()) && !usage.failed()).findFirst().map(usage -> {
            try {
                Asked asked = GSON.fromJson(usage.result(), Asked.class);
                return asked == null || asked.shown() == null || asked.answer() == null ? null : asked;
            } catch (JsonParseException e) {
                return null;
            }
        }).orElse(null);
    }

    /** Whether the user has nothing to read of the turn: no words, no files, and she asks for nothing. An emoji may stand at the user's message. */
    public static boolean silent(ChatMessage message) {
        return StringUtils.isBlank(message.getResponse()) && message.madeFilePaths().isEmpty() && of(message) == null;
    }

    /** What she wrote or said in a voice message with what she asks for, in one text; empty for nothing. */
    public static String words(ChatMessage message) {
        Asked asked = of(message);
        String words = (StringUtils.defaultString(message.getResponse()).strip() + VoiceTools.of(message).values().stream().map(said -> "\n🎤 " + said).collect(Collectors.joining())).strip();
        return asked == null ? words : (words + "\n" + asked.shown()).strip();
    }

    /** The open requests of a private chat, the newest first. @param messages the latest, the oldest first */
    public static List<Open> openIn(List<ChatMessage> messages) {
        List<Open> open = new ArrayList<>();
        for (ChatMessage message : messages.reversed()) {
            Asked asked = message.getType() == ChatMessageType.LOG ? null : of(message);
            if (asked != null) {
                open.add(new Open(message.getUuid(), asked, null));
            }
            if (message.getType() == ChatMessageType.USER) {
                break;
            }
        }
        return open;
    }

    /** The open requests of a group chat, the newest first. @param lines the latest, the oldest first */
    public static List<Open> openAt(List<GroupLine> lines) {
        List<Open> open = new ArrayList<>();
        for (GroupLine line : lines.reversed()) {
            if (line.getKind() == GroupLineKind.USER) {
                break;
            }
            Asked asked = line.getKind() == GroupLineKind.PERSONA ? of(line.getMessage()) : null;
            if (asked != null) {
                open.add(new Open(line.getUuid(), asked, line.getMember()));
            }
        }
        return open;
    }

    /** The one the user has to write an answer to before anything else, null for none. */
    public static Open forced(List<Open> open) {
        return open.stream().filter(one -> one.asked().answer() == Answer.TEXT).findFirst().orElse(null);
    }

    private List<Open> open(WakesUp chat) throws Exception {
        if (chat instanceof GroupChat group) {
            return openAt(groupChatService.findLatest(group, LOOK_BACK));
        }
        Conversation conversation = ((PrivateChat) chat).getConversation();
        return openIn(chatMessageService.findLatest(conversation.getJoi(), conversation, LOOK_BACK));
    }

    // --- the user's answer ---

    /**
     * The user writes: the answer to a request that wants one, else they leave open what was asked.
     *
     * @throws IllegalArgumentException when an answer has to be written and there are no words
     */
    Reply written(WakesUp chat, String words) throws Exception {
        List<Open> open = open(chat);
        Open forced = forced(open);
        if (forced != null && StringUtils.isBlank(words)) {
            throw new IllegalArgumentException("Write the answer first: " + forced.asked().shown());
        }
        return reply(chat, open, forced, data -> data.setTyped("yes"));
    }

    /**
     * The user does an action, which may be the one that was asked for.
     *
     * @throws IllegalArgumentException when an answer has to be written first
     */
    Reply done(WakesUp chat, String action) throws Exception {
        List<Open> open = open(chat);
        Open forced = forced(open);
        if (forced != null) {
            throw new IllegalArgumentException("Write the answer first: " + forced.asked().shown());
        }
        Open wanted = open.stream().filter(one -> one.asked().answer() == Answer.ACTION && action.equals(one.asked().action())).findFirst().orElse(null);
        return reply(chat, open, wanted, data -> data.setDone("yes"));
    }

    /**
     * The user answers yes or no.
     *
     * @param exchange where the request stands
     * @throws IllegalArgumentException when no request that is open there wants that
     */
    Clicked clicked(WakesUp chat, String exchange, boolean yes) throws Exception {
        List<Open> open = open(chat);
        Open wanted = open.stream().filter(one -> one.exchange().equals(exchange) && one.asked().answer() == Answer.YES_NO).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("This was answered already"));
        return new Clicked(reply(chat, open, wanted, data -> {
            if (yes) {
                data.setYes("yes");
            } else {
                data.setNo("yes");
            }
        }), yes ? YES : NO);
    }

    private interface Told {
        void set(RequestTemplateData data);
    }

    /** What is told of all open requests: the one that is answered last, next to the words. */
    private Reply reply(WakesUp chat, List<Open> open, Open answered, Told how) throws Exception {
        if (open.isEmpty()) {
            return Reply.NONE;
        }
        List<String> notes = new ArrayList<>();
        for (Open one : open.reversed()) {
            if (one != answered) {
                notes.add(note(chat, one, one.asked().answer() == Answer.ACTION ? data -> data.setRefused("yes") : data -> data.setIgnored("yes")));
            }
        }
        if (answered != null) {
            notes.add(note(chat, answered, how));
        }
        return new Reply(StringUtils.trimToNull(String.join("\n", notes)), answered == null ? null : answered.member());
    }

    private String note(WakesUp chat, Open open, Told how) throws Exception {
        Conversation conversation = open.member() != null ? open.member().getConversation() : ((PrivateChat) chat).getConversation();
        Joi joi = joiService.find(conversation.getJoi().getId());
        RequestTemplateData data = new RequestTemplateData();
        data.talkingTo(profile(chat).getName());
        data.setRequest(StringUtils.normalizeSpace(open.asked().shown()));
        // everyone in a group chat reads the same
        data.setWho(open.member() == null ? null : joiService.name(joi));
        how.set(data);
        return personaService.render(joi, SpicyPromptField.REQUEST_NOTE, data).strip();
    }

    private static UserProfile profile(WakesUp chat) {
        return chat instanceof GroupChat group ? group.getProfile() : ((PrivateChat) chat).getProfile();
    }
}
