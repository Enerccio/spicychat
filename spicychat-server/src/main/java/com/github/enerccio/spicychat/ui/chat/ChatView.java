package com.github.enerccio.spicychat.ui.chat;

import com.github.enerccio.joi.domain.service.JoiWorkspaceService;
import com.github.enerccio.joi.ui.dialogs.joi.JoiFilesPart;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualEntry;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualFileException;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualFileSystem;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualPath;
import com.github.enerccio.llm.commons.domain.service.agent.WorkspaceLimits;
import com.vaadin.flow.server.streams.DownloadResponse;
import com.vaadin.flow.server.streams.InputStreamDownloadCallback;
import com.vaadin.flow.server.streams.InputStreamDownloadHandler;
import org.apache.commons.io.FileUtils;
import java.io.IOException;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.domain.chat.ChatImages;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.ToolUsage;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatImageService;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.loc.J_L;
import com.github.enerccio.joi.ui.JoiCssStyles;
import com.github.enerccio.joi.ui.JoiJavascriptLibrary;
import com.github.enerccio.joi.ui.dialogs.joi.JoiDialogPart;
import com.github.enerccio.joi.ui.dialogs.joi.JoiMemoriesPart;
import com.github.enerccio.joi.ui.dialogs.joi.JoiSummariesPart;
import com.github.enerccio.joi.ui.dialogs.joi.MessagePromptViewer;
import com.github.enerccio.joi.ui.widgets.LongText;
import com.github.enerccio.llm.commons.bound.ApiRequestAttributes;
import com.github.enerccio.llm.commons.bound.SessionPoint;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.loc.LocalizationKey;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.widgets.LazyLoadIndicator;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.ui.widgets.ScrollPanel;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.github.enerccio.spicychat.ui.widgets.Picture;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.markdown.Markdown;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.server.StreamResource;
import com.vaadin.flow.server.streams.UploadHandler;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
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
public class ChatView extends VerticalLayout {

    /** How many messages a page has. */
    static final int PAGE = 30;
    /** How often the pieces that came meanwhile are drawn. */
    private static final long LIVE_MS = 100;
    /** How much of an argument or a result of a function is shown at first. */
    private static final int TOOL_TEXT = 1500;
    /** How many files other than images go with a message. */
    static final int MAX_FILES = 10;

    @Autowired
    private Localization loc;
    @Autowired
    private ChatService chatService;
    @Autowired
    private ChatMessageService chatMessageService;
    @Autowired
    private ChatImageService chatImageService;
    @Autowired
    private JoiWorkspaceService workspaceService;
    @Autowired
    private PrivateChatService privateChatService;
    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private UserProfileService userProfileService;
    @Autowired
    private JoiService joiService;
    @Autowired
    private UserService userService;
    @Autowired
    private User currentUser;

    private final PersonaCard card;
    private final PrivateChat chat;
    private final Conversation conversation;
    private final Consumer<UserProfile> onProfile;
    private final MessagePromptViewer promptViewer = new MessagePromptViewer();
    private final DateFormat format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);

    private final String name;
    private ScrollPanel panel;
    private LazyLoadIndicator earlierIndicator;
    private Div side;
    private TextArea messageField;
    private Div pendingImages;
    private Upload attach;
    private Button stopButton;
    private Button undoButton;
    private final Element audio = new Element("audio");

    private final List<ChatImageService.Image> pending = new ArrayList<>();
    private final List<PendingFile> pendingFiles = new ArrayList<>();
    /** The scope of the persona's files and memories in this chat. */
    private final String scope;
    private boolean canSee;
    private final List<ChatMessage> shown = new ArrayList<>();
    private final Map<Long, Div> rows = new HashMap<>();
    private boolean hasEarlier;
    /** The turns with no reply yet, the oldest first, and what they wrote so far (written on the model's thread). */
    private final Map<String, Waiting> waiting = new LinkedHashMap<>();
    private final Map<String, Pieces> live = new ConcurrentHashMap<>();
    private Registration watching;

    /** A file that goes with the next message, on the disk until she has answered. */
    private record PendingFile(String name, File file) {
    }

    /** The rows of a turn that is not answered yet. */
    private static final class Waiting {
        final TurnInput input;
        Div row;
        Details typing;
        Markdown reasoning;
        Markdown text;

        Waiting(TurnInput input) {
            this.input = input;
        }
    }

    /** What a running turn thought and wrote so far, and how much of it is drawn. Guarded by itself. */
    private static final class Pieces {
        final StringBuilder reasoning = new StringBuilder();
        final StringBuilder text = new StringBuilder();
        int shownReasoning;
        int shownText;
        boolean drawing;
    }

    /** @param onProfile opens the chat of the same persona with another profile */
    public ChatView(PersonaCard card, PrivateChat chat, Consumer<UserProfile> onProfile) throws Exception {
        this.card = card;
        this.chat = chat;
        this.conversation = chat.getConversation();
        this.onProfile = onProfile;
        this.scope = PrivateChatService.memoryScope(chat.getProfile());
        this.name = personaCardService.name(card);
        addClassName(SpicyCssStyles.CHAT_VIEW);
        setSizeFull();
        setPadding(false);
        setSpacing(false);

        panel = new ScrollPanel();
        panel.addClassName(JoiCssStyles.CHAT_TRANSCRIPT);
        panel.getContent().addClassName(SpicyCssStyles.TALK);
        earlierIndicator = new LazyLoadIndicator(loc.getValue(J_L.MSG_LOADING_EARLIER_MESSAGES));
        panel.setHeader(earlierIndicator);
        panel.getElement().addEventListener("edge-top", e -> loadEarlier());
        VerticalLayout main = new VerticalLayout(panel, compose());
        main.addClassName(SpicyCssStyles.CHAT_MAIN);
        main.setPadding(false);
        main.setSpacing(false);
        main.setFlexGrow(1, panel);
        side = new Div();
        side.addClassName(SpicyCssStyles.CHAT_SIDE);
        side.setVisible(false);
        Div body = new Div(main, side);
        body.addClassName(SpicyCssStyles.CHAT_BODY);
        add(head(), body);
        setFlexGrow(1, body);
        getElement().appendChild(audio);
        addAttachListener(e -> {
            // the pieces of a turn that ran while the view was away are gone: its rows are drawn anew from what comes
            load();
            watch(e.getUI());
        });
        addDetachListener(e -> {
            unwatch();
            if (e.getUI().isClosing()) {
                pendingFiles.forEach(ChatView::discard);
                pendingFiles.clear();
            }
        });
    }

    private Component head() throws Exception {
        Picture picture = new Picture(card.getPicture(), name);
        Span title = new Span(name);
        title.addClassName(SpicyCssStyles.CHAT_HEAD_NAME);
        Div head = new Div(picture, title);
        head.addClassName(SpicyCssStyles.CHAT_HEAD);
        List<UserProfile> profiles = userProfileService.findProfiles();
        if (profiles.size() > 1) {
            Select<UserProfile> as = new Select<>();
            as.setItems(profiles);
            as.setItemLabelGenerator(profile -> String.format(loc.getValue(S_L.LABEL_CHAT_AS), profile.getName()));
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
            head.add(as);
        }
        undoButton = button(Solid.ROTATE_LEFT.create(), S_L.LABEL_UNDO_EXCHANGE, this::undo);
        Button info = button(Solid.CIRCLE_USER.create(), S_L.LABEL_CHAT_SIDE, this::toggleSide);
        head.add(undoButton, info);
        return head;
    }

    private Button button(Component icon, LocalizationKey label, Runnable action) {
        Button button = new Button(icon, e -> action.run());
        button.setThemeName("tertiary small");
        button.setTooltipText(loc.getValue(label));
        button.setAriaLabel(loc.getValue(label));
        return button;
    }

    /** The row under the transcript where the user writes, with the images and files that go along (chosen, pasted or dropped). */
    private Component compose() {
        messageField = new TextArea();
        messageField.setPlaceholder(String.format(loc.getValue(S_L.PLACEHOLDER_MESSAGE), name));
        messageField.setAriaLabel(String.format(loc.getValue(S_L.PLACEHOLDER_MESSAGE), name));
        messageField.setWidthFull();
        messageField.setMinRows(1);
        messageField.setMaxRows(8);
        // the words are on the server when Enter is pressed
        messageField.setValueChangeMode(ValueChangeMode.EAGER);
        pendingImages = new Div();
        pendingImages.addClassName(JoiCssStyles.CHAT_COMPOSE_IMAGES);
        Div field = new Div(pendingImages, messageField);
        field.addClassName(JoiCssStyles.CHAT_COMPOSE_FIELD);

        UploadHandler handler = UploadHandler.toFile((metadata, file) -> uploaded(UI.getCurrent(), metadata.fileName(), metadata.contentType(), file), metadata -> {
            try {
                return chatImageService.newUploadFile();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        attach = new Upload(handler);
        attach.addClassName(JoiCssStyles.CHAT_COMPOSE_UPLOAD);
        attach.setMaxFiles(ChatImageService.MAX_IMAGES + MAX_FILES);
        attach.setMaxFileSize((int) Math.min(Integer.MAX_VALUE, Math.max(ChatImages.MAX_BYTES, maxFileBytes())));
        attach.setDropAllowed(false);
        Button choose = new Button(Solid.PAPERCLIP.create());
        choose.setAriaLabel(loc.getValue(S_L.LABEL_ATTACH_FILE));
        choose.setTooltipText(loc.getValue(S_L.LABEL_ATTACH_FILE));
        attach.setUploadButton(choose);
        attach.addAllFinishedListener(e -> attach.clearFileList());
        attach.addFileRejectedListener(e -> Notification.warning(String.format(loc.getValue(S_L.MSG_FILE_FAILED), e.getErrorMessage())));
        JoiJavascriptLibrary.takeFiles(messageField, attach);

        stopButton = new Button(loc.getValue(L.LABEL_STOP), Solid.STOP.create(), e -> stop());
        stopButton.setVisible(false);
        Button send = new Button(loc.getValue(J_L.LABEL_SEND_MESSAGE), Solid.PAPER_PLANE.create(), e -> send());
        send.setThemeName("primary");
        // Enter sends, Shift+Enter is a new line
        Shortcuts.addShortcutListener(messageField, this::send, Key.ENTER).listenOn(messageField);
        Div compose = new Div(field, attach, stopButton, send);
        compose.addClassName(JoiCssStyles.CHAT_COMPOSE);
        return compose;
    }

    /** The largest file her workspace takes. */
    private long maxFileBytes() {
        try {
            return workspaceService.limits().maxAnyFileBytes();
        } catch (Exception e) {
            return WorkspaceLimits.DEFAULT.maxAnyFileBytes();
        }
    }

    /** An image goes with the words for her to see, any other file into her workspace when the message is sent. */
    private void uploaded(UI ui, String fileName, String mimeType, File file) {
        if (StringUtils.startsWith(mimeType, "image/") && !"image/svg+xml".equals(mimeType)) {
            if (canSee) {
                imageUploaded(ui, file);
            } else {
                discard(new PendingFile(fileName, file));
                ui.access(() -> Notification.warning(loc.getValue(J_L.MSG_CHAT_NO_VISION)));
            }
            return;
        }
        PendingFile added = new PendingFile(fileName, file);
        ui.access(() -> {
            if (pendingFiles.size() >= MAX_FILES) {
                discard(added);
                Notification.warning(String.format(loc.getValue(S_L.MSG_FILES_FULL), MAX_FILES));
                return;
            }
            pendingFiles.add(added);
            showPending();
        });
    }

    private static void discard(PendingFile pending) {
        try {
            Files.deleteIfExists(pending.file().toPath());
        } catch (IOException e) {
            LoggerFactory.getLogger(ChatView.class).warn("The uploaded file {} could not be deleted", pending.file(), e);
        }
    }

    private void imageUploaded(UI ui, File file) {
        try {
            if (pending.size() >= ChatImageService.MAX_IMAGES) {
                Files.deleteIfExists(file.toPath());
                ui.access(() -> Notification.warning(String.format(loc.getValue(J_L.MSG_CHAT_IMAGES_FULL), ChatImageService.MAX_IMAGES)));
                return;
            }
            ChatImageService.Image image = chatImageService.store(file);
            ui.access(() -> {
                pending.add(image);
                showPending();
            });
        } catch (ChatImages.BadImageException e) {
            ui.access(() -> Notification.warning(String.format(loc.getValue(J_L.MSG_CHAT_IMAGE_FAILED), e.getMessage())));
        } catch (Exception e) {
            ui.access(() -> UIUtils.internalServerError(loc, e));
        }
    }

    private void showPending() {
        pendingImages.removeAll();
        for (ChatImageService.Image image : pending) {
            Button remove = button(Solid.XMARK.create(), L.LABEL_REMOVE, () -> {
                pending.remove(image);
                showPending();
            });
            Div thumb = new Div(image(image.id()), remove);
            thumb.addClassName(JoiCssStyles.CHAT_COMPOSE_IMAGE);
            pendingImages.add(thumb);
        }
        for (PendingFile file : pendingFiles) {
            Button remove = button(Solid.XMARK.create(), L.LABEL_REMOVE, () -> {
                pendingFiles.remove(file);
                discard(file);
                showPending();
            });
            Div chip = new Div(Solid.FILE.create(), new Span(file.name()), remove);
            chip.addClassName(SpicyCssStyles.TALK_FILE);
            pendingImages.add(chip);
        }
    }

    private Image image(String uuid) {
        StreamResource resource = new StreamResource("image-" + uuid + ".jpg", () -> {
            try {
                File file = chatImageService.file(uuid);
                return file == null ? InputStream.nullInputStream() : Files.newInputStream(file.toPath());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        resource.setContentType("image/jpeg");
        Image image = new Image(resource, loc.getValue(J_L.LABEL_CHAT_IMAGE));
        image.addClassName(JoiCssStyles.CHAT_IMAGE);
        return image;
    }

    private Component images(List<String> uuids) {
        Div images = new Div();
        images.addClassName(JoiCssStyles.CHAT_IMAGES);
        for (String uuid : uuids) {
            Image image = image(uuid);
            Anchor link = new Anchor(image.getSrc(), "");
            link.setTarget("_blank");
            link.add(image);
            images.add(link);
        }
        return images;
    }

    /** Files of her workspace, each to download; one that is gone is only named. */
    private Component files(List<String> paths) {
        Div list = new Div();
        list.addClassName(SpicyCssStyles.TALK_FILES);
        try {
            VirtualFileSystem files = workspaceService.open(card.getJoi(), scope, JoiWorkspaceService.Access.ALL);
            for (String text : paths) {
                VirtualPath path = files.parse(text);
                VirtualEntry entry = files.stat(path);
                Span name = new Span(path.getName());
                if (entry == null || entry.directory()) {
                    name.addClassNames(SpicyCssStyles.TALK_FILE, SpicyCssStyles.TALK_FILE_GONE);
                    name.setTitle(loc.getValue(S_L.LABEL_FILE_GONE));
                    list.add(name);
                    continue;
                }
                Anchor link = new Anchor(new InputStreamDownloadHandler((InputStreamDownloadCallback) event -> download(path)), "");
                link.getElement().setAttribute("download", true);
                link.add(Solid.FILE_ARROW_DOWN.create(), name);
                link.setTitle(path + ", " + FileUtils.byteCountToDisplaySize(entry.size()));
                link.addClassName(SpicyCssStyles.TALK_FILE);
                list.add(link);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        return list;
    }

    private DownloadResponse download(VirtualPath path) throws IOException {
        try {
            VirtualFileSystem files = workspaceService.open(card.getJoi(), scope, JoiWorkspaceService.Access.ALL);
            VirtualEntry entry = files.stat(path);
            // never shown as a page: a file of hers may be HTML
            return entry == null ? DownloadResponse.error(404) : new DownloadResponse(files.open(path), path.getName(), "application/octet-stream", entry.size());
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    // --- the transcript ---

    /** Shows the latest messages, and marks the chat as seen. */
    public void load() {
        try {
            shown.clear();
            rows.clear();
            panel.removeAll();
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
            canSee = chatImageService.canSee(card.getJoi(), chatService.chatModel(card.getJoi()));
            settle(false);
            JavascriptLibrary.scrollToBottomAfterLayout(panel.getElement());
            privateChatService.seen(chat);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void loadEarlier() {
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

    private void settle(boolean keepPosition) {
        earlierIndicator.setVisible(hasEarlier);
        if (keepPosition) {
            JavascriptLibrary.restoreAnchor(panel.getElement(), panel.getContent().getElement());
        }
        JavascriptLibrary.watchEdge(panel.getElement(), panel.getContent().getElement(), true, hasEarlier);
    }

    /** One exchange: what the user said on the right, her reply on the left. An event has only her reply, a note stands in the middle. */
    private Div row(ChatMessage message) {
        Div row = new Div();
        row.addClassName(SpicyCssStyles.TALK_ROW);
        rows.put(message.getId(), row);
        if (message.getType() == ChatMessageType.LOG) {
            Span note = new Span(StringUtils.defaultString(message.getInput()));
            note.addClassName(SpicyCssStyles.TALK_NOTE);
            row.add(note);
            return row;
        }
        if (message.getType() == ChatMessageType.USER && (StringUtils.isNotBlank(message.getInput()) || !message.imageUuids().isEmpty() || !message.sentFilePaths().isEmpty())) {
            row.add(mine(message.getInput(), message.imageUuids(), message.sentFilePaths()));
        }
        Div bubble = new Div();
        if (StringUtils.isNotBlank(message.getResponseReasoning())) {
            Details reasoning = new Details(loc.getValue(J_L.LABEL_REASONING), markdown(message.getResponseReasoning()));
            reasoning.addClassName(JoiCssStyles.CHAT_REASONING);
            bubble.add(reasoning);
        }
        List<ToolUsage> tools = ToolUsage.fromJson(message.getToolCalls());
        if (!tools.isEmpty()) {
            bubble.add(tools(tools));
        }
        if (!message.toolImageUuids().isEmpty()) {
            bubble.add(images(message.toolImageUuids()));
        }
        if (StringUtils.isNotBlank(message.getResponse())) {
            bubble.add(markdown(message.getResponse()));
        }
        if (!message.madeFilePaths().isEmpty()) {
            bubble.add(files(message.madeFilePaths()));
        }
        Div foot = new Div();
        foot.addClassName(SpicyCssStyles.TALK_FOOT);
        if (message.getSentAt() != null) {
            foot.add(new Span(format.format(message.getSentAt())));
        }
        if (message.getClipResourceId() != null) {
            foot.add(button(Solid.PLAY.create(), J_L.LABEL_PLAY, () -> play(message)));
        }
        foot.add(button(Solid.CIRCLE_INFO.create(), J_L.LABEL_PROMPT_INFO, () -> promptViewer.openInfo(message)),
                button(Solid.CLOCK_ROTATE_LEFT.create(), S_L.LABEL_ROLL_BACK, () -> askRollBack(message)));
        bubble.add(foot);
        row.add(hers(bubble));
        return row;
    }

    private Component mine(String text, List<String> images, List<String> files) {
        Div bubble = new Div();
        bubble.addClassName(SpicyCssStyles.TALK_BUBBLE);
        if (!images.isEmpty()) {
            bubble.add(images(images));
        }
        if (!files.isEmpty()) {
            bubble.add(files(files));
        }
        bubble.add(new Text(StringUtils.defaultString(text)));
        Div line = new Div(bubble, icon(chat.getProfile().getPicture(), chat.getProfile().getName()));
        line.addClassName(SpicyCssStyles.TALK_MINE);
        return line;
    }

    private Component hers(Div bubble) {
        bubble.addClassName(SpicyCssStyles.TALK_BUBBLE);
        Div line = new Div(icon(card.getPicture(), name), bubble);
        line.addClassName(SpicyCssStyles.TALK_HERS);
        return line;
    }

    private static Component icon(String picture, String name) {
        Div icon = new Div(new Picture(picture, name));
        icon.addClassName(SpicyCssStyles.TALK_ICON);
        return icon;
    }

    private static Markdown markdown(String text) {
        Markdown markdown = new Markdown(text);
        markdown.addClassName(JoiCssStyles.CHAT_MARKDOWN);
        return markdown;
    }

    /** What she called on the way, folded. */
    private Component tools(List<ToolUsage> tools) {
        Div list = new Div();
        List<String> names = new ArrayList<>();
        for (ToolUsage tool : tools) {
            if (!names.contains(tool.name())) {
                names.add(tool.name());
            }
            Div entry = new Div(new Span(tool.name()));
            entry.addClassName(JoiCssStyles.CHAT_TOOL);
            if (tool.failed()) {
                entry.addClassName(JoiCssStyles.CHAT_TOOL_FAILED);
            }
            if (StringUtils.isNotBlank(tool.arguments())) {
                entry.add(new LongText(tool.arguments(), TOOL_TEXT, loc.getValue(J_L.LABEL_SHOW_ALL)));
            }
            if (StringUtils.isNotBlank(tool.result())) {
                entry.add(new LongText("→ " + tool.result(), TOOL_TEXT, loc.getValue(J_L.LABEL_SHOW_ALL)));
            }
            list.add(entry);
        }
        Details details = new Details(loc.getValue(J_L.LABEL_TOOL_CALLS) + ": " + String.join(", ", names), list);
        details.addClassName(JoiCssStyles.CHAT_TOOLS);
        return details;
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

    private void watch(UI ui) {
        unwatch();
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

    private static void onPage(UI ui, Runnable what) {
        try {
            ui.access(what::run);
        } catch (UIDetachedException e) {
            // the page is gone
        }
    }

    private void unwatch() {
        if (watching != null) {
            watching.unregister();
            watching = null;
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
        busyChanged();
        followEnd();
    }

    private void drawWaiting(Waiting w) {
        w.row = new Div();
        w.row.addClassName(SpicyCssStyles.TALK_ROW);
        if (!w.input.isEvent()) {
            w.row.add(mine(w.input.text(), w.input.images(), w.input.files()));
        }
        w.reasoning = markdown("");
        w.typing = new Details(loc.getValue(S_L.MSG_TYPING), w.reasoning);
        w.typing.addClassNames(JoiCssStyles.CHAT_REASONING, SpicyCssStyles.TALK_TYPING);
        w.text = markdown("");
        w.row.add(hers(new Div(w.typing, w.text)));
    }

    /** A piece came, on the model's thread: it is drawn with the others of the next moment. */
    private void came(UI ui, String turn, Consumer<Pieces> what) {
        Pieces pieces = live.computeIfAbsent(turn, _ -> new Pieces());
        boolean ask;
        synchronized (pieces) {
            what.accept(pieces);
            ask = !pieces.drawing;
            pieces.drawing = true;
        }
        if (ask) {
            CompletableFuture.delayedExecutor(LIVE_MS, TimeUnit.MILLISECONDS).execute(() -> onPage(ui, () -> draw(turn)));
        }
    }

    private void draw(String turn) {
        Pieces pieces = live.get(turn);
        if (pieces == null) {
            return;
        }
        Waiting w = waiting.get(turn);
        String reasoning;
        String text;
        synchronized (pieces) {
            pieces.drawing = false;
            if (w == null) {
                return;
            }
            reasoning = pieces.reasoning.substring(pieces.shownReasoning);
            text = pieces.text.substring(pieces.shownText);
            pieces.shownReasoning = pieces.reasoning.length();
            pieces.shownText = pieces.text.length();
        }
        if (!reasoning.isEmpty()) {
            w.reasoning.appendContent(reasoning);
        }
        if (!text.isEmpty()) {
            w.text.appendContent(text);
        }
        followEnd();
    }

    /** The turn ended: what it stored takes the place of its rows; nothing when it was stopped before she said anything. */
    private void answered(String turn, ChatMessage message) {
        Waiting done = turn == null ? null : waiting.remove(turn);
        if (done != null) {
            panel.remove(done.row);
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
        stopButton.setVisible(!waiting.isEmpty());
        undoButton.setEnabled(waiting.isEmpty());
    }

    /** Scrolls to the new end, unless the user has scrolled up to read. */
    private void followEnd() {
        panel.getElement().executeJs("""
                if (this._stick === false) return;
                requestAnimationFrame(() => { this.scrollTop = this.scrollHeight; this._lastTop = this.scrollTop; });
                """);
    }

    // --- what the user does ---

    private void send() {
        String text = StringUtils.strip(StringUtils.defaultString(messageField.getValue()));
        List<String> images = pending.stream().map(ChatImageService.Image::id).toList();
        List<PendingFile> files = List.copyOf(pendingFiles);
        if (text.isEmpty() && images.isEmpty() && files.isEmpty()) {
            return;
        }
        Joi joi;
        User owner;
        try {
            // as she is set up now
            joi = joiService.find(card.getJoi().getId());
            owner = userService.find(currentUser.getId());
            chatService.checkImages(joi, images);
        } catch (ChatService.NoVisionException e) {
            Notification.warning(loc.getValue(J_L.MSG_CHAT_NO_VISION));
            return;
        } catch (ChatService.NoModelException | IllegalArgumentException e) {
            Notification.warning(String.format(loc.getValue(J_L.MSG_CHAT_SEND_FAILED), e.getMessage()));
            return;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        List<String> paths = new ArrayList<>();
        try {
            for (PendingFile file : files) {
                paths.add(workspaceService.receive(joi, scope, file.name(), file.file().toPath()).toString());
            }
        } catch (Exception e) {
            takeOut(joi, paths);
            if (e instanceof VirtualFileException) {
                Notification.warning(String.format(loc.getValue(S_L.MSG_FILE_FAILED), e.getMessage()));
            } else {
                UIUtils.internalServerError(loc, e);
            }
            return;
        }
        Unsent unsent = new Unsent(text, List.copyOf(pending), files, new Date());
        messageField.clear();
        pending.clear();
        pendingFiles.clear();
        showPending();
        ask(joi, owner, new TurnInput(text, null, true, false, null, images).in(conversation).withFiles(paths), unsent);
    }

    /** What the user sent, as it was in the field: it comes back when nothing of the turn is stored. */
    private record Unsent(String text, List<ChatImageService.Image> images, List<PendingFile> files, Date at) {
    }

    private void takeOut(Joi joi, List<String> paths) {
        try {
            workspaceService.delete(joi, scope, paths);
        } catch (Exception e) {
            LoggerFactory.getLogger(ChatView.class).warn("The files of a message that was not sent could not be deleted", e);
        }
    }

    /** Whether the message is in the chat, though its turn failed or was stopped. */
    private boolean stored(Joi joi, TurnInput input, Unsent unsent) {
        try {
            return chatMessageService.findLatest(joi, conversation, 10).stream().anyMatch(message -> message.getType() == ChatMessageType.USER
                    && !message.getSentAt().before(unsent.at()) && StringUtils.defaultString(message.getInput()).endsWith(input.text())
                    && message.sentFilePaths().equals(input.files()));
        } catch (Exception e) {
            LoggerFactory.getLogger(ChatView.class).warn("The chat could not be read", e);
            return true;
        }
    }

    /** Asks in a request scope of the user that outlives this request; the view is told as every view of the chat is ({@link #watch}). */
    private void ask(Joi joi, User owner, TurnInput input, Unsent unsent) {
        UI ui = UI.getCurrent();
        Thread.ofVirtual().name("private-chat").start(() -> {
            try (ApiRequestAttributes attributes = new ApiRequestAttributes(owner, new SessionPoint()); InRequestScope _ = new InRequestScope(attributes)) {
                Throwable failure = null;
                try {
                    chatService.chat(joi, input, null).get();
                } catch (ExecutionException e) {
                    failure = e.getCause() == null ? e : e.getCause();
                } catch (Exception e) {
                    failure = e;
                }
                if (failure == null || stored(joi, input, unsent)) {
                    unsent.files().forEach(ChatView::discard);
                } else {
                    takeOut(joi, input.files());
                    onPage(ui, () -> putBack(unsent));
                }
                if (failure != null && !(failure instanceof CancellationException) && !(failure instanceof InterruptedException)) {
                    String why = StringUtils.defaultIfBlank(failure.getMessage(), failure.getClass().getSimpleName());
                    onPage(ui, () -> Notification.warning(String.format(loc.getValue(J_L.MSG_CHAT_SEND_FAILED), why)));
                }
            }
        });
    }

    /** Puts what was not sent back, before what the user has added since. */
    private void putBack(Unsent unsent) {
        putBack(unsent.text());
        pending.addAll(0, unsent.images());
        pendingFiles.addAll(0, unsent.files());
        showPending();
    }

    /** Puts the words back into the field, unless the user has written others. */
    private void putBack(String text) {
        if (StringUtils.isBlank(messageField.getValue()) && StringUtils.isNotBlank(text)) {
            messageField.setValue(text);
        }
    }

    private void stop() {
        chatService.stop(card.getJoi(), conversation);
    }

    /** Takes the last exchange back; what the user had said is in the field again. */
    private void undo() {
        try {
            List<ChatMessage> gone = privateChatService.undo(chat);
            if (gone.isEmpty()) {
                Notification.warning(loc.getValue(S_L.MSG_NOTHING_TO_UNDO));
                return;
            }
            putBack(gone.getFirst().getInput());
            load();
        } catch (IllegalStateException e) {
            Notification.warning(loc.getValue(S_L.MSG_STILL_ANSWERING));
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

    private void toggleSide() {
        if (side.isVisible()) {
            side.setVisible(false);
            side.removeAll();
            return;
        }
        try {
            Joi joi = joiService.find(card.getJoi().getId());
            Picture picture = new Picture(card.getPicture(), name);
            Span title = new Span(name + (card.getAge() == null ? "" : ", " + card.getAge()));
            title.addClassName(SpicyCssStyles.CHAT_HEAD_NAME);
            Div persona = new Div(picture, title, markdown(StringUtils.defaultString(card.getAbout()).replace("{{char}}", name).replace("{{user}}", chat.getProfile().getName())));
            persona.addClassName(SpicyCssStyles.PERSONA_INFO);
            side.add(persona, section(J_L.LABEL_MEMORIES, new JoiMemoriesPart(PrivateChatService.memoryScope(chat.getProfile())), joi),
                    section(J_L.LABEL_SUMMARIES, new JoiSummariesPart(conversation), joi), files(joi));
            side.setVisible(true);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private Component files(Joi joi) throws Exception {
        Details section = section(J_L.LABEL_FILES, new JoiFilesPart(scope, true), joi);
        section.addClassName(SpicyCssStyles.SIDE_FILES);
        return section;
    }

    /** A folded part, loaded each time it is opened. */
    private Details section(LocalizationKey label, JoiDialogPart part, Joi joi) throws Exception {
        Details details = new Details(loc.getValue(label), part.create());
        details.setWidthFull();
        details.addOpenedChangeListener(e -> {
            if (e.isOpened()) {
                try {
                    part.load(joi);
                } catch (Exception ex) {
                    UIUtils.internalServerError(loc, ex);
                }
            }
        });
        return details;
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

    /** For tests. */
    public TextArea getMessageField() {
        return messageField;
    }

    /** Whether a turn waits for its reply here, for tests. */
    public boolean isWaiting() {
        return !waiting.isEmpty();
    }

    /** What the buttons do, for tests. */
    public void sendForTest(String text) {
        messageField.setValue(text);
        send();
    }

    /** A file as the user attaches it, for tests. */
    public void attachForTest(String fileName, String mimeType, File file) {
        uploaded(UI.getCurrent(), fileName, mimeType, file);
    }

    public int getAttached() {
        return pending.size() + pendingFiles.size();
    }

    public void undoForTest() {
        undo();
    }

    public void rollBackForTest(ChatMessage message) {
        rollBack(message);
    }

    public void toggleSideForTest() {
        toggleSide();
    }
}
