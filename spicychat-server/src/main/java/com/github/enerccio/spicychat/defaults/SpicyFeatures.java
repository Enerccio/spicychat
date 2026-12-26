package com.github.enerccio.spicychat.defaults;

import com.github.enerccio.joi.domain.settings.FeaturesProvider;

/** What the application has of the core: no privacy mode,, one model that does everything ({@code PLAN.md}, One model), and
 * messages that stay in the prompt as they were sent. */
public class SpicyFeatures implements FeaturesProvider {

    @Override
    public boolean privacy() {
        return false;
    }

    @Override
    public boolean singleModel() {
        return true;
    }

    /** The model server reads much of a prompt again when a message in its middle changes ({@code PLAN.md}, The model server and its cache). */
    @Override
    public boolean keepsSentMessages() {
        return true;
    }
}
