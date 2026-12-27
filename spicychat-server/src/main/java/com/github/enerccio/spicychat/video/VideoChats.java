package com.github.enerccio.spicychat.video;

import com.github.enerccio.joi.domain.bodies.CharacterStage;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.joi.domain.chat.turn.TurnEvents;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.persona.Mood;
import com.github.enerccio.joi.domain.persona.MoodFace;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.PersonaService;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * The open video chats, the stage the core shows the personas on. A gesture or an expression is seen only in the chat she makes it in; a change of her
 * body, her mood or the animation she holds in all of hers. A turn of a chat with an open video is spoken, in pieces as they are rendered.
 */
public class VideoChats implements CharacterStage, InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(VideoChats.class);

    /** One page that shows her. Called on any thread. */
    public interface Screen {
        void animate(String animation);

        void express(String expression, Double weight, Double seconds);

        void bodyChanged();

        void face(MoodFace face);

        void stance(String animation);

        /** A piece of her voice, a wav or mp3 file, to be played after the ones before. */
        void voice(byte[] audio);

        /** No more pieces come of what she says now. */
        void spoken();
    }

    private record Open(Long joi, Long conversation, Screen screen) {
    }

    @Autowired
    @Lazy
    private ChatService chatService;
    @Autowired
    @Lazy
    private JoiService joiService;
    @Autowired
    @Lazy
    private PersonaService personaService;

    private final List<Open> open = new CopyOnWriteArrayList<>();
    /** The conversation each persona has a turn in now; she has one turn at a time. */
    private final Map<Long, Long> turns = new ConcurrentHashMap<>();
    /** How often the voice was cut off in a conversation: what was asked for before that is not heard any more. */
    private final Map<Long, AtomicInteger> hushed = new ConcurrentHashMap<>();

    @Override
    public void afterPropertiesSet() {
        chatService.addEventListener(TurnEvents.BEFORE_PREPARE, (event, chain) -> {
            Conversation conversation = event.getInput().conversation();
            if (conversation != null) {
                turns.put(event.getJoi().getId(), conversation.getId());
            }
            chain.next();
        });
        chatService.addEventListener(TurnEvents.AFTER_CLEANUP, (event, chain) -> {
            turns.remove(event.getJoi().getId());
            chain.next();
        });
        chatService.watchMoods(this::mood);
    }

    /** Shows her on the screen until the registration is taken back. */
    public Registration open(Joi joi, Conversation conversation, Screen screen) {
        Open added = new Open(joi.getId(), conversation.getId(), screen);
        open.add(added);
        return () -> open.remove(added);
    }

    public boolean isOpen(Conversation conversation) {
        return open.stream().anyMatch(one -> one.conversation().equals(conversation.getId()));
    }

    /** A turn of the conversation: as it was asked for, or spoken on its screens when its video is open. */
    public CompletableFuture<ChatService.Result> chat(Joi joi, TurnInput input) throws Exception {
        return chat(joi, input, () -> {
        });
    }

    /** @param replied told when her reply is in the chat, before her voice is made; it returns quickly */
    public CompletableFuture<ChatService.Result> chat(Joi joi, TurnInput input, Runnable replied) throws Exception {
        Conversation conversation = input.conversation();
        if (conversation == null || !isOpen(conversation)) {
            return chatService.chat(joi, input, new ChatService.Listener() {
                @Override
                public void onReply(ChatMessage message) {
                    replied.run();
                }
            });
        }
        AtomicInteger cuts = hushed.computeIfAbsent(conversation.getId(), _ -> new AtomicInteger());
        int before = cuts.get();
        Predicate<Open> here = one -> one.conversation().equals(conversation.getId()) && cuts.get() == before;
        TurnInput aloud = new TurnInput(input.text(), input.node(), true, true, input.eventKind(), input.images(), input.profile(), conversation, input.files(), input.shown());
        CompletableFuture<ChatService.Result> result = chatService.chat(joi, aloud, new ChatService.Listener() {
            @Override
            public void onReply(ChatMessage message) {
                replied.run();
            }

            @Override
            public void onAudio(int index, String text, byte[] audio) {
                tell(here, screen -> screen.voice(audio));
            }
        });
        result.whenComplete((_, _) -> tell(here, Screen::spoken));
        return result;
    }

    /** What is still to come of her voice in the conversation is not played. */
    public void hush(Conversation conversation) {
        hushed.computeIfAbsent(conversation.getId(), _ -> new AtomicInteger()).incrementAndGet();
    }

    private int tell(Predicate<Open> which, Consumer<Screen> what) {
        int told = 0;
        for (Open one : open) {
            if (which.test(one)) {
                try {
                    what.accept(one.screen());
                    told++;
                } catch (Exception e) {
                    log.debug("A video chat could not be told", e);
                }
            }
        }
        return told;
    }

    private Predicate<Open> of(Joi joi) {
        return one -> one.joi().equals(joi.getId());
    }

    /** Where she is talking now. */
    private Predicate<Open> now(Joi joi) {
        Long conversation = turns.get(joi.getId());
        return one -> one.joi().equals(joi.getId()) && (conversation == null || conversation.equals(one.conversation()));
    }

    @Override
    public int animate(Joi joi, String animation, String name) {
        return tell(now(joi), screen -> screen.animate(animation));
    }

    @Override
    public int express(Joi joi, String expression, Double weight, Double seconds) {
        return tell(now(joi), screen -> screen.express(expression, weight, seconds));
    }

    @Override
    public void bodyChanged(Joi joi, String profile) {
        tell(of(joi), Screen::bodyChanged);
    }

    @Override
    public void mood(Joi joi) {
        if (open.stream().noneMatch(of(joi))) {
            return;
        }
        try {
            MoodFace face = face(joi);
            tell(of(joi), screen -> screen.face(face));
        } catch (Exception e) {
            log.warn("The mood of a persona was not shown: {}", e.getMessage(), e);
        }
    }

    /** How her mood shows on her face, in the scope of her user. */
    public MoodFace face(Joi joi) throws Exception {
        Mood mood = joi.getMood() == null ? null : personaService.mood(joi.getMood());
        return mood == null ? MoodFace.PLAIN : mood.face();
    }

    @Override
    public void stance(Joi joi) {
        if (open.stream().noneMatch(of(joi))) {
            return;
        }
        try {
            String stance = joiService.find(joi.getId()).getStance();
            tell(of(joi), screen -> screen.stance(stance));
        } catch (Exception e) {
            log.warn("The stance of a persona was not shown: {}", e.getMessage(), e);
        }
    }

    @Override
    public void privacy(Joi joi) {
        // there is no privacy mode here
    }
}
