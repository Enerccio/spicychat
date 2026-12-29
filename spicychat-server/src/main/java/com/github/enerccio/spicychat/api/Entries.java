package com.github.enerccio.spicychat.api;

import java.util.Map;
import com.github.enerccio.joi.domain.chat.turn.SaidPart;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.spicychat.api.ApiRecords.TalkEntry;
import com.github.enerccio.spicychat.api.ApiRecords.TalkFile;
import com.github.enerccio.spicychat.api.ApiRecords.TalkReaction;
import com.github.enerccio.spicychat.api.ApiRecords.TalkRequest;
import com.github.enerccio.spicychat.chat.PhotoTools;
import com.github.enerccio.spicychat.chat.VoiceTools;
import com.github.enerccio.spicychat.chat.Reactions;
import com.github.enerccio.spicychat.chat.Requests;
import com.github.enerccio.spicychat.chat.Wakes;
import com.github.enerccio.spicychat.domain.model.GroupLine;
import com.github.enerccio.spicychat.domain.model.GroupLineKind;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

/** What was said in a chat as the bubbles a phone shows, alike for private and group chats. */
public class Entries {

    /**
     * The start of the id of a file in the workspace of a persona, before its path (in a group chat after the uuid of the member); a file the user sent into a
     * group chat has the uuid of its resource. The phone gets it in Base64 for addresses.
     */
    static final String WORKSPACE = "workspace:";
    private static final String ACTION = "action";

    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private JoiService joiService;
    @Autowired
    private ResourceService resourceService;

    /** The bubbles of an exchange: what the user said, and her reply. None for a wake-up she let pass. */
    public List<TalkEntry> of(PrivateChat chat, ChatMessage message) throws Exception {
        List<TalkEntry> entries = new ArrayList<>();
        String id = message.getUuid();
        if (message.getType() == ChatMessageType.LOG) {
            return List.of(new TalkEntry(id, id, "note", null, null, StringUtils.defaultString(message.getInput()), List.of(), List.of(), iso(message.getSentAt()), null, List.of()));
        }
        if (Wakes.onHerOwn(message) && Requests.silent(message)) {
            return entries;
        }
        if (message.getType() == ChatMessageType.USER && (StringUtils.isNotBlank(message.getInput()) || !message.imageUuids().isEmpty() || !message.sentFilePaths().isEmpty())) {
            entries.addAll(user(chat, id + ".user", id, message.shownParts(), message.getSentAt(), list(Reactions.onUsers(message, personaCardService.name(card(message))))));
        }
        PersonaCard card = card(message);
        String only = Requests.silent(message) ? Reactions.ofPersona(message) : null;
        if (only != null) {
            entries.add(reacts(id, personaCardService.name(card), only, message.getSentAt()));
            return entries;
        }
        entries.add(new TalkEntry(id, id, "persona", personaCardService.name(card), card.getPicture(), StringUtils.defaultString(message.getResponse()), List.of(),
                workspace(message.madeFilePaths(), VoiceTools.of(message)), iso(message.getSentAt()), null, list(Reactions.onHers(message, chat.getProfile())), request(message)));
        return entries;
    }

    /** What the user said in a turn that runs. */
    public List<TalkEntry> said(PrivateChat chat, String turn, TurnInput input, Date at) {
        return input.isEvent() ? List.of() : user(chat, turn, null, input.shownParts(), at, List.of());
    }

    /** Each thing the user said or did before she answered; the emojis stand at the last one. */
    private List<TalkEntry> user(PrivateChat chat, String id, String exchange, List<SaidPart> parts, Date at, List<TalkReaction> reactions) {
        List<TalkEntry> entries = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            SaidPart part = parts.get(i);
            entries.add(new TalkEntry(i == 0 ? id : id + "." + i, exchange, part.action() ? ACTION : "user", chat.getProfile().getHandle(), chat.getProfile().getPicture(),
                    StringUtils.defaultString(part.text()), part.images(), workspace(part.files(), Map.of()), iso(at), null, i == parts.size() - 1 ? reactions : List.of()));
        }
        return entries;
    }

    /** The note that somebody answered with an emoji alone. */
    private static TalkEntry reacts(String id, String name, String emoji, Date at) {
        return new TalkEntry(id, id, "note", null, null, name + " reacts with " + emoji, List.of(), List.of(), iso(at), null, List.of());
    }

    static List<TalkReaction> list(List<Reactions.Reaction> reactions) {
        return reactions.stream().map(reaction -> new TalkReaction(reaction.name(), reaction.emoji(), reaction.mine())).toList();
    }

    public TalkEntry of(GroupLine line) throws Exception {
        String id = line.getUuid();
        if (line.getKind() == GroupLineKind.SILENT && line.getReaction() != null) {
            return reacts(id, line.getName(), line.getReaction(), line.getSentAt());
        }
        List<TalkFile> files = new ArrayList<>();
        String name = line.getName();
        String picture = null;
        String kind = line.getKind().name().toLowerCase(Locale.ROOT);
        String text = line.getText();
        switch (line.getKind()) {
            case USER -> {
                if (line.getShown() != null) {
                    kind = ACTION;
                    text = line.getShown();
                }
                name = line.getChat().getProfile().getHandle();
                picture = line.getChat().getProfile().getPicture();
                for (String uuid : line.getFiles()) {
                    Resource resource = resourceService.findForUser(uuid);
                    if (resource != null) {
                        files.add(new TalkFile(Base64.getUrlEncoder().withoutPadding().encodeToString(uuid.getBytes(StandardCharsets.UTF_8)), resource.getOriginalName(), false, null));
                    }
                }
            }
            case PERSONA -> {
                picture = line.getMember() == null ? null : card(line.getMember()).getPicture();
                if (line.getMessage() != null) {
                    // each member has files of their own: the id says whose
                    Map<String, String> voices = VoiceTools.of(line.getMessage());
                    line.getMessage().madeFilePaths().forEach(path -> files.add(new TalkFile(encoded(line.getMember().getUuid() + path), name(path), PhotoTools.isPicture(path), voices.get(path))));
                }
            }
            default -> {
            }
        }
        return new TalkEntry(id, id, kind, name, picture, StringUtils.defaultString(text), line.getImages(), files,
                iso(line.getSentAt()), line.getAccepted(), list(Reactions.on(line)), request(line.getMessage()));
    }

    private static TalkRequest request(ChatMessage message) {
        Requests.Asked asked = Requests.of(message);
        return asked == null ? null : new TalkRequest(asked.shown(), asked.answer().name().toLowerCase(Locale.ROOT), asked.field(), asked.action(), asked.actionName(), asked.values());
    }

    PersonaCard card(GroupMember member) throws Exception {
        return personaCardService.of(joiService.find(member.getConversation().getJoi().getId()));
    }

    private PersonaCard card(ChatMessage message) throws Exception {
        return personaCardService.of(joiService.find(message.getJoi().getId()));
    }

    private static List<TalkFile> workspace(List<String> paths, Map<String, String> voices) {
        return paths.stream().map(path -> new TalkFile(encoded(path), name(path), PhotoTools.isPicture(path), voices.get(path))).toList();
    }

    private static String name(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** As it stands in an address. */
    private static String encoded(String path) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString((WORKSPACE + path).getBytes(StandardCharsets.UTF_8));
    }

    static String iso(Date date) {
        return date == null ? null : date.toInstant().toString();
    }
}
