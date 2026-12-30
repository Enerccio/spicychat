package com.github.enerccio.spicychat.ui.dialogs;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.domain.persona.PromptField;
import com.github.enerccio.joi.domain.persona.PromptFields;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.joi.loc.J_L;
import com.github.enerccio.joi.ui.widgets.PromptAreas;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.domain.service.TemplateService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogFocus;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.ui.widgets.ResizableTextArea;
import com.github.enerccio.llm.commons.ui.widgets.TemplateHints;
import com.github.enerccio.llm.commons.ui.widgets.TextAreaPopoverComponent;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.Ability;
import com.github.enerccio.spicychat.domain.model.ChatAction;
import com.github.enerccio.spicychat.domain.model.NamedText;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.model.PersonaRequest;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PictureService;
import com.github.enerccio.spicychat.domain.world.GroupField;
import com.github.enerccio.spicychat.domain.world.GroupTemplates;
import com.github.enerccio.spicychat.domain.world.World;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.github.enerccio.spicychat.ui.widgets.AbilitiesField;
import com.github.enerccio.spicychat.ui.widgets.ActionsField;
import com.github.enerccio.spicychat.ui.widgets.MediumSelect;
import com.github.enerccio.spicychat.ui.widgets.PictureField;
import com.github.enerccio.spicychat.ui.widgets.RequestsField;
import com.vaadin.flow.component.Text;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.tabs.Tab;
import com.vaadin.flow.component.tabs.TabSheet;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * A group: its name, icon and properties, and the prompt templates of those in it. What is left empty shows what it inherits, and from which group.
 */
@Configurable
public class GroupDialog extends Dialog {

    private static final String TEXT_HEIGHT = "8em";

    @Autowired
    private Localization loc;
    @Autowired
    private PersonaGroupService personaGroupService;
    @Autowired
    private PictureService pictureService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private TemplateService templateService;
    @Autowired
    private PromptFields promptFields;
    @Autowired
    private GroupTemplates groupTemplates;

    private final PersonaGroup group;
    private final Runnable onSave;
    private String picture;
    private TextField nameField;
    private final Map<GroupField, TextArea> areas = new EnumMap<>(GroupField.class);
    private final Div own = new Div();
    private final List<OwnRow> rows = new ArrayList<>();
    private final Div categories = new Div();
    private final List<OwnRow> categoryRows = new ArrayList<>();
    private final VerticalLayout templates = new VerticalLayout();
    private final Map<PromptField, TextAreaPopoverComponent> templateAreas = new LinkedHashMap<>();
    private TabSheet sheet;
    private Tab templatesTab;
    private Button saveButton;
    private MediumSelect medium;
    private ActionsField actions;
    private RequestsField requests;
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
        group.getCustom().forEach(property -> addRow(property, own, rows, S_L.LABEL_PROPERTY_TEXT));
        Button addButton = new Button(loc.getValue(S_L.LABEL_ADD_PROPERTY), Solid.PLUS.create(), e -> addRow(new NamedText(), own, rows, S_L.LABEL_PROPERTY_TEXT));
        Div filledIn = categories(inherited);
        actions = new ActionsField(group.getActions(), group.getParent(), () -> requests.actionsChanged());
        requests = new RequestsField(group.getRequests(), group.getParent(), () -> actions.usable(), () -> {
        });
        abilities = new AbilitiesField(group::ability, group.getParent(), (_, _) -> {
        });
        content.add(own, addButton, filledIn, abilities, actions, requests);
        TabSheet tabs = new TabSheet();
        tabs.setSizeFull();
        tabs.add(loc.getValue(S_L.LABEL_GROUP), content);
        templatesTab = tabs.add(loc.getValue(J_L.LABEL_TEMPLATES), templates);
        templates.setPadding(false);
        tabs.addSelectedChangeListener(e -> {
            if (e.getSelectedTab() == templatesTab) {
                showTemplates();
            }
        });
        sheet = tabs;
        add(tabs);

        Button cancelButton = new Button(loc.getValue(L.LABEL_CANCEL), e -> close());
        saveButton = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        saveButton.setThemeName("primary");
        getFooter().add(cancelButton, saveButton);
        DialogFocus.onOpen(this, nameField);
        DialogShortcuts.submitWith(saveButton, nameField);
    }

    /** The templates, made when their tab is opened first: there are many. */
    private void showTemplates() {
        if (!templateAreas.isEmpty()) {
            return;
        }
        try {
            Span hint = new Span(loc.getValue(S_L.HELP_GROUP_TEMPLATES));
            hint.addClassName(CssStyles.HINT_TEXT);
            templates.add(hint);
            List<PersonaGroup> above = personaGroupService.chain(group.getParent());
            for (PromptField field : groupTemplates.fields()) {
                GroupTemplates.Found found = GroupTemplates.nearest(above, field);
                TextAreaPopoverComponent area = PromptAreas.create(loc, loc.getValue(field.label()), PromptAreas.TEMPLATE_HEIGHT, promptFields.dataClass(field),
                        found == null ? personaService.resolve(field) : found.text());
                area.setValue(StringUtils.defaultString(group.template(field)));
                if (found != null) {
                    area.setHelperText(String.format(loc.getValue(S_L.MSG_INHERITED_FROM), found.group().getName()));
                }
                templateAreas.put(field, area);
                templates.add(area);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Whether every template can be used; the first that can't is shown. */
    private boolean templatesValid() throws Exception {
        for (Map.Entry<PromptField, TextAreaPopoverComponent> entry : templateAreas.entrySet()) {
            TextAreaPopoverComponent area = entry.getValue();
            area.setInvalid(false);
            if (StringUtils.isBlank(area.getValue())) {
                TemplateHints.showWarnings(loc, area, null);
                continue;
            }
            TemplateService.ValidationResult result = templateService.isValidTemplate(area.getValue(), entry.getKey().templateName(), promptFields.dataClass(entry.getKey()));
            if (!result.isValid()) {
                area.setErrorMessage(loc.getValue(J_L.MSG_TEMPLATE_INVALID).formatted(result.errorMessage()));
                area.setInvalid(true);
                sheet.setSelectedTab(templatesTab);
                area.scrollIntoView();
                Notification.error(loc.getValue(J_L.MSG_TEMPLATE_INVALID).formatted(result.errorMessage()));
                return false;
            }
            TemplateHints.showWarnings(loc, area, result);
        }
        return true;
    }

    /** What the personas in the group fill in themselves. */
    private Div categories(World inherited) {
        Span hint = new Span(loc.getValue(S_L.HELP_CATEGORIES));
        hint.addClassName(CssStyles.HINT_TEXT);
        Div box = new Div(new H4(loc.getValue(S_L.LABEL_CATEGORIES)), hint);
        box.setWidthFull();
        if (!inherited.categories().isEmpty()) {
            Div above = new Div();
            above.addClassName(SpicyCssStyles.INHERITED);
            inherited.categories().values().forEach(value -> above.add(new Div(new Text(value.name() + (value.text().isEmpty() ? "" : ": " + value.text()) + " ("
                    + String.format(loc.getValue(S_L.MSG_INHERITED_FROM), value.group().getName()) + ")"))));
            box.add(above);
        }
        categories.addClassName(SpicyCssStyles.OWN_PROPERTIES);
        group.getCategories().forEach(category -> addRow(category, categories, categoryRows, S_L.LABEL_CATEGORY_ABOUT));
        box.add(categories, new Button(loc.getValue(S_L.LABEL_ADD_CATEGORY), Solid.PLUS.create(),
                e -> addRow(new NamedText(), categories, categoryRows, S_L.LABEL_CATEGORY_ABOUT)));
        return box;
    }

    private void addRow(NamedText property, Div list, List<OwnRow> rows, S_L label) {
        TextField name = new TextField(loc.getValue(L.LABEL_NAME));
        name.setValue(StringUtils.defaultString(property.getName()));
        TextArea text = new TextArea(loc.getValue(label));
        text.setValue(StringUtils.defaultString(property.getText()));
        OwnRow row = new OwnRow(name, text);
        Div line = new Div(name, text);
        line.addClassName(SpicyCssStyles.OWN_PROPERTY);
        Button remove = new Button(Solid.TRASH.create(), e -> {
            rows.remove(row);
            list.remove(line);
        });
        remove.setThemeName("error tertiary");
        remove.setTooltipText(loc.getValue(L.LABEL_REMOVE));
        remove.setAriaLabel(loc.getValue(L.LABEL_REMOVE));
        line.add(remove);
        rows.add(row);
        list.add(line);
    }

    private void save() {
        if (StringUtils.isBlank(nameField.getValue())) {
            nameField.setErrorMessage(loc.getValue(S_L.ERROR_NAME_MISSING));
            nameField.setInvalid(true);
            sheet.setSelectedIndex(0);
            return;
        }
        List<ChatAction> does = actions.allOrNull();
        List<PersonaRequest> asks = requests.allOrNull();
        if (does == null || asks == null) {
            sheet.setSelectedIndex(0);
            return;
        }
        try {
            if (!templatesValid()) {
                return;
            }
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
            stored.setRequests(asks);
            for (Ability ability : Ability.values()) {
                stored.setAbility(ability, abilities.get(ability));
            }
            templateAreas.forEach((field, area) -> stored.setTemplate(field, area.getValue()));
            areas.forEach((field, area) -> field.set(stored, StringUtils.trimToNull(area.getValue())));
            stored.setCustom(rows.stream().filter(row -> StringUtils.isNoneBlank(row.name().getValue(), row.text().getValue()))
                    .map(row -> new NamedText(row.name().getValue().strip(), row.text().getValue().strip())).toList());
            stored.setCategories(categoryRows.stream().filter(row -> StringUtils.isNotBlank(row.name().getValue()))
                    .map(row -> new NamedText(row.name().getValue().strip(), StringUtils.strip(row.text().getValue()))).toList());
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

    /** The area of a template, for tests: opens the tab. */
    public TextAreaPopoverComponent template(PromptField field) {
        sheet.setSelectedTab(templatesTab);
        return templateAreas.get(field);
    }

    /** Adds a category, for tests. */
    public void addCategoryForTest(String name, String about) {
        addRow(new NamedText(name, about), categories, categoryRows, S_L.LABEL_CATEGORY_ABOUT);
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

    public RequestsField getRequests() {
        return requests;
    }

    public ActionsField getActions() {
        return actions;
    }

    public MediumSelect getMedium() {
        return medium;
    }
}
