package com.github.enerccio.spicychat.domain.repository;

import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import java.util.Date;
import java.util.List;
import java.util.Map;

public interface PrivateChatRepository extends ExtendableRepository<PrivateChat> {

    PrivateChat findOf(Conversation conversation) throws Exception;

    PrivateChat findOf(Joi joi, UserProfile profile) throws Exception;

    List<PrivateChat> findAllOf(Joi joi) throws Exception;

    List<PrivateChat> findAllOf(UserProfile profile) throws Exception;

    /** Of all users: those where a persona writes on her own by now. */
    List<PrivateChat> findDue(Date now) throws Exception;

    /** How many replies of each persona the user has not seen, by the id of her {@link Joi}; one without any is missing. */
    Map<Long, Long> countUnread(User user) throws Exception;
}
