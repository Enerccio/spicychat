package com.github.enerccio.spicychat.push;

import com.github.enerccio.joi.domain.service.JoiAppSettingsService;
import com.github.enerccio.llm.commons.bound.ApiRequestAttributes;
import com.github.enerccio.llm.commons.bound.SessionPoint;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.spicychat.api.ApiRecords.PushText;
import com.github.enerccio.spicychat.chat.NewMessages;
import com.github.enerccio.spicychat.chat.NewMessages.NewMessage;
import com.github.enerccio.spicychat.domain.model.GroupChat;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.PushDevice;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * Tells the phones of a user what the personas write. It waits a moment first: a message that a page or a phone has shown by then is not pushed. Who wrote
 * and the words are encrypted with a key only the phone has, so Apple passes them on without reading them.
 */
public class Pusher implements InitializingBean, DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(Pusher.class);
    private static final long WAIT_MS = 4000;
    /** Apple takes 4 KB: these characters fit in any script. */
    private static final int LONGEST = 300;

    @Autowired
    private NewMessages newMessages;
    @Autowired
    @Lazy
    private PushDevices pushDevices;
    @Autowired
    private Apns apns;
    @Autowired
    private JoiAppSettingsService appSettingsService;
    @Autowired
    @Lazy
    private PrivateChatService privateChatService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;
    @Autowired
    private UserService userService;
    @Autowired
    private InferenceServices inferenceServices;

    private final Gson gson = new Gson();

    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().name("push").daemon().factory());
    private volatile long wait = WAIT_MS;

    /** For tests. */
    public void setWait(long ms) {
        wait = ms;
    }

    @Override
    public void afterPropertiesSet() {
        newMessages.watchAll((user, message) -> timer.schedule(() -> Thread.ofVirtual().name("push").start(() -> push(user, message)), wait, TimeUnit.MILLISECONDS));
    }

    private void push(Long user, NewMessage message) {
        try {
            User owner = userService.find(user);
            if (owner == null) {
                return;
            }
            try (ApiRequestAttributes attributes = new ApiRequestAttributes(owner, new SessionPoint()); InRequestScope _ = new InRequestScope(attributes)) {
                PushSettings settings = PushDevices.settings(appSettingsService);
                if (!settings.complete()) {
                    return;
                }
                List<PushDevice> devices = pushDevices.findPaired(user).stream()
                        .filter(device -> !Boolean.FALSE.equals(message.woke() ? device.getWakes() : device.getReplies())).toList();
                if (devices.isEmpty() || !unread(message)) {
                    return;
                }
                JsonObject payload = payload(message);
                for (PushDevice device : devices) {
                    String sealed = sealed(device, message);
                    if (sealed != null) {
                        payload.addProperty("text", sealed);
                    }
                    send(settings, device, message.chat(), gson.toJson(payload));
                    payload.remove("text");
                }
            }
        } catch (Exception e) {
            log.warn("The phones of a user could not be told of a message: {}", e.getMessage(), e);
        }
    }

    private void send(PushSettings settings, PushDevice device, String chat, String payload) throws Exception {
        try {
            Apns.Answer answer = apns.send(settings, device.getToken(), Boolean.TRUE.equals(device.getSandbox()), chat, payload);
            if (answer.result() == Apns.Result.GONE) {
                log.info("A phone is not told any more: {}", answer.reason());
                pushDevices.drop(device);
            } else if (answer.result() == Apns.Result.REFUSED) {
                log.warn("Apple did not take a push: {}", answer.reason());
            }
        } catch (java.io.IOException e) {
            log.warn("Apple's push server could not be reached: {}", e.getMessage());
        }
    }

    /** Whether nobody has seen it yet. */
    private boolean unread(NewMessage message) throws Exception {
        PrivateChat chat = privateChatService.findForUser(message.chat());
        if (chat != null) {
            return !chat.isDeleted() && chat.getReadAt().getTime() < message.at();
        }
        GroupChat group = groupChatService.findForUser(message.chat());
        return group != null && !group.isDeleted() && group.getReadAt().getTime() < message.at();
    }

    /** What can be read on the way: that somebody wrote, the id of the chat, and how many messages are unread. */
    private JsonObject payload(NewMessage message) throws Exception {
        long unread = privateChatService.countUnread().values().stream().mapToLong(Long::longValue).sum()
                + groupChatService.countUnread().values().stream().mapToLong(Long::longValue).sum();
        JsonObject alert = new JsonObject();
        alert.addProperty("title", "SpicyChat");
        alert.addProperty("loc-key", "NEW_MESSAGE");
        JsonObject aps = new JsonObject();
        aps.add("alert", alert);
        aps.addProperty("sound", "default");
        aps.addProperty("badge", unread);
        aps.addProperty("mutable-content", 1);
        aps.addProperty("thread-id", message.chat());
        JsonObject payload = new JsonObject();
        payload.add("aps", aps);
        payload.addProperty("chat", message.chat());
        return payload;
    }

    /** What only the phone can read: who wrote and the start of the words. */
    private String sealed(PushDevice device, NewMessage message) throws Exception {
        String key = device.getProtectedKey() == null ? null : inferenceServices.revealSecret(device.getProtectedKey());
        if (key == null) {
            return null;
        }
        String words = StringUtils.abbreviate(StringUtils.normalizeSpace(StringUtils.defaultString(message.text()).replaceAll("[*_`#>]", "")), LONGEST);
        return PushCipher.encrypt(key, gson.toJson(new PushText(message.where() == null ? message.who() : message.who() + " · " + message.where(), words)));
    }

    @Override
    public void destroy() {
        timer.shutdownNow();
    }
}
