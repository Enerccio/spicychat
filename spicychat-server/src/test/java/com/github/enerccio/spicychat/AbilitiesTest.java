package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.bodies.TestCharacter;
import com.github.enerccio.joi.domain.chat.ChatService;
import com.github.enerccio.joi.domain.chat.turn.TurnInput;
import com.github.enerccio.joi.domain.service.AnimationPackService;
import com.github.enerccio.joi.domain.service.BodyService;
import com.github.enerccio.joi.domain.service.JoiService;
import com.github.enerccio.joi.domain.service.ModelService;
import com.github.enerccio.llm.commons.test.PlatformTestBase;
import com.github.enerccio.llm.commons.test.llm.MockLLMRequest;
import com.github.enerccio.llm.commons.test.llm.MockLLMResponse;
import com.github.enerccio.spicychat.domain.model.Ability;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.service.AbilityService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import com.github.enerccio.spicychat.ui.dialogs.GroupDialog;
import com.github.enerccio.spicychat.ui.settings.AbilitiesPanel;
import com.github.enerccio.spicychat.ui.widgets.AbilitiesField;
import com.vaadin.flow.component.checkbox.Checkbox;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** What a persona may do by herself: which choice counts, and which functions follow. */
class AbilitiesTest extends PlatformTestBase {

    @Autowired
    private AbilityService abilities;
    @Autowired
    private PersonaGroupService groups;
    @Autowired
    private PersonaCardService cards;
    @Autowired
    private PrivateChatService chats;
    @Autowired
    private UserProfileService profiles;
    @Autowired
    private JoiService joiService;
    @Autowired
    private ChatService chatService;
    @Autowired
    private ModelService modelService;
    @Autowired
    private BodyService bodyService;
    @Autowired
    private AnimationPackService packService;

    private PersonaGroup world;
    private PersonaGroup inn;
    private PersonaCard mira;

    @BeforeEach
    void setUp() throws Exception {
        login();
        world = groups.create("World", null);
        inn = groups.create("Inn", world);
        mira = cards.create("Mira", inn);
        long ai = createAI().getId();
        joiService.update(mira.getJoi(), joi -> joi.setChatModel(ai));
        TestCharacter.embody(joiService.find(mira.getJoi().getId()), modelService, bodyService, packService);
    }

    private PersonaCard stored() throws Exception {
        return cards.findForUser(mira.getUuid());
    }

    private void choose(PersonaGroup group, Ability ability, Boolean allowed) throws Exception {
        PersonaGroup stored = groups.findForUser(group.getUuid());
        stored.setAbility(ability, allowed);
        groups.save(stored);
    }

    private void choose(Ability ability, Boolean allowed) throws Exception {
        PersonaCard card = stored();
        card.setAbility(ability, allowed);
        cards.save(card);
    }

    private MockLLMRequest say() throws Exception {
        llm.enqueue(MockLLMResponse.text("Yes."));
        chatService.chat(joiService.find(mira.getJoi().getId()), new TurnInput("Hello", null, false, false)
                .in(chats.open(stored(), profiles.preferred()).getConversation()), null).get(30, TimeUnit.SECONDS);
        return llm.getCompletionRequests().getLast();
    }

    @Test
    void theNearestChoiceCounts() throws Exception {
        assertThat(abilities.allowed(stored(), Ability.BODIES)).as("nobody chose").isFalse();
        assertThat(abilities.allowed(stored(), Ability.CLOTHES)).isTrue();
        abilities.setStandard(Ability.BODIES, true);
        assertThat(abilities.allowed(stored(), Ability.BODIES)).as("the user's default").isTrue();
        choose(world, Ability.BODIES, false);
        assertThat(abilities.allowed(stored(), Ability.BODIES)).as("the outer group").isFalse();
        assertThat(abilities.inherited(Ability.BODIES, groups.findForUser(inn.getUuid())).group().getName()).isEqualTo("World");
        choose(inn, Ability.BODIES, true);
        assertThat(abilities.allowed(stored(), Ability.BODIES)).as("the nearer group").isTrue();
        choose(Ability.BODIES, false);
        assertThat(abilities.allowed(stored(), Ability.BODIES)).as("her own").isFalse();
        choose(Ability.BODIES, null);
        assertThat(abilities.allowed(stored(), Ability.BODIES)).as("taken back").isTrue();
    }

    @Test
    void herFunctionsFollow() throws Exception {
        PersonaCard card = stored();
        card.setLooks("Red hair and freckles.");
        cards.save(card);
        MockLLMRequest usual = say();
        assertThat(usual.getBody().get("tools").toString()).contains("\"write_file\"", "\"append_file\"", "\"read_file\"", "\"list_files\"", "\"set_mood\"", "\"set_outfit\"", "\"remember\"")
                .doesNotContain("\"switch_body\"", "\"list_bodies\"", "\"delete_file\"", "\"unzip_file\"", "\"save_chat_image\"");
        assertThat(usual.getPromptText()).as("told with her body").doesNotContain("Red hair");
        assertThat(usual.getPromptText()).contains("Your outfits:", "write it with write_file").doesNotContain("Your other bodies");

        choose(Ability.BODIES, true);
        choose(Ability.SORT_FILES, true);
        choose(Ability.MOOD, false);
        choose(Ability.CLOTHES, false);
        MockLLMRequest changed = say();
        assertThat(changed.getBody().get("tools").toString()).contains("\"switch_body\"", "\"list_bodies\"", "\"delete_file\"", "\"unzip_file\"", "\"save_chat_image\"")
                .doesNotContain("\"set_mood\"", "\"set_outfit\"", "\"change_body_part\"");
        assertThat(changed.getPromptText()).contains("Your other bodies").doesNotContain("Your outfits:", "Parts you can switch");

        // organizing needs reading and writing
        choose(Ability.FILES, false);
        MockLLMRequest none = say();
        assertThat(none.getBody().get("tools").toString()).doesNotContain("_file\"", "_files\"", "chat_image", "view_image").contains("\"remember\"");
        assertThat(none.getPromptText()).doesNotContain("write_file");
    }

    @Test
    void whatHerBodyHasNothingForIsNotOffered() throws Exception {
        choose(Ability.BODIES, true);
        var joi = joiService.find(mira.getJoi().getId());
        for (var body : bodyService.findForJoi(joi)) {
            bodyService.deleteBody(body);
        }
        PersonaCard card = stored();
        card.setLooks("Red hair and freckles.");
        cards.save(card);
        bodyService.create(joi, "Bare");
        assertThat(say().getPromptText()).as("nobody described the body").contains("Red hair and freckles.");
        assertThat(say().getBody().get("tools").toString()).contains("\"set_mood\"")
                .doesNotContain("\"set_outfit\"", "\"list_outfits\"", "\"change_body_part\"", "\"switch_body\"", "\"list_bodies\"");
    }

    /** Every name is one the core has: a function renamed there would be offered to all. */
    @Test
    void theNamesAreThoseOfTheCore() throws Exception {
        for (Ability ability : Ability.values()) {
            abilities.setStandard(ability, true);
        }
        String offered = say().getBody().get("tools").toString();
        for (Ability ability : Ability.values()) {
            for (String function : ability.functions()) {
                // offered only to a model that sees images
                if (!"view_image".equals(function)) {
                    assertThat(offered).contains("\"" + function + "\"");
                }
            }
        }
    }

    @Test
    void thePagesSayWhatIsInherited() throws Exception {
        choose(world, Ability.BODIES, true);
        AbilitiesField field = new AbilitiesField(stored()::ability, groups.findForUser(inn.getUuid()), (_, _) -> {
        });
        assertThat(field.field(Ability.BODIES).getEmptySelectionCaption()).isEqualTo("Yes (from World)");
        assertThat(field.field(Ability.SORT_FILES).getEmptySelectionCaption()).isEqualTo("No (default)");
        assertThat(field.get(Ability.BODIES)).isNull();

        GroupDialog dialog = new GroupDialog(groups.findForUser(inn.getUuid()), () -> {
        });
        dialog.create();
        dialog.getAbilities().field(Ability.BODIES).setValue(false);
        dialog.saveForTest();
        assertThat(groups.findForUser(inn.getUuid()).ability(Ability.BODIES)).isFalse();
        assertThat(groups.findForUser(inn.getUuid()).ability(Ability.CLOTHES)).isNull();

        AbilitiesPanel panel = new AbilitiesPanel();
        var page = panel.create();
        panel.refresh();
        List<Boolean> boxes = page.getChildren().filter(Checkbox.class::isInstance).map(box -> ((Checkbox) box).getValue()).toList();
        assertThat(boxes).containsExactly(true, false, true, false, true, true, false);
    }
}
