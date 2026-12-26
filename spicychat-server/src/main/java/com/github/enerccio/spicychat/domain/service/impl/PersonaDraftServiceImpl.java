package com.github.enerccio.spicychat.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.repository.PersonaDraftRepository;
import com.github.enerccio.spicychat.domain.service.Ages;
import com.github.enerccio.spicychat.domain.service.PersonaDraftService;

public class PersonaDraftServiceImpl extends ExtendableServiceImpl<PersonaDraft, PersonaDraftRepository> implements PersonaDraftService {

    @Override
    @CommonTx
    public PersonaDraft save(PersonaDraft draft) throws Exception {
        Ages.check(draft.getAge());
        return super.save(draft);
    }
}
