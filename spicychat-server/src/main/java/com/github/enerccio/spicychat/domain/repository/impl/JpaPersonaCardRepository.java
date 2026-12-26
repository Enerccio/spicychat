package com.github.enerccio.spicychat.domain.repository.impl;

import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.repository.PersonaCardRepository;
import java.util.List;

public class JpaPersonaCardRepository extends JpaExtendableRepository<PersonaCard> implements PersonaCardRepository {

    @Override
    protected Class<PersonaCard> getEntityClass() {
        return PersonaCard.class;
    }

    @Override
    public List<PersonaCard> findAllOf(User user) throws Exception {
        return entityManager.createQuery("SELECT c FROM PersonaCard c WHERE c.deleted = false AND c.joi.deleted = false AND c.owner.id = :user ORDER BY c.sortOrder ASC, c.id ASC", PersonaCard.class)
                .setParameter("user", user.getId()).getResultList();
    }

    @Override
    public PersonaCard findOf(Joi joi) throws Exception {
        return entityManager.createQuery("SELECT c FROM PersonaCard c WHERE c.deleted = false AND c.joi = :joi", PersonaCard.class)
                .setParameter("joi", joi).setMaxResults(1).getResultList().stream().findFirst().orElse(null);
    }
}
