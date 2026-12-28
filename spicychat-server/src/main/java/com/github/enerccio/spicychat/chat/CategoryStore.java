package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.spicychat.domain.model.CategoryValue;
import com.github.enerccio.spicychat.domain.model.FillsCategories;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.repository.GroupMemberRepository;
import com.github.enerccio.spicychat.domain.repository.PrivateChatRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;

/** Keeps with each chat what {@link Categories} were filled with in it. */
@CommonTx
public class CategoryStore {

    /** Of a day; the oldest go first. */
    private static final int MOST = 200;

    @Autowired
    private PrivateChatRepository privateChatRepository;
    @Autowired
    private GroupMemberRepository groupMemberRepository;

    /** What the chat has, read anew; none for a conversation that is no chat of ours. */
    public List<CategoryValue> of(Conversation conversation) throws Exception {
        FillsCategories chat = chat(conversation);
        return chat == null ? List.of() : List.copyOf(chat.getCategoryValues());
    }

    private FillsCategories chat(Conversation conversation) throws Exception {
        PrivateChat chat = privateChatRepository.findOf(conversation);
        return chat != null ? chat : groupMemberRepository.findOf(conversation);
    }

    private void change(Conversation conversation, UnaryOperator<List<CategoryValue>> change) throws Exception {
        FillsCategories chat = chat(conversation);
        if (chat == null) {
            return;
        }
        List<CategoryValue> before = chat.getCategoryValues();
        List<CategoryValue> after = change.apply(new ArrayList<>(before));
        if (after.size() == before.size()) {
            return;
        }
        chat.setCategoryValues(after.size() > MOST ? after.subList(after.size() - MOST, after.size()) : after);
        if (chat instanceof PrivateChat one) {
            privateChatRepository.saveWithoutModification(one);
        } else {
            groupMemberRepository.saveWithoutModification((GroupMember) chat);
        }
    }

    public void add(Conversation conversation, List<CategoryValue> values) throws Exception {
        change(conversation, all -> {
            all.addAll(values);
            return all;
        });
    }

    /** Takes out what was written before the time. */
    public void purge(Conversation conversation, long before) throws Exception {
        change(conversation, all -> all.stream().filter(one -> one.getSince() >= before).toList());
    }

    /** Takes out what was written in the messages, which are deleted. What it had replaced counts again. */
    public void takeBack(List<ChatMessage> gone) throws Exception {
        if (gone.isEmpty()) {
            return;
        }
        Set<Long> ids = gone.stream().map(ChatMessage::getId).collect(Collectors.toSet());
        change(gone.getFirst().getConversation(), all -> all.stream().filter(one -> one.getMessage() == null || !ids.contains(one.getMessage())).toList());
    }
}
