package com.github.enerccio.spicychat.ui.dialogs;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogFocus;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.loc.S_L;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.checkbox.Checkbox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** Asks where a group or a persona goes, and whether the days of the story are counted as in the new world. */
@Configurable
public class MoveDialog extends Dialog {

    @Autowired
    private Localization loc;
    @Autowired
    private PersonaGroupService personaGroupService;

    /** A place to put it: a group, or the top (null). */
    private record Target(PersonaGroup group, String label) {
    }

    private final String name;
    private final PersonaGroup except;
    private final PersonaGroup current;
    private final boolean group;
    private boolean chat;
    private final BiConsumer<PersonaGroup, Boolean> onMove;

    /**
     * @param except  the group that is moved, which can't go into itself; null for a persona
     * @param current where it is now, null for the top
     * @param group   whether a group is moved
     * @param onMove  gets the new place, null for the top, and whether the new world's days count
     */
    public MoveDialog(String name, PersonaGroup except, PersonaGroup current, boolean group, BiConsumer<PersonaGroup, Boolean> onMove) {
        this.name = name;
        this.except = except;
        this.current = current;
        this.group = group;
        this.onMove = onMove;
    }

    /** A chat is moved: the days of the personas in it stay their own. */
    public MoveDialog ofChat() {
        chat = true;
        return this;
    }

    public void create() throws Exception {
        setHeaderTitle(String.format(loc.getValue(S_L.LABEL_MOVE_TITLE), name));
        setWidth("min(30em, 95vw)");
        List<Target> targets = new ArrayList<>();
        targets.add(new Target(null, loc.getValue(S_L.LABEL_TOP)));
        personaGroupService.paths(except).forEach((target, path) -> targets.add(new Target(target, path)));
        Long here = current == null ? null : current.getId();
        targets.removeIf(target -> Objects.equals(target.group() == null ? null : target.group().getId(), here));

        Select<Target> place = new Select<>();
        place.setLabel(loc.getValue(S_L.LABEL_MOVE_INTO));
        place.setItems(targets);
        place.setItemLabelGenerator(Target::label);
        place.setWidthFull();
        Checkbox worldTime = new Checkbox(loc.getValue(S_L.LABEL_TAKE_WORLD_TIME));
        worldTime.setHelperText(loc.getValue(group ? S_L.HELP_TAKE_WORLD_TIME_GROUP : S_L.HELP_TAKE_WORLD_TIME));
        worldTime.setVisible(!chat);
        VerticalLayout content = new VerticalLayout(place, worldTime);
        content.setPadding(false);
        add(content);
        Button moveButton = new Button(loc.getValue(L.LABEL_MOVE), e -> {
            close();
            onMove.accept(place.getValue().group(), worldTime.getValue());
        });
        moveButton.setThemeName("primary");
        moveButton.setEnabled(!targets.isEmpty());
        if (!targets.isEmpty()) {
            place.setValue(targets.getFirst());
        }
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), moveButton);
        DialogFocus.onOpen(this, place);
    }
}
