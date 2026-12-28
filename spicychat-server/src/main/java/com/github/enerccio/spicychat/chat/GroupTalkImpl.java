package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.ToolUsage;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent;
import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent.Registration;
import com.github.enerccio.joi.domain.chat.turn.TurnEvents;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.model.impl.ChatMessage;
import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.ChatImageService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.JoiWorkspaceService;
import com.github.enerccio.llm.commons.bound.ApiRequestAttributes;
import com.github.enerccio.llm.commons.bound.SessionPoint;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.Resource;
import com.github.enerccio.llm.commons.domain.security.model.User;
import com.github.enerccio.llm.commons.domain.security.service.UserService;
import com.github.enerccio.llm.commons.domain.service.ResourceService;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.GroupChatService.SentFile;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

public class GroupTalkImpl implements GroupTalk, InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(GroupTalkImpl.class);

    /** As {@code SummaryText.moment} writes the time of a story. */
    private static final Pattern STAMP = Pattern.compile("^\\s*\\[Day \\d+[^\\]\\n]{0,20}]\\s*");

    /** How many of the latest lines are looked through for the last one that was said. */
    private static final int LOOK_BACK = 50;

    @Autowired
    @Lazy
    private Requests requests;
    @Autowired
    private GroupChatService groupChatService;
    @Autowired
    private GroupPrompts groupPrompts;
    @Autowired
    private NewMessages newMessages;
    @Autowired
    @Lazy
    private Wakes wakes;
    @Autowired
    private GroupDirector groupDirector;
    @Autowired
    private GroupTools groupTools;
    @Autowired
    private ReactionTools reactionTools;
    @Autowired
    private Reactions reactions;
    @Autowired
    private ChatService chatService;
    @Autowired
    private JoiService joiService;
    @Autowired
    private ChatImageService chatImageService;
    @Autowired
    private JoiWorkspaceService workspaceService;
    @Autowired
    private ResourceService resourceService;
    @Autowired
    private UserService userService;
    @Autowired
    private User currentUser;

    private final Map<Long, List<Feed>> feeds = new ConcurrentHashMap<>();
    /** The rounds that run, by the id of the chat. Guarded by itself, as what a round is asked for is. */
    private final Map<Long, Round> rounds = new HashMap<>();

    /** One round. Its fields but {@code speaking} are guarded by {@link #rounds}. */
    private static final class Round {
        final GroupChat chat;
        /** The user said something, or asked for more: it begins anew. */
        boolean anew = true;
        /** Who speaks first, null when it is not said. */
        GroupMember first;
        boolean stopped;
        /** The user said something while someone had the word. */
        boolean interrupted;
        /** Only one speaks: her line is said anew; until the user says something. */
        boolean once;
        /** The first one speaks because the user tagged something she said; until the user says something. */
        boolean reacted;
        /** It began because time passed, not because the user said something; until they do. */
        boolean woken;
        CancellationToken token = new CancellationToken();
        volatile GroupMember speaking;

        Round(GroupChat chat) {
            this.chat = chat;
        }
    }

    /** Has the turns stored without a time the model copied, and those of a group chat without what it wrote for the others. */
    @Override
    public void afterPropertiesSet() {
        chatService.addEventListener(TurnEvents.BEFORE_STORE, (event, chain) -> {
            try {
                ownWords(event);
            } catch (Exception e) {
                log.warn("The words of a group chat could not be looked at: {}", e.getMessage(), e);
            }
            chain.next();
        });
    }

    private void ownWords(TurnControllerEvent event) throws Exception {
        Conversation conversation = event.getInput().conversation();
        GroupMember member = conversation == null ? null : groupChatService.of(conversation);
        if (StringUtils.isBlank(event.getReply())) {
            return;
        }
        // the time stands before what she is told, and a model that does not think copies it
        String unstamped = STAMP.matcher(event.getReply()).replaceFirst("");
        if (!unstamped.equals(event.getReply())) {
            event.setReply(unstamped);
        }
        if (member == null) {
            return;
        }
        List<String> names = new ArrayList<>(List.of(groupChatService.name(member)));
        for (GroupMember other : groupChatService.members(member.getChat())) {
            if (!other.getId().equals(member.getId())) {
                names.add(groupChatService.name(other));
            }
        }
        names.add(member.getChat().getProfile().getName());
        List<List<String>> aliases = Names.aliases(names);
        String words = Names.ownWords(event.getReply(), aliases.getFirst(), aliases.subList(1, aliases.size()).stream().flatMap(List::stream).toList());
        if (!words.equals(event.getReply())) {
            event.setReply(words);
        }
    }

    @Override
    public Registration watch(GroupChat chat, Feed feed) {
        List<Feed> list = feeds.computeIfAbsent(chat.getId(), _ -> new CopyOnWriteArrayList<>());
        list.add(feed);
        return () -> list.remove(feed);
    }

    private void tell(GroupChat chat, Consumer<Feed> what) {
        for (Feed feed : feeds.getOrDefault(chat.getId(), List.of())) {
            try {
                what.accept(feed);
            } catch (Exception e) {
                log.debug("A watcher of a group chat failed", e);
            }
        }
    }

    // --- what the user does ---

    @Override
    public GroupLine say(GroupChat chat, String text, List<String> images, List<SentFile> files) throws Exception {
        if (StringUtils.isBlank(text) && images.isEmpty() && files.isEmpty()) {
            throw new IllegalArgumentException("There is nothing to say");
        }
        Requests.Reply reply = requests.written(chat, text);
        return said(chat, groupChatService.say(chat, reply.note(), text, images, files), reply);
    }

    @Override
    public GroupLine act(GroupChat chat, Actions.Done done) throws Exception {
        Requests.Reply reply = requests.done(chat, done.id());
        return said(chat, groupChatService.act(chat, reply.note(), done.told(), done.shown()), reply);
    }

    @Override
    public GroupLine answer(GroupChat chat, String line, boolean yes) throws Exception {
        Requests.Clicked clicked = requests.clicked(chat, line, yes);
        return said(chat, groupChatService.act(chat, clicked.reply().note(), "", clicked.shown()), clicked.reply());
    }

    private GroupLine said(GroupChat chat, GroupLine line, Requests.Reply reply) throws Exception {
        tell(chat, feed -> feed.line(line));
        // whoever asked has the word first, when she is still there
        GroupMember asker = reply.asker() == null ? null
                : groupChatService.present(chat).stream().filter(member -> member.getId().equals(reply.asker().getId())).findFirst().orElse(null);
        run(chat, asker, false, true, false);
        wakes.roll(chat);
        return line;
    }

    @Override
    public void letThemTalk(GroupChat chat) throws Exception {
        run(chat, null, false);
    }

    @Override
    public void wake(GroupChat chat) throws Exception {
        run(chat, null, true);
    }

    @Override
    public boolean answerReaction(GroupMember member) throws Exception {
        synchronized (rounds) {
            if (rounds.containsKey(member.getChat().getId())) {
                return false;
            }
            run(member.getChat(), member, false, false, true);
            rounds.get(member.getChat().getId()).reacted = true;
            return true;
        }
    }

    @Override
    public void letSpeak(GroupMember member) throws Exception {
        run(member.getChat(), member, false);
    }

    @Override
    public void stop(GroupChat chat) throws Exception {
        GroupMember speaking;
        synchronized (rounds) {
            Round round = rounds.get(chat.getId());
            if (round == null) {
                return;
            }
            round.stopped = true;
            round.anew = false;
            round.token.cancel();
            speaking = round.speaking;
        }
        if (speaking != null) {
            chatService.stop(speaking.getConversation().getJoi(), speaking.getConversation());
        }
    }

    @Override
    public boolean busy(GroupChat chat) {
        synchronized (rounds) {
            return rounds.containsKey(chat.getId());
        }
    }

    @Override
    public GroupMember speaking(GroupChat chat) {
        synchronized (rounds) {
            Round round = rounds.get(chat.getId());
            return round == null ? null : round.speaking;
        }
    }

    @Override
    public GroupLine join(GroupChat chat, PersonaCard card) throws Exception {
        return told(chat, groupChatService.join(chat, card));
    }

    @Override
    public GroupLine sendOut(GroupMember member) throws Exception {
        return told(member.getChat(), groupChatService.leave(member, null));
    }

    private GroupLine told(GroupChat chat, GroupLine line) {
        if (line != null) {
            tell(chat, feed -> feed.line(line));
        }
        return line;
    }

    @Override
    public void answer(GroupLine invitation, boolean accepted) throws Exception {
        groupChatService.answer(invitation, accepted);
        tell(invitation.getChat(), Feed::changed);
    }

    @Override
    public List<GroupLine> undo(GroupChat chat) throws Exception {
        return takeBack(chat, () -> groupChatService.undo(chat));
    }

    @Override
    public List<GroupLine> rollBackTo(GroupLine line) throws Exception {
        return takeBack(line.getChat(), () -> groupChatService.rollBackTo(line));
    }

    @Override
    public void regenerate(GroupLine line) throws Exception {
        GroupChat chat = line.getChat();
        if (busy(chat)) {
            throw new IllegalStateException("Someone answers in this chat");
        }
        GroupLine last = null;
        for (GroupLine one : groupChatService.findLatest(chat, LOOK_BACK).reversed()) {
            if (one.getKind() == GroupLineKind.USER || one.getKind() == GroupLineKind.PERSONA) {
                last = one;
                break;
            }
        }
        if (last == null || !last.getId().equals(line.getId()) || last.getMessage() == null || last.getMember() == null) {
            throw new IllegalArgumentException("Only the last thing a persona said can be said anew");
        }
        Long speaker = last.getMember().getId();
        boolean woke = Boolean.TRUE.equals(last.getWoke());
        GroupLine first = last;
        takeBack(chat, () -> groupChatService.takeBack(first));
        // as she is now: she may have left with the line
        GroupMember member = groupChatService.members(chat).stream().filter(one -> one.getId().equals(speaker)).findFirst().orElseThrow();
        run(chat, member, woke, false, true);
    }

    private List<GroupLine> takeBack(GroupChat chat, java.util.concurrent.Callable<List<GroupLine>> how) throws Exception {
        if (busy(chat)) {
            throw new IllegalStateException("Someone answers in this chat");
        }
        List<GroupLine> gone = how.call();
        if (!gone.isEmpty()) {
            wakes.roll(chat);
            tell(chat, Feed::changed);
        }
        return gone;
    }

    // --- the round ---

    private void run(GroupChat chat, GroupMember first, boolean woken) throws Exception {
        run(chat, first, woken, false, false);
    }

    /**
     * @param said whether the user said something: the reply that is on its way does not know of it, and is dropped
     * @param once whether only the first one speaks
     */
    private void run(GroupChat chat, GroupMember first, boolean woken, boolean said, boolean once) throws Exception {
        User owner = userService.find(currentUser.getId());
        synchronized (rounds) {
            Round running = rounds.get(chat.getId());
            if (running != null && woken) {
                return;
            }
            if (running != null) {
                running.anew = true;
                running.stopped = false;
                running.woken = false;
                running.once = once;
                running.reacted = false;
                running.first = first;
                if (said) {
                    // whoever chooses the next one stops too
                    running.token.cancel();
                    running.interrupted = true;
                    interrupt(running);
                }
                if (running.token.isCancelled()) {
                    running.token = new CancellationToken();
                }
                return;
            }
            Round round = new Round(chat);
            round.first = first;
            round.woken = woken;
            round.once = once;
            rounds.put(chat.getId(), round);
            // in a request scope of the user that outlives this request
            Thread.ofVirtual().name("group-chat").start(() -> {
                try (ApiRequestAttributes attributes = new ApiRequestAttributes(owner, new SessionPoint()); InRequestScope _ = new InRequestScope(attributes)) {
                    round(round);
                }
            });
        }
    }

    /** Drops what is being written in the round when the user said something meanwhile. Holds the lock of the rounds. */
    private void interrupt(Round round) {
        GroupMember speaking = round.speaking;
        if (round.interrupted && speaking != null) {
            chatService.withdraw(speaking.getConversation().getJoi(), speaking.getConversation());
        }
    }

    private void round(Round round) {
        int said = 0;
        GroupMember next = null;
        try {
            // as it is set up now: the limit and who chooses may have been changed
            GroupChat chat = groupChatService.find(round.chat.getId());
            while (true) {
                CancellationToken token;
                boolean woke;
                boolean once;
                synchronized (rounds) {
                    if (round.anew) {
                        round.anew = false;
                        round.interrupted = false;
                        said = 0;
                        next = round.first;
                        round.first = null;
                    }
                    if (round.stopped || said >= chat.linesInARow()) {
                        rounds.remove(chat.getId());
                        break;
                    }
                    token = round.token;
                    woke = round.woken && said == 0;
                    once = round.once;
                }
                GroupMember member = next != null ? next : groupDirector.next(chat, said == 0, woke, token);
                next = null;
                synchronized (rounds) {
                    if (round.anew) {
                        continue;
                    }
                    if (member == null || round.stopped) {
                        rounds.remove(chat.getId());
                        break;
                    }
                    round.speaking = member;
                }
                ChatMessage message;
                try {
                    message = turn(round, chat, member, woke);
                } finally {
                    synchronized (rounds) {
                        round.speaking = null;
                    }
                    tell(chat, feed -> feed.done(member));
                }
                said++;
                if (once || woke && message != null && Requests.silent(message)) {
                    // said anew, or she has nothing to say after all: the chat stays at rest
                    said = chat.linesInARow();
                }
                if (message != null) {
                    Passed passed = passed(member, message);
                    if (passed != null && passed.to() == null || Requests.of(message) != null) {
                        // the word is the user's
                        said = chat.linesInARow();
                    }
                    next = passed == null || Requests.of(message) != null ? null : passed.to();
                }
            }
        } catch (Throwable e) {
            log.warn("A group chat stopped: {}", e.getMessage(), e);
            synchronized (rounds) {
                rounds.remove(round.chat.getId());
            }
            tell(round.chat, feed -> feed.failed(null, e));
        }
        tell(round.chat, Feed::rest);
    }

    /** Whom she handed the word to: a member, or the user (null). */
    private record Passed(GroupMember to) {
    }

    private Passed passed(GroupMember member, ChatMessage message) throws Exception {
        String name = argument(message, GroupTools.PASS_TO, GroupTools.NAME);
        return name == null ? null : new Passed(groupTools.find(member, name));
    }

    /** The argument of the last call of the function that worked, null when there was none. */
    private static String argument(ChatMessage message, String function, String argument) {
        return ToolUsage.fromJson(message.getToolCalls()).reversed().stream().filter(usage -> function.equals(usage.name()) && !usage.failed()).findFirst().map(usage -> {
            try {
                var value = JsonParser.parseString(StringUtils.defaultIfBlank(usage.arguments(), "{}")).getAsJsonObject().get(argument);
                return value == null || value.isJsonNull() ? "" : value.getAsString();
            } catch (RuntimeException e) {
                return "";
            }
        }).orElse(null);
    }

    /** She has the word: she is told what she has not heard, and what she says becomes a line. Null when nothing was stored. */
    private ChatMessage turn(Round round, GroupChat chat, GroupMember member, boolean woke) throws Exception {
        tell(chat, feed -> feed.speaks(member));
        Joi joi = joiService.find(member.getConversation().getJoi().getId());
        String scope = PrivateChatService.memoryScope(chat.getProfile());
        List<GroupLine> unheard = groupChatService.unheard(member);
        List<GroupLine> newest = groupChatService.findLatest(chat, 1);
        boolean reacted;
        synchronized (rounds) {
            reacted = round.reacted;
        }
        long heard = !unheard.isEmpty() ? unheard.getLast().getId() : newest.isEmpty() ? 0 : newest.getLast().getId();
        List<String> files = new ArrayList<>();
        ChatMessage[] stored = new ChatMessage[1];
        try {
            files.addAll(files(joi, scope, unheard));
            TurnInput input = new TurnInput(groupPrompts.turn(joi, member, unheard, woke ? wakes.note(joi, chat) : reacted || unheard.isEmpty() ? reactions.toAnswer(joi, member.getConversation()) : null), null, false, false, null, images(joi, member, unheard)).in(member.getConversation()).withFiles(files);
            var turn = chatService.chat(joi, input, new ChatService.Listener() {
                @Override
                public void onReasoning(String delta) {
                    tell(chat, feed -> feed.reasoning(member, delta));
                }

                @Override
                public void onText(String delta) {
                    tell(chat, feed -> feed.text(member, delta));
                }

                @Override
                public void onReply(ChatMessage message) {
                    stored[0] = message;
                }
            });
            synchronized (rounds) {
                // said while the turn was being asked for
                interrupt(round);
            }
            turn.get();
        } catch (CancellationException e) {
            // stopped by the user before she said anything, or the user said more
            log.debug("A turn of a group chat was stopped");
        } catch (ExecutionException e) {
            if (!(e.getCause() instanceof CancellationException)) {
                throw e.getCause() instanceof Exception cause ? cause : e;
            }
        } finally {
            if (stored[0] != null) {
                after(chat, member, stored[0], heard, woke);
            } else if (!files.isEmpty()) {
                // she gets them with her next turn
                workspaceService.delete(joi, scope, files);
            }
        }
        return stored[0];
    }

    /** Her line, then what she did with the functions of the group chat. */
    private void after(GroupChat chat, GroupMember member, ChatMessage message, long heard, boolean woke) throws Exception {
        GroupLine line = groupChatService.said(member, message, heard, woke);
        JsonObject reaction = Reactions.call(message);
        // to what she had been told: more may have been said since
        GroupLine to = reaction == null || !reaction.has(ReactionTools.TO) ? null : reactionTools.line(member, reaction.get(ReactionTools.TO).getAsString(), heard);
        if (to != null) {
            line = groupChatService.react(line, to, Reactions.ofPersona(message));
        }
        newMessages.said(chat, told(chat, line));
        if (to != null) {
            reactions.tell(chat, to.getUuid());
        }
        String invited = argument(message, GroupTools.INVITE, GroupTools.NAME);
        PersonaCard card = invited == null ? null : groupTools.findPersona(invited);
        if (card != null) {
            told(chat, groupChatService.invite(member, card));
        }
        String reason = argument(message, GroupTools.LEAVE_CHAT, GroupTools.REASON);
        if (reason != null) {
            told(chat, groupChatService.leave(member, reason));
        }
    }

    /** The files of the user's lines, copied into her workspace: each persona has her own. */
    private List<String> files(Joi joi, String scope, List<GroupLine> lines) throws Exception {
        List<String> paths = new ArrayList<>();
        for (GroupLine line : lines) {
            for (String uuid : line.getFiles()) {
                Resource resource = resourceService.findForUser(uuid);
                if (resource != null) {
                    paths.add(workspaceService.receive(joi, scope, resource.getOriginalName(), resourceService.getResourceFile(resource).toPath()).toString());
                }
            }
        }
        return paths;
    }

    /** The newest images of the user's lines, a copy for her: an image belongs to one message. None when she can't look at images. */
    private List<String> images(Joi joi, GroupMember member, List<GroupLine> lines) throws Exception {
        List<String> sent = lines.stream().flatMap(line -> line.getImages().stream()).toList();
        if (sent.isEmpty() || !chatImageService.canSee(joi, chatService.chatModel(joi, member.getConversation()))) {
            return List.of();
        }
        List<String> copies = new ArrayList<>();
        for (String uuid : sent.subList(Math.max(0, sent.size() - ChatImageService.MAX_IMAGES), sent.size())) {
            File file = chatImageService.file(uuid);
            if (file != null && file.isFile()) {
                File copy = chatImageService.newUploadFile();
                Files.copy(file.toPath(), copy.toPath(), StandardCopyOption.REPLACE_EXISTING);
                copies.add(chatImageService.store(copy).id());
            }
        }
        return copies;
    }
}
