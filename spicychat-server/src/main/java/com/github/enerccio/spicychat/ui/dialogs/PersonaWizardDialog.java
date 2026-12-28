package com.github.enerccio.spicychat.ui.dialogs;

import com.github.enerccio.joi.domain.bodies.Appearance;
import com.github.enerccio.joi.domain.model.impl.Model;
import com.github.enerccio.joi.domain.service.ModelService;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.wizard.PersonaWizard;
import com.github.enerccio.spicychat.domain.wizard.Wizard;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Image;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.data.renderer.ComponentRenderer;
import com.vaadin.flow.server.streams.DownloadHandler;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** The wizard of the personas. */
@Configurable
public class PersonaWizardDialog extends WizardDialog {

    @Autowired
    private PersonaWizard wizard;
    /** The snapshot of a model that shows it whole. */
    private static final String FRONT = "full-front";

    @Autowired
    private ModelService modelService;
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
            List<Model> models = wizard.bodies();
            if (!models.isEmpty()) {
                options.add(bodies(models));
            }
        }
        return options;
    }

    /** The 3D body she gets. The model reads how it looks. */
    private Select<Model> bodies(List<Model> models) {
        Select<Model> body = new Select<>();
        body.setLabel(loc.getValue(S_L.LABEL_WIZARD_BODY));
        body.setItems(models);
        body.setItemLabelGenerator(model -> model == null ? loc.getValue(S_L.LABEL_WIZARD_NO_BODY) : model.getName());
        body.setRenderer(new ComponentRenderer<>(this::choice));
        body.setEmptySelectionAllowed(true);
        body.setEmptySelectionCaption(loc.getValue(S_L.LABEL_WIZARD_NO_BODY));
        body.setValue(models.stream().filter(model -> model.getUuid().equals(draft.getModelUuid())).findFirst().orElse(null));
        body.addValueChangeListener(e -> {
            draft.setModelUuid(e.getValue() == null ? null : e.getValue().getUuid());
            described(body);
        });
        described(body);
        return body;
    }

    /** Says so when the model can not be told how the body looks. */
    private void described(Select<Model> body) {
        boolean unknown = body.getValue() != null && StringUtils.isBlank(Appearance.of(body.getValue()));
        body.setHelperText(unknown ? loc.getValue(S_L.HINT_WIZARD_BODY_UNKNOWN) : null);
    }

    private Component choice(Model model) {
        Div choice = new Div();
        choice.addClassName(SpicyCssStyles.BODY_CHOICE);
        if (model == null) {
            choice.setText(loc.getValue(S_L.LABEL_WIZARD_NO_BODY));
            return choice;
        }
        try {
            String shot = model.getSnapshots().get(FRONT);
            File file = shot == null ? null : modelService.imageFile(model, shot);
            if (file != null) {
                choice.add(new Image(DownloadHandler.forFile(file, file.getName()).inline(), ""));
            }
        } catch (Exception e) {
            LoggerFactory.getLogger(PersonaWizardDialog.class).warn("The picture of a model is missing: {}", e.getMessage());
        }
        choice.add(new Span(model.getName()));
        return choice;
    }
}
