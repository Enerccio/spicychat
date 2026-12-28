package com.github.enerccio.spicychat.domain.service;

import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.spicychat.domain.model.PersonaLore;
import com.github.enerccio.spicychat.domain.repository.PersonaLoreRepository;
import java.util.List;

/** What the personas made up about themselves and wrote down. */
public interface PersonaLoreService extends ExtendableService<PersonaLore, PersonaLoreRepository> {

    /** The longest fact, in characters. */
    int LONGEST = 400;
    /** How many facts a persona keeps: all of them stand in her prompt. */
    int MOST = 100;

    /** All of the persona, the oldest first. */
    List<PersonaLore> findAllOf(Joi joi) throws Exception;

    /** Keeps what she made up in the turn of the message. */
    void madeUp(ChatMessage message, List<String> facts) throws Exception;

    /**
     * The user says how it is: it is theirs from now on, so it stays when the chat it came from is taken back.
     *
     * @return null when it is not there any more
     */
    PersonaLore change(String uuid, String text) throws Exception;

    /** Forgets what was made up in messages that are taken back. */
    void takeBack(Joi joi, List<ChatMessage> gone) throws Exception;
}
