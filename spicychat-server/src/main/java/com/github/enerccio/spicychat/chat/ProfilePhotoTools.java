package com.github.enerccio.spicychat.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.joi.domain.chat.turn.TurnController;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent;
import com.github.enerccio.joi.domain.chat.turn.TurnToolProvider;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.persona.JoiPromptField;
import com.github.enerccio.joi.domain.service.ChatImageService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.joi.domain.templates.ToolImagesTemplateData;
import com.github.enerccio.llm.commons.domain.service.function.FunctionDefinition;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.llm.commons.domain.service.inference.LLMAttachment;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.ProfilePhoto;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * The photos in the profile the user chats as: a list with what the user says is on them, and one of them to look at. Only for a model that sees
 * images; which model it is known, so its functions stay the same from turn to turn, also when the profile has no photos.
 */
public class ProfilePhotoTools implements TurnToolProvider {

    private static final Logger log = LoggerFactory.getLogger(ProfilePhotoTools.class);

    /** After those of a private chat. */
    private static final int ORDER = 1020;

    public static final String LIST = "list_profile_photos";
    public static final String VIEW = "view_profile_photo";
    private static final String NUMBER = "number";
    /** The property of the turn with the uuids of the photos she asked for in this round. */
    private static final String ASKED = "com.github.enerccio.spicychat.profilePhotos";

    @Autowired
    @Lazy
    private PrivateChatService privateChatService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;
    @Autowired
    private ChatImageService chatImageService;
    @Autowired
    private PersonaService personaService;

    private final ObjectMapper jackson = new ObjectMapper();

    private interface Answer {
        String of(UserProfile profile) throws Exception;
    }

    @Override
    public int order() {
        return ORDER;
    }

    @Override
    public void collect(TurnControllerEvent event) throws Exception {
        Conversation conversation = event.getInput() == null ? null : event.getInput().conversation();
        if (conversation == null || event.getAi() == null || !event.getAi().isMultimodal() || profile(conversation) == null) {
            return;
        }
        Queue<String> asked = new ConcurrentLinkedQueue<>();
        event.getProperties().put(ASKED, asked);
        ObjectNode none = jackson.createObjectNode();
        none.put("type", "object");
        none.putObject("properties");
        ObjectNode number = jackson.createObjectNode();
        number.put("type", "object");
        number.putObject("properties").putObject(NUMBER).put("type", "integer").put("description", "The number of the photo in the list.");
        number.putArray("required").add(NUMBER);
        event.setFunctions(event.getFunctions().and(FunctionSet.bind(List.of(
                FunctionDefinition.dynamic(LIST, "Lists the photos in the profile of the user you chat with, each with a number and what they wrote about it. Use it when you want to know what they "
                                + "look like or are curious about them, or when they mention their photos. " + VIEW + " shows you one.", none,
                        (continuation, _) -> answer(continuation::complete, continuation::fail, conversation, ProfilePhotoTools::list)),
                FunctionDefinition.dynamic(VIEW, "Shows you one of the photos in the profile of the user you chat with, by its number in " + LIST + ".", number,
                        (continuation, arguments) -> answer(continuation::complete, continuation::fail, conversation,
                                profile -> view(profile, arguments == null ? null : arguments.get(NUMBER), asked)))), this)));
    }

    /** As it is now: the user may have added a photo since the turn began. */
    private UserProfile profile(Conversation conversation) throws Exception {
        PrivateChat chat = privateChatService.of(conversation);
        if (chat != null) {
            return chat.getProfile();
        }
        GroupMember member = groupChatService.of(conversation);
        return member == null ? null : member.getChat().getProfile();
    }

    private void answer(java.util.function.Consumer<String> complete, java.util.function.Consumer<String> fail, Conversation conversation, Answer answer) {
        String text;
        try {
            text = answer.of(profile(conversation));
        } catch (IllegalArgumentException e) {
            fail.accept(e.getMessage());
            return;
        } catch (Exception e) {
            log.warn("The photos of a profile could not be read", e);
            fail.accept("The photos could not be read.");
            return;
        }
        complete.accept(text);
    }

    private static String list(UserProfile profile) {
        List<ProfilePhoto> photos = profile.getPhotos();
        if (photos.isEmpty()) {
            return profile.getName() + " has no photos in the profile.";
        }
        StringBuilder text = new StringBuilder("The photos in the profile of ").append(profile.getName()).append(':');
        for (int i = 0; i < photos.size(); i++) {
            text.append('\n').append(i + 1).append(". ").append(describe(photos.get(i)));
        }
        return text.toString();
    }

    private static String describe(ProfilePhoto photo) {
        return StringUtils.defaultIfBlank(StringUtils.normalizeSpace(photo.getDescription()), "(nothing is written about it)");
    }

    private String view(UserProfile profile, Object wanted, Queue<String> asked) throws Exception {
        List<ProfilePhoto> photos = profile.getPhotos();
        if (photos.isEmpty()) {
            throw new IllegalArgumentException(profile.getName() + " has no photos in the profile.");
        }
        int number;
        try {
            number = wanted instanceof Number given ? given.intValue() : Integer.parseInt(String.valueOf(wanted).strip());
        } catch (NumberFormatException e) {
            number = 0;
        }
        if (number < 1 || number > photos.size()) {
            throw new IllegalArgumentException("There is no photo with that number: they go from 1 to " + photos.size() + ".");
        }
        ProfilePhoto photo = photos.get(number - 1);
        if (chatImageService.find(photo.getPicture()) == null) {
            throw new IllegalArgumentException("That photo is gone.");
        }
        if (!asked.contains(photo.getPicture())) {
            asked.add(photo.getPicture());
        }
        return "Photo " + number + ", " + describe(photo) + ": it follows in the next message.";
    }

    @Override
    public boolean readOnly(String function) {
        return Set.of(LIST, VIEW).contains(function);
    }

    /** The photos she asked for: the result of a function is text only. They are not kept with her message, she can look again. */
    @Override
    public LLMChatMessage afterRound(TurnController controller) throws Exception {
        if (!(controller.getProperties().get(ASKED) instanceof Queue<?> asked) || asked.isEmpty()) {
            return null;
        }
        LLMChatMessage message = LLMChatMessage.of(LLMRole.USER, "");
        boolean any = false;
        for (Object uuid = asked.poll(); uuid != null; uuid = asked.poll()) {
            LLMAttachment photo = chatImageService.attachment((String) uuid);
            if (photo != null) {
                message.addAttachment(photo);
                any = true;
            }
        }
        if (!any) {
            return null;
        }
        ToolImagesTemplateData data = new ToolImagesTemplateData();
        data.setTools(VIEW);
        message.setContent(personaService.render(controller.getJoi(), JoiPromptField.TOOL_IMAGES, data));
        return message;
    }
}
