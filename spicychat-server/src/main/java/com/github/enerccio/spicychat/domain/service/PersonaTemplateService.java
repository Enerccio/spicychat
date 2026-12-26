package com.github.enerccio.spicychat.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.spicychat.domain.model.PersonaTemplate;
import com.github.enerccio.spicychat.domain.repository.PersonaTemplateRepository;

/** The templates of the persona wizard that the user wrote. */
public interface PersonaTemplateService extends ExtendableService<PersonaTemplate, PersonaTemplateRepository> {
}
