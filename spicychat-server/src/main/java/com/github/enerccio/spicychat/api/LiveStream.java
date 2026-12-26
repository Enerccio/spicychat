package com.github.enerccio.spicychat.api;

import com.github.enerccio.joi.api.ApiSink;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.springframework.beans.factory.DisposableBean;

/** The streams of server-sent events a phone keeps open. What happens is put in line and written by the thread of the call, so that nobody waits for a slow phone. */
public class LiveStream implements DisposableBean {

    /** A line longer than this is a phone that does not read any more. */
    private static final int LONGEST = 20_000;
    private static final int KEEP_ALIVE_SECONDS = 15;

    /** What an event says, made by the thread of the call: it has the request scope of the user. */
    public interface Content {
        /** Null for nothing to say. */
        Record make() throws Exception;
    }

    private record Event(String name, Content content) {
    }

    /** Where the events of one stream go; on any thread. */
    public static final class Line {
        private static final Event END = new Event(null, null);
        private final BlockingQueue<Event> events = new LinkedBlockingQueue<>();

        public void send(String name, Record data) {
            later(name, () -> data);
        }

        /** The same, with content that is read only when it is sent. */
        public void later(String name, Content content) {
            if (events.size() >= LONGEST) {
                end();
            } else {
                events.add(new Event(name, content));
            }
        }

        public void end() {
            events.clear();
            events.add(END);
        }
    }

    /** Begins to send what the stream is about. */
    public interface Source {
        Registration open(Line line) throws Exception;
    }

    private final Gson gson = new GsonBuilder().serializeNulls().create();
    private final Set<Line> open = ConcurrentHashMap.newKeySet();
    private volatile boolean closed;

    /**
     * Writes the events until the phone is gone, the server stops, or the credentials do not count any more.
     *
     * @param valid whether the credentials of the call are still good; asked now and then
     */
    public void run(ApiSink sink, BooleanSupplier valid, Source source) throws Exception {
        Line line = new Line();
        Registration registration = source.open(line);
        open.add(line);
        try {
            ApiSink.EventStream events = sink.events();
            while (!closed) {
                Event event = line.events.poll(KEEP_ALIVE_SECONDS, TimeUnit.SECONDS);
                if (event == Line.END) {
                    return;
                }
                if (event != null) {
                    Record data = event.content().make();
                    if (data != null) {
                        events.send(event.name(), gson.toJson(data));
                    }
                } else if (valid.getAsBoolean()) {
                    events.comment("keep-alive");
                } else {
                    return;
                }
            }
        } catch (IOException e) {
            // the phone is gone
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            open.remove(line);
            registration.unregister();
        }
    }

    @Override
    public void destroy() {
        closed = true;
        open.forEach(Line::end);
    }
}
