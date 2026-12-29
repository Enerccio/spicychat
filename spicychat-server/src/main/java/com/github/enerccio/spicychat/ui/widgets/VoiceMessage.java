package com.github.enerccio.spicychat.ui.widgets;

import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.vaadin.flow.component.details.Details;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.server.streams.DownloadHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * A voice message of a persona: the player of the browser, and her words below it when the user opens them. The page loads the audio as a whole when the
 * message comes into view, as the browsers of an iPhone play none from a server that can't send parts of a file. One plays at a time.
 */
@Configurable(preConstruction = true)
public class VoiceMessage extends Div {

    private static final String LOAD = """
            const audio = this;
            const load = async () => {
              if (audio.src) return;
              const answer = await fetch(audio.getAttribute('data-src'));
              if (answer.ok) audio.src = URL.createObjectURL(await answer.blob());
            };
            audio.onplay = () => document.querySelectorAll('audio').forEach(other => other !== audio && other.pause());
            new IntersectionObserver((seen, observer) => {
              if (seen.some(one => one.isIntersecting)) {
                observer.disconnect();
                load().catch(e => console.warn('A voice message could not be loaded', e));
              }
            }).observe(audio);
            """;

    @Autowired
    private Localization loc;

    public VoiceMessage(DownloadHandler audio, String words) {
        addClassName(SpicyCssStyles.VOICE_MESSAGE);
        Element player = new Element("audio");
        player.setAttribute("controls", true);
        player.setAttribute("aria-label", loc.getValue(S_L.LABEL_VOICE_MESSAGE));
        player.setAttribute("data-src", audio);
        getElement().appendChild(player);
        add(new Details(loc.getValue(S_L.LABEL_VOICE_TEXT), new Span(words)));
        addAttachListener(_ -> player.executeJs(LOAD));
    }
}
