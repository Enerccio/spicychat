package com.github.enerccio.spicychat.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.conversation.Conversations;
import com.github.enerccio.joi.domain.chat.turn.*;
import com.github.enerccio.joi.domain.collections.ChatMessageType;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.service.function.FunctionDefinition;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.domain.model.KnowsElsewhere;
import com.github.enerccio.spicychat.domain.model.PersonaLore;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaLoreService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.templates.LoreNoteTemplateData;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * Facts a persona makes up about herself and writes down, so that they stay true in all her chats. They are kept with the message of her turn.
 * <p>
 * Each chat has them in two places. The settled ones stand in her system prompt: those from before its snapshot of the other chats was made
 * ({@link Elsewhere}), as the prompt cache is built anew then anyway, also after a summary. A fresh one is known in the chat it was made up in from
 * her call, which stays in the history; the other chats are told once, after the user's words.
 */
public class Lore implements TurnToolProvider, InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(Lore.class);

    /** After the photos she takes. */
    private static final int ORDER = 1050;
    /** How many messages back her last turn is looked for. */
    private static final int LOOKED_AT = 20;
    /** What she made up in the turn ({@code List<String>}). */
    private static final String MADE_UP = "spicychat.lore";

    public static final String ADD_LORE = "add_lore";
    private static final String FACT = "fact";

    @Autowired
    private ChatService chatService;
    @Autowired
    private ChatMessageService chatMessageService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    @Lazy
    private Conversations conversations;
    @Autowired
    private PersonaLoreService personaLoreService;
    @Autowired
    @Lazy
    private PrivateChatService privateChatService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;

    private final ObjectMapper jackson = new ObjectMapper();

    // --- she writes one down ---

    @Override
    public int order() {
        return ORDER;
    }

    @Override
    public void collect(TurnControllerEvent event) throws Exception {
        if (event.getInput() == null || event.getInput().conversation() == null) {
            return;
        }
        if (conversations.withheld(event.getJoi(), event.getInput().conversation()).contains(ADD_LORE)) {
            return;
        }
        List<String> made = new CopyOnWriteArrayList<>();
        event.getProperties().put(MADE_UP, made);
        ObjectNode schema = jackson.createObjectNode();
        schema.put("type", "object");
        schema.putObject("properties").putObject(FACT).put("type", "string").put("description", "One short sentence that makes sense on its own, with names "
                + "('My mother is called Ilse and mends nets', not 'she is called Ilse').");
        schema.putArray("required").add(FACT);
        Joi joi = event.getJoi();
        event.setFunctions(event.getFunctions().and(FunctionSet.bind(List.of(FunctionDefinition.dynamic(ADD_LORE,
                "Writes down a fact about yourself or your world that you just made up because nobody had settled it: the name of a parent, where you grew up, "
                        + "what your street is called. It is true from then on, in all your chats. One fact at a time, in the same answer as your words. "
                        + "Not for what you know already, for moods or plans, or for what you learn about others: that is for remember.", schema,
                (continuation, arguments) -> {
                    try {
                        String fact = StringUtils.normalizeSpace(arguments == null || arguments.get(FACT) == null ? "" : arguments.get(FACT).toString());
                        List<PersonaLore> known = personaLoreService.findAllOf(joi);
                        if (fact.isEmpty()) {
                            continuation.fail("Give the fact.");
                        } else if (fact.length() > PersonaLoreService.LONGEST) {
                            continuation.fail("That is too long: one fact, in one short sentence.");
                        } else if (made.stream().anyMatch(fact::equalsIgnoreCase) || known.stream().anyMatch(one -> fact.equalsIgnoreCase(one.getText()))) {
                            continuation.complete("It is written down already.");
                        } else if (known.size() + made.size() >= PersonaLoreService.MOST) {
                            continuation.fail("There is no room for more facts.");
                        } else {
                            made.add(fact);
                            continuation.complete("Written down.");
                        }
                    } catch (Exception e) {
                        log.warn("A fact could not be written down: {}", e.getMessage(), e);
                        continuation.fail("It failed: " + StringUtils.defaultIfBlank(e.getMessage(), e.getClass().getSimpleName()));
                    }
                })), this)));
        // it stays in her history: that is where this chat knows it from
        TurnProperties.keep(event.getProperties(), List.of(ADD_LORE));
    }

    @Override
    public boolean noAnswer(String function) {
        return ADD_LORE.equals(function);
    }

    @Override
    public void afterPropertiesSet() {
        // a turn that is not stored made nothing up
        chatService.addEventListener(TurnEvents.AFTER_STORE, (event, chain) -> {
            try {
                if (event.getProperties().get(MADE_UP) instanceof List<?> made && !made.isEmpty()) {
                    personaLoreService.madeUp(event.getMessage(), made.stream().map(String.class::cast).toList());
                }
            } catch (Exception e) {
                log.warn("What a persona made up could not be kept: {}", e.getMessage(), e);
            }
            chain.next();
        });
        chatService.addEventListener(TurnEvents.AFTER_PREPARE_PAYLOAD, (event, chain) -> {
            try {
                tellHer(event);
            } catch (Exception e) {
                log.warn("A persona could not be told of her lore: {}", e.getMessage(), e);
            }
            chain.next();
        });
    }

    // --- what she is told ---

    private static String lines(List<PersonaLore> facts) {
        return facts.isEmpty() ? null : facts.stream().map(one -> "- " + one.getText()).collect(Collectors.joining("\n"));
    }

    /** From when on a fact is fresh in the chat, null for a conversation that is no chat of ours. */
    private Date settledUpTo(Conversation conversation) throws Exception {
        PrivateChat chat = privateChatService.of(conversation);
        KnowsElsewhere here = chat != null ? chat : groupChatService.of(conversation);
        return here == null ? null : here.getElsewhereAt();
    }

    /** What stands in her system prompt, null for nothing. To be asked for after the snapshot of the other chats was renewed. */
    public String settled(Joi joi, Conversation conversation) throws Exception {
        Date until = settledUpTo(conversation);
        return lines(personaLoreService.findAllOf(joi).stream().filter(one -> until == null || one.getSince().getTime() <= until.getTime()).toList());
    }

    /** What is new since her last turn here goes after the words of this one, and is kept with them: her prompts stay the same. */
    private void tellHer(TurnControllerEvent event) throws Exception {
        Conversation conversation = event.getInput().conversation();
        Date settled = settledUpTo(conversation);
        if (settled == null || event.getPayload().isEmpty()) {
            return;
        }
        long last = chatMessageService.findLatest(event.getJoi(), conversation, LOOKED_AT).reversed().stream().filter(message -> message.getType() != ChatMessageType.LOG)
                .findFirst().map(message -> message.getSentAt().getTime()).orElse(0L);
        long since = Math.max(last, settled.getTime());
        String facts = lines(personaLoreService.findAllOf(event.getJoi()).stream().filter(one -> one.getSince().getTime() > since && !madeIn(conversation, one)).toList());
        if (facts == null) {
            return;
        }
        LoreNoteTemplateData data = new LoreNoteTemplateData();
        data.setFacts(facts);
        String told = personaService.render(event.getJoi(), SpicyPromptField.LORE_NOTE, data).strip();
        if (told.isEmpty()) {
            return;
        }
        LLMChatMessage said = event.getPayload().getLast();
        said.setContent(StringUtils.isBlank(said.getContent()) ? told : said.getContent() + "\n" + told);
        event.getProperties().merge(TurnProperties.ADDITION, told, (earlier, more) -> earlier + "\n" + more);
    }

    private static boolean madeIn(Conversation conversation, PersonaLore one) {
        ChatMessage message = one.getMessage();
        return message != null && message.getConversation() != null && message.getConversation().getId().equals(conversation.getId());
    }
}
