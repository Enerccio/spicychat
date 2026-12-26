package com.github.enerccio.spicychat.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.spicychat.domain.model.PersonaTemplate;
import com.github.enerccio.spicychat.domain.repository.PersonaTemplateRepository;
import com.github.enerccio.spicychat.domain.service.PersonaTemplateService;
import org.apache.commons.lang3.StringUtils;

public class PersonaTemplateServiceImpl extends ExtendableServiceImpl<PersonaTemplate, PersonaTemplateRepository> implements PersonaTemplateService {

    @Override
    @CommonTx
    public PersonaTemplate save(PersonaTemplate template) throws Exception {
        String name = StringUtils.strip(template.getName());
        if (StringUtils.isEmpty(name)) {
            throw new IllegalArgumentException("A template needs a name");
        }
        template.setName(StringUtils.abbreviate(name, 255));
        return super.save(template);
    }
}
