package com.github.enerccio.spicychat.ui.settings;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.ui.tabs.SettingsTabContributor;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.loc.LocalizationKey;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.dialogs.TextInputDialog;
import com.github.enerccio.llm.commons.ui.widgets.ResizableTextArea;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.loc.S_L;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** A tab of User Settings with named texts: the built-in ones can be duplicated, and the user's own changed, renamed and deleted. */
@Configurable
public abstract class TextsPanel implements SettingsTabContributor.Panel {

    private static final String TEXT_HEIGHT = "8em";

    @Autowired
    protected Localization loc;

    private final S_L help;
    private final S_L add;
    private final VerticalLayout list = new VerticalLayout();

    protected record NamedOne(String key, String name, String text, boolean builtIn) {
    }

    protected TextsPanel(S_L help, S_L add) {
        this.help = help;
        this.add = add;
    }

    protected abstract List<NamedOne> texts() throws Exception;

    /** @param from the key of the one it is a copy of, null for an empty one */
    protected abstract void create(String name, String text, String from) throws Exception;

    /** What stands under the text of one, null for nothing. */
    protected Component below(NamedOne one) throws Exception {
        return null;
    }

    /** A value that is null stays. */
    protected abstract void change(String key, String name, String text) throws Exception;

    protected abstract void delete(String key) throws Exception;

    /** What stands above the list, null for nothing. */
    protected Component above() throws Exception {
        return null;
    }

    @Override
    public Component create() {
        Span hint = new Span(loc.getValue(help));
        hint.addClassName(CssStyles.HINT_TEXT);
        Button addButton = new Button(loc.getValue(add), Solid.PLUS.create(), e -> askName(loc.getValue(add), null, name -> create(name, null, null)));
        addButton.setThemeName("primary");
        list.setPadding(false);
        VerticalLayout layout = new VerticalLayout(hint, addButton, list);
        layout.setWidthFull();
        return layout;
    }

    @Override
    public void refresh() throws Exception {
        list.removeAll();
        Component above = above();
        if (above != null) {
            list.add(above);
        }
        for (NamedOne one : texts()) {
            TextArea text = new TextArea();
            text.setAriaLabel(one.name());
            text.setWidthFull();
            text.setValue(one.text());
            text.setReadOnly(one.builtIn());
            ResizableTextArea.install(loc, text, TEXT_HEIGHT);
            text.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    try {
                        change(one.key(), null, StringUtils.strip(e.getValue()));
                    } catch (Exception ex) {
                        UIUtils.internalServerError(loc, ex);
                    }
                }
            });
            HorizontalLayout buttons = new HorizontalLayout(button(Solid.COPY.create(), S_L.LABEL_DUPLICATE,
                    () -> askName(loc.getValue(S_L.LABEL_DUPLICATE), String.format(loc.getValue(S_L.MSG_COPY_OF), one.name()), name -> create(name, text.getValue(), one.key()))));
            if (!one.builtIn()) {
                buttons.add(button(Solid.PEN.create(), L.LABEL_RENAME, () -> askName(loc.getValue(L.LABEL_RENAME), one.name(), name -> change(one.key(), name, null))),
                        button(Solid.TRASH.create(), L.LABEL_DELETE, () -> ConfirmDialog.show(loc.getValue(L.MSG_CONFIRM_DELETE), () -> run(() -> delete(one.key())))));
            }
            VerticalLayout content = new VerticalLayout(text);
            Component below = below(one);
            if (below != null) {
                content.add(below);
            }
            content.add(buttons);
            Details details = new Details(one.name() + (one.builtIn() ? " (" + loc.getValue(S_L.LABEL_BUILT_IN) + ")" : ""), content);
            details.setWidthFull();
            list.add(details);
        }
    }

    private Button button(Component icon, LocalizationKey label, Runnable action) {
        Button button = new Button(loc.getValue(label), icon, e -> action.run());
        button.setThemeName("tertiary small");
        return button;
    }

    protected interface Action {
        void run() throws Exception;
    }

    private interface Named {
        void with(String name) throws Exception;
    }

    private void askName(String title, String value, Named action) {
        new TextInputDialog.Builder(title, name -> run(() -> action.with(name))).showCancel(true).messageRequired().inputMessageLabel(loc.getValue(L.LABEL_NAME))
                .initialValue(StringUtils.defaultString(value)).build().open();
    }

    /** Does it and draws the list again. */
    protected void run(Action action) {
        try {
            action.run();
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }
}
