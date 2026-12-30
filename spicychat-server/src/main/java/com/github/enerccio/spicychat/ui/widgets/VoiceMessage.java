package com.github.enerccio.spicychat.ui.widgets;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.vaadin.flow.component.dependency.JsModule;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.server.streams.DownloadHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * A voice message of a persona: a play button with the loudness of the message as bars ({@code spicy-voice-message.js}), and her words below when the user
 * opens them. One plays at a time.
 */
@JsModule("./spicy-voice-message.js")
@Configurable(preConstruction = true)
public class VoiceMessage extends Div {

    @Autowired
    private Localization loc;

    public VoiceMessage(DownloadHandler audio, String words) {
        addClassName(SpicyCssStyles.VOICE_MESSAGE);
        Div player = new Div();
        player.addClassName(SpicyCssStyles.VOICE_PLAYER);
        player.getElement().setAttribute("role", "group").setAttribute("aria-label", loc.getValue(S_L.LABEL_VOICE_MESSAGE))
                .setAttribute("data-play", loc.getValue(S_L.LABEL_VOICE_PLAY)).setAttribute("data-pause", loc.getValue(S_L.LABEL_VOICE_PAUSE))
                .setAttribute("data-position", loc.getValue(S_L.LABEL_VOICE_POSITION)).setAttribute("data-src", audio);
        add(player);
        add(new Details(loc.getValue(S_L.LABEL_VOICE_TEXT), new Span(words)));
        addAttachListener(_ -> player.getElement().executeJs("window.spicyVoiceMessage(this)"));
    }
}
