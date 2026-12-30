package com.github.enerccio.spicychat;

import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.joi.ui.dialogs.JoiDialog;
import com.github.enerccio.joi.domain.persona.JoiPromptField;
import com.github.enerccio.llm.commons.utils.AppClock;
import java.time.ZoneId;
import java.time.Duration;
import java.time.Instant;
import java.time.Clock;
import com.github.enerccio.spicychat.domain.wizard.PersonaWizard;
import java.util.Map;
import com.vaadin.flow.component.select.Select;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.joi.domain.model.impl.Model;
import com.github.enerccio.joi.domain.bodies.Appearance;
import com.vaadin.flow.component.textfield.TextField;
import com.github.enerccio.spicychat.domain.model.NamedText;
import com.github.enerccio.spicychat.ui.widgets.CategoryValuesField;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.textfield.TextArea;
import com.github.enerccio.joi.domain.bodies.TestCharacter;
import com.vaadin.flow.component.html.Image;
import com.github.enerccio.spicychat.ui.widgets.LoreField;
import com.github.enerccio.spicychat.ui.dialogs.ModelPhotoDialog;
import com.github.enerccio.joi.domain.service.AnimationPackService;
import com.github.enerccio.joi.domain.service.ModelService;
import com.github.enerccio.joi.domain.service.BodyService;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.bodies.Outfit;
import com.github.enerccio.spicychat.ui.dialogs.WizardDialog;
import com.github.enerccio.spicychat.ui.dialogs.GroupWizardDialog;
import com.github.enerccio.spicychat.ui.dialogs.PersonaWizardDialog;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.spicychat.domain.service.PersonaDraftService;
import com.github.enerccio.spicychat.domain.model.ChatAction;
import com.github.enerccio.spicychat.domain.schedule.Timetable;
import com.vaadin.flow.component.orderedlayout.Scroller;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.vaadin.flow.function.DeploymentConfiguration;
import java.lang.reflect.Proxy;
import com.vaadin.flow.server.VaadinSession;
import com.github.enerccio.joi.domain.service.JoiWorkspaceService;
import java.nio.file.Files;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.chat.GroupDirector;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.domain.model.GroupChat;
import com.github.enerccio.spicychat.domain.model.GroupLine;
import com.github.enerccio.spicychat.domain.model.GroupLineKind;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PictureService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.domain.world.GroupField;
import com.github.enerccio.spicychat.ui.chat.ChatView;
import com.github.enerccio.spicychat.ui.chat.GroupChatView;
import com.github.enerccio.spicychat.ui.dialogs.GroupChatDialog;
import com.github.enerccio.spicychat.ui.dialogs.GroupDialog;
import com.github.enerccio.spicychat.ui.dialogs.PersonaCardPart;
import com.github.enerccio.spicychat.ui.settings.ProfilesPanel;
import com.github.enerccio.spicychat.ui.settings.WizardTemplatesPanel;
import com.github.enerccio.spicychat.ui.workspace.PersonasPart;
import com.google.gson.JsonObject;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.markdown.Markdown;
import com.vaadin.flow.server.Command;
import com.github.enerccio.spicychat.chat.NewMessages;
import com.github.enerccio.spicychat.chat.WakeSettings;
import com.github.enerccio.spicychat.chat.Wakes;
import com.github.enerccio.spicychat.ui.MessageNotices;
import com.github.enerccio.spicychat.ui.dialogs.WakeDialog;
import com.github.enerccio.spicychat.ui.settings.NotificationsPanel;
import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.time.DayOfWeek;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.random.RandomGenerator;

import static org.assertj.core.api.Assertions.assertThat;

/** The pages of the personas: the grid, the editors, and the chats beside each other. */
class PagesTest extends PlatformTestBase {

    @Autowired
    private GroupTalk groupTalk;
    @Autowired
    private GroupDirector groupDirector;
    @Autowired
    private PersonaGroupService groups;
    @Autowired
    private PersonaCardService cards;
    @Autowired
    private UserProfileService profiles;
    @Autowired
    private PrivateChatService chats;
    @Autowired
    private PictureService pictures;
    @Autowired
    private JoiService joiService;
    @Autowired
    private ChatService chatService;
    @Autowired
    private JoiWorkspaceService workspaceService;
    @Autowired
    private Wakes wakes;
    @Autowired
    private MessageNotices notices;
    @Autowired
    private PersonaDraftService drafts;
    @Autowired
    private PersonaWizard personaWizard;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private SettingService settingService;

    @Autowired
    private com.github.enerccio.spicychat.chat.Reactions reactions;

    @Autowired
    private BodyService bodyService;
    @Autowired
    private ModelService modelService;
    @Autowired
    private AnimationPackService packService;

    private UI ui;
    /** What the pages show as an unexpected failure, which they log: a test with one fails. */
    private final ListAppender<ILoggingEvent> failures = new ListAppender<>();

    /** A UI that runs what is sent to it at once, one command at a time (a test has no session to queue it in). */
    private static final class AtOnce extends UI {
        /** Only where a test needs one: the address of a file to download is kept in it. */
        private VaadinSession files;

        @Override
        public VaadinSession getSession() {
            return files == null ? super.getSession() : files;
        }

        @Override
        public Future<Void> access(Command command) {
            synchronized (this) {
                UI before = UI.getCurrent();
                UI.setCurrent(this);
                try {
                    command.execute();
                } finally {
                    UI.setCurrent(before);
                }
            }
            return CompletableFuture.completedFuture(null);
        }
    }

    @BeforeEach
    void setUp() throws Exception {
        ui = new AtOnce();
        UI.setCurrent(ui);
        failures.start();
        ((Logger) LoggerFactory.getLogger(UIUtils.class)).addAppender(failures);
        login();
    }

    @AfterEach
    void tearDown() {
        ui.removeAll();
        UI.setCurrent(null);
        ui = null;
        groupDirector.setRandom(RandomGenerator.getDefault());
        ((Logger) LoggerFactory.getLogger(UIUtils.class)).detachAppender(failures);
        assertThat(failures.list.stream().map(event -> ThrowableProxyUtil.asString(event.getThrowableProxy())).toList()).as("failures shown to the user").isEmpty();
    }

    private PersonaCard persona(String name, PersonaGroup group) throws Exception {
        PersonaCard card = cards.create(name, group);
        long ai = createAI().getId();
        joiService.update(card.getJoi(), joi -> joi.setChatModel(ai));
        return cards.findForUser(card.getUuid());
    }

    private PersonasPart part() throws Exception {
        PersonasPart part = new PersonasPart();
        ui.add(part.create());
        part.refresh();
        return part;
    }

    /** Opens the chat as a click does. A tab gets its content when the answer to the browser is made, which a test has none of: the view is put on the page. */
    private void open(PersonasPart part, PersonaCard card, UserProfile profile) {
        part.openChat(card, profile);
        part.getChats().stream().filter(view -> !view.isAttached()).forEach(ui::add);
    }

    /** What the component shows, with the Markdown in it, which is a property and not in the HTML. */
    private static String text(Component component) {
        StringBuilder text = new StringBuilder(component.getElement().getOuterHTML());
        markdowns(component, text);
        return text.toString();
    }

    private static void markdowns(Component component, StringBuilder text) {
        if (component instanceof Markdown markdown) {
            text.append('\n').append(markdown.getContent());
        }
        component.getChildren().forEach(child -> markdowns(child, text));
    }

    private <T> T on(Callable<T> what) throws Exception {
        synchronized (ui) {
            return what.call();
        }
    }

    private void until(Callable<Boolean> condition) throws Exception {
        long end = System.currentTimeMillis() + 30_000;
        while (!on(condition)) {
            assertThat(System.currentTimeMillis()).as("it came in time").isLessThan(end);
            Thread.sleep(20);
        }
    }

    private String html(PersonasPart part) {
        return part.getBrowse().getElement().getOuterHTML();
    }

    @Test
    void aGroupHasTemplatesAndShowsThoseItInherits() throws Exception {
        PersonaGroup world = groups.create("Aldermoor", null);
        GroupDialog dialog = new GroupDialog(world, () -> {
        });
        dialog.create();
        assertThat(dialog.template(JoiPromptField.MASTER_TEMPLATE).getPlaceholder()).isEqualTo(personaService.resolve(JoiPromptField.MASTER_TEMPLATE));
        assertThat(dialog.template(JoiPromptField.SELF_IMAGE_PROMPT)).as("of a model, not of a group").isNull();
        dialog.template(SpicyPromptField.WAKE).setValue("{{#if}");
        dialog.saveForTest();
        assertThat(dialog.template(SpicyPromptField.WAKE).isInvalid()).isTrue();
        assertThat(groups.findForUser(world.getUuid()).getTemplates()).isEmpty();
        dialog.template(SpicyPromptField.WAKE).setValue("Write, {{char}}!");
        dialog.template(JoiPromptField.MASTER_TEMPLATE).setValue("You are {{char}}.");
        dialog.saveForTest();
        world = groups.findForUser(world.getUuid());
        assertThat(world.getTemplates()).hasSize(2);

        PersonaGroup inn = groups.create("The Inn", world);
        dialog = new GroupDialog(inn, () -> {
        });
        dialog.create();
        TextArea wake = dialog.template(SpicyPromptField.WAKE);
        assertThat(wake.getValue()).isEmpty();
        assertThat(wake.getPlaceholder()).isEqualTo("Write, {{char}}!");
        assertThat(wake.getHelperText()).contains("Aldermoor");
        // saved without opening the tab: they stay
        dialog = new GroupDialog(world, () -> {
        });
        dialog.create();
        dialog.saveForTest();
        assertThat(groups.findForUser(world.getUuid()).getTemplates()).hasSize(2);

        PersonaCard mira = persona("Mira", inn);
        JoiDialog hers = new JoiDialog(joiService.find(mira.getJoi().getId()));
        hers.create();
        assertThat(hers.getTemplatesPart().getArea(SpicyPromptField.WAKE).getPlaceholder()).isEqualTo("Write, {{char}}!");
    }

    @Test
    void emojisStandAtTheMessages() throws Exception {
        PersonaCard mira = persona("Mira", null);
        PersonasPart part = part();
        open(part, mira, profiles.preferred());
        ChatView view = part.getChats().getFirst();
        llm.enqueue(MockLLMResponse.text("The storm is over.").andToolCall("react", "{\"emoji\":\"🎉\"}"), MockLLMResponse.toolCall("only_react", "{\"emoji\":\"😂\"}"));
        on(() -> {
            view.sendForTest("Hello");
            return null;
        });
        until(() -> view.getShown().size() == 1 && !view.isWaiting());
        assertThat(on(() -> text(view))).contains("spicy-talk-reaction", "🎉").doesNotContain("spicy-talk-reaction-mine");
        reactions.react(view.getChat(), view.getShown().getFirst(), "🔥");
        assertThat(on(() -> text(view))).contains("spicy-talk-reaction-mine", "🔥");
        on(() -> {
            view.sendForTest("A joke");
            return null;
        });
        until(() -> view.getShown().size() == 2 && !view.isWaiting());
        assertThat(on(() -> text(view))).contains("Mira reacts with 😂");
    }

    @Test
    void theGridShowsOneLevelAndTheSearchAllOfThem() throws Exception {
        PersonaGroup world = groups.create("Aldermoor", null);
        persona("Mira", world);
        persona("Kairo", null);
        PersonasPart part = part();
        assertThat(html(part)).contains("Aldermoor", "Kairo").doesNotContain("Mira");
        PersonaCard kairo = cards.findPersonas().stream().filter(card -> card.getGroup() == null).findFirst().orElseThrow();
        kairo.setSchedule(Timetable.parse("Daily 00:00-12:00 | Mending nets | the pier\nDaily 12:00-00:00 | Mending nets | the pier"));
        kairo.setScheduled(true);
        cards.save(kairo);
        assertThat(html(part)).doesNotContain("Mending nets");
        part.getBrowse().showNow();
        assertThat(html(part)).contains("Mending nets · the pier");
        part.refresh();
        assertThat(html(part)).contains("Mending nets · the pier");
        part.getBrowse().go(world);
        assertThat(html(part)).contains("Aldermoor", "Mira").doesNotContain("Kairo");
        assertThat(part.getBrowse().getHere()).isEqualTo(world.getUuid());
        // the group is deleted elsewhere: the grid goes to the top
        groups.ungroup(world);
        part.refresh();
        assertThat(part.getBrowse().getHere()).isNull();
        assertThat(html(part)).contains("Mira", "Kairo");
    }

    @Test
    void aGroupShowsWhatItInheritsAndKeepsOnlyItsOwn() throws Exception {
        PersonaGroup world = groups.create("Aldermoor", null);
        world.setTone("Cosy");
        world = groups.save(world);
        PersonaGroup fresh = new PersonaGroup();
        fresh.setParent(world);
        boolean[] saved = new boolean[1];
        GroupDialog dialog = new GroupDialog(fresh, () -> saved[0] = true);
        dialog.create();
        assertThat(dialog.area(GroupField.TONE).getValue()).isEmpty();
        assertThat(dialog.area(GroupField.TONE).getPlaceholder()).isEqualTo("Cosy");
        assertThat(dialog.area(GroupField.TONE).getHelperText()).contains("Aldermoor");
        dialog.saveForTest();
        assertThat(saved[0]).as("a group needs a name").isFalse();
        dialog.getNameField().setValue("The Inn");
        dialog.area(GroupField.RULES).setValue("No fights");
        dialog.saveForTest();
        assertThat(saved[0]).isTrue();
        PersonaGroup inn = groups.findChildren(world).getFirst();
        assertThat(inn.getRules()).isEqualTo("No fights");
        assertThat(inn.getTone()).isNull();
    }

    @Test
    void theWizardsFillTheDraftWhileTheUserTalks() throws Exception {
        var setting = personaService.getUserSetting();
        setting.setChatModel(createAI().getId());
        settingService.save(setting);
        boolean[] closed = new boolean[1];
        PersonaWizardDialog dialog = new PersonaWizardDialog(new PersonaDraft(), () -> closed[0] = true);
        dialog.create();
        llm.enqueue(MockLLMResponse.toolCall("ask_user", "{\"questions\":[{\"question\":\"What does she hide?\",\"suggestions\":[\"A wreck\"]}]}"));
        talk(dialog, "A lighthouse keeper");
        assertThat(text(dialog)).contains("A lighthouse keeper", "What does she hide?", "A wreck", "You decide");
        llm.enqueue(MockLLMResponse.toolCall("write_fields", "{\"name\":\"Mira\",\"about\":\"Keeps the light.\"}"), MockLLMResponse.text("There she is."));
        talk(dialog, "A wreck");
        assertThat(text(dialog)).contains("There she is.", "Wrote: Name").doesNotContain("You decide");
        assertThat(dialog.getDraft().getFields()).containsEntry("name", "Mira");
        // the draft can be opened again where it was left
        PersonaDraft kept = drafts.findAllForUser().getFirst();
        PersonaWizardDialog again = new PersonaWizardDialog(kept, () -> {
        });
        again.create();
        assertThat(text(again)).contains("A lighthouse keeper", "There she is.");
        dialog.finishForTest();
        assertThat(cards.findPersonas()).extracting(card -> card.getJoi().getAssistantName()).contains("Mira");

        GroupWizardDialog group = new GroupWizardDialog(new PersonaDraft(), () -> {
        });
        group.create();
        llm.enqueue(MockLLMResponse.toolCall("write_property", "{\"name\":\"Currency\",\"text\":\"Copper.\"}"), MockLLMResponse.text("Money it is."));
        talk(group, "A town");
        assertThat(text(group)).contains("Wrote: Currency", "Money it is.");
        assertThat(drafts.findAllForUser().getFirst().getKind()).isEqualTo("group-wizard");
    }

    private void talk(WizardDialog dialog, String text) throws Exception {
        on(() -> {
            dialog.sendForTest(text);
            return null;
        });
        until(() -> !dialog.isBusy());
    }

    @Test
    void thePictureOfAGroupIsKeptAndTheOldOneGoes() throws Exception {
        PersonaGroup world = groups.create("Aldermoor", null);
        String first = picture();
        String second = picture();
        pictures.link(world, null, first);
        assertThat(pictures.file(first)).isFile();
        pictures.link(world, first, second);
        assertThat(pictures.file(first)).isNull();
        assertThat(pictures.file(second)).isFile();
    }

    private String picture() throws Exception {
        File file = pictures.newUploadFile();
        ImageIO.write(new BufferedImage(40, 30, BufferedImage.TYPE_INT_RGB), "png", file);
        return pictures.store(file);
    }

    @Test
    void aPictureIsTakenOfHerModel() throws Exception {
        Joi joi = persona("Mira", null).getJoi();
        assertThat(ModelPhotoDialog.shows(joi, bodyService, modelService)).as("no body").isFalse();
        TestCharacter.embody(joiService.find(joi.getId()), modelService, bodyService, packService);
        joi = joiService.find(joi.getId());
        assertThat(ModelPhotoDialog.shows(joi, bodyService, modelService)).isTrue();
        var body = bodyService.active(joi);
        var worn = bodyService.partStates(body, null);
        ModelPhotoDialog dialog = new ModelPhotoDialog(joi, (_, _) -> {
        });
        assertThat(dialog.getOutfit().getListDataView().getItems()).extracting(Outfit::name)
                .containsExactlyElementsOf(bodyService.outfits(body).stream().map(Outfit::name).toList()).isNotEmpty();
        dialog.getOutfit().setValue(bodyService.outfits(body).getFirst());
        assertThat(bodyService.partStates(bodyService.active(joi), null)).as("only for the picture").isEqualTo(worn);
        assertThat(dialog.getPause().isEnabled()).isFalse();
        dialog.getAnimation().setValue(bodyService.animations(body).getFirst());
        assertThat(dialog.getPause().isEnabled()).as("the animations of the test have no clips").isFalse();
    }

    @Test
    void anotherPictureShowsInTheOpenChats() throws Exception {
        keepDownloads();
        PersonaCard mira = persona("Mira", null);
        UserProfile me = profiles.preferred();
        PersonasPart part = part();
        open(part, mira, null);
        ChatView view = part.getChats().getFirst();
        llm.enqueue(MockLLMResponse.text("Hello."));
        view.sendForTest("Hi");
        until(() -> view.getShown().size() == 1);
        assertThat(count(view, Image.class)).as("only letters").isZero();

        mira = cards.findForUser(mira.getUuid());
        String first = picture();
        mira.setPicture(first);
        mira = cards.save(mira);
        pictures.link(mira, null, first);
        assertThat(count(view, Image.class)).as("in the head and beside her words").isEqualTo(2);
        me.setPicture(picture());
        me = profiles.save(me);
        pictures.link(me, null, me.getPicture());
        assertThat(count(view, Image.class)).isEqualTo(3);

        // changed while the chat was away
        ui.remove(view);
        mira.setPicture(null);
        mira = cards.save(mira);
        pictures.link(mira, first, null);
        assertThat(count(view, Image.class)).isEqualTo(3);
        ui.add(view);
        assertThat(count(view, Image.class)).as("the user's").isEqualTo(1);
    }

    private static long count(Component in, Class<? extends Component> type) {
        return find(in, type).size();
    }

    private static <T extends Component> List<T> find(Component in, Class<T> type) {
        List<T> found = new java.util.ArrayList<>();
        find(in.getElement(), type, found);
        return found;
    }

    private static <T extends Component> void find(com.vaadin.flow.dom.Element in, Class<T> type, List<T> found) {
        in.getComponent().filter(type::isInstance).map(type::cast).ifPresent(found::add);
        in.getChildren().forEach(child -> find(child, type, found));
    }

    @Test
    void thePersonaWizardGivesHerTheChosenBody() throws Exception {
        PersonaCard mira = persona("Mira", null);
        assertThat(find(wizardPage(new PersonaDraft()), Select.class)).as("no 3D model: nothing to choose").noneMatch(one -> "3D body".equals(one.getLabel()));
        TestCharacter.embody(joiService.find(mira.getJoi().getId()), modelService, bodyService, packService);
        Model model = modelService.findAllByName().getFirst();
        PersonaDraft draft = new PersonaDraft();
        Select<Model> bodies = (Select<Model>) find(wizardPage(draft), Select.class).stream().filter(one -> "3D body".equals(one.getLabel())).findFirst().orElseThrow();
        bodies.setValue(model);
        assertThat(draft.getModelUuid()).isEqualTo(model.getUuid());
        assertThat(bodies.getHelperText() == null).as("says when it is not described").isEqualTo(Appearance.of(model) != null);

        model.setAppearance("You have short red hair and a scar.");
        modelService.save(model);
        draft.setFields(Map.of("name", "Vera", "about", "Quiet."));
        draft = drafts.save(draft);
        var setting = personaService.getUserSetting();
        setting.setChatModel(createAI().getId());
        settingService.save(setting);
        llm.enqueue(MockLLMResponse.text("There."));
        personaWizard.run(personaWizard.say(draft, "Someone"), (message, written) -> {
        }, new CancellationToken());
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("===== HER BODY =====", "short red hair and a scar");

        personaWizard.finish(draft);
        PersonaCard vera = cards.findIn(null).stream().filter(one -> !one.getUuid().equals(mira.getUuid())).findFirst().orElseThrow();
        assertThat(bodyService.active(vera.getJoi()).getModel().getId()).isEqualTo(model.getId());
    }

    private static PersonaWizardDialog wizardPage(PersonaDraft draft) throws Exception {
        PersonaWizardDialog dialog = new PersonaWizardDialog(draft, () -> {
        });
        dialog.create();
        return dialog;
    }

    @Test
    void aGroupHasCategoriesAndTheChatShowsHowTheyStand() throws Exception {
        PersonaGroup house = groups.create("House", null);
        GroupDialog dialog = new GroupDialog(house, () -> {
        });
        dialog.create();
        dialog.addCategoryForTest(" Location ", "where you are");
        dialog.addCategoryForTest("", "nothing");
        dialog.saveForTest();
        house = groups.findForUser(house.getUuid());
        assertThat(house.getCategories()).extracting(NamedText::getName).containsExactly("Location");
        PersonaCard mira = persona("Mira", house);
        PrivateChat chat = chats.open(mira, profiles.preferred());
        llm.enqueue(MockLLMResponse.text("Here.").andToolCall("set_category", "{\"category\":\"Location\",\"value\":\"on the pier\"}"));
        Joi joi = joiService.find(mira.getJoi().getId());
        chatService.chat(joi, new TurnInput("Where?", null, false, false).in(chat.getConversation()), null).get(30, TimeUnit.SECONDS);
        TextField field = find(new CategoryValuesField(joi, chat.getConversation()), TextField.class).getFirst();
        assertThat(field.getLabel()).isEqualTo("Location");
        assertThat(field.getValue()).isEqualTo("on the pier");
        PersonaCard bram = persona("Bram", null);
        assertThat(new CategoryValuesField(bram.getJoi(), chats.open(bram, profiles.preferred()).getConversation()).isVisible()).isFalse();
    }

    @Test
    void whatShePutIntoHerLoreIsChangedAtThePersona() throws Exception {
        PersonaCard mira = persona("Mira", null);
        PrivateChat chat = chats.open(mira, profiles.preferred());
        llm.enqueue(MockLLMResponse.text("Ilse.").andToolCall("add_lore", "{\"fact\":\"My mother is called Ilse.\"}"));
        chatService.chat(joiService.find(mira.getJoi().getId()), new TurnInput("Your mother?", null, false, false).in(chat.getConversation()), null).get(30, TimeUnit.SECONDS);
        LoreField field = new LoreField(mira.getJoi());
        TextArea fact = find(field, TextArea.class).getFirst();
        assertThat(fact.getValue()).isEqualTo("My mother is called Ilse.");
        assertThat(find(new LoreField(persona("Bram", null).getJoi()), TextArea.class)).isEmpty();
        find(field, Button.class).getFirst().click();
        assertThat(find(field, TextArea.class)).isEmpty();
        assertThat(find(new LoreField(mira.getJoi()), TextArea.class)).isEmpty();
    }

    @Test
    void actionsAreSetUpAtPersonasAndGroups() throws Exception {
        PersonaGroup city = groups.create("City", null);
        GroupDialog dialog = new GroupDialog(city, () -> {
        });
        dialog.create();
        dialog.getActions().addForTest("Tip", List.of(""), "You sent {{arg}}", "");
        dialog.saveForTest();
        assertThat(groups.findForUser(city.getUuid()).getActions()).as("the model must be told something").isEmpty();
        dialog = new GroupDialog(city, () -> {
        });
        dialog.create();
        dialog.getActions().addForTest("Tip", List.of(""), "You sent {{arg}}", "{{user}} sent {{arg}}");
        dialog.saveForTest();
        assertThat(groups.findForUser(city.getUuid()).getActions()).singleElement().satisfies(action -> {
            assertThat(action.getName()).isEqualTo("Tip");
            assertThat(action.isArgument()).isTrue();
            assertThat(action.getTold()).isEqualTo("{{user}} sent {{arg}}");
        });

        PersonaCard mira = persona("Mira", city);
        PersonaCardPart part = new PersonaCardPart();
        part.create();
        part.load(mira.getJoi());
        part.getActions().addForTest("Wave", List.of(), "", "{{user}} waves");
        part.getActions().addForTest("Broken", List.of(), "", "{{nothing_like_it}}");
        part.getActions().addForTest("Nameless", List.of("Amount", ""), "", "{{arg1}} {{arg2}}");
        part.getActions().addForTest("Unnumbered", List.of("Amount", "Message"), "", "{{arg}}");
        assertThat(cards.findForUser(mira.getUuid()).getActions()).extracting(ChatAction::getName).containsExactly("Wave");
        part.getActions().addForTest("Gift", List.of("Amount", "Message"), "{{arg1}}", "{{arg1}} {{arg2}}");
        assertThat(cards.findForUser(mira.getUuid()).getActions()).extracting(ChatAction::getArguments).containsExactly(List.of(), List.of("Amount", "Message"));
    }

    @Test
    void theScheduleOfAPersonaIsEdited() throws Exception {
        PersonaCard mira = persona("Mira", null);
        PersonaCardPart part = new PersonaCardPart();
        assertThat(part.create()).as("the dialog does not scroll").isInstanceOf(Scroller.class);
        part.load(mira.getJoi());
        part.getSchedule().addForTest(Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY), "09:00", "17:00", "Work", "the archive");
        part.getSchedule().addForTest(Set.of(), "18:00", "19:00", "Training", "");
        part.getSchedule().addForTest(Set.of(DayOfWeek.FRIDAY), "18:00", "18:00", "Training", "");
        // the first is the empty one the page begins with
        part.getSchedule().moodsForTest(1, Map.of("grumpy", 3, "focused", 200));
        PersonaCard stored = cards.findForUser(mira.getUuid());
        assertThat(stored.isScheduled()).isTrue();
        assertThat(stored.getSchedule().getFirst().getMoods()).containsOnly(Map.entry("grumpy", 3), Map.entry("focused", Timetable.HEAVIEST));
        assertThat(Timetable.text(stored.getSchedule())).as("only what is complete").isEqualTo("Mon, Tue 09:00-17:00 | Work | the archive");
        part.load(mira.getJoi());
        part.getSchedule().moodsForTest(0, Map.of());
        assertThat(cards.findForUser(mira.getUuid()).getSchedule().getFirst().getMoods()).as("those of any time").isNull();

        assertThat(part.getSchedule().serverForTest(0)).as("one clock").isNull();
        part.getSchedule().moodsForTest(0, Map.of("grumpy", 3));
        // in winter, after what was stored
        AppClock.set(Clock.offset(Clock.system(ZoneId.of("Europe/Prague")), Duration.between(Instant.now(), Instant.parse("2099-01-12T08:00:00Z"))));
        try {
            part.getSchedule().getZone().setValue("Asia/Tokyo");
            assertThat(part.getSchedule().serverForTest(0)).matches("On the server: Mon, Tue, (09:00|9:00.AM) to (17:00|5:00.PM)");
            stored = cards.findForUser(mira.getUuid());
            stored.setTimeZone("Asia/Tokyo");
            stored = cards.save(stored);
            assertThat(Timetable.text(stored.getSchedule())).isEqualTo("Mon, Tue 17:00-01:00 | Work | the archive");
            assertThat(stored.getSchedule().getFirst().getMoods()).containsOnly(Map.entry("grumpy", 3));
            // what is on the page is that already
            part.getSchedule().addForTest(Set.of(DayOfWeek.WEDNESDAY), "02:00", "03:00", "Sleep", "");
            assertThat(part.getSchedule().serverForTest(1)).matches(".* Tue, (18:00|6:00.PM) to .*");
            stored = cards.findForUser(mira.getUuid());
            assertThat(Timetable.text(stored.getSchedule())).isEqualTo("Mon, Tue 17:00-01:00 | Work | the archive\nWed 02:00-03:00 | Sleep");
        } finally {
            AppClock.reset();
        }
    }

    @Test
    void theCardOfAPersonaRefusesAChild() throws Exception {
        PersonaCard mira = persona("Mira", null);
        PersonaCardPart part = new PersonaCardPart();
        part.create();
        part.load(mira.getJoi());
        part.ageForTest(17);
        assertThat(part.getAgeField().isInvalid()).isTrue();
        assertThat(cards.findForUser(mira.getUuid()).getAge()).isNull();
        part.ageForTest(30);
        assertThat(part.getAgeField().isInvalid()).isFalse();
        assertThat(cards.findForUser(mira.getUuid()).getAge()).isEqualTo(30);
    }

    @Test
    void theSettingsShowTheProfilesAndTheTemplates() throws Exception {
        String name = profiles.preferred().getName();
        ProfilesPanel panel = new ProfilesPanel();
        var shown = panel.create();
        panel.refresh();
        assertThat(shown.getElement().getOuterHTML()).contains(name);
        WizardTemplatesPanel templates = new WizardTemplatesPanel();
        shown = templates.create();
        templates.refresh();
        assertThat(shown.getElement().getOuterHTML()).contains("An old friend", "built-in");
    }

    @Test
    void twoChatsAreOpenSideBySideAndComeBack() throws Exception {
        PersonaCard mira = persona("Mira", null);
        PersonaCard kairo = persona("Kairo", null);
        profiles.preferred();
        UserProfile anna = new UserProfile();
        anna.setName("Anna");
        anna = profiles.save(anna);
        PersonasPart part = part();
        open(part, mira, null);
        open(part, mira, null);
        assertThat(part.getChats()).as("a chat is open once").hasSize(1);
        open(part, kairo, null);
        open(part, mira, anna);
        assertThat(part.getChats()).hasSize(3);
        JsonObject state = part.storeState();

        ui.removeAll();
        PersonasPart again = part();
        again.restoreState(state);
        assertThat(again.getChats()).extracting(view -> view.getChat().getId())
                .containsExactlyElementsOf(part.getChats().stream().map(view -> view.getChat().getId()).toList());
    }

    @Test
    void aChatIsSentUndoneAndRolledBack() throws Exception {
        PersonaCard mira = persona("Mira", null);
        PersonasPart part = part();
        open(part, mira, null);
        ChatView view = part.getChats().getFirst();
        for (int n = 1; n <= 3; n++) {
            llm.enqueue(MockLLMResponse.text("answer " + n));
            view.sendForTest("question " + n);
            int wanted = n;
            until(() -> view.getShown().size() == wanted && !view.isWaiting());
        }
        assertThat(text(view)).contains("question 3").contains("answer 3").doesNotContain("Typing");
        assertThat(view.getMessageField().getValue()).isEmpty();
        assertThat(chats.countUnread()).as("the user looks at it").isEmpty();
        until(() -> !chatService.busy(mira.getJoi(), view.getChat().getConversation()));

        on(() -> {
            view.undoForTest();
            return null;
        });
        assertThat(view.getShown()).extracting(ChatMessage::getInput).containsExactly("question 1", "question 2");
        assertThat(view.getMessageField().getValue()).isEqualTo("question 3");

        on(() -> {
            view.rollBackForTest(view.getShown().getFirst());
            return null;
        });
        assertThat(view.getShown()).extracting(ChatMessage::getInput).containsExactly("question 1");
        llm.enqueue(MockLLMResponse.text("answer 4"));
        view.sendForTest("question 4");
        until(() -> view.getShown().size() == 2 && !view.isWaiting());
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("question 1").doesNotContain("question 2", "answer 3");
    }

    /** The addresses of files to download are kept in a session, which a test has none of. */
    private void keepDownloads() {
        ((AtOnce) ui).files = new VaadinSession(null) {
            @Override
            public boolean hasLock() {
                return true;
            }

            @Override
            public void checkHasLock() {
                // there is no server
            }

            @Override
            public DeploymentConfiguration getConfiguration() {
                return (DeploymentConfiguration) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{DeploymentConfiguration.class},
                        (_, method, _) -> method.getReturnType() == boolean.class ? method.getName().equals("isProductionMode") : null);
            }
        };
    }

    private static File upload(String text) throws Exception {
        return Files.writeString(Files.createTempFile("upload", ".tmp"), text).toFile();
    }

    @Test
    void filesAreSentShownAndTakenBack() throws Exception {
        keepDownloads();
        PersonaCard mira = persona("Mira", null);
        PersonasPart part = part();
        open(part, mira, null);
        ChatView view = part.getChats().getFirst();
        String scope = PrivateChatService.memoryScope(view.getChat().getProfile());
        var files = workspaceService.open(mira.getJoi(), scope, JoiWorkspaceService.Access.ALL);

        File sent = upload("The tide turns at six.");
        view.attachForTest("tides.txt", "text/plain", sent);
        assertThat(view.getAttached()).isEqualTo(1);
        assertThat(text(view)).contains("tides.txt");
        llm.enqueue(MockLLMResponse.toolCall("read_file", "{\"path\":\"/inbox/tides.txt\"}"),
                MockLLMResponse.toolCall("write_file", "{\"path\":\"/reply.md\",\"content\":\"At six then.\"}"), MockLLMResponse.text("See my note."));
        view.sendForTest("Look at this");
        until(() -> view.getShown().size() == 1 && !view.isWaiting());
        assertThat(llm.getCompletionRequests().getLast().getPromptText()).contains("/inbox/tides.txt", "The tide turns at six.");
        assertThat(view.getAttached()).isZero();
        assertThat(text(view)).contains("tides.txt").contains("reply.md").doesNotContain("spicy-talk-file-gone");
        until(() -> !sent.exists());

        until(() -> !chatService.busy(mira.getJoi(), view.getChat().getConversation()));
        on(() -> {
            view.undoForTest();
            return null;
        });
        assertThat(files.stat(files.parse("/inbox/tides.txt"))).isNull();
        assertThat(files.stat(files.parse("/reply.md"))).isNull();
    }

    @Test
    void whatCouldNotBeSentComesBack() throws Exception {
        keepDownloads();
        PersonaCard mira = persona("Mira", null);
        PersonasPart part = part();
        open(part, mira, null);
        ChatView view = part.getChats().getFirst();
        File sent = upload("words");
        view.attachForTest("a.txt", "text/plain", sent);
        // her model takes no images
        view.attachForTest("cat.png", "image/png", upload("no image"));
        assertThat(view.getAttached()).isEqualTo(1);
        llm.enqueue(MockLLMResponse.error(400, "no"));
        view.sendForTest("Read it");
        until(() -> !view.isWaiting() && view.getAttached() == 1);
        assertThat(view.getMessageField().getValue()).isEqualTo("Read it");
        assertThat(view.getShown()).isEmpty();
        assertThat(sent).exists();
        var files = workspaceService.open(mira.getJoi(), PrivateChatService.memoryScope(view.getChat().getProfile()), JoiWorkspaceService.Access.ALL);
        assertThat(files.stat(files.parse("/inbox/a.txt"))).isNull();
    }

    @Test
    void aFirstMessageIsOnlyHersAndTheSidePanelOpens() throws Exception {
        PersonaCard mira = persona("Mira", null);
        mira.setFirstMessage("The bar is closed, {{user}}.");
        mira.setAbout("{{char}} runs the bar.");
        mira = cards.save(mira);
        PersonasPart part = part();
        open(part, mira, null);
        ChatView view = part.getChats().getFirst();
        assertThat(text(view)).contains("The bar is closed, ").doesNotContain("first-message", "spicy-talk-mine");
        // not on a page: a grid that is needs a session, which a test has none of
        ChatView loose = new ChatView(mira, view.getChat(), null);
        assertThat(loose.getElement().getOuterHTML()).doesNotContain("spicy-chat-body-side");
        loose.toggleSideForTest();
        assertThat(loose.getElement().getOuterHTML()).as("the divider").contains("spicy-chat-body-side");
        assertThat(text(loose)).contains("Mira runs the bar.").contains("Memories").contains("Summaries").contains("Files");
        view.undoForTest();
        assertThat(view.getShown()).as("her first message stays").hasSize(1);
    }

    @Test
    void aReplyTheUserHasNotSeenIsCounted() throws Exception {
        PersonaCard mira = persona("Mira", null);
        PrivateChat chat = chats.open(mira, profiles.preferred());
        PersonasPart part = part();
        llm.enqueue(MockLLMResponse.text("Hello."));
        chatService.chat(mira.getJoi(), new TurnInput("Hi", null, false, false).in(chat.getConversation()), null).get(30, TimeUnit.SECONDS);
        part.refresh();
        assertThat(html(part)).contains("spicy-tile-unread");
        open(part, mira, null);
        part.refresh();
        assertThat(html(part)).doesNotContain("spicy-tile-unread");
    }

    @Test
    void aPersonaWhoWritesOnHerOwnIsSeenOnThePage() throws Exception {
        PersonaCard mira = persona("Mira", null);
        PersonasPart part = part();
        PrivateChat chat = chats.open(mira, profiles.preferred());
        WakeDialog dialog = new WakeDialog(chat, () -> {
        });
        dialog.create();
        dialog.saveForTest(true, 3, 2);
        assertThat(wakes.settings(chat).on()).as("the shortest is the longer one").isFalse();
        dialog.saveForTest(true, 0.5, 2);
        assertThat(wakes.settings(chat)).extracting(WakeSettings::on, WakeSettings::shortest, WakeSettings::longest).containsExactly(true, 30, 120);

        NotificationsPanel panel = new NotificationsPanel();
        panel.create();
        panel.refresh();
        var written = new NewMessages.NewMessage(chat.getUuid(), "Mira", null, "*waves* The storm is over.", true, System.currentTimeMillis());
        assertThat(notices.notice(written)).as("off until the user wants them").isNull();
        assertThat(panel.getEditor().shown()).hasSize(2);
        panel.getEditor().getEnabledField().setValue(true);
        panel.refresh();
        assertThat(panel.getEditor().getCheckedKeys()).containsExactlyInAnyOrder(MessageNotices.WOKE, MessageNotices.REPLY);

        assertThat(notices.notice(written)).satisfies(notice -> {
            assertThat(notice.title()).isEqualTo("Mira");
            assertThat(notice.body()).isEqualTo("waves The storm is over.");
            assertThat(notice.tag()).isEqualTo(chat.getUuid());
        });

        // what is unread now is on her card
        llm.enqueue(MockLLMResponse.text("*waves* The storm is over."));
        var joi = joiService.find(mira.getJoi().getId());
        chatService.chat(joi, new TurnInput("(Time passed.)", null, false, false, Wakes.KIND).in(chat.getConversation()), null).get(20, TimeUnit.SECONDS);
        until(() -> html(part).contains("spicy-tile-unread"));

        // the click on the notification opens the chat
        part.openChat(chat.getUuid());
        ChatView view = part.getChats().getFirst();
        if (!view.isAttached()) {
            ui.add(view);
        }
        assertThat(text(view)).contains("The storm is over.");
        assertThat(html(part)).doesNotContain("spicy-tile-unread");
        // what she thought of and did not write is not shown
        llm.enqueue(MockLLMResponse.text("").andToolCall("stay_silent", "{}"));
        chatService.chat(joi, new TurnInput("(Time passed.)", null, false, false, Wakes.KIND).in(chat.getConversation()), null).get(20, TimeUnit.SECONDS);
        until(() -> view.getShown().size() == 2 && !view.isWaiting());
        assertThat(StringUtils.countMatches(text(view), "spicy-talk-foot")).isEqualTo(1);
    }

    @Test
    void onAPhoneTheGridOrOneChatHasThePage() throws Exception {
        PersonaCard mira = cards.create("Mira", null);
        PersonasPart part = part();
        part.fit(393);
        assertThat(part.getDock().getMaximizedId()).isEqualTo("browse");
        var layout = part.getDock().getLayout();
        open(part, mira, null);
        String chat = part.getDock().getMaximizedId();
        assertThat(chat).startsWith("chat");
        part.fit(1200);
        assertThat(part.getDock().getMaximizedId()).as("beside each other").isNull();
        part.fit(393);
        assertThat(part.getDock().getMaximizedId()).as("the chat stays").isEqualTo(chat);
        part.getDock().close(chat);
        assertThat(part.getDock().getMaximizedId()).isEqualTo("browse");
        assertThat(part.getDock().getLayout()).as("the layout is that of a wide window").isEqualTo(layout);
    }

    private GroupChatView openGroup(PersonasPart part, GroupChat chat) {
        part.openGroupChat(chat);
        part.getGroupChats().stream().filter(view -> !view.isAttached()).forEach(ui::add);
        return part.getGroupChats().getLast();
    }

    @Test
    void aGroupChatIsMadeTalkedInAndTakenBack() throws Exception {
        keepDownloads();
        PersonaCard mira = persona("Mira", null);
        PersonaCard bram = persona("Bram", null);
        PersonaCard lena = persona("Lena", null);
        GroupChat[] made = new GroupChat[1];
        GroupChatDialog dialog = new GroupChatDialog(new GroupChat(), chat -> made[0] = chat);
        dialog.create();
        dialog.saveForTest();
        dialog.getNameField().setValue("The table");
        dialog.saveForTest();
        assertThat(made[0]).as("it needs a persona").isNull();
        dialog.getPeople().setValue(java.util.Set.of(dialog.getPeople().getListDataView().getItems().filter(card -> card.getId().equals(mira.getId())).findFirst().orElseThrow(),
                dialog.getPeople().getListDataView().getItems().filter(card -> card.getId().equals(bram.getId())).findFirst().orElseThrow()));
        dialog.saveForTest();
        PersonasPart part = part();
        assertThat(html(part)).containsAnyOf("Mira, Bram", "Bram, Mira").contains("The table");
        part.getBrowse().searchForTest("bram");
        assertThat(html(part)).contains("The table").doesNotContain("Lena");
        part.getBrowse().searchForTest("");

        GroupChatView view = openGroup(part, made[0]);
        // the draw takes the first who can, never nobody
        groupDirector.setRandom(() -> 0L);
        File list = pictures.newUploadFile();
        Files.writeString(list.toPath(), "eggs");
        view.attachForTest("list.txt", "text/plain", list);
        llm.enqueue(MockLLMResponse.text("Lena should come. Bram, you?").andToolCall("invite", "{\"name\":\"Lena\"}"),
                MockLLMResponse.text("I'm off.").andToolCall("leave_chat", "{\"reason\":\"tired\"}"), MockLLMResponse.text("").andToolCall("stay_silent", "{}"));
        view.sendForTest("Mira, good evening");
        until(() -> view.getShown().size() >= 8 && !groupTalk.busy(made[0]));
        until(() -> !view.isSpeaking());
        assertThat(text(view)).contains("Mira, good evening", "list.txt", "Lena should come.", "Mira would like to let Lena in.", "I'm off.", "Bram left: tired", "Mira says nothing");
        view.toggleSideForTest();
        assertThat(text(view)).contains("spicy-group-person-gone", "Let someone in");
        assertThat(view.getMessageField().getValue()).isEmpty();

        GroupLine invitation = view.getShown().stream().filter(line -> line.getKind() == GroupLineKind.INVITATION).findFirst().orElseThrow();
        groupTalk.answer(invitation, true);
        assertThat(text(view)).contains("Lena joined");
        assertThat(html(part)).as("the card").containsAnyOf("Mira, Lena", "Lena, Mira");
        view.undoForTest();
        assertThat(view.getMessageField().getValue()).isEqualTo("Mira, good evening");
        assertThat(view.getShown()).hasSize(2);
        assertThat(text(view)).doesNotContain("good evening</", "Lena joined");

        // what is open is there at the next visit
        var state = part.storeState();
        PersonasPart next = part();
        next.restoreState(state);
        assertThat(next.getGroupChats()).singleElement().satisfies(open -> assertThat(open.getChat().getId()).isEqualTo(made[0].getId()));
    }
}
