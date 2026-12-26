package com.github.enerccio.spicychat.domain.repository;

import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.spicychat.domain.model.*;
import java.util.*;

public interface GroupLineRepository extends ExtendableRepository<GroupLine> {

    /** The last lines, the oldest first. */
    List<GroupLine> findLatest(GroupChat chat, int limit) throws Exception;

    /** The lines before the one with the id, the oldest first. */
    List<GroupLine> findBefore(GroupChat chat, long id, int limit) throws Exception;

    /** The lines after the one with the id, the oldest first. */
    List<GroupLine> findAfter(GroupChat chat, long id) throws Exception;

    /** The last line of the member that is of one of the kinds, null for none. */
    GroupLine findLast(GroupMember member, Collection<GroupLineKind> kinds) throws Exception;

    /** The line of the chat with the uuid, null for none. */
    GroupLine findLine(GroupChat chat, String uuid) throws Exception;

    /** The lines of the kind, the newest first. */
    List<GroupLine> findAll(GroupChat chat, GroupLineKind kind) throws Exception;

    /** The last line of the chat of the kind, null for none. */
    GroupLine findLast(GroupChat chat, GroupLineKind kind) throws Exception;
}
