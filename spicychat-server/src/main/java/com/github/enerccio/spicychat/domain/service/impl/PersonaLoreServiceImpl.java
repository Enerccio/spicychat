package com.github.enerccio.spicychat.domain.service.impl;

import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.llm.commons.utils.AppClock;
import com.github.enerccio.spicychat.domain.model.PersonaLore;
import com.github.enerccio.spicychat.domain.repository.PersonaLoreRepository;
import com.github.enerccio.spicychat.domain.service.PersonaLoreService;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;

public class PersonaLoreServiceImpl extends ExtendableServiceImpl<PersonaLore, PersonaLoreRepository> implements PersonaLoreService {

    @Override
    @CommonTxReadOnly
    public List<PersonaLore> findAllOf(Joi joi) throws Exception {
        return getRepository().findAllOf(joi);
    }

    @Override
    @CommonTx
    public void madeUp(ChatMessage message, List<String> facts) throws Exception {
        for (String fact : facts) {
            PersonaLore lore = new PersonaLore();
            lore.setJoi(message.getJoi());
            lore.setMessage(message);
            lore.setSince(AppClock.now());
            lore.setText(fact);
            save(lore);
        }
    }

    @Override
    @CommonTx
    public PersonaLore change(String uuid, String text) throws Exception {
        String fact = StringUtils.normalizeSpace(text);
        if (StringUtils.isEmpty(fact)) {
            throw new IllegalArgumentException("A fact needs words");
        }
        PersonaLore stored = findForUser(uuid);
        if (stored == null) {
            return null;
        }
        stored.setText(StringUtils.abbreviate(fact, LONGEST));
        stored.setMessage(null);
        stored.setSince(AppClock.now());
        return save(stored);
    }

    @Override
    @CommonTx
    public void takeBack(Joi joi, List<ChatMessage> gone) throws Exception {
        Set<Long> ids = gone.stream().map(ChatMessage::getId).collect(Collectors.toSet());
        for (PersonaLore lore : getRepository().findAllOf(joi)) {
            if (lore.getMessage() != null && ids.contains(lore.getMessage().getId())) {
                delete(lore, false);
            }
        }
    }
}
