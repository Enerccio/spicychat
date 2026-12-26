package com.github.enerccio.spicychat.domain.repository;

import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.spicychat.domain.model.*;
import java.util.*;

public interface GroupMemberRepository extends ExtendableRepository<GroupMember> {

    /** Everyone who is or was in the chat and is not deleted, in the order they first came. */
    List<GroupMember> findAllOf(GroupChat chat) throws Exception;

    /** Where the persona is or was, the oldest first. */
    List<GroupMember> findAllOf(Joi joi) throws Exception;

    GroupMember findOf(Conversation conversation) throws Exception;
}
