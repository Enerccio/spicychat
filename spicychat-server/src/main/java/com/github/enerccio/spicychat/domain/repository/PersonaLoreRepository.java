package com.github.enerccio.spicychat.domain.repository;

import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.spicychat.domain.model.PersonaLore;
import java.util.List;

public interface PersonaLoreRepository extends ExtendableRepository<PersonaLore> {

    /** All of the persona, the oldest first. */
    List<PersonaLore> findAllOf(Joi joi) throws Exception;
}
