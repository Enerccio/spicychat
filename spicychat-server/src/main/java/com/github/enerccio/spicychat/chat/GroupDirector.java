package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.InferenceService;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceSession;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.service.inference.LLMToolCall;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.domain.model.*;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.templates.GroupDirectorTemplateData;
import com.github.enerccio.spicychat.domain.world.GroupTemplates;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.random.RandomGenerator;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/** Decides who speaks next in a group chat, by the rules ({@link SpeakerRules}) or by asking the model. */
public class GroupDirector {

    private static final Logger log = LoggerFactory.getLogger(GroupDirector.class);

    /** The action of the cache session of its requests. */
    private static final String ACTION = "group-director";
    /** How many of the last lines are looked at. */
    private static final int LINES = 40;
    /** And how many the model gets. */
    private static final int MODEL_LINES = 12;
    private static final int TALKATIVENESS = 3;
    private static final long SECONDS = 120;

    @Autowired
    @Lazy
    private GroupChatService groupChatService;
    @Autowired
    @Lazy
    private PersonaCardService personaCardService;
    @Autowired
    @Lazy
    private ChatService chatService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private JoiService joiService;
    @Autowired
    private InferenceServices inferenceServices;
    @Autowired
    private GroupPrompts groupPrompts;
    @Autowired
    private GroupTemplates groupTemplates;

    private volatile RandomGenerator random = RandomGenerator.getDefault();

    /** For tests. */
    public void setRandom(RandomGenerator random) {
        this.random = random;
    }

    /**
     * Who speaks next, null for nobody.
     *
     * @param must  whether someone has to: the user said something, or asked them to talk
     * @param fresh whether time has passed since the last line: the one who said it may speak again
     * @param token stops the request to the model
     */
    public GroupMember next(GroupChat chat, boolean must, boolean fresh, CancellationToken token) throws Exception {
        List<GroupMember> present = groupChatService.present(chat);
        if (present.isEmpty()) {
            return null;
        }
        List<GroupLine> lines = groupChatService.findLatest(chat, LINES);
        List<String> names = new ArrayList<>();
        for (GroupMember member : present) {
            names.add(groupChatService.name(member));
        }
        List<List<String>> aliases = Names.aliases(names);
        List<SpeakerRules.Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < present.size(); i++) {
            PersonaCard card = personaCardService.of(joiService.find(present.get(i).getConversation().getJoi().getId()));
            candidates.add(new SpeakerRules.Candidate(aliases.get(i), card.getTalkativeness() == null ? TALKATIVENESS : card.getTalkativeness(),
                    silent(lines, present.get(i)), !fresh && hadTheWord(lines, present.get(i))));
        }
        // who is spoken to comes first: by the last one who spoke, then by the user, who may have spoken to several
        GroupLine last = lastSaid(lines);
        if (last != null) {
            for (int index : SpeakerRules.addressed(StringUtils.defaultString(last.getText()), candidates)) {
                if (!spokeSince(lines, last, present.get(index)) && !of(last, present.get(index))) {
                    return present.get(index);
                }
            }
        }
        GroupLine users = lines.reversed().stream().filter(line -> line.getKind() == GroupLineKind.USER).findFirst().orElse(null);
        if (users != null) {
            for (int index : SpeakerRules.addressed(StringUtils.defaultString(users.getText()), candidates)) {
                if (!spokeSince(lines, users, present.get(index))) {
                    return present.get(index);
                }
            }
        }
        if (chat.getChoice() == SpeakerChoice.DIRECTOR && present.size() > 1) {
            try {
                Integer chosen = ask(chat, present, candidates, aliases, lines, must, token);
                if (chosen != null) {
                    return chosen < 0 ? null : present.get(chosen);
                }
                log.info("The model named nobody who can speak in the group chat {}, the rules decide", chat.getUuid());
            } catch (Exception e) {
                if (token.isCancelled()) {
                    return null;
                }
                log.warn("The model could not say who speaks next, the rules decide: {}", e.getMessage());
            }
        }
        int said = users == null ? 1 : (int) lines.stream().filter(line -> line.getId() > users.getId() && line.getKind() == GroupLineKind.PERSONA).count();
        int drawn = SpeakerRules.draw(last == null ? "" : StringUtils.defaultString(last.getText()), candidates, said, must, random);
        return drawn < 0 ? null : present.get(drawn);
    }

    private static boolean of(GroupLine line, GroupMember member) {
        return line.getMember() != null && line.getMember().getId().equals(member.getId());
    }

    private static boolean spoken(GroupLine line) {
        return line.getKind() == GroupLineKind.USER || line.getKind() == GroupLineKind.PERSONA;
    }

    private static GroupLine lastSaid(List<GroupLine> lines) {
        return lines.reversed().stream().filter(GroupDirector::spoken).findFirst().orElse(null);
    }

    /** Whether she spoke, or chose not to, after the line. */
    private static boolean spokeSince(List<GroupLine> lines, GroupLine since, GroupMember member) {
        return lines.stream().anyMatch(line -> line.getId() > since.getId() && of(line, member) && (line.getKind() == GroupLineKind.PERSONA || line.getKind() == GroupLineKind.SILENT));
    }

    /** Whether she said the last line, or chose to be silent since. */
    private static boolean hadTheWord(List<GroupLine> lines, GroupMember member) {
        GroupLine last = lastSaid(lines);
        return last != null && (last.getKind() == GroupLineKind.PERSONA && of(last, member) || spokeSince(lines, last, member));
    }

    private static int silent(List<GroupLine> lines, GroupMember member) {
        int silent = 0;
        for (GroupLine line : lines.reversed()) {
            if (line.getKind() == GroupLineKind.PERSONA && of(line, member)) {
                break;
            }
            if (spoken(line)) {
                silent++;
            }
        }
        return silent;
    }

    /** @return the index of the one who speaks, -1 for nobody, null when the answer is of no use */
    private Integer ask(GroupChat chat, List<GroupMember> present, List<SpeakerRules.Candidate> candidates, List<List<String>> aliases, List<GroupLine> lines, boolean must,
                        CancellationToken token) throws Exception {
        List<String> people = new ArrayList<>();
        for (int i = 0; i < present.size(); i++) {
            if (!candidates.get(i).last()) {
                people.add("- " + groupPrompts.blurb(present.get(i), true));
            }
        }
        if (people.isEmpty()) {
            return -1;
        }
        Joi joi = joiService.find(present.getFirst().getConversation().getJoi().getId());
        AI ai = chatService.chatModel(joi, present.getFirst().getConversation());
        if (ai == null) {
            return null;
        }
        GroupDirectorTemplateData data = new GroupDirectorTemplateData();
        data.talkingTo(chat.getProfile().getName());
        data.setChat(chat.getName());
        data.setPeople(String.join("\n", people));
        data.setLines(groupPrompts.text(joi, null, lines.subList(Math.max(0, lines.size() - MODEL_LINES), lines.size())));
        data.setMust(must ? "yes" : null);
        String prompt = personaService.render(joi, SpicyPromptField.GROUP_DIRECTOR, groupTemplates.of(chat.getGroup(), SpicyPromptField.GROUP_DIRECTOR), data);
        String answer = StringUtils.strip(round(chat, ai, prompt, token));
        if (StringUtils.isBlank(answer)) {
            return null;
        }
        String name = answer.lines().filter(StringUtils::isNotBlank).reduce((_, last) -> last).orElse("").strip().replaceAll("[*_`]", "");
        // the user's name: they have the word
        if (name.toLowerCase(java.util.Locale.ROOT).startsWith("nobody") || Names.find(name, Names.aliases(List.of(chat.getProfile().getName()))) == 0) {
            return must ? null : -1;
        }
        int index = Names.find(name, aliases);
        return index < 0 || candidates.get(index).last() ? null : index;
    }

    private String round(GroupChat chat, AI ai, String prompt, CancellationToken token) throws Exception {
        InferenceService service = inferenceServices.forAIOrThrow(ai);
        CompletableFuture<String> done = new CompletableFuture<>();
        CancellationToken request;
        try (InferenceSession _ = InferenceSession.open(ACTION, "chat:" + chat.getUuid() + "/model:" + ai.getUuid())) {
            request = service.round(new ArrayList<>(List.of(LLMChatMessage.of(LLMRole.USER, prompt))), null, FunctionSet.empty(), true, new InferenceService.InferenceRoundCallback() {
                @Override
                public void onRound(String text, List<LLMToolCall> calls, InferenceService.RoundUsage usage) {
                    done.complete(text);
                }

                @Override
                public void onCancel() {
                    done.cancel(false);
                }

                @Override
                public void onError(Throwable exception) {
                    done.completeExceptionally(exception);
                }

                @Override
                public boolean isDead() {
                    return token.isCancelled();
                }
            });
        }
        Runnable forget = token.onCancel(() -> {
            if (request != null) {
                request.cancel();
            }
            done.cancel(false);
        });
        try {
            return done.get(SECONDS, TimeUnit.SECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            if (request != null) {
                request.cancel();
            }
            throw e;
        } finally {
            forget.run();
        }
    }
}
