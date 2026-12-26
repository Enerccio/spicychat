package com.github.enerccio.spicychat.domain.repository;

import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import java.util.List;

public interface PersonaCardRepository extends ExtendableRepository<PersonaCard> {

    List<PersonaCard> findAllOf(User user) throws Exception;

    PersonaCard findOf(Joi joi) throws Exception;
}
