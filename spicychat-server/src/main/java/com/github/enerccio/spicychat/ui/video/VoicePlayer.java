package com.github.enerccio.spicychat.ui.video;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.dependency.JsModule;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;
import java.io.ByteArrayInputStream;
import java.util.TreeSet;

/**
 * Plays the pieces of her voice one after another and moves the mouth of the {@code ModelViewer} beside it with them ({@code spicy-voice.js}).
 * The browser fetches each piece at an address of its own, for this session only.
 */
@Tag("spicy-voice")
@JsModule("./spicy-voice.js")
public class VoicePlayer extends Component {

    private static final String PIECE = "piece-";

    private final TreeSet<Integer> pieces = new TreeSet<>();
    private int next;

    /**
     * @param onStart runs when she is heard
     * @param onEnd   runs when the last piece was played, after {@link #done}, or when she was stopped
     */
    public VoicePlayer(Runnable onStart, Runnable onEnd) {
        getElement().addEventListener("voice-started", e -> onStart.run());
        getElement().addEventListener("voice-ended", e -> {
            forget(e.getEventData().get("event.detail").asInt());
            onEnd.run();
        }).addEventData("event.detail");
    }

    public void play(byte[] audio) {
        int number = next++;
        pieces.add(number);
        getElement().setAttribute(PIECE + number, DownloadHandler.fromInputStream(_ ->
                new DownloadResponse(new ByteArrayInputStream(audio), "voice-" + number, "application/octet-stream", audio.length)));
        getElement().callJsFunction("play", number);
    }

    /** No more pieces come. */
    public void done() {
        getElement().callJsFunction("done");
    }

    public void stop() {
        getElement().callJsFunction("stop");
    }

    public void setMuted(boolean muted) {
        getElement().callJsFunction("setMuted", muted);
    }

    /** The pieces up to the number were played or dropped. */
    private void forget(int last) {
        while (!pieces.isEmpty() && pieces.first() <= last) {
            getElement().removeAttribute(PIECE + pieces.removeFirst());
        }
    }
}
