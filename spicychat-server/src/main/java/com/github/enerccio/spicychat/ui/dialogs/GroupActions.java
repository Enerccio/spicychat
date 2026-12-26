package com.github.enerccio.spicychat.ui.dialogs;

import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.dialogs.ConfirmDialog;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.domain.model.GroupChat;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.loc.S_L;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.radiobutton.RadioButtonGroup;
import java.util.function.BiConsumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** What the user does with groups and personas from the grid: moving and deleting, with the questions each asks. */
@Configurable
public class GroupActions {

    @Autowired
    private Localization loc;
    @Autowired
    private PersonaGroupService personaGroupService;
    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private GroupChatService groupChatService;
    @Autowired
    private GroupTalk groupTalk;

    /**
     * Deletes the group. An empty one asks once; otherwise the user chooses between moving its content up (the default) and deleting all of
     * it, which asks again with the numbers.
     */
    public void delete(PersonaGroup group, Runnable done) {
        try {
            PersonaGroupService.Content content = personaGroupService.content(group);
            if (content.isEmpty()) {
                ConfirmDialog.show(String.format(loc.getValue(S_L.MSG_CONFIRM_DELETE_GROUP), escape(group.getName())), () -> run(() -> personaGroupService.ungroup(group), done));
                return;
            }
            Dialog dialog = new Dialog();
            dialog.setHeaderTitle(loc.getValue(S_L.LABEL_DELETE_GROUP));
            dialog.setWidth("min(30em, 95vw)");
            RadioButtonGroup<Boolean> choice = new RadioButtonGroup<>();
            choice.setItems(false, true);
            choice.setItemLabelGenerator(all -> loc.getValue(all ? S_L.LABEL_DELETE_GROUP_CONTENT : S_L.LABEL_MOVE_GROUP_CONTENT_UP));
            choice.setValue(false);
            VerticalLayout layout = new VerticalLayout(new Span(String.format(loc.getValue(S_L.MSG_GROUP_CONTENT), group.getName(), content.personas(), content.chats(), content.groups())), choice);
            layout.setPadding(false);
            dialog.add(layout);
            Button deleteButton = new Button(loc.getValue(L.LABEL_DELETE), e -> {
                dialog.close();
                if (choice.getValue()) {
                    ConfirmDialog.show(String.format(loc.getValue(S_L.MSG_CONFIRM_DELETE_GROUP_CONTENT), content.personas(), content.chats(), content.groups()),
                            () -> run(() -> personaGroupService.deleteWithContent(group), done));
                } else {
                    run(() -> personaGroupService.ungroup(group), done);
                }
            });
            deleteButton.setThemeName("error primary");
            dialog.getFooter().add(new Button(loc.getValue(L.LABEL_CANCEL), e -> dialog.close()), deleteButton);
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    public void delete(PersonaCard card, Runnable done) {
        try {
            ConfirmDialog.show(String.format(loc.getValue(S_L.MSG_CONFIRM_DELETE_PERSONA), escape(personaCardService.name(card))),
                    () -> run(() -> personaCardService.deletePersona(card), done));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    public void move(PersonaGroup group, Runnable done) {
        openMove(group.getName(), group, group.getParent(), true, (target, worldTime) -> run(() -> personaGroupService.move(group, target, worldTime), done));
    }

    public void move(PersonaCard card, Runnable done) {
        try {
            openMove(personaCardService.name(card), null, card.getGroup(), false, (target, worldTime) -> run(() -> personaCardService.move(card, target, worldTime), done));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    public void delete(GroupChat chat, Runnable done) {
        ConfirmDialog.show(String.format(loc.getValue(S_L.MSG_CONFIRM_DELETE_GROUP_CHAT), escape(chat.getName())), () -> run(() -> {
            groupTalk.stop(chat);
            groupChatService.deleteChat(chat);
        }, done));
    }

    public void move(GroupChat chat, Runnable done) {
        try {
            MoveDialog dialog = new MoveDialog(chat.getName(), null, chat.getGroup(), false, (target, _) -> run(() -> groupChatService.move(chat, target), done)).ofChat();
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void openMove(String name, PersonaGroup except, PersonaGroup current, boolean group, BiConsumer<PersonaGroup, Boolean> move) {
        try {
            MoveDialog dialog = new MoveDialog(name, except, current, group, move);
            dialog.create();
            dialog.open();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** The question of a {@link ConfirmDialog} is HTML. */
    private static String escape(String name) {
        return org.apache.commons.text.StringEscapeUtils.escapeHtml4(name);
    }

    private interface Action {
        void run() throws Exception;
    }

    private void run(Action action, Runnable done) {
        try {
            action.run();
            done.run();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }
}
