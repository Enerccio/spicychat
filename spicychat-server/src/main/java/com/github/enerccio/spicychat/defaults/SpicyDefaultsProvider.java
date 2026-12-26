package com.github.enerccio.spicychat.defaults;

import com.github.enerccio.joi.defaults.DefaultsProvider;
import com.github.enerccio.joi.defaults.JoiDefaults;
import com.github.enerccio.llm.commons.loc.Language;

/** The application's defaults, in English for every prompt language. */
public class SpicyDefaultsProvider implements DefaultsProvider {

    private static final JoiDefaults ENGLISH = new SpicyDefaults();

    @Override
    public JoiDefaults forLanguage(Language language) {
        return ENGLISH;
    }
}
