package com.github.enerccio.spicychat.ui;

import com.github.enerccio.llm.commons.domain.service.NotificationService;
import com.github.enerccio.llm.commons.domain.service.NotificationService.Notice;
import com.github.enerccio.llm.commons.domain.service.NotificationService.Source;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.spicychat.chat.NewMessages.NewMessage;
import com.github.enerccio.spicychat.loc.S_L;
import com.vaadin.flow.component.UI;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;

/** The notifications of the browser about what the personas write, for a user who does not look at the page. */
public class MessageNotices implements InitializingBean {

    /** A persona wrote on her own. */
    public static final String WOKE = "spicychat.woke";
    /** A persona answered. */
    public static final String REPLY = "spicychat.reply";
    /** The event of the page when a notification is clicked, with the uuid of the chat. */
    public static final String CLICK = "spicy-notice";
    private static final int BODY = 160;

    @Autowired
    private NotificationService notificationService;
    @Autowired
    private Localization loc;

    /** The chats are what this application tells of, not the runs of the platform. */
    @Override
    public void afterPropertiesSet() {
        List.of(NotificationService.SUMMARY, NotificationService.RESUMMARIZE, NotificationService.HELP_ASSISTANT).forEach(notificationService::unregister);
        notificationService.register("spicychat", new Source(WOKE, () -> loc.getValue(S_L.LABEL_NOTICE_WOKE)));
        notificationService.register("spicychat", new Source(REPLY, () -> loc.getValue(S_L.LABEL_NOTICE_REPLY)));
    }

    /** What the user wants to be told of the message, null for nothing. */
    public Notice notice(NewMessage message) throws Exception {
        if (!notificationService.isEnabled() || !notificationService.getChosen().contains(message.woke() ? WOKE : REPLY)) {
            return null;
        }
        String title = message.where() == null ? message.who() : message.who() + " · " + message.where();
        String body = StringUtils.abbreviate(StringUtils.normalizeSpace(message.text().replaceAll("[*_`#>]", "")), BODY);
        // the next message of a chat takes the place of the one before
        return new Notice(title, body, message.chat());
    }

    /** Shows it when the user chose so and looks at something else. Inside {@code ui.access}. A click on it is the event {@link #CLICK} of the page. */
    public void show(UI ui, NewMessage message) throws Exception {
        Notice notice = notice(message);
        if (notice == null) {
            return;
        }
        ui.getPage().executeJs("""
                var title = $0, body = $1, chat = $2, opener = $3;
                if (!('Notification' in window) || !window.isSecureContext || Notification.permission !== 'granted') { return; }
                if (!document.hidden && document.hasFocus()) { return; }
                try {
                    var notice = new Notification(title, { body: body, tag: chat, renotify: true });
                    notice.onclick = function () {
                        window.focus();
                        notice.close();
                        opener.dispatchEvent(new CustomEvent($4, { detail: chat }));
                    };
                } catch (e) {
                    // browsers on phones only show them through a service worker
                    if (!navigator.serviceWorker) { return; }
                    navigator.serviceWorker.getRegistration().then(function (registration) {
                        if (registration) { registration.showNotification(title, { body: body, tag: chat }); }
                    });
                }
                """, notice.title(), notice.body(), notice.tag(), ui.getElement(), CLICK);
    }
}
