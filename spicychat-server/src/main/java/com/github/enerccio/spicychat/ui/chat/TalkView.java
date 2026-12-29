package com.github.enerccio.spicychat.ui.chat;

import java.util.Map;
import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.domain.chat.ChatImages;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.ToolUsage;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatImageService;
import com.github.enerccio.joi.domain.service.JoiWorkspaceService;
import com.github.enerccio.joi.loc.J_L;
import com.github.enerccio.joi.ui.JoiCssStyles;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.joi.ui.JoiJavascriptLibrary;
import com.github.enerccio.joi.ui.dialogs.joi.JoiDialogPart;
import com.github.enerccio.joi.ui.dialogs.joi.JoiMemoriesPart;
import com.github.enerccio.joi.ui.dialogs.joi.MessagePromptViewer;
import com.github.enerccio.joi.ui.widgets.LongText;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualEntry;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualFileSystem;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualPath;
import com.github.enerccio.llm.commons.domain.service.agent.WorkspaceLimits;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.loc.LocalizationKey;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.widgets.DialogFocus;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.LazyLoadIndicator;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.ui.widgets.ScrollPanel;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.chat.Actions;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.chat.ReactionTools;
import com.github.enerccio.spicychat.chat.PhotoTools;
import com.github.enerccio.spicychat.chat.VoiceTools;
import com.github.enerccio.spicychat.chat.Reactions;
import com.github.enerccio.spicychat.chat.Requests;
import com.github.enerccio.spicychat.chat.Wakes;
import com.github.enerccio.spicychat.domain.model.ChatFeature;
import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.model.WakesUp;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.OnPage;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.github.enerccio.spicychat.ui.SpicyJavascriptLibrary;
import com.github.enerccio.spicychat.ui.dialogs.WakeDialog;
import com.github.enerccio.spicychat.ui.widgets.Picture;
import com.github.enerccio.spicychat.ui.widgets.VoiceMessage;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.markdown.Markdown;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.popover.Popover;
import com.vaadin.flow.component.splitlayout.SplitLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.server.StreamResource;
import com.vaadin.flow.server.streams.DownloadResponse;
import com.vaadin.flow.server.streams.InputStreamDownloadCallback;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.InputStreamDownloadHandler;
import com.vaadin.flow.server.streams.UploadHandler;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.domain.service.PictureService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * What a private chat and a group chat have alike: the head, the transcript with its bubbles and older pages, the row where the user writes and
 * attaches files, and the panel beside it. A subclass calls {@link #build} in its constructor, when its services are there.
 */
abstract class TalkView extends VerticalLayout {

    /** How many messages a page has. */
    static final int PAGE = 30;
    /** Up to how wide the panel lies over the chat instead of beside it, in rem. */
    private static final int NARROW = 44;
    /** How often the pieces that came meanwhile are drawn. */
    private static final long LIVE_MS = 100;
    /** How much of an argument or a result of a function is shown at first. */
    private static final int TOOL_TEXT = 1500;
    /** How many files other than images go with a message. */
    static final int MAX_FILES = 10;
    /** The share of the chat beside an open panel until the user drags the divider, in percent. */
    private static final double SIDE_POSITION = 62;

    @Autowired
    protected Actions actions;
    @Autowired
    protected Localization loc;
    @Autowired
    protected ChatImageService chatImageService;
    @Autowired
    protected JoiWorkspaceService workspaceService;
    @Autowired
    private Wakes wakes;
    @Autowired
    protected Reactions reactions;
    @Autowired
    private ChatMediumService chatMediumService;
    @Autowired
    private PictureService pictureService;
    @Autowired
    protected PersonaCardService personaCardService;
    @Autowired
    protected UserProfileService userProfileService;

    protected final MessagePromptViewer promptViewer = new MessagePromptViewer();
    protected final DateFormat format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
    protected ScrollPanel panel;
    private LazyLoadIndicator earlierIndicator;
    protected Div side;
    private SplitLayout body;
    /** The transcript and the row where the user writes. */
    protected VerticalLayout main;
    protected TextArea messageField;
    private Div pendingImages;
    private Upload attach;
    /** Opens what can be done instead of writing. */
    private Button actionButton;
    protected Button stopButton;
    protected Button undoButton;
    private Button backButton;
    private Runnable onBack;
    /** Whether the personas write on their own, and where that is set up. */
    protected Button wakeButton;

    private Registration watchingPictures;
    protected final List<ChatImageService.Image> pending = new ArrayList<>();
    protected final List<PendingFile> pendingFiles = new ArrayList<>();
    protected boolean canSee;
    protected boolean hasEarlier;
    /** What the empty message field says when nothing has to be answered. */
    private String placeholder;

    /** A file that goes with the next message, on the disk until she has answered. */
    protected record PendingFile(String name, String mimeType, File file) {
    }

    /** What a running turn thought and wrote so far, and how much of it is drawn. Guarded by itself. */
    protected static final class Pieces {
        final StringBuilder reasoning = new StringBuilder();
        final StringBuilder text = new StringBuilder();
        int shownReasoning;
        int shownText;
        boolean drawing;
    }

    /** The row of one who thinks or writes: "Typing…", which opens to the thoughts, and the words so far. */
    protected final class Typing {
        final Markdown reasoning = markdown("");
        final Markdown text = markdown("");
        final Div bubble;

        Typing() {
            Details typing = new Details(loc.getValue(S_L.MSG_TYPING), reasoning);
            typing.addClassNames(JoiCssStyles.CHAT_REASONING, SpicyCssStyles.TALK_TYPING);
            bubble = new Div(typing, text);
        }
    }

    /** @param to whom the user writes to, for the empty field */
    protected void build(String to) throws Exception {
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
        main = new VerticalLayout(panel, compose(to));
        main.addClassName(SpicyCssStyles.CHAT_MAIN);
        main.setPadding(false);
        main.setSpacing(false);
        main.setFlexGrow(1, panel);
        side = new Div();
        side.addClassName(SpicyCssStyles.CHAT_SIDE);
        side.setVisible(false);
        // the user drags how wide the panel is, for all chats
        body = new SplitLayout(main, side);
        body.setSplitterPosition(SIDE_POSITION);
        body.addClassName(SpicyCssStyles.CHAT_BODY);
        JoiJavascriptLibrary.rememberSplit(body, "spicychat.chat-side");
        undoButton = button(Solid.ROTATE_LEFT.create(), S_L.LABEL_UNDO_EXCHANGE, this::undo);
        wakeButton = button(Solid.BELL_SLASH.create(), S_L.LABEL_WAKES, this::editWakes);
        drawWakes();
        backButton = button(Solid.ARROW_LEFT.create(), S_L.LABEL_BACK_TO_PERSONAS, () -> onBack.run());
        backButton.setVisible(onBack != null);
        Component head = head();
        head.getElement().insertChild(0, backButton.getElement());
        add(head, body);
        setFlexGrow(1, body);
        addAttachListener(e -> {
            SpicyJavascriptLibrary.watchWidth(this, SpicyCssStyles.CHAT_NARROW, NARROW);
            SpicyJavascriptLibrary.stayAtEnd(panel, panel.getContent());
            // the pieces of a turn that ran while the view was away are gone: its rows are drawn anew from what comes
            load();
            watch(e.getUI());
            UI ui = e.getUI();
            watchingPictures = pictureService.watch(_ -> OnPage.run(ui, this::checkPictures));
            checkPictures();
        });
        addDetachListener(e -> {
            unwatch();
            if (watchingPictures != null) {
                watchingPictures.unregister();
                watchingPictures = null;
            }
            if (e.getUI().isClosing()) {
                pendingFiles.forEach(TalkView::discard);
                pendingFiles.clear();
            }
        });
    }

    /** What the button in front of the head does, where the chat takes the whole page; null for no button. */
    public void setOnBack(Runnable onBack) {
        this.onBack = onBack;
        if (backButton != null) {
            backButton.setVisible(onBack != null);
        }
    }

    protected abstract Component head() throws Exception;

    /** Shows the pictures of those in the chat that are others now. */
    protected abstract void updatePictures() throws Exception;

    private void checkPictures() {
        try {
            updatePictures();
        } catch (Exception e) {
            LoggerFactory.getLogger(getClass()).warn("The pictures of a chat could not be read anew", e);
        }
    }

    /** The picture of the user, which another page may have changed. */
    protected void updatePicture(UserProfile held) throws Exception {
        UserProfile stored = userProfileService.findForUser(held.getUuid());
        if (stored != null && !Objects.equals(stored.getPicture(), held.getPicture())) {
            Picture.replace(this, held.getHandle(), held.getPicture(), stored.getPicture());
            held.setPicture(stored.getPicture());
        }
    }

    protected void updatePicture(PersonaCard held) throws Exception {
        PersonaCard stored = personaCardService.findForUser(held.getUuid());
        if (stored != null && !Objects.equals(stored.getPicture(), held.getPicture())) {
            Picture.replace(this, personaCardService.name(held), held.getPicture(), stored.getPicture());
            held.setPicture(stored.getPicture());
        }
    }

    /** The chat, as what wakes its personas. */
    protected abstract WakesUp wakesUp();

    private void drawWakes() throws Exception {
        boolean on = wakes.settings(wakesUp()).on();
        wakeButton.setIcon(on ? Solid.BELL.create() : Solid.BELL_SLASH.create());
        String text = loc.getValue(on ? S_L.LABEL_WAKES_ARE_ON : S_L.LABEL_WAKES_ARE_OFF);
        wakeButton.setTooltipText(text);
        wakeButton.setAriaLabel(text);
    }

    private void editWakes() {
        try {
            WakeDialog dialog = new WakeDialog(wakesUp(), () -> {
                try {
                    drawWakes();
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            });
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Shows the latest messages, and marks the chat as seen. */
    public abstract void load();

    protected abstract void loadEarlier();

    protected abstract void watch(UI ui);

    protected abstract void unwatch();

    protected abstract void send();

    /** Does one of the actions of the chat. */
    protected abstract void act(String id, List<String> entered) throws Exception;

    protected abstract void stop();

    protected abstract void undo();

    /** Fills the panel beside the chat. */
    protected abstract void fillSide(Div side) throws Exception;

    protected Button button(Component icon, LocalizationKey label, Runnable action) {
        Button button = new Button(icon, e -> action.run());
        button.setThemeName("tertiary small");
        button.setTooltipText(loc.getValue(label));
        button.setAriaLabel(loc.getValue(label));
        return button;
    }

    /** Under what a persona said: she says it anew. The styles show it only at the last thing that was said. */
    protected Button regenerateButton(Runnable action) {
        Button button = button(Solid.ARROWS_ROTATE.create(), S_L.LABEL_REGENERATE, action);
        button.addClassName(SpicyCssStyles.TALK_REGENERATE);
        return button;
    }

    /** The row under the transcript where the user writes, with the images and files that go along (chosen, pasted or dropped). */
    protected Component compose(String name) {
        messageField = new TextArea();
        placeholder = String.format(loc.getValue(S_L.PLACEHOLDER_MESSAGE), name);
        messageField.setPlaceholder(placeholder);
        messageField.setAriaLabel(placeholder);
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
        actionButton = new Button(Solid.BOLT.create(), e -> chooseAction());
        actionButton.setAriaLabel(loc.getValue(S_L.LABEL_ACTIONS));
        actionButton.setTooltipText(loc.getValue(S_L.LABEL_ACTIONS));
        Div compose = new Div(field, actionButton, attach, stopButton, send);
        compose.addClassName(JoiCssStyles.CHAT_COMPOSE);
        return compose;
    }

    /** The largest file her workspace takes. */
    protected long maxFileBytes() {
        try {
            return workspaceService.limits().maxAnyFileBytes();
        } catch (Exception e) {
            return WorkspaceLimits.DEFAULT.maxAnyFileBytes();
        }
    }

    /** An image goes with the words for her to see, any other file into her workspace when the message is sent. */
    protected void uploaded(UI ui, String fileName, String mimeType, File file) {
        if (StringUtils.startsWith(mimeType, "image/") && !"image/svg+xml".equals(mimeType)) {
            if (canSee) {
                imageUploaded(ui, file);
            } else {
                discard(new PendingFile(fileName, mimeType, file));
                ui.access(() -> Notification.warning(loc.getValue(J_L.MSG_CHAT_NO_VISION)));
            }
            return;
        }
        PendingFile added = new PendingFile(fileName, mimeType, file);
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

    protected static void discard(PendingFile pending) {
        try {
            Files.deleteIfExists(pending.file().toPath());
        } catch (IOException e) {
            LoggerFactory.getLogger(TalkView.class).warn("The uploaded file {} could not be deleted", pending.file(), e);
        }
    }

    protected void imageUploaded(UI ui, File file) {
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

    protected void showPending() {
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

    protected Image image(String uuid) {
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

    protected Component images(List<String> uuids) {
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
    protected Component files(Joi joi, String scope, List<String> paths) {
        return files(joi, scope, paths, Map.of());
    }

    /** @param voices the paths of those that are voice messages, with what she says in them */
    protected Component files(Joi joi, String scope, List<String> paths, Map<String, String> voices) {
        Div list = new Div();
        list.addClassName(SpicyCssStyles.TALK_FILES);
        try {
            VirtualFileSystem files = workspaceService.open(joi, scope, JoiWorkspaceService.Access.ALL);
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
                if (voices.containsKey(text)) {
                    list.add(new VoiceMessage(inline(joi, scope, path, VoiceTools.type(text)), voices.get(text)));
                    continue;
                }
                String picture = PhotoTools.pictureType(path.getName());
                if (picture != null) {
                    list.add(picture(joi, scope, path, picture));
                    continue;
                }
                list.add(download(path.getName(), path + ", " + FileUtils.byteCountToDisplaySize(entry.size()), event -> download(joi, scope, path)));
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        return list;
    }

    /** A picture of hers, shown in the message; a click opens it alone. */
    private Component picture(Joi joi, String scope, VirtualPath path, String type) {
        Image image = new Image(inline(joi, scope, path, type), path.getName());
        image.addClassName(SpicyCssStyles.TALK_PICTURE);
        Anchor link = new Anchor(image.getSrc(), "");
        link.setTarget("_blank");
        link.add(image);
        return link;
    }

    private DownloadHandler inline(Joi joi, String scope, VirtualPath path, String type) {
        return DownloadHandler.fromInputStream(event -> {
            DownloadResponse file = download(joi, scope, path);
            return file.hasError() ? file : new DownloadResponse(file.getInputStream(), file.getFileName(), type, file.getContentLength());
        }).inline();
    }

    protected DownloadResponse download(Joi joi, String scope, VirtualPath path) throws IOException {
        try {
            VirtualFileSystem files = workspaceService.open(joi, scope, JoiWorkspaceService.Access.ALL);
            VirtualEntry entry = files.stat(path);
            // never shown as a page: a file of hers may be HTML
            return entry == null ? DownloadResponse.error(404) : new DownloadResponse(files.open(path), path.getName(), "application/octet-stream", entry.size());
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    /** The emojis at a message, null for none. The user's own is taken back with a click. */
    protected Component reactions(List<Reactions.Reaction> all, Consumer<String> react) {
        if (all.isEmpty()) {
            return null;
        }
        Div list = new Div();
        list.addClassName(SpicyCssStyles.TALK_REACTIONS);
        for (Reactions.Reaction reaction : all) {
            if (reaction.mine()) {
                Button mine = new Button(reaction.emoji(), e -> react.accept(null));
                mine.setThemeName("small tertiary-inline");
                mine.setTooltipText(loc.getValue(S_L.LABEL_REACT_REMOVE));
                mine.addClassNames(SpicyCssStyles.TALK_REACTION, SpicyCssStyles.TALK_REACTION_MINE);
                list.add(mine);
            } else {
                Span hers = new Span(reaction.emoji());
                hers.setTitle(reaction.name());
                hers.addClassName(SpicyCssStyles.TALK_REACTION);
                list.add(hers);
            }
        }
        return list;
    }

    /** Opens the emojis to tag a message with; made on the click, for a chat has many messages. */
    protected Button reactButton(Consumer<String> react) {
        Button button = new Button(Solid.FACE_SMILE.create());
        button.setThemeName("tertiary small");
        button.setTooltipText(loc.getValue(S_L.LABEL_REACT));
        button.setAriaLabel(loc.getValue(S_L.LABEL_REACT));
        button.addClickListener(e -> {
            Popover choice = new Popover();
            Div offered = new Div();
            offered.addClassName(SpicyCssStyles.TALK_REACT_CHOICE);
            Consumer<String> choose = emoji -> {
                choice.close();
                react.accept(emoji);
            };
            for (String emoji : Reactions.OFFERED) {
                Button one = new Button(emoji, c -> choose.accept(emoji));
                one.setThemeName("tertiary");
                offered.add(one);
            }
            TextField other = new TextField();
            other.setPlaceholder(loc.getValue(S_L.LABEL_REACT_OTHER));
            other.setAriaLabel(loc.getValue(S_L.LABEL_REACT_OTHER));
            other.addValueChangeListener(c -> {
                if (Reactions.emoji(c.getValue()) != null) {
                    choose.accept(c.getValue());
                } else if (!c.getValue().isBlank()) {
                    Notification.warning(loc.getValue(S_L.MSG_NO_EMOJI));
                }
            });
            offered.add(other);
            choice.add(offered);
            choice.setTarget(button);
            choice.setOpenOnClick(false);
            choice.addOpenedChangeListener(c -> {
                if (!c.isOpened()) {
                    choice.removeFromParent();
                }
            });
            add(choice);
            choice.open();
        });
        return button;
    }

    protected interface Reacts {
        void with(String emoji) throws Exception;
    }

    /** Tags a message; what is shown changes when the chat tells of it. */
    protected Consumer<String> reacting(Reacts how) {
        return emoji -> {
            try {
                how.with(emoji);
            } catch (IllegalArgumentException e) {
                Notification.warning(e.getMessage());
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
            }
        };
    }

    /** Whether the medium of the chat lets messages be tagged. */
    protected boolean canReact(Conversation conversation) {
        try {
            return chatMediumService.has(conversation, ChatFeature.REACTIONS);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return false;
        }
    }

    /** Opens what the user can do. As it is set up now: an action may have been added since the chat was opened. */
    private void chooseAction() {
        List<Actions.Offered> offered;
        try {
            offered = actions.offered(wakesUp());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        if (offered.isEmpty()) {
            Notification.warning(loc.getValue(S_L.MSG_NO_ACTIONS));
            return;
        }
        Popover choice = new Popover();
        Div list = new Div();
        list.addClassName(SpicyCssStyles.ACTION_CHOICE);
        for (Actions.Offered one : offered) {
            Button button = new Button(one.persona() == null ? one.name() : one.name() + " (" + one.persona() + ")", e -> {
                choice.close();
                if (!one.arguments().isEmpty()) {
                    askArguments(one, List.of());
                } else {
                    perform(one, List.of());
                }
            });
            button.setThemeName("tertiary");
            list.add(button);
        }
        choice.add(list);
        choice.setTarget(actionButton);
        choice.setOpenOnClick(false);
        choice.addOpenedChangeListener(c -> {
            if (!c.isOpened()) {
                choice.removeFromParent();
            }
        });
        add(choice);
        choice.open();
    }

    /** Answers yes or no to what stands at the exchange. */
    protected abstract void answer(String exchange, boolean yes) throws Exception;

    /** What a persona asks for, with the buttons for the answer. The styles show them only until the user says or does something. */
    protected Component request(Requests.Asked asked, String exchange) {
        Div request = new Div(new Span(asked.shown()));
        request.addClassName(SpicyCssStyles.TALK_REQUEST);
        Div answer = new Div();
        answer.addClassName(SpicyCssStyles.TALK_REQUEST_ANSWER);
        switch (asked.answer()) {
            case YES_NO -> answer.add(answerButton(loc.getValue(S_L.LABEL_YES), true, () -> answer(exchange, true)), answerButton(loc.getValue(S_L.LABEL_NO), false, () -> answer(exchange, false)));
            case ACTION -> answer.add(answerButton(asked.actionName(), true, () -> doAsked(asked)));
            case TEXT -> {
                Span hint = new Span(asked.field());
                hint.addClassName(CssStyles.HINT_TEXT);
                answer.add(hint);
            }
        }
        request.add(answer);
        return request;
    }

    private interface Answers {
        void run() throws Exception;
    }

    private Button answerButton(String text, boolean primary, Answers what) {
        Button button = new Button(text, e -> {
            try {
                what.run();
            } catch (IllegalArgumentException | ChatService.NoModelException ex) {
                Notification.warning(ex.getMessage());
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        });
        button.setThemeName(primary ? "primary small" : "small");
        return button;
    }

    private void doAsked(Requests.Asked asked) throws Exception {
        Actions.Offered action = actions.offered(wakesUp()).stream().filter(one -> one.id().equals(asked.action())).findFirst().orElse(null);
        if (action == null) {
            Notification.warning(loc.getValue(S_L.MSG_REQUEST_ACTION_GONE));
        } else if (action.arguments().isEmpty()) {
            perform(action, List.of());
        } else {
            askArguments(action, asked.values() == null ? List.of() : asked.values());
        }
    }

    /** The row where the user writes is for the answer when one has to be written. @param forced what waits for it, null for nothing */
    protected void showForced(Requests.Open forced) {
        String text = forced == null ? placeholder : forced.asked().field();
        messageField.setPlaceholder(text);
        messageField.setAriaLabel(text);
        messageField.setClassName(SpicyCssStyles.COMPOSE_ANSWER, forced != null);
        actionButton.setEnabled(forced == null);
    }

    /** @param proposed what stands in the fields at first */
    private void askArguments(Actions.Offered action, List<String> proposed) {
        Dialog dialog = new Dialog(action.name());
        List<TextField> fields = new ArrayList<>();
        for (String name : action.arguments()) {
            TextField field = new TextField(StringUtils.defaultIfBlank(name, loc.getValue(S_L.LABEL_ACTION_ARG)));
            field.setWidthFull();
            field.setMaxLength(Actions.MAX_ARGUMENT);
            field.setValueChangeMode(ValueChangeMode.EAGER);
            field.setValue(fields.size() < proposed.size() ? proposed.get(fields.size()) : "");
            fields.add(field);
            dialog.add(field);
        }
        Button go = new Button(action.name(), e -> {
            fields.forEach(field -> field.setInvalid(StringUtils.isBlank(field.getValue())));
            TextField empty = fields.stream().filter(TextField::isInvalid).findFirst().orElse(null);
            if (empty != null) {
                empty.focus();
            } else if (perform(action, fields.stream().map(TextField::getValue).toList())) {
                dialog.close();
            }
        });
        go.setThemeName("primary");
        dialog.getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> dialog.close()), go);
        DialogFocus.onOpen(dialog, fields.getFirst());
        DialogShortcuts.submitWith(go, fields.toArray(TextField[]::new));
        dialog.open();
    }

    private boolean perform(Actions.Offered action, List<String> entered) {
        try {
            act(action.id(), entered);
            return true;
        } catch (IllegalArgumentException | ChatService.NoModelException e) {
            Notification.warning(e.getMessage());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        return false;
    }

    /** What the user did, told in the middle. The parts may be null. */
    protected static Component action(String text, Component reactions, Component foot) {
        Div line = new Div(new Span(text));
        line.addClassName(SpicyCssStyles.TALK_ACTION);
        if (reactions != null) {
            line.add(reactions);
        }
        if (foot != null) {
            line.add(foot);
        }
        return line;
    }

    /** The bubble of a persona, on the left with their picture. */
    protected static Component theirs(String picture, String name, Div bubble) {
        bubble.addClassName(SpicyCssStyles.TALK_BUBBLE);
        Div line = new Div(icon(picture, name), bubble);
        line.addClassName(SpicyCssStyles.TALK_HERS);
        return line;
    }

    /** The bubble of the user, on the right. The parts may be null. */
    protected static Component mine(UserProfile profile, String text, Component images, Component files, Component reactions, Component foot) {
        Div bubble = new Div();
        bubble.addClassName(SpicyCssStyles.TALK_BUBBLE);
        if (images != null) {
            bubble.add(images);
        }
        if (files != null) {
            bubble.add(files);
        }
        bubble.add(new Text(StringUtils.defaultString(text)));
        if (reactions != null) {
            bubble.add(reactions);
        }
        if (foot != null) {
            bubble.add(foot);
        }
        Div line = new Div(bubble, icon(profile.getPicture(), profile.getHandle()));
        line.addClassName(SpicyCssStyles.TALK_MINE);
        return line;
    }

    /** What stands above her words: what she thought, what she called, and the images that came of it. */
    protected void before(Div bubble, ChatMessage message) {
        if (StringUtils.isNotBlank(message.getResponseReasoning())) {
            Details reasoning = new Details(loc.getValue(J_L.LABEL_REASONING), markdown(message.getResponseReasoning()));
            reasoning.addClassName(JoiCssStyles.CHAT_REASONING);
            bubble.add(reasoning);
        }
        List<ToolUsage> tools = ToolUsage.fromJson(message.getToolCalls()).stream()
                // an emoji stands at the message, and a request under it
                .filter(tool -> tool.failed() || !ReactionTools.NAMES.contains(tool.name()) && !Requests.isRequest(tool.name())).toList();
        if (!tools.isEmpty()) {
            bubble.add(tools(tools));
        }
        if (!message.toolImageUuids().isEmpty()) {
            bubble.add(images(message.toolImageUuids()));
        }
    }

    protected static Span note(String text) {
        Span note = new Span(text);
        note.addClassName(SpicyCssStyles.TALK_NOTE);
        return note;
    }

    /** A file to download. */
    protected static Component download(String name, String title, InputStreamDownloadCallback content) {
        Anchor link = new Anchor(new InputStreamDownloadHandler(content), "");
        link.getElement().setAttribute("download", true);
        link.add(Solid.FILE_ARROW_DOWN.create(), new Span(name));
        link.setTitle(title);
        link.addClassName(SpicyCssStyles.TALK_FILE);
        return link;
    }

    protected void settle(boolean keepPosition) {
        earlierIndicator.setVisible(hasEarlier);
        if (keepPosition) {
            JavascriptLibrary.restoreAnchor(panel.getElement(), panel.getContent().getElement());
        }
        JavascriptLibrary.watchEdge(panel.getElement(), panel.getContent().getElement(), true, hasEarlier);
    }

    protected static Component icon(String picture, String name) {
        Div icon = new Div(new Picture(picture, name));
        icon.addClassName(SpicyCssStyles.TALK_ICON);
        return icon;
    }

    protected static Markdown markdown(String text) {
        Markdown markdown = new Markdown(text);
        markdown.addClassName(JoiCssStyles.CHAT_MARKDOWN);
        return markdown;
    }

    /** What she called on the way, folded. */
    protected Component tools(List<ToolUsage> tools) {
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

    protected static void onPage(UI ui, Runnable what) {
        OnPage.run(ui, what);
    }

    /** A piece came, on the model's thread: it is drawn with the others of the next moment. */
    protected static void came(UI ui, Pieces pieces, Consumer<Pieces> what, Runnable draw) {
        boolean ask;
        synchronized (pieces) {
            what.accept(pieces);
            ask = !pieces.drawing;
            pieces.drawing = true;
        }
        if (ask) {
            CompletableFuture.delayedExecutor(LIVE_MS, TimeUnit.MILLISECONDS).execute(() -> onPage(ui, draw));
        }
    }

    /** Draws what came since the last time; nothing when it has no place yet. */
    protected void draw(Pieces pieces, Typing typing) {
        String reasoning;
        String text;
        synchronized (pieces) {
            pieces.drawing = false;
            if (typing == null) {
                return;
            }
            reasoning = pieces.reasoning.substring(pieces.shownReasoning);
            text = pieces.text.substring(pieces.shownText);
            pieces.shownReasoning = pieces.reasoning.length();
            pieces.shownText = pieces.text.length();
        }
        if (!reasoning.isEmpty()) {
            typing.reasoning.appendContent(reasoning);
        }
        if (!text.isEmpty()) {
            typing.text.appendContent(text);
        }
        followEnd();
    }

    /** Scrolls to the new end, unless the user has scrolled up to read. */
    protected void followEnd() {
        panel.getElement().executeJs("""
                if (this._stick === false) return;
                requestAnimationFrame(() => { this.scrollTop = this.scrollHeight; this._lastTop = this.scrollTop; });
                """);
    }

    /** What the user sent, as it was in the field: it comes back when nothing of the turn is stored. */
    protected record Unsent(String text, List<ChatImageService.Image> images, List<PendingFile> files, Date at) {
    }

    /** Puts what was not sent back, before what the user has added since. */
    protected void putBack(Unsent unsent) {
        putBack(unsent.text());
        pending.addAll(0, unsent.images());
        pendingFiles.addAll(0, unsent.files());
        showPending();
    }

    /** Puts the words back into the field, unless the user has written others. */
    protected void putBack(String text) {
        if (StringUtils.isNotBlank(text)) {
            messageField.setValue(StringUtils.isBlank(messageField.getValue()) ? text : text + "\n" + messageField.getValue());
        }
    }

    protected void toggleSide() {
        boolean open = !side.isVisible();
        side.removeAll();
        side.setVisible(false);
        body.removeClassName(SpicyCssStyles.CHAT_BODY_SIDE);
        if (open) {
            try {
                fillSide(side);
                side.setVisible(true);
                body.addClassName(SpicyCssStyles.CHAT_BODY_SIDE);
            } catch (Exception e) {
                UIUtils.internalServerError(loc, e);
            }
        }
    }

    /** What a persona remembers in the scope. */
    protected Details memories(String scope, Joi joi) throws Exception {
        Details section = section(J_L.LABEL_MEMORIES, new JoiMemoriesPart(scope, true), joi);
        section.addClassName(SpicyCssStyles.SIDE_MEMORIES);
        return section;
    }

    /** A folded part, loaded each time it is opened. */
    protected Details section(LocalizationKey label, JoiDialogPart part, Joi joi) throws Exception {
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

    /** For tests. */
    public TextArea getMessageField() {
        return messageField;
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

    /** What the button of an action that was asked for opens, for tests. */
    public void doAskedForTest(Requests.Asked asked) throws Exception {
        doAsked(asked);
    }

    public int getAttached() {
        return pending.size() + pendingFiles.size();
    }

    public void undoForTest() {
        undo();
    }

    public void toggleSideForTest() {
        toggleSide();
    }
}
