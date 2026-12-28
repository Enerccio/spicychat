package com.github.enerccio.spicychat.chat;

import com.github.enerccio.joi.domain.chat.turn.TurnControllerEvent;
import com.github.enerccio.joi.domain.chat.turn.TurnToolProvider;
import com.github.enerccio.joi.domain.model.impl.settings.JoiUserSetting;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.service.ToolService;
import com.github.enerccio.llm.commons.domain.service.function.FunctionDefinition;
import com.github.enerccio.llm.commons.domain.service.function.FunctionSet;
import com.github.enerccio.llm.commons.domain.service.tool.ToolItem;
import com.github.enerccio.llm.commons.domain.service.tool.ToolProviderInfo;
import com.github.enerccio.llm.commons.domain.service.tool.ToolRequest;
import com.github.enerccio.llm.commons.domain.service.tool.ToolSelection;
import com.github.enerccio.llm.commons.domain.service.tool.ToolSet;
import com.github.enerccio.spicychat.domain.model.Ability;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.service.AbilityService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The names and places the installed extensions have to look up ({@link ToolService}): for the wizards, and for a persona who may
 * ({@link Ability#NAMES}). The user chooses the lists in the settings; until then all count.
 */
public class NameTools implements TurnToolProvider {

    private static final Logger log = LoggerFactory.getLogger(NameTools.class);

    /** After what she makes up. */
    private static final int ORDER = 1060;
    private static final String CHOSEN = "spicychat.names";
    /** The longest result a model reads: all lists of names together are many times that. */
    static final int LONGEST = 6000;

    private static final Gson GSON = new Gson();

    @Autowired
    private ToolService toolService;
    @Autowired
    private PersonaService personaService;
    @Autowired
    private SettingService settingService;
    @Autowired
    private PersonaCardService personaCardService;
    @Autowired
    private AbilityService abilityService;

    /** What the user chose, everything that is installed while they chose nothing. */
    public ToolSelection selection() throws Exception {
        if (personaService.getUserSetting().getAttributes().get(CHOSEN) instanceof JsonObject chosen) {
            return GSON.fromJson(chosen, ToolSelection.class);
        }
        ToolSelection all = new ToolSelection();
        for (ToolProviderInfo provider : toolService.getProviders()) {
            all.withItems(provider.ref(), provider.items().stream().map(ToolItem::id).toList());
            all.entry(provider.ref()).setEnabled(true);
        }
        return all;
    }

    public void select(ToolSelection selection) throws Exception {
        JoiUserSetting setting = personaService.getUserSetting();
        setting.getAttributes().add(CHOSEN, GSON.toJsonTree(selection));
        settingService.save(setting);
    }

    /** The functions and how to use them; none when nothing is installed or chosen. */
    public ToolSet tools() {
        try {
            ToolSet tools = toolService.resolve(selection(), new ToolRequest(null, "spicychat"));
            return tools.isEmpty() ? ToolSet.NONE : new ToolSet(shortened(tools.functions()), tools.hint());
        } catch (Exception e) {
            log.warn("The names and places are left out: {}", e.getMessage(), e);
            return ToolSet.NONE;
        }
    }

    /** The same functions, with results a model can read. */
    private static FunctionSet shortened(FunctionSet functions) {
        List<FunctionDefinition> all = functions.getDefinitions().stream().map(one -> FunctionDefinition.dynamic(one.getName(), one.getDescription(),
                one.getParametersSchema(), (continuation, arguments) -> functions
                        .call(one.getName(), GSON.toJson(arguments == null ? Map.of() : arguments), Runnable::run, continuation::isCancelled)
                        .whenComplete((result, error) -> {
                            if (error != null) {
                                continuation.fail(error instanceof CompletionException && error.getCause() != null ? error.getCause() : error);
                            } else if (StringUtils.length(result) > LONGEST) {
                                continuation.complete(result.substring(0, LONGEST) + "\n(This is only the beginning. Ask for less, or for fewer with a filter.)");
                            } else {
                                continuation.complete(result);
                            }
                        }))).toList();
        return FunctionSet.bind(all, NameTools.class);
    }

    /** What the persona is told of them, null when she has none. */
    public String hint(PersonaCard card) throws Exception {
        return card != null && abilityService.allowed(card, Ability.NAMES) ? StringUtils.trimToNull(tools().hint()) : null;
    }

    @Override
    public int order() {
        return ORDER;
    }

    @Override
    public void collect(TurnControllerEvent event) throws Exception {
        PersonaCard card = personaCardService.of(event.getJoi());
        if (event.getInput() == null || event.getInput().conversation() == null || card == null || !abilityService.allowed(card, Ability.NAMES)) {
            return;
        }
        ToolSet tools = tools();
        if (!tools.isEmpty()) {
            event.setFunctions(event.getFunctions().and(tools.functions()));
        }
    }
}
