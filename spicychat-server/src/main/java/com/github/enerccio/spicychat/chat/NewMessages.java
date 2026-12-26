package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.joi.domain.chat.turn.TurnEvents;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.spicychat.domain.model.GroupChat;
import com.github.enerccio.spicychat.domain.model.GroupLine;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/** Tells the open pages of a user what the personas write, in whichever chat. */
public class NewMessages implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(NewMessages.class);

    /**
     * What a persona wrote.
     *
     * @param chat  the uuid of the private or group chat
     * @param who   her name
     * @param where the name of the group chat, null in a private one
     * @param woke  whether she wrote on her own
     */
    public record NewMessage(String chat, String who, String where, String text, boolean woke) {
    }

    @Autowired
    @Lazy
    private ChatService chatService;
    @Autowired
    @Lazy
    private PrivateChatService privateChatService;
    @Autowired
    private JoiService joiService;

    private final Map<Long, List<Consumer<NewMessage>>> watchers = new ConcurrentHashMap<>();

    @Override
    public void afterPropertiesSet() {
        chatService.addEventListener(TurnEvents.AFTER_STORE, (event, chain) -> {
            Conversation conversation = event.getInput().conversation();
            if (conversation != null && PrivateChatService.KIND.equals(conversation.getKind()) && StringUtils.isNotBlank(event.getMessage().getResponse())) {
                PrivateChat chat = privateChatService.of(conversation);
                if (chat != null) {
                    tell(chat.getOwner().getId(), new NewMessage(chat.getUuid(), joiService.name(event.getJoi()), null, event.getMessage().getResponse(),
                            Wakes.KIND.equals(event.getInput().eventKind())));
                }
            }
            chain.next();
        });
    }

    /** The persona said a line in a group chat. */
    void said(GroupChat chat, GroupLine line) {
        if (StringUtils.isNotBlank(line.getText())) {
            tell(chat.getOwner().getId(), new NewMessage(chat.getUuid(), line.getName(), chat.getName(), line.getText(), Boolean.TRUE.equals(line.getWoke())));
        }
    }

    private void tell(Long user, NewMessage message) {
        for (Consumer<NewMessage> watcher : watchers.getOrDefault(user, List.of())) {
            try {
                watcher.accept(message);
            } catch (Exception e) {
                log.debug("A page could not be told of a message", e);
            }
        }
    }

    /** Calls the watcher, on any thread, with what the personas of the user write from now on. */
    public Registration watch(Long user, Consumer<NewMessage> watcher) {
        List<Consumer<NewMessage>> list = watchers.computeIfAbsent(user, _ -> new CopyOnWriteArrayList<>());
        list.add(watcher);
        return () -> list.remove(watcher);
    }
}
