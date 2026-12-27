package com.github.enerccio.spicychat.ui.settings;

import com.github.enerccio.joi.ui.tabs.SettingsTabContributor;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.Ability;
import com.github.enerccio.spicychat.domain.service.AbilityService;
import com.github.enerccio.spicychat.loc.S_L;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** User Settings → What personas may do: the choice where neither the persona nor a group around her has one. */
@Configurable
public class AbilitiesPanel implements SettingsTabContributor.Panel {

    @Autowired
    private Localization loc;
    @Autowired
    private AbilityService abilityService;

    private final VerticalLayout layout = new VerticalLayout();

    @Override
    public Component create() {
        layout.setWidthFull();
        return layout;
    }

    @Override
    public void refresh() throws Exception {
        layout.removeAll();
        Span hint = new Span(loc.getValue(S_L.HELP_ABILITIES_DEFAULT));
        hint.addClassName(CssStyles.HINT_TEXT);
        layout.add(hint);
        for (Ability ability : Ability.values()) {
            Checkbox box = new Checkbox(loc.getValue(ability.label()), abilityService.standard(ability));
            box.setHelperText(loc.getValue(ability.help()));
            box.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    try {
                        abilityService.setStandard(ability, e.getValue());
                    } catch (Exception failed) {
                        UIUtils.internalServerError(loc, failed);
                    }
                }
            });
            layout.add(box);
        }
    }
}
