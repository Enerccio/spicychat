package com.github.enerccio.spicychat.domain.wizard;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.components.WrittenCalls;
import com.github.enerccio.joi.domain.jobs.JoiJobs;
import com.github.enerccio.joi.domain.model.impl.Joi;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.components.TokenLimits;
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
import com.github.enerccio.llm.commons.domain.service.tool.ToolSet;
import com.github.enerccio.spicychat.chat.NameTools;
import com.github.enerccio.spicychat.defaults.SpicyPromptField;
import com.github.enerccio.spicychat.domain.model.PersonaDraft;
import com.github.enerccio.spicychat.domain.world.GroupTemplates;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.model.WizardCall;
import com.github.enerccio.spicychat.domain.model.WizardMessage;
import com.github.enerccio.spicychat.domain.model.WizardQuestion;
import com.github.enerccio.spicychat.domain.service.PersonaDraftService;
import com.github.enerccio.spicychat.domain.templates.WizardTemplateData;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

/** The chat of the wizards: the turns, the functions and what the model is told of the draft. A wizard brings its fields and its system prompt. */
public abstract class WizardBase implements Wizard {

    static final String NAME_LINE = "Name: ";
    static final String ASK = "ask_user";
    static final String WRITE = "write_fields";
    static final String PROPERTY = "write_property";
    static final String READ = "read_persona";
    /** How many rounds of functions a turn may take. */
    private static final int ROUNDS = 12;
    private static final int MOST_QUESTIONS = 6;
    private static final int MOST_PROPERTIES = 30;
    private static final long MINUTES = 15;
    /** What the functions and the next answer take, roughly. */
    private static final int ROOM = 5000;

    /** How many personas or groups beside the draft the model is told of, and how much of each. */
    static final int MOST_NEIGHBOURS = 40;
    static final int SHORT = 200;

    private static final ObjectMapper JSON = new ObjectMapper();

    @Autowired
    protected PersonaService personaService;
    @Autowired
    protected ChatService chatService;
    @Autowired
    private InferenceServices inferenceServices;
    @Autowired
    protected PersonaDraftService personaDraftService;

    @Autowired
    private GroupTemplates groupTemplates;
    @Autowired
    private NameTools nameTools;

    private final FunctionSet functions = functions();

    /** The fields every draft has. */
    protected abstract List<Field> fixed();

    /** Whether there may be properties beside the fields. */
    protected abstract boolean ownProperties();

    protected abstract SpicyPromptField system();

    /** What the system prompt is made from: only what stays the same while the draft is written. */
    protected abstract WizardTemplateData data(PersonaDraft draft) throws Exception;

    /** Whether the model can read the personas beside the draft in full. */
    protected boolean readsPeople() {
        return false;
    }

    /** The personas the model can read, by name, as they are now. */
    protected Map<String, String> people(PersonaDraft draft) throws Exception {
        return Map.of();
    }

    /** The group the draft belongs to, null for none: its templates count, before the user's. */
    protected abstract PersonaGroup group(PersonaDraft draft) throws Exception;

    private String render(PersonaDraft draft, SpicyPromptField field, WizardTemplateData data) throws Exception {
        return personaService.render(null, field, groupTemplates.of(group(draft), field), data);
    }

    /** The persona whose model answers. */
    protected Joi model(PersonaDraft draft) throws Exception {
        return new Joi();
    }

    /** Only described to the model: the calls are read here. */
    private FunctionSet functions() {
        ObjectNode ask = JSON.createObjectNode();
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

        ObjectNode write = JSON.createObjectNode();
        write.put("type", "object");
        ObjectNode fields = write.putObject("properties");
        for (Field field : fixed()) {
            fields.putObject(field.key()).put("type", field.number() ? "integer" : "string").put("description", field.description());
        }
        List<FunctionDefinition> all = new ArrayList<>();
        all.add(define(ASK, "Asks the user questions with answers to pick from. The user answers in the next message.", ask));
        all.add(define(WRITE, "Writes fields of the draft. A field that is left out stays as it is.", write));
        if (ownProperties()) {
            ObjectNode property = JSON.createObjectNode();
            property.put("type", "object");
            ObjectNode parts = property.putObject("properties");
            parts.putObject("name").put("type", "string").put("description", "The name of the property, one to three words.");
            parts.putObject("text").put("type", "string").put("description", "The text of it; empty removes the property.");
            property.putArray("required").add("name").add("text");
            all.add(define(PROPERTY, "Writes a property the draft has no field for, such as Currency or Magic. One with the same name is replaced.", property));
        }
        if (readsPeople()) {
            ObjectNode read = JSON.createObjectNode();
            read.put("type", "object");
            read.putObject("properties").putObject("name").put("type", "string").put("description", "The name, as it stands in the list of the personas who are there already.");
            read.putArray("required").add("name");
            all.add(define(READ, "Reads everything about a persona who is there already: character, past, looks, way of speaking and what is settled about them.", read));
        }
        return FunctionSet.bind(all, null);
    }

    private static FunctionDefinition define(String name, String description, ObjectNode schema) {
        return FunctionDefinition.dynamic(name, description, schema, (continuation, arguments) -> continuation.complete(null));
    }

    private Optional<Field> fixed(String key) {
        return fixed().stream().filter(field -> field.key().equals(key)).findFirst();
    }

    @Override
    public List<Field> fields(PersonaDraft draft) {
        List<Field> fields = new ArrayList<>(fixed());
        draft.getFields().keySet().stream().filter(key -> key.startsWith(OWN)).forEach(key -> fields.add(new Field(key, null, null, false, false)));
        return fields;
    }

    @Override
    public String check(String key, String value) {
        return StringUtils.trimToNull(value);
    }

    // --- the turns ---

    @Override
    public Request say(PersonaDraft draft, String words) throws Exception {
        return request(draft, words.strip(), null);
    }

    @Override
    public Request ask(PersonaDraft draft) throws Exception {
        return request(draft, render(draft, SpicyPromptField.WIZARD_ASK, new WizardTemplateData()).strip(), null);
    }

    @Override
    public Request write(PersonaDraft draft) throws Exception {
        if (fixed().stream().allMatch(field -> draft.getLocked().contains(field.key()))) {
            throw new IllegalArgumentException("Every field is locked");
        }
        return request(draft, render(draft, SpicyPromptField.WIZARD_WRITE, new WizardTemplateData()).strip(), null);
    }

    @Override
    public Request rewrite(PersonaDraft draft, String key, String wish) throws Exception {
        WizardTemplateData data = new WizardTemplateData();
        data.setField(name(key));
        data.setWish(StringUtils.trimToNull(wish));
        return request(draft, render(draft, SpicyPromptField.WIZARD_REWRITE, data).strip(), Set.of(key));
    }

    /** A field as the model knows it. */
    private static String name(String key) {
        return StringUtils.removeStart(key, OWN);
    }

    private Request request(PersonaDraft draft, String words, Set<String> only) throws Exception {
        AI ai = chatService.chatModel(model(draft));
        if (ai == null) {
            throw new NoModelException();
        }
        WizardTemplateData told = data(draft);
        told.setNames(StringUtils.trimToNull(nameTools.tools().hint()));
        String system = render(draft, system(), told);
        forget(draft, ai, system, words);
        WizardTemplateData data = new WizardTemplateData();
        data.setChanges(changes(draft));
        if (!new HashSet<>(draft.getLocked()).equals(new HashSet<>(draft.getKnownLocked()))) {
            data.setLocks(draft.getLocked().isEmpty() ? "none" : String.join(", ", draft.getLocked().stream().map(WizardBase::name).toList()));
        }
        data.setWords(words);
        WizardMessage message = new WizardMessage();
        message.setFromUser(true);
        message.setText(words);
        message.setSent(render(draft, SpicyPromptField.WIZARD_TURN, data).strip());
        draft.getMessages().add(message);
        return new Request(draft.getUuid(), ai, system, List.copyOf(sent(draft)), Map.copyOf(draft.getFields()), Set.copyOf(draft.getLocked()), only, people(draft));
    }

    private static List<WizardMessage> sent(PersonaDraft draft) {
        int since = draft.getSince() == null ? 0 : Math.min(draft.getSince(), draft.getMessages().size());
        return draft.getMessages().subList(since, draft.getMessages().size());
    }

    /** What the user changed in the draft since the model last knew it; null for nothing. */
    private static String changes(PersonaDraft draft) {
        List<String> changes = new ArrayList<>();
        draft.getFields().forEach((key, value) -> {
            if (!value.isBlank() && !value.equals(draft.getKnown().get(key))) {
                changes.add(name(key) + ": " + value);
            }
        });
        draft.getKnown().keySet().stream().filter(key -> !draft.getFields().containsKey(key)).forEach(key -> changes.add(name(key) + ": (empty now)"));
        return changes.isEmpty() ? null : String.join("\n\n", changes);
    }

    /**
     * When the chat no longer fits what the model takes, the older half is not sent any more, and the model is told the whole draft again. That is done seldom
     * and in big steps, since the server has to read the chat again after it.
     */
    private void forget(PersonaDraft draft, AI ai, String system, String words) throws Exception {
        int room = TokenLimits.promptTokens(ai, null);
        if (room <= 0) {
            return;
        }
        InferenceService service = inferenceServices.forAIOrThrow(ai);
        long fixed = service.countTokensApprox(system) + service.countTokensApprox(words) + ROOM;
        long chat = tokens(service, sent(draft)) + tokens(service, changes(draft));
        if (fixed + chat <= room) {
            return;
        }
        draft.setKnown(null);
        draft.setKnownLocked(null);
        long left = (room - fixed - tokens(service, changes(draft))) / 2;
        int since = draft.getMessages().size();
        // whole exchanges only: the chat begins with the user
        for (int at = since - 1; at >= (draft.getSince() == null ? 0 : draft.getSince()); at--) {
            if (draft.getMessages().get(at).isFromUser()) {
                if (tokens(service, draft.getMessages().subList(at, draft.getMessages().size())) > left) {
                    break;
                }
                since = at;
            }
        }
        draft.setSince(since);
    }

    private static long tokens(InferenceService service, String text) throws Exception {
        return text == null ? 0 : service.countTokensApprox(text);
    }

    private static long tokens(InferenceService service, List<WizardMessage> messages) throws Exception {
        long tokens = 0;
        for (WizardMessage message : messages) {
            tokens += tokens(service, message.isFromUser() ? message.getSent() : message.getText());
            for (WizardCall call : message.getCalls()) {
                tokens += tokens(service, call.getArguments()) + tokens(service, call.getResult());
            }
        }
        return tokens;
    }

    @Override
    public void take(PersonaDraft draft, Request request, WizardMessage message, Map<String, String> written) {
        if (draft.getMessages().getLast().isFromUser()) {
            // it has read what the message of the user said about the draft
            draft.setKnown(request.fields());
            draft.setKnownLocked(new ArrayList<>(request.locked()));
        }
        draft.getMessages().add(message);
        written.forEach((key, value) -> {
            if (value.isEmpty()) {
                draft.getFields().remove(key);
                draft.getKnown().remove(key);
            } else {
                draft.getFields().put(key, value);
                draft.getKnown().put(key, value);
            }
        });
    }

    @Override
    public String end(PersonaDraft draft) {
        if (draft.getMessages().isEmpty() || !draft.getMessages().getLast().isFromUser()) {
            return null;
        }
        return draft.getMessages().removeLast().getText();
    }

    // --- the model ---

    @Override
    public void run(Request request, Listener listener, CancellationToken token) throws Exception {
        InferenceService service = inferenceServices.forAIOrThrow(request.ai());
        List<LLMChatMessage> payload = payload(request);
        Map<String, String> fields = new LinkedHashMap<>(request.fields());
        ToolSet names = nameTools.tools();
        FunctionSet offered = names.isEmpty() ? functions : functions.and(names.functions());
        JoiJobs.call(kind(), kind(), JobCallType.LLM, () -> {
            for (int round = 0; round < ROUNDS; round++) {
                Round answered = round(service, request, payload, offered, listener, token);
                WizardMessage message = new WizardMessage();
                message.setText(StringUtils.trimToNull(answered.text()));
                message.setReasoning(StringUtils.trimToNull(answered.reasoning()));
                Map<String, String> written = new LinkedHashMap<>();
                for (LLMToolCall call : answered.calls()) {
                    String result;
                    boolean failed = false;
                    try {
                        result = !names.isEmpty() && names.functions().contains(call.getName()) ? lookUp(names.functions(), call, token)
                                : call(call, request, message, fields, written);
                    } catch (IllegalArgumentException e) {
                        failed = true;
                        result = "Error: " + StringUtils.removeEnd(e.getMessage(), ".") + ". Nothing of this call was written; call the function again, corrected.";
                    }
                    message.getCalls().add(new WizardCall(call.getName(), StringUtils.defaultIfBlank(call.getArguments(), "{}"), call.getSignature(), result, failed));
                }
                if (message.getText() == null && message.getCalls().isEmpty()) {
                    throw new IllegalStateException("It answered nothing");
                }
                message.setWritten(new ArrayList<>(written.keySet()));
                listener.onMessage(message, written);
                if (message.getCalls().isEmpty() || !message.getQuestions().isEmpty()) {
                    return null;
                }
                add(payload, message, payload.size(), true);
            }
            return null;
        });
    }

    private static List<LLMChatMessage> payload(Request request) {
        List<LLMChatMessage> payload = new ArrayList<>();
        payload.add(LLMChatMessage.of(LLMRole.SYSTEM, request.system()));
        for (WizardMessage message : request.messages()) {
            if (message.isFromUser()) {
                payload.add(LLMChatMessage.of(LLMRole.USER, message.getSent()));
            } else {
                add(payload, message, payload.size(), false);
            }
        }
        return payload;
    }

    /** The ids of the calls come from their place, so they are the same in every request. */
    private static void add(List<LLMChatMessage> payload, WizardMessage message, int place, boolean now) {
        if (message.getCalls().isEmpty()) {
            payload.add(LLMChatMessage.of(LLMRole.ASSISTANT, message.getText()).withReasoning(message.getReasoning(), now));
            return;
        }
        List<LLMToolCall> calls = new ArrayList<>();
        List<LLMChatMessage> results = new ArrayList<>();
        for (WizardCall call : message.getCalls()) {
            String id = "call_" + place + "_" + calls.size();
            calls.add(LLMToolCall.of(id, call.getName(), call.getArguments(), call.getSignature()));
            results.add(LLMChatMessage.ofToolResult(id, call.getResult()));
        }
        payload.add(LLMChatMessage.ofToolCalls(StringUtils.defaultString(message.getText()), calls).withReasoning(message.getReasoning(), now));
        payload.addAll(results);
    }

    private record Round(String text, String reasoning, List<LLMToolCall> calls) {
    }

    private Round round(InferenceService service, Request asked, List<LLMChatMessage> payload, FunctionSet functions, Listener listener, CancellationToken token) throws Exception {
        if (token.isCancelled()) {
            throw new CancellationException("Stopped");
        }
        CompletableFuture<Round> done = new CompletableFuture<>();
        StringBuilder text = new StringBuilder();
        CancellationToken request;
        try (InferenceSession _ = InferenceSession.open(kind(), "draft:" + asked.draft() + "/model:" + asked.ai().getUuid())) {
            request = service.round(payload, null, functions, false, new InferenceService.InferenceRoundCallback() {
                private final WrittenCalls.Filter filter = new WrittenCalls.Filter(functions);
                private final StringBuilder reasoning = new StringBuilder();

                @Override
                public void onChunk(InferenceService.ChunkType type, String chunk) {
                    if (type == InferenceService.ChunkType.REASONING) {
                        listener.onReasoning(reasoning.append(chunk).toString());
                        return;
                    }
                    String soFar;
                    synchronized (text) {
                        soFar = text.append(filter.pass(chunk)).toString();
                    }
                    listener.onText(soFar);
                }

                @Override
                public void onRound(String text, List<LLMToolCall> calls, InferenceService.RoundUsage usage) {
                    onRound(text, null, calls, usage);
                }

                @Override
                public void onRound(String text, String reasoning, List<LLMToolCall> calls, InferenceService.RoundUsage usage) {
                    WrittenCalls.Read read = WrittenCalls.read(text, functions);
                    List<LLMToolCall> all = new ArrayList<>(calls == null ? List.of() : calls);
                    all.addAll(read.calls());
                    done.complete(new Round(read.text(), reasoning, all));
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
        } catch (TimeoutException e) {
            if (request != null) {
                request.cancel();
            }
            throw new IllegalStateException("The model did not answer in " + MINUTES + " minutes");
        } catch (ExecutionException e) {
            // the words that were there already stay in the chat
            String soFar;
            synchronized (text) {
                soFar = StringUtils.trimToNull(text.toString());
            }
            if (soFar != null) {
                WizardMessage partial = new WizardMessage();
                partial.setText(soFar);
                listener.onMessage(partial, Map.of());
            }
            if (e.getCause() instanceof Exception cause) {
                throw cause;
            }
            throw e;
        } catch (CancellationException e) {
            throw new CancellationException("Stopped");
        } finally {
            forget.run();
        }
    }

    // --- the functions ---

    /** Asks an extension for names or places. What goes wrong is told to the model, as with the other functions. */
    private static String lookUp(FunctionSet names, LLMToolCall call, CancellationToken token) throws Exception {
        try {
            return names.call(call.getName(), StringUtils.defaultIfBlank(call.getArguments(), "{}"), Runnable::run, token::isCancelled).get(1, TimeUnit.MINUTES);
        } catch (ExecutionException | TimeoutException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new IllegalArgumentException(StringUtils.defaultIfBlank(cause.getMessage(), cause.getClass().getSimpleName()));
        }
    }

    private String call(LLMToolCall call, Request request, WizardMessage message, Map<String, String> fields, Map<String, String> written) {
        JsonObject arguments = arguments(call.getArguments());
        if (ASK.equals(call.getName())) {
            message.getQuestions().addAll(questions(arguments, MOST_QUESTIONS - message.getQuestions().size()));
            return "The user sees the questions and answers in the next message.";
        }
        if (READ.equals(call.getName()) && readsPeople()) {
            return read(text(arguments.get("name")), request.people());
        }
        Map<String, String> wanted;
        if (WRITE.equals(call.getName())) {
            wanted = values(arguments);
        } else if (PROPERTY.equals(call.getName()) && ownProperties()) {
            wanted = property(arguments, fields);
        } else {
            throw new IllegalArgumentException("There is no function " + call.getName());
        }
        List<String> done = new ArrayList<>();
        Set<String> kept = new TreeSet<>();
        wanted.forEach((key, value) -> {
            if (request.locked().contains(key) || request.only() != null && !request.only().contains(key)) {
                kept.add(name(key));
                if (!message.getKept().contains(key)) {
                    message.getKept().add(key);
                }
                return;
            }
            fields.put(key, value);
            written.put(key, value);
            done.add(name(key));
        });
        return (done.isEmpty() ? "Nothing was written." : "Written: " + String.join(", ", done) + ".")
                + (kept.isEmpty() ? "" : " Left as the user wants them: " + String.join(", ", kept) + ".");
    }

    /** The names of the personas the model read in the round. */
    public static List<String> readIn(WizardMessage message) {
        return message.getCalls().stream().filter(call -> READ.equals(call.getName()) && !call.isFailed())
                .map(call -> StringUtils.removeStart(StringUtils.substringBefore(call.getResult(), "\n"), NAME_LINE)).distinct().toList();
    }

    /** Whether the model asked an extension for names or places in the round. */
    public static boolean lookedUpIn(WizardMessage message) {
        return message.getCalls().stream().anyMatch(call -> !call.isFailed() && !Set.of(ASK, WRITE, PROPERTY, READ).contains(call.getName()));
    }

    /** The persona with the name; a part of it is enough when only one has it. */
    private static String read(String name, Map<String, String> people) {
        if (people.isEmpty()) {
            throw new IllegalArgumentException("Nobody is there yet");
        }
        String wanted = StringUtils.normalizeSpace(StringUtils.defaultString(name));
        List<String> found = people.keySet().stream().filter(wanted::equalsIgnoreCase).toList();
        if (found.isEmpty() && !wanted.isEmpty()) {
            found = people.keySet().stream().filter(one -> StringUtils.containsIgnoreCase(one, wanted)).toList();
        }
        if (found.size() != 1) {
            throw new IllegalArgumentException((found.isEmpty() ? "There is no persona " + wanted : wanted + " may be more than one") + ". There are: " + String.join(", ", people.keySet()));
        }
        return people.get(found.getFirst());
    }

    private Map<String, String> values(JsonObject arguments) {
        Map<String, String> values = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> argument : arguments.entrySet()) {
            if (fixed(argument.getKey()).isEmpty()) {
                continue;
            }
            JsonElement value = argument.getValue();
            // lines may come as a list
            String text = check(argument.getKey(), value.isJsonArray()
                    ? String.join("\n", value.getAsJsonArray().asList().stream().map(WizardBase::text).filter(Objects::nonNull).toList()) : text(value));
            if (text != null) {
                values.put(argument.getKey(), text);
            }
        }
        if (values.isEmpty()) {
            throw new IllegalArgumentException("Give at least one of " + String.join(", ", fixed().stream().map(Field::key).toList()));
        }
        return values;
    }

    private static Map<String, String> property(JsonObject arguments, Map<String, String> fields) {
        String name = StringUtils.normalizeSpace(StringUtils.defaultString(text(arguments.get("name"))));
        if (name.isEmpty()) {
            throw new IllegalArgumentException("The property needs a name");
        }
        String key = ownKey(fields, name);
        String text = StringUtils.defaultString(text(arguments.get("text")));
        if (text.isEmpty() && !fields.containsKey(key)) {
            throw new IllegalArgumentException("There is no property " + name);
        }
        if (!fields.containsKey(key) && fields.keySet().stream().filter(one -> one.startsWith(OWN)).count() >= MOST_PROPERTIES) {
            throw new IllegalArgumentException("There are " + MOST_PROPERTIES + " properties already");
        }
        return Map.of(key, text);
    }

    /** The key of the property with the name, that of one that is there in any case of its letters. */
    static String ownKey(Map<String, String> fields, String name) {
        String key = OWN + StringUtils.abbreviate(StringUtils.normalizeSpace(name), 80);
        return fields.keySet().stream().filter(key::equalsIgnoreCase).findFirst().orElse(key);
    }

    private static JsonObject arguments(String json) {
        try {
            return JsonParser.parseString(StringUtils.defaultIfBlank(json, "{}")).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("The arguments are no JSON object");
        }
    }

    private static List<WizardQuestion> questions(JsonObject arguments, int most) {
        List<WizardQuestion> questions = new ArrayList<>();
        if (arguments.get("questions") instanceof JsonArray array) {
            for (JsonElement element : array) {
                String text = element.isJsonObject() ? text(element.getAsJsonObject().get("question")) : text(element);
                if (text == null || questions.size() >= most) {
                    continue;
                }
                List<String> suggestions = new ArrayList<>();
                if (element.isJsonObject() && element.getAsJsonObject().get("suggestions") instanceof JsonArray given) {
                    given.forEach(suggestion -> Optional.ofNullable(text(suggestion)).ifPresent(suggestions::add));
                }
                questions.add(new WizardQuestion(text, suggestions));
            }
        }
        if (questions.isEmpty()) {
            throw new IllegalArgumentException("There is no question in it");
        }
        return questions;
    }

    private static String text(JsonElement element) {
        return element == null || !element.isJsonPrimitive() ? null : StringUtils.trimToNull(element.getAsString());
    }

    /** The checked fields of the draft; the name has to be there. */
    protected Map<String, String> checked(PersonaDraft draft) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (Field field : fields(draft)) {
            String value = check(field.key(), draft.getFields().get(field.key()));
            if (value != null) {
                fields.put(field.key(), value);
            }
        }
        if (!fields.containsKey("name")) {
            throw new IllegalArgumentException("The name is missing");
        }
        return fields;
    }

    protected void delete(PersonaDraft draft) throws Exception {
        PersonaDraft stored = personaDraftService.findForUser(draft.getUuid());
        if (stored != null) {
            personaDraftService.delete(stored, false);
        }
    }
}
