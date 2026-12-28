package com.github.enerccio.spicychat.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.joi.domain.chat.MadeFiles;
import com.github.enerccio.joi.domain.chat.ToolUsage;
import com.github.enerccio.joi.domain.chat.turn.TurnController;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent;
import com.github.enerccio.joi.domain.chat.turn.TurnProperties;
import com.github.enerccio.joi.domain.chat.turn.TurnToolProvider;
import com.github.enerccio.joi.domain.model.impl.AnimationPack;
import com.github.enerccio.joi.domain.model.impl.Body;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.BodyCamera;
import com.github.enerccio.joi.domain.service.BodyService;
import com.github.enerccio.joi.domain.service.JoiWorkspaceService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.service.agent.ShownImages;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualFileException;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualFileSystem;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualPath;
import com.github.enerccio.llm.commons.domain.service.function.FunctionDefinition;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.domain.model.ChatFeature;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.PrivateChat;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.templates.PhotoNoteTemplateData;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * A persona sends a photo of herself, where the medium of the chat has it and she has a 3D body: the server draws it ({@link BodyCamera}), and it
 * is a file of hers, so it stands under her message and goes with it when that is taken back.
 */
public class PhotoTools implements TurnToolProvider {

    private static final Logger log = LoggerFactory.getLogger(PhotoTools.class);

    /** After the reactions. */
    private static final int ORDER = 1040;
    /** How many photos she may take in one turn: each takes some seconds. */
    private static final int MOST = 3;

    public static final String SEND_PHOTO = "send_photo";
    static final String FOLDER = "/photos";
    private static final String DESCRIPTION = "description";
    private static final String SHOWS = "shows";
    private static final String FROM = "from";
    private static final String POSE = "pose";
    private static final String EXPRESSION = "expression";
    /** The property of the turn with the photos she is shown after the round ({@link Album}); there when her model sees images. */
    private static final String ALBUM = "com.github.enerccio.spicychat.photos";

    private record Album(VirtualFileSystem files, ShownImages shown, String user) {
    }

    @Autowired
    private BodyCamera camera;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private BodyService bodyService;
    @Autowired
    private JoiWorkspaceService workspaceService;
    @Autowired
    @Lazy
    private ChatMediumService chatMediumService;
    @Autowired
    @Lazy
    private PrivateChatService privateChatService;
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
        if (conversation == null || !camera.ready() || !chatMediumService.has(conversation, ChatFeature.PHOTOS)) {
            return;
        }
        UserProfile profile = profile(conversation);
        Body body = bodyService.active(event.getJoi());
        if (profile == null || !camera.shows(body)) {
            return;
        }
        Joi joi = event.getJoi();
        VirtualFileSystem files = workspaceService.open(joi, PrivateChatService.memoryScope(profile), JoiWorkspaceService.Access.ALL);
        Album album = event.getAi() != null && event.getAi().isMultimodal() ? new Album(files, new ShownImages(), profile.getName()) : null;
        if (album != null) {
            event.getProperties().put(ALBUM, album);
        }
        MadeFiles made = event.getProperties().get(TurnProperties.FILES_MADE) instanceof MadeFiles of ? of : null;
        event.setFunctions(event.getFunctions().and(FunctionSet.bind(List.of(sendPhoto(body, bodyService.animations(body), bodyService.expressions(body), files, made, album)), this)));
        // it stays in her history: she knows what she sent
        TurnProperties.keep(event.getProperties(), Set.of(SEND_PHOTO));
    }

    private UserProfile profile(Conversation conversation) throws Exception {
        PrivateChat chat = privateChatService.of(conversation);
        GroupMember member = chat == null ? groupChatService.of(conversation) : null;
        return chat != null ? chat.getProfile() : member == null ? null : member.getChat().getProfile();
    }

    /** Words said beside it need no round after it. */
    @Override
    public boolean noAnswer(String function) {
        return SEND_PHOTO.equals(function);
    }

    private FunctionDefinition sendPhoto(Body body, List<AnimationPack> animations, List<String> expressions, VirtualFileSystem files, MadeFiles made, Album album) {
        ObjectNode schema = jackson.createObjectNode();
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        properties.putObject(DESCRIPTION).put("type", "string").put("description", "What is on the photo, in one sentence.");
        ObjectNode shows = properties.putObject(SHOWS).put("type", "string").put("description", "How much of you is on it: your face, you down to the hips, or all of you.");
        shows.putArray("enum").add("face").add("half").add("full");
        ObjectNode from = properties.putObject(FROM).put("type", "string").put("description", "Where it is taken from; the front when left out.");
        from.putArray("enum").add("front").add("side").add("above").add("below").add("behind");
        List<String> poses = animations.stream().map(AnimationPack::getName).filter(StringUtils::isNotBlank).distinct().toList();
        choice(properties, POSE, "The animation you are in the middle of; you just stand when left out.", poses);
        choice(properties, EXPRESSION, "The expression on your face; none when left out.", expressions);
        schema.putArray("required").add(DESCRIPTION).add(SHOWS);
        AtomicInteger taken = new AtomicInteger();
        return FunctionDefinition.dynamic(SEND_PHOTO, "Takes a photo of you as you look now, in what you wear, and sends it with your message. For when you are asked for one, or want to show yourself. "
                + "Write your words in the same answer.", schema, (continuation, arguments) -> {
            try {
                String description = StringUtils.normalizeSpace(text(arguments, DESCRIPTION));
                String framing = StringUtils.defaultIfBlank(text(arguments, SHOWS), "half");
                String pose = text(arguments, POSE);
                String expression = text(arguments, EXPRESSION);
                String known = find(expressions, expression);
                String name = find(poses, pose);
                if (StringUtils.isNotBlank(pose) && name == null) {
                    continuation.fail(poses.isEmpty() ? "You have no poses." : "You have no such pose. Yours: " + String.join(", ", poses));
                    return;
                }
                if (StringUtils.isNotBlank(expression) && known == null) {
                    continuation.fail(expressions.isEmpty() ? "You have no expressions." : "You have no such expression. Yours: " + String.join(", ", expressions));
                    return;
                }
                if (taken.incrementAndGet() > MOST) {
                    continuation.fail("That is enough photos for one message.");
                    return;
                }
                AnimationPack animation = animations.stream().filter(one -> one.getName() != null && one.getName().equals(name)).findFirst().orElse(null);
                String side = StringUtils.defaultIfBlank(text(arguments, FROM), "front").toLowerCase(java.util.Locale.ROOT);
                File photo = camera.take(new BodyCamera.Shot(body, null, animation, known, framing(framing),
                        switch (side) {
                            case "side" -> 50;
                            case "behind" -> 180;
                            // a little beside her, as one holds a phone
                            case "above" -> 15;
                            default -> 0;
                        }, "above".equals(side) ? 25 : "below".equals(side) ? -20 : 0));
                VirtualPath path;
                try {
                    // a name no photo had before, also not one that was taken back: a phone keeps what it has loaded
                    path = files.parse(FOLDER + "/photo-" + UUID.randomUUID().toString().substring(0, 8) + ".jpg");
                    files.writeFile(path, photo.toPath(), files.getLimits().maxAnyFileBytes());
                } finally {
                    Files.deleteIfExists(photo.toPath());
                }
                if (made != null) {
                    made.written(path);
                }
                if (album != null) {
                    album.shown().add(path);
                }
                continuation.complete("The photo is sent: " + path + (StringUtils.isBlank(description) ? "" : ", " + description));
            } catch (VirtualFileException e) {
                continuation.fail("The photo could not be kept: " + e.getMessage());
            } catch (IllegalStateException e) {
                log.warn("A photo of a persona could not be taken: {}", e.getMessage());
                continuation.fail("Your camera does not work now. Say nothing of a photo as if it were sent.");
            } catch (Exception e) {
                log.warn("A photo of a persona could not be taken", e);
                continuation.fail("Your camera does not work now. Say nothing of a photo as if it were sent.");
            }
        });
    }

    /** An empty enum is no valid schema: with none the value is any string, and the call fails. */
    private static void choice(ObjectNode properties, String name, String description, List<String> values) {
        ObjectNode property = properties.putObject(name).put("type", "string").put("description", description);
        if (!values.isEmpty()) {
            values.forEach(property.putArray("enum")::add);
        }
    }

    private static BodyCamera.Framing framing(String text) {
        return switch (text.strip().toLowerCase(java.util.Locale.ROOT)) {
            case "face" -> BodyCamera.Framing.FACE;
            case "full" -> BodyCamera.Framing.FULL;
            default -> BodyCamera.Framing.HALF;
        };
    }

    private static String find(List<String> names, String name) {
        return StringUtils.isBlank(name) ? null : names.stream().filter(one -> one.equalsIgnoreCase(name.strip())).findFirst().orElse(null);
    }

    private static String text(Map<String, Object> arguments, String name) {
        Object value = arguments == null ? null : arguments.get(name);
        return value == null ? null : value.toString();
    }

    /** She sees what she sent, when her model sees images. The message has the role of the user, so it says that the photo is hers and shows her. */
    @Override
    public LLMChatMessage afterRound(TurnController controller) throws Exception {
        LLMChatMessage message = controller.getProperties().get(ALBUM) instanceof Album album ? workspaceService.shownImages(album.files(), album.shown()) : null;
        if (message == null || message.getAttachments() == null || message.getAttachments().isEmpty()) {
            return null;
        }
        PhotoNoteTemplateData data = new PhotoNoteTemplateData();
        data.talkingTo(((Album) controller.getProperties().get(ALBUM)).user());
        data.setSeveral(message.getAttachments().size() > 1 ? "true" : null);
        message.setContent(personaService.render(controller.getJoi(), SpicyPromptField.PHOTO_NOTE, data));
        return message;
    }

    /** What is on the photos she sent with the message, as she described them. */
    public static List<String> descriptions(ChatMessage message) {
        List<String> all = new ArrayList<>();
        if (message != null) {
            for (ToolUsage usage : ToolUsage.fromJson(message.getToolCalls())) {
                if (SEND_PHOTO.equals(usage.name()) && !usage.failed()) {
                    JsonObject arguments = JsonParser.parseString(usage.arguments()).getAsJsonObject();
                    all.add(arguments.has(DESCRIPTION) ? StringUtils.normalizeSpace(arguments.get(DESCRIPTION).getAsString()) : "");
                }
            }
        }
        return all;
    }

    /** Whether a file is shown as a picture, by its name. */
    public static boolean isPicture(String path) {
        return pictureType(path) != null;
    }

    /** The type a picture is served with, null for a file that is none. Never one that could be a page. */
    public static String pictureType(String path) {
        return switch (StringUtils.substringAfterLast(StringUtils.defaultString(path), ".").toLowerCase(java.util.Locale.ROOT)) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            case "gif" -> "image/gif";
            default -> null;
        };
    }
}
