package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.KnowsElsewhere;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.repository.GroupMemberRepository;
import com.github.enerccio.spicychat.domain.repository.PrivateChatRepository;
import java.util.Date;
import org.springframework.beans.factory.annotation.Autowired;

/** Keeps with each chat what {@link Elsewhere} made for it. */
@CommonTx
public class ElsewhereStore {

    @Autowired
    private PrivateChatRepository privateChatRepository;
    @Autowired
    private GroupMemberRepository groupMemberRepository;

    /** One of the two is null. */
    public void keep(PrivateChat chat, GroupMember member, String text, Date at, Date covered) throws Exception {
        if (chat != null) {
            PrivateChat stored = privateChatRepository.find(chat.getId());
            set(stored, text, at, covered);
            privateChatRepository.saveWithoutModification(stored);
        } else {
            GroupMember stored = groupMemberRepository.find(member.getId());
            set(stored, text, at, covered);
            groupMemberRepository.saveWithoutModification(stored);
        }
    }

    public void forget(Joi joi) throws Exception {
        for (PrivateChat chat : privateChatRepository.findAllOf(joi)) {
            if (chat.getElsewhereAt() != null) {
                keep(chat, null, null, null, null);
            }
        }
        for (GroupMember member : groupMemberRepository.findAllOf(joi)) {
            if (member.getElsewhereAt() != null) {
                keep(null, member, null, null, null);
            }
        }
    }

    private static void set(KnowsElsewhere here, String text, Date at, Date covered) {
        here.setElsewhere(text);
        here.setElsewhereAt(at);
        here.setElsewhereCovered(covered);
    }
}
