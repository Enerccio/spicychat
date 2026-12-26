package com.github.enerccio.spicychat.ui.dialogs;

import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.wizard.GroupWizard;
import com.github.enerccio.spicychat.domain.wizard.Wizard;
import com.github.enerccio.spicychat.loc.S_L;
import com.vaadin.flow.component.Component;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** The wizard of the groups. */
@Configurable
public class GroupWizardDialog extends WizardDialog {

    @Autowired
    private GroupWizard wizard;
    @Autowired
    private PersonaGroupService groups;

    public GroupWizardDialog(PersonaDraft draft, Runnable onClose) {
        super(draft, onClose);
    }

    @Override
    protected Wizard wizard() {
        return wizard;
    }

    @Override
    protected String title(boolean reworks) throws Exception {
        return reworks ? String.format(loc.getValue(S_L.LABEL_REWORK_TITLE), groups.findForUser(draft.getReworkedGroupUuid()).getName())
                : loc.getValue(S_L.LABEL_GROUP_WIZARD);
    }

    @Override
    protected S_L help() {
        return S_L.HELP_GROUP_WIZARD;
    }

    @Override
    protected S_L createLabel() {
        return S_L.LABEL_CREATE_GROUP;
    }

    @Override
    protected boolean ownProperties() {
        return true;
    }

    @Override
    protected List<Component> options(boolean reworks) throws Exception {
        return reworks ? List.of() : List.of(places());
    }
}
