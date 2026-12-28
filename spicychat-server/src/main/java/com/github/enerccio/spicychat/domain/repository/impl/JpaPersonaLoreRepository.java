package com.github.enerccio.spicychat.domain.repository.impl;

import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.spicychat.domain.model.PersonaLore;
import com.github.enerccio.spicychat.domain.repository.PersonaLoreRepository;
import java.util.List;

public class JpaPersonaLoreRepository extends JpaExtendableRepository<PersonaLore> implements PersonaLoreRepository {

    @Override
    protected Class<PersonaLore> getEntityClass() {
        return PersonaLore.class;
    }

    @Override
    public List<PersonaLore> findAllOf(Joi joi) throws Exception {
        return entityManager.createQuery("SELECT l FROM PersonaLore l WHERE l.deleted = false AND l.joi = :joi ORDER BY l.id ASC", PersonaLore.class)
                .setParameter("joi", joi).getResultList();
    }
}
