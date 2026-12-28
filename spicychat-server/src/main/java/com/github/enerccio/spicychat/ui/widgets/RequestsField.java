package com.github.enerccio.spicychat.ui.widgets;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.TemplateHints;
import com.github.enerccio.llm.commons.ui.widgets.TextAreaPopoverComponent;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.chat.Actions;
import com.github.enerccio.spicychat.chat.Requests;
import com.github.enerccio.spicychat.domain.model.ChatAction;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.model.PersonaRequest;
import com.github.enerccio.spicychat.domain.model.PersonaRequest.Answer;
import com.github.enerccio.spicychat.domain.templates.ActionTemplateData;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** The requests of a persona or a group: what she can ask the user to do. */
@Configurable(preConstruction = true)
public class RequestsField extends Div {

    @Autowired
    private Localization loc;
    @Autowired
    private Actions actions;
    @Autowired
    private Requests requests;

    private final Div list = new Div();
    private final List<Row> rows = new ArrayList<>();
    private final Supplier<List<ChatAction>> own;
    private final Runnable onChange;
    private List<ChatAction> above = List.of();

    /** A request on the page. {@code stored} is how it was last, null for a new one. */
    private final class Row extends Div {
        private PersonaRequest stored;
        private final String key;
        private final TextField name = new TextField(loc.getValue(L.LABEL_NAME));
        private final TextArea use = new TextArea(loc.getValue(S_L.LABEL_REQUEST_USE));
        private final ArgumentsField arguments = new ArgumentsField(S_L.LABEL_REQUEST_ARGUMENT, S_L.LABEL_ADD_REQUEST_ARGUMENT, this::changed);
        private final TextAreaPopoverComponent shown = template(S_L.LABEL_ACTION_SHOWN, S_L.HELP_REQUEST_SHOWN);
        private final Select<Answer> answer = new Select<>();
        private final TextAreaPopoverComponent field = template(S_L.LABEL_REQUEST_FIELD, S_L.HELP_REQUEST_FIELD);
        private final Select<ChatAction> action = new Select<>();
        /** The action it had, which may not be there any more. */
        private String actionKey;
        private String actionName;

        Row(PersonaRequest request) {
            stored = request;
            key = request == null ? UUID.randomUUID().toString() : request.getKey();
            use.setWidthFull();
            use.setHelperText(loc.getValue(S_L.HELP_REQUEST_USE));
            answer.setLabel(loc.getValue(S_L.LABEL_REQUEST_ANSWER));
            answer.setItems(Answer.values());
            answer.setItemLabelGenerator(one -> loc.getValue(switch (one) {
                case YES_NO -> S_L.LABEL_REQUEST_YES_NO;
                case TEXT -> S_L.LABEL_REQUEST_TEXT;
                case ACTION -> S_L.LABEL_REQUEST_ACTION;
            }));
            answer.setWidthFull();
            answer.setValue(Answer.YES_NO);
            action.setLabel(loc.getValue(S_L.LABEL_REQUEST_WHICH_ACTION));
            action.setItemLabelGenerator(ChatAction::getName);
            action.setErrorMessage(loc.getValue(S_L.ERROR_REQUEST_ACTION_MISSING));
            action.setWidthFull();
            if (request != null) {
                name.setValue(StringUtils.defaultString(request.getName()));
                use.setValue(StringUtils.defaultString(request.getUse()));
                arguments.setNames(request.getArguments());
                shown.setValue(StringUtils.defaultString(request.getShown()));
                answer.setValue(request.getAnswer());
                field.setValue(StringUtils.defaultString(request.getField()));
                actionKey = request.getAction();
                actionName = request.getActionName();
            }
            Button remove = new Button(Solid.TRASH.create(), e -> {
                rows.remove(this);
                list.remove(this);
                onChange.run();
            });
            remove.setThemeName("error tertiary");
            remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
            remove.setAriaLabel(loc.getValue(L.LABEL_REMOVE));
            Div head = new Div(name, remove);
            head.addClassName(SpicyCssStyles.ACTION_HEAD);
            add(head, use, arguments, shown, answer, field, action);
            addClassName(SpicyCssStyles.ACTION_ROW);
            showActions();
            showAnswer();
            name.addValueChangeListener(e -> changed(e.isFromClient()));
            use.addValueChangeListener(e -> changed(e.isFromClient()));
            shown.addValueChangeListener(e -> changed(e.isFromClient()));
            field.addValueChangeListener(e -> changed(e.isFromClient()));
            answer.addValueChangeListener(e -> {
                showAnswer();
                changed(e.isFromClient());
            });
            action.addValueChangeListener(e -> {
                if (e.isFromClient() && e.getValue() != null) {
                    choose(e.getValue());
                    onChange.run();
                }
            });
        }

        private void choose(ChatAction chosen) {
            actionKey = chosen.getKey();
            actionName = chosen.getName();
        }

        private void showAnswer() {
            field.setVisible(answer.getValue() == Answer.TEXT);
            action.setVisible(answer.getValue() == Answer.ACTION);
        }

        /** The actions there are now; the chosen one stays chosen, also under a new name. */
        private void showActions() {
            List<ChatAction> all = new ArrayList<>(own.get());
            above.stream().filter(one -> all.stream().noneMatch(nearer -> nearer.getName().equalsIgnoreCase(one.getName()))).forEach(all::add);
            action.setItems(all);
            all.stream().filter(one -> Objects.equals(one.getKey(), actionKey)).findFirst()
                    .or(() -> all.stream().filter(one -> one.getName().equalsIgnoreCase(actionName)).findFirst()).ifPresent(one -> {
                        choose(one);
                        action.setValue(one);
                    });
        }

        private void changed() {
            changed(true);
        }

        private void changed(boolean fromClient) {
            if (fromClient) {
                onChange.run();
            }
        }

        private boolean empty() {
            return StringUtils.isAllBlank(name.getValue(), use.getValue(), shown.getValue(), field.getValue());
        }

        /** Marks what is wrong. A new request that is not written yet is only marked when all is asked for. */
        private boolean check(boolean all) {
            boolean missing = all || stored != null;
            boolean named = StringUtils.isNotBlank(name.getValue());
            name.setErrorMessage(loc.getValue(S_L.ERROR_NAME_MISSING));
            name.setInvalid(missing && !named);
            boolean right = named & arguments.check(missing) & check(shown, false, missing);
            if (answer.getValue() == Answer.TEXT) {
                right &= check(field, true, missing);
            } else if (answer.getValue() == Answer.ACTION) {
                boolean none = action.getValue() == null;
                action.setInvalid(missing && none);
                right &= !none;
            }
            return right;
        }

        private boolean check(TextAreaPopoverComponent area, boolean needed, boolean mark) {
            boolean blank = StringUtils.isBlank(area.getValue());
            String wrong;
            try {
                wrong = blank ? needed ? loc.getValue(S_L.ERROR_REQUEST_FIELD_MISSING) : null : actions.wrong(area.getValue(), arguments.size());
            } catch (Exception e) {
                wrong = e.getMessage();
            }
            area.setErrorMessage(wrong);
            area.setInvalid(wrong != null && (mark || !blank));
            return wrong == null;
        }

        private PersonaRequest request() {
            PersonaRequest request = new PersonaRequest(key, name.getValue().strip(), answer.getValue(), arguments.getNames(), StringUtils.trimToNull(shown.getValue()));
            request.setUse(StringUtils.trimToNull(use.getValue()));
            if (answer.getValue() == Answer.TEXT) {
                request.setField(field.getValue().strip());
            } else if (answer.getValue() == Answer.ACTION) {
                request.setAction(actionKey);
                request.setActionName(actionName);
            }
            return request;
        }
    }

    /**
     * @param there    the requests there are
     * @param from     the group whose requests and actions are there too, null for none
     * @param own      the actions beside the requests, as they are on the page
     * @param onChange told when the user changed something
     */
    public RequestsField(List<PersonaRequest> there, PersonaGroup from, Supplier<List<ChatAction>> own, Runnable onChange) {
        this.own = own;
        this.onChange = onChange;
        addClassName(SpicyCssStyles.ACTIONS);
        Span help = new Span(loc.getValue(S_L.HELP_REQUESTS));
        help.addClassName(CssStyles.HINT_TEXT);
        add(new H4(loc.getValue(S_L.LABEL_REQUESTS)), help);
        try {
            above = actions.inherited(from);
            List<PersonaRequest> inherited = requests.inherited(from);
            if (!inherited.isEmpty()) {
                Span names = new Span(String.format(loc.getValue(S_L.MSG_ACTIONS_INHERITED), inherited.stream().map(PersonaRequest::getName).collect(Collectors.joining(", "))));
                names.addClassName(SpicyCssStyles.INHERITED);
                add(names);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        list.addClassName(SpicyCssStyles.ACTIONS);
        there.forEach(this::addRow);
        add(list, new Button(loc.getValue(S_L.LABEL_ADD_REQUEST), Solid.PLUS.create(), e -> addRow(null).name.focus()));
    }

    /** The actions beside the requests are others now. */
    public void actionsChanged() {
        rows.forEach(Row::showActions);
    }

    private Row addRow(PersonaRequest request) {
        Row row = new Row(request);
        rows.add(row);
        list.add(row);
        return row;
    }

    private TextAreaPopoverComponent template(S_L label, S_L help) {
        TextAreaPopoverComponent area = new TextAreaPopoverComponent(loc.getValue(label));
        area.setPopoverContent(TemplateHints.create(loc, area, area.getPopover(), ActionTemplateData.class, null));
        area.setHelperText(loc.getValue(help));
        area.setWidthFull();
        return area;
    }

    /** The requests as they are on the page, where all are right; null when something is wrong, which is marked. Rows with nothing in them are left out. */
    public List<PersonaRequest> allOrNull() {
        boolean right = true;
        List<PersonaRequest> all = new ArrayList<>();
        for (Row row : rows) {
            if (!row.empty()) {
                if (row.check(true)) {
                    all.add(row.request());
                } else {
                    right = false;
                }
            }
        }
        return right ? all : null;
    }

    /** What can be stored now: a request that is wrong at the moment is marked and stays as it was. */
    public List<PersonaRequest> usable() {
        List<PersonaRequest> usable = new ArrayList<>();
        for (Row row : rows) {
            if (row.check(false)) {
                row.stored = row.request();
            }
            if (row.stored != null) {
                usable.add(row.stored);
            }
        }
        return usable;
    }

    /** Adds one as the user does, for tests. @param action the name of the action, null for none */
    public void addForTest(String name, List<String> arguments, String shown, Answer answer, String field, String action) {
        Row row = addRow(null);
        row.name.setValue(name);
        row.arguments.setNames(arguments);
        row.shown.setValue(shown);
        row.answer.setValue(answer);
        row.field.setValue(StringUtils.defaultString(field));
        if (action != null) {
            ChatAction chosen = row.action.getListDataView().getItems().filter(one -> one.getName().equals(action)).findFirst().orElseThrow();
            row.choose(chosen);
            row.action.setValue(chosen);
        }
        onChange.run();
    }
}
