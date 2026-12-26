package com.github.enerccio.spicychat.ui.workspace;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.ui.workspace.WorkspacePart;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.RestorableState;
import com.github.enerccio.llm.commons.ui.widgets.TabDock;
import com.github.enerccio.llm.commons.ui.widgets.TabDockIcon;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.spicychat.chat.GroupTalk;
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
import com.github.enerccio.spicychat.ui.chat.ChatView;
import com.github.enerccio.spicychat.ui.chat.GroupChatView;
import com.google.gson.JsonObject;
import com.github.enerccio.llm.commons.bound.ApplicationPoint;
import com.github.enerccio.llm.commons.ui.workspace.BaseWorkspace;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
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
    private static final String CHAT = "chat:";
    private static final String GROUP_CHAT = "group:";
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

    private TabDock dock;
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
        return dock;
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
            place(id);
            chats.put(id, view);
            dock.setClosable(id, true);
            dock.add(id, userProfileService.findProfiles().size() > 1 ? name + " · " + chat.getProfile().getName() : name, view);
        }
        if (select) {
            dock.select(id);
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
            place(id);
            groupChats.put(id, view);
            dock.setClosable(id, true);
            dock.add(id, chat.getName(), view);
        }
        if (select) {
            dock.select(id);
        }
    }

    private void deleted(GroupChat chat) {
        String id = GROUP_CHAT + chat.getUuid();
        GroupChatView view = groupChats.remove(id);
        if (view != null) {
            dock.remove(view);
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
