package com.github.enerccio.spicychat.domain.service.impl;

import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.spicychat.chat.Schedules;
import com.github.enerccio.spicychat.domain.schedule.Timetable;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.repository.PersonaCardRepository;
import com.github.enerccio.spicychat.domain.service.Ages;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

public class PersonaCardServiceImpl extends ExtendableServiceImpl<PersonaCard, PersonaCardRepository> implements PersonaCardService {

    @Autowired
    private JoiService joiService;
    @Autowired
    @Lazy
    private PersonaGroupService personaGroupService;

    @Override
    @CommonTx
    public PersonaCard save(PersonaCard card) throws Exception {
        Ages.check(card.getAge());
        Integer talk = card.getTalkativeness();
        if (talk != null && (talk < 1 || talk > 5)) {
            throw new IllegalArgumentException("How talkative she is goes from 1 to 5");
        }
        card.setSchedule(Timetable.checked(card.getSchedule()));
        if (card.getTimeZone() != null && Schedules.zone(card) == null) {
            throw new IllegalArgumentException("There is no time zone " + card.getTimeZone());
        }
        // the same moments in the time of the zone she has now; there they stay when the clocks of the server change
        card.setSchedule(Schedules.written(card));
        card.setScheduleZone(card.getTimeZone());
        if (card.getGroup() != null && personaGroupService.findForUser(card.getGroup().getUuid()) == null) {
            throw new IllegalArgumentException("The group does not exist");
        }
        return super.save(card);
    }

    @Override
    @CommonTx
    public PersonaCard create(String name, PersonaGroup group) throws Exception {
        PersonaCard card = new PersonaCard();
        card.setSortOrder(next(findIn(group)));
        card.setJoi(joiService.create(name));
        card.setGroup(group);
        card.setEpoch(personaGroupService.worldStart(group));
        return save(card);
    }

    private static int next(List<PersonaCard> cards) {
        return cards.isEmpty() ? 0 : cards.getLast().getSortOrder() + 1;
    }

    @Override
    @CommonTx
    public PersonaCard of(Joi joi) throws Exception {
        PersonaCard card = getRepository().findOf(joi);
        if (card != null) {
            return card;
        }
        card = new PersonaCard();
        card.setJoi(joi);
        card.setOwner(joi.getOwner());
        return save(card);
    }

    @Override
    @CommonTx
    public List<PersonaCard> findPersonas() throws Exception {
        List<PersonaCard> cards = new ArrayList<>(getRepository().findAllOf(currentUser));
        Set<Long> known = new HashSet<>();
        cards.forEach(card -> known.add(card.getJoi().getId()));
        for (Joi joi : joiService.findAllForUser()) {
            if (known.add(joi.getId())) {
                cards.add(of(joi));
            }
        }
        cards.sort(Comparator.comparingInt(PersonaCard::getSortOrder).thenComparing(PersonaCard::getId));
        return cards;
    }

    @Override
    @CommonTx
    public List<PersonaCard> findIn(PersonaGroup group) throws Exception {
        Long id = group == null ? null : group.getId();
        return findPersonas().stream().filter(card -> Objects.equals(groupId(card), id)).toList();
    }

    /** One whose group was deleted (and she was restored) is at the top. */
    private static Long groupId(PersonaCard card) {
        return card.getGroup() == null || card.getGroup().isDeleted() ? null : card.getGroup().getId();
    }

    @Override
    public String name(PersonaCard card) throws Exception {
        return joiService.name(card.getJoi());
    }

    @Override
    public Date storyStart(PersonaCard card) {
        return card.getEpoch() != null ? card.getEpoch() : card.getJoi().getCreation();
    }

    @Override
    @CommonTx
    public PersonaCard move(PersonaCard card, PersonaGroup group, boolean worldTime) throws Exception {
        PersonaCard stored = findForUser(card.getUuid());
        if (stored == null) {
            throw new IllegalArgumentException("The persona does not exist");
        }
        int order = next(findIn(group));
        stored.setGroup(group);
        stored.setSortOrder(order);
        if (worldTime) {
            stored.setEpoch(personaGroupService.worldStart(group));
        }
        return save(stored);
    }

    @Override
    @CommonTx
    public void shift(PersonaCard card, int by) throws Exception {
        PersonaCard stored = findForUser(card.getUuid());
        if (stored == null) {
            return;
        }
        PersonaGroup group = groupId(stored) == null ? null : stored.getGroup();
        List<PersonaCard> siblings = new ArrayList<>(findIn(group));
        List<Long> ids = siblings.stream().map(PersonaCard::getId).toList();
        int at = ids.indexOf(stored.getId());
        int to = at + by;
        if (at < 0 || to < 0 || to >= siblings.size()) {
            return;
        }
        siblings.add(to, siblings.remove(at));
        for (int i = 0; i < siblings.size(); i++) {
            if (siblings.get(i).getSortOrder() != i) {
                siblings.get(i).setSortOrder(i);
                super.save(siblings.get(i));
            }
        }
    }

    @Override
    @CommonTx
    public void deletePersona(PersonaCard card) throws Exception {
        PersonaCard stored = findForUser(card.getUuid());
        if (stored != null) {
            // only the core's part: the card is found through her, and comes back with her
            joiService.delete(joiService.find(stored.getJoi().getId()), false);
        }
    }
}
