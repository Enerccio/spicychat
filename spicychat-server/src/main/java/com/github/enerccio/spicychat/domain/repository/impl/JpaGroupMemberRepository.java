package com.github.enerccio.spicychat.domain.repository.impl;

import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.repository.GroupMemberRepository;
import java.util.*;

public class JpaGroupMemberRepository extends JpaExtendableRepository<GroupMember> implements GroupMemberRepository {

    @Override
    protected Class<GroupMember> getEntityClass() {
        return GroupMember.class;
    }

    @Override
    public List<GroupMember> findAllOf(GroupChat chat) throws Exception {
        return entityManager.createQuery("SELECT m FROM GroupMember m WHERE m.deleted = false AND m.conversation.deleted = false AND m.conversation.joi.deleted = false AND m.chat = :chat ORDER BY m.id ASC", GroupMember.class)
                .setParameter("chat", chat).getResultList();
    }

    @Override
    public List<GroupMember> findAllOf(Joi joi) throws Exception {
        return entityManager.createQuery("SELECT m FROM GroupMember m WHERE m.deleted = false AND m.conversation.deleted = false AND m.chat.deleted = false AND m.conversation.joi = :joi ORDER BY m.id ASC", GroupMember.class)
                .setParameter("joi", joi).getResultList();
    }

    @Override
    public GroupMember findOf(Conversation conversation) throws Exception {
        return entityManager.createQuery("SELECT m FROM GroupMember m WHERE m.deleted = false AND m.conversation = :conversation", GroupMember.class)
                .setParameter("conversation", conversation).setMaxResults(1).getResultList().stream().findFirst().orElse(null);
    }
}
