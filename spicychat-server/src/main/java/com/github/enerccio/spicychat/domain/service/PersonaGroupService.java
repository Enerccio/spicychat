package com.github.enerccio.spicychat.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.repository.PersonaGroupRepository;
import com.github.enerccio.spicychat.domain.world.World;
import java.util.Date;
import java.util.List;
import java.util.Map;

/** The groups of the user's personas: a tree, see {@link PersonaGroup}. */
public interface PersonaGroupService extends ExtendableService<PersonaGroup, PersonaGroupRepository> {

    /** What is in a group and in the groups below it. */
    record Content(int groups, int personas, int chats) {
        public boolean isEmpty() {
            return groups == 0 && personas == 0 && chats == 0;
        }
    }

    /** The move would put the group into itself or into one below it. */
    class CycleException extends IllegalArgumentException {
        public CycleException() {
            super("A group can't be put into itself or into a group below it");
        }
    }

    PersonaGroup create(String name, PersonaGroup parent) throws Exception;

    /** The groups in the group, null for the top, in their order. */
    List<PersonaGroup> findChildren(PersonaGroup parent) throws Exception;

    /** The group and the groups above it, the nearest first; empty for null. */
    List<PersonaGroup> chain(PersonaGroup group) throws Exception;

    /** What is set in the group and the groups above it; empty for null. */
    World world(PersonaGroup group) throws Exception;

    /** Day 1 of the world of the group: when its outermost group was made; null for null. */
    Date worldStart(PersonaGroup group) throws Exception;

    /** The groups of the user by their path ({@code Aldermoor / Inn}), sorted by it; without the group {@code except} and those below it. */
    Map<PersonaGroup, String> paths(PersonaGroup except) throws Exception;

    /**
     * Puts the group into another, null for the top.
     *
     * @param worldTime whether the personas in it take the day of the new world, else they keep counting as they did
     */
    PersonaGroup move(PersonaGroup group, PersonaGroup parent, boolean worldTime) throws Exception;

    /** Swaps the group with the one before it (-1) or after it (1). */
    void shift(PersonaGroup group, int by) throws Exception;

    Content content(PersonaGroup group) throws Exception;

    /** Deletes the group (soft); what is in it moves to the group above. */
    void ungroup(PersonaGroup group) throws Exception;

    /** Deletes the group with the groups and personas below it (soft). */
    void deleteWithContent(PersonaGroup group) throws Exception;
}
