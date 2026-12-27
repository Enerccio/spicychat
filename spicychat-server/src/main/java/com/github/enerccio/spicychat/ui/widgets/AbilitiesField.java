package com.github.enerccio.spicychat.ui.widgets;

import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.spicychat.domain.model.Ability;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.service.AbilityService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.select.Select;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** What a persona, or those in a group, may do by themselves. Empty is the inherited choice, which is named with where it comes from. */
@Configurable(preConstruction = true)
public class AbilitiesField extends Div {

    @Autowired
    private Localization loc;
    @Autowired
    private AbilityService abilityService;

    private final Map<Ability, Select<Boolean>> choices = new EnumMap<>(Ability.class);

    /**
     * @param chosen   what is chosen here, null for no choice
     * @param from     the group the choice is inherited from
     * @param onChange what the user chose, null for the inherited one
     */
    public AbilitiesField(Function<Ability, Boolean> chosen, PersonaGroup from, BiConsumer<Ability, Boolean> onChange) throws Exception {
        Span hint = new Span(loc.getValue(S_L.HELP_ABILITIES));
        hint.addClassName(CssStyles.HINT_TEXT);
        Div list = new Div();
        list.addClassName(SpicyCssStyles.ABILITIES);
        for (Ability ability : Ability.values()) {
            AbilityService.Inherited inherited = abilityService.inherited(ability, from);
            String value = word(inherited.allowed());
            String empty = inherited.group() == null ? String.format(loc.getValue(S_L.LABEL_MEDIUM_DEFAULT), value)
                    : String.format(loc.getValue(S_L.LABEL_MEDIUM_INHERITED), value, inherited.group().getName());
            Select<Boolean> choice = new Select<>();
            choice.setLabel(loc.getValue(ability.label()));
            choice.setHelperText(loc.getValue(ability.help()));
            choice.setItems(true, false);
            choice.setItemLabelGenerator(allowed -> allowed == null ? empty : word(allowed));
            choice.setEmptySelectionAllowed(true);
            choice.setEmptySelectionCaption(empty);
            choice.setValue(chosen.apply(ability));
            choice.addValueChangeListener(e -> {
                if (e.isFromClient()) {
                    onChange.accept(ability, e.getValue());
                }
            });
            choices.put(ability, choice);
            list.add(choice);
        }
        add(new H4(loc.getValue(S_L.LABEL_ABILITIES)), hint, list);
        setWidthFull();
    }

    private String word(boolean allowed) {
        return loc.getValue(allowed ? S_L.LABEL_ALLOWED : S_L.LABEL_NOT_ALLOWED);
    }

    /** The choice of the ability, null for the inherited one. */
    public Boolean get(Ability ability) {
        return choices.get(ability).getValue();
    }

    /** The field of the ability, for tests. */
    public Select<Boolean> field(Ability ability) {
        return choices.get(ability);
    }
}
