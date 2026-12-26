package com.github.enerccio.spicychat.domain.repository.impl;

import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.repository.PrivateChatRepository;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.commons.lang3.StringUtils;

public class JpaPrivateChatRepository extends JpaExtendableRepository<PrivateChat> implements PrivateChatRepository {

    @Override
    protected Class<PrivateChat> getEntityClass() {
        return PrivateChat.class;
    }

    @Override
    public PrivateChat findOf(Conversation conversation) throws Exception {
        return entityManager.createQuery("SELECT p FROM PrivateChat p WHERE p.deleted = false AND p.conversation = :conversation", PrivateChat.class)
                .setParameter("conversation", conversation).setMaxResults(1).getResultList().stream().findFirst().orElse(null);
    }

    @Override
    public PrivateChat findOf(Joi joi, UserProfile profile) throws Exception {
        return entityManager.createQuery("SELECT p FROM PrivateChat p WHERE p.deleted = false AND p.conversation.deleted = false AND p.conversation.joi = :joi AND p.profile = :profile", PrivateChat.class)
                .setParameter("joi", joi).setParameter("profile", profile).setMaxResults(1).getResultList().stream().findFirst().orElse(null);
    }

    @Override
    public List<PrivateChat> findAllOf(Joi joi) throws Exception {
        return entityManager.createQuery("SELECT p FROM PrivateChat p WHERE p.deleted = false AND p.conversation.deleted = false AND p.conversation.joi = :joi ORDER BY p.id ASC", PrivateChat.class)
                .setParameter("joi", joi).getResultList();
    }

    @Override
    public List<PrivateChat> findAllOf(UserProfile profile) throws Exception {
        return entityManager.createQuery("SELECT p FROM PrivateChat p WHERE p.deleted = false AND p.profile = :profile ORDER BY p.id ASC", PrivateChat.class)
                .setParameter("profile", profile).getResultList();
    }

    @Override
    public List<PrivateChat> findDue(Date now) throws Exception {
        return entityManager.createQuery("SELECT c FROM PrivateChat c WHERE c.deleted = false AND c.wakesAt <= :now AND c.conversation.deleted = false AND c.conversation.joi.deleted = false AND c.profile.deleted = false ORDER BY c.wakesAt ASC", PrivateChat.class)
                .setParameter("now", now).getResultList();
    }

    @Override
    public Map<Long, Long> countUnread(User user) throws Exception {
        Map<Long, Long> unread = new HashMap<>();
        for (ChatMessage message : entityManager.createQuery("SELECT m FROM PrivateChat p, ChatMessage m WHERE m.conversation = p.conversation AND p.deleted = false "
                        + "AND m.deleted = false AND m.type <> :log AND m.sentAt > p.readAt AND p.owner.id = :user", ChatMessage.class)
                .setParameter("log", ChatMessageType.LOG).setParameter("user", user.getId()).getResultList()) {
            // one who thought of writing and did not is nothing to read
            if (StringUtils.isNotBlank(message.getResponse()) || !message.madeFilePaths().isEmpty()) {
                unread.merge(message.getJoi().getId(), 1L, Long::sum);
            }
        }
        return unread;
    }
}
