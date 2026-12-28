package com.github.enerccio.spicychat.domain.service.impl;

import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.model.impl.Memory;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.ConversationService;
import com.github.enerccio.joi.domain.service.JoiWorkspaceService;
import com.github.enerccio.joi.domain.service.MemoryService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.joi.domain.service.SummarizerService;
import com.github.enerccio.llm.commons.utils.AppClock;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.spicychat.chat.CategoryStore;
import com.github.enerccio.spicychat.chat.CardTexts;
import com.github.enerccio.spicychat.chat.Elsewhere;
import com.github.enerccio.spicychat.chat.Wakes;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.repository.PrivateChatRepository;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.templates.FirstMessageTemplateData;
import com.github.enerccio.spicychat.domain.service.PersonaLoreService;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

public class PrivateChatServiceImpl extends ExtendableServiceImpl<PrivateChat, PrivateChatRepository> implements PrivateChatService {

    @Autowired
    private ConversationService conversationService;
    @Autowired
    private ChatMessageService chatMessageService;
    @Autowired
    private MemoryService memoryService;
    @Autowired
    private JoiWorkspaceService workspaceService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private CardTexts cardTexts;
    @Autowired
    private SummarizerService summarizerService;
    @Autowired
    @Lazy
    private Elsewhere elsewhere;
    @Autowired
    private PersonaLoreService personaLoreService;
    @Autowired
    private CategoryStore categoryStore;
    @Autowired
    @Lazy
    private Wakes wakes;

    @Override
    @CommonTx
    public synchronized PrivateChat open(PersonaCard card, UserProfile profile) throws Exception {
        PrivateChat chat = getRepository().findOf(card.getJoi(), profile);
        if (chat != null) {
            return chat;
        }
        chat = new PrivateChat();
        chat.setConversation(conversationService.create(card.getJoi(), KIND));
        chat.setProfile(profile);
        Date now = AppClock.now();
        chat.setReadAt(now);
        chat = save(chat);
        String first = cardTexts.render(card.getFirstMessage(), card.getJoi(), profile.getName());
        if (first != null) {
            FirstMessageTemplateData data = new FirstMessageTemplateData();
            data.talkingTo(profile.getName());
            ChatMessage message = new ChatMessage();
            message.setJoi(card.getJoi());
            message.setConversation(chat.getConversation());
            message.setType(ChatMessageType.EVENT);
            message.setEventKind(FIRST_MESSAGE);
            message.setSentAt(now);
            message.setInput(personaService.render(card.getJoi(), SpicyPromptField.FIRST_MESSAGE_NOTE, data));
            message.setResponse(first);
            message.setResponseEnd(now);
            chatMessageService.save(message);
        }
        return chat;
    }

    @Override
    @CommonTxReadOnly
    public PrivateChat of(Conversation conversation) throws Exception {
        return conversation == null ? null : getRepository().findOf(conversation);
    }

    @Override
    @CommonTxReadOnly
    public List<PrivateChat> findAllOf(Joi joi) throws Exception {
        return getRepository().findAllOf(joi);
    }

    @Override
    @CommonTx
    public void seen(PrivateChat chat) throws Exception {
        PrivateChat stored = findForUser(chat.getUuid());
        if (stored != null) {
            stored.setReadAt(AppClock.now());
            saveWithoutModification(stored);
        }
    }

    @Override
    @CommonTxReadOnly
    public Map<Long, Long> countUnread() throws Exception {
        return getRepository().countUnread(currentUser);
    }

    @Override
    @CommonTx
    public void deleteOf(UserProfile profile) throws Exception {
        String scope = PrivateChatService.memoryScope(profile);
        for (PrivateChat chat : getRepository().findAllOf(profile)) {
            Joi joi = chat.getConversation().getJoi();
            List<Long> memories = memoryService.findAll(joi).stream().filter(memory -> scope.equals(memory.getScope())).map(Memory::getId).toList();
            memoryService.deleteMemories(joi, memories);
            workspaceService.clear(joi, scope);
            conversationService.delete(chat.getConversation(), false);
            delete(chat, false);
        }
    }

    /** What stands after the message in its chat, the oldest first. */
    private List<ChatMessage> after(ChatMessage message) throws Exception {
        return chatMessageService.findFrom(message.getJoi(), message).stream().filter(other -> !other.getId().equals(message.getId())).toList();
    }

    @Override
    public int countAfter(ChatMessage message) throws Exception {
        return (int) after(message).stream().filter(other -> other.getType() != ChatMessageType.LOG).count();
    }

    private List<ChatMessage> takeBack(Joi joi, ChatMessage first) throws Exception {
        List<ChatMessage> gone = summarizerService.takeBack(joi, first);
        personaLoreService.takeBack(joi, gone);
        categoryStore.takeBack(gone);
        elsewhere.forget(joi);
        PrivateChat chat = getRepository().findOf(first.getConversation());
        if (chat != null) {
            wakes.roll(chat);
        }
        return gone;
    }

    @Override
    public List<ChatMessage> rollBackTo(ChatMessage message) throws Exception {
        List<ChatMessage> after = after(message);
        return after.isEmpty() ? List.of() : takeBack(message.getJoi(), after.getFirst());
    }

    @Override
    public List<ChatMessage> takeBack(ChatMessage first) throws Exception {
        return takeBack(first.getJoi(), first);
    }

    @Override
    public List<ChatMessage> undo(PrivateChat chat) throws Exception {
        Conversation conversation = chat.getConversation();
        for (ChatMessage message : chatMessageService.findLatest(conversation.getJoi(), conversation, 100).reversed()) {
            if (message.getType() == ChatMessageType.USER) {
                return takeBack(conversation.getJoi(), message);
            }
        }
        return List.of();
    }
}
