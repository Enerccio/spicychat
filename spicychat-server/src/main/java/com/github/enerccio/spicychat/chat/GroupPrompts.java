package com.github.enerccio.spicychat.chat;

import java.util.Map;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.templates.GroupNoteTemplateData;
import com.github.enerccio.spicychat.domain.templates.GroupTurnTemplateData;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/** What a persona is told in a group chat: who is there, and what was said since she last had the word. */
public class GroupPrompts {

    private static final int BLURB = 300;

    @Autowired
    @Lazy
    private GroupChatService groupChatService;
    @Autowired
    @Lazy
    private PersonaCardService personaCardService;
    @Autowired
    @Lazy
    private PersonaGroupService personaGroupService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private JoiService joiService;
    @Autowired
    private CardTexts cardTexts;
    @Autowired
    @Lazy
    private Reactions reactions;

    /** The group whose world she is in: her own when it is inside that of the chat, else the chat's; hers when the chat has none. */
    public PersonaGroup worldOf(GroupMember member, PersonaCard card) throws Exception {
        PersonaGroup of = member.getChat().getGroup();
        if (of == null || of.isDeleted() || personaGroupService.chain(card.getGroup()).stream().anyMatch(above -> above.getId().equals(of.getId()))) {
            return card.getGroup();
        }
        return of;
    }

    /** The others who are or were there, a line each with what one sees of them; null when there are none. */
    public String company(GroupMember member) throws Exception {
        List<String> lines = new ArrayList<>();
        for (GroupMember other : groupChatService.members(member.getChat())) {
            if (!other.getId().equals(member.getId())) {
                lines.add("- " + blurb(other, false));
            }
        }
        return lines.isEmpty() ? null : String.join("\n", lines);
    }

    /** One persona in a line. @param inside whether it is for the one who directs the chat, and tells who she is; else only what everyone sees */
    String blurb(GroupMember member, boolean inside) throws Exception {
        Joi joi = joiService.find(member.getConversation().getJoi().getId());
        PersonaCard card = personaCardService.of(joi);
        String user = member.getChat().getProfile().getName();
        String text = cardTexts.render(inside ? card.getAbout() : card.getLooks(), joi, user);
        return joiService.name(joi) + (card.getAge() == null ? "" : ", " + card.getAge()) + (text == null ? "" : ": " + StringUtils.abbreviate(StringUtils.normalizeSpace(text), BLURB));
    }

    /** What she is told of the lines, which are those she has not heard ({@code GroupChatService.unheard}). @param wake what she is told when she writes on her own, else null */
    public String turn(Joi joi, GroupMember member, List<GroupLine> lines, String wake) throws Exception {
        GroupTurnTemplateData data = new GroupTurnTemplateData();
        data.talkingTo(member.getChat().getProfile().getName());
        data.setLines(StringUtils.trimToNull(text(joi, member, lines)));
        data.setWake(wake);
        return personaService.render(joi, SpicyPromptField.GROUP_TURN, data).strip();
    }

    /** The lines as text, a line each with the name before it. @param member who reads it, null for the one who directs the chat */
    String text(Joi joi, GroupMember member, List<GroupLine> lines) throws Exception {
        List<String> texts = new ArrayList<>();
        for (GroupLine line : lines) {
            switch (line.getKind()) {
                case USER, PERSONA -> {
                    if (line.getNote() != null) {
                        texts.add(line.getNote());
                    }
                    if (line.getKind() == GroupLineKind.USER && line.getShown() != null && StringUtils.isBlank(line.getText())) {
                        // a click, which the note tells
                        continue;
                    }
                    // what the user did is told as its template has it, not as their words
                    StringBuilder text = new StringBuilder(line.getShown() == null ? line.getName() + ":" : "")
                            .append(StringUtils.isBlank(line.getText()) ? "" : " " + line.getText());
                    // the files are named by the core, with where they are in her workspace
                    text.append(" [sent an image]".repeat(line.getImages().size()));
                    List<String> photos = PhotoTools.descriptions(line.getMessage());
                    photos.forEach(photo -> text.append(" [sent a photo of herself").append(photo.isEmpty() ? "" : ": " + photo).append(']'));
                    Map<String, String> voices = VoiceTools.of(line.getMessage());
                    voices.values().forEach(said -> text.append(" [in a voice message:] ").append(StringUtils.normalizeSpace(said)));
                    if (line.getMessage() != null && line.getMessage().madeFilePaths().size() > photos.size() + voices.size()) {
                        text.append(" [gave ").append(line.getChat().getProfile().getName()).append(" a file]");
                    }
                    Requests.Asked asked = Requests.of(line.getMessage());
                    if (asked != null) {
                        text.append(" [asks ").append(line.getChat().getProfile().getName()).append(": ").append(StringUtils.normalizeSpace(asked.shown())).append(']');
                    }
                    texts.add(text.toString().strip());
                    reaction(joi, member, line, texts);
                }
                case JOINED, LEFT, INVITATION -> texts.add(note(joi, member, line));
                // that she said nothing the others are not told
                case SILENT -> reaction(joi, member, line, texts);
            }
        }
        return String.join("\n", texts);
    }

    /** The message she tagged with an emoji in the turn of the line. */
    private void reaction(Joi joi, GroupMember member, GroupLine line, List<String> texts) throws Exception {
        GroupLine to = line.getReactedTo() == null ? null : groupChatService.findLine(line.getChat(), line.getReactedTo());
        if (to != null) {
            boolean readers = member != null && to.getMember() != null && to.getMember().getId().equals(member.getId());
            texts.add(reactions.note(joi, line.getName(), false, line.getReaction(), readers ? null : to.getName(), to.getText()));
        }
    }

    private String note(Joi joi, GroupMember member, GroupLine line) throws Exception {
        GroupNoteTemplateData data = new GroupNoteTemplateData();
        data.talkingTo(line.getChat().getProfile().getName());
        data.setWho(line.getName());
        data.setSelf(member != null && line.getMember() != null && line.getMember().getId().equals(member.getId()) ? "yes" : null);
        switch (line.getKind()) {
            case JOINED -> data.setJoined("yes");
            case LEFT -> {
                data.setLeft("yes");
                data.setReason(StringUtils.trimToNull(line.getText()));
            }
            default -> data.setInvites(line.getText());
        }
        return personaService.render(joi, SpicyPromptField.GROUP_NOTE, data).strip();
    }
}
