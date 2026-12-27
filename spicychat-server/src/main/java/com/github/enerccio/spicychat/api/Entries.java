package com.github.enerccio.spicychat.api;

import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.spicychat.api.ApiRecords.TalkEntry;
import com.github.enerccio.spicychat.api.ApiRecords.TalkFile;
import com.github.enerccio.spicychat.api.ApiRecords.TalkReaction;
import com.github.enerccio.spicychat.chat.PhotoTools;
import com.github.enerccio.spicychat.chat.Reactions;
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
        if (Wakes.KIND.equals(message.getEventKind()) && StringUtils.isBlank(message.getResponse()) && message.madeFilePaths().isEmpty()) {
            return entries;
        }
        if (message.getType() == ChatMessageType.USER && (StringUtils.isNotBlank(message.getInput()) || !message.imageUuids().isEmpty() || !message.sentFilePaths().isEmpty())) {
            entries.add(user(chat, id + ".user", id, message.getInput(), message.imageUuids(), message.sentFilePaths(), message.getSentAt(),
                    list(Reactions.onUsers(message, personaCardService.name(card(message))))));
        }
        PersonaCard card = card(message);
        String only = StringUtils.isBlank(message.getResponse()) && message.madeFilePaths().isEmpty() ? Reactions.ofPersona(message) : null;
        if (only != null) {
            entries.add(reacts(id, personaCardService.name(card), only, message.getSentAt()));
            return entries;
        }
        entries.add(new TalkEntry(id, id, "persona", personaCardService.name(card), card.getPicture(), StringUtils.defaultString(message.getResponse()), List.of(),
                workspace(message.madeFilePaths()), iso(message.getSentAt()), null, list(Reactions.onHers(message, chat.getProfile()))));
        return entries;
    }

    /** What the user said in a turn that runs. */
    public TalkEntry said(PrivateChat chat, String turn, TurnInput input, Date at) {
        return input.isEvent() ? null : user(chat, turn, null, input.text(), input.images(), input.files(), at, List.of());
    }

    private TalkEntry user(PrivateChat chat, String id, String exchange, String text, List<String> images, List<String> files, Date at,
                           List<TalkReaction> reactions) {
        return new TalkEntry(id, exchange, "user", chat.getProfile().getHandle(), chat.getProfile().getPicture(), StringUtils.defaultString(text), images, workspace(files), iso(at), null, reactions);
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
        switch (line.getKind()) {
            case USER -> {
                name = line.getChat().getProfile().getHandle();
                picture = line.getChat().getProfile().getPicture();
                for (String uuid : line.getFiles()) {
                    Resource resource = resourceService.findForUser(uuid);
                    if (resource != null) {
                        files.add(new TalkFile(Base64.getUrlEncoder().withoutPadding().encodeToString(uuid.getBytes(StandardCharsets.UTF_8)), resource.getOriginalName(), false));
                    }
                }
            }
            case PERSONA -> {
                picture = line.getMember() == null ? null : card(line.getMember()).getPicture();
                if (line.getMessage() != null) {
                    // each member has files of their own: the id says whose
                    line.getMessage().madeFilePaths().forEach(path -> files.add(new TalkFile(encoded(line.getMember().getUuid() + path), name(path), PhotoTools.isPicture(path))));
                }
            }
            default -> {
            }
        }
        return new TalkEntry(id, id, line.getKind().name().toLowerCase(Locale.ROOT), name, picture, StringUtils.defaultString(line.getText()), line.getImages(), files,
                iso(line.getSentAt()), line.getAccepted(), list(Reactions.on(line)));
    }

    PersonaCard card(GroupMember member) throws Exception {
        return personaCardService.of(joiService.find(member.getConversation().getJoi().getId()));
    }

    private PersonaCard card(ChatMessage message) throws Exception {
        return personaCardService.of(joiService.find(message.getJoi().getId()));
    }

    private static List<TalkFile> workspace(List<String> paths) {
        return paths.stream().map(path -> new TalkFile(encoded(path), name(path), PhotoTools.isPicture(path))).toList();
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
