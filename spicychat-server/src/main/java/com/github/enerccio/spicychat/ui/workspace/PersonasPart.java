package com.github.enerccio.spicychat.ui.workspace;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.ui.workspace.WorkspacePart;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.RestorableState;
import com.github.enerccio.llm.commons.ui.widgets.TabDock;
import com.github.enerccio.llm.commons.ui.widgets.TabDockIcon;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.chat.NewMessages;
import com.github.enerccio.spicychat.chat.NewMessages.NewMessage;
import com.github.enerccio.spicychat.domain.model.GroupChat;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.github.enerccio.spicychat.ui.MessageNotices;
import com.github.enerccio.spicychat.ui.chat.ChatView;
import com.github.enerccio.spicychat.ui.chat.GroupChatView;
import com.google.gson.JsonObject;
import com.github.enerccio.llm.commons.bound.ApplicationPoint;
import com.github.enerccio.llm.commons.ui.workspace.BaseWorkspace;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.dom.DomListenerRegistration;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** The first tab of the workspace: the grid of the personas, and the open chats as tabs beside it, which the user puts side by side by dragging. */
@Configurable
public class PersonasPart implements WorkspacePart {

    public static final String KEY = "personas";

    private static final String BROWSE = "browse";
    /** A window narrower than this shows one thing at a time; the stylesheets have the same number. */
    private static final int NARROW = 768;
    private static final String CHAT = "chat:";
    private static final String GROUP_CHAT = "group:";
    /** Where the page keeps that it is told of new messages. */
    private static final String WATCHING = "spicychat.watching";
    private static final String STATE_DOCK = "dock";
    private static final String STATE_CHATS = "chats";
    private static final String STATE_GROUP_CHATS = "groupChats";
    private static final String STATE_GROUP = "group";

    @Autowired
    private Localization loc;
    @Autowired
    private PrivateChatService privateChatService;
    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private PersonaGroupService personaGroupService;
    @Autowired
    private UserProfileService userProfileService;
    @Autowired
    private GroupChatService groupChatService;
    @Autowired
    private GroupTalk groupTalk;
    @Autowired
    private ChatService chatService;
    @Autowired
    private ApplicationPoint applicationPoint;
    @Autowired
    private NewMessages newMessages;
    @Autowired
    private MessageNotices messageNotices;
    @Autowired
    private User currentUser;

    private TabDock dock;
    private boolean narrow;
    private BrowseView browse;
    private final Map<String, ChatView> chats = new LinkedHashMap<>();
    private final Map<String, GroupChatView> groupChats = new LinkedHashMap<>();

    @Override
    public Component create() throws Exception {
        dock = new TabDock();
        dock.setSizeFull();
        browse = new BrowseView(this::openChat, this::openGroupChat, this::deleted, this::autosave);
        dock.setMinimizable(BROWSE, false);
        dock.add(BROWSE, loc.getValue(S_L.LABEL_PERSONAS), TabDockIcon.letters("P"), browse);
        dock.setOnClose(this::closed);
        dock.setOnStateChange(this::autosave);
        watchMessages(UI.getCurrent());
        dock.addAttachListener(e -> watchWidth(e.getUI()));
        return dock;
    }

    /** Shows the tab; in a narrow window alone, as the stored layout stays that of a wide one. */
    private void show(String id) {
        if (narrow) {
            dock.maximize(id);
        } else {
            dock.select(id);
        }
    }

    private void back() {
        show(BROWSE);
        browse.refreshQuietly();
    }

    private void watchWidth(UI ui) {
        dock.getElement().executeJs("return window.innerWidth").then(Integer.class, this::fit);
        var resized = ui.getPage().addBrowserWindowResizeListener(e -> fit(e.getWidth()));
        dock.addDetachListener(e -> {
            e.unregisterListener();
            resized.remove();
        });
    }

    /** In a window as narrow as a phone the grid or one chat has the whole page, in a wider one they stand beside each other. */
    public void fit(int width) {
        boolean now = width > 0 && width < NARROW;
        if (now == narrow) {
            return;
        }
        narrow = now;
        dock.setClassName(SpicyCssStyles.DOCK_NARROW, now);
        chats.values().forEach(view -> view.setOnBack(now ? this::back : null));
        groupChats.values().forEach(view -> view.setOnBack(now ? this::back : null));
        if (now) {
            String current = dock.getCurrentId();
            show(chats.containsKey(current) || groupChats.containsKey(current) ? current : BROWSE);
        } else {
            dock.unmaximize();
        }
    }

    /** As long as the page is open, also while another part of the workspace is shown. */
    private void watchMessages(UI ui) {
        if (ui == null) {
            return;
        }
        Registration watching = newMessages.watch(currentUser.getId(), message -> {
            try {
                ui.access(() -> arrived(ui, message));
            } catch (UIDetachedException e) {
                // the page is gone
            }
        });
        // on the page itself: this part is not in it while another tab is selected
        DomListenerRegistration clicks = ui.getElement().addEventListener(MessageNotices.CLICK, e -> openFromNotice(e.getEventData().get("event.detail").asString()));
        clicks.addEventData("event.detail");
        Registration both = () -> {
            watching.unregister();
            clicks.remove();
        };
        // one part per page: a workspace that is built anew takes the place of the one before
        if (ComponentUtil.getData(ui, WATCHING) instanceof Registration before) {
            before.unregister();
        } else {
            ui.addDetachListener(e -> {
                if (ComponentUtil.getData(ui, WATCHING) instanceof Registration last) {
                    last.unregister();
                }
            });
        }
        ComponentUtil.setData(ui, WATCHING, both);
    }

    private void arrived(UI ui, NewMessage message) {
        Component view = chats.containsKey(CHAT + message.chat()) ? chats.get(CHAT + message.chat()) : groupChats.get(GROUP_CHAT + message.chat());
        // an open chat marks what comes as seen
        if (view == null || !view.isAttached()) {
            browse.refreshQuietly();
        }
        try {
            messageNotices.show(ui, message);
        } catch (Exception e) {
            LoggerFactory.getLogger(PersonasPart.class).warn("A notification could not be shown", e);
        }
    }

    /** The chat of a clicked notification, from whichever tab of the workspace. */
    private void openFromNotice(String uuid) {
        UI ui = UI.getCurrent();
        BaseWorkspace workspace = ui == null ? null : applicationPoint.getUIs().get(ui);
        if (workspace != null && !dock.isAttached()) {
            // the state of the workspace with nothing but the selected tab
            JsonObject state = new JsonObject();
            state.addProperty("tab", KEY);
            workspace.restoreState(state);
        }
        openChat(uuid);
    }

    /** Opens the private or group chat with the uuid; nothing when it is gone. */
    public void openChat(String uuid) {
        try {
            GroupChat group = groupChatService.findForUser(uuid);
            PrivateChat chat = group != null ? null : privateChatService.findForUser(uuid);
            if (group != null && !group.isDeleted()) {
                openGroupChat(group);
            } else if (chat != null && !chat.isDeleted()) {
                openChat(personaCardService.of(chat.getConversation().getJoi()), chat.getProfile());
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @Override
    public void refresh() throws Exception {
        browse.refresh();
    }

    /** Opens the chat of the persona with the profile, null for the one she was talked to last with. */
    public void openChat(PersonaCard card, UserProfile profile) {
        try {
            UserProfile chosen = profile;
            if (chosen == null) {
                chosen = privateChatService.findAllOf(card.getJoi()).stream().max(Comparator.comparing(PrivateChat::getReadAt)).map(PrivateChat::getProfile).orElse(null);
            }
            open(card, privateChatService.open(card, chosen == null ? userProfileService.preferred() : chosen), true);
            browse.refresh();
            autosave();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void open(PersonaCard card, PrivateChat chat, boolean select) throws Exception {
        String id = CHAT + chat.getUuid();
        if (!chats.containsKey(id)) {
            ChatView view = new ChatView(card, chat, profile -> openChat(card, profile));
            String name = personaCardService.name(card);
            // it marks what is in it as seen when it is shown: the number on the card goes
            view.addAttachListener(e -> browse.refreshQuietly());
            place(id);
            chats.put(id, view);
            dock.setClosable(id, true);
            view.setOnBack(narrow ? this::back : null);
            dock.add(id, userProfileService.findProfiles().size() > 1 ? name + " · " + chat.getProfile().getHandle() : name, view);
        }
        if (select) {
            show(id);
        }
    }

    /** The first chat stands beside the grid, the others with it. */
    private void place(String id) {
        dock.place(id, Stream.concat(chats.keySet().stream(), groupChats.keySet().stream()).findFirst().orElse(null), BROWSE);
    }

    public void openGroupChat(GroupChat chat) {
        try {
            open(chat, true);
            browse.refresh();
            autosave();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void open(GroupChat chat, boolean select) throws Exception {
        String id = GROUP_CHAT + chat.getUuid();
        if (!groupChats.containsKey(id)) {
            GroupChatView view = new GroupChatView(chat, browse::refreshQuietly);
            view.addAttachListener(e -> browse.refreshQuietly());
            place(id);
            groupChats.put(id, view);
            dock.setClosable(id, true);
            view.setOnBack(narrow ? this::back : null);
            dock.add(id, chat.getName(), view);
        }
        if (select) {
            show(id);
        }
    }

    private void deleted(GroupChat chat) {
        String id = GROUP_CHAT + chat.getUuid();
        GroupChatView view = groupChats.remove(id);
        if (view != null) {
            dock.remove(view);
            if (narrow) {
                show(BROWSE);
            }
            autosave();
        }
    }

    /** Has the workspace of this page keep the open chats, their layout and the group for the next visit. */
    private void autosave() {
        UI ui = UI.getCurrent();
        BaseWorkspace workspace = ui == null ? null : applicationPoint.getUIs().get(ui);
        if (workspace != null) {
            workspace.autosave();
        }
    }

    private void closed(String id) {
        if (narrow) {
            show(BROWSE);
        }
        GroupChatView group = groupChats.remove(id);
        if (group != null) {
            autosave();
            refreshAfter(group.getChat());
            return;
        }
        ChatView view = chats.remove(id);
        if (view == null) {
            return;
        }
        autosave();
        // what she is still writing is unread when it comes
        UI ui = UI.getCurrent();
        chatService.whenIdle(view.getCard().getJoi(), () -> {
            try {
                ui.access(browse::refreshQuietly);
            } catch (UIDetachedException e) {
                // the page is gone
            }
        });
    }

    /** What they still say is unread when they are done. */
    private void refreshAfter(GroupChat chat) {
        UI ui = UI.getCurrent();
        Registration[] watching = new Registration[1];
        watching[0] = groupTalk.watch(chat, new GroupTalk.Feed() {
            @Override
            public void rest() {
                watching[0].unregister();
                try {
                    ui.access(browse::refreshQuietly);
                } catch (UIDetachedException e) {
                    // the page is gone
                }
            }
        });
        if (!groupTalk.busy(chat)) {
            watching[0].unregister();
            browse.refreshQuietly();
        }
    }

    @Override
    public JsonObject storeState() {
        JsonObject state = new JsonObject();
        if (dock != null) {
            state.add(STATE_DOCK, dock.storeState());
            state.add(STATE_CHATS, RestorableState.array(chats.keySet().stream().map(id -> id.substring(CHAT.length())).toList()));
            state.add(STATE_GROUP_CHATS, RestorableState.array(groupChats.keySet().stream().map(id -> id.substring(GROUP_CHAT.length())).toList()));
            state.addProperty(STATE_GROUP, browse.getHere());
        }
        return state;
    }

    @Override
    public void restoreState(JsonObject self) {
        if (dock == null) {
            return;
        }
        try {
            // the layout first: it says where each chat goes
            JsonObject layout = RestorableState.object(self, STATE_DOCK);
            if (layout != null) {
                dock.restoreState(layout);
            }
            for (String uuid : RestorableState.strings(self, STATE_CHATS)) {
                PrivateChat chat = privateChatService.findForUser(uuid);
                if (chat != null && !chat.getConversation().isDeleted() && !chat.getProfile().isDeleted()) {
                    PersonaCard card = personaCardService.findPersonas().stream().filter(other -> other.getJoi().getId().equals(chat.getConversation().getJoi().getId())).findFirst().orElse(null);
                    if (card != null) {
                        open(card, chat, false);
                    }
                }
            }
            for (String uuid : RestorableState.strings(self, STATE_GROUP_CHATS)) {
                GroupChat chat = groupChatService.findForUser(uuid);
                if (chat != null && !chat.isDeleted() && !chat.getProfile().isDeleted()) {
                    open(chat, false);
                }
            }
            PersonaGroup group = personaGroupService.findForUser(RestorableState.string(self, STATE_GROUP));
            if (group != null) {
                browse.go(group);
            }
        } catch (Exception e) {
            LoggerFactory.getLogger(PersonasPart.class).warn("The open chats could not be shown again", e);
        }
    }

    /** For tests. */
    public BrowseView getBrowse() {
        return browse;
    }

    /** The open chats, for tests. */
    public List<ChatView> getChats() {
        return List.copyOf(chats.values());
    }

    /** The open group chats, for tests. */
    public List<GroupChatView> getGroupChats() {
        return List.copyOf(groupChats.values());
    }

    /** For tests. */
    public TabDock getDock() {
        return dock;
    }
}
