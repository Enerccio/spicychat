package com.github.enerccio.spicychat.ui.settings;

import com.github.enerccio.spicychat.domain.model.PersonaTemplate;
import com.github.enerccio.spicychat.domain.service.PersonaTemplateService;
import com.github.enerccio.spicychat.domain.wizard.PersonaWizard;
import com.github.enerccio.spicychat.loc.S_L;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** User Settings → Wizard templates: the kinds of persona the wizard can make. */
@Configurable
public class WizardTemplatesPanel extends TextsPanel {

    @Autowired
    private PersonaWizard wizard;
    @Autowired
    private PersonaTemplateService personaTemplateService;

    public WizardTemplatesPanel() {
        super(S_L.HELP_WIZARD_TEMPLATES, S_L.LABEL_NEW_TEMPLATE);
    }

    @Override
    protected List<NamedOne> texts() throws Exception {
        return wizard.templates().stream().map(one -> new NamedOne(one.key(), one.name(), one.text(), one.builtIn())).toList();
    }

    @Override
    protected void create(String name, String text, String from) throws Exception {
        PersonaTemplate template = new PersonaTemplate();
        template.setName(name);
        template.setText(StringUtils.trimToNull(text));
        personaTemplateService.save(template);
    }

    @Override
    protected void change(String key, String name, String text) throws Exception {
        PersonaTemplate stored = personaTemplateService.findForUser(key);
        if (stored == null) {
            return;
        }
        if (name != null) {
            stored.setName(name);
        }
        if (text != null) {
            stored.setText(StringUtils.trimToNull(text));
        }
        personaTemplateService.save(stored);
    }

    @Override
    protected void delete(String key) throws Exception {
        PersonaTemplate stored = personaTemplateService.findForUser(key);
        if (stored != null) {
            personaTemplateService.delete(stored, false);
        }
    }
}
