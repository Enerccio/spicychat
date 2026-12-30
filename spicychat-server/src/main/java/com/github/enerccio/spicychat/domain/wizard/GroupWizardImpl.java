package com.github.enerccio.spicychat.domain.wizard;

import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.domain.model.NamedText;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.templates.WizardTemplateData;
import com.github.enerccio.spicychat.domain.world.GroupField;
import com.github.enerccio.spicychat.domain.world.World;
import com.github.enerccio.spicychat.loc.S_L;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

public class GroupWizardImpl extends WizardBase implements GroupWizard {

    private static final String NAME = "name";
    private static final List<Field> FIELDS = fieldList();

    @Autowired
    private PersonaGroupService personaGroupService;
    @Autowired
    private PersonaCardService personaCardService;

    private static List<Field> fieldList() {
        List<Field> fields = new ArrayList<>();
        fields.add(new Field(NAME, S_L.LABEL_WIZARD_NAME, "The name of the group, one to four words.", false, true));
        for (GroupField field : GroupField.values()) {
            fields.add(new Field(key(field), (S_L) field.label(), description(field), false, false));
        }
        return List.copyOf(fields);
    }

    static String key(GroupField field) {
        return field == GroupField.SETTING ? "world" : field.name().toLowerCase(Locale.ROOT);
    }

    private static String description(GroupField field) {
        return switch (field) {
            case LOCATION -> "Where it is: the place and what it is like to be there. A short paragraph.";
            case SETTING -> "What kind of world it is: its genre, how it works, who lives in it. One or two paragraphs.";
            case PERIOD -> "The time it plays in and how the people there count days, seasons or years. One or two sentences.";
            case TONE -> "How the stories there feel, in a few words or a sentence.";
            case RULES -> "What always or never happens there: laws, limits, customs. A line each.";
            case RELATIONSHIPS -> "How those who live there stand to each other: families, friends, rivals, who owes whom. A line each.";
            case LORE -> "What is known there: history, places, legends, secrets everyone whispers about. Several short paragraphs of concrete facts.";
        };
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    protected List<Field> fixed() {
        return FIELDS;
    }

    @Override
    protected boolean ownProperties() {
        return true;
    }

    @Override
    protected SpicyPromptField system() {
        return SpicyPromptField.WIZARD_GROUP_SYSTEM;
    }

    private PersonaGroup reworked(PersonaDraft draft) throws Exception {
        return personaGroupService.findForUser(draft.getReworkedGroupUuid());
    }

    /** The group it is in or goes into, null for the top. */
    private PersonaGroup parent(PersonaDraft draft) throws Exception {
        PersonaGroup reworked = reworked(draft);
        List<PersonaGroup> chain = personaGroupService.chain(reworked);
        return reworked == null ? personaGroupService.findForUser(draft.getGroupUuid()) : chain.size() < 2 ? null : chain.get(1);
    }

    @Override
    public boolean reworks(PersonaDraft draft) throws Exception {
        return reworked(draft) != null;
    }

    @Override
    protected PersonaGroup group(PersonaDraft draft) throws Exception {
        PersonaGroup reworked = reworked(draft);
        return reworked != null ? reworked : parent(draft);
    }

    @Override
    protected WizardTemplateData data(PersonaDraft draft) throws Exception {
        PersonaGroup reworked = reworked(draft);
        PersonaGroup parent = parent(draft);
        WizardTemplateData data = new WizardTemplateData();
        World world = personaGroupService.world(parent);
        data.setWorld(world.text());
        data.setLore(world.loreText());
        List<String> beside = new ArrayList<>();
        for (PersonaGroup group : personaGroupService.findChildren(parent)) {
            if ((reworked == null || !group.getUuid().equals(reworked.getUuid())) && beside.size() < MOST_NEIGHBOURS) {
                String about = StringUtils.normalizeSpace(StringUtils.defaultString(StringUtils.firstNonBlank(group.getLocation(), group.getSetting(), group.getLore())));
                beside.add("- " + group.getName() + (about.isEmpty() ? "" : ": " + StringUtils.abbreviate(about, SHORT)));
            }
        }
        data.setNeighbours(beside.isEmpty() ? null : String.join("\n", beside));
        if (reworked != null) {
            data.setOthers(PersonaWizardImpl.people(personaCardService, reworked, null));
        }
        return data;
    }

    @Override
    public void fill(PersonaDraft draft) throws Exception {
        PersonaGroup group = reworked(draft);
        if (group == null) {
            return;
        }
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(NAME, group.getName());
        for (GroupField field : GroupField.values()) {
            fields.put(key(field), StringUtils.trimToNull(field.of(group)));
        }
        for (NamedText own : group.getCustom()) {
            if (StringUtils.isNoneBlank(own.getName(), own.getText())) {
                fields.put(ownKey(fields, own.getName()), own.getText().strip());
            }
        }
        fields.values().removeIf(StringUtils::isBlank);
        draft.setFields(fields);
    }

    @Override
    @CommonTx
    public void finish(PersonaDraft draft) throws Exception {
        Map<String, String> fields = checked(draft);
        PersonaGroup group = reworked(draft);
        if (group == null) {
            group = personaGroupService.create(fields.get(NAME), personaGroupService.findForUser(draft.getGroupUuid()));
        }
        group.setName(fields.get(NAME));
        for (GroupField field : GroupField.values()) {
            field.set(group, fields.get(key(field)));
        }
        List<NamedText> own = new ArrayList<>();
        fields.forEach((key, text) -> {
            if (key.startsWith(OWN)) {
                own.add(new NamedText(key.substring(OWN.length()), text));
            }
        });
        group.setCustom(own);
        personaGroupService.save(group);
        delete(draft);
    }
}
