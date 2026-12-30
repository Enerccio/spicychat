package com.github.enerccio.spicychat.api;

import com.github.enerccio.joi.api.ApiCall;
import com.github.enerccio.joi.api.ApiSink;
import com.github.enerccio.joi.api.JoiApi;
import com.github.enerccio.joi.api.JoiApi.ApiException;
import com.github.enerccio.joi.api.JoiApiRoute;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.model.impl.Body;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.persona.MoodFace;
import com.github.enerccio.joi.domain.service.BodyService;
import com.github.enerccio.joi.domain.service.ChatImageService;
import com.github.enerccio.joi.domain.service.ChatMessageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.JoiaService;
import com.github.enerccio.joi.domain.service.JoiWorkspaceService;
import com.github.enerccio.joi.domain.service.ModelService;
import com.github.enerccio.joi.tts.audio.AudioKind;
import com.github.enerccio.llm.commons.domain.model.ExtendableEntity;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.security.model.ApiKey;
import com.github.enerccio.llm.commons.domain.security.service.ApiKeyService;
import com.github.enerccio.llm.commons.domain.security.service.ApiKeyService.Principal;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualFileSystem;
import com.github.enerccio.llm.commons.domain.service.agent.VirtualPath;
import com.github.enerccio.spicychat.api.ApiRecords.*;
import com.github.enerccio.spicychat.chat.Actions;
import com.github.enerccio.spicychat.chat.GroupTalk;
import com.github.enerccio.spicychat.chat.NewMessages;
import com.github.enerccio.spicychat.chat.PrivateTalk;
import com.github.enerccio.spicychat.chat.Reactions;
import com.github.enerccio.spicychat.chat.Schedules;
import com.github.enerccio.spicychat.chat.WakeSettings;
import com.github.enerccio.spicychat.chat.Wakes;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.*;
import com.github.enerccio.spicychat.domain.service.GroupChatService.SentFile;
import com.github.enerccio.spicychat.push.PushDevices;
import com.github.enerccio.spicychat.ui.video.VideoStage;
import com.github.enerccio.spicychat.video.VideoChats;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/**
 * The calls of the application beside the core's ({@code openapi-spicychat.yaml}): the overview, private and group chats alike, what happens in them as
 * streams of events, the video chat, wake-ups and the push notifications of a phone.
 */
public class ChatsApi implements JoiApiRoute {

    private static final Logger log = LoggerFactory.getLogger(ChatsApi.class);
    static final int MAX_TEXT = 20_000;
    static final int PAGE = 50;
    static final int MAX_PAGE = 200;
    static final int MAX_FILES = 10;
    private static final int BIO = 180;

    @Autowired
    private PictureService pictureService;
    @Autowired
    @Lazy
    private JoiApi joiApi;
    @Autowired
    private PersonaGroupService personaGroupService;
    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private UserProfileService userProfileService;
    @Autowired
    private PrivateChatService privateChatService;
    @Autowired
    private GroupChatService groupChatService;
    @Autowired
    @Lazy
    private GroupTalk groupTalk;
    @Autowired
    private PrivateTalk privateTalk;
    @Autowired
    @Lazy
    private VideoChats videoChats;
    @Autowired
    @Lazy
    private Wakes wakes;
    @Autowired
    @Lazy
    private ChatService chatService;
    @Autowired
    private ChatMessageService chatMessageService;
    @Autowired
    private ChatImageService chatImageService;
    @Autowired
    private JoiService joiService;
    @Autowired
    private JoiWorkspaceService workspaceService;
    @Autowired
    private BodyService bodyService;
    @Autowired
    private ModelService modelService;
    @Autowired
    private JoiaService joiaService;
    @Autowired
    private ResourceService resourceService;
    @Autowired
    private ApiKeyService apiKeyService;
    @Autowired
    private NewMessages newMessages;
    @Autowired
    private PushDevices pushDevices;
    @Autowired
    private Uploads uploads;
    @Autowired
    private Entries entries;
    @Autowired
    private Reactions reactions;
    @Autowired
    private Actions actions;
    @Autowired
    private ChatMediumService chatMediumService;
    @Autowired
    private LiveStream liveStream;

    private final Gson gson = new GsonBuilder().serializeNulls().create();

    /** What a call answers when it is one JSON object. */
    private interface Answer {
        Record of(ApiCall call, List<String> path, Principal principal) throws Exception;
    }

    private Endpoint json(String method, String path, Answer answer) {
        return new Endpoint(method, path, (call, segments, principal, sink) -> joiApi.json(sink, 200, answer.of(call, segments, principal)));
    }

    /** A call of a chat that answers nothing but that it was done. */
    private Endpoint act(String path, Action action) {
        return json("POST", "chats/*/" + path, (call, segments, principal) -> {
            action.run(call, chat(segments.get(1)), principal);
            return Ok.OK;
        });
    }

    private interface Action {
        void run(ApiCall call, WakesUp chat, Principal principal) throws Exception;
    }

    @Override
    public List<Endpoint> endpoints() {
        return List.of(
                json("GET", "overview", (_, _, _) -> overview()),
                new Endpoint("GET", "pictures/*", (call, path, _, sink) -> picture(call, path.get(1), sink)),
                json("POST", "personas/*/chat", (call, path, _) -> open(call, path.get(1))),
                json("GET", "chats/*", (_, path, _) -> info(chat(path.get(1)))),
                json("GET", "chats/*/entries", (call, path, _) -> page(call, chat(path.get(1)))),
                new Endpoint("GET", "chats/*/events", (_, path, principal, sink) -> liveStream.run(sink, valid(principal), watch(chat(path.get(1))))),
                new Endpoint("GET", "chats/*/video", (_, path, principal, sink) -> liveStream.run(sink, valid(principal), video(chat(path.get(1))))),
                new Endpoint("GET", "chats/*/files/*", (_, path, _, sink) -> file(chat(path.get(1)), path.get(3), sink)),
                json("GET", "chats/*/after/*", (_, path, _) -> new TakenBack(countAfter(chat(path.get(1)), path.get(3)), null)),
                json("GET", "chats/*/wakes", (_, path, _) -> times(wakes.settings(chat(path.get(1))))),
                json("PUT", "chats/*/wakes", (call, path, _) -> setWakes(call, chat(path.get(1)))),
                act("say", this::say),
                act("act", (call, chat, _) -> act(call, chat)),
                act("stop", (_, chat, _) -> stop(chat)),
                act("hush", (_, chat, _) -> hush(chat)),
                act("seen", (_, chat, _) -> seen(chat)),
                json("POST", "chats/*/undo", (_, path, _) -> undo(chat(path.get(1)))),
                json("POST", "chats/*/rollback", (call, path, _) -> rollBack(call, chat(path.get(1)))),
                act("regenerate", (call, chat, _) -> regenerate(call, chat)),
                act("react", (call, chat, _) -> react(call, chat)),
                act("answer", (call, chat, _) -> answer(call, chat)),
                act("talk", (_, chat, _) -> groupTalk.letThemTalk(group(chat))),
                act("speak", (call, chat, _) -> speak(call, chat)),
                new Endpoint("POST", "uploads", (call, _, principal, sink) -> {
                    try (InputStream in = call.bodyStream()) {
                        joiApi.json(sink, 200, uploads.receive(principal.user().getId(), call.query().get("name"), in));
                    }
                }, Uploads.MAX_BYTES),
                new Endpoint("GET", "events", (_, _, principal, sink) -> liveStream.run(sink, valid(principal), messages(principal))),
                json("GET", "push", (_, _, principal) -> pushDevices.state(principal.key())),
                json("PUT", "push", (call, _, principal) -> pushDevices.register(principal.key(), read(call, PushRegistration.class))),
                json("DELETE", "push", (_, _, principal) -> {
                    pushDevices.forget(principal.key());
                    return pushDevices.state(principal.key());
                }));
    }

    // --- the overview ---

    private Overview overview() throws Exception {
        List<GroupTile> groups = new ArrayList<>();
        addGroups(null, groups);
        Map<Long, Long> unread = privateChatService.countUnread();
        List<PersonaTile> personas = new ArrayList<>();
        for (PersonaCard card : personaCardService.findPersonas()) {
            String name = personaCardService.name(card);
            personas.add(new PersonaTile(card.getUuid(), card.getJoi().getUuid(), name, card.getAge(), about(card, name), Schedules.now(card, name), id(card.getGroup()), card.getPicture(),
                    unread.getOrDefault(card.getJoi().getId(), 0L)));
        }
        Map<Long, Long> unreadLines = groupChatService.countUnread();
        List<GroupChatTile> chats = new ArrayList<>();
        for (GroupChat chat : groupChatService.findChats()) {
            List<String> names = new ArrayList<>();
            for (GroupMember member : groupChatService.present(chat)) {
                names.add(groupChatService.name(member));
            }
            chats.add(new GroupChatTile(chat.getUuid(), chat.getName(), id(chat.getGroup()), chat.getPicture(), names, unreadLines.getOrDefault(chat.getId(), 0L)));
        }
        return new Overview(groups, personas, chats, userProfileService.findProfiles().stream().map(ChatsApi::profile).toList());
    }

    /** Each group before those in it, in the order of the page. */
    private void addGroups(PersonaGroup parent, List<GroupTile> groups) throws Exception {
        for (PersonaGroup group : personaGroupService.findChildren(parent)) {
            groups.add(new GroupTile(group.getUuid(), group.getName(), id(parent), group.getPicture()));
            addGroups(group, groups);
        }
    }

    private static String id(PersonaGroup group) {
        return group == null ? null : group.getUuid();
    }

    /** The start of what is written about her, with the names in it. */
    private static String about(PersonaCard card, String name) {
        String text = StringUtils.defaultIfBlank(card.getAbout(), StringUtils.defaultString(card.getLooks())).replace("{{char}}", name).replace("{{user}}", "you");
        return StringUtils.abbreviate(StringUtils.normalizeSpace(text), BIO);
    }

    private static Profile profile(UserProfile profile) {
        return new Profile(profile.getUuid(), profile.getHandle(), profile.getPicture(), profile.isPreferred());
    }

    private void picture(ApiCall call, String id, ApiSink sink) throws Exception {
        Resource resource = resourceService.findForUser(id);
        File file = resource == null || !StringUtils.startsWith(resource.getMimeType(), "image/") ? null : resourceService.getResourceFile(resource);
        if (file == null || !file.isFile()) {
            throw new ApiException(404, "not_found", "No picture " + id);
        }
        JoiApi.file(call, sink, file, id, "image/jpeg", "picture-" + id + ".jpg");
    }

    // --- a chat ---

    private Chat open(ApiCall call, String id) throws Exception {
        PersonaCard card = personaCardService.findForUser(id);
        if (card == null || card.isDeleted()) {
            throw new ApiException(404, "not_found", "No persona " + id);
        }
        String asked = StringUtils.isBlank(call.text()) ? null : read(call, OpenChat.class).profile();
        UserProfile profile = asked == null ? userProfileService.preferred() : userProfileService.findForUser(asked);
        if (profile == null || profile.isDeleted()) {
            throw new ApiException(404, "not_found", "No profile " + asked);
        }
        return info(privateChatService.open(card, profile));
    }

    /** The private or group chat of the user with the id. */
    private WakesUp chat(String id) throws Exception {
        PrivateChat chat = privateChatService.findForUser(id);
        if (chat != null && !chat.isDeleted() && !chat.getConversation().isDeleted()) {
            return chat;
        }
        GroupChat group = groupChatService.findForUser(id);
        if (group != null && !group.isDeleted()) {
            return group;
        }
        throw new ApiException(404, "not_found", "No chat " + id);
    }

    private static GroupChat group(WakesUp chat) {
        if (chat instanceof GroupChat group) {
            return group;
        }
        throw new IllegalArgumentException("This is no group chat");
    }

    private static PrivateChat single(WakesUp chat) {
        if (chat instanceof PrivateChat single) {
            return single;
        }
        throw new IllegalArgumentException("This is no private chat");
    }

    private Joi joi(PrivateChat chat) throws Exception {
        return joiService.find(chat.getConversation().getJoi().getId());
    }

    private Chat info(WakesUp chat) throws Exception {
        if (chat instanceof GroupChat group) {
            List<ChatMember> members = new ArrayList<>();
            boolean images = false;
            for (GroupMember member : groupChatService.present(group)) {
                PersonaCard card = entries.card(member);
                members.add(new ChatMember(member.getUuid(), card.getUuid(), personaCardService.name(card), card.getPicture()));
                Joi joi = joiService.find(card.getJoi().getId());
                images |= chatImageService.canSee(joi, chatService.chatModel(joi, member.getConversation()));
            }
            return new Chat(group.getUuid(), "group", group.getName(), group.getPicture(), null, null, profile(group.getProfile()), members, images, false, groupTalk.busy(group),
                    chatMediumService.effective(group.getMedium(), group.getGroup()).has(ChatFeature.REACTIONS), deeds(group));
        }
        PrivateChat single = (PrivateChat) chat;
        Joi joi = joi(single);
        PersonaCard card = personaCardService.of(joi);
        return new Chat(single.getUuid(), "private", personaCardService.name(card), card.getPicture(), card.getUuid(), joi.getUuid(), profile(single.getProfile()), List.of(),
                chatImageService.canSee(joi, chatService.chatModel(joi)), VideoStage.shows(joi, bodyService, modelService), !chatService.unanswered(joi, single.getConversation()).isEmpty(),
                chatMediumService.has(single.getConversation(), ChatFeature.REACTIONS), deeds(single));
    }

    private TalkPage page(ApiCall call, WakesUp chat) throws Exception {
        int limit = PAGE;
        if (StringUtils.isNotBlank(call.query().get("limit"))) {
            try {
                limit = Integer.parseInt(call.query().get("limit").strip());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("limit is not a number");
            }
            if (limit < 1 || limit > MAX_PAGE) {
                throw new IllegalArgumentException("limit is 1 to " + MAX_PAGE);
            }
        }
        String before = call.query().get("before");
        List<TalkEntry> list = new ArrayList<>();
        boolean more;
        if (chat instanceof GroupChat group) {
            List<GroupLine> lines = StringUtils.isBlank(before) ? groupChatService.findLatest(group, limit + 1) : groupChatService.findBefore(line(group, before), limit + 1);
            more = lines.size() > limit;
            for (GroupLine line : more ? lines.subList(1, lines.size()) : lines) {
                list.add(entries.of(line));
            }
        } else {
            PrivateChat single = (PrivateChat) chat;
            Joi joi = joi(single);
            List<ChatMessage> messages = StringUtils.isBlank(before) ? chatMessageService.findLatest(joi, single.getConversation(), limit + 1)
                    : chatMessageService.findBefore(joi, message(single, before), limit + 1);
            more = messages.size() > limit;
            for (ChatMessage message : more ? messages.subList(1, messages.size()) : messages) {
                list.addAll(entries.of(single, message));
            }
        }
        return new TalkPage(info(chat), list, more);
    }

    private ChatMessage message(PrivateChat chat, String id) throws Exception {
        Long found = StringUtils.isBlank(id) ? null : chatMessageService.find(id);
        ChatMessage message = found == null ? null : chatMessageService.find(found);
        if (message == null || message.isDeleted() || message.getConversation() == null || !message.getConversation().getId().equals(chat.getConversation().getId())) {
            throw new ApiException(404, "not_found", "No message " + id);
        }
        return message;
    }

    private GroupLine line(GroupChat chat, String id) throws Exception {
        GroupLine line = StringUtils.isBlank(id) ? null : groupChatService.findLine(chat, id);
        if (line == null) {
            throw new ApiException(404, "not_found", "No line " + id);
        }
        return line;
    }

    /** A file of the chat: one a persona has in it, or one the user sent into a group chat. */
    private void file(WakesUp chat, String encoded, ApiSink sink) throws Exception {
        String id;
        try {
            id = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new ApiException(404, "not_found", "No file " + encoded);
        }
        if (!id.startsWith(Entries.WORKSPACE)) {
            // a file of a line of this chat, nothing else of the user
            Resource resource = chat instanceof GroupChat group && groupChatService.sentIn(group, id) ? resourceService.findForUser(id) : null;
            File file = resource == null ? null : resourceService.getResourceFile(resource);
            if (file == null || !file.isFile()) {
                throw new ApiException(404, "not_found", "No file " + id);
            }
            sink.file(200, "application/octet-stream", file, disposition(resource.getOriginalName()));
            return;
        }
        String owned = id.substring(Entries.WORKSPACE.length());
        Joi joi;
        if (chat instanceof PrivateChat single) {
            joi = joi(single);
        } else {
            // in a group the member comes before the path: each has files of their own
            GroupMember member = member((GroupChat) chat, StringUtils.substringBefore(owned, "/"));
            joi = joiService.find(member.getConversation().getJoi().getId());
            owned = "/" + StringUtils.substringAfter(owned, "/");
        }
        VirtualPath path;
        VirtualFileSystem files = workspaceService.open(joi, PrivateChatService.memoryScope(profileOf(chat)), JoiWorkspaceService.Access.ALL);
        File copy = Files.createTempFile("spicychat-file", null).toFile();
        try {
            try {
                path = files.parse(owned);
                try (InputStream in = files.open(path)) {
                    Files.copy(in, copy.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException | RuntimeException e) {
                throw new ApiException(404, "not_found", "The file is not there any more");
            }
            sink.file(200, "application/octet-stream", copy, disposition(path.getName()));
        } finally {
            Files.deleteIfExists(copy.toPath());
        }
    }

    private static UserProfile profileOf(WakesUp chat) {
        return chat instanceof GroupChat group ? group.getProfile() : ((PrivateChat) chat).getProfile();
    }

    private static Map<String, String> disposition(String name) {
        return Map.of("Content-Disposition", "attachment; filename*=UTF-8''" + java.net.URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20"),
                "X-Content-Type-Options", "nosniff");
    }

    private GroupMember member(GroupChat chat, String id) throws Exception {
        return groupChatService.members(chat).stream().filter(member -> member.getUuid().equals(id)).findFirst()
                .orElseThrow(() -> new ApiException(404, "not_found", "No member " + id));
    }

    // --- what the user does ---

    private void say(ApiCall call, WakesUp chat, Principal principal) throws Exception {
        Say say = read(call, Say.class);
        String text = StringUtils.strip(StringUtils.defaultString(say.text()));
        if (text.isEmpty() && say.imagesOrEmpty().isEmpty() && say.filesOrEmpty().isEmpty()) {
            throw new IllegalArgumentException("There is nothing to say");
        }
        if (text.length() > MAX_TEXT) {
            throw new IllegalArgumentException("The text is longer than " + MAX_TEXT + " characters");
        }
        if (say.filesOrEmpty().size() > MAX_FILES) {
            throw new IllegalArgumentException("At most " + MAX_FILES + " files go with a message");
        }
        Long user = principal.user().getId();
        List<SentFile> files = uploads.take(user, say.filesOrEmpty());
        try {
            if (chat instanceof GroupChat group) {
                groupTalk.say(group, text, say.imagesOrEmpty(), files);
                return;
            }
            PrivateChat single = (PrivateChat) chat;
            hush(single);
            privateTalk.say(single, text, say.imagesOrEmpty(), files, (stored, why) -> {
                if (!stored) {
                    uploads.putBack(user, say.filesOrEmpty(), files);
                }
                if (!stored || why != null) {
                    failures.tell(single.getUuid(), new TalkFailed(why, stored ? null : text));
                }
            });
        } catch (com.github.enerccio.llm.commons.domain.service.agent.VirtualFileException e) {
            uploads.putBack(user, say.filesOrEmpty(), files);
            throw new IllegalArgumentException(e.getMessage());
        } catch (Exception e) {
            uploads.putBack(user, say.filesOrEmpty(), files);
            throw e;
        }
    }

    private void act(ApiCall call, WakesUp chat) throws Exception {
        Act act = read(call, Act.class);
        Actions.Done done = actions.perform(chat, act.action(), act.entered());
        if (chat instanceof GroupChat group) {
            groupTalk.act(group, done);
            return;
        }
        PrivateChat single = (PrivateChat) chat;
        hush(single);
        privateTalk.act(single, done, (stored, why) -> {
            if (!stored || why != null) {
                failures.tell(single.getUuid(), new TalkFailed(why, null));
            }
        });
    }

    private List<ChatDeed> deeds(WakesUp chat) throws Exception {
        return actions.offered(chat).stream().map(one -> new ChatDeed(one.id(), one.name(), !one.arguments().isEmpty(), one.arguments(), one.persona())).toList();
    }

    private void stop(WakesUp chat) throws Exception {
        if (chat instanceof GroupChat group) {
            groupTalk.stop(group);
        } else {
            videoChats.hush(((PrivateChat) chat).getConversation());
            chatService.stop(joi((PrivateChat) chat), ((PrivateChat) chat).getConversation());
        }
    }

    /** She stops speaking; what she writes goes on. */
    private void hush(WakesUp chat) throws Exception {
        PrivateChat single = single(chat);
        if (videoChats.isOpen(single.getConversation())) {
            videoChats.hush(single.getConversation());
        }
    }

    private void seen(WakesUp chat) throws Exception {
        if (chat instanceof GroupChat group) {
            groupChatService.seen(group);
        } else {
            privateChatService.seen((PrivateChat) chat);
        }
    }

    private TakenBack undo(WakesUp chat) throws Exception {
        if (chat instanceof GroupChat group) {
            List<GroupLine> gone = groupTalk.undo(group);
            return new TakenBack(gone.size(), gone.isEmpty() || gone.getFirst().getShown() != null ? null : gone.getFirst().getText());
        }
        List<ChatMessage> gone = privateChatService.undo((PrivateChat) chat);
        return new TakenBack(gone.size(), gone.isEmpty() ? null : StringUtils.trimToNull(Actions.words(gone.getFirst())));
    }

    private int countAfter(WakesUp chat, String exchange) throws Exception {
        return chat instanceof GroupChat group ? groupChatService.countAfter(line(group, exchange)) : privateChatService.countAfter(message((PrivateChat) chat, exchange));
    }

    private TakenBack rollBack(ApiCall call, WakesUp chat) throws Exception {
        String exchange = read(call, RollBack.class).exchange();
        return new TakenBack(chat instanceof GroupChat group ? groupTalk.rollBackTo(line(group, exchange)).size()
                : privateChatService.rollBackTo(message((PrivateChat) chat, exchange)).size(), null);
    }

    private void regenerate(ApiCall call, WakesUp chat) throws Exception {
        String exchange = read(call, RollBack.class).exchange();
        if (chat instanceof GroupChat group) {
            groupTalk.regenerate(line(group, exchange));
            return;
        }
        PrivateChat single = (PrivateChat) chat;
        ChatMessage message = message(single, exchange);
        hush(single);
        privateTalk.regenerate(single, message, (words, why) -> {
            if (words != null || why != null) {
                failures.tell(single.getUuid(), new TalkFailed(why, words));
            }
        });
    }

    private void answer(ApiCall call, WakesUp chat) throws Exception {
        InvitationAnswer answer = read(call, InvitationAnswer.class);
        if (answer.accepted() == null) {
            throw new IllegalArgumentException("There is no answer");
        }
        GroupLine line = chat instanceof GroupChat group ? line(group, answer.exchange()) : null;
        if (line == null) {
            PrivateChat single = (PrivateChat) chat;
            privateTalk.answer(single, answer.exchange(), answer.accepted(), (stored, why) -> {
                if (!stored || why != null) {
                    failures.tell(single.getUuid(), new TalkFailed(why, null));
                }
            });
            hush(single);
            return;
        }
        if (line.getKind() == GroupLineKind.PERSONA) {
            groupTalk.answer((GroupChat) chat, line.getUuid(), answer.accepted());
            return;
        }
        if (line.getKind() != GroupLineKind.INVITATION) {
            throw new IllegalArgumentException("Nothing was asked here");
        }
        if (line.getAccepted() != null) {
            throw new IllegalStateException("The invitation was answered already");
        }
        groupTalk.answer(line, answer.accepted());
    }

    private void react(ApiCall call, WakesUp chat) throws Exception {
        React react = read(call, React.class);
        String emoji = StringUtils.trimToNull(react.emoji());
        if (chat instanceof GroupChat group) {
            reactions.react(line(group, react.exchange()), emoji);
        } else {
            reactions.react((PrivateChat) chat, message((PrivateChat) chat, react.exchange()), emoji);
        }
    }

    /** What stands at an exchange after a change. */
    private TalkReactions reactions(WakesUp chat, String exchange) throws Exception {
        return new TalkReactions(exchange, Entries.list(chat instanceof GroupChat group ? Reactions.on(line(group, exchange))
                : Reactions.onHers(message((PrivateChat) chat, exchange), ((PrivateChat) chat).getProfile())));
    }

    private Registration reacting(WakesUp chat, LiveStream.Line line) {
        return reactions.watch(chat, exchange -> line.later("reactions", () -> reactions(chat, exchange)));
    }

    /** Someone in the chat has another picture: the phone reads the chat anew. */
    private Registration pictured(LiveStream.Line line, Predicate<ExtendableEntity> isIn, Consumer<ExtendableEntity> before) {
        return pictureService.watch(owner -> {
            if (isIn.test(owner)) {
                before.accept(owner);
                line.send("reload", new Nothing());
            }
        });
    }

    private static boolean same(ExtendableEntity a, ExtendableEntity b) {
        return a.getUuid().equals(b.getUuid());
    }

    private void speak(ApiCall call, WakesUp chat) throws Exception {
        groupTalk.letSpeak(member(group(chat), read(call, NextSpeaker.class).member()));
    }

    // --- wake-ups and notifications ---

    private static WakeTimes times(WakeSettings settings) {
        return new WakeTimes(settings.on(), settings.shortest(), settings.longest(), settings.quietFrom(), settings.quietTo(), settings.most(), settings.zone());
    }

    private WakeTimes setWakes(ApiCall call, WakesUp chat) throws Exception {
        WakeTimes asked = read(call, WakeTimes.class);
        wakes.save(chat, new WakeSettings(asked.on(), asked.shortest(), asked.longest(), asked.quietFrom(), asked.quietTo(), asked.most(), asked.zone()));
        return times(wakes.settings(chat));
    }

    // --- the streams ---

    /** The streams that are told when what the user said in a private chat did not work out. */
    private final Failures failures = new Failures();

    private static final class Failures {
        private final Map<String, List<LiveStream.Line>> lines = new java.util.concurrent.ConcurrentHashMap<>();

        Registration add(String chat, LiveStream.Line line) {
            List<LiveStream.Line> list = lines.computeIfAbsent(chat, _ -> new java.util.concurrent.CopyOnWriteArrayList<>());
            list.add(line);
            return () -> list.remove(line);
        }

        void tell(String chat, TalkFailed failed) {
            lines.getOrDefault(chat, List.of()).forEach(line -> line.send("failed", failed));
        }
    }

    private BooleanSupplier valid(Principal principal) {
        ApiKey key = principal.key();
        return () -> {
            try {
                ApiKey now = key == null ? null : apiKeyService.find(key.getId());
                return key == null || now != null && !now.isDeleted();
            } catch (Exception e) {
                log.debug("The credentials of a stream could not be read", e);
                return true;
            }
        };
    }

    /** What the personas write, in whichever chat. */
    private LiveStream.Source messages(Principal principal) {
        return line -> newMessages.watch(principal.user().getId(), message -> line.send("message", new NewMessageEvent(message.chat(), message.who(), message.where(), message.woke())));
    }

    private LiveStream.Source watch(WakesUp chat) {
        return chat instanceof GroupChat group ? line -> watch(group, line) : line -> watch((PrivateChat) chat, line);
    }

    private Registration watch(PrivateChat chat, LiveStream.Line line) throws Exception {
        Joi joi = joi(chat);
        PersonaCard card = personaCardService.of(joi);
        String name = personaCardService.name(card);
        Registration feed = chatService.watch(joi, chat.getConversation(), new ChatService.Feed() {
            @Override
            public void queued(String turn, TurnInput input, Date at) {
                line.later("typing", () -> typing(chat, card, name, turn, input, at));
            }

            @Override
            public void text(String turn, String delta) {
                line.send("text", new TalkText(turn, delta));
            }

            @Override
            public void finished(String turn, ChatMessage message) {
                line.later("entries", () -> new TalkEntries(turn, message == null ? List.of() : entries.of(chat, message)));
            }

            @Override
            public void logged(ChatMessage message) {
                line.later("entries", () -> new TalkEntries(null, entries.of(chat, message)));
            }

            @Override
            public void takenBack(ChatMessage first) {
                line.send("reload", new Nothing());
            }
        });
        Registration failed = failures.add(chat.getUuid(), line);
        Registration reacted = reacting(chat, line);
        Registration pictured = pictured(line, owner -> same(owner, card) || same(owner, chat.getProfile()), owner -> {
            // the entries of the stream are made from these
            if (owner instanceof PersonaCard now) {
                card.setPicture(now.getPicture());
            } else if (owner instanceof UserProfile now) {
                chat.getProfile().setPicture(now.getPicture());
            }
        });
        List<ChatService.Unanswered> waiting = chatService.unanswered(joi, chat.getConversation());
        line.send("busy", new Busy(!waiting.isEmpty()));
        for (ChatService.Unanswered turn : waiting) {
            // one that is answered by the time this is sent has been told so before
            line.later("typing", () -> waits(joi, chat, turn) ? typing(chat, card, name, turn.turn(), turn.input(), turn.at()) : null);
            line.later("text", () -> turn.text().isEmpty() || !waits(joi, chat, turn) ? null : new TalkText(turn.turn(), turn.text()));
        }
        return () -> {
            pictured.unregister();
            reacted.unregister();
            feed.unregister();
            failed.unregister();
        };
    }

    private boolean waits(Joi joi, PrivateChat chat, ChatService.Unanswered turn) {
        return chatService.unanswered(joi, chat.getConversation()).stream().anyMatch(now -> now.turn().equals(turn.turn()));
    }

    private Typing typing(PrivateChat chat, PersonaCard card, String name, String turn, TurnInput input, Date at) throws Exception {
        List<TalkEntry> said = entries.said(chat, turn, input, at);
        return new Typing(turn, name, card.getPicture(), said.isEmpty() ? null : said.getFirst(), said.size() < 2 ? List.of() : said.subList(1, said.size()));
    }

    private Registration watch(GroupChat chat, LiveStream.Line line) {
        Registration feed = groupTalk.watch(chat, new GroupTalk.Feed() {
            @Override
            public void speaks(GroupMember member) {
                line.later("typing", () -> typing(member));
            }

            @Override
            public void text(GroupMember member, String delta) {
                line.send("text", new TalkText(member.getUuid(), delta));
            }

            @Override
            public void done(GroupMember member) {
                line.send("entries", new TalkEntries(member.getUuid(), List.of()));
            }

            @Override
            public void line(GroupLine said) {
                String turn = said.getMember() == null || said.getKind() != GroupLineKind.PERSONA && said.getKind() != GroupLineKind.SILENT ? null : said.getMember().getUuid();
                line.later("entries", () -> new TalkEntries(turn, List.of(entries.of(said))));
                line.later("busy", () -> new Busy(groupTalk.busy(chat)));
            }

            @Override
            public void rest() {
                line.later("busy", () -> new Busy(groupTalk.busy(chat)));
            }

            @Override
            public void failed(GroupMember member, Throwable failure) {
                line.send("failed", new TalkFailed(StringUtils.defaultIfBlank(failure.getMessage(), failure.getClass().getSimpleName()), null));
            }

            @Override
            public void changed() {
                line.send("reload", new Nothing());
            }
        });
        line.send("busy", new Busy(groupTalk.busy(chat)));
        GroupMember now = groupTalk.speaking(chat);
        if (now != null) {
            line.later("typing", () -> typing(now));
        }
        Registration reacted = reacting(chat, line);
        Registration pictured = pictured(line, owner -> owner instanceof PersonaCard || same(owner, chat) || same(owner, chat.getProfile()), _ -> {
        });
        return () -> {
            pictured.unregister();
            reacted.unregister();
            feed.unregister();
        };
    }

    private Typing typing(GroupMember member) throws Exception {
        PersonaCard card = entries.card(member);
        return new Typing(member.getUuid(), personaCardService.name(card), card.getPicture(), null, List.of());
    }

    /** Her body on the phone: while the stream is open her replies are spoken into it. */
    private LiveStream.Source video(WakesUp chat) throws Exception {
        PrivateChat single = single(chat);
        Joi joi = joi(single);
        if (!VideoStage.shows(joi, bodyService, modelService)) {
            throw new IllegalStateException("She has no 3D body");
        }
        // the web page plays the animations of the library, a phone those of the file of her body: it is written anew when the library has changed since
        Body body = bodyService.active(joi);
        boolean written = joiaService.needsBodyExport(body);
        if (written) {
            joiaService.exportBody(body);
        }
        return line -> {
            line.send("open", new VideoOpen(chatService.ttsModel(joi) != null && chatService.voiceActor(joi) != null, joi.getStance()));
            line.send("face", face(videoChats.face(joi)));
            if (written) {
                line.send("body", new Nothing());
            }
            return videoChats.open(joi, single.getConversation(), new VideoChats.Screen() {
                @Override
                public void animate(String animation) {
                    line.send("animate", new VideoAnimation(animation));
                }

                @Override
                public void express(String expression, Double weight, Double seconds) {
                    line.send("express", new VideoExpression(expression, weight, seconds));
                }

                @Override
                public void bodyChanged() {
                    line.send("body", new Nothing());
                }

                @Override
                public void face(MoodFace face) {
                    line.send("face", ChatsApi.face(face));
                }

                @Override
                public void stance(String animation) {
                    line.send("stance", new VideoAnimation(animation));
                }

                @Override
                public void voice(byte[] audio) {
                    line.send("voice", new VideoVoice(AudioKind.of(audio).mime(), Base64.getEncoder().encodeToString(audio)));
                }

                @Override
                public void spoken() {
                    line.send("spoken", new Nothing());
                }
            });
        };
    }

    private static VideoFace face(MoodFace face) {
        return new VideoFace(face.expression(), face.weight(), face.eyes());
    }

    private <T> T read(ApiCall call, Class<T> type) {
        T value = gson.fromJson(call.text(), type);
        if (value == null) {
            throw new IllegalArgumentException("The body is missing");
        }
        return value;
    }
}
