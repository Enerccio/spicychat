package com.github.enerccio.spicychat.domain.repository.impl;

import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.repository.GroupLineRepository;
import java.util.*;

public class JpaGroupLineRepository extends JpaExtendableRepository<GroupLine> implements GroupLineRepository {

    @Override
    protected Class<GroupLine> getEntityClass() {
        return GroupLine.class;
    }

    @Override
    public List<GroupLine> findLatest(GroupChat chat, int limit) throws Exception {
        return entityManager.createQuery("SELECT l FROM GroupLine l WHERE l.deleted = false AND l.chat = :chat ORDER BY l.id DESC", GroupLine.class)
                .setParameter("chat", chat).setMaxResults(limit).getResultList().reversed();
    }

    @Override
    public List<GroupLine> findBefore(GroupChat chat, long id, int limit) throws Exception {
        return entityManager.createQuery("SELECT l FROM GroupLine l WHERE l.deleted = false AND l.chat = :chat AND l.id < :id ORDER BY l.id DESC", GroupLine.class)
                .setParameter("chat", chat).setParameter("id", id).setMaxResults(limit).getResultList().reversed();
    }

    @Override
    public List<GroupLine> findAfter(GroupChat chat, long id) throws Exception {
        return entityManager.createQuery("SELECT l FROM GroupLine l WHERE l.deleted = false AND l.chat = :chat AND l.id > :id ORDER BY l.id ASC", GroupLine.class)
                .setParameter("chat", chat).setParameter("id", id).getResultList();
    }

    @Override
    public GroupLine findLast(GroupMember member, Collection<GroupLineKind> kinds) throws Exception {
        return entityManager.createQuery("SELECT l FROM GroupLine l WHERE l.deleted = false AND l.member = :member AND l.kind IN :kinds ORDER BY l.id DESC", GroupLine.class)
                .setParameter("member", member).setParameter("kinds", kinds).setMaxResults(1).getResultList().stream().findFirst().orElse(null);
    }

    @Override
    public GroupLine findLine(GroupChat chat, String uuid) throws Exception {
        return entityManager.createQuery("SELECT l FROM GroupLine l WHERE l.deleted = false AND l.chat = :chat AND l.uuid = :uuid", GroupLine.class)
                .setParameter("chat", chat).setParameter("uuid", uuid).getResultList().stream().findFirst().orElse(null);
    }

    @Override
    public List<GroupLine> findAll(GroupChat chat, GroupLineKind kind) throws Exception {
        return entityManager.createQuery("SELECT l FROM GroupLine l WHERE l.deleted = false AND l.chat = :chat AND l.kind = :kind ORDER BY l.id DESC", GroupLine.class)
                .setParameter("chat", chat).setParameter("kind", kind).getResultList();
    }

    @Override
    public GroupLine findLast(GroupChat chat, GroupLineKind kind) throws Exception {
        return entityManager.createQuery("SELECT l FROM GroupLine l WHERE l.deleted = false AND l.chat = :chat AND l.kind = :kind ORDER BY l.id DESC", GroupLine.class)
                .setParameter("chat", chat).setParameter("kind", kind).setMaxResults(1).getResultList().stream().findFirst().orElse(null);
    }
}
