package com.github.enerccio.spicychat.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.repository.PersonaGroupRepository;

public class JpaPersonaGroupRepository extends JpaExtendableRepository<PersonaGroup> implements PersonaGroupRepository {

    @Override
    protected Class<PersonaGroup> getEntityClass() {
        return PersonaGroup.class;
    }
}
