package com.github.enerccio.spicychat.ui.dialogs;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogFocus;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.ui.widgets.ResizableTextArea;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.Ability;
import com.github.enerccio.spicychat.domain.model.ChatAction;
import com.github.enerccio.spicychat.domain.model.NamedText;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PictureService;
import com.github.enerccio.spicychat.domain.world.GroupField;
import com.github.enerccio.spicychat.domain.world.World;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.github.enerccio.spicychat.ui.widgets.AbilitiesField;
import com.github.enerccio.spicychat.ui.widgets.ActionsField;
import com.github.enerccio.spicychat.ui.widgets.MediumSelect;
import com.github.enerccio.spicychat.ui.widgets.PictureField;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** A group: its name, icon and properties. A property that is left empty shows what it inherits, and from which group. */
@Configurable
public class GroupDialog extends Dialog {

    private static final String TEXT_HEIGHT = "8em";

    @Autowired
    private Localization loc;
    @Autowired
    private PersonaGroupService personaGroupService;
    @Autowired
    private PictureService pictureService;

    private final PersonaGroup group;
    private final Runnable onSave;
    private String picture;
    private TextField nameField;
    private final Map<GroupField, TextArea> areas = new EnumMap<>(GroupField.class);
    private final Div own = new Div();
    private final List<OwnRow> rows = new ArrayList<>();
    private Button saveButton;
    private MediumSelect medium;
    private ActionsField actions;
    private AbilitiesField abilities;

    /** The name and the text of a property the user made up. */
    private record OwnRow(TextField name, TextArea text) {
    }

    /** @param group one that is not stored yet is a new one in its parent */
    public GroupDialog(PersonaGroup group, Runnable onSave) {
        this.group = group;
        this.onSave = onSave;
        this.picture = group.getPicture();
    }

    public void create() throws Exception {
        setHeaderTitle(group.getId() == null ? loc.getValue(S_L.LABEL_NEW_GROUP) : group.getName());
        setWidth("min(52em, 95vw)");
        setCloseOnOutsideClick(false);

        nameField = new TextField(loc.getValue(L.LABEL_NAME));
        nameField.setWidthFull();
        nameField.setRequiredIndicatorVisible(true);
        nameField.setValue(StringUtils.defaultString(group.getName()));
        Span hint = new Span(loc.getValue(S_L.HELP_GROUP));
        hint.addClassName(CssStyles.HINT_TEXT);
        VerticalLayout content = new VerticalLayout(nameField, new PictureField(picture, group.getName(), null, uuid -> picture = uuid), hint);
        content.setPadding(false);

        medium = new MediumSelect(group.getMedium(), group.getParent());
        medium.setWidthFull();
        content.add(medium);
        World inherited = personaGroupService.world(group.getParent());
        for (GroupField field : GroupField.values()) {
            TextArea area = new TextArea(loc.getValue(field.label()));
            area.setWidthFull();
            area.setValue(StringUtils.defaultString(field.of(group)));
            if (field == GroupField.LORE) {
                area.setHelperText(loc.getValue(inherited.lore().isEmpty() ? S_L.HELP_GROUP_LORE : S_L.HELP_GROUP_LORE_ADDS));
            } else {
                World.Value above = inherited.fields().get(field);
                if (above != null) {
                    area.setPlaceholder(above.text());
                    area.setHelperText(String.format(loc.getValue(S_L.MSG_INHERITED_FROM), above.group().getName()));
                }
            }
            ResizableTextArea.install(loc, area, TEXT_HEIGHT);
            areas.put(field, area);
            content.add(area);
        }
        if (!inherited.custom().isEmpty()) {
            Div above = new Div();
            above.addClassName(SpicyCssStyles.INHERITED);
            inherited.custom().values().forEach(value -> above.add(new Div(new Text(value.name() + ": " + value.text() + " ("
                    + String.format(loc.getValue(S_L.MSG_INHERITED_FROM), value.group().getName()) + ")"))));
            content.add(above);
        }
        own.addClassName(SpicyCssStyles.OWN_PROPERTIES);
        group.getCustom().forEach(this::addOwn);
        Button addButton = new Button(loc.getValue(S_L.LABEL_ADD_PROPERTY), Solid.PLUS.create(), e -> addOwn(new NamedText()));
        actions = new ActionsField(group.getActions(), group.getParent(), () -> {
        });
        abilities = new AbilitiesField(group::ability, group.getParent(), (_, _) -> {
        });
        content.add(own, addButton, abilities, actions);
        add(content);

        Button cancelButton = new Button(loc.getValue(L.LABEL_CANCEL), e -> close());
        saveButton = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        saveButton.setThemeName("primary");
        getFooter().add(cancelButton, saveButton);
        DialogFocus.onOpen(this, nameField);
        DialogShortcuts.submitWith(saveButton, nameField);
    }

    private void addOwn(NamedText property) {
        TextField name = new TextField(loc.getValue(L.LABEL_NAME));
        name.setValue(StringUtils.defaultString(property.getName()));
        TextArea text = new TextArea(loc.getValue(S_L.LABEL_PROPERTY_TEXT));
        text.setValue(StringUtils.defaultString(property.getText()));
        OwnRow row = new OwnRow(name, text);
        Div line = new Div(name, text);
        line.addClassName(SpicyCssStyles.OWN_PROPERTY);
        Button remove = new Button(Solid.TRASH.create(), e -> {
            rows.remove(row);
            own.remove(line);
        });
        remove.setThemeName("error tertiary");
        remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
        remove.setAriaLabel(loc.getValue(L.LABEL_REMOVE));
        line.add(remove);
        rows.add(row);
        own.add(line);
    }

    private void save() {
        if (StringUtils.isBlank(nameField.getValue())) {
            nameField.setErrorMessage(loc.getValue(S_L.ERROR_NAME_MISSING));
            nameField.setInvalid(true);
            return;
        }
        List<ChatAction> does = actions.allOrNull();
        if (does == null) {
            return;
        }
        try {
            PersonaGroup stored = group.getId() == null ? personaGroupService.create(nameField.getValue(), group.getParent()) : personaGroupService.findForUser(group.getUuid());
            if (stored == null) {
                Notification.warning(loc.getValue(S_L.ERROR_GROUP_GONE));
                close();
                return;
            }
            String before = stored.getPicture();
            stored.setName(nameField.getValue());
            stored.setPicture(picture);
            stored.setMedium(medium.getKey());
            stored.setActions(does);
            for (Ability ability : Ability.values()) {
                stored.setAbility(ability, abilities.get(ability));
            }
            areas.forEach((field, area) -> field.set(stored, StringUtils.trimToNull(area.getValue())));
            stored.setCustom(rows.stream().filter(row -> StringUtils.isNoneBlank(row.name().getValue(), row.text().getValue()))
                    .map(row -> new NamedText(row.name().getValue().strip(), row.text().getValue().strip())).toList());
            pictureService.link(personaGroupService.save(stored), before, picture);
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        close();
        onSave.run();
    }

    /** The area of a property, for tests. */
    public TextArea area(GroupField field) {
        return areas.get(field);
    }

    /** For tests. */
    public TextField getNameField() {
        return nameField;
    }

    /** What Save does, for tests. */
    public void saveForTest() {
        save();
    }

    public AbilitiesField getAbilities() {
        return abilities;
    }

    public ActionsField getActions() {
        return actions;
    }

    public MediumSelect getMedium() {
        return medium;
    }
}
