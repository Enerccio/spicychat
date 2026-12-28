package com.github.enerccio.spicychat.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.*;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.model.impl.Summary;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.joi.domain.service.SummarizerService;
import com.github.enerccio.joi.domain.service.SummaryService;
import com.github.enerccio.llm.commons.domain.service.function.FunctionDefinition;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.utils.AppClock;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.domain.model.CategoryValue;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.templates.CategoryNoteTemplateData;
import com.github.enerccio.spicychat.domain.world.World;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * The categories of a persona's world, such as where she is: her system prompt names them, and she fills them in when they come up. What they are
 * filled with belongs to one chat. It never stands in the system prompt: she has it from her own call, which stays in the history, and is told of it
 * after the user's words when that call was summarized or the user changed something.
 * <p>
 * It lasts for the day. When the day is over and summarized, and the chat has rested, all is open again; a summary during a talk changes nothing.
 */
public class Categories implements TurnToolProvider, InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(Categories.class);

    /** After the names. */
    private static final int ORDER = 1070;
    /** How long nobody wrote before a day that ended takes what it had with it. */
    static final Duration REST = Duration.ofMinutes(45);
    /** How many messages back she is looked for having been told. */
    private static final int LOOKED_AT = 500;
    public static final int LONGEST = 300;
    /** What a category that says where she is may be called, in lower case. */
    private static final List<String> PLACES = List.of("location", "place", "where", "whereabouts");
    /** What she set in the turn ({@code Map<String, String>}). */
    private static final String SET = "spicychat.categories";

    public static final String SET_CATEGORY = "set_category";
    private static final String CATEGORY = "category";
    private static final String TEXT = "value";

    /** A category and what it is filled with now, null while it is open. */
    public record Filled(String name, String about, String text) {
    }

    @Autowired
    private ChatService chatService;
    @Autowired
    private ChatMessageService chatMessageService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private PersonaGroupService personaGroupService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;
    @Autowired
    private GroupPrompts groupPrompts;
    @Autowired
    @Lazy
    private SummarizerService summarizerService;
    @Autowired
    private SummaryService summaryService;
    @Autowired
    private CategoryStore store;
    @Autowired
    private Schedules schedules;

    private final ObjectMapper jackson = new ObjectMapper();

    private Map<String, World.Value> categories(Joi joi, Conversation conversation) throws Exception {
        PersonaCard card = personaCardService.of(joi);
        GroupMember member = conversation == null ? null : groupChatService.of(conversation);
        return categories(personaGroupService.world(member != null ? groupPrompts.worldOf(member, card) : card == null ? null : card.getGroup()), card);
    }

    /** Those of the world, by the name in lower case. One who lives by a schedule always has one for where she is, which the schedule fills in. */
    private static Map<String, World.Value> categories(World world, PersonaCard card) {
        if (!Schedules.scheduled(card) || place(world.categories()) != null) {
            return world.categories();
        }
        Map<String, World.Value> all = new LinkedHashMap<>();
        all.put(PLACES.getFirst(), new World.Value("Location", "where you are right now", null));
        all.putAll(world.categories());
        return all;
    }

    /** The key of the category that says where she is, null for none. */
    private static String place(Map<String, World.Value> categories) {
        return PLACES.stream().filter(categories::containsKey).findFirst().orElse(null);
    }

    private static String key(String category) {
        return StringUtils.normalizeSpace(StringUtils.defaultString(category)).toLowerCase(Locale.ROOT);
    }

    // --- she fills one in ---

    @Override
    public int order() {
        return ORDER;
    }

    @Override
    public void collect(TurnControllerEvent event) throws Exception {
        if (event.getInput() == null || event.getInput().conversation() == null) {
            return;
        }
        Map<String, World.Value> categories = categories(event.getJoi(), event.getInput().conversation());
        if (categories.isEmpty()) {
            return;
        }
        Map<String, String> set = Collections.synchronizedMap(new LinkedHashMap<>());
        event.getProperties().put(SET, set);
        ObjectNode schema = jackson.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        properties.putObject(CATEGORY).put("type", "string").put("description", "The name of the category, as your list has it.");
        properties.putObject(TEXT).put("type", "string").put("description", "How it stands now, in a few words or one short sentence. Empty makes it open again.");
        schema.putArray("required").add(CATEGORY).add(TEXT);
        event.setFunctions(event.getFunctions().and(FunctionSet.bind(List.of(FunctionDefinition.dynamic(SET_CATEGORY,
                "Sets how one of the things that change stands with you now, such as where you are. Call it when you settle it for the first time and whenever "
                        + "it changes, in the same answer as your words.", schema,
                (continuation, arguments) -> {
                    String category = arguments == null || arguments.get(CATEGORY) == null ? "" : arguments.get(CATEGORY).toString();
                    String text = StringUtils.normalizeSpace(arguments == null || arguments.get(TEXT) == null ? "" : arguments.get(TEXT).toString());
                    World.Value known = categories.get(key(category));
                    if (known == null) {
                        continuation.fail("There is no such category, only: " + categories.values().stream().map(World.Value::name).collect(Collectors.joining(", ")));
                    } else if (text.length() > LONGEST) {
                        continuation.fail("That is too long: one short sentence.");
                    } else {
                        set.put(known.name(), text);
                        continuation.complete("Set.");
                    }
                })), this)));
        // it stays in her history: that is where she knows it from
        TurnProperties.keep(event.getProperties(), List.of(SET_CATEGORY));
    }

    @Override
    public boolean noAnswer(String function) {
        return SET_CATEGORY.equals(function);
    }

    @Override
    public void afterPropertiesSet() {
        // a turn that is not stored set nothing
        chatService.addEventListener(TurnEvents.AFTER_STORE, (event, chain) -> {
            try {
                if (event.getProperties().get(SET) instanceof Map<?, ?> set && !set.isEmpty()) {
                    ChatMessage message = event.getMessage();
                    long now = AppClock.now().getTime();
                    store.add(event.getInput().conversation(), set.entrySet().stream()
                            .map(one -> new CategoryValue((String) one.getKey(), (String) one.getValue(), now, message.getId())).toList());
                }
            } catch (Exception e) {
                log.warn("What a persona set could not be kept: {}", e.getMessage(), e);
            }
            chain.next();
        });
        chatService.addEventListener(TurnEvents.AFTER_PREPARE_PAYLOAD, (event, chain) -> {
            try {
                tellHer(event);
            } catch (Exception e) {
                log.warn("A persona could not be told how her categories stand: {}", e.getMessage(), e);
            }
            chain.next();
        });
    }

    // --- how they stand ---

    /** The categories for her system prompt, a line each; null when she has none. */
    public static String names(World world, PersonaCard card) {
        Map<String, World.Value> categories = categories(world, card);
        return categories.isEmpty() ? null
                : categories.values().stream().map(one -> "- " + one.name() + (one.text().isEmpty() ? "" : ": " + one.text())).collect(Collectors.joining("\n"));
    }

    /** What counts of each category, by its key: the last that was written, once the days that are over were taken out. */
    private Map<String, CategoryValue> current(Joi joi, Conversation conversation) throws Exception {
        List<CategoryValue> all = store.of(conversation);
        if (all.isEmpty()) {
            return Map.of();
        }
        long over = over(joi, conversation);
        if (all.stream().anyMatch(one -> one.getSince() < over)) {
            store.purge(conversation, over);
        }
        Map<String, CategoryValue> current = new LinkedHashMap<>();
        all.stream().filter(one -> one.getSince() >= over).forEach(one -> current.put(key(one.getCategory()), one));
        return current;
    }

    /** The end of the last day that is summarized as a whole, 0 for none and while the chat has not rested. A part of a day does not count. */
    private long over(Joi joi, Conversation conversation) throws Exception {
        List<ChatMessage> last = chatMessageService.findLatestExchanges(joi, conversation, 1);
        if (!last.isEmpty()) {
            Date end = last.getFirst().getResponseEnd() != null ? last.getFirst().getResponseEnd() : last.getFirst().getSentAt();
            if (end.toInstant().plus(REST).isAfter(AppClock.now().toInstant())) {
                return 0;
            }
        }
        return summaryService.findAllOf(joi, conversation).stream().filter(summary -> !summary.isPartial()).map(Summary::getCoverTo).mapToLong(Date::getTime).max().orElse(0);
    }

    /** For the page: every category of her world with what it is filled with in the chat. */
    public List<Filled> filled(Joi joi, Conversation conversation) throws Exception {
        Map<String, World.Value> categories = categories(joi, conversation);
        Map<String, CategoryValue> current = new LinkedHashMap<>(current(joi, conversation));
        // as it will be when the user writes now
        CategoryValue planned = planned(joi, conversation, categories, current);
        if (planned != null) {
            current.put(key(planned.getCategory()), planned);
        }
        List<Filled> filled = new ArrayList<>();
        categories.forEach((key, category) -> {
            CategoryValue value = current.get(key);
            filled.add(new Filled(category.name(), category.text(), value == null ? null : StringUtils.trimToNull(value.getText())));
        });
        return filled;
    }

    /** Where her schedule puts her when a talk starts now, null when that stays as it is. */
    private CategoryValue planned(Joi joi, Conversation conversation, Map<String, World.Value> categories, Map<String, CategoryValue> current) throws Exception {
        String place = conversation == null ? null : place(categories);
        return place == null ? null : schedules.place(joi, conversation, categories.get(place).name(), current.get(place));
    }

    /** The user fills one in, or makes it open again with nothing. She is told with their next message. */
    public void change(Conversation conversation, String category, String text) throws Exception {
        store.add(conversation, List.of(new CategoryValue(category, StringUtils.abbreviate(StringUtils.normalizeSpace(StringUtils.defaultString(text)), LONGEST),
                AppClock.now().getTime(), null)));
    }

    private static String line(String name, CategoryValue value) {
        return "- " + name + ": " + StringUtils.defaultIfBlank(value.getText(), "(open again)");
    }

    /** What her history does not say goes after the words of this message, and is kept with them: her prompts stay the same. */
    private void tellHer(TurnControllerEvent event) throws Exception {
        Conversation conversation = event.getInput().conversation();
        if (conversation == null || event.getPayload().isEmpty()) {
            return;
        }
        Joi joi = event.getJoi();
        Map<String, World.Value> categories = categories(joi, conversation);
        Map<String, CategoryValue> current = current(joi, conversation);
        CategoryValue planned = planned(joi, conversation, categories, current);
        if (planned != null) {
            store.add(conversation, List.of(planned));
            current = current(joi, conversation);
        }
        if (current.isEmpty()) {
            return;
        }
        List<ChatMessage> history = chatMessageService.findLatestExchangesSince(joi, conversation, summarizerService.coveredUpTo(joi, conversation), LOOKED_AT);
        Set<Long> read = history.stream().map(ChatMessage::getId).collect(Collectors.toSet());
        List<String> lines = new ArrayList<>();
        Map<String, CategoryValue> stands = current;
        categories.forEach((key, category) -> {
            CategoryValue value = stands.get(key);
            if (value == null || value.getMessage() != null && read.contains(value.getMessage())) {
                return;
            }
            String line = line(category.name(), value);
            if (history.stream().noneMatch(message -> message.getSentAt().getTime() >= value.getSince() && StringUtils.contains(message.getAddition(), line))) {
                lines.add(line);
            }
        });
        if (lines.isEmpty()) {
            return;
        }
        CategoryNoteTemplateData data = new CategoryNoteTemplateData();
        data.setValues(String.join("\n", lines));
        String told = personaService.render(joi, SpicyPromptField.CATEGORY_NOTE, data).strip();
        if (told.isEmpty()) {
            return;
        }
        LLMChatMessage said = event.getPayload().getLast();
        said.setContent(StringUtils.isBlank(said.getContent()) ? told : said.getContent() + "\n" + told);
        event.getProperties().merge(TurnProperties.ADDITION, told, (earlier, more) -> earlier + "\n" + more);
    }
}
