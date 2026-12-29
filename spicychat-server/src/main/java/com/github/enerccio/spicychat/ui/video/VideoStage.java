package com.github.enerccio.spicychat.ui.video;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.domain.bodies.BodyState;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.joi.domain.collections.ModelFormat;
import com.github.enerccio.joi.domain.model.impl.AnimationPack;
import com.github.enerccio.joi.domain.model.impl.Body;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.model.impl.Model;
import com.github.enerccio.joi.domain.persona.MoodFace;
import com.github.enerccio.joi.domain.service.AnimationPackService;
import com.github.enerccio.joi.domain.service.AnimationService;
import com.github.enerccio.joi.domain.service.BodyService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.ModelService;
import com.github.enerccio.joi.ui.bodies.AppearancePanel;
import com.github.enerccio.joi.ui.bodies.ModelViewer;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.github.enerccio.spicychat.video.BodyDirector;
import com.github.enerccio.spicychat.video.VideoChats;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.server.Command;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** The persona of a private chat in her 3D body, moving, looking at the user and speaking. She is there as long as this is on the page. */
@Configurable(preConstruction = true)
public class VideoStage extends Div {

    private static final Logger log = LoggerFactory.getLogger(VideoStage.class);
    private static final Gson GSON = new Gson();

    @Autowired
    private Localization loc;
    @Autowired
    private VideoChats videoChats;
    @Autowired
    private ChatService chatService;
    @Autowired
    private JoiService joiService;
    @Autowired
    private BodyService bodyService;
    @Autowired
    private ModelService modelService;
    @Autowired
    private AnimationPackService animationPackService;
    @Autowired
    private AnimationService animationService;

    private final Joi joi;
    private final Conversation conversation;
    private final ModelViewer viewer = new ModelViewer();
    private final VoicePlayer voice;
    private final BodyDirector director = new BodyDirector(this::play, RandomGenerator.getDefault());
    private final Span status = new Span();
    private final Button sound;
    private Registration shown;
    /** The file on the viewer, null for none. */
    private File file;
    private boolean loaded;
    private boolean muted;
    /** Whether the reply that comes now will be heard: then she moves with her voice, not with the words. */
    private boolean aloud;
    private boolean speaking;
    private Runnable onSpeaking = () -> {
    };

    public VideoStage(Joi joi, Conversation conversation) {
        this.joi = joi;
        this.conversation = conversation;
        addClassName(SpicyCssStyles.VIDEO);
        voice = new VoicePlayer(() -> {
            director.talks();
            speaking(true);
        }, () -> {
            director.waits();
            speaking(false);
        });
        viewer.setSizeFull();
        viewer.addInfoListener(e -> loaded());
        viewer.addErrorListener(e -> status.setText(e.getMessage()));
        viewer.addAnimationFinishedListener(e -> director.animationEnded());
        viewer.addAnimationErrorListener(e -> {
            log.warn("An animation could not be played: {}", e.getMessage());
            director.animationEnded();
        });
        status.addClassName(SpicyCssStyles.VIDEO_STATUS);
        sound = new Button(Solid.VOLUME_HIGH.create(), e -> setMuted(!muted));
        sound.setThemeName("tertiary small");
        sound.addClassName(SpicyCssStyles.VIDEO_SOUND);
        setMuted(false);
        add(viewer, voice, status, sound);
        addAttachListener(e -> open(e.getUI()));
        addDetachListener(e -> close());
    }

    /** Whether she has a body that can be shown and move. */
    public static boolean shows(Joi joi, BodyService bodyService, ModelService modelService) throws Exception {
        return model(bodyService.active(joi), modelService) != null;
    }

    private static Model model(Body body, ModelService modelService) throws Exception {
        Model model = body == null || body.getModel() == null ? null : modelService.find(body.getModel().getId());
        return model == null || model.isDeleted() || modelService.bodyFile(model) == null || modelService.bodyFormat(model) != ModelFormat.VRM ? null : model;
    }

    private void open(UI ui) {
        close();
        // the page has a new viewer, which has nothing yet
        file = null;
        shown = videoChats.open(joi, conversation, new VideoChats.Screen() {
            @Override
            public void animate(String animation) {
                onPage(ui, () -> director.gesture(animation));
            }

            @Override
            public void express(String expression, Double weight, Double seconds) {
                JsonObject face = new JsonObject();
                face.addProperty("expression", expression);
                face.addProperty("weight", weight);
                face.addProperty("seconds", seconds);
                onPage(ui, () -> VideoStage.this.face("shown", face));
            }

            @Override
            public void bodyChanged() {
                onPage(ui, VideoStage.this::showBody);
            }

            @Override
            public void face(MoodFace face) {
                onPage(ui, () -> mood(face));
            }

            @Override
            public void stance(String animation) {
                onPage(ui, () -> director.stance(animation));
            }

            @Override
            public void voice(byte[] audio) {
                onPage(ui, () -> voice.play(audio));
            }

            @Override
            public void spoken() {
                onPage(ui, voice::done);
            }
        });
        showBody();
        setMuted(muted);
    }

    private void close() {
        if (shown != null) {
            shown.unregister();
            shown = null;
        }
        loaded = false;
        speaking(false);
    }

    private void onPage(UI ui, Command command) {
        try {
            ui.access(command);
        } catch (UIDetachedException e) {
            // the page is gone
        }
    }

    /** Shows the body she is in now, and her parts as they are. */
    private void showBody() {
        try {
            Model model = model(bodyService.active(joiService.find(joi.getId())), modelService);
            File now = model == null ? null : modelService.bodyFile(model);
            if (now == null) {
                file = null;
                loaded = false;
                viewer.clear();
                status.setText(loc.getValue(S_L.MSG_NO_BODY));
            } else if (now.equals(file)) {
                showParts();
            } else {
                file = now;
                loaded = false;
                status.setText(loc.getValue(S_L.MSG_BODY_LOADS));
                viewer.show(now, ModelFormat.VRM, null);
            }
        } catch (Exception e) {
            failed(e);
        }
    }

    private void showParts() throws Exception {
        Body body = bodyService.active(joiService.find(joi.getId()));
        Model model = model(body, modelService);
        if (loaded && model != null) {
            viewer.setToggles(AppearancePanel.toggles(model, BodyState.toggles(model, bodyService.partStates(body, null))));
            viewer.setColors(bodyService.colors(body, null));
        }
    }

    /** She stands on the page: her parts, her face, and what she does. */
    private void loaded() {
        try {
            loaded = true;
            status.setText("");
            showParts();
            Joi now = joiService.find(joi.getId());
            // the face layer: she blinks and looks at the user
            mood(videoChats.face(now));
            director.start(now.animationRoleSet(), now.getStance());
        } catch (Exception e) {
            failed(e);
        }
    }

    private void failed(Exception e) {
        log.warn("The body of a persona could not be shown: {}", e.getMessage(), e);
        status.setText(loc.getValue(S_L.MSG_NO_BODY));
    }

    private void mood(MoodFace mood) {
        JsonObject face = new JsonObject();
        face.addProperty("expression", mood.expression());
        face.addProperty("weight", mood.weight());
        face.addProperty("eyes", mood.eyes());
        face("mood", face);
    }

    private void face(String part, JsonObject value) {
        JsonObject face = new JsonObject();
        face.add(part, value);
        viewer.getElement().executeJs("this.setFace(JSON.parse($0))", GSON.toJson(face));
    }

    private void play(String animation, boolean loop) {
        if (!loaded) {
            return;
        }
        try {
            AnimationPack pack = animation == null ? null : animationPackService.findForUser(animation);
            List<ModelViewer.PlayStep> steps = new ArrayList<>();
            if (pack != null && !pack.isDeleted()) {
                for (AnimationPackService.Step one : animationPackService.steps(pack)) {
                    File clip = animationService.file(one.clip());
                    if (clip != null) {
                        // played once, no step of it goes on for ever
                        steps.add(new ModelViewer.PlayStep(clip, loop && one.step().loop(), one.step().speedOrDefault(), one.step().inPlace(), one.step().reverse(),
                                one.step().rotation(), one.step().translation(), one.step().blend()));
                    }
                }
            }
            if (!steps.isEmpty()) {
                viewer.setAnimationFace(pack.getEyes(), pack.getExpression());
                viewer.playSequence(steps, loop);
            } else if (loop) {
                viewer.stopAnimation();
            } else {
                director.animationEnded();
            }
        } catch (Exception e) {
            log.warn("An animation could not be played: {}", e.getMessage(), e);
        }
    }

    // --- what the chat tells ---

    /** A turn began. */
    public void asked() {
        try {
            Joi now = joiService.find(joi.getId());
            aloud = chatService.ttsModel(now) != null && chatService.voiceActor(now) != null;
        } catch (Exception e) {
            aloud = false;
        }
    }

    /** Words of her reply came. */
    public void writes() {
        if (!aloud) {
            director.talks();
        }
    }

    /** Her reply is whole. */
    public void wrote() {
        if (!aloud) {
            director.waits();
        }
    }

    /** She says no more of what she was saying. */
    public void hush() {
        videoChats.hush(conversation);
        voice.stop();
    }

    public boolean isSpeaking() {
        return speaking;
    }

    /** @param onSpeaking runs when she begins or ends to be heard */
    public void setOnSpeaking(Runnable onSpeaking) {
        this.onSpeaking = onSpeaking;
    }

    private void speaking(boolean speaking) {
        if (this.speaking != speaking) {
            this.speaking = speaking;
            onSpeaking.run();
        }
    }

    private void setMuted(boolean muted) {
        this.muted = muted;
        voice.setMuted(muted);
        sound.setIcon(muted ? Solid.VOLUME_XMARK.create() : Solid.VOLUME_HIGH.create());
        String text = loc.getValue(muted ? S_L.LABEL_SOUND_ON : S_L.LABEL_SOUND_OFF);
        sound.setTooltipText(text);
        sound.setAriaLabel(text);
    }

    /** For tests: what the browser says when her body is drawn. */
    public void loadedForTest() {
        loaded();
    }

    public ModelViewer getViewer() {
        return viewer;
    }

    public VoicePlayer getVoice() {
        return voice;
    }
}
