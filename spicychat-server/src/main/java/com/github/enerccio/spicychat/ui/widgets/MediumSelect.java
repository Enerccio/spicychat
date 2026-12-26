package com.github.enerccio.spicychat.ui.widgets;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.service.ChatMediumService.Medium;
import com.github.enerccio.spicychat.loc.S_L;
import com.vaadin.flow.component.select.Select;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** Chooses the medium of a persona, a group chat or a group. Empty is the inherited one, which is named with where it comes from. */
@Configurable(preConstruction = true)
public class MediumSelect extends Select<Medium> {

    @Autowired
    private Localization loc;
    @Autowired
    private ChatMediumService chatMediumService;

    /**
     * @param key  the chosen one, null for none
     * @param from the group it is inherited from when none is chosen, null for the top
     */
    public MediumSelect(String key, PersonaGroup from) throws Exception {
        ChatMediumService.Inherited inherited = chatMediumService.inherited(from);
        String empty = inherited.group() == null ? String.format(loc.getValue(S_L.LABEL_MEDIUM_DEFAULT), inherited.medium().name())
                : String.format(loc.getValue(S_L.LABEL_MEDIUM_INHERITED), inherited.medium().name(), inherited.group().getName());
        List<Medium> media = chatMediumService.findMedia();
        setLabel(loc.getValue(S_L.LABEL_MEDIUM));
        setHelperText(loc.getValue(S_L.HELP_MEDIUM));
        setItems(media);
        setItemLabelGenerator(medium -> medium == null ? empty : medium.name());
        setEmptySelectionAllowed(true);
        setEmptySelectionCaption(empty);
        setValue(media.stream().filter(medium -> medium.key().equals(key)).findFirst().orElse(null));
    }

    /** The key of the chosen one, null for the inherited one. */
    public String getKey() {
        return getValue() == null ? null : getValue().key();
    }
}
