package com.github.enerccio.spicychat.domain.wizard;

import com.github.enerccio.joi.domain.bodies.Appearance;
import com.github.enerccio.joi.domain.model.impl.Body;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.model.impl.Model;
import com.github.enerccio.joi.domain.service.BodyService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.ModelService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.spicychat.defaults.SpicyDefaults;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.chat.Schedules;
import com.github.enerccio.spicychat.domain.model.ScheduleEntry;
import com.github.enerccio.spicychat.domain.schedule.Timetable;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.model.PersonaLore;
import com.github.enerccio.spicychat.domain.model.PersonaTemplate;
import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PersonaLoreService;
import com.github.enerccio.spicychat.domain.service.PersonaTemplateService;
import com.github.enerccio.spicychat.domain.templates.WizardTemplateData;
import com.github.enerccio.spicychat.domain.world.World;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

public class PersonaWizardImpl extends WizardBase implements PersonaWizard {

    /** How much of one field of another persona the model reads. */
    private static final int LONGEST_READ = 2000;

    private static final List<Field> FIELDS = Arrays.stream(WizardField.values())
            .map(field -> new Field(field.key(), field.label(), field.description(), field.number(), field.number() || field == WizardField.NAME)).toList();

    @Autowired
    private JoiService joiService;
    @Autowired
    private PersonaTemplateService personaTemplateService;
    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private PersonaGroupService personaGroupService;
    @Autowired
    private ModelService modelService;
    @Autowired
    private BodyService bodyService;
    @Autowired
    private ChatMediumService chatMediumService;
    @Autowired
    private PersonaLoreService personaLoreService;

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
        return false;
    }

    @Override
    protected SpicyPromptField system() {
        return SpicyPromptField.WIZARD_SYSTEM;
    }

    @Override
    public List<Template> templates() throws Exception {
        List<Template> templates = new ArrayList<>();
        for (SpicyDefaults.WizardTemplate builtIn : ((SpicyDefaults) personaService.defaults()).wizardTemplates()) {
            templates.add(new Template(builtIn.key(), builtIn.name(), builtIn.text(), true));
        }
        personaTemplateService.findAllForUser().stream().sorted(Comparator.comparing(PersonaTemplate::getName, String.CASE_INSENSITIVE_ORDER))
                .forEach(own -> templates.add(new Template(own.getUuid(), own.getName(), StringUtils.defaultString(own.getText()), false)));
        return templates;
    }

    @Override
    public String check(String key, String value) {
        return WizardField.byKey(key).map(field -> field.check(value)).orElse(null);
    }

    private PersonaCard reworked(PersonaDraft draft) throws Exception {
        return personaCardService.findForUser(draft.getPersonaUuid());
    }

    @Override
    public boolean reworks(PersonaDraft draft) throws Exception {
        return reworked(draft) != null;
    }

    @Override
    protected Joi model(PersonaDraft draft) throws Exception {
        PersonaCard card = reworked(draft);
        return card == null ? new Joi() : card.getJoi();
    }

    @Override
    protected PersonaGroup group(PersonaDraft draft) throws Exception {
        return personaGroupService.findForUser(draft.getGroupUuid());
    }

    @Override
    protected WizardTemplateData data(PersonaDraft draft) throws Exception {
        WizardTemplateData data = new WizardTemplateData();
        List<Template> templates = templates();
        data.setKind(templates.stream().filter(template -> template.key().equals(draft.getTemplate())).findFirst().orElse(templates.getFirst()).text());
        PersonaGroup group = group(draft);
        World world = personaGroupService.world(group);
        data.setWorld(world.text());
        data.setLore(world.loreText());
        // one who is reworked may have a medium of her own
        PersonaCard reworked = reworked(draft);
        data.setMedium(StringUtils.trimToNull(chatMediumService.effective(reworked == null ? null : reworked.getMedium(), group).text()));
        Body body = reworked == null ? null : bodyService.active(reworked.getJoi());
        Model chosen = reworked == null ? chosen(draft) : null;
        data.setBody(StringUtils.trimToNull(body != null ? bodyService.appearance(body) : chosen != null ? Appearance.of(chosen) : null));
        data.setOthers(people(personaCardService, group, draft.getPersonaUuid()));
        return data;
    }

    /** The 3D model a new persona gets, null for none or one that is gone. */
    private Model chosen(PersonaDraft draft) throws Exception {
        Model model = draft.getModelUuid() == null ? null : modelService.findForUser(draft.getModelUuid());
        return model == null || model.isDeleted() || !model.renderable() ? null : model;
    }

    @Override
    public List<Model> bodies() throws Exception {
        return modelService.findAllByName().stream().filter(Model::renderable).toList();
    }

    @Override
    protected boolean readsPeople() {
        return true;
    }

    @Override
    protected Map<String, String> people(PersonaDraft draft) throws Exception {
        Map<String, String> people = new LinkedHashMap<>();
        for (PersonaCard card : personaCardService.findIn(personaGroupService.findForUser(draft.getGroupUuid()))) {
            if (!card.getUuid().equals(draft.getPersonaUuid())) {
                // two may have the same name
                people.merge(personaCardService.name(card), whole(card), (one, other) -> one + "\n\n" + other);
            }
        }
        return people;
    }

    /** All there is to know about a persona to fit another one to them. */
    private String whole(PersonaCard card) throws Exception {
        String name = personaCardService.name(card);
        List<String> parts = new ArrayList<>();
        parts.add(NAME_LINE + name + (card.getAge() == null ? "" : "\nAge: " + card.getAge()));
        part(parts, "About", card.getAbout(), name);
        part(parts, "Past", card.getBackstory(), name);
        part(parts, "Looks", card.getLooks(), name);
        part(parts, "Schedule", card.isScheduled() ? Timetable.text(Schedules.written(card)) : null, name);
        part(parts, "Lines as " + name + " would say them", card.getExamples(), name);
        List<PersonaLore> settled = personaLoreService.findAllOf(card.getJoi());
        part(parts, "Settled since, in the words of " + name, settled.isEmpty() ? null : String.join("\n", settled.stream().map(fact -> "- " + fact.getText()).toList()), name);
        return String.join("\n\n", parts);
    }

    private static void part(List<String> parts, String label, String text, String name) {
        if (StringUtils.isNotBlank(text)) {
            parts.add(label + ":\n" + StringUtils.abbreviate(text.strip().replace("{{char}}", name), LONGEST_READ));
        }
    }

    /** The personas in the group, a line each with who they are and how they look, without the one with the uuid; null for nobody. */
    static String people(PersonaCardService cards, PersonaGroup group, String but) throws Exception {
        List<String> people = new ArrayList<>();
        for (PersonaCard card : cards.findIn(group)) {
            if (card.getUuid().equals(but)) {
                continue;
            }
            String name = cards.name(card);
            // of a crowd the later ones are only named, so that no name is taken twice
            boolean told = people.size() < MOST_NEIGHBOURS;
            people.add("- " + name + (!told || card.getAge() == null ? "" : ", " + card.getAge())
                    + (told ? brief(": ", card.getAbout(), name) + brief(" Looks: ", card.getLooks(), name) : ""));
        }
        return people.isEmpty() ? null : String.join("\n", people);
    }

    private static String brief(String before, String text, String name) {
        return StringUtils.isBlank(text) ? "" : before + StringUtils.abbreviate(StringUtils.normalizeSpace(text.replace("{{char}}", name)), SHORT);
    }

    @Override
    public void fill(PersonaDraft draft) throws Exception {
        PersonaCard card = reworked(draft);
        if (card == null) {
            return;
        }
        draft.setGroupUuid(card.getGroup() == null || card.getGroup().isDeleted() ? null : card.getGroup().getUuid());
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(WizardField.NAME.key(), personaCardService.name(card));
        fields.put(WizardField.AGE.key(), card.getAge() == null ? null : card.getAge().toString());
        fields.put(WizardField.ABOUT.key(), card.getAbout());
        fields.put(WizardField.BACKSTORY.key(), card.getBackstory());
        fields.put(WizardField.LOOKS.key(), card.getLooks());
        fields.put(WizardField.EXAMPLES.key(), card.getExamples());
        fields.put(WizardField.FIRST_MESSAGE.key(), card.getFirstMessage());
        fields.put(WizardField.TALKATIVENESS.key(), card.getTalkativeness() == null ? null : card.getTalkativeness().toString());
        fields.put(WizardField.SCHEDULE.key(), Timetable.text(Schedules.written(card)));
        fields.values().removeIf(StringUtils::isBlank);
        draft.setFields(fields);
    }

    @Override
    @CommonTx
    public void finish(PersonaDraft draft) throws Exception {
        Map<String, String> fields = checked(draft);
        String name = fields.get(WizardField.NAME.key());
        PersonaCard card = reworked(draft);
        if (card == null) {
            card = personaCardService.create(name, personaGroupService.findForUser(draft.getGroupUuid()));
            Model model = chosen(draft);
            if (model != null) {
                // her first body is the one she is in
                Body body = bodyService.create(card.getJoi(), model.getName());
                body.setModel(model);
                bodyService.changed(bodyService.save(body));
            }
        } else if (!name.equals(personaCardService.name(card))) {
            joiService.update(card.getJoi(), joi -> joi.setAssistantName(name));
        }
        card.setAge(number(fields.get(WizardField.AGE.key())));
        card.setAbout(fields.get(WizardField.ABOUT.key()));
        card.setBackstory(fields.get(WizardField.BACKSTORY.key()));
        card.setLooks(fields.get(WizardField.LOOKS.key()));
        card.setExamples(fields.get(WizardField.EXAMPLES.key()));
        card.setFirstMessage(fields.get(WizardField.FIRST_MESSAGE.key()));
        card.setTalkativeness(number(fields.get(WizardField.TALKATIVENESS.key())));
        List<ScheduleEntry> schedule = Timetable.parse(fields.get(WizardField.SCHEDULE.key()));
        if (!Objects.equals(Timetable.text(schedule), Timetable.text(Schedules.written(card)))) {
            // one that was written is lived by; one that stays as it was may be switched off
            card.setSchedule(Timetable.withMoodsOf(schedule, Schedules.written(card)));
            card.setScheduleZone(card.getTimeZone());
            card.setScheduled(!schedule.isEmpty());
        }
        personaCardService.save(card);
        delete(draft);
    }

    private static Integer number(String text) {
        return text == null ? null : Integer.valueOf(text);
    }
}
