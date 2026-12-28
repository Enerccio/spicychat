package com.github.enerccio.spicychat.domain.service.impl;

import com.github.enerccio.spicychat.chat.Requests;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatImageService;
import com.github.enerccio.joi.domain.service.ConversationService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.SummarizerService;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.llm.commons.utils.AppClock;
import com.github.enerccio.spicychat.chat.CategoryStore;
import com.github.enerccio.spicychat.chat.Elsewhere;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.repository.GroupChatRepository;
import com.github.enerccio.spicychat.domain.repository.GroupLineRepository;
import com.github.enerccio.spicychat.domain.repository.GroupMemberRepository;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PersonaLoreService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

public class GroupChatServiceImpl extends ExtendableServiceImpl<GroupChat, GroupChatRepository> implements GroupChatService {

    private static final Set<GroupLineKind> COMING = Set.of(GroupLineKind.JOINED, GroupLineKind.LEFT);
    private static final Set<GroupLineKind> SPEAKING = Set.of(GroupLineKind.PERSONA, GroupLineKind.SILENT);

    @Autowired
    private GroupMemberRepository groupMemberRepository;
    @Autowired
    private GroupLineRepository groupLineRepository;
    @Autowired
    @Lazy
    private PersonaCardService personaCardService;
    @Autowired
    @Lazy
    private PersonaGroupService personaGroupService;
    @Autowired
    private ConversationService conversationService;
    @Autowired
    private JoiService joiService;
    @Autowired
    @Lazy
    private ChatService chatService;
    @Autowired
    @Lazy
    private SummarizerService summarizerService;
    @Autowired
    private ChatImageService chatImageService;
    @Autowired
    private ResourceService resourceService;
    @Autowired
    @Lazy
    private Elsewhere elsewhere;
    @Autowired
    private PersonaLoreService personaLoreService;
    @Autowired
    private CategoryStore categoryStore;
    @Autowired
    @Lazy
    private GroupChatService self;

    @Override
    @CommonTx
    public GroupChat save(GroupChat chat) throws Exception {
        String name = StringUtils.strip(chat.getName());
        if (StringUtils.isEmpty(name)) {
            throw new IllegalArgumentException("A group chat needs a name");
        }
        chat.setName(StringUtils.abbreviate(name, 255));
        if (chat.getMostLines() != null && (chat.getMostLines() < 1 || chat.getMostLines() > 20)) {
            throw new IllegalArgumentException("From 1 to 20 lines in a row");
        }
        if (chat.getGroup() != null && personaGroupService.findForUser(chat.getGroup().getUuid()) == null) {
            throw new IllegalArgumentException("The group does not exist");
        }
        GroupChat stored = chat.getId() == null ? null : getRepository().find(chat.getId());
        if (stored != null && stored != chat) {
            // a dialog may have been open for long: these go on without it
            chat.setReadAt(stored.getReadAt());
            chat.setWakes(stored.getWakes());
            chat.setWakesAt(stored.getWakesAt());
        }
        return super.save(chat);
    }

    @Override
    @CommonTx
    public GroupChat create(GroupChat chat, List<PersonaCard> personas) throws Exception {
        if (personas.isEmpty()) {
            throw new IllegalArgumentException("A group chat needs a persona");
        }
        chat.setReadAt(AppClock.now());
        GroupChat stored = save(chat);
        for (PersonaCard card : personas) {
            GroupLine line = join(stored, card);
            if (line != null) {
                line.setStart(true);
                groupLineRepository.save(line);
            }
        }
        return stored;
    }

    @Override
    @CommonTxReadOnly
    public List<GroupChat> findChats() throws Exception {
        return getRepository().findAllOf(currentUser);
    }

    @Override
    @CommonTxReadOnly
    public List<GroupChat> findIn(PersonaGroup group) throws Exception {
        Long id = group == null ? null : group.getId();
        // one whose group was deleted is at the top
        return findChats().stream().filter(chat -> Objects.equals(chat.getGroup() == null || chat.getGroup().isDeleted() ? null : chat.getGroup().getId(), id)).toList();
    }

    private GroupChat mine(GroupChat chat) throws Exception {
        GroupChat stored = findForUser(chat.getUuid());
        if (stored == null) {
            throw new IllegalArgumentException("The group chat does not exist");
        }
        return stored;
    }

    private GroupMember mine(GroupMember member) throws Exception {
        mine(member.getChat());
        return groupMemberRepository.find(member.getId());
    }

    private GroupLine mine(GroupLine line) throws Exception {
        GroupLine stored = groupLineRepository.find(line.getId());
        mine(stored.getChat());
        return stored;
    }

    @Override
    @CommonTx
    public GroupChat move(GroupChat chat, PersonaGroup group) throws Exception {
        GroupChat stored = mine(chat);
        stored.setGroup(group);
        return save(stored);
    }

    @Override
    @CommonTxReadOnly
    public List<GroupMember> members(GroupChat chat) throws Exception {
        return groupMemberRepository.findAllOf(chat);
    }

    @Override
    @CommonTxReadOnly
    public List<GroupMember> present(GroupChat chat) throws Exception {
        return members(chat).stream().filter(GroupMember::isPresent).toList();
    }

    @Override
    @CommonTxReadOnly
    public GroupMember of(Conversation conversation) throws Exception {
        return conversation == null || !KIND.equals(conversation.getKind()) ? null : groupMemberRepository.findOf(conversation);
    }

    @Override
    @CommonTxReadOnly
    public List<GroupMember> findAllOf(Joi joi) throws Exception {
        return groupMemberRepository.findAllOf(joi);
    }

    @Override
    @CommonTxReadOnly
    public String name(GroupMember member) throws Exception {
        return joiService.name(joiService.find(member.getConversation().getJoi().getId()));
    }

    private GroupLine line(GroupChat chat, GroupLineKind kind, GroupMember member) throws Exception {
        GroupLine line = new GroupLine();
        line.setChat(chat);
        line.setOwner(chat.getOwner());
        line.setKind(kind);
        line.setMember(member);
        line.setName(member == null ? chat.getProfile().getName() : name(member));
        line.setSentAt(AppClock.now());
        return line;
    }

    @Override
    @CommonTx
    public GroupLine join(GroupChat chat, PersonaCard card) throws Exception {
        GroupChat stored = mine(chat);
        PersonaCard persona = personaCardService.findForUser(card.getUuid());
        if (persona == null) {
            throw new IllegalArgumentException("The persona does not exist");
        }
        List<GroupMember> members = members(stored);
        GroupMember member = members.stream().filter(other -> other.getConversation().getJoi().getId().equals(persona.getJoi().getId())).findFirst().orElse(null);
        if (member != null && member.isPresent()) {
            return null;
        }
        if (members.stream().filter(GroupMember::isPresent).count() >= MOST_MEMBERS) {
            throw new IllegalArgumentException("At most " + MOST_MEMBERS + " personas are in a group chat");
        }
        if (member == null) {
            member = new GroupMember();
            member.setOwner(stored.getOwner());
            member.setChat(stored);
            member.setConversation(conversationService.create(persona.getJoi(), KIND));
        }
        member.setPresent(true);
        member = groupMemberRepository.save(member);
        return groupLineRepository.save(line(stored, GroupLineKind.JOINED, member));
    }

    @Override
    @CommonTx
    public GroupLine leave(GroupMember member, String reason) throws Exception {
        GroupMember stored = mine(member);
        if (!stored.isPresent()) {
            return null;
        }
        stored.setPresent(false);
        stored = groupMemberRepository.save(stored);
        GroupLine line = line(stored.getChat(), GroupLineKind.LEFT, stored);
        line.setText(StringUtils.trimToNull(reason));
        return groupLineRepository.save(line);
    }

    @Override
    @CommonTx
    public GroupLine invite(GroupMember member, PersonaCard card) throws Exception {
        GroupMember stored = mine(member);
        GroupLine line = line(stored.getChat(), GroupLineKind.INVITATION, stored);
        line.setInvited(card.getUuid());
        line.setText(personaCardService.name(card));
        return groupLineRepository.save(line);
    }

    @Override
    @CommonTx
    public GroupLine answer(GroupLine invitation, boolean accepted) throws Exception {
        GroupLine stored = mine(invitation);
        if (stored.getKind() != GroupLineKind.INVITATION || stored.getAccepted() != null) {
            return null;
        }
        PersonaCard card = accepted ? personaCardService.findForUser(stored.getInvited()) : null;
        stored.setAccepted(accepted);
        groupLineRepository.save(stored);
        return card == null ? null : join(stored.getChat(), card);
    }

    @Override
    @CommonTx
    public GroupLine act(GroupChat chat, String note, String told, String shown) throws Exception {
        GroupLine line = line(mine(chat), GroupLineKind.USER, null);
        line.setNote(note);
        line.setText(StringUtils.strip(told));
        line.setShown(shown);
        return groupLineRepository.save(line);
    }

    @Override
    @CommonTx
    public GroupLine say(GroupChat chat, String note, String text, List<String> images, List<SentFile> files) throws Exception {
        GroupChat stored = mine(chat);
        List<String> checked = images.isEmpty() ? List.of() : chatImageService.check(images);
        GroupLine line = line(stored, GroupLineKind.USER, null);
        line.setNote(note);
        line.setText(StringUtils.strip(text));
        line.setImages(checked);
        line = groupLineRepository.save(line);
        for (String image : checked) {
            resourceService.link(resourceService.findForUser(image), GroupLine.class, line.getId());
        }
        List<String> kept = new ArrayList<>();
        for (SentFile file : files) {
            kept.add(resourceService.saveFile(file.file(), file.name(), file.mimeType(), GroupLine.class, line.getId()).getUuid());
        }
        if (!kept.isEmpty()) {
            line.setFiles(kept);
            line = groupLineRepository.save(line);
        }
        return line;
    }

    @Override
    @CommonTx
    public GroupLine said(GroupMember member, ChatMessage message, long heard, boolean woke) throws Exception {
        GroupMember stored = mine(member);
        boolean silent = Requests.silent(message);
        GroupLine line = line(stored.getChat(), silent ? GroupLineKind.SILENT : GroupLineKind.PERSONA, stored);
        line.setMessage(message);
        line.setText(StringUtils.strip(message.getResponse()));
        line.setHeard(heard);
        line.setWoke(woke ? true : null);
        return groupLineRepository.save(line);
    }

    @Override
    @CommonTxReadOnly
    public List<GroupLine> findLatest(GroupChat chat, int limit) throws Exception {
        return groupLineRepository.findLatest(chat, limit);
    }

    @Override
    @CommonTxReadOnly
    public List<GroupLine> findBefore(GroupLine line, int limit) throws Exception {
        return groupLineRepository.findBefore(line.getChat(), line.getId(), limit);
    }

    @Override
    @CommonTxReadOnly
    public List<GroupLine> findAfter(GroupLine line) throws Exception {
        return groupLineRepository.findAfter(line.getChat(), line.getId());
    }

    @Override
    @CommonTxReadOnly
    public GroupLine findLine(GroupChat chat, String uuid) throws Exception {
        return groupLineRepository.findLine(chat, uuid);
    }

    @Override
    @CommonTxReadOnly
    public boolean sentIn(GroupChat chat, String resource) throws Exception {
        return groupLineRepository.findAll(chat, GroupLineKind.USER).stream().anyMatch(line -> line.getFiles().contains(resource));
    }

    @Override
    @CommonTxReadOnly
    public GroupLine findLastOfUser(GroupChat chat) throws Exception {
        return groupLineRepository.findLast(chat, GroupLineKind.USER);
    }

    @Override
    @CommonTxReadOnly
    public List<GroupLine> unheard(GroupMember member) throws Exception {
        GroupLine came = groupLineRepository.findLast(member, COMING);
        GroupLine spoke = groupLineRepository.findLast(member, SPEAKING);
        long from = came == null ? 0 : came.getId();
        // what was said while she wrote her last line is news to her; what was said while she was away is not told
        if (spoke != null && spoke.getHeard() != null) {
            from = Math.max(from, spoke.getHeard());
        }
        List<GroupLine> lines = new ArrayList<>();
        if (came != null && !Boolean.TRUE.equals(came.getStart()) && (spoke == null || spoke.getId() < came.getId())) {
            // she just came in
            lines.add(came);
        }
        for (GroupLine line : groupLineRepository.findAfter(member.getChat(), from)) {
            boolean hers = line.getMember() != null && line.getMember().getId().equals(member.getId());
            if (!hers && (line.getKind() != GroupLineKind.SILENT || line.getReaction() != null) && !Boolean.TRUE.equals(line.getStart())) {
                lines.add(line);
            }
        }
        return lines;
    }

    @Override
    @CommonTx
    public void seen(GroupChat chat) throws Exception {
        GroupChat stored = findForUser(chat.getUuid());
        if (stored != null) {
            stored.setReadAt(AppClock.now());
            saveWithoutModification(stored);
        }
    }

    @Override
    @CommonTxReadOnly
    public Map<Long, Long> countUnread() throws Exception {
        return getRepository().countUnread(currentUser);
    }

    @Override
    public int countAfter(GroupLine line) throws Exception {
        return findAfter(line).size();
    }

    @Override
    public List<GroupLine> rollBackTo(GroupLine line) throws Exception {
        return takeBack(line.getChat(), findAfter(mine(line)));
    }

    @Override
    public List<GroupLine> undo(GroupChat chat) throws Exception {
        GroupLine last = findLastOfUser(mine(chat));
        return last == null ? List.of() : takeBack(last);
    }

    @Override
    public List<GroupLine> takeBack(GroupLine first) throws Exception {
        GroupLine line = mine(first);
        List<GroupLine> gone = new ArrayList<>(List.of(line));
        gone.addAll(findAfter(line));
        return takeBack(line.getChat(), gone);
    }

    /** The lines are the end of the chat, so what a persona was told of them she was told in a turn that is among them. */
    private List<GroupLine> takeBack(GroupChat chat, List<GroupLine> gone) throws Exception {
        for (GroupMember member : members(chat)) {
            if (chatService.busy(member.getConversation().getJoi(), member.getConversation())) {
                throw new IllegalStateException("Someone answers in this chat");
            }
        }
        Map<Long, GroupLine> first = new LinkedHashMap<>();
        for (GroupLine line : gone) {
            if (line.getMessage() != null && !line.getMessage().isDeleted()) {
                first.putIfAbsent(line.getMember().getId(), line);
            }
        }
        for (GroupLine line : first.values()) {
            Joi joi = joiService.find(line.getMember().getConversation().getJoi().getId());
            List<ChatMessage> messages = summarizerService.takeBack(joi, line.getMessage());
            personaLoreService.takeBack(joi, messages);
            categoryStore.takeBack(messages);
            elsewhere.forget(joi);
        }
        // not in one transaction with the above: a summary that is stored meanwhile waits for it and would hold the database
        self.deleteLines(gone);
        return gone;
    }

    @Override
    @CommonTx
    public void deleteLines(List<GroupLine> gone) throws Exception {
        Map<Long, GroupMember> moved = new LinkedHashMap<>();
        for (GroupLine line : gone) {
            GroupLine stored = groupLineRepository.find(line.getId());
            groupLineRepository.delete(stored, false);
            GroupLine reacted = stored.getReactedTo() == null ? null : groupLineRepository.findLine(stored.getChat(), stored.getReactedTo());
            if (reacted != null) {
                reacted.react(reacted.reactions().stream().filter(reaction -> !reaction.line().equals(stored.getUuid())).toList());
                groupLineRepository.save(reacted);
            }
            List<String> resources = new ArrayList<>(stored.getImages());
            resources.addAll(stored.getFiles());
            if (!resources.isEmpty()) {
                resourceService.softDelete(resources);
            }
            if (COMING.contains(stored.getKind())) {
                moved.put(stored.getMember().getId(), stored.getMember());
            }
        }
        for (GroupMember member : moved.values()) {
            GroupLine came = groupLineRepository.findLast(member, COMING);
            GroupMember stored = groupMemberRepository.find(member.getId());
            stored.setPresent(came != null && came.getKind() == GroupLineKind.JOINED);
            groupMemberRepository.save(stored);
        }
    }

    @Override
    @CommonTx
    public GroupLine react(GroupLine hers, GroupLine to, String emoji) throws Exception {
        GroupLine line = mine(hers);
        GroupLine target = mine(to);
        line.setReaction(emoji);
        line.setReactedTo(target.getUuid());
        List<GroupLine.Reaction> reactions = new ArrayList<>(target.reactions());
        reactions.add(new GroupLine.Reaction(line.getUuid(), line.getName(), emoji));
        target.react(reactions);
        groupLineRepository.save(target);
        return groupLineRepository.save(line);
    }

    @Override
    @CommonTx
    public void deleteChat(GroupChat chat) throws Exception {
        GroupChat stored = mine(chat);
        List<String> resources = new ArrayList<>();
        for (GroupLine line : groupLineRepository.findAfter(stored, 0)) {
            resources.addAll(line.getImages());
            resources.addAll(line.getFiles());
        }
        if (!resources.isEmpty()) {
            resourceService.softDelete(resources);
        }
        for (GroupMember member : members(stored)) {
            chatService.stop(member.getConversation().getJoi(), member.getConversation());
            conversationService.delete(member.getConversation(), false);
            elsewhere.forget(member.getConversation().getJoi());
        }
        delete(stored, false);
    }

    @Override
    @CommonTx
    public void deleteOf(UserProfile profile) throws Exception {
        for (GroupChat chat : findChats()) {
            if (chat.getProfile().getId().equals(profile.getId())) {
                deleteChat(chat);
            }
        }
    }
}
