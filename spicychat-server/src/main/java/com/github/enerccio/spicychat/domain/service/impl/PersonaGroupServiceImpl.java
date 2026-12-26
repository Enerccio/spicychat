package com.github.enerccio.spicychat.domain.service.impl;

import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.spicychat.domain.model.GroupChat;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.repository.PersonaGroupRepository;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.world.World;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

public class PersonaGroupServiceImpl extends ExtendableServiceImpl<PersonaGroup, PersonaGroupRepository> implements PersonaGroupService {

    private static final Comparator<PersonaGroup> ORDER = Comparator.comparingInt(PersonaGroup::getSortOrder).thenComparing(PersonaGroup::getId);

    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private GroupChatService groupChatService;

    @Override
    @CommonTx
    public PersonaGroup save(PersonaGroup group) throws Exception {
        String name = StringUtils.strip(group.getName());
        if (StringUtils.isEmpty(name)) {
            throw new IllegalArgumentException("A group needs a name");
        }
        group.setName(StringUtils.abbreviate(name, 255));
        PersonaGroup parent = mine(group.getParent());
        if (group.getParent() != null && parent == null) {
            throw new IllegalArgumentException("The group above does not exist");
        }
        if (group.getId() != null && chain(parent).stream().anyMatch(above -> above.getId().equals(group.getId()))) {
            throw new CycleException();
        }
        group.setParent(parent);
        return super.save(group);
    }

    /** The group as stored when it is the user's, else null. */
    private PersonaGroup mine(PersonaGroup group) throws Exception {
        // by its id: it may be the proxy of a parent read in a transaction that is over
        PersonaGroup stored = group == null || group.getId() == null ? null : find(group.getId());
        return stored == null ? null : findForUser(stored.getUuid());
    }

    @Override
    @CommonTx
    public PersonaGroup create(String name, PersonaGroup parent) throws Exception {
        PersonaGroup group = new PersonaGroup();
        group.setName(name);
        group.setParent(parent);
        group.setSortOrder(next(findChildren(parent)));
        return save(group);
    }

    private static int next(List<PersonaGroup> siblings) {
        return siblings.isEmpty() ? 0 : siblings.getLast().getSortOrder() + 1;
    }

    /** A group whose parent was deleted (and it was restored) is at the top. */
    private static Long parentId(PersonaGroup group, Map<Long, PersonaGroup> all) {
        Long id = group.getParent() == null ? null : group.getParent().getId();
        return id != null && all.containsKey(id) ? id : null;
    }

    private Map<Long, PersonaGroup> all() throws Exception {
        Map<Long, PersonaGroup> all = new LinkedHashMap<>();
        findAllForUser().stream().sorted(ORDER).forEach(group -> all.put(group.getId(), group));
        return all;
    }

    @Override
    @CommonTxReadOnly
    public List<PersonaGroup> findChildren(PersonaGroup parent) throws Exception {
        Map<Long, PersonaGroup> all = all();
        Long id = parent == null ? null : parent.getId();
        return all.values().stream().filter(group -> Objects.equals(parentId(group, all), id)).toList();
    }

    @Override
    @CommonTxReadOnly
    public List<PersonaGroup> chain(PersonaGroup group) throws Exception {
        List<PersonaGroup> chain = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        PersonaGroup at = group == null || group.getId() == null ? null : find(group.getId());
        while (at != null && !at.isDeleted() && seen.add(at.getId())) {
            chain.add(at);
            at = at.getParent() == null ? null : find(at.getParent().getId());
        }
        return chain;
    }

    @Override
    @CommonTxReadOnly
    public World world(PersonaGroup group) throws Exception {
        return World.of(chain(group));
    }

    @Override
    @CommonTxReadOnly
    public Date worldStart(PersonaGroup group) throws Exception {
        List<PersonaGroup> chain = chain(group);
        return chain.isEmpty() ? null : chain.getLast().getCreation();
    }

    @Override
    @CommonTxReadOnly
    public Map<PersonaGroup, String> paths(PersonaGroup except) throws Exception {
        Map<Long, PersonaGroup> all = all();
        Map<PersonaGroup, String> paths = new HashMap<>();
        for (PersonaGroup group : all.values()) {
            StringBuilder path = new StringBuilder();
            Set<Long> seen = new HashSet<>();
            boolean left = false;
            for (PersonaGroup at = group; at != null && seen.add(at.getId()); at = all.get(parentId(at, all))) {
                left |= except != null && at.getId().equals(except.getId());
                path.insert(0, at.getName() + (path.isEmpty() ? "" : " / "));
            }
            if (!left) {
                paths.put(group, path.toString());
            }
        }
        Map<PersonaGroup, String> sorted = new LinkedHashMap<>();
        paths.entrySet().stream().sorted(Map.Entry.comparingByValue(String.CASE_INSENSITIVE_ORDER)).forEach(entry -> sorted.put(entry.getKey(), entry.getValue()));
        return sorted;
    }

    @Override
    @CommonTx
    public PersonaGroup move(PersonaGroup group, PersonaGroup parent, boolean worldTime) throws Exception {
        PersonaGroup stored = mine(group);
        if (stored == null) {
            throw new IllegalArgumentException("The group does not exist");
        }
        int order = next(findChildren(parent));
        stored.setParent(parent);
        stored.setSortOrder(order);
        stored = save(stored);
        if (worldTime) {
            Date start = worldStart(stored);
            for (PersonaCard card : personasIn(subtree(stored))) {
                card.setEpoch(start);
                personaCardService.save(card);
            }
        }
        return stored;
    }

    @Override
    @CommonTx
    public void shift(PersonaGroup group, int by) throws Exception {
        PersonaGroup stored = mine(group);
        if (stored == null) {
            return;
        }
        List<PersonaGroup> siblings = new ArrayList<>(findChildren(stored.getParent()));
        int at = siblings.indexOf(siblings.stream().filter(sibling -> sibling.getId().equals(stored.getId())).findFirst().orElse(null));
        int to = at + by;
        if (at < 0 || to < 0 || to >= siblings.size()) {
            return;
        }
        siblings.add(to, siblings.remove(at));
        for (int i = 0; i < siblings.size(); i++) {
            if (siblings.get(i).getSortOrder() != i) {
                siblings.get(i).setSortOrder(i);
                super.save(siblings.get(i));
            }
        }
    }

    /** The group and every group below it, the outer ones first. */
    private List<PersonaGroup> subtree(PersonaGroup group) throws Exception {
        List<PersonaGroup> subtree = new ArrayList<>(List.of(group));
        for (int i = 0; i < subtree.size(); i++) {
            subtree.addAll(findChildren(subtree.get(i)));
        }
        return subtree;
    }

    private List<PersonaCard> personasIn(List<PersonaGroup> groups) throws Exception {
        List<PersonaCard> cards = new ArrayList<>();
        for (PersonaGroup group : groups) {
            cards.addAll(personaCardService.findIn(group));
        }
        return cards;
    }

    private List<GroupChat> chatsIn(List<PersonaGroup> groups) throws Exception {
        Set<Long> ids = groups.stream().map(PersonaGroup::getId).collect(Collectors.toSet());
        return groupChatService.findChats().stream().filter(chat -> chat.getGroup() != null && ids.contains(chat.getGroup().getId())).toList();
    }

    @Override
    @CommonTxReadOnly
    public Content content(PersonaGroup group) throws Exception {
        List<PersonaGroup> subtree = subtree(group);
        return new Content(subtree.size() - 1, personasIn(subtree).size(), chatsIn(subtree).size());
    }

    @Override
    @CommonTx
    public void ungroup(PersonaGroup group) throws Exception {
        PersonaGroup stored = mine(group);
        if (stored == null) {
            return;
        }
        PersonaGroup parent = mine(stored.getParent());
        int order = next(findChildren(parent));
        for (PersonaGroup child : findChildren(stored)) {
            child.setParent(parent);
            child.setSortOrder(order++);
            save(child);
        }
        for (PersonaCard card : personaCardService.findIn(stored)) {
            // she stays in the world she was in, or keeps counting its days
            personaCardService.move(card, parent, false);
        }
        for (GroupChat chat : groupChatService.findIn(stored)) {
            groupChatService.move(chat, parent);
        }
        delete(stored, false);
    }

    @Override
    @CommonTx
    public void deleteWithContent(PersonaGroup group) throws Exception {
        PersonaGroup stored = mine(group);
        if (stored == null) {
            return;
        }
        List<PersonaGroup> subtree = subtree(stored);
        for (GroupChat chat : chatsIn(subtree)) {
            groupChatService.deleteChat(chat);
        }
        for (PersonaCard card : personasIn(subtree)) {
            personaCardService.deletePersona(card);
        }
        for (PersonaGroup inside : subtree.reversed()) {
            delete(inside, false);
        }
    }
}
