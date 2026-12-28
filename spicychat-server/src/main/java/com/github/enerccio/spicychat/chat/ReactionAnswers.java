package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.llm.commons.bound.ApiRequestAttributes;
import com.github.enerccio.llm.commons.bound.SessionPoint;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.spicychat.domain.model.ChatFeature;
import com.github.enerccio.spicychat.domain.model.GroupChat;
import com.github.enerccio.spicychat.domain.model.GroupLine;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.WakesUp;
import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.video.VideoChats;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * Has a persona answer the emoji the user tagged her message with, when the user writes nothing for a while. What waits is only in memory: after a
 * restart she is told with the next message, as {@link Reactions} does it anyway.
 */
public class ReactionAnswers implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(ReactionAnswers.class);

    /** The kind of the event her answer in a private chat is stored with. */
    public static final String KIND = "reaction";
    /** How long she waits for words of the user, in seconds (a system property); 0 for never: the tests ask themselves. */
    public static final String WAIT_PROPERTY = "spicychat.reactions.answer-seconds";
    /** How soon it is tried again while somebody writes in the chat, and how often. */
    private static final Duration BUSY = Duration.ofSeconds(5);
    private static final int TRIES = 120;

    @Autowired
    @Lazy
    private Reactions reactions;
    @Autowired
    @Lazy
    private ChatService chatService;
    @Autowired
    @Lazy
    private VideoChats videoChats;
    @Autowired
    @Lazy
    private GroupTalk groupTalk;
    @Autowired
    @Lazy
    private Wakes wakes;
    @Autowired
    @Lazy
    private PrivateChatService privateChatService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;
    @Autowired
    @Lazy
    private ChatMediumService chatMediumService;
    @Autowired
    private JoiService joiService;
    @Autowired
    private UserService userService;

    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("reaction-answers").daemon().factory());
    /** What waits, by the id of the persona's conversation. */
    private final Map<Long, Future<?>> waiting = new ConcurrentHashMap<>();
    private volatile Duration wait = Duration.ofSeconds(Integer.getInteger(WAIT_PROPERTY, 60));

    /** For tests. */
    public void setWait(Duration wait) {
        this.wait = wait;
    }

    @Override
    public void destroy() {
        timer.shutdownNow();
    }

    /** The user tagged something she said in the conversation, or took it back: the wait begins anew. */
    void reacted(WakesUp chat, Conversation conversation) {
        if (wait.isPositive()) {
            later(chat.getUuid(), chat instanceof GroupChat, chat.getOwner().getId(), conversation.getId(), wait, TRIES);
        }
    }

    private void later(String chat, boolean group, Long owner, Long conversation, Duration in, int tries) {
        waiting.compute(conversation, (_, earlier) -> {
            if (earlier != null) {
                earlier.cancel(false);
            }
            return timer.schedule(() -> Thread.ofVirtual().name("reaction-answer").start(() -> {
                waiting.remove(conversation);
                try {
                    User user = userService.find(owner);
                    boolean busy;
                    try (ApiRequestAttributes attributes = new ApiRequestAttributes(user, new SessionPoint()); InRequestScope _ = new InRequestScope(attributes)) {
                        WakesUp stored = group ? groupChatService.findForUser(chat) : privateChatService.findForUser(chat);
                        busy = stored != null && !answer(stored, conversation);
                    }
                    // tagged again meanwhile: that wait counts
                    if (busy && tries > 0 && !waiting.containsKey(conversation)) {
                        later(chat, group, owner, conversation, BUSY, tries - 1);
                    }
                } catch (Throwable e) {
                    log.warn("A persona could not answer a reaction: {}", e.getMessage(), e);
                }
            }), in.toMillis(), TimeUnit.MILLISECONDS);
        });
    }

    /**
     * Has her answer what she was not told of yet, unless the user wrote since. In a private chat it returns when she has written.
     *
     * @param conversation the id of hers in the chat
     * @return false when somebody writes in the chat just now
     */
    public boolean answer(WakesUp chat, Long conversation) throws Exception {
        if (chat instanceof GroupChat group) {
            GroupMember member = groupChatService.present(group).stream().filter(one -> one.getConversation().getId().equals(conversation)).findFirst().orElse(null);
            if (member == null || !chatMediumService.has(member.getConversation(), ChatFeature.REACTIONS)) {
                return true;
            }
            if (groupTalk.busy(group)) {
                return false;
            }
            // who was asked then knows of it, or it is told her with her next turn
            GroupLine last = groupChatService.findLastOfUser(group);
            if (reactions.untold(member.getConversation().getJoi(), member.getConversation()).stream().noneMatch(tag -> last == null || tag.at() > last.getSentAt().getTime())) {
                return true;
            }
            wakes.roll(group);
            return groupTalk.answerReaction(member);
        }
        Conversation mine = ((PrivateChat) chat).getConversation();
        if (!chatMediumService.has(mine, ChatFeature.REACTIONS)) {
            return true;
        }
        Joi joi = joiService.find(mine.getJoi().getId());
        if (chatService.busy(joi, mine)) {
            return false;
        }
        String told = reactions.toAnswer(joi, mine);
        if (told != null) {
            wakes.roll(chat);
            // heard when her video is open
            videoChats.chat(joi, new TurnInput(told, null, false, false, KIND).in(mine)).get();
        }
        return true;
    }
}
