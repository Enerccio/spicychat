package com.github.enerccio.spicychat.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent;
import com.github.enerccio.joi.domain.chat.turn.TurnProperties;
import com.github.enerccio.joi.domain.chat.turn.TurnToolProvider;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.llm.commons.domain.service.function.FunctionDefinition;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/** What a persona who writes on her own can do in her private chat: say nothing after all. Offered in every turn of such a chat. */
public class PrivateTools implements TurnToolProvider {

    /** After those of a group chat. */
    private static final int ORDER = 1010;

    @Autowired
    @Lazy
    private PrivateChatService privateChatService;

    @Override
    public int order() {
        return ORDER;
    }

    @Override
    public void collect(TurnControllerEvent event) throws Exception {
        Conversation conversation = event.getInput().conversation();
        if (conversation == null || !PrivateChatService.KIND.equals(conversation.getKind())) {
            return;
        }
        PrivateChat chat = privateChatService.of(conversation);
        if (chat == null || !WakeSettings.of(chat.getWakes()).on()) {
            return;
        }
        boolean woken = Wakes.KIND.equals(event.getInput().eventKind());
        ObjectNode schema = new ObjectMapper().createObjectNode();
        schema.put("type", "object");
        schema.putObject("properties");
        event.setFunctions(event.getFunctions().and(FunctionSet.bind(List.of(FunctionDefinition.dynamic(GroupTools.STAY_SILENT,
                "Writes nothing after all, when you thought of writing on your own and have nothing to say. Call it alone. When someone wrote to you, answer instead.", schema,
                (continuation, _) -> {
                    if (woken) {
                        continuation.complete("You write nothing.");
                    } else {
                        continuation.fail("You were written to: answer.");
                    }
                })), this)));
        TurnProperties.keep(event.getProperties(), List.of(GroupTools.STAY_SILENT));
    }

    @Override
    public boolean endsTurn(String function) {
        return GroupTools.STAY_SILENT.equals(function);
    }
}
