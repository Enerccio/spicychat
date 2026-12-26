package com.github.enerccio.spicychat.domain.service;

import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.repository.PersonaCardRepository;
import java.util.Date;
import java.util.List;

/** The personas of the user: the {@link PersonaCard} of each {@link Joi}. */
public interface PersonaCardService extends ExtendableService<PersonaCard, PersonaCardRepository> {

    /** A new persona with the name in the group, null for the top; she counts the days of the group's world. */
    PersonaCard create(String name, PersonaGroup group) throws Exception;

    /** The card of the persona; one that has none yet (she was made through the core) gets it. */
    PersonaCard of(Joi joi) throws Exception;

    /** All personas of the user, in their order. */
    List<PersonaCard> findPersonas() throws Exception;

    /** The personas right in the group, null for the top. */
    List<PersonaCard> findIn(PersonaGroup group) throws Exception;

    /** Her name. */
    String name(PersonaCard card) throws Exception;

    /** When Day 1 of her story was. */
    Date storyStart(PersonaCard card);

    /**
     * Puts her into the group, null for the top.
     *
     * @param worldTime whether she takes the day of the new world (at the top: counts from when she was made), else she keeps counting as she did
     */
    PersonaCard move(PersonaCard card, PersonaGroup group, boolean worldTime) throws Exception;

    /** Swaps her with the persona before her (-1) or after her (1). */
    void shift(PersonaCard card, int by) throws Exception;

    /** Deletes the persona (soft): she goes to the trash with her chats, and comes back with them. */
    void deletePersona(PersonaCard card) throws Exception;
}
