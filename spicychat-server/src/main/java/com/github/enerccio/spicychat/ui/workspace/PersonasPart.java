package com.github.enerccio.spicychat.ui.workspace;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.ui.workspace.WorkspacePart;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.RestorableState;
import com.github.enerccio.llm.commons.ui.widgets.TabDock;
import com.github.enerccio.llm.commons.ui.widgets.TabDockIcon;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.chat.ChatView;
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
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** The first tab of the workspace: the grid of the personas, and the open chats as tabs beside it, which the user puts side by side by dragging. */
@Configurable
public class PersonasPart implements WorkspacePart {

    public static final String KEY = "personas";

    private static final String BROWSE = "browse";
    private static final String CHAT = "chat:";
    private static final String STATE_DOCK = "dock";
    private static final String STATE_CHATS = "chats";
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
    private ChatService chatService;
    @Autowired
    private ApplicationPoint applicationPoint;

    private TabDock dock;
    private BrowseView browse;
    private final Map<String, ChatView> chats = new LinkedHashMap<>();

    @Override
    public Component create() throws Exception {
        dock = new TabDock();
        dock.setSizeFull();
        browse = new BrowseView(this::openChat, this::autosave);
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
            String other = chats.keySet().stream().findFirst().orElse(null);
            // the first chat stands beside the grid, the others with it
            dock.place(id, other, BROWSE);
            chats.put(id, view);
            dock.setClosable(id, true);
            dock.add(id, userProfileService.findProfiles().size() > 1 ? name + " · " + chat.getProfile().getName() : name, view);
        }
        if (select) {
            dock.select(id);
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

    @Override
    public JsonObject storeState() {
        JsonObject state = new JsonObject();
        if (dock != null) {
            state.add(STATE_DOCK, dock.storeState());
            state.add(STATE_CHATS, RestorableState.array(chats.keySet().stream().map(id -> id.substring(CHAT.length())).toList()));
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

    /** For tests. */
    public TabDock getDock() {
        return dock;
    }
}
