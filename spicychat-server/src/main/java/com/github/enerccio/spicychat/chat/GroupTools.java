package com.github.enerccio.spicychat.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent;
import com.github.enerccio.joi.domain.chat.turn.TurnProperties;
import com.github.enerccio.joi.domain.chat.turn.TurnToolProvider;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.llm.commons.domain.service.function.FunctionDefinition;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import java.util.List;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * What a persona can do in a group chat beside talking. The functions only check the call: what it does happens after her line is stored
 * ({@code GroupTalk}), so that it stands after it, and goes with it when it is taken back.
 */
public class GroupTools implements TurnToolProvider {

    private static final Logger log = LoggerFactory.getLogger(GroupTools.class);

    /** Between the core's memories and its privacy mode. */
    private static final int ORDER = 1000;

    public static final String STAY_SILENT = "stay_silent";
    public static final String PASS_TO = "pass_to";
    public static final String LEAVE_CHAT = "leave_chat";
    public static final String INVITE = "invite";
    public static final String NAME = "name";
    public static final String REASON = "reason";

    @Autowired
    @Lazy
    private GroupChatService groupChatService;
    @Autowired
    @Lazy
    private PersonaCardService personaCardService;

    private final ObjectMapper jackson = new ObjectMapper();

    /** Answers a call, or throws an {@link IllegalArgumentException} with what is wrong. */
    private interface Check {
        String of(String argument) throws Exception;
    }

    @Override
    public int order() {
        return ORDER;
    }

    @Override
    public void collect(TurnControllerEvent event) throws Exception {
        Conversation conversation = event.getInput().conversation();
        if (conversation == null || !GroupChatService.KIND.equals(conversation.getKind())) {
            return;
        }
        // the names are not in the descriptions: who is there changes, and the functions stand at the start of the prompt
        event.setFunctions(event.getFunctions().and(FunctionSet.bind(List.of(
                function(STAY_SILENT, "Says nothing this time: the word goes on to the others. Call it alone, when you have nothing to add.", null, null, _ -> "You stay silent."),
                function(PASS_TO, "Hands the word to someone in the group chat you have not spoken to by name, who then speaks next. Rarely needed. Say your own words first, in the same answer.", NAME, "The name of who speaks next.",
                        name -> pass(conversation, name)),
                function(LEAVE_CHAT, "Leaves the group chat, for a reason of your own. Say goodbye first, in the same answer. You hear nothing of what is said after it, until someone lets you in again.",
                        REASON, "Why you leave, in a few words. Everyone is told.", _ -> "You leave the group chat."),
                function(INVITE, "Asks for someone who is not here to be let into the group chat.", NAME, "The name of the one who should come.", name -> invite(conversation, name))), this)));
        // it stays in her history: else two turns of the others would stand there with nothing between them
        TurnProperties.keep(event.getProperties(), List.of(STAY_SILENT, LEAVE_CHAT));
    }

    @Override
    public boolean noAnswer(String function) {
        return Set.of(PASS_TO, INVITE).contains(function);
    }

    @Override
    public boolean endsTurn(String function) {
        return Set.of(STAY_SILENT, LEAVE_CHAT).contains(function);
    }

    private String pass(Conversation conversation, String name) throws Exception {
        GroupMember member = groupChatService.of(conversation);
        if (Names.find(name, Names.aliases(List.of(member.getChat().getProfile().getName()))) == 0) {
            return "Your words are for " + member.getChat().getProfile().getName() + ".";
        }
        GroupMember next = find(member, name);
        if (next == null || next.getId().equals(member.getId())) {
            throw new IllegalArgumentException("There is nobody else here called " + name + ".");
        }
        return groupChatService.name(next) + " speaks after you.";
    }

    /** The one of that name who is there, null for none. */
    GroupMember find(GroupMember member, String name) throws Exception {
        List<GroupMember> present = groupChatService.present(member.getChat());
        List<String> names = new java.util.ArrayList<>();
        for (GroupMember other : present) {
            names.add(groupChatService.name(other));
        }
        int index = Names.find(name, Names.aliases(names));
        return index < 0 ? null : present.get(index);
    }

    private String invite(Conversation conversation, String name) throws Exception {
        GroupMember member = groupChatService.of(conversation);
        if (find(member, name) != null) {
            throw new IllegalArgumentException(name + " is here already.");
        }
        PersonaCard card = findPersona(name);
        if (card == null) {
            throw new IllegalArgumentException("You know nobody called " + name + " who could come.");
        }
        return member.getChat().getProfile().getName() + " is asked to let " + personaCardService.name(card) + " in.";
    }

    /** The persona of the user with that name, null for none. */
    PersonaCard findPersona(String name) throws Exception {
        List<PersonaCard> personas = personaCardService.findPersonas();
        List<String> names = new java.util.ArrayList<>();
        for (PersonaCard card : personas) {
            names.add(personaCardService.name(card));
        }
        int index = Names.find(name, Names.aliases(names));
        return index < 0 ? null : personas.get(index);
    }

    private FunctionDefinition function(String name, String description, String argument, String argumentDescription, Check check) {
        ObjectNode schema = jackson.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        if (argument != null) {
            properties.putObject(argument).put("type", "string").put("description", argumentDescription);
            schema.putArray("required").add(argument);
        }
        return FunctionDefinition.dynamic(name, description, schema, (continuation, arguments) -> {
            Object value = arguments == null || argument == null ? null : arguments.get(argument);
            if (NAME.equals(argument) && StringUtils.isBlank(value == null ? null : value.toString())) {
                continuation.fail("Whose name?");
                return;
            }
            try {
                continuation.complete(check.of(value == null ? null : value.toString()));
            } catch (IllegalArgumentException e) {
                continuation.fail(e.getMessage());
            } catch (Exception e) {
                log.warn("{} failed: {}", name, e.getMessage(), e);
                continuation.fail("It failed: " + StringUtils.defaultIfBlank(e.getMessage(), e.getClass().getSimpleName()));
            }
        });
    }
}
