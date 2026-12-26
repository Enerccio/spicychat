package com.github.enerccio.spicychat.chat;

import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.llm.commons.utils.AppClock;
import com.github.enerccio.spicychat.domain.model.GroupChat;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.WakesUp;
import com.github.enerccio.spicychat.domain.repository.GroupChatRepository;
import com.github.enerccio.spicychat.domain.repository.PrivateChatRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;

/** Keeps with each chat when its personas write next. */
@CommonTx
public class WakeStore {

    /** A chat whose time has come. */
    public record Due(String uuid, boolean group, Long owner) {
    }

    @Autowired
    private PrivateChatRepository privateChatRepository;
    @Autowired
    private GroupChatRepository groupChatRepository;

    /** Of all users. */
    @CommonTxReadOnly
    public List<Due> findDue() throws Exception {
        Date now = AppClock.now();
        List<Due> due = new ArrayList<>();
        privateChatRepository.findDue(now).forEach(chat -> due.add(new Due(chat.getUuid(), false, chat.getOwner().getId())));
        groupChatRepository.findDue(now).forEach(chat -> due.add(new Due(chat.getUuid(), true, chat.getOwner().getId())));
        return due;
    }

    /** The chat as it is stored now. */
    @CommonTxReadOnly
    public WakesUp find(WakesUp chat) throws Exception {
        return chat instanceof GroupChat group ? groupChatRepository.find(group.getId()) : privateChatRepository.find(((PrivateChat) chat).getId());
    }

    public void keep(WakesUp chat, String settings, Instant at) throws Exception {
        WakesUp stored = find(chat);
        stored.setWakes(settings);
        stored.setWakesAt(at == null ? null : Date.from(at));
        if (stored instanceof GroupChat group) {
            groupChatRepository.saveWithoutModification(group);
        } else {
            privateChatRepository.saveWithoutModification((PrivateChat) stored);
        }
    }
}
