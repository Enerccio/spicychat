package com.github.enerccio.spicychat.ui.settings;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.ui.tabs.SettingsTabContributor;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.loc.LocalizationKey;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.ui.dialogs.TextInputDialog;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.PersonaTemplate;
import com.github.enerccio.spicychat.domain.service.PersonaTemplateService;
import com.github.enerccio.spicychat.domain.wizard.PersonaWizard;
import com.github.enerccio.spicychat.loc.S_L;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import java.util.function.Consumer;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** User Settings → Wizard templates: the kinds of persona the wizard can make. The built-in ones can be duplicated and changed as the user's own. */
@Configurable
public class WizardTemplatesPanel implements SettingsTabContributor.Panel {

    @Autowired
    private Localization loc;
    @Autowired
    private PersonaWizard wizard;
    @Autowired
    private PersonaTemplateService personaTemplateService;

    private final VerticalLayout list = new VerticalLayout();

    @Override
    public Component create() {
        Span hint = new Span(loc.getValue(S_L.HELP_WIZARD_TEMPLATES));
        hint.addClassName(CssStyles.HINT_TEXT);
        Button add = new Button(loc.getValue(S_L.LABEL_NEW_TEMPLATE), Solid.PLUS.create(), e -> askName(loc.getValue(S_L.LABEL_NEW_TEMPLATE), null, name -> {
            PersonaTemplate template = new PersonaTemplate();
            template.setName(name);
            personaTemplateService.save(template);
        }));
        add.setThemeName("primary");
        list.setPadding(false);
        VerticalLayout layout = new VerticalLayout(hint, add, list);
        layout.setWidthFull();
        return layout;
    }

    @Override
    public void refresh() throws Exception {
        list.removeAll();
        for (PersonaWizard.Template template : wizard.templates()) {
            TextArea text = new TextArea();
            text.setAriaLabel(template.name());
            text.setWidthFull();
            text.setValue(template.text());
            text.setReadOnly(template.builtIn());
            text.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    change(template, stored -> stored.setText(StringUtils.trimToNull(e.getValue())), false);
                }
            });
            HorizontalLayout buttons = new HorizontalLayout(button(Solid.COPY.create(), S_L.LABEL_DUPLICATE, () -> askName(loc.getValue(S_L.LABEL_DUPLICATE),
                    String.format(loc.getValue(S_L.MSG_COPY_OF), template.name()), name -> {
                        PersonaTemplate copy = new PersonaTemplate();
                        copy.setName(name);
                        copy.setText(template.text());
                        personaTemplateService.save(copy);
                    })));
            if (!template.builtIn()) {
                buttons.add(button(Solid.PEN.create(), L.LABEL_RENAME, () -> askName(loc.getValue(L.LABEL_RENAME), template.name(), name -> change(template, stored -> stored.setName(name), true))),
                        button(Solid.TRASH.create(), L.LABEL_DELETE, () -> ConfirmDialog.show(loc.getValue(L.MSG_CONFIRM_DELETE), () -> run(() -> {
                            PersonaTemplate stored = personaTemplateService.findForUser(template.key());
                            if (stored != null) {
                                personaTemplateService.delete(stored, false);
                            }
                        }))));
            }
            Details details = new Details(template.name() + (template.builtIn() ? " (" + loc.getValue(S_L.LABEL_BUILT_IN) + ")" : ""), new VerticalLayout(text, buttons));
            details.setWidthFull();
            list.add(details);
        }
    }

    private Button button(Component icon, LocalizationKey label, Runnable action) {
        Button button = new Button(loc.getValue(label), icon, e -> action.run());
        button.setThemeName("tertiary small");
        return button;
    }

    private interface Action {
        void run() throws Exception;
    }

    private interface Named {
        void with(String name) throws Exception;
    }

    private void askName(String title, String value, Named action) {
        new TextInputDialog.Builder(title, name -> run(() -> action.with(name))).showCancel(true).messageRequired().inputMessageLabel(loc.getValue(L.LABEL_NAME))
                .initialValue(StringUtils.defaultString(value)).build().open();
    }

    private void change(PersonaWizard.Template template, Consumer<PersonaTemplate> change, boolean redraw) {
        try {
            PersonaTemplate stored = personaTemplateService.findForUser(template.key());
            if (stored != null) {
                change.accept(stored);
                personaTemplateService.save(stored);
            }
            if (redraw) {
                refresh();
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void run(Action action) {
        try {
            action.run();
            refresh();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }
}
