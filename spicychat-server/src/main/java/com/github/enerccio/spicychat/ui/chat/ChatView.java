package com.github.enerccio.spicychat.ui.chat;

import com.github.enerccio.spicychat.chat.VoiceTools;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.SaidPart;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatImageService;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.BodyService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.ModelService;
import com.github.enerccio.joi.loc.J_L;
import com.github.enerccio.joi.ui.dialogs.joi.JoiFilesPart;
import com.github.enerccio.joi.ui.dialogs.joi.JoiSummariesPart;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualFileException;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.chat.PrivateTalk;
import com.github.enerccio.spicychat.chat.Actions;
import com.github.enerccio.spicychat.chat.Reactions;
import com.github.enerccio.spicychat.chat.Requests;
import com.github.enerccio.spicychat.chat.Wakes;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.model.WakesUp;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.GroupChatService.SentFile;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.github.enerccio.spicychat.ui.video.VideoStage;
import com.github.enerccio.spicychat.ui.widgets.CategoryValuesField;
import com.github.enerccio.spicychat.ui.widgets.Picture;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.server.StreamResource;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * A private chat, as a messenger shows one: the user's bubbles on the right, hers on the left with her picture. While she thinks it says "Typing…",
 * which opens to what she thinks; what she writes appears as it comes. The user stops her, takes back the last exchange, or rolls back to any message.
 * The panel beside it has the persona, what she remembers of this profile, and the summaries of this chat.
 * <p>
 * It follows the conversation ({@code ChatService.Feed}), so two views of the same chat show the same.
 */
@Configurable(preConstruction = true)
public class ChatView extends TalkView {

    @Autowired
    private ChatService chatService;
    @Autowired
    private ChatMessageService chatMessageService;
    @Autowired
    private PrivateChatService privateChatService;
    @Autowired
    private JoiService joiService;
    @Autowired
    private BodyService bodyService;
    @Autowired
    private ModelService modelService;
    @Autowired
    private PrivateTalk privateTalk;

    private final PersonaCard card;
    private final PrivateChat chat;
    private final Conversation conversation;
    private final Consumer<UserProfile> onProfile;

    private final String name;
    private final Element audio = new Element("audio");

    /** The scope of the persona's files and memories in this chat. */
    private final String scope;
    private final List<ChatMessage> shown = new ArrayList<>();
    private final Map<Long, Div> rows = new HashMap<>();
    /** The turns with no reply yet, the oldest first, and what they wrote so far (written on the model's thread). */
    private final Map<String, Waiting> waiting = new LinkedHashMap<>();
    private final Map<String, Pieces> live = new ConcurrentHashMap<>();
    private Registration watching;
    private Registration watchingReactions;
    /** The medium of the chat lets messages be tagged. */
    private boolean canReact;
    private Button videoButton;
    /** Her body behind the chat, null while the video is off. */
    private VideoStage video;

    /** The rows of a turn that is not answered yet. */
    private static final class Waiting {
        final TurnInput input;
        Div row;
        Typing typing;

        Waiting(TurnInput input) {
            this.input = input;
        }
    }

    /** @param onProfile opens the chat of the same persona with another profile */
    public ChatView(PersonaCard card, PrivateChat chat, Consumer<UserProfile> onProfile) throws Exception {
        this.card = card;
        this.chat = chat;
        this.conversation = chat.getConversation();
        this.onProfile = onProfile;
        this.scope = PrivateChatService.memoryScope(chat.getProfile());
        this.name = personaCardService.name(card);
        build(name);
        getElement().appendChild(audio);
    }

    @Override
    protected void updatePictures() throws Exception {
        updatePicture(card);
        updatePicture(chat.getProfile());
    }

    @Override
    protected WakesUp wakesUp() {
        return chat;
    }

    @Override
    protected Component head() throws Exception {
        Picture picture = new Picture(card.getPicture(), name);
        Span title = new Span(name);
        title.addClassName(SpicyCssStyles.CHAT_HEAD_NAME);
        Div head = new Div(picture, title);
        head.addClassName(SpicyCssStyles.CHAT_HEAD);
        Div tools = new Div();
        tools.addClassName(SpicyCssStyles.CHAT_HEAD_TOOLS);
        head.add(tools);
        List<UserProfile> profiles = userProfileService.findProfiles();
        if (profiles.size() > 1) {
            Select<UserProfile> as = new Select<>();
            as.setItems(profiles);
            as.setItemLabelGenerator(profile -> String.format(loc.getValue(S_L.LABEL_CHAT_AS), profile.getHandle()));
            UserProfile mine = profiles.stream().filter(profile -> profile.getId().equals(chat.getProfile().getId())).findFirst().orElse(null);
            as.setValue(mine);
            as.setAriaLabel(loc.getValue(S_L.LABEL_PROFILE));
            as.addValueChangeListener(e -> {
                if (e.isFromClient() && e.getValue() != null) {
                    // this tab stays the chat of its profile, the other one opens in its own
                    as.setValue(mine);
                    onProfile.accept(e.getValue());
                }
            });
            tools.add(as);
        }
        Button info = button(Solid.CIRCLE_USER.create(), S_L.LABEL_CHAT_SIDE, this::toggleSide);
        videoButton = button(Solid.VIDEO.create(), S_L.LABEL_VIDEO, this::toggleVideo);
        tools.add(undoButton, wakeButton, videoButton, info);
        return head;
    }

    // --- the video ---

    private void toggleVideo() {
        if (video != null) {
            hush();
            main.remove(video);
            video = null;
        } else {
            video = new VideoStage(card.getJoi(), conversation);
            video.setOnSpeaking(this::busyChanged);
            main.addComponentAsFirst(video);
        }
        main.setClassName(SpicyCssStyles.CHAT_MAIN_VIDEO, video != null);
        videoButton.setIcon(video != null ? Solid.VIDEO_SLASH.create() : Solid.VIDEO.create());
        String text = loc.getValue(video != null ? S_L.LABEL_VIDEO_OFF : S_L.LABEL_VIDEO);
        videoButton.setTooltipText(text);
        videoButton.setAriaLabel(text);
        busyChanged();
        followEnd();
    }

    /** Ends what she still says of a reply that is written. */
    private void hush() {
        if (video != null) {
            video.hush();
            if (waiting.isEmpty()) {
                // the pieces of her voice that are not rendered yet
                chatService.stop(card.getJoi(), conversation);
            }
        }
    }

    // --- the transcript ---

    @Override
    public void load() {
        try {
            shown.clear();
            rows.clear();
            panel.removeAll();
            canReact = canReact(conversation);
            List<ChatMessage> latest = chatMessageService.findLatest(card.getJoi(), conversation, PAGE + 1);
            hasEarlier = latest.size() > PAGE;
            if (hasEarlier) {
                latest = latest.subList(1, latest.size());
            }
            for (ChatMessage message : latest) {
                panel.add(row(message));
            }
            shown.addAll(latest);
            waiting.forEach((turn, w) -> {
                Pieces pieces = live.get(turn);
                if (pieces != null) {
                    synchronized (pieces) {
                        pieces.shownReasoning = 0;
                        pieces.shownText = 0;
                    }
                }
                drawWaiting(w);
                panel.add(w.row);
                draw(turn);
            });
            busyChanged();
            videoButton.setVisible(video != null || VideoStage.shows(card.getJoi(), bodyService, modelService));
            canSee = chatImageService.canSee(card.getJoi(), chatService.chatModel(card.getJoi()));
            settle(false);
            JavascriptLibrary.scrollToBottomAfterLayout(panel.getElement());
            privateChatService.seen(chat);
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
            List<ChatMessage> earlier = chatMessageService.findBefore(card.getJoi(), shown.getFirst(), PAGE + 1);
            hasEarlier = earlier.size() > PAGE;
            if (hasEarlier) {
                earlier = earlier.subList(1, earlier.size());
            }
            for (ChatMessage message : earlier.reversed()) {
                panel.addComponentAsFirst(row(message));
            }
            shown.addAll(0, earlier);
            settle(true);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** One exchange: what the user said on the right, her reply on the left. An event has only her reply, a note stands in the middle. */
    private Div row(ChatMessage message) {
        Div row = new Div();
        row.addClassName(SpicyCssStyles.TALK_ROW);
        rows.put(message.getId(), row);
        if (message.getType() == ChatMessageType.LOG) {
            row.add(note(StringUtils.defaultString(message.getInput())));
            return row;
        }
        if (Wakes.onHerOwn(message) && Requests.silent(message)) {
            // she thought of writing and did not: the user has nothing to see
            row.setVisible(false);
            return row;
        }
        row.addClassName(SpicyCssStyles.TALK_SAID);
        if (message.getType() == ChatMessageType.USER && (StringUtils.isNotBlank(message.getInput()) || !message.imageUuids().isEmpty() || !message.sentFilePaths().isEmpty())) {
            row.add(said(message.shownParts(), reactions(Reactions.onUsers(message, name), _ -> {
            })));
        }
        Div bubble = new Div();
        before(bubble, message);
        if (StringUtils.isNotBlank(message.getResponse())) {
            bubble.add(markdown(message.getResponse()));
        }
        if (!message.madeFilePaths().isEmpty()) {
            bubble.add(files(card.getJoi(), scope, message.madeFilePaths(), VoiceTools.of(message)));
        }
        Requests.Asked asked = Requests.of(message);
        if (asked != null) {
            bubble.add(request(asked, message.getUuid()));
        }
        Div foot = new Div();
        foot.addClassName(SpicyCssStyles.TALK_FOOT);
        if (message.getSentAt() != null) {
            foot.add(new Span(format.format(message.getSentAt())));
        }
        if (message.getClipResourceId() != null) {
            foot.add(button(Solid.PLAY.create(), J_L.LABEL_PLAY, () -> play(message)));
        }
        boolean said = !Requests.silent(message);
        Consumer<String> react = reacting(emoji -> reactions.react(chat, message, emoji));
        if (said && canReact) {
            foot.add(reactButton(react));
        }
        foot.add(button(Solid.CIRCLE_INFO.create(), J_L.LABEL_PROMPT_INFO, () -> promptViewer.openInfo(message)),
                button(Solid.CLOCK_ROTATE_LEFT.create(), S_L.LABEL_ROLL_BACK, () -> askRollBack(message)));
        if (PrivateTalk.canRegenerate(message)) {
            foot.add(regenerateButton(() -> regenerate(message)));
        }
        String only = said ? null : Reactions.ofPersona(message);
        if (only != null) {
            // an emoji was her whole answer
            Div note = new Div(new Span(String.format(loc.getValue(S_L.MSG_REACTS), name, only)), foot);
            note.addClassName(SpicyCssStyles.TALK_NOTE);
            row.add(note);
            return row;
        }
        Component tagged = reactions(Reactions.onHers(message, chat.getProfile()), react);
        if (tagged != null) {
            bubble.add(tagged);
        }
        bubble.add(foot);
        row.add(theirs(card.getPicture(), name, bubble));
        return row;
    }

    private void play(ChatMessage message) {
        try {
            File file = chatMessageService.clipFile(message);
            if (file == null || !file.isFile()) {
                return;
            }
            StreamResource resource = new StreamResource("voice-" + message.getId() + (file.getName().endsWith(".mp3") ? ".mp3" : ".wav"), () -> {
                try {
                    return Files.newInputStream(file.toPath());
                } catch (IOException e) {
                    return InputStream.nullInputStream();
                }
            });
            resource.setContentType(chatMessageService.clipMime(message));
            audio.callJsFunction("pause");
            audio.setAttribute("src", resource);
            audio.callJsFunction("play");
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    // --- what comes while she answers ---

    @Override
    protected void watch(UI ui) {
        unwatch();
        watchingReactions = reactions.watch(chat, exchange -> onPage(ui, () -> reacted(exchange)));
        watching = chatService.watch(card.getJoi(), conversation, new ChatService.Feed() {
            @Override
            public void queued(String turn, TurnInput input, Date at) {
                onPage(ui, () -> asked(turn, input));
            }

            @Override
            public void reasoning(String turn, String delta) {
                came(ui, turn, pieces -> pieces.reasoning.append(delta));
            }

            @Override
            public void text(String turn, String delta) {
                came(ui, turn, pieces -> pieces.text.append(delta));
                if (video != null) {
                    onPage(ui, () -> ifVideo(VideoStage::writes));
                }
            }

            @Override
            public void finished(String turn, ChatMessage message) {
                live.remove(turn);
                onPage(ui, () -> answered(turn, message));
            }

            @Override
            public void logged(ChatMessage message) {
                onPage(ui, () -> answered(null, message));
            }

            @Override
            public void voiced(ChatMessage message) {
                onPage(ui, () -> refresh(message));
            }

            @Override
            public void takenBack(ChatMessage first) {
                onPage(ui, ChatView.this::load);
            }
        });
    }

    /** The emojis at an exchange changed. */
    private void reacted(String exchange) {
        try {
            Long id = chatMessageService.find(exchange);
            ChatMessage message = id == null ? null : chatMessageService.find(id);
            if (message != null) {
                refresh(message);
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
        // nothing tells how these end while the view is away; what they store is there when it comes back
        waiting.clear();
        live.clear();
    }

    private void asked(String turn, TurnInput input) {
        if (waiting.containsKey(turn)) {
            return;
        }
        Waiting w = new Waiting(input);
        drawWaiting(w);
        waiting.put(turn, w);
        panel.add(w.row);
        draw(turn);
        ifVideo(VideoStage::asked);
        busyChanged();
        followEnd();
    }

    private void ifVideo(Consumer<VideoStage> what) {
        if (video != null) {
            what.accept(video);
        }
    }

    /** What the user said and did before she answered, each with its own bubble; the emojis stand at the last one. */
    private Component[] said(List<SaidPart> parts, Component reactions) {
        return parts.stream().map(part -> {
            Component at = part == parts.getLast() ? reactions : null;
            return part.action() ? action(part.text(), at, null) : mine(chat.getProfile(), part.text(), part.images().isEmpty() ? null : images(part.images()),
                    part.files().isEmpty() ? null : files(card.getJoi(), scope, part.files()), at, null);
        }).toArray(Component[]::new);
    }

    private void drawWaiting(Waiting w) {
        w.row = new Div();
        w.row.addClassNames(SpicyCssStyles.TALK_ROW, SpicyCssStyles.TALK_SAID);
        if (!w.input.isEvent()) {
            w.row.add(said(w.input.shownParts(), null));
        }
        w.typing = new Typing();
        w.row.add(theirs(card.getPicture(), name, w.typing.bubble));
    }

    private void came(UI ui, String turn, Consumer<Pieces> what) {
        came(ui, live.computeIfAbsent(turn, _ -> new Pieces()), what, () -> draw(turn));
    }

    private void draw(String turn) {
        Pieces pieces = live.get(turn);
        if (pieces != null) {
            Waiting w = waiting.get(turn);
            draw(pieces, w == null ? null : w.typing);
        }
    }

    /** The turn ended: what it stored takes the place of its rows; nothing when it was stopped before she said anything. */
    private void answered(String turn, ChatMessage message) {
        Waiting done = turn == null ? null : waiting.remove(turn);
        if (done != null) {
            panel.remove(done.row);
            ifVideo(VideoStage::wrote);
        }
        if (message != null && !rows.containsKey(message.getId())) {
            Div row = row(message);
            if (waiting.isEmpty()) {
                panel.add(row);
            } else {
                panel.getContent().addComponentAtIndex(panel.getContent().indexOf(waiting.values().iterator().next().row), row);
            }
            shown.add(message);
            try {
                privateChatService.seen(chat);
            } catch (Exception e) {
                LoggerFactory.getLogger(ChatView.class).warn("The chat could not be marked as seen", e);
            }
        }
        busyChanged();
        followEnd();
    }

    private void refresh(ChatMessage message) {
        Div old = rows.get(message.getId());
        if (old != null) {
            int at = panel.getContent().indexOf(old);
            panel.getContent().remove(old);
            panel.getContent().addComponentAtIndex(at, row(message));
        }
    }

    private void busyChanged() {
        stopButton.setVisible(!waiting.isEmpty() || video != null && video.isSpeaking());
        undoButton.setEnabled(waiting.isEmpty());
        // what the user has said already is the answer
        showForced(waiting.isEmpty() ? Requests.forced(Requests.openIn(shown)) : null);
    }

    // --- what the user does ---

    @Override
    protected void send() {
        String text = StringUtils.strip(StringUtils.defaultString(messageField.getValue()));
        List<String> images = pending.stream().map(ChatImageService.Image::id).toList();
        List<PendingFile> files = List.copyOf(pendingFiles);
        if (text.isEmpty() && images.isEmpty() && files.isEmpty()) {
            return;
        }
        // she stops talking when she is talked to
        hush();
        UI ui = UI.getCurrent();
        Unsent unsent = new Unsent(text, List.copyOf(pending), files, new Date());
        try {
            privateTalk.say(chat, text, images, files.stream().map(file -> new SentFile(file.name(), file.mimeType(), file.file())).toList(), (stored, why) -> {
                if (!stored) {
                    onPage(ui, () -> putBack(unsent));
                }
                if (why != null) {
                    onPage(ui, () -> Notification.warning(String.format(loc.getValue(J_L.MSG_CHAT_SEND_FAILED), why)));
                }
            });
        } catch (ChatService.NoVisionException e) {
            Notification.warning(loc.getValue(J_L.MSG_CHAT_NO_VISION));
            return;
        } catch (ChatService.NoModelException | IllegalArgumentException e) {
            Notification.warning(String.format(loc.getValue(J_L.MSG_CHAT_SEND_FAILED), e.getMessage()));
            return;
        } catch (VirtualFileException e) {
            Notification.warning(String.format(loc.getValue(S_L.MSG_FILE_FAILED), e.getMessage()));
            return;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        messageField.clear();
        pending.clear();
        pendingFiles.clear();
        showPending();
    }

    @Override
    protected void act(String id, List<String> entered) throws Exception {
        Actions.Done done = actions.perform(chat, id, entered);
        hush();
        UI ui = UI.getCurrent();
        privateTalk.act(chat, done, (_, why) -> {
            if (why != null) {
                onPage(ui, () -> Notification.warning(String.format(loc.getValue(J_L.MSG_CHAT_SEND_FAILED), why)));
            }
        });
    }

    @Override
    protected void answer(String exchange, boolean yes) throws Exception {
        UI ui = UI.getCurrent();
        privateTalk.answer(chat, exchange, yes, (_, why) -> {
            if (why != null) {
                onPage(ui, () -> Notification.warning(String.format(loc.getValue(J_L.MSG_CHAT_SEND_FAILED), why)));
            }
        });
        hush();
    }

    @Override
    protected void stop() {
        ifVideo(VideoStage::hush);
        chatService.stop(card.getJoi(), conversation);
    }

    /** Takes the last exchange back; what the user had said is in the field again. */
    @Override
    protected void undo() {
        try {
            List<ChatMessage> gone = privateChatService.undo(chat);
            if (gone.isEmpty()) {
                Notification.warning(loc.getValue(S_L.MSG_NOTHING_TO_UNDO));
                return;
            }
            putBack(Actions.words(gone.getFirst()));
            load();
        } catch (IllegalStateException e) {
            Notification.warning(loc.getValue(S_L.MSG_STILL_ANSWERING));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void regenerate(ChatMessage message) {
        hush();
        UI ui = UI.getCurrent();
        try {
            privateTalk.regenerate(chat, message, (words, why) -> onPage(ui, () -> {
                putBack(words);
                if (why != null) {
                    Notification.warning(String.format(loc.getValue(J_L.MSG_CHAT_SEND_FAILED), why));
                }
            }));
        } catch (IllegalStateException e) {
            Notification.warning(loc.getValue(S_L.MSG_STILL_ANSWERING));
        } catch (ChatService.NoVisionException e) {
            Notification.warning(loc.getValue(J_L.MSG_CHAT_NO_VISION));
        } catch (ChatService.NoModelException | IllegalArgumentException e) {
            Notification.warning(String.format(loc.getValue(J_L.MSG_CHAT_SEND_FAILED), e.getMessage()));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void askRollBack(ChatMessage message) {
        try {
            int after = privateChatService.countAfter(message);
            if (after == 0) {
                Notification.warning(loc.getValue(S_L.MSG_NOTHING_AFTER));
                return;
            }
            ConfirmDialog.show(String.format(loc.getValue(S_L.MSG_CONFIRM_ROLL_BACK), after), () -> rollBack(message));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void rollBack(ChatMessage message) {
        try {
            privateChatService.rollBackTo(message);
            load();
        } catch (IllegalStateException e) {
            Notification.warning(loc.getValue(S_L.MSG_STILL_ANSWERING));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    // --- the panel beside the chat ---

    @Override
    protected void fillSide(Div side) throws Exception {
        Joi joi = joiService.find(card.getJoi().getId());
        Picture picture = new Picture(card.getPicture(), name);
        Span title = new Span(name + (card.getAge() == null ? "" : ", " + card.getAge()));
        title.addClassName(SpicyCssStyles.CHAT_HEAD_NAME);
        Div persona = new Div(picture, title, markdown(StringUtils.defaultString(card.getAbout()).replace("{{char}}", name).replace("{{user}}", chat.getProfile().getName())));
        persona.addClassName(SpicyCssStyles.PERSONA_INFO);
        side.add(persona, new CategoryValuesField(joi, conversation), memories(scope, joi), section(J_L.LABEL_SUMMARIES, new JoiSummariesPart(conversation), joi), files(joi));
    }

    private Component files(Joi joi) throws Exception {
        Details section = section(J_L.LABEL_FILES, new JoiFilesPart(scope, true), joi);
        section.addClassName(SpicyCssStyles.SIDE_FILES);
        return section;
    }

    public PersonaCard getCard() {
        return card;
    }

    public PrivateChat getChat() {
        return chat;
    }

    /** The messages on the page, the oldest first, for tests. */
    public List<ChatMessage> getShown() {
        return List.copyOf(shown);
    }

    /** Whether a turn waits for its reply here, for tests. */
    public boolean isWaiting() {
        return !waiting.isEmpty();
    }

    /** Turns the video on or off, for tests. @return her body, null when it is off */
    public VideoStage toggleVideoForTest() {
        toggleVideo();
        return video;
    }

    public Button getVideoButton() {
        return videoButton;
    }

    public void regenerateForTest(ChatMessage message) {
        regenerate(message);
    }

    public void rollBackForTest(ChatMessage message) {
        rollBack(message);
    }

}
