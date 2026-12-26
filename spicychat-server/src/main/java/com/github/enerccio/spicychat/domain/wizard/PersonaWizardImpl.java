package com.github.enerccio.spicychat.domain.wizard;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.jobs.JoiJobs;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceService;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.domain.service.InferenceSession;
import com.github.enerccio.llm.commons.domain.service.function.FunctionDefinition;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.llm.commons.domain.service.inference.LLMChatMessage;
import com.github.enerccio.llm.commons.domain.service.inference.LLMRole;
import com.github.enerccio.llm.commons.domain.service.inference.LLMToolCall;
import com.github.enerccio.llm.commons.domain.service.job.JobCallType;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.spicychat.defaults.SpicyDefaults;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.model.PersonaTemplate;
import com.github.enerccio.spicychat.domain.model.WizardQuestion;
import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaDraftService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PersonaTemplateService;
import com.github.enerccio.spicychat.domain.templates.WizardTemplateData;
import com.github.enerccio.spicychat.domain.world.World;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

public class PersonaWizardImpl implements PersonaWizard {

    private static final String ASK = "ask_user";
    private static final String WRITE = "write_fields";
    /** How often the model may correct itself. */
    private static final int ROUNDS = 4;
    private static final int MOST_QUESTIONS = 6;
    private static final int OTHERS = 40;
    private static final int BIO = 200;
    private static final long MINUTES = 15;

    @Autowired
    private PersonaService personaService;
    @Autowired
    private ChatService chatService;
    @Autowired
    private JoiService joiService;
    @Autowired
    private InferenceServices inferenceServices;
    @Autowired
    private PersonaTemplateService personaTemplateService;
    @Autowired
    private PersonaDraftService personaDraftService;
    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private PersonaGroupService personaGroupService;
    @Autowired
    private ChatMediumService chatMediumService;

    private final FunctionSet functions = functions();

    /** Only described to the model: the calls are read here. */
    private static FunctionSet functions() {
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        ObjectNode ask = json.createObjectNode();
        ask.put("type", "object");
        ObjectNode questions = ask.putObject("properties").putObject("questions");
        questions.put("type", "array");
        ObjectNode question = questions.putObject("items");
        question.put("type", "object");
        ObjectNode properties = question.putObject("properties");
        properties.putObject("question").put("type", "string").put("description", "One question, short and concrete.");
        ObjectNode suggestions = properties.putObject("suggestions");
        suggestions.put("type", "array").put("description", "Two to four short answers to pick from.");
        suggestions.putObject("items").put("type", "string");
        question.putArray("required").add("question").add("suggestions");
        ask.putArray("required").add("questions");

        ObjectNode write = json.createObjectNode();
        write.put("type", "object");
        ObjectNode fields = write.putObject("properties");
        for (WizardField field : WizardField.values()) {
            fields.putObject(field.key()).put("type", field.number() ? "integer" : "string").put("description", field.description());
        }
        return FunctionSet.bind(List.of(FunctionDefinition.dynamic(ASK, "Asks the user questions about the persona you make together.", ask, (continuation, arguments) -> continuation.complete(null)),
                FunctionDefinition.dynamic(WRITE, "Writes fields of the persona. A field that is left out stays as it is.", write, (continuation, arguments) -> continuation.complete(null))), null);
    }

    @Override
    public List<Template> templates() throws Exception {
        List<Template> templates = new ArrayList<>();
        for (SpicyDefaults.WizardTemplate builtIn : ((SpicyDefaults) personaService.defaults()).wizardTemplates()) {
            templates.add(new Template(builtIn.key(), builtIn.name(), builtIn.text(), true));
        }
        personaTemplateService.findAllForUser().stream().sorted(Comparator.comparing(PersonaTemplate::getName, String.CASE_INSENSITIVE_ORDER))
                .forEach(own -> templates.add(new Template(own.getUuid(), own.getName(), StringUtils.defaultString(own.getText()), false)));
        return templates;
    }

    @Override
    public Answer ask(PersonaDraft draft, CancellationToken token) throws Exception {
        return request(draft, SpicyPromptField.WIZARD_QUESTIONS, data(draft), ASK, Set.of(), token);
    }

    @Override
    public Answer write(PersonaDraft draft, CancellationToken token) throws Exception {
        Set<String> wanted = new LinkedHashSet<>();
        for (WizardField field : WizardField.values()) {
            if (!draft.getLocked().contains(field.key())) {
                wanted.add(field.key());
            }
        }
        if (wanted.isEmpty()) {
            throw new IllegalArgumentException("Every field is locked");
        }
        return request(draft, SpicyPromptField.WIZARD_DRAFT, data(draft), WRITE, wanted, token);
    }

    @Override
    public Answer rewrite(PersonaDraft draft, WizardField field, String wish, CancellationToken token) throws Exception {
        WizardTemplateData data = data(draft);
        data.setField(field.key());
        data.setWish(StringUtils.trimToNull(wish));
        return request(draft, SpicyPromptField.WIZARD_FIELD, data, WRITE, Set.of(field.key()), token);
    }

    private PersonaCard reworked(PersonaDraft draft) throws Exception {
        return personaCardService.findForUser(draft.getPersonaUuid());
    }

    private WizardTemplateData data(PersonaDraft draft) throws Exception {
        WizardTemplateData data = new WizardTemplateData();
        List<Template> templates = templates();
        data.setKind(templates.stream().filter(template -> template.key().equals(draft.getTemplate())).findFirst().orElse(templates.getFirst()).text());
        PersonaGroup group = personaGroupService.findForUser(draft.getGroupUuid());
        World world = personaGroupService.world(group);
        data.setWorld(world.text());
        data.setLore(world.loreText());
        // one who is reworked may have a medium of her own
        PersonaCard reworked = personaCardService.findForUser(draft.getPersonaUuid());
        data.setMedium(StringUtils.trimToNull(chatMediumService.effective(reworked == null ? null : reworked.getMedium(), group).text()));
        List<String> others = new ArrayList<>();
        for (PersonaCard card : personaCardService.findIn(group)) {
            if (!card.getUuid().equals(draft.getPersonaUuid()) && others.size() < OTHERS) {
                String name = personaCardService.name(card);
                others.add("- " + name + (StringUtils.isBlank(card.getAbout()) ? "" : ": "
                        + StringUtils.abbreviate(StringUtils.normalizeSpace(card.getAbout().replace("{{char}}", name)), BIO)));
            }
        }
        data.setOthers(others.isEmpty() ? null : String.join("\n", others));
        List<String> given = new ArrayList<>();
        add(given, "Idea", draft.getIdea());
        add(given, "Name", draft.getName());
        add(given, "Age", draft.getAge() == null ? null : draft.getAge().toString());
        add(given, "Relation to {{user}}", draft.getRelation());
        add(given, "Tone", draft.getTone());
        data.setGiven(given.isEmpty() ? null : String.join("\n", given));
        List<String> answers = new ArrayList<>();
        for (WizardQuestion question : draft.getQuestions()) {
            answers.add("- " + question.getQuestion() + "\n  " + StringUtils.defaultIfBlank(question.getAnswer(), "(the user leaves it to you)"));
        }
        data.setAnswers(answers.isEmpty() ? null : String.join("\n", answers));
        List<String> written = new ArrayList<>();
        for (WizardField field : WizardField.values()) {
            add(written, field.key(), draft.getFields().get(field.key()));
        }
        data.setDraft(written.isEmpty() ? null : String.join("\n\n", written));
        data.setLocked(draft.getLocked().isEmpty() ? null : String.join(", ", draft.getLocked()));
        return data;
    }

    private static void add(List<String> lines, String name, String text) {
        if (StringUtils.isNotBlank(text)) {
            lines.add(name + ": " + text.strip());
        }
    }

    private Answer request(PersonaDraft draft, SpicyPromptField prompt, WizardTemplateData data, String function, Set<String> wanted, CancellationToken token) throws Exception {
        PersonaCard card = reworked(draft);
        AI ai = chatService.chatModel(card == null ? new Joi() : card.getJoi());
        if (ai == null) {
            throw new NoModelException();
        }
        InferenceService service = inferenceServices.forAIOrThrow(ai);
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, personaService.render(SpicyPromptField.WIZARD_SYSTEM, data)));
        payload.add(LLMChatMessage.of(LLMRole.USER, personaService.render(prompt, data)));
        return JoiJobs.call(ACTION, ACTION, JobCallType.LLM, () -> {
            String problem = null;
            for (int round = 0; round < ROUNDS; round++) {
                Round answered = round(service, ai, draft, payload, token);
                if (answered.calls().isEmpty()) {
                    problem = "it did not call " + function;
                    payload.add(LLMChatMessage.of(LLMRole.ASSISTANT, StringUtils.defaultIfBlank(answered.text(), "...")));
                    payload.add(LLMChatMessage.of(LLMRole.USER, "Answer only by calling " + function + "."));
                    continue;
                }
                Answer good = null;
                List<LLMChatMessage> results = new ArrayList<>();
                for (LLMToolCall call : answered.calls()) {
                    String result = "OK";
                    try {
                        if (!function.equals(call.getName())) {
                            throw new IllegalArgumentException("Call " + function + " now, not " + call.getName());
                        }
                        Answer read = ASK.equals(function) ? questions(call.getArguments()) : fields(call.getArguments(), wanted, draft);
                        // a model may write the fields in several calls
                        if (good != null) {
                            good.fields().putAll(read.fields());
                            good.questions().addAll(read.questions());
                        } else {
                            good = read;
                        }
                    } catch (IllegalArgumentException e) {
                        problem = e.getMessage();
                        result = "Error: " + problem + ". Call the function again, corrected.";
                    }
                    results.add(LLMChatMessage.ofToolResult(call.getId(), result));
                }
                if (good != null) {
                    return good;
                }
                payload.add(LLMChatMessage.ofToolCalls(StringUtils.defaultString(answered.text()), answered.calls()));
                payload.addAll(results);
            }
            throw new IllegalStateException("The model gave no usable answer: " + problem);
        });
    }

    private record Round(String text, List<LLMToolCall> calls) {
    }

    private Round round(InferenceService service, AI ai, PersonaDraft draft, List<LLMChatMessage> payload, CancellationToken token) throws Exception {
        if (token.isCancelled()) {
            throw new CancellationException("Stopped");
        }
        CompletableFuture<Round> done = new CompletableFuture<>();
        CancellationToken request;
        try (InferenceSession _ = InferenceSession.open(ACTION, "draft:" + draft.getUuid() + "/model:" + ai.getUuid())) {
            request = service.round(payload, null, functions, false, new InferenceService.InferenceRoundCallback() {
                @Override
                public void onRound(String text, List<LLMToolCall> calls, InferenceService.RoundUsage usage) {
                    done.complete(new Round(text, calls == null ? List.of() : calls));
                }

                @Override
                public void onCancel() {
                    done.completeExceptionally(new CancellationException("Stopped"));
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
            done.completeExceptionally(new CancellationException("Stopped"));
        });
        try {
            return done.get(MINUTES, TimeUnit.MINUTES);
        } catch (java.util.concurrent.TimeoutException e) {
            if (request != null) {
                request.cancel();
            }
            throw new IllegalStateException("The model did not answer in " + MINUTES + " minutes");
        } catch (java.util.concurrent.ExecutionException e) {
            if (e.getCause() instanceof Exception cause) {
                throw cause;
            }
            throw e;
        } finally {
            forget.run();
        }
    }

    private static JsonObject arguments(String json) {
        try {
            return JsonParser.parseString(StringUtils.defaultIfBlank(json, "{}")).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("The arguments are no JSON object");
        }
    }

    private static Answer questions(String json) {
        List<WizardQuestion> questions = new ArrayList<>();
        JsonElement array = arguments(json).get("questions");
        if (array != null && array.isJsonArray()) {
            for (JsonElement element : array.getAsJsonArray()) {
                String text = element.isJsonObject() ? text(element.getAsJsonObject().get("question")) : text(element);
                if (text == null || questions.size() >= MOST_QUESTIONS) {
                    continue;
                }
                List<String> suggestions = new ArrayList<>();
                if (element.isJsonObject() && element.getAsJsonObject().get("suggestions") instanceof com.google.gson.JsonArray given) {
                    given.forEach(suggestion -> Optional.ofNullable(text(suggestion)).ifPresent(suggestions::add));
                }
                questions.add(new WizardQuestion(text, suggestions, null));
            }
        }
        if (questions.isEmpty()) {
            throw new IllegalArgumentException("There is no question in it");
        }
        return new Answer(questions, new LinkedHashMap<>());
    }

    private static String text(JsonElement element) {
        return element == null || !element.isJsonPrimitive() ? null : StringUtils.trimToNull(element.getAsString());
    }

    private static Answer fields(String json, Set<String> wanted, PersonaDraft draft) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> argument : arguments(json).entrySet()) {
            WizardField field = WizardField.byKey(argument.getKey()).orElse(null);
            if (field == null || !wanted.contains(field.key())) {
                continue;
            }
            JsonElement value = argument.getValue();
            // the example lines may come as a list
            String text = value.isJsonArray() ? String.join("\n", value.getAsJsonArray().asList().stream().map(PersonaWizardImpl::text).filter(Objects::nonNull).toList()) : text(value);
            text = field.check(text);
            if (text != null) {
                fields.put(field.key(), text);
            }
        }
        // what the user gave stands, whatever the model made of it
        if (wanted.size() > 1) {
            if (wanted.contains(WizardField.NAME.key()) && StringUtils.isNotBlank(draft.getName())) {
                fields.put(WizardField.NAME.key(), draft.getName().strip());
            }
            if (wanted.contains(WizardField.AGE.key()) && draft.getAge() != null) {
                fields.put(WizardField.AGE.key(), draft.getAge().toString());
            }
            if (wanted.contains(WizardField.ABOUT.key()) && !fields.containsKey(WizardField.ABOUT.key())) {
                throw new IllegalArgumentException("The field about is missing");
            }
        }
        if (fields.isEmpty()) {
            throw new IllegalArgumentException("Give " + String.join(", ", wanted));
        }
        return new Answer(new ArrayList<>(), fields);
    }

    @Override
    public void take(PersonaDraft draft, Answer answer) {
        draft.getQuestions().addAll(answer.questions());
        answer.fields().forEach((key, value) -> {
            if (!draft.getLocked().contains(key)) {
                draft.getFields().put(key, value);
            }
        });
    }

    @Override
    public void fill(PersonaDraft draft, PersonaCard card) throws Exception {
        draft.setPersonaUuid(card.getUuid());
        draft.setGroupUuid(card.getGroup() == null || card.getGroup().isDeleted() ? null : card.getGroup().getUuid());
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put(WizardField.NAME.key(), personaCardService.name(card));
        fields.put(WizardField.AGE.key(), card.getAge() == null ? null : card.getAge().toString());
        fields.put(WizardField.ABOUT.key(), card.getAbout());
        fields.put(WizardField.BACKSTORY.key(), card.getBackstory());
        fields.put(WizardField.LOOKS.key(), card.getLooks());
        fields.put(WizardField.EXAMPLES.key(), card.getExamples());
        fields.put(WizardField.FIRST_MESSAGE.key(), card.getFirstMessage());
        fields.put(WizardField.TALKATIVENESS.key(), card.getTalkativeness() == null ? null : card.getTalkativeness().toString());
        fields.values().removeIf(StringUtils::isBlank);
        draft.setFields(fields);
    }

    @Override
    @CommonTx
    public PersonaCard finish(PersonaDraft draft) throws Exception {
        Map<WizardField, String> fields = new EnumMap<>(WizardField.class);
        for (WizardField field : WizardField.values()) {
            String value = field.check(draft.getFields().get(field.key()));
            if (value != null) {
                fields.put(field, value);
            }
        }
        String name = fields.get(WizardField.NAME);
        if (name == null) {
            throw new IllegalArgumentException("The persona needs a name");
        }
        PersonaCard card = reworked(draft);
        if (card == null) {
            card = personaCardService.create(name, personaGroupService.findForUser(draft.getGroupUuid()));
        } else if (!name.equals(personaCardService.name(card))) {
            joiService.update(card.getJoi(), joi -> joi.setAssistantName(name));
        }
        card.setAge(number(fields.get(WizardField.AGE)));
        card.setAbout(fields.get(WizardField.ABOUT));
        card.setBackstory(fields.get(WizardField.BACKSTORY));
        card.setLooks(fields.get(WizardField.LOOKS));
        card.setExamples(fields.get(WizardField.EXAMPLES));
        card.setFirstMessage(fields.get(WizardField.FIRST_MESSAGE));
        card.setTalkativeness(number(fields.get(WizardField.TALKATIVENESS)));
        card = personaCardService.save(card);
        PersonaDraft stored = personaDraftService.findForUser(draft.getUuid());
        if (stored != null) {
            personaDraftService.delete(stored, false);
        }
        return card;
    }

    private static Integer number(String text) {
        return text == null ? null : Integer.valueOf(text);
    }
}
