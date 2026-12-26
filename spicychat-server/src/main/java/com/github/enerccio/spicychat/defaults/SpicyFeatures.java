package com.github.enerccio.spicychat.defaults;

import com.github.enerccio.joi.domain.settings.FeaturesProvider;
import com.github.enerccio.joi.ui.tabs.CoreTab;

import java.util.Set;

/** What the application has of the core: no privacy mode, one model that does everything ({@code PLAN.md}, One model), and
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

    /** The personas have a page of their own, and their chats, memories and summaries are shown beside the chat with one profile. */
    @Override
    public Set<CoreTab> hiddenTabs() {
        return Set.of(CoreTab.WORKSPACE_JOIS, CoreTab.DIALOG_CHATS, CoreTab.DIALOG_MEMORIES, CoreTab.DIALOG_SUMMARIES);
    }
}
