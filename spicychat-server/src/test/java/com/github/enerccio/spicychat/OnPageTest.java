package com.github.enerccio.spicychat;

import com.github.enerccio.spicychat.ui.OnPage;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.server.Command;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;

class OnPageTest {

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void aChangeRunByAnotherThreadHasTheScopeItWasAskedIn() throws Exception {
        AtomicReference<Command> waiting = new AtomicReference<>();
        UI locked = new UI() {
            @Override
            public Future<Void> access(Command command) {
                waiting.set(command);
                return CompletableFuture.completedFuture(null);
            }
        };
        RequestAttributes asked = new ServletRequestAttributes(new MockHttpServletRequest());
        RequestContextHolder.setRequestAttributes(asked);
        AtomicReference<RequestAttributes> seen = new AtomicReference<>();
        OnPage.run(locked, () -> seen.set(RequestContextHolder.getRequestAttributes()));

        AtomicReference<RequestAttributes> left = new AtomicReference<>(asked);
        Thread other = new Thread(() -> {
            waiting.get().execute();
            left.set(RequestContextHolder.getRequestAttributes());
        });
        other.start();
        other.join();
        assertThat(seen.get()).isSameAs(asked);
        assertThat(left.get()).as("nothing stays on the thread").isNull();

        // a thread with a scope of its own keeps it
        RequestAttributes own = new ServletRequestAttributes(new MockHttpServletRequest());
        RequestContextHolder.setRequestAttributes(own);
        waiting.get().execute();
        assertThat(seen.get()).isSameAs(own);
    }
}
