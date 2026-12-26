package com.github.enerccio.spicychat.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent;
import com.github.enerccio.joi.domain.chat.turn.TurnProperties;
import com.github.enerccio.joi.domain.chat.turn.TurnToolProvider;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.llm.commons.domain.service.function.FunctionDefinition;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * A persona tags a message with an emoji, beside her words or instead of them, where the medium of the chat has it. The functions only check the call:
 * it is shown from the calls of her turn, and in a group chat {@code GroupTalk} puts it at the line. So it goes with the turn when that is taken back.
 */
public class ReactionTools implements TurnToolProvider {

    private static final Logger log = LoggerFactory.getLogger(ReactionTools.class);

    /** After the photos of a profile. */
    private static final int ORDER = 1030;
    /** How many lines back one is that can be tagged. */
    private static final int LINES = 60;

    public static final String REACT = "react";
    public static final String ONLY_REACT = "only_react";
    public static final Set<String> NAMES = Set.of(REACT, ONLY_REACT);
    static final String EMOJI = "emoji";
    static final String TO = "to";

    @Autowired
    @Lazy
    private ChatMediumService chatMediumService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;

    private final ObjectMapper jackson = new ObjectMapper();

    @Override
    public int order() {
        return ORDER;
    }

    @Override
    public void collect(TurnControllerEvent event) throws Exception {
        Conversation conversation = event.getInput() == null ? null : event.getInput().conversation();
        if (conversation == null || !chatMediumService.has(conversation, ChatFeature.REACTIONS)) {
            return;
        }
        boolean group = GroupChatService.KIND.equals(conversation.getKind());
        boolean written = group || !event.getInput().isEvent();
        String whose = group ? "the last message of someone in the group chat" : "the message you answer";
        event.setFunctions(event.getFunctions().and(FunctionSet.bind(List.of(
                function(REACT, "Tags " + whose + " with an emoji, as people do on a phone. For now and then, when a message moves you, not for every one. "
                        + "Write your own words too, in the same answer.", conversation, group, written),
                function(ONLY_REACT, "Tags " + whose + " with an emoji and writes nothing: for a message that needs no words. Call it alone.", conversation, group, written)), this)));
        // it stays in her history: she knows what she did, and a turn without words is no gap
        TurnProperties.keep(event.getProperties(), NAMES);
    }

    @Override
    public boolean noAnswer(String function) {
        return REACT.equals(function);
    }

    @Override
    public boolean endsTurn(String function) {
        return ONLY_REACT.equals(function);
    }

    private FunctionDefinition function(String name, String description, Conversation conversation, boolean group, boolean written) {
        ObjectNode schema = jackson.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        ArrayNode required = schema.putArray("required");
        properties.putObject(EMOJI).put("type", "string").put("description", "One emoji.");
        required.add(EMOJI);
        if (group) {
            properties.putObject(TO).put("type", "string").put("description", "The name of who wrote the message.");
            required.add(TO);
        }
        return FunctionDefinition.dynamic(name, description, schema, (continuation, arguments) -> {
            try {
                String emoji = Reactions.emoji(text(arguments, EMOJI));
                if (emoji == null) {
                    continuation.fail("This is no emoji.");
                } else if (!written) {
                    continuation.fail("Nobody wrote to you just now.");
                } else if (group && line(groupChatService.of(conversation), text(arguments, TO), Long.MAX_VALUE) == null) {
                    continuation.fail("There is no message of " + StringUtils.defaultIfBlank(text(arguments, TO), "nobody") + ".");
                } else {
                    continuation.complete("Your " + emoji + " stands at the message.");
                }
            } catch (Exception e) {
                log.warn("{} failed: {}", name, e.getMessage(), e);
                continuation.fail("It failed: " + StringUtils.defaultIfBlank(e.getMessage(), e.getClass().getSimpleName()));
            }
        });
    }

    private static String text(Map<String, Object> arguments, String name) {
        Object value = arguments == null ? null : arguments.get(name);
        return value == null ? null : value.toString();
    }

    /** The newest line of the one with the name, up to the id, which is not her own; null for none. */
    GroupLine line(GroupMember member, String name, long upTo) throws Exception {
        List<GroupLine> lines = groupChatService.findLatest(member.getChat(), LINES).reversed().stream()
                .filter(line -> line.getId() <= upTo && (line.getKind() == GroupLineKind.USER || line.getKind() == GroupLineKind.PERSONA))
                .filter(line -> line.getMember() == null || !line.getMember().getId().equals(member.getId())).toList();
        List<String> names = new ArrayList<>(lines.stream().map(GroupLine::getName).distinct().toList());
        int index = Names.find(name, Names.aliases(names));
        return index < 0 ? null : lines.stream().filter(line -> line.getName().equals(names.get(index))).findFirst().orElse(null);
    }
}
