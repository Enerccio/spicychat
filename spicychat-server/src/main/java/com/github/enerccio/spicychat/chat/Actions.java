package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.turn.SaidPart;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.llm.commons.domain.service.TemplateService;
import com.github.enerccio.spicychat.domain.model.ChatAction;
import com.github.enerccio.spicychat.domain.model.GroupChat;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.WakesUp;
import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.templates.ActionArgumentsTemplateData;
import com.github.enerccio.spicychat.domain.templates.ActionTemplateData;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * What the user can do in a chat instead of writing ({@link ChatAction}). A private chat has the actions of the persona and of the groups she is in, a group chat
 * those of the groups it is in and of the personas who are there. Of two with the same name the nearer one counts.
 */
public class Actions {

    /** The longest value the user can enter. */
    public static final int MAX_ARGUMENT = 1000;
    /** The most values an action can ask for. */
    public static final int MAX_ARGUMENTS = 10;

    /**
     * @param arguments the names of what it asks for; a single one may be empty
     * @param persona   whose it is in a group chat, null for one of a group or in a private chat
     */
    public record Offered(String id, String name, List<String> arguments, String persona) {
    }

    /** @param id of the action @param told what the personas are told @param shown what the chat shows of it */
    public record Done(String id, String told, String shown) {
    }

    /** An action with who it is done to. */
    private record Place(ChatAction action, String persona, String names, PersonaGroup folder) {
    }

    @Autowired
    private TemplateService templateService;
    @Autowired
    private JoiService joiService;
    @Autowired
    @Lazy
    private PersonaCardService personaCardService;
    @Autowired
    @Lazy
    private PersonaGroupService personaGroupService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;
    @Autowired
    @Lazy
    private ChatMediumService chatMediumService;

    /** What the user can do in the chat now, the nearest first. */
    public List<Offered> offered(WakesUp chat) throws Exception {
        return places(chat).stream().map(place -> new Offered(place.action().getKey(), place.action().getName(), place.action().getArguments(), place.persona())).toList();
    }

    /** The actions a persona or a group in the group has without its own: those of the group and of the groups above it. */
    public List<ChatAction> inherited(PersonaGroup group) throws Exception {
        List<Place> places = new ArrayList<>();
        ofGroups(places, new HashSet<>(), group, null);
        return places.stream().map(Place::action).toList();
    }

    private List<Place> places(WakesUp chat) throws Exception {
        List<Place> places = new ArrayList<>();
        if (chat instanceof PrivateChat single) {
            PersonaCard card = personaCardService.of(joiService.find(single.getConversation().getJoi().getId()));
            String name = personaCardService.name(card);
            Set<String> names = new HashSet<>();
            add(places, names, card.getActions(), null, name, card.getGroup());
            ofGroups(places, names, card.getGroup(), name);
            return places;
        }
        GroupChat group = (GroupChat) chat;
        List<PersonaCard> there = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (GroupMember member : groupChatService.present(group)) {
            PersonaCard card = personaCardService.of(joiService.find(member.getConversation().getJoi().getId()));
            there.add(card);
            names.add(personaCardService.name(card));
        }
        ofGroups(places, new HashSet<>(), group.getGroup(), String.join(", ", names));
        for (int i = 0; i < there.size(); i++) {
            // two personas may have actions of the same name: each is done to its own
            add(places, new HashSet<>(), there.get(i).getActions(), names.get(i), names.get(i), there.get(i).getGroup());
        }
        return places;
    }

    private void ofGroups(List<Place> places, Set<String> names, PersonaGroup group, String persona) throws Exception {
        for (PersonaGroup at : personaGroupService.chain(group)) {
            add(places, names, at.getActions(), null, persona, at);
        }
    }

    private static void add(List<Place> places, Set<String> names, List<ChatAction> actions, String persona, String to, PersonaGroup folder) {
        for (ChatAction action : actions) {
            if (names.add(action.getName().toLowerCase(Locale.ROOT))) {
                places.add(new Place(action, persona, to, folder));
            }
        }
    }

    /**
     * The words of an action the chat offers.
     *
     * @throws IllegalArgumentException when the chat has no such action, or a value is missing or too long
     * @param entered what the user entered, in the order the action asks for it
     */
    public Done perform(WakesUp chat, String id, List<String> entered) throws Exception {
        Place place = places(chat).stream().filter(one -> one.action().getKey().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("This chat has no such action any more"));
        ChatAction action = place.action();
        List<String> values = new ArrayList<>();
        for (String asked : action.getArguments()) {
            String value = values.size() < entered.size() ? StringUtils.trimToEmpty(entered.get(values.size())) : "";
            if (value.isEmpty()) {
                throw new IllegalArgumentException("The action \"" + action.getName() + "\" needs " + (asked.isBlank() ? "something" : "\"" + asked + "\"") + " to be entered");
            }
            if (value.length() > MAX_ARGUMENT) {
                throw new IllegalArgumentException("What is entered is longer than " + MAX_ARGUMENT + " characters");
            }
            values.add(value);
        }
        Conversation conversation = chat instanceof PrivateChat single ? single.getConversation() : groupChatService.members((GroupChat) chat).getFirst().getConversation();
        ActionTemplateData data = data(values, conversation, place.names(), chat instanceof PrivateChat single ? single.getProfile().getName() : ((GroupChat) chat).getProfile().getName(),
                place.folder());
        // one after the other with the same data: the second sees what the first set ({{setvar}})
        String shown = StringUtils.isBlank(action.getShown()) ? action.getName() : render(action.getName(), action.getShown(), data);
        String told = render(action.getName(), action.getTold(), data);
        if (told.isEmpty()) {
            throw new IllegalArgumentException("The action \"" + action.getName() + "\" tells nothing");
        }
        return new Done(id, told, shown.isEmpty() ? action.getName() : shown);
    }

    /** What the templates of an action or a request know. @param persona whom it is about, or several names */
    ActionTemplateData data(List<String> values, Conversation conversation, String persona, String user, PersonaGroup folder) throws Exception {
        ActionTemplateData data = values.size() > 1 ? new ActionArgumentsTemplateData(values) : new ActionTemplateData();
        data.names(persona, user);
        data.setArg(values.size() == 1 ? values.getFirst() : "");
        data.setFolder(folder == null ? "" : folder.getName());
        ChatMediumService.Medium medium = chatMediumService.of(conversation);
        data.setMedium(medium == null ? "" : medium.name());
        return data;
    }

    String render(String name, String template, ActionTemplateData data) throws Exception {
        try {
            return StringUtils.strip(templateService.processTemplate(template, "action " + name, data));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("The template of \"" + name + "\" is not valid: " + e.getMessage(), e);
        }
    }

    /** What the user wrote in a message, without what they did; empty for nothing. */
    public static String words(ChatMessage message) {
        return message.shownParts().stream().filter(part -> !part.action()).map(SaidPart::text).filter(StringUtils::isNotBlank).collect(Collectors.joining("\n"));
    }

    /**
     * What is wrong with a template, null for nothing: it does not compile, or it uses a name there is not.
     *
     * @param arguments how many values the action asks for
     */
    public String wrong(String template, int arguments) throws Exception {
        if (StringUtils.isBlank(template)) {
            return null;
        }
        TemplateService.ValidationResult result = templateService.isValidTemplate(template, "action", arguments > 1 ? ActionArgumentsTemplateData.class : ActionTemplateData.class);
        if (!result.isValid()) {
            return result.errorMessage();
        }
        List<String> unknown = new ArrayList<>(result.unknownNames());
        for (int i = 0; arguments > 1 && i < arguments; i++) {
            unknown.remove(ActionArgumentsTemplateData.name(i));
        }
        return unknown.isEmpty() ? null : "{{" + String.join("}}, {{", unknown) + "}}?";
    }
}
