package com.github.enerccio.spicychat.ui.dialogs;

import com.flowingcode.vaadin.addons.fontawesome.FontAwesome.Solid;
import com.github.enerccio.joi.domain.bodies.BodyState;
import com.github.enerccio.joi.domain.bodies.ModelColors;
import com.github.enerccio.joi.domain.bodies.Outfit;
import com.github.enerccio.joi.domain.model.impl.AnimationPack;
import com.github.enerccio.joi.domain.model.impl.Body;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.model.impl.Model;
import com.github.enerccio.joi.domain.service.AnimationPackService;
import com.github.enerccio.joi.domain.service.AnimationService;
import com.github.enerccio.joi.domain.service.BodyService;
import com.github.enerccio.joi.domain.service.ModelService;
import com.github.enerccio.joi.ui.bodies.AppearancePanel;
import com.github.enerccio.joi.ui.bodies.ModelViewer;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.service.PictureService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.SpicyCssStyles;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.server.streams.UploadHandler;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/**
 * Takes a picture of the 3D model of a persona: the user chooses what she wears and does, puts her in the frame and presses the button. What
 * she wears in her chats stays as it is.
 */
@Configurable(preConstruction = true)
public class ModelPhotoDialog extends Dialog {

    private static final double SHAPE = 3 / 4.0;
    private static final int HEIGHT = 1024;

    @Autowired
    private Localization loc;
    @Autowired
    private BodyService bodyService;
    @Autowired
    private ModelService modelService;
    @Autowired
    private AnimationPackService animationPackService;
    @Autowired
    private AnimationService animationService;
    @Autowired
    private PictureService pictureService;

    private final BiConsumer<UI, File> onPhoto;
    private final Body body;
    private final Model model;
    private final ModelViewer viewer = new ModelViewer();
    private final Select<Outfit> outfit = new Select<>();
    private final ComboBox<AnimationPack> animation = new ComboBox<>();
    private final Button pause = new Button();
    private final Button take;
    private boolean paused;

    /** Whether there is a model to take a picture of. */
    public static boolean shows(Joi joi, BodyService bodyService, ModelService modelService) throws Exception {
        Model model = model(bodyService.active(joi), modelService);
        return model != null && modelService.bodyFile(model) != null;
    }

    private static Model model(Body body, ModelService modelService) throws Exception {
        // the body has only a reference to its model
        Model model = body == null || body.getModel() == null ? null : modelService.find(body.getModel().getId());
        return model == null || model.isDeleted() ? null : model;
    }

    /** @param onPhoto gets the picture, a JPEG that is its to delete, on another thread than the page's */
    public ModelPhotoDialog(Joi joi, BiConsumer<UI, File> onPhoto) throws Exception {
        this.onPhoto = onPhoto;
        body = bodyService.active(joi);
        model = model(body, modelService);
        setHeaderTitle(loc.getValue(S_L.LABEL_MODEL_PHOTO));
        setWidth("min(60em, 95vw)");
        setHeight("min(56em, 92vh)");

        outfit.setLabel(loc.getValue(S_L.LABEL_PHOTO_OUTFIT));
        outfit.setItems(bodyService.outfits(body));
        outfit.setItemLabelGenerator(one -> one == null ? loc.getValue(S_L.LABEL_PHOTO_AS_NOW) : one.name());
        outfit.setEmptySelectionAllowed(true);
        outfit.setEmptySelectionCaption(loc.getValue(S_L.LABEL_PHOTO_AS_NOW));
        outfit.setEnabled(!bodyService.outfits(body).isEmpty());
        outfit.addValueChangeListener(e -> dress());

        List<AnimationPack> animations = bodyService.animations(body);
        animation.setLabel(loc.getValue(S_L.LABEL_PHOTO_ANIMATION));
        animation.setPlaceholder(loc.getValue(S_L.LABEL_PHOTO_STANDS));
        animation.setItems(animations);
        animation.setItemLabelGenerator(AnimationPack::getName);
        animation.setClearButtonVisible(true);
        animation.setEnabled(!animations.isEmpty());
        animation.addValueChangeListener(e -> play(e.getValue()));
        pause.addClickListener(e -> setPaused(!paused));
        pause.setEnabled(false);

        RadioButtonGroup<Boolean> drag = new RadioButtonGroup<>(loc.getValue(S_L.LABEL_PHOTO_DRAG));
        drag.setItems(false, true);
        drag.setItemLabelGenerator(moves -> loc.getValue(moves ? S_L.LABEL_PHOTO_DRAG_MOVES : S_L.LABEL_PHOTO_DRAG_TURNS));
        drag.setValue(false);
        drag.addValueChangeListener(e -> viewer.setDragMoves(e.getValue()));

        Div controls = new Div(outfit, animation, pause, drag);
        controls.addClassName(SpicyCssStyles.PHOTO_CONTROLS);
        Span hint = new Span(loc.getValue(S_L.HELP_MODEL_PHOTO));
        hint.addClassName(CssStyles.HINT_TEXT);
        viewer.addClassName(SpicyCssStyles.PHOTO_VIEW);
        viewer.setCutout(SHAPE);
        viewer.addInfoListener(e -> shown());
        viewer.addSnapshotsErrorListener(e -> failed(e.getMessage()));
        viewer.addAnimationErrorListener(e -> Notification.warning(String.format(loc.getValue(S_L.MSG_ANIMATION_FAILED), e.getMessage())));
        Div content = new Div(controls, viewer, hint);
        content.addClassName(SpicyCssStyles.PHOTO);
        add(content);

        take = new Button(loc.getValue(S_L.LABEL_TAKE_PICTURE), Solid.CAMERA.create(), e -> take());
        take.setThemeName("primary");
        take.setEnabled(false);
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), take);
        setPaused(false);
        viewer.show(modelService.bodyFile(model), modelService.bodyFormat(model), null);
    }

    /** The model is on the page. */
    private void shown() {
        take.setEnabled(true);
        dress();
    }

    private void dress() {
        try {
            Outfit chosen = outfit.getValue();
            Map<String, String> states = chosen == null ? bodyService.partStates(body, null) : BodyState.wearing(chosen);
            viewer.setToggles(AppearancePanel.toggles(model, BodyState.toggles(model, states)));
            viewer.setColors(chosen == null ? bodyService.colors(body, null)
                    : ModelColors.over(ModelColors.over(ModelColors.of(model), body.colorMap()), chosen.colorMap()));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void play(AnimationPack pack) {
        try {
            setPaused(false);
            List<ModelViewer.PlayStep> steps = new ArrayList<>();
            if (pack != null) {
                for (AnimationPackService.Step one : animationPackService.steps(pack)) {
                    File clip = animationService.file(one.clip());
                    if (clip != null) {
                        // the whole of it again and again, no step for ever: every moment of it comes by
                        steps.add(new ModelViewer.PlayStep(clip, false, one.step().speedOrDefault(), one.step().inPlace(), one.step().reverse(),
                                one.step().rotation(), one.step().translation(), one.step().blend()));
                    }
                }
            }
            pause.setEnabled(!steps.isEmpty());
            if (steps.isEmpty()) {
                viewer.stopAnimation();
            } else {
                viewer.setAnimationFace(pack.getEyes(), pack.getExpression());
                viewer.playSequence(steps, true);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void setPaused(boolean paused) {
        this.paused = paused;
        viewer.setAnimationPaused(paused);
        pause.setIcon(paused ? Solid.PLAY.create() : Solid.PAUSE.create());
        pause.setText(loc.getValue(paused ? S_L.LABEL_PHOTO_PLAY : S_L.LABEL_PHOTO_PAUSE));
    }

    private void take() {
        take.setEnabled(false);
        UI ui = UI.getCurrent();
        viewer.shoot(UploadHandler.toFile((_, file) -> {
            onPhoto.accept(ui, file);
            ui.access(this::close);
        }, _ -> {
            try {
                return pictureService.newUploadFile();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }), HEIGHT);
    }

    private void failed(String why) {
        take.setEnabled(true);
        Notification.warning(String.format(loc.getValue(S_L.MSG_PICTURE_FAILED), why));
    }

    /** For tests. */
    public Select<Outfit> getOutfit() {
        return outfit;
    }

    /** For tests. */
    public ComboBox<AnimationPack> getAnimation() {
        return animation;
    }

    /** For tests. */
    public Button getPause() {
        return pause;
    }
}
