package com.github.enerccio.spicychat.loc;

import com.github.enerccio.llm.commons.loc.Language;
import com.github.enerccio.llm.commons.loc.TextBundleBase;

/** The application's texts in English, the default language: every key of {@link S_L} has one here. */
public class SpicyLocalizationBundleEN extends TextBundleBase<S_L> {

    public SpicyLocalizationBundleEN() {
        super(S_L.class);
    }

    @Override
    public Language getLanguage() {
        return Language.EN;
    }

    @Override
    protected void loadMessages() {
        // --- LABEL ---
        setValue(S_L.LABEL_PERSONAS_NOW, "What the personas do now");
    }
}
