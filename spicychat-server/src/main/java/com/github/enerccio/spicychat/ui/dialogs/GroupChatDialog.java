package com.github.enerccio.spicychat.ui.dialogs;

import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.DialogFocus;
import com.github.enerccio.llm.commons.ui.widgets.DialogShortcuts;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.GroupChat;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.SpeakerChoice;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PictureService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.ui.widgets.MediumSelect;
import com.github.enerccio.spicychat.ui.widgets.PictureField;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.MultiSelectComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import com.vaadin.flow.component.select.Select;
import com.vaadin.flow.component.textfield.IntegerField;
import com.vaadin.flow.component.textfield.TextField;
import java.util.List;
import java.util.function.Consumer;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** A group chat: its name and picture, who speaks next and how much, and for a new one the personas and who the user is in it. */
@Configurable
public class GroupChatDialog extends Dialog {

    @Autowired
    private Localization loc;
    @Autowired
    private GroupChatService groupChatService;
    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private UserProfileService userProfileService;
    @Autowired
    private PictureService pictureService;
    @Autowired
    private AIService aiService;

    private final GroupChat chat;
    private final Consumer<GroupChat> onSave;
    private String picture;
    private TextField nameField;
    private MultiSelectComboBox<PersonaCard> people;
    private Select<UserProfile> profile;
    private RadioButtonGroup<SpeakerChoice> choice;
    private IntegerField mostLines;
    private Select<AI> model;
    private MediumSelect medium;

    /** @param chat one that is not stored yet is a new one in its group */
    public GroupChatDialog(GroupChat chat, Consumer<GroupChat> onSave) {
        this.chat = chat;
        this.onSave = onSave;
        this.picture = chat.getPicture();
    }

    private boolean isNew() {
        return chat.getId() == null;
    }

    public void create() throws Exception {
        setHeaderTitle(isNew() ? loc.getValue(S_L.LABEL_NEW_GROUP_CHAT) : chat.getName());
        setWidth("min(36em, 95vw)");
        setCloseOnOutsideClick(false);
        nameField = new TextField(loc.getValue(L.LABEL_NAME));
        nameField.setWidthFull();
        nameField.setRequiredIndicatorVisible(true);
        nameField.setValue(StringUtils.defaultString(chat.getName()));
        VerticalLayout content = new VerticalLayout(nameField, new PictureField(picture, chat.getName(), null, uuid -> picture = uuid));
        content.setPadding(false);
        if (isNew()) {
            people = new MultiSelectComboBox<>(loc.getValue(S_L.LABEL_GROUP_PERSONAS));
            people.setItemLabelGenerator(this::name);
            people.setItems(personaCardService.findPersonas());
            people.setWidthFull();
            people.setRequiredIndicatorVisible(true);
            content.add(people);
            List<UserProfile> profiles = userProfileService.findProfiles();
            UserProfile preferred = userProfileService.preferred();
            profile = new Select<>();
            profile.setLabel(loc.getValue(S_L.LABEL_PROFILE));
            profile.setHelperText(loc.getValue(S_L.HELP_GROUP_CHAT_PROFILE));
            profile.setItems(profiles);
            profile.setItemLabelGenerator(UserProfile::getHandle);
            profile.setValue(profiles.stream().filter(one -> one.getId().equals(preferred.getId())).findFirst().orElse(profiles.getFirst()));
            profile.setWidthFull();
            content.add(profile);
        }
        choice = new RadioButtonGroup<>(loc.getValue(S_L.LABEL_WHO_SPEAKS));
        choice.setItems(SpeakerChoice.values());
        choice.setItemLabelGenerator(one -> loc.getValue(one == SpeakerChoice.RULES ? S_L.LABEL_SPEAKER_RULES : S_L.LABEL_SPEAKER_DIRECTOR));
        choice.setHelperText(loc.getValue(S_L.HELP_WHO_SPEAKS));
        choice.setValue(chat.getChoice() == null ? SpeakerChoice.RULES : chat.getChoice());
        mostLines = new IntegerField(loc.getValue(S_L.LABEL_MOST_LINES));
        mostLines.setHelperText(loc.getValue(S_L.HELP_MOST_LINES));
        mostLines.setMin(1);
        mostLines.setMax(20);
        mostLines.setStepButtonsVisible(true);
        mostLines.setValue(chat.linesInARow());
        List<AI> models = List.copyOf(aiService.findAllForUser());
        model = new Select<>();
        model.setLabel(loc.getValue(S_L.LABEL_GROUP_MODEL));
        model.setHelperText(loc.getValue(S_L.HELP_GROUP_MODEL));
        model.setItems(models);
        model.setItemLabelGenerator(ai -> ai == null ? loc.getValue(S_L.LABEL_OWN_MODEL) : ai.getName());
        model.setEmptySelectionAllowed(true);
        model.setEmptySelectionCaption(loc.getValue(S_L.LABEL_OWN_MODEL));
        model.setValue(models.stream().filter(ai -> ai.getId().equals(chat.getModel())).findFirst().orElse(null));
        model.setWidthFull();
        medium = new MediumSelect(chat.getMedium(), chat.getGroup());
        medium.setWidthFull();
        content.add(medium, choice, mostLines, model);
        add(content);
        Button saveButton = new Button(loc.getValue(L.LABEL_SAVE), e -> save());
        saveButton.setThemeName("primary");
        getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> close()), saveButton);
        DialogFocus.onOpen(this, nameField);
        DialogShortcuts.submitWith(saveButton, nameField);
    }

    private String name(PersonaCard card) {
        try {
            return personaCardService.name(card);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void save() {
        if (StringUtils.isBlank(nameField.getValue())) {
            nameField.setErrorMessage(loc.getValue(S_L.ERROR_NAME_MISSING));
            nameField.setInvalid(true);
            return;
        }
        if (isNew() && people.getValue().isEmpty()) {
            people.setErrorMessage(loc.getValue(S_L.ERROR_NOBODY_CHOSEN));
            people.setInvalid(true);
            return;
        }
        if (mostLines.isInvalid() || mostLines.getValue() == null) {
            mostLines.focus();
            return;
        }
        GroupChat stored;
        try {
            String before = chat.getPicture();
            chat.setName(nameField.getValue());
            chat.setChoice(choice.getValue());
            chat.setMostLines(mostLines.getValue());
            chat.setPicture(picture);
            chat.setMedium(medium.getKey());
            chat.setModel(model.getValue() == null ? null : model.getValue().getId());
            if (isNew()) {
                chat.setProfile(profile.getValue());
                stored = groupChatService.create(chat, List.copyOf(people.getValue()));
            } else {
                stored = groupChatService.save(chat);
            }
            pictureService.link(stored, before, picture);
        } catch (IllegalArgumentException e) {
            Notification.warning(e.getMessage());
            return;
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
            return;
        }
        close();
        onSave.accept(stored);
    }

    /** For tests. */
    public TextField getNameField() {
        return nameField;
    }

    public MultiSelectComboBox<PersonaCard> getPeople() {
        return people;
    }

    public RadioButtonGroup<SpeakerChoice> getChoice() {
        return choice;
    }

    /** What Save does, for tests. */
    public void saveForTest() {
        save();
    }

    public MediumSelect getMedium() {
        return medium;
    }
}
