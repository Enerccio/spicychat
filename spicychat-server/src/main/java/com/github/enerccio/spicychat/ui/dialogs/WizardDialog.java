package com.github.enerccio.spicychat.ui.dialogs;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.loc.J_L;
import com.github.enerccio.joi.ui.JoiCssStyles;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.bound.ApiRequestAttributes;
import com.github.enerccio.llm.commons.bound.SessionPoint;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.UIUpdateThrottle;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.dialogs.TextInputDialog;
import com.github.enerccio.llm.commons.ui.widgets.DialogFocus;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.ui.widgets.ResizableTextArea;
import com.github.enerccio.llm.commons.ui.widgets.ScrollPanel;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.model.WizardCall;
import com.github.enerccio.spicychat.domain.model.WizardMessage;
import com.github.enerccio.spicychat.domain.model.WizardQuestion;
import com.github.enerccio.spicychat.domain.service.PersonaDraftService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.wizard.Wizard;
import com.github.enerccio.spicychat.domain.wizard.WizardBase;
import com.github.enerccio.spicychat.domain.wizard.WizardField;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.markdown.Markdown;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.data.value.ValueChangeMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * A wizard: the chat with the model on the left, the draft it fills on the right, where the user can edit a field, lock it, or have it written again.
 * Nothing is made before the button in the footer; the draft is kept until then.
 */
@Configurable
public abstract class WizardDialog extends Dialog {

    private static final String TEXT_HEIGHT = "8em";

    @Autowired
    protected Localization loc;
    @Autowired
    private PersonaDraftService personaDraftService;
    @Autowired
    private PersonaGroupService personaGroupService;
    @Autowired
    private UserService userService;
    @Autowired
    private User currentUser;

    protected PersonaDraft draft;
    private final Runnable onClose;
    private ScrollPanel chat;
    private final Div talk = new Div();
    private final Div rows = new Div();
    private final Map<String, TextArea> areas = new LinkedHashMap<>();
    private final Map<String, Button> locks = new LinkedHashMap<>();
    /** What can not be used while the model is asked, without the rows of the draft. */
    private final List<Button> asking = new ArrayList<>();
    private final List<Button> rowButtons = new ArrayList<>();
    private TextArea words;
    private Button stopButton;
    private Button createButton;
    /** Stops the turn that runs, null when none does. */
    private CancellationToken running;
    /** The words the user wrote for the turn that runs, null when a button began it. */
    private String written;
    /** The round that comes in now, null when none does. */
    private Typing typing;

    protected record Place(PersonaGroup group, String label) {
    }

    /** What the model thinks and writes until its round is over. */
    private final class Typing {
        final Markdown reasoning = markdown("");
        final Markdown text = markdown("");
        final Component line;

        Typing() {
            Details thinking = new Details(loc.getValue(S_L.MSG_WIZARD_THINKING), reasoning);
            thinking.addClassNames(JoiCssStyles.CHAT_REASONING, SpicyCssStyles.TALK_TYPING);
            line = line(false, new Div(thinking, text));
        }
    }

    /** @param draft one that is not stored yet is a new one; when it reworks something and has no fields, they are filled in */
    protected WizardDialog(PersonaDraft draft, Runnable onClose) {
        this.draft = draft;
        this.onClose = onClose;
    }

    protected abstract Wizard wizard();

    protected abstract String title(boolean reworks) throws Exception;

    /** What stands in the empty chat. */
    protected abstract S_L help();

    /** What the button that makes it says. */
    protected abstract S_L createLabel();

    /** What the user chooses above the chat. */
    protected abstract List<Component> options(boolean reworks) throws Exception;

    /** Whether the user can add properties of their own. */
    protected abstract boolean ownProperties();

    public void create() throws Exception {
        boolean reworks = wizard().reworks(draft);
        if (reworks && draft.getFields().isEmpty() && draft.getMessages().isEmpty()) {
            wizard().fill(draft);
        }
        setHeaderTitle(title(reworks));
        setSizeFull();
        setCloseOnOutsideClick(false);

        Div options = new Div();
        options.addClassName(SpicyCssStyles.WIZARD_OPTIONS);
        options(reworks).forEach(options::add);
        talk.addClassName(SpicyCssStyles.WIZARD_TALK);
        chat = new ScrollPanel(talk);
        chat.addClassName(SpicyCssStyles.WIZARD_MESSAGES);
        Button askButton = new Button(loc.getValue(S_L.LABEL_ASK_ME), Solid.COMMENTS.create(), e -> turn(() -> wizard().ask(draft)));
        Button writeButton = new Button(loc.getValue(S_L.LABEL_WRITE_DRAFT), Solid.WAND_MAGIC_SPARKLES.create(), e -> turn(() -> wizard().write(draft)));
        askButton.setThemeName("small");
        writeButton.setThemeName("small");
        asking.add(askButton);
        asking.add(writeButton);
        Div quick = new Div(askButton, writeButton);
        quick.addClassName(SpicyCssStyles.WIZARD_SUGGESTIONS);
        Div left = new Div(options, chat, quick, compose());
        left.addClassName(SpicyCssStyles.WIZARD_CHAT);

        Span hint = new Span(loc.getValue(S_L.HELP_DRAFT));
        hint.addClassName(CssStyles.HINT_TEXT);
        rows.addClassName(SpicyCssStyles.WIZARD_ROWS);
        ScrollPanel right = new ScrollPanel(hint, rows);
        if (ownProperties()) {
            Button add = new Button(loc.getValue(S_L.LABEL_ADD_PROPERTY), Solid.PLUS.create(), e -> addProperty());
            asking.add(add);
            right.add(add);
        }
        right.addClassName(SpicyCssStyles.WIZARD_DRAFT);
        Div both = new Div(left, right);
        both.addClassName(SpicyCssStyles.WIZARD);
        both.setSizeFull();
        add(both);

        Button discard = new Button(loc.getValue(S_L.LABEL_DISCARD_DRAFT), e -> ConfirmDialog.show(loc.getValue(S_L.MSG_CONFIRM_DISCARD_DRAFT), this::discard));
        discard.setThemeName("error tertiary");
        Button later = new Button(loc.getValue(S_L.LABEL_KEEP_DRAFT), e -> close());
        createButton = new Button(loc.getValue(reworks ? L.LABEL_SAVE : createLabel()), e -> finish());
        createButton.setThemeName("primary");
        getFooter().add(discard, later, createButton);
        addOpenedChangeListener(e -> {
            if (e.isOpened()) {
                JavascriptLibrary.scrollToBottomWhileSettling(chat.getElement(), chat.getContent().getElement());
            } else {
                stop();
                keep();
                onClose.run();
            }
        });
        // a turn whose page went away was never answered: its words go back to be sent again
        String unanswered = wizard().end(draft);
        words.setValue(StringUtils.defaultString(StringUtils.firstNonBlank(draft.getIdea(), unanswered)));
        drawTalk();
        drawFields();
        DialogFocus.onOpen(this, words);
    }

    private Component compose() {
        words = new TextArea();
        words.setPlaceholder(loc.getValue(S_L.PLACEHOLDER_WIZARD));
        words.setAriaLabel(loc.getValue(S_L.PLACEHOLDER_WIZARD));
        words.setWidthFull();
        words.setMinRows(2);
        words.setMaxRows(10);
        // the words are on the server when Enter is pressed
        words.setValueChangeMode(ValueChangeMode.EAGER);
        // Enter sends, Shift+Enter is a new line
        Shortcuts.addShortcutListener(words, this::send, Key.ENTER).listenOn(words);
        Button send = new Button(loc.getValue(J_L.LABEL_SEND_MESSAGE), Solid.PAPER_PLANE.create(), e -> send());
        send.setThemeName("primary");
        asking.add(send);
        stopButton = new Button(loc.getValue(L.LABEL_STOP), Solid.STOP.create(), e -> stop());
        stopButton.setVisible(false);
        Div compose = new Div(words, stopButton, send);
        compose.addClassName(SpicyCssStyles.WIZARD_COMPOSE);
        return compose;
    }

    /** The groups to choose from, for the option of the same name. */
    protected Select<Place> places() throws Exception {
        List<Place> places = new ArrayList<>();
        places.add(new Place(null, loc.getValue(S_L.LABEL_TOP)));
        personaGroupService.paths(null).forEach((group, path) -> places.add(new Place(group, path)));
        Select<Place> place = new Select<>();
        place.setLabel(loc.getValue(S_L.LABEL_GROUP));
        place.setItems(places);
        place.setItemLabelGenerator(Place::label);
        place.setValue(places.stream().filter(p -> p.group() != null && p.group().getUuid().equals(draft.getGroupUuid())).findFirst().orElse(places.getFirst()));
        place.addValueChangeListener(e -> draft.setGroupUuid(e.getValue().group() == null ? null : e.getValue().group().getUuid()));
        return place;
    }

    // --- the chat ---

    private static Markdown markdown(String text) {
        Markdown markdown = new Markdown(text);
        markdown.addClassName(JoiCssStyles.CHAT_MARKDOWN);
        return markdown;
    }

    private static Component line(boolean mine, Div bubble) {
        bubble.addClassName(SpicyCssStyles.TALK_BUBBLE);
        Div line = new Div(bubble);
        line.addClassName(mine ? SpicyCssStyles.TALK_MINE : SpicyCssStyles.TALK_HERS);
        return line;
    }

    private void drawTalk() {
        talk.removeAll();
        List<WizardMessage> messages = draft.getMessages();
        if (messages.isEmpty()) {
            Span help = new Span(loc.getValue(help()));
            help.addClassName(CssStyles.HINT_TEXT);
            talk.add(help);
        }
        for (WizardMessage message : messages) {
            talk.add(card(message, message == messages.getLast() && running == null));
        }
        if (typing != null) {
            talk.add(typing.line);
        }
    }

    /** @param open whether its questions wait for an answer */
    private Component card(WizardMessage message, boolean open) {
        Div bubble = new Div();
        if (message.isFromUser()) {
            bubble.add(new Text(message.getText()));
            return line(true, bubble);
        }
        if (StringUtils.isNotBlank(message.getReasoning())) {
            Details reasoning = new Details(loc.getValue(J_L.LABEL_REASONING), markdown(message.getReasoning()));
            reasoning.addClassName(JoiCssStyles.CHAT_REASONING);
            bubble.add(reasoning);
        }
        if (StringUtils.isNotBlank(message.getText())) {
            bubble.add(markdown(message.getText()));
        }
        List<String> read = WizardBase.readIn(message);
        if (!read.isEmpty()) {
            bubble.add(note(String.format(loc.getValue(S_L.MSG_WIZARD_READ), String.join(", ", read))));
        }
        if (WizardBase.lookedUpIn(message)) {
            bubble.add(note(loc.getValue(S_L.MSG_WIZARD_LOOKED_UP)));
        }
        if (!message.getWritten().isEmpty()) {
            bubble.add(note(S_L.MSG_WIZARD_WROTE, message.getWritten()));
        }
        if (!message.getKept().isEmpty()) {
            bubble.add(note(S_L.MSG_WIZARD_KEPT, message.getKept()));
        }
        if (message.getCalls().stream().anyMatch(WizardCall::isFailed)) {
            bubble.add(note(loc.getValue(S_L.MSG_WIZARD_REFUSED)));
        }
        if (!message.getQuestions().isEmpty()) {
            bubble.add(open ? questions(message.getQuestions()) : asked(message.getQuestions()));
        }
        return line(false, bubble);
    }

    private Component note(S_L text, List<String> keys) {
        return note(String.format(loc.getValue(text), String.join(", ", keys.stream().map(this::label).toList())));
    }

    private static Component note(String text) {
        Div note = new Div(new Text(text));
        note.addClassName(SpicyCssStyles.TALK_NOTE);
        return note;
    }

    private static Component asked(List<WizardQuestion> questions) {
        Div asked = new Div();
        questions.forEach(question -> asked.add(new Div(new Text(question.getQuestion()))));
        return asked;
    }

    /** The questions with their suggestions, and a button that sends the answers as one message. */
    private Component questions(List<WizardQuestion> questions) {
        Div all = new Div();
        all.addClassName(SpicyCssStyles.WIZARD_TALK);
        Map<WizardQuestion, TextField> answers = new LinkedHashMap<>();
        for (WizardQuestion question : questions) {
            TextField answer = new TextField();
            answer.setWidthFull();
            answer.setPlaceholder(loc.getValue(S_L.PLACEHOLDER_ANSWER));
            answer.setAriaLabel(question.getQuestion());
            answers.put(question, answer);
            Div suggestions = new Div();
            suggestions.addClassName(SpicyCssStyles.WIZARD_SUGGESTIONS);
            List<String> picks = new ArrayList<>(question.getSuggestions());
            picks.add(loc.getValue(S_L.LABEL_YOU_DECIDE));
            for (String suggestion : picks) {
                Button pick = new Button(suggestion, e -> answer.setValue(suggestion));
                pick.setThemeName("small");
                suggestions.add(pick);
            }
            Div card = new Div(new Span(question.getQuestion()), suggestions, answer);
            card.addClassName(SpicyCssStyles.WIZARD_QUESTION);
            all.add(card);
        }
        Button send = new Button(loc.getValue(S_L.LABEL_SEND_ANSWERS), Solid.PAPER_PLANE.create(), e -> {
            List<String> lines = new ArrayList<>();
            answers.forEach((question, answer) -> lines.add(question.getQuestion() + "\n"
                    + StringUtils.defaultIfBlank(StringUtils.strip(answer.getValue()), loc.getValue(S_L.LABEL_YOU_DECIDE))));
            turn(() -> wizard().say(draft, String.join("\n\n", lines)));
        });
        send.setThemeName("primary small");
        all.add(send);
        return all;
    }

    /** What a field is called on the page. */
    private String label(String key) {
        return wizard().fields(draft).stream().filter(field -> field.key().equals(key) && field.label() != null).findFirst()
                .map(field -> loc.getValue(field.label())).orElse(StringUtils.removeStart(key, Wizard.OWN));
    }

    // --- the draft ---

    private Component fieldRow(Wizard.Field field) {
        String key = field.key();
        TextArea area = new TextArea(label(key));
        area.setWidthFull();
        if (field.line()) {
            area.setMinRows(1);
        } else {
            ResizableTextArea.install(loc, area, TEXT_HEIGHT);
        }
        area.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                edited(key, e.getValue());
            }
        });
        areas.put(key, area);
        Button lock = new Button();
        lock.setThemeName("tertiary small");
        lock.addClickListener(e -> {
            if (!draft.getLocked().remove(key)) {
                draft.getLocked().add(key);
            }
            drawLock(key);
        });
        locks.put(key, lock);
        rowButtons.add(lock);
        Button again = tool(Solid.ARROWS_ROTATE, loc.getValue(S_L.LABEL_REWRITE_FIELD), () -> askWish(key));
        Div tools = new Div(again, lock);
        if (field.label() == null) {
            tools.add(tool(Solid.TRASH, loc.getValue(L.LABEL_REMOVE), () -> {
                draft.getFields().remove(key);
                draft.getLocked().remove(key);
                drawFields();
            }));
        }
        tools.addClassName(SpicyCssStyles.WIZARD_FIELD_TOOLS);
        Div row = new Div(area, tools);
        row.addClassName(SpicyCssStyles.WIZARD_FIELD);
        return row;
    }

    private Button tool(Solid icon, String label, Runnable action) {
        Button button = new Button(icon.create(), e -> action.run());
        button.setThemeName("tertiary small");
        button.setTooltipText(label);
        button.setAriaLabel(label);
        rowButtons.add(button);
        return button;
    }

    private void edited(String key, String value) {
        TextArea area = areas.get(key);
        try {
            String checked = wizard().check(key, value);
            area.setInvalid(false);
            if (checked == null) {
                draft.getFields().remove(key);
            } else {
                draft.getFields().put(key, checked);
            }
        } catch (IllegalArgumentException e) {
            area.setErrorMessage(loc.getValue(WizardField.AGE.key().equals(key) ? S_L.ERROR_AGE : WizardField.SCHEDULE.key().equals(key) ? S_L.ERROR_SCHEDULE_LINE : S_L.ERROR_TALKATIVENESS));
            area.setInvalid(true);
        }
    }

    private void drawFields() {
        List<Wizard.Field> fields = wizard().fields(draft);
        if (!fields.stream().map(Wizard.Field::key).toList().equals(List.copyOf(areas.keySet()))) {
            rows.removeAll();
            areas.clear();
            locks.clear();
            rowButtons.clear();
            fields.forEach(field -> rows.add(fieldRow(field)));
        }
        areas.forEach((key, area) -> {
            area.setValue(StringUtils.defaultString(draft.getFields().get(key)));
            area.setInvalid(false);
            drawLock(key);
        });
        drawBusy();
    }

    private void drawLock(String key) {
        boolean locked = draft.getLocked().contains(key);
        String label = loc.getValue(locked ? S_L.LABEL_UNLOCK_FIELD : S_L.LABEL_LOCK_FIELD);
        Button lock = locks.get(key);
        lock.setIcon(locked ? Solid.LOCK.create() : Solid.LOCK_OPEN.create());
        lock.setTooltipText(label);
        lock.setAriaLabel(label);
        lock.getElement().setAttribute("aria-pressed", String.valueOf(locked));
    }

    private void addProperty() {
        new TextInputDialog.Builder(loc.getValue(S_L.LABEL_ADD_PROPERTY), name -> {
            String wanted = Wizard.OWN + StringUtils.normalizeSpace(name);
            String key = draft.getFields().keySet().stream().filter(wanted::equalsIgnoreCase).findFirst().orElse(wanted);
            // a row is there for each key; the empty text is dropped when nothing is written into it
            draft.getFields().putIfAbsent(key, "");
            drawFields();
            areas.get(key).focus();
        }).inputMessageLabel(loc.getValue(L.LABEL_NAME)).messageRequired().showCancel(true).build().open();
    }

    private void askWish(String key) {
        new TextInputDialog.Builder(String.format(loc.getValue(S_L.LABEL_REWRITE_TITLE), label(key)), wish -> turn(() -> wizard().rewrite(draft, key, wish)))
                .inputMessageLabel(loc.getValue(S_L.LABEL_WISH)).showCancel(true).build().open();
    }

    // --- the turns ---

    private void send() {
        String text = words.getValue();
        if (running == null && StringUtils.isNotBlank(text) && turn(() -> wizard().say(draft, text))) {
            written = text;
            words.clear();
        }
    }

    private interface Begin {
        Wizard.Request request() throws Exception;
    }

    /** Asks the model on a thread of its own, in the request scope of the user; what it answers is put into the draft on the page. */
    private boolean turn(Begin begin) {
        if (running != null) {
            return false;
        }
        UI ui = UI.getCurrent();
        CancellationToken token = new CancellationToken();
        Wizard.Request request;
        User owner;
        try {
            if (draft.getId() == null) {
                // the draft gets its id here, which names its cache session
                draft.setKind(wizard().kind());
                draft = personaDraftService.save(draft);
            }
            owner = userService.find(currentUser.getId());
            request = begin.request();
            draft.setIdea(null);
            draft = personaDraftService.save(draft);
        } catch (Wizard.NoModelException e) {
            Notification.warning(loc.getValue(S_L.MSG_WIZARD_NO_MODEL));
            return false;
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
            return false;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return false;
        }
        running = token;
        written = null;
        typing = new Typing();
        drawTalk();
        drawBusy();
        JavascriptLibrary.scrollToBottomAfterLayout(chat.getElement());
        UIUpdateThrottle shown = new UIUpdateThrottle(ui);
        Wizard.Listener listener = new Wizard.Listener() {
            @Override
            public void onReasoning(String soFar) {
                shown.update("reasoning", () -> show(token, soFar, true));
            }

            @Override
            public void onText(String soFar) {
                shown.update("text", () -> show(token, soFar, false));
            }

            @Override
            public void onMessage(WizardMessage message, Map<String, String> written) {
                onPage(ui, () -> {
                    shown.flush();
                    came(token, request, message, written);
                });
            }
        };
        Thread.ofVirtual().name(wizard().kind()).start(() -> {
            Throwable failure = null;
            try (ApiRequestAttributes attributes = new ApiRequestAttributes(owner, new SessionPoint()); InRequestScope _ = new InRequestScope(attributes)) {
                wizard().run(request, listener, token);
            } catch (Throwable e) {
                failure = e;
            }
            Throwable failed = failure;
            onPage(ui, () -> {
                shown.flush();
                ended(token, failed);
            });
        });
        return true;
    }

    private static void onPage(UI ui, Runnable action) {
        try {
            ui.access(action::run);
        } catch (UIDetachedException e) {
            // the page is gone; the draft is stored as it was asked with
        }
    }

    private void show(CancellationToken token, String soFar, boolean thinking) {
        if (running == token && typing != null) {
            (thinking ? typing.reasoning : typing.text).setContent(soFar);
            JavascriptLibrary.scrollToBottomIfAtBottom(chat.getElement());
        }
    }

    private void came(CancellationToken token, Wizard.Request request, WizardMessage message, Map<String, String> written) {
        if (running != token) {
            return;
        }
        wizard().take(draft, request, message, written);
        typing = new Typing();
        drawTalk();
        if (!written.isEmpty()) {
            drawFields();
        }
        JavascriptLibrary.scrollToBottomIfAtBottom(chat.getElement());
        keep();
    }

    private void ended(CancellationToken token, Throwable failure) {
        if (running != token) {
            return;
        }
        running = null;
        typing = null;
        if (wizard().end(draft) != null && written != null && words.isEmpty()) {
            words.setValue(written);
        }
        drawTalk();
        drawBusy();
        JavascriptLibrary.scrollToBottomAfterLayout(chat.getElement());
        keep();
        if (failure != null && !(failure instanceof CancellationException)) {
            LoggerFactory.getLogger(WizardDialog.class).warn("The wizard got no answer: {}", failure.getMessage(), failure);
            Notification.warning(String.format(loc.getValue(S_L.MSG_WIZARD_FAILED), StringUtils.defaultIfBlank(failure.getMessage(), failure.getClass().getSimpleName())));
        }
    }

    /** The draft is the model's while it writes. */
    private void drawBusy() {
        boolean busy = running != null;
        stopButton.setVisible(busy);
        asking.forEach(button -> button.setEnabled(!busy));
        rowButtons.forEach(button -> button.setEnabled(!busy));
        areas.values().forEach(area -> area.setReadOnly(busy));
        createButton.setEnabled(!busy);
    }

    private void stop() {
        CancellationToken token = running;
        if (token != null) {
            token.cancel();
            ended(token, null);
        }
    }

    /** Stores the draft when there is something in it. */
    private void keep() {
        draft.setIdea(StringUtils.trimToNull(words.getValue()));
        if (draft.isDeleted() || draft.getId() == null && draft.getIdea() == null && !changed()) {
            return;
        }
        draft.setKind(wizard().kind());
        try {
            draft = personaDraftService.save(draft);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Whether the fields are others than what is reworked has. */
    private boolean changed() {
        try {
            PersonaDraft fresh = new PersonaDraft();
            fresh.setPersonaUuid(draft.getPersonaUuid());
            fresh.setReworkedGroupUuid(draft.getReworkedGroupUuid());
            wizard().fill(fresh);
            return !fresh.getFields().equals(draft.getFields());
        } catch (Exception e) {
            return true;
        }
    }

    private void discard() {
        try {
            stop();
            if (draft.getId() != null) {
                personaDraftService.delete(draft, false);
            }
            draft.setDeleted(true);
            close();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void finish() {
        if (areas.values().stream().anyMatch(TextArea::isInvalid)) {
            return;
        }
        if (StringUtils.isBlank(draft.getFields().get("name"))) {
            TextArea name = areas.get("name");
            name.setErrorMessage(loc.getValue(S_L.ERROR_NAME_MISSING));
            name.setInvalid(true);
            name.focus();
            return;
        }
        try {
            wizard().finish(draft);
            draft.setDeleted(true);
            close();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The draft, for tests. */
    public PersonaDraft getDraft() {
        return draft;
    }

    /** Writes the words and sends them, for tests. */
    public void sendForTest(String text) {
        words.setValue(text);
        send();
    }

    public void finishForTest() {
        finish();
    }

    /** Whether the model is asked now, for tests. */
    public boolean isBusy() {
        return running != null;
    }
}
