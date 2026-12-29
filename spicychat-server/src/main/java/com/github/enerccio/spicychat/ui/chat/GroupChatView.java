package com.github.enerccio.spicychat.ui.chat;

import com.github.enerccio.spicychat.chat.VoiceTools;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatImageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.loc.J_L;
import com.github.enerccio.joi.ui.dialogs.joi.JoiSummariesPart;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.dialogs.ListSelectDialog;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.chat.Reactions;
import com.github.enerccio.spicychat.chat.Requests;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.GroupChatService.SentFile;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.github.enerccio.spicychat.ui.dialogs.GroupChatDialog;
import com.github.enerccio.spicychat.ui.widgets.CategoryValuesField;
import com.github.enerccio.spicychat.ui.widgets.Picture;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.server.streams.DownloadResponse;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * A group chat, as a messenger shows one: the user's bubbles on the right, the personas' on the left with their picture and name. The user may write
 * while they talk; Stop ends the round. The panel beside it has who is there: each can be asked to speak, sent out, or let in again.
 */
@Configurable(preConstruction = true)
public class GroupChatView extends TalkView {

    @Autowired
    private GroupTalk groupTalk;
    @Autowired
    private GroupChatService groupChatService;
    @Autowired
    private JoiService joiService;
    @Autowired
    private ChatService chatService;
    @Autowired
    private ResourceService resourceService;

    private GroupChat chat;
    /** Told when the name, the picture or who is there was changed. */
    private final Runnable onChange;
    private final Div head = new Div();
    private final List<GroupLine> shown = new ArrayList<>();
    private final Map<Long, Div> rows = new HashMap<>();
    /** The cards of the members, by their id. */
    private final Map<Long, PersonaCard> cards = new HashMap<>();
    private Registration watching;
    private Registration watchingReactions;
    /** The medium of the chat lets messages be tagged. */
    private boolean canReact;
    /** Who has the word now, with the row that shows it; null when nobody has. */
    private Speaking speaking;
    /** What came of the one who has the word; written on the model's thread. */
    private volatile Pieces live = new Pieces();

    private record Speaking(GroupMember member, Div row, Typing typing) {
    }

    public GroupChatView(GroupChat chat, Runnable onChange) throws Exception {
        this.chat = chat;
        this.onChange = onChange;
        build(chat.getName());
    }

    @Override
    protected void updatePictures() throws Exception {
        for (PersonaCard card : List.copyOf(cards.values())) {
            updatePicture(card);
        }
        updatePicture(chat.getProfile());
        GroupChat stored = groupChatService.findForUser(chat.getUuid());
        if (stored != null && !Objects.equals(stored.getPicture(), chat.getPicture())) {
            Picture.replace(this, chat.getName(), chat.getPicture(), stored.getPicture());
            chat.setPicture(stored.getPicture());
        }
    }

    @Override
    protected WakesUp wakesUp() {
        return chat;
    }

    @Override
    protected Component head() throws Exception {
        head.addClassName(SpicyCssStyles.CHAT_HEAD);
        drawHead();
        return head;
    }

    private void drawHead() throws Exception {
        Span title = new Span(chat.getName());
        title.addClassName(SpicyCssStyles.CHAT_HEAD_NAME);
        Div people = new Div();
        people.addClassName(SpicyCssStyles.CHAT_HEAD_PEOPLE);
        for (GroupMember member : groupChatService.present(chat)) {
            PersonaCard card = card(member);
            Component icon = icon(card.getPicture(), personaCardService.name(card));
            icon.getElement().setAttribute("title", personaCardService.name(card));
            people.add(icon);
        }
        Div tools = new Div(people, button(Solid.COMMENTS.create(), S_L.LABEL_LET_THEM_TALK, this::letThemTalk), undoButton, wakeButton,
                button(Solid.USERS.create(), S_L.LABEL_GROUP_SIDE, this::toggleSide));
        tools.addClassName(SpicyCssStyles.CHAT_HEAD_TOOLS);
        head.removeAll();
        head.add(new Picture(chat.getPicture(), chat.getName()), title, tools);
    }

    private PersonaCard card(GroupMember member) throws Exception {
        PersonaCard card = cards.get(member.getId());
        if (card == null) {
            card = personaCardService.of(joiService.find(member.getConversation().getJoi().getId()));
            cards.put(member.getId(), card);
        }
        return card;
    }

    // --- the transcript ---

    @Override
    public void load() {
        try {
            shown.clear();
            rows.clear();
            cards.clear();
            panel.removeAll();
            speaking = null;
            canReact = canReact(groupChatService.members(chat).getFirst().getConversation());
            List<GroupLine> latest = groupChatService.findLatest(chat, PAGE + 1);
            hasEarlier = latest.size() > PAGE;
            if (hasEarlier) {
                latest = latest.subList(1, latest.size());
            }
            for (GroupLine line : latest) {
                panel.add(row(line));
            }
            shown.addAll(latest);
            GroupMember now = groupTalk.speaking(chat);
            if (now != null) {
                speaks(now);
            }
            busyChanged();
            canSee = false;
            for (GroupMember member : groupChatService.present(chat)) {
                Joi joi = joiService.find(member.getConversation().getJoi().getId());
                canSee |= chatImageService.canSee(joi, chatService.chatModel(joi, member.getConversation()));
            }
            settle(false);
            JavascriptLibrary.scrollToBottomAfterLayout(panel.getElement());
            groupChatService.seen(chat);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @Override
    protected void loadEarlier() {
        if (!hasEarlier || shown.isEmpty()) {
            return;
        }
        try {
            List<GroupLine> earlier = groupChatService.findBefore(shown.getFirst(), PAGE + 1);
            hasEarlier = earlier.size() > PAGE;
            if (hasEarlier) {
                earlier = earlier.subList(1, earlier.size());
            }
            for (GroupLine line : earlier.reversed()) {
                panel.addComponentAsFirst(row(line));
            }
            shown.addAll(0, earlier);
            settle(true);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private Div row(GroupLine line) throws Exception {
        Div row = new Div();
        row.addClassName(SpicyCssStyles.TALK_ROW);
        rows.put(line.getId(), row);
        if (line.getKind() == GroupLineKind.USER || line.getKind() == GroupLineKind.PERSONA) {
            row.addClassName(SpicyCssStyles.TALK_SAID);
        }
        switch (line.getKind()) {
            case USER -> row.add(line.getShown() != null ? action(line.getShown(), reactions(Reactions.on(line), _ -> {
            }), foot(line)) : mine(chat.getProfile(), line.getText(), line.getImages().isEmpty() ? null : images(line.getImages()), line.getFiles().isEmpty() ? null : sent(line.getFiles()),
                    reactions(Reactions.on(line), _ -> {
                    }), foot(line)));
            case PERSONA -> row.add(persona(line));
            case SILENT -> row.add(note(line.getReaction() == null ? String.format(loc.getValue(S_L.MSG_STAYS_SILENT), line.getName())
                    : String.format(loc.getValue(S_L.MSG_REACTS), line.getName(), line.getReaction())));
            case JOINED -> row.add(note(String.format(loc.getValue(S_L.MSG_JOINED), line.getName())));
            case LEFT -> row.add(note(StringUtils.isBlank(line.getText()) ? String.format(loc.getValue(S_L.MSG_LEFT), line.getName())
                    : String.format(loc.getValue(S_L.MSG_LEFT_BECAUSE), line.getName(), line.getText())));
            case INVITATION -> row.add(invitation(line));
        }
        return row;
    }

    private Component persona(GroupLine line) throws Exception {
        Span name = new Span(line.getName());
        name.addClassName(SpicyCssStyles.TALK_NAME);
        Div bubble = new Div(name);
        if (line.getMessage() != null) {
            before(bubble, line.getMessage());
        }
        if (StringUtils.isNotBlank(line.getText())) {
            bubble.add(markdown(line.getText()));
        }
        if (line.getMessage() != null && !line.getMessage().madeFilePaths().isEmpty()) {
            bubble.add(files(line.getMember().getConversation().getJoi(), PrivateChatService.memoryScope(chat.getProfile()), line.getMessage().madeFilePaths(), VoiceTools.of(line.getMessage())));
        }
        Requests.Asked asked = Requests.of(line.getMessage());
        if (asked != null) {
            bubble.add(request(asked, line.getUuid()));
        }
        Component tagged = reactions(Reactions.on(line), react(line));
        if (tagged != null) {
            bubble.add(tagged);
        }
        bubble.add(foot(line));
        PersonaCard card = line.getMember() == null ? null : card(line.getMember());
        return theirs(card == null ? null : card.getPicture(), line.getName(), bubble);
    }

    private Consumer<String> react(GroupLine line) {
        return reacting(emoji -> reactions.react(line, emoji));
    }

    private Component foot(GroupLine line) {
        Div foot = new Div(new Span(format.format(line.getSentAt())));
        foot.addClassName(SpicyCssStyles.TALK_FOOT);
        if (canReact && line.getKind() == GroupLineKind.PERSONA && line.getMessage() != null) {
            foot.add(reactButton(react(line)));
        }
        if (line.getMessage() != null) {
            foot.add(button(Solid.CIRCLE_INFO.create(), J_L.LABEL_PROMPT_INFO, () -> promptViewer.openInfo(line.getMessage())));
        }
        foot.add(button(Solid.CLOCK_ROTATE_LEFT.create(), S_L.LABEL_ROLL_BACK, () -> askRollBack(line)));
        if (line.getKind() == GroupLineKind.PERSONA && line.getMessage() != null) {
            foot.add(regenerateButton(() -> act(() -> groupTalk.regenerate(line))));
        }
        return foot;
    }

    /** What a persona asks for, and the user's answer. */
    private Component invitation(GroupLine line) {
        Div note = new Div(new Span(String.format(loc.getValue(S_L.MSG_INVITES), line.getName(), line.getText())));
        note.addClassNames(SpicyCssStyles.TALK_NOTE, SpicyCssStyles.TALK_INVITATION);
        if (line.getAccepted() == null) {
            Button accept = new Button(loc.getValue(S_L.LABEL_LET_IN), e -> act(() -> groupTalk.answer(line, true)));
            accept.setThemeName("primary small");
            Button decline = new Button(loc.getValue(S_L.LABEL_DECLINE), e -> act(() -> groupTalk.answer(line, false)));
            decline.setThemeName("small");
            note.add(accept, decline);
        } else if (!line.getAccepted()) {
            note.add(new Span(loc.getValue(S_L.MSG_DECLINED)));
        }
        return note;
    }

    /** The files the user sent, to download. */
    private Component sent(List<String> uuids) throws Exception {
        Div list = new Div();
        list.addClassName(SpicyCssStyles.TALK_FILES);
        for (String uuid : uuids) {
            Resource resource = resourceService.findForUser(uuid);
            if (resource != null) {
                list.add(download(resource.getOriginalName(), resource.getOriginalName(), event -> {
                    try {
                        Resource now = resourceService.findForUser(uuid);
                        File file = now == null ? null : resourceService.getResourceFile(now);
                        return file == null || !file.isFile() ? DownloadResponse.error(404)
                                : new DownloadResponse(Files.newInputStream(file.toPath()), now.getOriginalName(), "application/octet-stream", file.length());
                    } catch (Exception e) {
                        throw new IOException(e);
                    }
                }));
            }
        }
        return list;
    }

    // --- what comes while they talk ---

    @Override
    protected void watch(UI ui) {
        unwatch();
        watchingReactions = reactions.watch(chat, line -> onPage(ui, () -> reacted(line)));
        watching = groupTalk.watch(chat, new GroupTalk.Feed() {
            @Override
            public void speaks(GroupMember member) {
                live = new Pieces();
                onPage(ui, () -> GroupChatView.this.speaks(member));
            }

            @Override
            public void reasoning(GroupMember member, String delta) {
                Pieces pieces = live;
                came(ui, pieces, p -> p.reasoning.append(delta), () -> drawLive(pieces));
            }

            @Override
            public void text(GroupMember member, String delta) {
                Pieces pieces = live;
                came(ui, pieces, p -> p.text.append(delta), () -> drawLive(pieces));
            }

            @Override
            public void done(GroupMember member) {
                onPage(ui, () -> {
                    if (speaking != null && speaking.member().getId().equals(member.getId())) {
                        panel.remove(speaking.row());
                        speaking = null;
                    }
                    busyChanged();
                });
            }

            @Override
            public void line(GroupLine line) {
                onPage(ui, () -> GroupChatView.this.line(line));
            }

            @Override
            public void rest() {
                onPage(ui, GroupChatView.this::busyChanged);
            }

            @Override
            public void failed(GroupMember member, Throwable failure) {
                String why = StringUtils.defaultIfBlank(failure.getMessage(), failure.getClass().getSimpleName());
                onPage(ui, () -> Notification.warning(String.format(loc.getValue(J_L.MSG_CHAT_SEND_FAILED), why)));
            }

            @Override
            public void changed() {
                onPage(ui, () -> {
                    load();
                    peopleChanged();
                });
            }
        });
        busyChanged();
    }

    /** The emojis at a line changed. */
    private void reacted(String uuid) {
        try {
            GroupLine line = groupChatService.findLine(chat, uuid);
            Div old = line == null ? null : rows.get(line.getId());
            if (old != null) {
                int at = panel.getContent().indexOf(old);
                panel.getContent().remove(old);
                panel.getContent().addComponentAtIndex(at, row(line));
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @Override
    protected void unwatch() {
        if (watching != null) {
            watching.unregister();
            watching = null;
        }
        if (watchingReactions != null) {
            watchingReactions.unregister();
            watchingReactions = null;
        }
    }

    private void speaks(GroupMember member) {
        try {
            if (speaking != null) {
                panel.remove(speaking.row());
            }
            PersonaCard card = card(member);
            String name = personaCardService.name(card);
            Typing typing = new Typing();
            Span title = new Span(name);
            title.addClassName(SpicyCssStyles.TALK_NAME);
            typing.bubble.addComponentAsFirst(title);
            Div row = new Div(theirs(card.getPicture(), name, typing.bubble));
            row.addClassNames(SpicyCssStyles.TALK_ROW, SpicyCssStyles.TALK_SAID);
            speaking = new Speaking(member, row, typing);
            panel.add(row);
            busyChanged();
            followEnd();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void drawLive(Pieces pieces) {
        // the pieces of one who is done are not drawn: the line has them
        draw(pieces, pieces == live && speaking != null ? speaking.typing() : null);
    }

    private void line(GroupLine line) {
        if (rows.containsKey(line.getId())) {
            return;
        }
        try {
            Div row = row(line);
            if (speaking != null && line.getMember() != null && line.getMember().getId().equals(speaking.member().getId())) {
                panel.remove(speaking.row());
                speaking = null;
            }
            if (speaking == null) {
                panel.add(row);
            } else {
                panel.getContent().addComponentAtIndex(panel.getContent().indexOf(speaking.row()), row);
            }
            shown.add(line);
            groupChatService.seen(chat);
            if (Set.of(GroupLineKind.JOINED, GroupLineKind.LEFT).contains(line.getKind())) {
                peopleChanged();
            }
            busyChanged();
            followEnd();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void peopleChanged() {
        try {
            drawHead();
            if (side.isVisible()) {
                side.removeAll();
                fillSide(side);
            }
            onChange.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void busyChanged() {
        boolean busy = groupTalk.busy(chat);
        stopButton.setVisible(busy);
        undoButton.setEnabled(!busy);
        showForced(Requests.forced(Requests.openAt(shown)));
    }

    // --- what the user does ---

    private interface Action {
        void run() throws Exception;
    }

    private void act(Action action) {
        try {
            action.run();
            busyChanged();
        } catch (IllegalStateException e) {
            Notification.warning(loc.getValue(S_L.MSG_STILL_ANSWERING));
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    @Override
    protected void send() {
        String text = StringUtils.strip(StringUtils.defaultString(messageField.getValue()));
        List<String> images = pending.stream().map(ChatImageService.Image::id).toList();
        List<SentFile> files = pendingFiles.stream().map(file -> new SentFile(file.name(), file.mimeType(), file.file())).toList();
        if (text.isEmpty() && images.isEmpty() && files.isEmpty()) {
            return;
        }
        Unsent unsent = new Unsent(text, List.copyOf(pending), List.copyOf(pendingFiles), new Date());
        messageField.clear();
        pending.clear();
        pendingFiles.clear();
        showPending();
        try {
            groupTalk.say(chat, text, images, files);
            busyChanged();
        } catch (Exception e) {
            putBack(new Unsent(text, unsent.images(), unsent.files().stream().filter(file -> file.file().isFile()).toList(), unsent.at()));
            if (e instanceof IllegalArgumentException) {
                Notification.warning(String.format(loc.getValue(J_L.MSG_CHAT_SEND_FAILED), e.getMessage()));
            } else {
                UIUtils.internalServerError(loc, e);
            }
        }
    }

    @Override
    protected void act(String id, List<String> entered) throws Exception {
        groupTalk.act(chat, actions.perform(chat, id, entered));
        busyChanged();
    }

    @Override
    protected void answer(String exchange, boolean yes) throws Exception {
        groupTalk.answer(chat, exchange, yes);
        busyChanged();
    }

    @Override
    protected void stop() {
        act(() -> groupTalk.stop(chat));
    }

    private void letThemTalk() {
        act(() -> groupTalk.letThemTalk(chat));
    }

    /** Takes back the user's last words and what followed; the words are in the field again. */
    @Override
    protected void undo() {
        act(() -> {
            List<GroupLine> gone = groupTalk.undo(chat);
            if (gone.isEmpty()) {
                Notification.warning(loc.getValue(S_L.MSG_NOTHING_TO_UNDO));
            } else {
                putBack(gone.getFirst().getShown() == null ? gone.getFirst().getText() : null);
            }
        });
    }

    private void askRollBack(GroupLine line) {
        act(() -> {
            int after = groupChatService.countAfter(line);
            if (after == 0) {
                Notification.warning(loc.getValue(S_L.MSG_NOTHING_AFTER));
                return;
            }
            ConfirmDialog.show(String.format(loc.getValue(S_L.MSG_CONFIRM_ROLL_BACK_LINES), after), () -> act(() -> groupTalk.rollBackTo(line)));
        });
    }

    // --- the panel beside the chat ---

    @Override
    protected void fillSide(Div side) throws Exception {
        Button edit = new Button(loc.getValue(S_L.LABEL_EDIT_GROUP_CHAT), Solid.PEN.create(), e -> edit());
        Button letIn = new Button(loc.getValue(S_L.LABEL_LET_SOMEONE_IN), Solid.USER_PLUS.create(), e -> letSomeoneIn());
        side.add(new Div(edit, letIn));
        for (GroupMember member : groupChatService.members(chat)) {
            side.add(person(member));
        }
    }

    private Component person(GroupMember member) throws Exception {
        PersonaCard card = card(member);
        String name = personaCardService.name(card);
        Joi joi = joiService.find(member.getConversation().getJoi().getId());
        Div line = new Div(icon(card.getPicture(), name), new Span(name));
        line.addClassName(SpicyCssStyles.GROUP_PERSON);
        if (member.isPresent()) {
            line.add(button(Solid.COMMENT.create(), S_L.LABEL_LET_SPEAK, () -> act(() -> groupTalk.letSpeak(member))),
                    button(Solid.RIGHT_FROM_BRACKET.create(), S_L.LABEL_SEND_OUT, () -> act(() -> groupTalk.sendOut(member))));
        } else {
            line.addClassName(SpicyCssStyles.GROUP_PERSON_GONE);
            line.add(button(Solid.RIGHT_TO_BRACKET.create(), S_L.LABEL_LET_IN, () -> act(() -> groupTalk.join(chat, card))));
        }
        // made when it is opened: there may be many in the chat
        Div known = new Div();
        Details more = new Details(loc.getValue(S_L.LABEL_WHAT_IS_KNOWN), known);
        more.addOpenedChangeListener(e -> {
            if (e.isOpened() && known.getComponentCount() == 0) {
                act(() -> known.add(new CategoryValuesField(joi, member.getConversation()), memories(PrivateChatService.memoryScope(chat.getProfile()), joi),
                        section(J_L.LABEL_SUMMARIES, new JoiSummariesPart(member.getConversation()), joi)));
            }
        });
        more.setWidthFull();
        return new Div(line, more);
    }

    private void letSomeoneIn() {
        act(() -> {
            Set<Long> there = new HashSet<>();
            for (GroupMember member : groupChatService.present(chat)) {
                there.add(member.getConversation().getJoi().getId());
            }
            List<PersonaCard> others = personaCardService.findPersonas().stream().filter(card -> !there.contains(card.getJoi().getId())).toList();
            if (others.isEmpty()) {
                Notification.warning(loc.getValue(S_L.MSG_NOBODY_ELSE));
                return;
            }
            ListSelectDialog<PersonaCard> dialog = new ListSelectDialog<>(loc.getValue(S_L.LABEL_LET_SOMEONE_IN), loc.getValue(L.LABEL_NAME), card -> {
                try {
                    return personaCardService.name(card);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }, card -> act(() -> groupTalk.join(chat, card)));
            dialog.create();
            dialog.setItems(others);
            dialog.open();
        });
    }

    private void edit() {
        act(() -> {
            GroupChatDialog dialog = new GroupChatDialog(groupChatService.findForUser(chat.getUuid()), stored -> act(() -> {
                chat = stored;
                drawHead();
                onChange.run();
            }));
            dialog.create();
            dialog.open();
        });
    }

    public GroupChat getChat() {
        return chat;
    }

    /** The lines on the page, the oldest first, for tests. */
    public List<GroupLine> getShown() {
        return List.copyOf(shown);
    }

    /** Whether somebody has the word on the page, for tests. */
    public boolean isSpeaking() {
        return speaking != null;
    }

    public void rollBackForTest(GroupLine line) {
        act(() -> groupTalk.rollBackTo(line));
    }
}
