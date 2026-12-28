package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.BodyTools;
import com.github.enerccio.joi.domain.conversation.ConversationContext;
import com.github.enerccio.joi.domain.model.impl.Body;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.BodyService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.joi.domain.templates.ChatTemplateData;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.AIService;
import com.github.enerccio.spicychat.domain.model.Ability;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.AbilityService;
import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.templates.SpicyChatTemplateData;
import com.github.enerccio.spicychat.domain.world.World;
import com.github.enerccio.spicychat.video.VideoChats;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * What the core asks about a persona's conversations: with which profile of the user it is, what she knows of that person and the world she lives in,
 * which day it is for her, and whether she has a body.
 */
public class SpicyConversations implements ConversationContext {

    @Autowired
    private BodyService bodyService;
    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private PersonaGroupService personaGroupService;
    @Autowired
    private PrivateChatService privateChatService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private CardTexts cardTexts;
    @Autowired
    private GroupChatService groupChatService;
    @Autowired
    private GroupPrompts groupPrompts;
    @Autowired
    private AIService aiService;
    @Autowired
    private Elsewhere elsewhere;
    @Autowired
    @Lazy
    private Lore lore;
    @Autowired
    @Lazy
    private NameTools nameTools;
    @Autowired
    @Lazy
    private Requests requests;
    @Autowired
    private ChatMediumService chatMediumService;
    @Autowired
    private AbilityService abilityService;
    @Autowired
    @Lazy
    private VideoChats videoChats;

    private UserProfile profileOf(Conversation conversation) throws Exception {
        PrivateChat chat = privateChatService.of(conversation);
        if (chat != null) {
            return chat.getProfile();
        }
        GroupMember member = groupChatService.of(conversation);
        return member == null ? null : member.getChat().getProfile();
    }

    @Override
    public String userName(Joi joi, Conversation conversation) throws Exception {
        UserProfile profile = profileOf(conversation);
        return profile == null ? null : profile.getName();
    }

    @Override
    public String profile(Joi joi, Conversation conversation) throws Exception {
        UserProfile profile = profileOf(conversation);
        if (profile == null) {
            return null;
        }
        List<String> lines = new ArrayList<>();
        if (profile.getAge() != null) {
            lines.add("Age: " + profile.getAge());
        }
        if (StringUtils.isNotBlank(profile.getPronouns())) {
            lines.add("Pronouns: " + profile.getPronouns().strip());
        }
        String description = cardTexts.render(profile.getDescription(), joi, profile.getName());
        if (description != null) {
            lines.add(description);
        }
        return lines.isEmpty() ? null : String.join("\n", lines);
    }

    @Override
    public boolean body(Joi joi, Conversation conversation) throws Exception {
        // a group chat is only written: her looks are told instead
        return !group(conversation) && bodyService.active(joi) != null;
    }

    @Override
    public boolean seen(Joi joi, Conversation conversation) {
        return conversation != null && videoChats.isOpen(conversation);
    }

    private static boolean group(Conversation conversation) {
        return conversation != null && GroupChatService.KIND.equals(conversation.getKind());
    }

    @Override
    public AI chatModel(Joi joi, Conversation conversation) throws Exception {
        GroupMember member = groupChatService.of(conversation);
        Long model = member == null ? null : member.getChat().getModel();
        // one that is gone: each has their own again
        return model == null ? null : aiService.findAllForUser().stream().filter(ai -> model.equals(ai.getId())).findFirst().orElse(null);
    }

    @Override
    public boolean namesSpeakers(Joi joi, Conversation conversation) {
        return group(conversation);
    }

    @Override
    public Set<String> withheld(Joi joi, Conversation conversation) throws Exception {
        PersonaCard card = personaCardService.of(joi);
        Set<String> withheld = card == null ? new HashSet<>() : new HashSet<>(abilityService.withheld(card));
        Body body = bodyService.active(joi);
        if (body != null) {
            // what her body has nothing for: it changes only when the user changes the body
            if (bodyService.outfits(body).isEmpty()) {
                withheld.add(BodyTools.LIST_OUTFITS);
                withheld.add(BodyTools.SET_OUTFIT);
            }
            if (bodyService.partOptions(body).isEmpty()) {
                withheld.add(BodyTools.CHANGE_BODY_PART);
            }
            if (bodyService.findForJoi(joi).size() < 2) {
                withheld.add(BodyTools.LIST_BODIES);
                withheld.add(BodyTools.SWITCH_BODY);
            }
        }
        return withheld;
    }

    @Override
    public String memoryScope(Joi joi, Conversation conversation) throws Exception {
        UserProfile profile = profileOf(conversation);
        return profile == null ? null : PrivateChatService.memoryScope(profile);
    }

    @Override
    public Class<? extends ChatTemplateData> templateDataClass() {
        return SpicyChatTemplateData.class;
    }

    @Override
    public ChatTemplateData templateData(Joi joi, Conversation conversation) throws Exception {
        PersonaCard card = personaCardService.of(joi);
        GroupMember member = groupChatService.of(conversation);
        World world = personaGroupService.world(member == null ? card.getGroup() : groupPrompts.worldOf(member, card));
        String user = userName(joi, conversation);
        if (user == null) {
            user = personaService.userName();
        }
        SpicyChatTemplateData data = new SpicyChatTemplateData();
        data.setAbout(cardTexts.render(card.getAbout(), joi, user));
        data.setYears(card.getAge() == null ? null : String.valueOf(card.getAge()));
        // with a body that is described she is told how that looks
        data.setLooks(body(joi, conversation) && StringUtils.isNotBlank(bodyService.appearance(bodyService.active(joi))) ? null : cardTexts.render(card.getLooks(), joi, user));
        data.setVideoChat(body(joi, conversation) && seen(joi, conversation));
        data.setFiles(abilityService.allowed(card, Ability.FILES));
        data.setBackstory(cardTexts.render(card.getBackstory(), joi, user));
        data.setExamples(cardTexts.render(card.getExamples(), joi, user));
        data.setWorld(cardTexts.render(world.text(), joi, user));
        data.setLore(cardTexts.render(world.loreText(), joi, user));
        ChatMediumService.Medium medium = member == null ? chatMediumService.effective(card.getMedium(), card.getGroup())
                : chatMediumService.of(conversation);
        data.setMedium(cardTexts.render(medium.text(), joi, user));
        data.setGroupChat(member == null ? null : member.getChat().getName());
        data.setCompany(member == null ? null : groupPrompts.company(member));
        data.setElsewhere(elsewhere.of(joi, conversation));
        // after the snapshot: what is settled goes by when that was made
        data.setMadeUp(lore.settled(joi, conversation));
        data.setCategories(cardTexts.render(Categories.names(world, card), joi, user));
        data.setScheduled(Schedules.scheduled(card));
        data.setRealTime(Schedules.zone(card) != null);
        data.setWeek(cardTexts.render(Schedules.week(card), joi, user));
        data.setNames(nameTools.hint(card));
        data.setMakesUp(abilityService.allowed(card, Ability.LORE));
        data.setRequests(requests.has(card, member));
        return data;
    }

    @Override
    public Date storyStart(Joi joi) throws Exception {
        return personaCardService.storyStart(personaCardService.of(joi));
    }
}
