package com.github.enerccio.spicychat.ui.dialogs;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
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
import com.github.enerccio.llm.commons.loc.LocalizationKey;
import com.github.enerccio.llm.commons.ui.JavascriptLibrary;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.dialogs.TextInputDialog;
import com.github.enerccio.llm.commons.ui.widgets.DialogFocus;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.ui.widgets.ResizableTextArea;
import com.github.enerccio.llm.commons.ui.widgets.ScrollPanel;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.model.WizardQuestion;
import com.github.enerccio.spicychat.domain.service.Ages;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaDraftService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.wizard.PersonaWizard;
import com.github.enerccio.spicychat.domain.wizard.WizardField;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * The persona wizard: on the left what the user gives and the questions of the model, on the right the draft, which can be edited, written again field
 * by field, and locked. Nothing reaches a persona before Create; the draft is kept until then.
 */
@Configurable
public class PersonaWizardDialog extends Dialog {

    private static final String TEXT_HEIGHT = "8em";

    @Autowired
    private Localization loc;
    @Autowired
    private PersonaWizard wizard;
    @Autowired
    private PersonaDraftService personaDraftService;
    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private PersonaGroupService personaGroupService;
    @Autowired
    private UserService userService;
    @Autowired
    private User currentUser;

    private PersonaDraft draft;
    private final Runnable onClose;
    private final Div talk = new Div();
    private final Map<WizardField, TextArea> areas = new EnumMap<>(WizardField.class);
    private final Map<WizardField, Button> locks = new EnumMap<>(WizardField.class);
    private final List<Button> asking = new ArrayList<>();
    private Div status;
    private Button createButton;
    private TextArea idea;
    /** Stops the request that runs, null when none does. */
    private CancellationToken running;

    private record Place(PersonaGroup group, String label) {
    }

    /** @param draft one that is not stored yet is a new one; with a persona and no fields she is filled in */
    public PersonaWizardDialog(PersonaDraft draft, Runnable onClose) {
        this.draft = draft;
        this.onClose = onClose;
    }

    public void create() throws Exception {
        PersonaCard rework = personaCardService.findForUser(draft.getPersonaUuid());
        if (rework != null && draft.getFields().isEmpty()) {
            wizard.fill(draft, rework);
        }
        setHeaderTitle(rework == null ? loc.getValue(S_L.LABEL_PERSONA_WIZARD) : String.format(loc.getValue(S_L.LABEL_REWORK_TITLE), personaCardService.name(rework)));
        setSizeFull();
        setCloseOnOutsideClick(false);

        VerticalLayout start = start(rework == null);
        talk.addClassName(SpicyCssStyles.WIZARD_TALK);
        Button askButton = new Button(loc.getValue(S_L.LABEL_ASK_ME), Solid.COMMENTS.create(), e -> ask());
        Button writeButton = new Button(loc.getValue(S_L.LABEL_WRITE_DRAFT), Solid.WAND_MAGIC_SPARKLES.create(), e -> write());
        writeButton.setThemeName("primary");
        asking.add(askButton);
        asking.add(writeButton);
        Button stop = new Button(loc.getValue(L.LABEL_STOP), Solid.STOP.create(), e -> stop());
        Span thinking = new Span(loc.getValue(S_L.MSG_WIZARD_THINKING));
        thinking.addClassName(JoiCssStyles.CHAT_STATE);
        status = new Div(thinking, stop);
        status.addClassName(SpicyCssStyles.WIZARD_STATUS);
        status.setVisible(false);
        HorizontalLayout buttons = new HorizontalLayout(askButton, writeButton);
        buttons.setWrap(true);
        ScrollPanel left = new ScrollPanel(start, talk, buttons, status);
        left.addClassName(SpicyCssStyles.WIZARD_CHAT);

        ScrollPanel right = new ScrollPanel();
        right.addClassName(SpicyCssStyles.WIZARD_DRAFT);
        Span hint = new Span(loc.getValue(S_L.HELP_DRAFT));
        hint.addClassName(CssStyles.HINT_TEXT);
        right.add(hint);
        for (WizardField field : WizardField.values()) {
            right.add(fieldRow(field));
        }
        Div both = new Div(left, right);
        both.addClassName(SpicyCssStyles.WIZARD);
        both.setSizeFull();
        add(both);

        Button discard = new Button(loc.getValue(S_L.LABEL_DISCARD_DRAFT), e -> ConfirmDialog.show(loc.getValue(S_L.MSG_CONFIRM_DISCARD_DRAFT), this::discard));
        discard.setThemeName("error tertiary");
        Button later = new Button(loc.getValue(S_L.LABEL_KEEP_DRAFT), e -> close());
        createButton = new Button(loc.getValue(rework == null ? S_L.LABEL_CREATE_PERSONA : L.LABEL_SAVE), e -> finish());
        createButton.setThemeName("primary");
        getFooter().add(discard, later, createButton);
        addOpenedChangeListener(e -> {
            if (!e.isOpened()) {
                stop();
                keep();
                onClose.run();
            }
        });
        drawQuestions();
        drawFields();
        DialogFocus.onOpen(this, idea);
    }

    private VerticalLayout start(boolean fresh) throws Exception {
        List<PersonaWizard.Template> templates = wizard.templates();
        Select<PersonaWizard.Template> template = new Select<>();
        template.setLabel(loc.getValue(S_L.LABEL_WIZARD_TEMPLATE));
        template.setItems(templates);
        template.setItemLabelGenerator(PersonaWizard.Template::name);
        template.setValue(templates.stream().filter(t -> t.key().equals(draft.getTemplate())).findFirst().orElse(templates.getFirst()));
        template.setHelperText(template.getValue().text());
        template.addValueChangeListener(e -> {
            draft.setTemplate(e.getValue().key());
            template.setHelperText(e.getValue().text());
        });
        template.setWidthFull();
        List<Place> places = new ArrayList<>();
        places.add(new Place(null, loc.getValue(S_L.LABEL_TOP)));
        personaGroupService.paths(null).forEach((group, path) -> places.add(new Place(group, path)));
        Select<Place> place = new Select<>();
        place.setLabel(loc.getValue(S_L.LABEL_GROUP));
        place.setItems(places);
        place.setItemLabelGenerator(Place::label);
        place.setValue(places.stream().filter(p -> p.group() != null && p.group().getUuid().equals(draft.getGroupUuid())).findFirst().orElse(places.getFirst()));
        place.addValueChangeListener(e -> draft.setGroupUuid(e.getValue().group() == null ? null : e.getValue().group().getUuid()));
        place.setVisible(fresh);
        place.setWidthFull();
        idea = new TextArea(loc.getValue(S_L.LABEL_IDEA));
        idea.setWidthFull();
        idea.setPlaceholder(loc.getValue(S_L.PLACEHOLDER_IDEA));
        idea.setValue(StringUtils.defaultString(draft.getIdea()));
        idea.addValueChangeListener(e -> draft.setIdea(StringUtils.trimToNull(e.getValue())));
        ResizableTextArea.install(loc, idea, TEXT_HEIGHT);
        TextField name = field(L.LABEL_NAME, draft.getName(), value -> draft.setName(value));
        IntegerField age = new IntegerField(loc.getValue(S_L.LABEL_AGE));
        age.setMin(Ages.LEAST);
        age.setValue(draft.getAge());
        age.addValueChangeListener(e -> {
            try {
                Ages.check(e.getValue());
                draft.setAge(e.getValue());
                age.setInvalid(false);
            } catch (IllegalArgumentException ex) {
                draft.setAge(null);
                age.setErrorMessage(loc.getValue(S_L.ERROR_AGE));
                age.setInvalid(true);
            }
        });
        TextField relation = field(S_L.LABEL_RELATION, draft.getRelation(), value -> draft.setRelation(value));
        TextField tone = field(S_L.LABEL_GROUP_TONE, draft.getTone(), value -> draft.setTone(value));
        HorizontalLayout row = new HorizontalLayout(name, age, relation, tone);
        row.setWrap(true);
        row.setPadding(false);
        VerticalLayout start = new VerticalLayout(template, place, idea, row);
        start.setPadding(false);
        return start;
    }

    private TextField field(LocalizationKey label, String value, Consumer<String> set) {
        TextField field = new TextField(loc.getValue(label));
        field.setValue(StringUtils.defaultString(value));
        field.addValueChangeListener(e -> set.accept(StringUtils.trimToNull(e.getValue())));
        return field;
    }

    private Component fieldRow(WizardField field) {
        TextArea area = new TextArea(loc.getValue(field.label()));
        area.setWidthFull();
        if (field.number() || field == WizardField.NAME) {
            area.setMinRows(1);
        } else {
            ResizableTextArea.install(loc, area, TEXT_HEIGHT);
        }
        area.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                edited(field, e.getValue());
            }
        });
        areas.put(field, area);
        Button lock = new Button();
        lock.setThemeName("tertiary small");
        lock.addClickListener(e -> {
            if (!draft.getLocked().remove(field.key())) {
                draft.getLocked().add(field.key());
            }
            drawLock(field);
        });
        locks.put(field, lock);
        Button again = new Button(Solid.ARROWS_ROTATE.create(), e -> askWish(field));
        again.setThemeName("tertiary small");
        again.setTooltipText(loc.getValue(S_L.LABEL_REWRITE_FIELD));
        again.setAriaLabel(loc.getValue(S_L.LABEL_REWRITE_FIELD));
        asking.add(again);
        Div tools = new Div(again, lock);
        tools.addClassName(SpicyCssStyles.WIZARD_FIELD_TOOLS);
        Div row = new Div(area, tools);
        row.addClassName(SpicyCssStyles.WIZARD_FIELD);
        return row;
    }

    private void edited(WizardField field, String value) {
        TextArea area = areas.get(field);
        try {
            String checked = field.check(value);
            area.setInvalid(false);
            if (checked == null) {
                draft.getFields().remove(field.key());
            } else {
                draft.getFields().put(field.key(), checked);
            }
        } catch (IllegalArgumentException e) {
            area.setErrorMessage(loc.getValue(field == WizardField.AGE ? S_L.ERROR_AGE : S_L.ERROR_TALKATIVENESS));
            area.setInvalid(true);
        }
    }

    private void drawFields() {
        areas.forEach((field, area) -> {
            area.setValue(StringUtils.defaultString(draft.getFields().get(field.key())));
            area.setInvalid(false);
            drawLock(field);
        });
    }

    private void drawLock(WizardField field) {
        boolean locked = draft.getLocked().contains(field.key());
        Button lock = locks.get(field);
        lock.setIcon(locked ? Solid.LOCK.create() : Solid.LOCK_OPEN.create());
        lock.setTooltipText(loc.getValue(locked ? S_L.LABEL_UNLOCK_FIELD : S_L.LABEL_LOCK_FIELD));
        lock.setAriaLabel(loc.getValue(locked ? S_L.LABEL_UNLOCK_FIELD : S_L.LABEL_LOCK_FIELD));
        lock.getElement().setAttribute("aria-pressed", String.valueOf(locked));
    }

    private void drawQuestions() {
        talk.removeAll();
        for (int at = 0; at < draft.getQuestions().size(); at++) {
            talk.add(questionCard(at));
        }
    }

    /** The question at the place in the draft. A save gives another copy of the draft, so the answer goes into the one there is then. */
    private Component questionCard(int at) {
        WizardQuestion question = draft.getQuestions().get(at);
        Span text = new Span(question.getQuestion());
        TextField answer = new TextField();
        answer.setWidthFull();
        answer.setPlaceholder(loc.getValue(S_L.PLACEHOLDER_ANSWER));
        answer.setAriaLabel(question.getQuestion());
        answer.setValue(StringUtils.defaultString(question.getAnswer()));
        answer.addValueChangeListener(e -> draft.getQuestions().get(at).setAnswer(StringUtils.strip(e.getValue())));
        Div suggestions = new Div();
        suggestions.addClassName(SpicyCssStyles.WIZARD_SUGGESTIONS);
        for (String suggestion : question.getSuggestions()) {
            Button pick = new Button(suggestion, e -> answer.setValue(suggestion));
            pick.setThemeName("small");
            suggestions.add(pick);
        }
        Button you = new Button(loc.getValue(S_L.LABEL_YOU_DECIDE), e -> answer.setValue(""));
        you.setThemeName("tertiary small");
        suggestions.add(you);
        Div card = new Div(text, suggestions, answer);
        card.addClassName(SpicyCssStyles.WIZARD_QUESTION);
        return card;
    }

    private void ask() {
        run((copy, token) -> wizard.ask(copy, token));
    }

    private void write() {
        run((copy, token) -> wizard.write(copy, token));
    }

    private void askWish(WizardField field) {
        new TextInputDialog.Builder(String.format(loc.getValue(S_L.LABEL_REWRITE_TITLE), loc.getValue(field.label())),
                wish -> run((copy, token) -> wizard.rewrite(copy, field, wish, token))).inputMessageLabel(loc.getValue(S_L.LABEL_WISH)).showCancel(true).build().open();
    }

    private interface Request {
        PersonaWizard.Answer run(PersonaDraft draft, CancellationToken token) throws Exception;
    }

    /** Asks the model on a thread of its own, in the request scope of the user; the answer is put into the draft on the page. */
    private void run(Request request) {
        if (running != null) {
            return;
        }
        UI ui = UI.getCurrent();
        CancellationToken token = new CancellationToken();
        User owner;
        try {
            // the draft gets its id here, which names its cache session
            draft = personaDraftService.save(draft);
            owner = userService.find(currentUser.getId());
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        PersonaDraft asked = draft;
        running = token;
        busy(true);
        Thread.ofVirtual().name("persona-wizard").start(() -> {
            PersonaWizard.Answer answer = null;
            Throwable failure = null;
            try (ApiRequestAttributes attributes = new ApiRequestAttributes(owner, new SessionPoint()); InRequestScope _ = new InRequestScope(attributes)) {
                answer = request.run(asked, token);
            } catch (Throwable e) {
                failure = e;
            }
            PersonaWizard.Answer came = answer;
            Throwable failed = failure;
            try {
                ui.access(() -> answered(token, came, failed));
            } catch (UIDetachedException e) {
                // the page is gone; the draft is stored as it was asked with
            }
        });
    }

    private void answered(CancellationToken token, PersonaWizard.Answer answer, Throwable failure) {
        if (running != token) {
            return;
        }
        running = null;
        busy(false);
        if (failure instanceof CancellationException) {
            return;
        }
        if (failure instanceof PersonaWizard.NoModelException) {
            Notification.warning(loc.getValue(S_L.MSG_WIZARD_NO_MODEL));
            return;
        }
        if (failure != null) {
            LoggerFactory.getLogger(PersonaWizardDialog.class).warn("The persona wizard got no answer: {}", failure.getMessage(), failure);
            Notification.warning(String.format(loc.getValue(S_L.MSG_WIZARD_FAILED), StringUtils.defaultIfBlank(failure.getMessage(), failure.getClass().getSimpleName())));
            return;
        }
        wizard.take(draft, answer);
        if (!answer.questions().isEmpty()) {
            drawQuestions();
            JavascriptLibrary.scrollIntoViewAfterLayout(talk.getComponentAt(draft.getQuestions().size() - answer.questions().size()).getElement());
        }
        if (!answer.fields().isEmpty()) {
            drawFields();
        }
        keep();
    }

    private void busy(boolean busy) {
        status.setVisible(busy);
        asking.forEach(button -> button.setEnabled(!busy));
        createButton.setEnabled(!busy);
    }

    private void stop() {
        CancellationToken token = running;
        if (token != null) {
            running = null;
            token.cancel();
            busy(false);
        }
    }

    /** Stores the draft when there is something in it. */
    private void keep() {
        if (draft.isDeleted() || draft.getId() == null && draft.getIdea() == null && draft.getName() == null && draft.getQuestions().isEmpty()
                && (draft.getFields().isEmpty() || draft.getPersonaUuid() != null)) {
            return;
        }
        try {
            draft = personaDraftService.save(draft);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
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
        if (StringUtils.isBlank(draft.getFields().get(WizardField.NAME.key()))) {
            TextArea name = areas.get(WizardField.NAME);
            name.setErrorMessage(loc.getValue(S_L.ERROR_NAME_MISSING));
            name.setInvalid(true);
            name.focus();
            return;
        }
        try {
            wizard.finish(draft);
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

    /** What the buttons do, for tests. */
    public void askForTest() {
        ask();
    }

    public void writeForTest() {
        write();
    }

    public void finishForTest() {
        finish();
    }

    /** Whether the model is asked now, for tests. */
    public boolean isBusy() {
        return running != null;
    }
}
