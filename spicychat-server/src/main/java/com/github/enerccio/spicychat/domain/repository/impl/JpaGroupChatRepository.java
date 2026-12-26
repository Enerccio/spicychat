package com.github.enerccio.spicychat.domain.repository.impl;

import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.repository.GroupChatRepository;
import java.util.*;

public class JpaGroupChatRepository extends JpaExtendableRepository<GroupChat> implements GroupChatRepository {

    @Override
    protected Class<GroupChat> getEntityClass() {
        return GroupChat.class;
    }

    @Override
    public List<GroupChat> findAllOf(User user) throws Exception {
        return entityManager.createQuery("SELECT c FROM GroupChat c WHERE c.deleted = false AND c.owner.id = :user ORDER BY c.id ASC", GroupChat.class)
                .setParameter("user", user.getId()).getResultList();
    }

    @Override
    public List<GroupChat> findDue(Date now) throws Exception {
        return entityManager.createQuery("SELECT c FROM GroupChat c WHERE c.deleted = false AND c.wakesAt <= :now AND c.profile.deleted = false ORDER BY c.wakesAt ASC", GroupChat.class)
                .setParameter("now", now).getResultList();
    }

    @Override
    public Map<Long, Long> countUnread(User user) throws Exception {
        Map<Long, Long> unread = new HashMap<>();
        for (Object[] row : entityManager.createQuery("SELECT c.id, COUNT(l) FROM GroupChat c, GroupLine l WHERE l.chat = c AND c.deleted = false AND l.deleted = false "
                        + "AND l.kind = :persona AND l.sentAt > c.readAt AND c.owner.id = :user GROUP BY c.id", Object[].class)
                .setParameter("persona", GroupLineKind.PERSONA).setParameter("user", user.getId()).getResultList()) {
            unread.put((Long) row[0], (Long) row[1]);
        }
        return unread;
    }
}
