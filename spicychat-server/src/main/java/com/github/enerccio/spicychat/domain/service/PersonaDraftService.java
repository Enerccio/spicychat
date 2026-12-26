package com.github.enerccio.spicychat.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.repository.PersonaDraftRepository;

/** The unfinished personas and groups of the wizards. */
public interface PersonaDraftService extends ExtendableService<PersonaDraft, PersonaDraftRepository> {
}
