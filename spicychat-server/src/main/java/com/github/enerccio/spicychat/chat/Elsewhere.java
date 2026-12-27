package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.joi.domain.conversation.Conversations;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.joi.domain.service.SummarizerService;
import com.github.enerccio.joi.domain.summary.MessageTokens;
import com.github.enerccio.joi.domain.summary.SummaryText;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.utils.AppClock;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.KnowsElsewhere;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.templates.OtherChatTemplateData;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * What a persona knows in one chat from her others with the same profile of the user: her private chat and the group chats she was in. It stands
 * before the summaries of the chat in her prompt, so a change of it has the model server read all that follows again. The chat keeps it as it was
 * made ({@link KnowsElsewhere}) until it is summarized, or rests for a while after there was news elsewhere.
 */
public class Elsewhere {

    /** How much of her model's context it takes at most, in percent. */
    private static final int SHARE = 20;
    /** And in tokens, whatever the context: they are read before her first line. */
    private static final int MOST_TOKENS = 6000;
    /** The context of a model that does not say. */
    private static final int CONTEXT = 32000;
    /** How long a chat rests before the news are put into its prompt. */
    static final Duration REST = Duration.ofMinutes(10);
    /** How many of the newest messages of a chat are looked at. */
    private static final int MESSAGES = 60;

    @Autowired
    @Lazy
    private PrivateChatService privateChatService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;
    @Autowired
    @Lazy
    private SummarizerService summarizerService;
    @Autowired
    @Lazy
    private ChatService chatService;
    @Autowired
    private ChatMessageService chatMessageService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private JoiService joiService;
    @Autowired
    @Lazy
    private Conversations conversations;
    @Autowired
    private ElsewhereStore store;

    /** Another chat of hers; {@code group} is the name of a group chat, null for the private one. */
    private record Source(Conversation conversation, String group) {
    }

    /** What she knows in the chat from the others, null for nothing. The same in every turn until it is renewed. */
    public String of(Joi joi, Conversation conversation) throws Exception {
        PrivateChat chat = privateChatService.of(conversation);
        GroupMember member = chat != null ? null : groupChatService.of(conversation);
        KnowsElsewhere here = chat != null ? chat : member;
        if (here == null) {
            return null;
        }
        List<Source> sources = sources(joi, conversation, chat != null ? chat.getProfile() : member.getChat().getProfile());
        Date covered = summarizerService.coveredUpTo(joi, conversation);
        if (!due(joi, conversation, here, sources, covered)) {
            return here.getElsewhere();
        }
        String text = text(joi, sources, chat != null ? chat.getProfile() : member.getChat().getProfile());
        store.keep(chat, member, text, AppClock.now(), covered);
        return text;
    }

    private boolean due(Joi joi, Conversation conversation, KnowsElsewhere here, List<Source> sources, Date covered) throws Exception {
        if (here.getElsewhereAt() == null || !same(covered, here.getElsewhereCovered())) {
            return true;
        }
        boolean news = false;
        for (Source source : sources) {
            List<ChatMessage> last = chatMessageService.findLatestExchanges(joi, source.conversation(), 1);
            news |= !last.isEmpty() && end(last.getFirst()).after(here.getElsewhereAt());
        }
        if (!news) {
            return false;
        }
        if (here.getElsewhere() == null) {
            return true;
        }
        List<ChatMessage> last = chatMessageService.findLatestExchanges(joi, conversation, 1);
        return last.isEmpty() || end(last.getFirst()).toInstant().plus(REST).isBefore(AppClock.now().toInstant());
    }

    /** A date read from the database may be another class than the one that was written. */
    private static boolean same(Date a, Date b) {
        return a == null || b == null ? Objects.equals(a, b) : a.getTime() == b.getTime();
    }

    private static Date end(ChatMessage message) {
        return message.getResponseEnd() != null ? message.getResponseEnd() : message.getSentAt();
    }

    private List<Source> sources(Joi joi, Conversation here, UserProfile profile) throws Exception {
        List<Source> sources = new ArrayList<>();
        for (PrivateChat chat : privateChatService.findAllOf(joi)) {
            if (chat.getProfile().getId().equals(profile.getId())) {
                sources.add(new Source(chat.getConversation(), null));
            }
        }
        for (GroupMember member : groupChatService.findAllOf(joi)) {
            if (member.getChat().getProfile().getId().equals(profile.getId())) {
                sources.add(new Source(member.getConversation(), member.getChat().getName()));
            }
        }
        sources.removeIf(source -> source.conversation().getId().equals(here.getId()));
        return sources;
    }

    private String text(Joi joi, List<Source> sources, UserProfile profile) throws Exception {
        AI ai = chatService.chatModel(joi);
        long context = ai == null || ai.getMaxContext() == null || ai.getMaxContext() <= 0 ? CONTEXT : ai.getMaxContext();
        long left = Math.min(MOST_TOKENS, context * SHARE / 100) * MessageTokens.CHARS_PER_TOKEN;
        List<String> blocks = new ArrayList<>();
        for (int i = 0; i < sources.size(); i++) {
            // what one does not use is there for the others
            String block = block(joi, sources.get(i), profile, left / (sources.size() - i));
            if (block != null) {
                blocks.add(block);
                left -= block.length();
            }
        }
        return blocks.isEmpty() ? null : String.join("\n", blocks);
    }

    /** The end of the summaries takes at most half, the newest messages what is left. */
    private String block(Joi joi, Source source, UserProfile profile, long most) throws Exception {
        String summaries = summarizerService.prompt(joi, source.conversation(), false);
        if (summaries != null && summaries.length() > most / 2) {
            String end = summaries.substring((int) (summaries.length() - most / 2));
            int line = end.indexOf('\n');
            summaries = "…" + (line < 0 ? end : end.substring(line));
        }
        long left = most - StringUtils.length(summaries);
        SummaryText words = new SummaryText(conversations.days(joi));
        String name = joiService.name(joi);
        List<String> messages = new ArrayList<>();
        for (ChatMessage message : chatMessageService.findLatestExchangesSince(joi, source.conversation(), summarizerService.coveredUpTo(joi, source.conversation()), MESSAGES).reversed()) {
            StringBuilder text = new StringBuilder("[").append(words.moment(message.getSentAt().toInstant())).append(']');
            if (message.getType() == ChatMessageType.USER && StringUtils.isNotBlank(message.getInput())) {
                text.append(source.group() != null ? "\n" : message.shownParts().getFirst().action() ? " " : " " + profile.getName() + ": ").append(message.getInput().strip());
            }
            if (StringUtils.isNotBlank(message.getResponse())) {
                text.append('\n').append(name).append(": ").append(message.getResponse().strip());
            }
            left -= text.length();
            if (left < 0) {
                break;
            }
            messages.addFirst(text.toString());
        }
        if (summaries == null && messages.isEmpty()) {
            return null;
        }
        OtherChatTemplateData data = new OtherChatTemplateData();
        data.talkingTo(profile.getName());
        data.setGroup(source.group());
        data.setBefore(summaries);
        data.setMessages(messages.isEmpty() ? null : String.join("\n", messages));
        return StringUtils.trimToNull(personaService.render(joi, SpicyPromptField.OTHER_CHAT, data));
    }

    /** Something of hers was taken back: what her other chats know of it is made again at their next turn. */
    public void forget(Joi joi) throws Exception {
        store.forget(joi);
    }
}
