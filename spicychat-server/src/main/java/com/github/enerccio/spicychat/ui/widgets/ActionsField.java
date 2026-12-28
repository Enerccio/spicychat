package com.github.enerccio.spicychat.ui.widgets;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.TemplateHints;
import com.github.enerccio.llm.commons.ui.widgets.TextAreaPopoverComponent;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.chat.Actions;
import com.github.enerccio.spicychat.domain.model.ChatAction;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.templates.ActionArgumentsTemplateData;
import com.github.enerccio.spicychat.domain.templates.ActionTemplateData;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextField;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** The actions of a persona or a group: what the user can do in a chat instead of writing. */
@Configurable(preConstruction = true)
public class ActionsField extends Div {

    private static final int MAX_ARGUMENT_NAME = 100;

    @Autowired
    private Localization loc;
    @Autowired
    private Actions actions;

    private final Div list = new Div();
    private final List<Row> rows = new ArrayList<>();
    private final Runnable onChange;

    /** Something an action asks for. The table draws its field, which may not be there yet. */
    private static final class Argument {
        private String name;
        private boolean invalid;
        private TextField field;

        Argument(String name) {
            this.name = name;
        }

        private void setInvalid(boolean invalid) {
            this.invalid = invalid;
            if (field != null) {
                field.setInvalid(invalid);
            }
        }
    }

    /** An action on the page. {@code stored} is how it was last, null for a new one. */
    private final class Row extends Div {
        private ChatAction stored;
        private final String key;
        private final TextField name = new TextField(loc.getValue(L.LABEL_NAME));
        private final List<Argument> arguments = new ArrayList<>();
        private final Grid<Argument> table = new Grid<>();
        private final Button addArgument = new Button(loc.getValue(S_L.LABEL_ADD_ARGUMENT), Solid.PLUS.create(), e -> addArgument());
        private final TextAreaPopoverComponent shown = template(S_L.LABEL_ACTION_SHOWN, S_L.HELP_ACTION_SHOWN);
        private final TextAreaPopoverComponent told = template(S_L.LABEL_ACTION_TOLD, S_L.HELP_ACTION_TOLD);

        Row(ChatAction action) {
            stored = action;
            key = action == null ? UUID.randomUUID().toString() : action.getKey();
            if (action != null) {
                name.setValue(StringUtils.defaultString(action.getName()));
                action.getArguments().forEach(one -> arguments.add(new Argument(one)));
                shown.setValue(StringUtils.defaultString(action.getShown()));
                told.setValue(StringUtils.defaultString(action.getTold()));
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
            table.addComponentColumn(one -> new Span("{{" + inTemplates(one) + "}}")).setHeader(loc.getValue(S_L.LABEL_ARGUMENT_TEMPLATE)).setAutoWidth(true).setFlexGrow(0);
            table.addComponentColumn(this::field).setHeader(loc.getValue(S_L.LABEL_ARGUMENT)).setFlexGrow(1);
            table.addComponentColumn(this::removeButton).setAutoWidth(true).setFlexGrow(0);
            table.setSelectionMode(Grid.SelectionMode.NONE);
            table.setAllRowsVisible(true);
            table.addThemeName("compact");
            table.setItems(arguments);
            addArgument.setThemeName("tertiary small");
            showArguments();
            add(head, table, addArgument, shown, told);
            addClassName(SpicyCssStyles.ACTION_ROW);
            name.addValueChangeListener(e -> changed(e.isFromClient()));
            shown.addValueChangeListener(e -> changed(e.isFromClient()));
            told.addValueChangeListener(e -> changed(e.isFromClient()));
        }

        /** Its name in the templates: one alone has no number. */
        private String inTemplates(Argument one) {
            return arguments.size() == 1 ? "arg" : ActionArgumentsTemplateData.name(arguments.indexOf(one));
        }

        private TextField field(Argument one) {
            TextField field = new TextField();
            field.setWidthFull();
            field.setMaxLength(MAX_ARGUMENT_NAME);
            field.setPlaceholder(loc.getValue(S_L.LABEL_ACTION_ARG));
            field.setAriaLabel(loc.getValue(S_L.LABEL_ARGUMENT));
            field.setValue(one.name);
            field.setErrorMessage(loc.getValue(S_L.ERROR_NAME_MISSING));
            field.setInvalid(one.invalid);
            field.addValueChangeListener(e -> {
                one.name = e.getValue();
                changed(e.isFromClient());
            });
            one.field = field;
            return field;
        }

        private Button removeButton(Argument one) {
            Button remove = new Button(Solid.TRASH.create(), e -> {
                arguments.remove(one);
                showArguments();
                onChange.run();
            });
            remove.setThemeName("error tertiary small");
            remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
            remove.setAriaLabel(loc.getValue(L.LABEL_REMOVE));
            return remove;
        }

        private void addArgument() {
            arguments.add(new Argument(""));
            showArguments();
            onChange.run();
        }

        /** All rows anew: with the number of arguments their names in the templates change. */
        private void showArguments() {
            table.getDataProvider().refreshAll();
            table.setVisible(!arguments.isEmpty());
            addArgument.setEnabled(arguments.size() < Actions.MAX_ARGUMENTS);
        }

        private void changed(boolean fromClient) {
            if (fromClient) {
                onChange.run();
            }
        }

        private boolean empty() {
            return StringUtils.isAllBlank(name.getValue(), shown.getValue(), told.getValue());
        }

        /** Marks what is wrong. A new action that is not written yet is only marked when all is asked for. */
        private boolean check(boolean all) {
            boolean missing = all || stored != null;
            boolean named = StringUtils.isNotBlank(name.getValue());
            name.setErrorMessage(loc.getValue(S_L.ERROR_NAME_MISSING));
            name.setInvalid(missing && !named);
            boolean allNamed = true;
            for (Argument one : arguments) {
                // one alone needs no name
                boolean nameless = arguments.size() > 1 && StringUtils.isBlank(one.name);
                one.setInvalid(missing && nameless);
                allNamed &= !nameless;
            }
            boolean right = allNamed & check(shown, null) & check(told, missing ? loc.getValue(S_L.ERROR_ACTION_TOLD_MISSING) : null);
            return named && StringUtils.isNotBlank(told.getValue()) && right;
        }

        private boolean check(TextAreaPopoverComponent area, String missing) {
            String wrong;
            try {
                wrong = StringUtils.isBlank(area.getValue()) ? missing : actions.wrong(area.getValue(), arguments.size());
            } catch (Exception e) {
                wrong = e.getMessage();
            }
            area.setErrorMessage(wrong);
            area.setInvalid(wrong != null);
            return wrong == null;
        }

        private ChatAction action() {
            return new ChatAction(key, name.getValue().strip(), arguments.stream().map(one -> one.name.strip()).toList(), StringUtils.trimToNull(shown.getValue()), told.getValue().strip());
        }
    }

    /**
     * @param own      the actions there are
     * @param from     the group whose actions are there too, null for none
     * @param onChange told when the user changed something
     */
    public ActionsField(List<ChatAction> own, PersonaGroup from, Runnable onChange) {
        this.onChange = onChange;
        addClassName(SpicyCssStyles.ACTIONS);
        Span help = new Span(loc.getValue(S_L.HELP_ACTIONS));
        help.addClassName(CssStyles.HINT_TEXT);
        add(new H4(loc.getValue(S_L.LABEL_ACTIONS)), help);
        try {
            List<ChatAction> inherited = actions.inherited(from);
            if (!inherited.isEmpty()) {
                Span above = new Span(String.format(loc.getValue(S_L.MSG_ACTIONS_INHERITED), inherited.stream().map(ChatAction::getName).collect(Collectors.joining(", "))));
                above.addClassName(SpicyCssStyles.INHERITED);
                add(above);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
        list.addClassName(SpicyCssStyles.ACTIONS);
        own.forEach(this::addRow);
        add(list, new Button(loc.getValue(S_L.LABEL_ADD_ACTION), Solid.PLUS.create(), e -> addRow(null).name.focus()));
    }

    private Row addRow(ChatAction action) {
        Row row = new Row(action);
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

    /** The actions as they are on the page, where all are right; null when something is wrong, which is marked. Rows with nothing in them are left out. */
    public List<ChatAction> allOrNull() {
        boolean right = true;
        List<ChatAction> all = new ArrayList<>();
        for (Row row : rows) {
            if (!row.empty()) {
                if (row.check(true)) {
                    all.add(row.action());
                } else {
                    right = false;
                }
            }
        }
        return right ? all : null;
    }

    /** What can be stored now: an action that is wrong at the moment is marked and stays as it was. */
    public List<ChatAction> usable() {
        List<ChatAction> usable = new ArrayList<>();
        for (Row row : rows) {
            if (row.check(false)) {
                row.stored = row.action();
            }
            if (row.stored != null) {
                usable.add(row.stored);
            }
        }
        return usable;
    }

    /** Adds one as the user does, for tests. */
    public void addForTest(String name, List<String> arguments, String shown, String told) {
        Row row = addRow(null);
        row.name.setValue(name);
        arguments.forEach(one -> row.arguments.add(new Argument(one)));
        row.showArguments();
        row.shown.setValue(shown);
        row.told.setValue(told);
        onChange.run();
    }
}
