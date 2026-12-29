package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent;
import com.github.enerccio.joi.domain.chat.turn.TurnEvents;
import com.github.enerccio.joi.domain.chat.turn.TurnProperties;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.persona.MoodRules;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.ConversationService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.utils.AppClock;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.domain.model.CategoryValue;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.ScheduleEntry;
import com.github.enerccio.spicychat.domain.schedule.Timetable;
import com.github.enerccio.spicychat.domain.schedule.Timetable.Occurrence;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.templates.ClockNoteTemplateData;
import com.github.enerccio.spicychat.domain.templates.ScheduleNoteTemplateData;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

import java.time.DateTimeException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * The week a persona lives by and the real time where she is, when the user has set them up. She is told of both after the words of a message, which
 * keeps it; her system prompt has only what stays the same.
 * <p>
 * What she is told of her schedule follows from the time of the message before alone: at the start of a talk what is planned for the day, and during
 * it once what begins soon, what begins and what is over. So a message that is taken back is told again.
 * <p>
 * It also says when her mood is rolled anew, and which moods what she does by the schedule leaves.
 */
public class Schedules implements InitializingBean, MoodRules {

    private static final Logger log = LoggerFactory.getLogger(Schedules.class);

    /** How long before something begins she is told of it. */
    static final Duration AHEAD = Duration.ofMinutes(30);
    /** How many messages back the last one that was said is looked for. */
    private static final int LOOKED_AT = 50;
    /** How long nobody talked with her, in any of her chats, before the next message rolls her mood anew. */
    static final Duration MOOD_REST = Duration.ofHours(2);

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
    private static final DateTimeFormatter LOCAL = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy, HH:mm", Locale.ENGLISH);

    @Autowired
    private ChatService chatService;
    @Autowired
    private ChatMessageService chatMessageService;
    @Autowired
    private ConversationService conversationService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    @Lazy
    private PrivateChatService privateChatService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;
    @Autowired
    private CardTexts cardTexts;

    /** The zone the user gave the persona, null for none. */
    public static ZoneId zone(PersonaCard card) {
        return card == null ? null : zone(card.getTimeZone());
    }

    private static ZoneId zone(String id) {
        try {
            return StringUtils.isBlank(id) ? null : ZoneId.of(id);
        } catch (DateTimeException e) {
            return null;
        }
    }

    private static Timetable stored(PersonaCard card) {
        ZoneId zone = zone(card.getScheduleZone());
        return new Timetable(card.getSchedule(), zone == null ? AppClock.INSTANCE.getZone() : zone);
    }

    /** Her week as the user reads and writes it: in the time of her zone, without one in that of the server. */
    public static List<ScheduleEntry> written(PersonaCard card) {
        return Objects.equals(card.getScheduleZone(), card.getTimeZone()) ? card.getSchedule() : stored(card).in(told(card), AppClock.now().toInstant());
    }

    /** Null when the persona lives by none. */
    private static Timetable timetable(PersonaCard card) {
        return card == null || !card.isScheduled() || card.getSchedule().isEmpty() ? null : stored(card);
    }

    public static boolean scheduled(PersonaCard card) {
        return timetable(card) != null;
    }

    /** What her schedule says she does now and where, in one line for the user; null for nothing. */
    public static String now(PersonaCard card, String name) {
        Timetable timetable = timetable(card);
        Timetable.Occurrence now = timetable == null ? null : timetable.at(AppClock.now().toInstant());
        if (now == null) {
            return null;
        }
        String where = now.entry().getWhere();
        return (now.entry().getWhat() + (StringUtils.isBlank(where) ? "" : " · " + where)).replace("{{char}}", name).replace("{{user}}", "you");
    }

    /** The zone of the times she and the user read: hers, or that of the server. */
    public static ZoneId told(PersonaCard card) {
        ZoneId own = zone(card);
        return own == null ? AppClock.INSTANCE.getZone() : own;
    }

    /** Her whole week for her system prompt, where she is; null without a zone of her own: then she knows no days of the week. */
    public static String week(PersonaCard card) {
        Timetable timetable = timetable(card);
        ZoneId own = zone(card);
        return timetable == null || own == null ? null : Timetable.text(timetable.in(own, AppClock.now().toInstant()));
    }

    /** As the persona reads it in the chat: with the names in its texts. */
    private Timetable timetable(PersonaCard card, Joi joi, String user) throws Exception {
        Timetable written = timetable(card);
        if (written == null) {
            return null;
        }
        List<ScheduleEntry> entries = new ArrayList<>();
        for (ScheduleEntry one : written.entries()) {
            entries.add(new ScheduleEntry(one.getDays(), one.getFrom(), one.getUntil(), StringUtils.defaultString(cardTexts.render(one.getWhat(), joi, user)),
                    cardTexts.render(one.getWhere(), joi, user)));
        }
        return new Timetable(entries, written.zone());
    }

    private String user(Conversation conversation) throws Exception {
        PrivateChat chat = privateChatService.of(conversation);
        if (chat != null) {
            return chat.getProfile().getName();
        }
        GroupMember member = groupChatService.of(conversation);
        return member == null ? personaService.userName() : member.getChat().getProfile().getName();
    }

    // --- the talk ---

    /** The last message that was said in the chat; the one a chat starts with does not count. */
    private ChatMessage last(Joi joi, Conversation conversation) throws Exception {
        return chatMessageService.findLatest(joi, conversation, LOOKED_AT).reversed().stream()
                .filter(message -> message.getType() != ChatMessageType.LOG && !PrivateChatService.FIRST_MESSAGE.equals(message.getEventKind())).findFirst().orElse(null);
    }

    /** Whether a message now starts a new talk. */
    private static boolean rested(ChatMessage last, Instant now) {
        return last == null || end(last).plus(Categories.REST).isBefore(now);
    }

    private static Instant end(ChatMessage message) {
        return (message.getResponseEnd() == null ? message.getSentAt() : message.getResponseEnd()).toInstant();
    }

    /**
     * What the schedule makes of where she is, when a talk starts now: where she is by it, open when what was planned meanwhile is over and nothing else is
     * planned. Null when it stays as it is: during a talk she moves by herself.
     *
     * @param category the name of the category that says where she is
     * @param now      how it stands, null when it is open
     */
    CategoryValue place(Joi joi, Conversation conversation, String category, CategoryValue now) throws Exception {
        Timetable timetable = timetable(personaCardService.of(joi), joi, user(conversation));
        Instant moment = AppClock.now().toInstant();
        if (timetable == null || !rested(last(joi, conversation), moment)) {
            return null;
        }
        // from before the message that starts the talk, which was sent a moment ago, and after all that was said before it
        Instant from = moment.minus(Categories.REST);
        Instant since = now == null ? null : Instant.ofEpochMilli(now.getSince());
        Occurrence current = timetable.at(moment);
        if (current != null) {
            // what was written since it began is newer than the plan
            boolean newer = since != null && !since.isBefore(current.start());
            return newer || StringUtils.isBlank(current.entry().getWhere()) && now == null ? null
                    : new CategoryValue(category, StringUtils.defaultString(current.entry().getWhere()),
                    (from.isAfter(current.start()) ? from : current.start()).toEpochMilli(), null);
        }
        boolean over = since != null && StringUtils.isNotBlank(now.getText())
                && timetable.between(since, moment).stream().anyMatch(one -> one.end().isAfter(since) && !one.end().isAfter(moment));
        return over ? new CategoryValue(category, "", from.toEpochMilli(), null) : null;
    }

    // --- her mood ---

    /** When a talk starts after a longer rest. A mood somebody set since the last one stays. */
    @Override
    public boolean rollsAgain(Joi joi) throws Exception {
        ChatMessage last = null;
        for (Conversation conversation : conversationService.findAllOf(joi)) {
            ChatMessage here = last(joi, conversation);
            if (here != null && (last == null || end(here).isAfter(end(last)))) {
                last = here;
            }
        }
        return last != null && !end(last).plus(MOOD_REST).isAfter(AppClock.now().toInstant()) && !joi.getMoodSince().toInstant().isAfter(end(last));
    }

    /** Those of what is going on by her schedule. */
    @Override
    public Map<String, Integer> weights(Joi joi) throws Exception {
        Timetable timetable = timetable(personaCardService.of(joi));
        Occurrence current = timetable == null ? null : timetable.at(AppClock.now().toInstant());
        return current == null ? null : current.entry().getMoods();
    }

    // --- what she is told ---

    @Override
    public void afterPropertiesSet() {
        chatService.addEventListener(TurnEvents.AFTER_PREPARE_PAYLOAD, (event, chain) -> {
            try {
                tellHer(event);
            } catch (Exception e) {
                log.warn("A persona could not be told of her time: {}", e.getMessage(), e);
            }
            chain.next();
        });
    }

    private static String line(Occurrence one, ZoneId zone) {
        return TIME.format(one.start().atZone(zone)) + " to " + TIME.format(one.end().atZone(zone)) + ": " + name(one.entry());
    }

    private static String name(ScheduleEntry entry) {
        return entry.getWhat() + (StringUtils.isBlank(entry.getWhere()) ? "" : " (" + entry.getWhere() + ")");
    }

    private static String lines(List<String> lines) {
        return lines.isEmpty() ? null : String.join("\n", lines);
    }

    /** What is due of the schedule, null for nothing. */
    private static ScheduleNoteTemplateData due(Timetable timetable, ZoneId zone, ChatMessage last, Instant now) {
        ScheduleNoteTemplateData data = new ScheduleNoteTemplateData();
        boolean starts = rested(last, now);
        Instant before = last == null ? Instant.EPOCH : last.getSentAt().toInstant();
        if (starts) {
            LocalDate today = now.atZone(zone).toLocalDate();
            data.setPlan(lines(timetable.between(now, today.plusDays(1).atStartOfDay(zone).toInstant()).stream()
                    .map(one -> "- " + line(one, zone) + (one.at(now) ? " (now)" : "")).toList()));
        } else {
            List<Occurrence> meanwhile = timetable.between(before, now.plusMillis(1));
            data.setOver(lines(meanwhile.stream().filter(one -> !one.end().isAfter(now)).map(one -> name(one.entry())).toList()));
            data.setBegins(lines(meanwhile.stream().filter(one -> one.start().isAfter(before) && one.at(now)).map(one -> line(one, zone)).toList()));
        }
        List<Occurrence> soon = timetable.between(now, now.plus(AHEAD).plusMillis(1)).stream()
                .filter(one -> one.start().isAfter(now) && (starts || one.start().minus(AHEAD).isAfter(before))).toList();
        if (!soon.isEmpty()) {
            // what begins together is told together, the rest when it is next
            Instant first = soon.getFirst().start();
            data.setSoon(lines(soon.stream().filter(one -> one.start().equals(first)).map(one -> line(one, zone)).toList()));
            data.setMinutes(String.valueOf(Duration.between(now, first).plusSeconds(59).toMinutes()));
        }
        return data.getPlan() == null && data.getOver() == null && data.getBegins() == null && data.getSoon() == null ? null : data;
    }

    private void tellHer(TurnControllerEvent event) throws Exception {
        Conversation conversation = event.getInput() == null ? null : event.getInput().conversation();
        if (conversation == null || event.getPayload().isEmpty()) {
            return;
        }
        Joi joi = event.getJoi();
        PersonaCard card = personaCardService.of(joi);
        ZoneId own = zone(card);
        Instant now = AppClock.now().toInstant();
        String user = user(conversation);
        List<String> parts = new ArrayList<>();
        if (own != null) {
            ClockNoteTemplateData data = new ClockNoteTemplateData();
            data.talkingTo(user);
            data.setLocalTime(LOCAL.format(now.atZone(own)));
            parts.add(personaService.render(joi, SpicyPromptField.CLOCK_NOTE, data).strip());
        }
        Timetable timetable = timetable(card, joi, user);
        ScheduleNoteTemplateData due = timetable == null ? null : due(timetable, told(card), last(joi, conversation), now);
        if (due != null) {
            due.talkingTo(user);
            parts.add(personaService.render(joi, SpicyPromptField.SCHEDULE_NOTE, due).strip());
        }
        String told = parts.stream().filter(part -> !part.isEmpty()).collect(Collectors.joining("\n"));
        if (told.isEmpty()) {
            return;
        }
        LLMChatMessage said = event.getPayload().getLast();
        said.setContent(StringUtils.isBlank(said.getContent()) ? told : said.getContent() + "\n" + told);
        event.getProperties().merge(TurnProperties.ADDITION, told, (earlier, more) -> earlier + "\n" + more);
    }
}
