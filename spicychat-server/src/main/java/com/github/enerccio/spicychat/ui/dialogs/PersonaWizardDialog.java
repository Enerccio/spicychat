package com.github.enerccio.spicychat.ui.dialogs;

import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.wizard.PersonaWizard;
import com.github.enerccio.spicychat.domain.wizard.Wizard;
import com.github.enerccio.spicychat.loc.S_L;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.select.Select;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** The wizard of the personas. */
@Configurable
public class PersonaWizardDialog extends WizardDialog {

    @Autowired
    private PersonaWizard wizard;
    @Autowired
    private PersonaCardService personaCardService;

    public PersonaWizardDialog(PersonaDraft draft, Runnable onClose) {
        super(draft, onClose);
    }

    @Override
    protected Wizard wizard() {
        return wizard;
    }

    @Override
    protected String title(boolean reworks) throws Exception {
        return reworks ? String.format(loc.getValue(S_L.LABEL_REWORK_TITLE), personaCardService.name(personaCardService.findForUser(draft.getPersonaUuid())))
                : loc.getValue(S_L.LABEL_PERSONA_WIZARD);
    }

    @Override
    protected S_L help() {
        return S_L.HELP_PERSONA_WIZARD;
    }

    @Override
    protected S_L createLabel() {
        return S_L.LABEL_CREATE_PERSONA;
    }

    @Override
    protected boolean ownProperties() {
        return false;
    }

    @Override
    protected List<Component> options(boolean reworks) throws Exception {
        List<PersonaWizard.Template> templates = wizard.templates();
        Select<PersonaWizard.Template> template = new Select<>();
        template.setLabel(loc.getValue(S_L.LABEL_WIZARD_TEMPLATE));
        template.setItems(templates);
        template.setItemLabelGenerator(PersonaWizard.Template::name);
        template.setValue(templates.stream().filter(one -> one.key().equals(draft.getTemplate())).findFirst().orElse(templates.getFirst()));
        template.setTooltipText(template.getValue().text());
        template.addValueChangeListener(e -> {
            draft.setTemplate(e.getValue().key());
            template.setTooltipText(e.getValue().text());
        });
        List<Component> options = new ArrayList<>(List.of(template));
        if (!reworks) {
            options.add(places());
        }
        return options;
    }
}
