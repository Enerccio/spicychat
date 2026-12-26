package com.github.enerccio.spicychat.defaults;

import com.github.enerccio.joi.domain.persona.PromptField;
import com.github.enerccio.joi.domain.persona.PromptFieldContributor;

import java.util.List;

/** Shows the application's templates among the core's. */
public class SpicyPromptFields implements PromptFieldContributor {

    @Override
    public List<PromptField> promptFields() {
        return List.of(SpicyPromptField.values());
    }
}
