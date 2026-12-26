package com.github.enerccio.spicychat.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.repository.PersonaDraftRepository;

public class JpaPersonaDraftRepository extends JpaExtendableRepository<PersonaDraft> implements PersonaDraftRepository {

    @Override
    protected Class<PersonaDraft> getEntityClass() {
        return PersonaDraft.class;
    }
}
