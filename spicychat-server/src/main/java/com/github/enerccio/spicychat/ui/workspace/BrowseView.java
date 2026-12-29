package com.github.enerccio.spicychat.ui.workspace;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.ui.dialogs.JoiDialog;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ListSelectDialog;
import com.github.enerccio.llm.commons.ui.dialogs.TextInputDialog;
import com.github.enerccio.llm.commons.ui.widgets.LazyContextMenu;
import com.github.enerccio.llm.commons.ui.widgets.ScrollPanel;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.chat.Schedules;
import com.github.enerccio.spicychat.domain.model.GroupChat;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaDraftService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.github.enerccio.spicychat.ui.dialogs.GroupActions;
import com.github.enerccio.spicychat.ui.dialogs.GroupChatDialog;
import com.github.enerccio.spicychat.ui.dialogs.GroupDialog;
import com.github.enerccio.spicychat.domain.wizard.GroupWizard;
import com.github.enerccio.spicychat.ui.dialogs.GroupWizardDialog;
import com.github.enerccio.spicychat.ui.dialogs.PersonaWizardDialog;
import com.github.enerccio.spicychat.ui.dialogs.WizardDialog;
import com.github.enerccio.spicychat.ui.widgets.Picture;
import com.vaadin.flow.component.ClientCallable;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * The grid of groups and personas, one level of the tree at a time, with the path above it. A search looks through all of them. A click on a group
 * opens it, a click on a persona her chat.
 */
@Configurable(preConstruction = true)
public class BrowseView extends VerticalLayout {

    private static final Logger log = LoggerFactory.getLogger(BrowseView.class);
    private static final int BIO = 180;
    /** How often the page asks what the personas do now, while it is looked at. */
    private static final int NOW_MILLIS = 30_000;

    @Autowired
    private Localization loc;
    @Autowired
    private PersonaGroupService personaGroupService;
    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private PrivateChatService privateChatService;
    @Autowired
    private GroupChatService groupChatService;
    @Autowired
    private UserProfileService userProfileService;
    @Autowired
    private PersonaDraftService personaDraftService;
    @Autowired
    private JoiService joiService;

    /** Opens the chat of the persona with the profile; the profile is null for the one she was talked to last with. */
    private final BiConsumer<PersonaCard, UserProfile> onOpen;
    /** Told when the user goes to another group. */
    private final Runnable onGo;
    private final Consumer<GroupChat> onOpenGroup;
    /** Told of a group chat that was deleted here. */
    private final Consumer<GroupChat> onDeletedGroup;
    private final GroupActions actions = new GroupActions();
    private final Div path = new Div();
    private final TextField search = new TextField();
    private final Div tiles = new Div();
    /** What says on the tile of a persona what she does now, by her uuid. */
    private final Map<String, NowLine> now = new HashMap<>();
    private final Span empty = new Span();
    private final Button draftButton;
    /** The group that is shown, null for the top. */
    private PersonaGroup here;
    private Map<Long, Long> unread = Map.of();
    private Map<Long, Long> unreadGroups = Map.of();

    public BrowseView(BiConsumer<PersonaCard, UserProfile> onOpen, Consumer<GroupChat> onOpenGroup, Consumer<GroupChat> onDeletedGroup, Runnable onGo) {
        this.onOpenGroup = onOpenGroup;
        this.onDeletedGroup = onDeletedGroup;
        this.onOpen = onOpen;
        this.onGo = onGo;
        setSizeFull();
        path.addClassName(SpicyCssStyles.BROWSE_PATH);
        search.setPlaceholder(loc.getValue(S_L.LABEL_SEARCH_PERSONAS));
        search.setAriaLabel(loc.getValue(S_L.LABEL_SEARCH_PERSONAS));
        search.setPrefixComponent(Solid.MAGNIFYING_GLASS.create());
        search.setClearButtonVisible(true);
        search.setValueChangeMode(ValueChangeMode.LAZY);
        search.addValueChangeListener(e -> refreshQuietly());
        Button group = new Button(loc.getValue(S_L.LABEL_NEW_GROUP), Solid.FOLDER_PLUS.create(), e -> newGroup());
        Button persona = new Button(loc.getValue(S_L.LABEL_NEW_PERSONA), Solid.PLUS.create(), e -> newPersona());
        Button wizard = new Button(loc.getValue(S_L.LABEL_PERSONA_WIZARD), Solid.WAND_MAGIC_SPARKLES.create(), e -> startWizard(null));
        wizard.setThemeName("primary");
        Button groupWizard = new Button(loc.getValue(S_L.LABEL_GROUP_WIZARD), Solid.WAND_MAGIC_SPARKLES.create(), e -> startGroupWizard(null));
        draftButton = new Button(loc.getValue(S_L.LABEL_CONTINUE_DRAFT), Solid.PEN.create(), e -> continueDraft());
        Button groupChat = new Button(loc.getValue(S_L.LABEL_NEW_GROUP_CHAT), Solid.COMMENTS.create(), e -> newGroupChat());
        Div header = new Div(path, search, draftButton, group, groupWizard, groupChat, persona, wizard);
        header.addClassName(SpicyCssStyles.BROWSE_HEADER);
        empty.addClassName(CssStyles.HINT_TEXT);
        tiles.addClassName(SpicyCssStyles.TILES);
        ScrollPanel panel = new ScrollPanel(empty, tiles);
        add(header, panel);
        setFlexGrow(1, panel);
        addAttachListener(_ -> getElement().executeJs("clearInterval(this.nowTimer); this.nowTimer = setInterval(() => {"
                + " if (!this.isConnected) clearInterval(this.nowTimer);"
                + " else if (!document.hidden && this.offsetParent) this.$server.showNow(); }, $0)", NOW_MILLIS));
    }

    /** The line over the picture of a persona with what her schedule says she does now. */
    private static class NowLine extends Div {

        private final Span text = new Span();

        NowLine() {
            addClassName(SpicyCssStyles.TILE_NOW);
            add(text);
        }

        void show(String now) {
            setVisible(now != null);
            text.setText(now == null ? "" : now);
            // the tile's button has its own label, and one line may be too short for the text
            getParent().flatMap(Component::getParent).ifPresent(opener -> {
                if (now == null) {
                    opener.getElement().removeAttribute("aria-description").removeAttribute("title");
                } else {
                    opener.getElement().setAttribute("aria-description", now).setAttribute("title", now);
                }
            });
        }
    }

    /** Shows anew what the personas on the page do now. */
    @ClientCallable
    public void showNow() {
        try {
            if (now.isEmpty()) {
                return;
            }
            for (PersonaCard card : personaCardService.findPersonas()) {
                NowLine line = now.get(card.getUuid());
                if (line != null) {
                    line.show(Schedules.now(card, personaCardService.name(card)));
                }
            }
        } catch (Exception e) {
            // the next time it may work
            log.warn("What the personas do now could not be shown", e);
        }
    }

    /** Shows what is stored now. */
    public void refresh() throws Exception {
        List<PersonaGroup> chain = personaGroupService.chain(here);
        here = chain.isEmpty() ? null : chain.getFirst();
        drawPath(chain.reversed());
        unread = privateChatService.countUnread();
        unreadGroups = groupChatService.countUnread();
        draftButton.setVisible(!personaDraftService.findAllIdsForUser().isEmpty());
        tiles.removeAll();
        now.clear();
        String wanted = StringUtils.strip(search.getValue()).toLowerCase(Locale.ROOT);
        List<PersonaCard> personas = personaCardService.findPersonas();
        if (wanted.isEmpty()) {
            for (PersonaGroup group : personaGroupService.findChildren(here)) {
                tiles.add(groupTile(group));
            }
            for (GroupChat chat : groupChatService.findIn(here)) {
                tiles.add(chatTile(chat));
            }
            for (PersonaCard card : personaCardService.findIn(here)) {
                tiles.add(personaTile(card));
            }
        } else {
            for (Map.Entry<PersonaGroup, String> group : personaGroupService.paths(null).entrySet()) {
                if (group.getKey().getName().toLowerCase(Locale.ROOT).contains(wanted)) {
                    tiles.add(groupTile(group.getKey()));
                }
            }
            for (GroupChat chat : groupChatService.findChats()) {
                if (chat.getName().toLowerCase(Locale.ROOT).contains(wanted) || people(chat).toLowerCase(Locale.ROOT).contains(wanted)) {
                    tiles.add(chatTile(chat));
                }
            }
            for (PersonaCard card : personas) {
                if (personaCardService.name(card).toLowerCase(Locale.ROOT).contains(wanted) || StringUtils.defaultString(card.getAbout()).toLowerCase(Locale.ROOT).contains(wanted)) {
                    tiles.add(personaTile(card));
                }
            }
        }
        empty.setVisible(tiles.getComponentCount() == 0);
        empty.setText(loc.getValue(wanted.isEmpty() ? S_L.MSG_NOTHING_HERE : S_L.MSG_NOTHING_FOUND));
    }

    void refreshQuietly() {
        try {
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void drawPath(List<PersonaGroup> chain) {
        path.removeAll();
        path.add(step(loc.getValue(S_L.LABEL_TOP), null, chain.isEmpty()));
        for (PersonaGroup group : chain) {
            Span slash = new Span("/");
            slash.getElement().setAttribute("aria-hidden", "true");
            path.add(slash, step(group.getName(), group, group == chain.getLast()));
        }
    }

    private Component step(String name, PersonaGroup group, boolean last) {
        if (last) {
            Span current = new Span(name);
            current.addClassName(SpicyCssStyles.BROWSE_PATH_HERE);
            return current;
        }
        Button button = new Button(name, e -> go(group));
        button.setThemeName("tertiary small");
        return button;
    }

    /** Shows the group, null for the top. */
    public void go(PersonaGroup group) {
        here = group;
        search.setValue("");
        refreshQuietly();
        onGo.run();
    }

    /** The uuid of the group that is shown, null for the top. */
    public String getHere() {
        return here == null ? null : here.getUuid();
    }

    private Component groupTile(PersonaGroup group) throws Exception {
        PersonaGroupService.Content content = personaGroupService.content(group);
        Span meta = new Span(String.format(loc.getValue(S_L.MSG_GROUP_COUNT), content.personas(), content.chats(), content.groups()));
        meta.addClassName(SpicyCssStyles.TILE_META);
        long waiting = 0;
        for (PersonaCard card : personaCardService.findPersonas()) {
            if (card.getGroup() != null && personaGroupService.chain(card.getGroup()).stream().anyMatch(above -> above.getId().equals(group.getId()))) {
                waiting += unread.getOrDefault(card.getJoi().getId(), 0L);
            }
        }
        for (GroupChat chat : groupChatService.findChats()) {
            if (personaGroupService.chain(chat.getGroup()).stream().anyMatch(above -> above.getId().equals(group.getId()))) {
                waiting += unreadGroups.getOrDefault(chat.getId(), 0L);
            }
        }
        Div tile = tile(SpicyCssStyles.TILE_GROUP, group.getPicture(), group.getName(), waiting, meta, () -> go(group));
        Div buttons = buttons(tile);
        buttons.add(button(Solid.PEN.create(), L.LABEL_EDIT, () -> edit(group)), button(Solid.FOLDER_TREE.create(), L.LABEL_MOVE, () -> actions.move(group, this::refreshQuietly)),
                button(Solid.TRASH.create(), L.LABEL_DELETE, () -> actions.delete(group, this::refreshQuietly)));
        orderMenu(tile, by -> personaGroupService.shift(group, by), List.of(new MenuEntry(loc.getValue(S_L.LABEL_REWORK_PERSONA), () -> startGroupWizard(group))));
        return tile;
    }

    /** The names of those who are in the chat. */
    private String people(GroupChat chat) throws Exception {
        List<String> names = new ArrayList<>();
        for (GroupMember member : groupChatService.present(chat)) {
            names.add(groupChatService.name(member));
        }
        return String.join(", ", names);
    }

    private Component chatTile(GroupChat chat) throws Exception {
        Span people = new Span(StringUtils.abbreviate(people(chat), BIO));
        people.addClassName(SpicyCssStyles.TILE_META);
        Div tile = tile(SpicyCssStyles.TILE_CHAT, chat.getPicture(), chat.getName(), unreadGroups.getOrDefault(chat.getId(), 0L), people, () -> onOpenGroup.accept(chat));
        buttons(tile).add(button(Solid.PEN.create(), L.LABEL_EDIT, () -> edit(chat, _ -> refreshQuietly())), button(Solid.FOLDER_TREE.create(), L.LABEL_MOVE, () -> actions.move(chat, this::refreshQuietly)),
                button(Solid.TRASH.create(), L.LABEL_DELETE, () -> actions.delete(chat, () -> {
                    onDeletedGroup.accept(chat);
                    refreshQuietly();
                })));
        return tile;
    }

    private void newGroupChat() {
        GroupChat chat = new GroupChat();
        chat.setGroup(here);
        edit(chat, stored -> {
            refreshQuietly();
            onOpenGroup.accept(stored);
        });
    }

    private void edit(GroupChat chat, Consumer<GroupChat> done) {
        try {
            GroupChatDialog dialog = new GroupChatDialog(chat, done);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private Component personaTile(PersonaCard card) throws Exception {
        String name = personaCardService.name(card);
        Span bio = new Span(StringUtils.abbreviate(StringUtils.normalizeSpace(bio(card, name)), BIO));
        bio.addClassName(SpicyCssStyles.TILE_BIO);
        NowLine line = new NowLine();
        now.put(card.getUuid(), line);
        Div tile = tile(SpicyCssStyles.TILE_PERSONA, card.getPicture(), name + (card.getAge() == null ? "" : ", " + card.getAge()),
                unread.getOrDefault(card.getJoi().getId(), 0L), bio, () -> onOpen.accept(card, null), line);
        line.show(Schedules.now(card, name));
        Div buttons = buttons(tile);
        buttons.add(button(Solid.PEN.create(), L.LABEL_EDIT, () -> edit(card)), button(Solid.FOLDER_TREE.create(), L.LABEL_MOVE, () -> actions.move(card, this::refreshQuietly)),
                button(Solid.TRASH.create(), L.LABEL_DELETE, () -> actions.delete(card, this::refreshQuietly)));
        List<MenuEntry> chats = new ArrayList<>();
        List<UserProfile> profiles = userProfileService.findProfiles();
        if (profiles.size() > 1) {
            profiles.forEach(profile -> chats.add(new MenuEntry(String.format(loc.getValue(S_L.LABEL_CHAT_AS), profile.getHandle()), () -> onOpen.accept(card, profile))));
        }
        chats.add(new MenuEntry(loc.getValue(S_L.LABEL_REWORK_PERSONA), () -> startWizard(card)));
        orderMenu(tile, by -> personaCardService.shift(card, by), chats);
        return tile;
    }

    /** The start of what is written about her, without the macros of the templates. */
    private static String bio(PersonaCard card, String name) {
        return StringUtils.defaultString(card.getAbout()).replace("{{char}}", name).replace("{{user}}", "you");
    }

    private Div tile(String type, String picture, String name, long waiting, Component text, Runnable open, Component... over) {
        Div shown = new Div(new Picture(picture, name));
        shown.addClassName(SpicyCssStyles.TILE_PICTURE);
        shown.add(over);
        Span title = new Span(name);
        title.addClassName(SpicyCssStyles.TILE_NAME);
        Div body = new Div(title, text);
        body.addClassName(SpicyCssStyles.TILE_BODY);
        if (waiting > 0) {
            Span badge = new Span(String.valueOf(waiting));
            badge.addClassName(SpicyCssStyles.TILE_UNREAD);
            badge.getElement().setAttribute("title", loc.getValue(S_L.LABEL_UNREAD));
            shown.add(badge);
        }
        // the part that opens is a button for the keyboard and a screen reader; the controls stand beside it
        Div opener = new Div(shown, body);
        opener.getElement().setAttribute("role", "button").setAttribute("tabindex", "0").setAttribute("aria-label", name);
        opener.addClickListener(e -> open.run());
        Shortcuts.addShortcutListener(opener, open::run, Key.ENTER).listenOn(opener);
        Div tile = new Div(opener);
        tile.addClassNames(SpicyCssStyles.TILE, type);
        return tile;
    }

    private Div buttons(Div tile) {
        Div buttons = new Div();
        buttons.addClassName(SpicyCssStyles.TILE_ACTIONS);
        tile.add(buttons);
        return buttons;
    }

    private Button button(Component icon, L label, Runnable action) {
        Button button = new Button(icon, e -> action.run());
        button.setThemeName("tertiary small");
        button.setTooltipText(loc.getValue(label));
        button.setAriaLabel(loc.getValue(label));
        return button;
    }

    private record MenuEntry(String label, Runnable action) {
    }

    private interface Shift {
        void by(int by) throws Exception;
    }

    /** The menu of a tile (right click): its own entries, and moving it among the others. */
    private void orderMenu(Div tile, Shift shift, List<MenuEntry> own) {
        LazyContextMenu[] menu = new LazyContextMenu[1];
        menu[0] = new LazyContextMenu(tile, () -> {
            menu[0].removeAll();
            own.forEach(entry -> menu[0].addItem(entry.label(), e -> entry.action().run()));
            menu[0].addItem(loc.getValue(S_L.LABEL_EARLIER), e -> shift(shift, -1));
            menu[0].addItem(loc.getValue(S_L.LABEL_LATER), e -> shift(shift, 1));
        });
    }

    private void shift(Shift shift, int by) {
        try {
            shift.by(by);
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void newGroup() {
        PersonaGroup group = new PersonaGroup();
        group.setParent(here);
        edit(group);
    }

    private void edit(PersonaGroup group) {
        try {
            GroupDialog dialog = new GroupDialog(group, this::refreshQuietly);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void newPersona() {
        new TextInputDialog.Builder(loc.getValue(S_L.LABEL_NEW_PERSONA), name -> {
            try {
                edit(personaCardService.create(name, here));
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
            }
        }).showCancel(true).messageRequired().inputMessageLabel(loc.getValue(L.LABEL_NAME)).build().open();
    }

    private void edit(PersonaCard card) {
        try {
            JoiDialog dialog = new JoiDialog(joiService.find(card.getJoi().getId()));
            dialog.setOnClose(this::refreshQuietly);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** @param rework the persona to rework, null for a new one */
    private void startWizard(PersonaCard rework) {
        try {
            PersonaDraft draft = new PersonaDraft();
            draft.setGroupUuid(getHere());
            if (rework != null) {
                draft.setPersonaUuid(rework.getUuid());
            }
            openWizard(draft);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** @param rework the group to rework, null for a new one */
    private void startGroupWizard(PersonaGroup rework) {
        try {
            PersonaDraft draft = new PersonaDraft();
            draft.setKind(GroupWizard.KIND);
            draft.setGroupUuid(getHere());
            if (rework != null) {
                draft.setReworkedGroupUuid(rework.getUuid());
            }
            openWizard(draft);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void openWizard(PersonaDraft draft) throws Exception {
        WizardDialog dialog = isGroup(draft) ? new GroupWizardDialog(draft, this::refreshQuietly) : new PersonaWizardDialog(draft, this::refreshQuietly);
        dialog.create();
        dialog.open();
    }

    private static boolean isGroup(PersonaDraft draft) {
        return GroupWizard.KIND.equals(draft.getKind());
    }

    /** The name of what is made, or how the chat began. */
    private String title(PersonaDraft draft) {
        String begin = draft.getMessages().isEmpty() ? draft.getIdea() : draft.getMessages().getFirst().getText();
        String name = StringUtils.defaultIfBlank(StringUtils.firstNonBlank(draft.getFields().get("name"), StringUtils.abbreviate(StringUtils.normalizeSpace(begin), 60)),
                loc.getValue(S_L.LABEL_DRAFT));
        return isGroup(draft) ? loc.getValue(S_L.LABEL_GROUP_DRAFT) + ": " + name : name;
    }

    private void continueDraft() {
        try {
            List<PersonaDraft> drafts = new ArrayList<>(personaDraftService.findAllForUser());
            drafts.sort(Comparator.comparing(PersonaDraft::getModification).reversed());
            if (drafts.size() == 1) {
                openWizard(drafts.getFirst());
                return;
            }
            DateFormat format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
            ListSelectDialog<PersonaDraft> dialog = new ListSelectDialog<>(loc.getValue(S_L.LABEL_CONTINUE_DRAFT), loc.getValue(S_L.LABEL_DRAFT),
                    draft -> title(draft) + " · " + format.format(draft.getModification()), draft -> {
                try {
                    openWizard(draft);
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            });
            dialog.create();
            dialog.setItems(drafts);
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The tiles, for tests. */
    List<Component> getTiles() {
        return tiles.getChildren().toList();
    }

    /** Searches as the user does, for tests. */
    public void searchForTest(String text) {
        search.setValue(text);
        refreshQuietly();
    }
}
