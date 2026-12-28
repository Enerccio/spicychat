package com.github.enerccio.spicychat.ui;

import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * Changes a page from another thread. While the page is locked its changes wait, and whichever thread unlocks it runs them all, also one that
 * works for no user. So a change takes the request scope of the thread that asked for it along.
 */
public final class OnPage {

    private OnPage() {
    }

    /** Does nothing when the page is gone. */
    public static void run(UI ui, Runnable what) {
        RequestAttributes scope = RequestContextHolder.getRequestAttributes();
        try {
            ui.access(() -> {
                try (InRequestScope _ = new InRequestScope(RequestContextHolder.getRequestAttributes() == null ? scope : null)) {
                    what.run();
                }
            });
        } catch (UIDetachedException e) {
            // the page is gone
        }
    }
}
