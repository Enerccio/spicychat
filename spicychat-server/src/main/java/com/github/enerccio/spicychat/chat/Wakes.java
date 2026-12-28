package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnEvents;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.bound.ApiRequestAttributes;
import com.github.enerccio.llm.commons.bound.SessionPoint;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.utils.AppClock;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.templates.WakeTemplateData;
import com.github.enerccio.spicychat.video.VideoChats;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.random.RandomGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * Has the personas write on their own. Each chat keeps when that is next ({@code WakesUp.wakesAt}): a random time between its shortest and longest
 * wait, rolled anew when the user writes. One timer looks for those whose time has come; what was due while the server was down is one of them,
 * once. The next time is stored before the turn starts, so that no restart lets a persona write twice.
 */
public class Wakes implements InitializingBean, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(Wakes.class);

    /** The kind of the event she is told, and her message is stored with. */
    public static final String KIND = "wake";
    /** How often the timer looks, in seconds (a system property); 0 for never: the tests look themselves. */
    public static final String CHECK_PROPERTY = "spicychat.wakes.check-seconds";
    /** How far back in a private chat the messages without an answer are counted. */
    private static final int LOOK_BACK = 50;

    @Autowired
    private WakeStore wakeStore;
    @Autowired
    @Lazy
    private ChatService chatService;
    @Autowired
    @Lazy
    private PrivateChatService privateChatService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;
    @Autowired
    @Lazy
    private GroupTalk groupTalk;
    @Autowired
    @Lazy
    private VideoChats videoChats;
    @Autowired
    private ChatMessageService chatMessageService;
    @Autowired
    private JoiService joiService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private UserService userService;

    /** Whether nobody wrote to her before it: she was woken, or answers an emoji. */
    public static boolean onHerOwn(ChatMessage message) {
        return KIND.equals(message.getEventKind()) || ReactionAnswers.KIND.equals(message.getEventKind());
    }

    private volatile RandomGenerator random = RandomGenerator.getDefault();
    private ScheduledExecutorService timer;

    /** For tests. */
    public void setRandom(RandomGenerator random) {
        this.random = random;
    }

    @Override
    public void afterPropertiesSet() {
        chatService.addEventListener(TurnEvents.AFTER_STORE, (event, chain) -> {
            Conversation conversation = event.getInput().conversation();
            if (!event.getInput().isEvent() && conversation != null && PrivateChatService.KIND.equals(conversation.getKind())) {
                PrivateChat chat = privateChatService.of(conversation);
                if (chat != null) {
                    roll(chat);
                }
            }
            chain.next();
        });
        int seconds = Integer.getInteger(CHECK_PROPERTY, 30);
        if (seconds > 0) {
            timer = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("persona-wakes").daemon().factory());
            timer.scheduleWithFixedDelay(this::checkQuietly, seconds, seconds, TimeUnit.SECONDS);
        }
    }

    @Override
    public void destroy() {
        if (timer != null) {
            timer.shutdownNow();
        }
    }

    // --- the settings ---

    public WakeSettings settings(WakesUp chat) throws Exception {
        return WakeSettings.of(wakeStore.find(chat).getWakes());
    }

    /** @throws IllegalArgumentException with what is wrong */
    public synchronized void save(WakesUp chat, WakeSettings settings) throws Exception {
        String json = settings.check().toJson();
        wakeStore.keep(chat, json, next(chat, settings));
    }

    /** The user wrote, or something was taken back: the wait begins anew. */
    public synchronized void roll(WakesUp chat) {
        try {
            WakesUp stored = wakeStore.find(chat);
            WakeSettings settings = WakeSettings.of(stored.getWakes());
            if (settings.on() || stored.getWakesAt() != null) {
                wakeStore.keep(stored, stored.getWakes(), next(stored, settings));
            }
        } catch (Exception e) {
            // what was said counts, not when she writes next
            log.warn("The next time a persona writes could not be set: {}", e.getMessage(), e);
        }
    }

    /** Null when nobody writes until the user does. */
    private Instant next(WakesUp chat, WakeSettings settings) throws Exception {
        return !settings.on() || unanswered(chat) >= settings.most() ? null : WakeRules.next(settings, AppClock.now().toInstant(), random);
    }

    /** How many times someone was woken since the user last wrote; staying silent counts, so that an empty chat comes to rest. */
    int unanswered(WakesUp chat) throws Exception {
        int count = 0;
        if (chat instanceof GroupChat group) {
            GroupLine last = groupChatService.findLastOfUser(group);
            for (GroupLine line : last == null ? groupChatService.findLatest(group, LOOK_BACK) : groupChatService.findAfter(last)) {
                count += Boolean.TRUE.equals(line.getWoke()) ? 1 : 0;
            }
            return count;
        }
        Conversation conversation = ((PrivateChat) chat).getConversation();
        for (ChatMessage message : chatMessageService.findLatest(conversation.getJoi(), conversation, LOOK_BACK).reversed()) {
            if (message.getType() == ChatMessageType.USER) {
                break;
            }
            count += KIND.equals(message.getEventKind()) ? 1 : 0;
        }
        return count;
    }

    // --- when the time has come ---

    private void checkQuietly() {
        try {
            check();
        } catch (Throwable e) {
            log.warn("The personas who write on their own could not be looked for: {}", e.getMessage(), e);
        }
    }

    /** Wakes those whose time has come. @return done when each of them has begun or was passed over; a private one when she has written */
    public CompletableFuture<Void> check() throws Exception {
        List<CompletableFuture<Void>> running = new ArrayList<>();
        for (WakeStore.Due due : wakeStore.findDue()) {
            CompletableFuture<Void> done = new CompletableFuture<>();
            running.add(done);
            Thread.ofVirtual().name("persona-wake").start(() -> {
                try {
                    User owner = userService.find(due.owner());
                    try (ApiRequestAttributes attributes = new ApiRequestAttributes(owner, new SessionPoint()); InRequestScope _ = new InRequestScope(attributes)) {
                        wake(due);
                    }
                } catch (Throwable e) {
                    log.warn("A persona could not write on her own: {}", e.getMessage(), e);
                } finally {
                    done.complete(null);
                }
            });
        }
        return CompletableFuture.allOf(running.toArray(CompletableFuture[]::new));
    }

    private void wake(WakeStore.Due due) throws Exception {
        WakesUp chat = due.group() ? groupChatService.findForUser(due.uuid()) : privateChatService.findForUser(due.uuid());
        if (chat == null || !begin(chat)) {
            return;
        }
        if (chat instanceof GroupChat group) {
            groupTalk.wake(group);
            return;
        }
        Conversation conversation = ((PrivateChat) chat).getConversation();
        Joi joi = joiService.find(conversation.getJoi().getId());
        if (!chatService.busy(joi, conversation)) {
            TurnInput input = new TurnInput(note(joi, chat), null, false, false, KIND).in(conversation);
            // heard when her video is open
            videoChats.chat(joi, input).get();
        }
    }

    /** Whether someone writes now. The next time is stored first. */
    private synchronized boolean begin(WakesUp chat) throws Exception {
        WakesUp stored = wakeStore.find(chat);
        WakeSettings settings = WakeSettings.of(stored.getWakes());
        Instant now = AppClock.now().toInstant();
        if (stored.getWakesAt() == null || stored.getWakesAt().toInstant().isAfter(now)) {
            return false;
        }
        if (settings.on() && WakeRules.quiet(settings, now)) {
            // it was due while the server was down
            wakeStore.keep(stored, stored.getWakes(), WakeRules.awake(settings, now, random));
            return false;
        }
        Instant next = next(stored, settings);
        wakeStore.keep(stored, stored.getWakes(), next);
        return next != null;
    }

    /** What she is told when she is woken. */
    String note(Joi joi, WakesUp chat) throws Exception {
        WakeTemplateData data = new WakeTemplateData();
        Date last;
        if (chat instanceof GroupChat group) {
            data.talkingTo(group.getProfile().getName());
            data.setChat(group.getName());
            last = groupChatService.findLatest(group, 1).stream().map(GroupLine::getSentAt).findFirst().orElse(null);
        } else {
            PrivateChat mine = (PrivateChat) chat;
            data.talkingTo(mine.getProfile().getName());
            last = chatMessageService.findLatest(joi, mine.getConversation(), 1).stream().map(ChatMessage::getSentAt).findFirst().orElse(null);
        }
        data.setPassed(last == null ? null : WakeRules.words(Duration.between(last.toInstant(), AppClock.now().toInstant())));
        data.setWaiting(unanswered(chat) > 0 ? "yes" : null);
        return personaService.render(joi, SpicyPromptField.WAKE, data).strip();
    }
}
