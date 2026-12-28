package com.github.enerccio.spicychat.ui.widgets;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.spicychat.chat.Actions;
import com.github.enerccio.spicychat.domain.templates.ActionArgumentsTemplateData;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.grid.Grid;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextField;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** The names of the values that go into the templates of an action or a request, with how the templates call them. */
@Configurable(preConstruction = true)
public class ArgumentsField extends Div {

    private static final int MAX_NAME = 100;

    @Autowired
    private Localization loc;

    private final List<Argument> arguments = new ArrayList<>();
    private final Grid<Argument> table = new Grid<>();
    private final Button add;
    private final S_L label;
    private final Runnable onChange;

    /** The table draws the field of one, which may not be there yet. */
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

    /** @param label what the names are, for the head of the table @param onChange told when the user changed something */
    public ArgumentsField(S_L label, S_L addLabel, Runnable onChange) {
        this.label = label;
        this.onChange = onChange;
        addClassName(SpicyCssStyles.ARGUMENTS);
        table.addComponentColumn(one -> new Span("{{" + inTemplates(one) + "}}")).setHeader(loc.getValue(S_L.LABEL_ARGUMENT_TEMPLATE)).setAutoWidth(true).setFlexGrow(0);
        table.addComponentColumn(this::field).setHeader(loc.getValue(label)).setFlexGrow(1);
        table.addComponentColumn(this::removeButton).setAutoWidth(true).setFlexGrow(0);
        table.setSelectionMode(Grid.SelectionMode.NONE);
        table.setAllRowsVisible(true);
        table.addThemeName("compact");
        table.setItems(arguments);
        add = new Button(loc.getValue(addLabel), Solid.PLUS.create(), e -> {
            arguments.add(new Argument(""));
            show();
            onChange.run();
        });
        add.setThemeName("tertiary small");
        add(table, add);
        show();
    }

    /** Its name in the templates: one alone has no number. */
    private String inTemplates(Argument one) {
        return arguments.size() == 1 ? "arg" : ActionArgumentsTemplateData.name(arguments.indexOf(one));
    }

    private TextField field(Argument one) {
        TextField field = new TextField();
        field.setWidthFull();
        field.setMaxLength(MAX_NAME);
        field.setPlaceholder(loc.getValue(S_L.LABEL_ACTION_ARG));
        field.setAriaLabel(loc.getValue(label));
        field.setValue(one.name);
        field.setErrorMessage(loc.getValue(S_L.ERROR_NAME_MISSING));
        field.setInvalid(one.invalid);
        field.addValueChangeListener(e -> {
            one.name = e.getValue();
            if (e.isFromClient()) {
                onChange.run();
            }
        });
        one.field = field;
        return field;
    }

    private Button removeButton(Argument one) {
        Button remove = new Button(Solid.TRASH.create(), e -> {
            arguments.remove(one);
            show();
            onChange.run();
        });
        remove.setThemeName("error tertiary small");
        remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
        remove.setAriaLabel(loc.getValue(L.LABEL_REMOVE));
        return remove;
    }

    /** All rows anew: with the number of arguments their names in the templates change. */
    private void show() {
        table.getDataProvider().refreshAll();
        table.setVisible(!arguments.isEmpty());
        add.setEnabled(arguments.size() < Actions.MAX_ARGUMENTS);
    }

    public void setNames(List<String> names) {
        arguments.clear();
        names.forEach(name -> arguments.add(new Argument(name)));
        show();
    }

    public List<String> getNames() {
        return arguments.stream().map(one -> one.name.strip()).toList();
    }

    public int size() {
        return arguments.size();
    }

    /** Whether all have the names they need: one alone may do without. @param mark whether those that have none are marked */
    public boolean check(boolean mark) {
        boolean right = true;
        for (Argument one : arguments) {
            boolean nameless = arguments.size() > 1 && StringUtils.isBlank(one.name);
            one.setInvalid(mark && nameless);
            right &= !nameless;
        }
        return right;
    }
}
