package com.github.enerccio.spicychat.defaults;

import com.github.enerccio.joi.domain.settings.FeaturesProvider;

/** What the application has of the core: no privacy mode, and one model that does everything ({@code PLAN.md}, One model). */
public class SpicyFeatures implements FeaturesProvider {

    @Override
    public boolean privacy() {
        return false;
    }

    @Override
    public boolean singleModel() {
        return true;
    }
}
