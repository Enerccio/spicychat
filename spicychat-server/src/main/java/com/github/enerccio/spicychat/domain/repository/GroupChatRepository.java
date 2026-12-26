package com.github.enerccio.spicychat.domain.repository;

import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.spicychat.domain.model.*;
import java.util.*;

public interface GroupChatRepository extends ExtendableRepository<GroupChat> {

    /** Of the user, the oldest first. */
    List<GroupChat> findAllOf(User user) throws Exception;

    /** Of all users: those where a persona writes on her own by now. */
    List<GroupChat> findDue(Date now) throws Exception;

    /** How many lines of the personas the user has not seen, by the id of the chat; one without any is missing. */
    Map<Long, Long> countUnread(User user) throws Exception;
}
