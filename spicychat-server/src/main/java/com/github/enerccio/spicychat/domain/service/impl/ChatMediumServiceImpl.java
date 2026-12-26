package com.github.enerccio.spicychat.domain.service.impl;

import com.github.enerccio.joi.domain.model.impl.Conversation;
import com.github.enerccio.joi.domain.model.impl.settings.JoiUserSetting;
import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.service.SettingService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.spicychat.defaults.SpicyDefaults;
import com.github.enerccio.spicychat.domain.model.ChatFeature;
import com.github.enerccio.spicychat.domain.model.GroupMember;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PersonaCardService;
import com.github.enerccio.spicychat.domain.service.PersonaGroupService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

/** The user's media and their default are attributes of the user's settings: a few short texts, never searched. */
public class ChatMediumServiceImpl implements ChatMediumService {

    private static final String MEDIA = "spicychat.media";
    private static final String DEFAULT = "spicychat.medium";
    private static final String KEY = "key";
    private static final String NAME = "name";
    private static final String TEXT = "text";
    private static final String FEATURES = "features";

    @Autowired
    private PersonaService personaService;
    @Autowired
    private SettingService settingService;
    @Autowired
    private PersonaGroupService personaGroupService;
    @Autowired
    @Lazy
    private PersonaCardService personaCardService;
    @Autowired
    @Lazy
    private PrivateChatService privateChatService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;

    private static JsonArray own(JoiUserSetting setting) {
        return setting.getAttributes().get(MEDIA) instanceof JsonArray media ? media : new JsonArray();
    }

    private static String text(JsonObject medium, String key) {
        JsonElement value = medium.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }

    private static Medium medium(JsonObject stored) {
        List<String> features = new ArrayList<>();
        if (stored.get(FEATURES) instanceof JsonArray keys) {
            keys.forEach(key -> features.add(key.getAsString()));
        }
        return new Medium(text(stored, KEY), text(stored, NAME), text(stored, TEXT), ChatFeature.of(features), false);
    }

    private static JsonArray keys(Collection<ChatFeature> features) {
        JsonArray keys = new JsonArray();
        features.forEach(feature -> keys.add(feature.key()));
        return keys;
    }

    @Override
    @CommonTxReadOnly
    public List<Medium> findMedia() throws Exception {
        List<Medium> media = new ArrayList<>();
        for (SpicyDefaults.ChatMedium builtIn : ((SpicyDefaults) personaService.defaults()).chatMedia()) {
            media.add(new Medium(builtIn.key(), builtIn.name(), builtIn.text(), builtIn.features(), true));
        }
        List<Medium> mine = new ArrayList<>();
        for (JsonElement element : own(personaService.getUserSetting())) {
            mine.add(medium(element.getAsJsonObject()));
        }
        mine.sort(Comparator.comparing(Medium::name, String.CASE_INSENSITIVE_ORDER));
        media.addAll(mine);
        return media;
    }

    private static Medium find(List<Medium> media, String key) {
        return key == null ? null : media.stream().filter(medium -> medium.key().equals(key)).findFirst().orElse(null);
    }

    @Override
    @CommonTxReadOnly
    public Medium defaultMedium() throws Exception {
        List<Medium> media = findMedia();
        JsonElement chosen = personaService.getUserSetting().getAttributes().get(DEFAULT);
        Medium medium = find(media, chosen == null || chosen.isJsonNull() ? null : chosen.getAsString());
        return medium == null ? media.getFirst() : medium;
    }

    @Override
    @CommonTx
    public void setDefault(String key) throws Exception {
        JoiUserSetting setting = personaService.getUserSetting();
        if (key == null) {
            setting.getAttributes().remove(DEFAULT);
        } else {
            setting.getAttributes().addProperty(DEFAULT, key);
        }
        settingService.save(setting);
    }

    @Override
    @CommonTxReadOnly
    public Inherited inherited(PersonaGroup group) throws Exception {
        List<Medium> media = findMedia();
        // the nearest first
        for (PersonaGroup at : personaGroupService.chain(group)) {
            Medium medium = find(media, at.getMedium());
            if (medium != null) {
                return new Inherited(medium, at);
            }
        }
        return new Inherited(defaultMedium(), null);
    }

    @Override
    @CommonTxReadOnly
    public Medium effective(String own, PersonaGroup group) throws Exception {
        Medium medium = find(findMedia(), own);
        return medium == null ? inherited(group).medium() : medium;
    }

    @Override
    @CommonTxReadOnly
    public Medium of(Conversation conversation) throws Exception {
        GroupMember member = groupChatService.of(conversation);
        if (member != null) {
            return effective(member.getChat().getMedium(), member.getChat().getGroup());
        }
        if (privateChatService.of(conversation) == null) {
            return null;
        }
        PersonaCard card = personaCardService.of(conversation.getJoi());
        return effective(card.getMedium(), card.getGroup());
    }

    @Override
    @CommonTxReadOnly
    public boolean has(Conversation conversation, ChatFeature feature) throws Exception {
        Medium medium = of(conversation);
        return medium != null && medium.has(feature);
    }

    private static String checked(String name) {
        if (StringUtils.isBlank(name)) {
            throw new IllegalArgumentException("A medium needs a name");
        }
        return StringUtils.abbreviate(name.strip(), 255);
    }

    @Override
    @CommonTx
    public Medium create(String name, String text, Collection<ChatFeature> features) throws Exception {
        JsonObject medium = new JsonObject();
        medium.addProperty(KEY, UUID.randomUUID().toString());
        medium.addProperty(NAME, checked(name));
        medium.addProperty(TEXT, StringUtils.defaultString(text));
        medium.add(FEATURES, keys(features));
        JoiUserSetting setting = personaService.getUserSetting();
        JsonArray media = own(setting).deepCopy();
        media.add(medium);
        store(setting, media);
        return medium(medium);
    }

    @Override
    @CommonTx
    public void change(String key, String name, String text) throws Exception {
        change(key, medium -> {
            if (name != null) {
                medium.addProperty(NAME, checked(name));
            }
            if (text != null) {
                medium.addProperty(TEXT, text);
            }
        });
    }

    @Override
    @CommonTx
    public void setFeatures(String key, Collection<ChatFeature> features) throws Exception {
        change(key, medium -> medium.add(FEATURES, keys(features)));
    }

    private void change(String key, Consumer<JsonObject> how) throws Exception {
        JoiUserSetting setting = personaService.getUserSetting();
        JsonArray media = own(setting).deepCopy();
        for (JsonElement element : media) {
            JsonObject medium = element.getAsJsonObject();
            if (text(medium, KEY).equals(key)) {
                how.accept(medium);
                store(setting, media);
                return;
            }
        }
    }

    @Override
    @CommonTx
    public void delete(String key) throws Exception {
        JoiUserSetting setting = personaService.getUserSetting();
        JsonArray left = new JsonArray();
        for (JsonElement element : own(setting)) {
            if (!text(element.getAsJsonObject(), KEY).equals(key)) {
                left.add(element);
            }
        }
        store(setting, left);
    }

    private void store(JoiUserSetting setting, JsonArray media) throws Exception {
        setting.getAttributes().add(MEDIA, media);
        settingService.save(setting);
    }
}
