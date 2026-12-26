package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.conversation.ConversationContext;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.BodyService;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Date;

/** What the core asks about a persona's conversations: her days are counted from the one she was made, and she has a body when she was given one. */
public class SpicyConversations implements ConversationContext {

    @Autowired
    private BodyService bodyService;

    @Override
    public boolean body(Joi joi, Conversation conversation) throws Exception {
        return bodyService.active(joi) != null;
    }

    @Override
    public Date storyStart(Joi joi) {
        return joi.getCreation();
    }
}
