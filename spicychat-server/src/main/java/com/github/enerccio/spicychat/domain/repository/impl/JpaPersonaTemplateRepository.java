package com.github.enerccio.spicychat.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.spicychat.domain.model.PersonaTemplate;
import com.github.enerccio.spicychat.domain.repository.PersonaTemplateRepository;

public class JpaPersonaTemplateRepository extends JpaExtendableRepository<PersonaTemplate> implements PersonaTemplateRepository {

    @Override
    protected Class<PersonaTemplate> getEntityClass() {
        return PersonaTemplate.class;
    }
}
