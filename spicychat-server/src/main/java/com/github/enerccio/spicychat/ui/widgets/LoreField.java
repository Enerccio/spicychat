package com.github.enerccio.spicychat.ui.widgets;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.PersonaLore;
import com.github.enerccio.spicychat.domain.service.PersonaLoreService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextArea;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** What a persona made up about herself: the user changes it or takes it out. Every change is stored as it is made. */
@Configurable(preConstruction = true)
public class LoreField extends Div {

    @Autowired
    private Localization loc;
    @Autowired
    private PersonaLoreService personaLoreService;

    private final Div list = new Div();
    private final Span none = new Span(loc.getValue(S_L.HINT_NO_LORE));

    public LoreField(Joi joi) throws Exception {
        Span hint = new Span(loc.getValue(S_L.HELP_LORE_MADE_UP));
        hint.addClassName(CssStyles.HINT_TEXT);
        none.addClassName(CssStyles.HINT_TEXT);
        List<PersonaLore> facts = personaLoreService.findAllOf(joi);
        facts.forEach(fact -> list.add(row(fact)));
        none.setVisible(facts.isEmpty());
        add(new H4(loc.getValue(S_L.LABEL_LORE_MADE_UP)), hint, list, none);
        setWidthFull();
    }

    private Div row(PersonaLore fact) {
        TextArea text = new TextArea();
        text.setAriaLabel(loc.getValue(S_L.LABEL_LORE_MADE_UP));
        text.setMinRows(1);
        text.setMaxLength(PersonaLoreService.LONGEST);
        text.setValue(StringUtils.defaultString(fact.getText()));
        text.setErrorMessage(loc.getValue(S_L.ERROR_LORE_EMPTY));
        Button remove = new Button(Solid.TRASH.create());
        remove.setThemeName("error tertiary");
        remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
        remove.setAriaLabel(loc.getValue(L.LABEL_REMOVE));
        Div row = new Div(text, remove);
        row.addClassName(SpicyCssStyles.LORE_ROW);
        text.addValueChangeListener(e -> {
            if (!e.isFromClient()) {
                return;
            }
            boolean empty = StringUtils.isBlank(e.getValue());
            text.setInvalid(empty);
            try {
                if (!empty && personaLoreService.change(fact.getUuid(), e.getValue()) == null) {
                    // taken back with its chat meanwhile
                    drop(row);
                }
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        });
        remove.addClickListener(e -> {
            try {
                PersonaLore stored = personaLoreService.findForUser(fact.getUuid());
                if (stored != null) {
                    personaLoreService.delete(stored, false);
                }
                drop(row);
            } catch (Exception ex) {
                UIUtils.internalServerError(loc, ex);
            }
        });
        return row;
    }

    private void drop(Div row) {
        list.remove(row);
        none.setVisible(list.getComponentCount() == 0);
    }
}
