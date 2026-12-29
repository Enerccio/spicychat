package com.github.enerccio.spicychat.ui.dialogs;

import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.ui.dialogs.joi.JoiDialogPart;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.loc.LocalizationKey;
import com.github.enerccio.llm.commons.ui.widgets.ResizableTextArea;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.ChatAction;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaRequest;
import com.github.enerccio.spicychat.domain.service.Ages;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PictureService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.widgets.AbilitiesField;
import com.github.enerccio.spicychat.ui.widgets.ActionsField;
import com.github.enerccio.spicychat.ui.widgets.LoreField;
import com.github.enerccio.spicychat.ui.widgets.MediumSelect;
import com.github.enerccio.spicychat.ui.widgets.PictureField;
import com.github.enerccio.spicychat.ui.widgets.RequestsField;
import com.github.enerccio.spicychat.ui.widgets.ScheduleField;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextArea;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** The first tab of a persona's dialog: who she is ({@link PersonaCard}). Every change is stored as it is made. */
@Configurable
public class PersonaCardPart implements JoiDialogPart {

    private static final String TEXT_HEIGHT = "10em";

    @Autowired
    private Localization loc;
    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private PictureService pictureService;

    private PersonaCard card;
    private VerticalLayout layout;
    private final Map<S_L, TextArea> areas = new LinkedHashMap<>();
    private IntegerField ageField;
    private ActionsField actions;
    private RequestsField requests;
    private ScheduleField schedule;

    @Override
    public LocalizationKey caption() {
        return S_L.LABEL_CARD;
    }

    @Override
    public Component create() {
        layout = new VerticalLayout();
        layout.setWidthFull();
        // the dialog does not scroll: each part does
        Scroller scroller = new Scroller(layout, Scroller.ScrollDirection.VERTICAL);
        scroller.setSizeFull();
        return scroller;
    }

    @Override
    public void load(Joi joi) throws Exception {
        card = personaCardService.of(joi);
        layout.removeAll();
        areas.clear();
        Span hint = new Span(loc.getValue(S_L.HELP_CARD));
        hint.addClassName(CssStyles.HINT_TEXT);
        PictureField picture = new PictureField(card.getPicture(), personaCardService.name(card), joi, uuid -> {
            String before = card.getPicture();
            if (store(stored -> stored.setPicture(uuid))) {
                try {
                    pictureService.link(card, before, uuid);
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            }
        });
        ageField = new IntegerField(loc.getValue(S_L.LABEL_AGE));
        ageField.setMin(Ages.LEAST);
        ageField.setValue(card.getAge());
        ageField.setHelperText(loc.getValue(S_L.HELP_AGE));
        ageField.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                setAge(e.getValue());
            }
        });
        Select<Integer> talk = new Select<>();
        talk.setLabel(loc.getValue(S_L.LABEL_TALKATIVENESS));
        talk.setItems(1, 2, 3, 4, 5);
        talk.setItemLabelGenerator(level -> loc.getValue(switch (level == null ? 3 : level) {
            case 1 -> S_L.LABEL_TALK_1;
            case 2 -> S_L.LABEL_TALK_2;
            case 4 -> S_L.LABEL_TALK_4;
            case 5 -> S_L.LABEL_TALK_5;
            default -> S_L.LABEL_TALK_3;
        }));
        talk.setValue(card.getTalkativeness() == null ? 3 : card.getTalkativeness());
        talk.setHelperText(loc.getValue(S_L.HELP_TALKATIVENESS));
        talk.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                store(stored -> stored.setTalkativeness(e.getValue()));
            }
        });
        MediumSelect medium = new MediumSelect(card.getMedium(), card.getGroup());
        medium.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                store(stored -> stored.setMedium(medium.getKey()));
            }
        });
        HorizontalLayout numbers = new HorizontalLayout(ageField, talk, medium);
        numbers.setPadding(false);
        numbers.setWrap(true);
        layout.add(hint, picture, numbers);
        area(S_L.LABEL_ABOUT, S_L.HELP_ABOUT, card.getAbout(), PersonaCard::setAbout);
        area(S_L.LABEL_BACKSTORY, null, card.getBackstory(), PersonaCard::setBackstory);
        area(S_L.LABEL_LOOKS, S_L.HELP_LOOKS, card.getLooks(), PersonaCard::setLooks);
        area(S_L.LABEL_EXAMPLES, S_L.HELP_EXAMPLES, card.getExamples(), PersonaCard::setExamples);
        area(S_L.LABEL_FIRST_MESSAGE, S_L.HELP_FIRST_MESSAGE, card.getFirstMessage(), PersonaCard::setFirstMessage);
        schedule = new ScheduleField(card, (on, entries) -> store(stored -> {
            stored.setScheduled(on);
            stored.setSchedule(entries);
            stored.setScheduleZone(stored.getTimeZone());
        }), zone -> store(stored -> stored.setTimeZone(zone)));
        layout.add(schedule);
        layout.add(new LoreField(joi));
        layout.add(new AbilitiesField(card::ability, card.getGroup(), (ability, allowed) -> store(stored -> stored.setAbility(ability, allowed))));
        actions = new ActionsField(card.getActions(), card.getGroup(), () -> {
            List<ChatAction> usable = actions.usable();
            store(stored -> stored.setActions(usable));
            requests.actionsChanged();
        });
        requests = new RequestsField(card.getRequests(), card.getGroup(), () -> actions.usable(), () -> {
            List<PersonaRequest> usable = requests.usable();
            store(stored -> stored.setRequests(usable));
        });
        layout.add(actions, requests);
    }

    private void area(S_L label, S_L help, String value, BiConsumer<PersonaCard, String> set) {
        TextArea area = new TextArea(loc.getValue(label));
        area.setWidthFull();
        area.setValue(StringUtils.defaultString(value));
        if (help != null) {
            area.setHelperText(loc.getValue(help));
        }
        ResizableTextArea.install(loc, area, TEXT_HEIGHT);
        area.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                store(stored -> set.accept(stored, StringUtils.trimToNull(e.getValue())));
            }
        });
        areas.put(label, area);
        layout.add(area);
    }

    private void setAge(Integer age) {
        try {
            Ages.check(age);
        } catch (IllegalArgumentException e) {
            ageField.setErrorMessage(loc.getValue(S_L.ERROR_AGE));
            ageField.setInvalid(true);
            return;
        }
        ageField.setInvalid(false);
        store(stored -> stored.setAge(age));
    }

    /** Applies the change to the card as it is stored now. */
    private boolean store(Consumer<PersonaCard> change) {
        try {
            PersonaCard stored = personaCardService.of(card.getJoi());
            change.accept(stored);
            card = personaCardService.save(stored);
            return true;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return false;
        }
    }

    /** Sets the age as the field does, for tests. */
    public void ageForTest(Integer age) {
        ageField.setValue(age);
        setAge(age);
    }

    public ScheduleField getSchedule() {
        return schedule;
    }

    public RequestsField getRequests() {
        return requests;
    }

    public ActionsField getActions() {
        return actions;
    }

    /** For tests. */
    public IntegerField getAgeField() {
        return ageField;
    }
}
