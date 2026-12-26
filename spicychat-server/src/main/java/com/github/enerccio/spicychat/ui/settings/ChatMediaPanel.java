package com.github.enerccio.spicychat.ui.settings;

import com.github.enerccio.llm.commons.utils.UIUtils;
import com.github.enerccio.spicychat.domain.model.ChatFeature;
import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.service.ChatMediumService.Medium;
import com.github.enerccio.spicychat.loc.S_L;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.checkbox.CheckboxGroup;
import com.vaadin.flow.component.select.Select;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** User Settings → Chat media: what a chat can be in the story, and which it is where nothing else is chosen. */
@Configurable
public class ChatMediaPanel extends TextsPanel {

    @Autowired
    private ChatMediumService chatMediumService;

    public ChatMediaPanel() {
        super(S_L.HELP_MEDIA, S_L.LABEL_NEW_MEDIUM);
    }

    @Override
    protected Component above() throws Exception {
        List<Medium> media = chatMediumService.findMedia();
        Select<Medium> standard = new Select<>();
        standard.setLabel(loc.getValue(S_L.LABEL_DEFAULT_MEDIUM));
        standard.setHelperText(loc.getValue(S_L.HELP_DEFAULT_MEDIUM));
        standard.setItems(media);
        standard.setItemLabelGenerator(Medium::name);
        standard.setValue(chatMediumService.defaultMedium());
        standard.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                run(() -> chatMediumService.setDefault(e.getValue().key()));
            }
        });
        return standard;
    }

    @Override
    protected List<NamedOne> texts() throws Exception {
        return chatMediumService.findMedia().stream().map(one -> new NamedOne(one.key(), one.name(), one.text(), one.builtIn())).toList();
    }

    @Override
    protected void create(String name, String text, String from) throws Exception {
        Medium copied = medium(from);
        chatMediumService.create(name, text, copied == null ? List.of() : copied.features());
    }

    private Medium medium(String key) throws Exception {
        return chatMediumService.findMedia().stream().filter(one -> one.key().equals(key)).findFirst().orElse(null);
    }

    /** What can be done in its chats beside writing. */
    @Override
    protected Component below(NamedOne one) throws Exception {
        CheckboxGroup<ChatFeature> features = new CheckboxGroup<>();
        features.setLabel(loc.getValue(S_L.LABEL_MEDIUM_FEATURES));
        features.setItems(ChatFeature.values());
        features.setItemLabelGenerator(feature -> loc.getValue(feature.label()));
        features.setValue(Set.copyOf(medium(one.key()).features()));
        features.setReadOnly(one.builtIn());
        features.addValueChangeListener(e -> {
            if (e.isFromClient()) {
                try {
                    chatMediumService.setFeatures(one.key(), e.getValue());
                } catch (Exception ex) {
                    UIUtils.internalServerError(loc, ex);
                }
            }
        });
        return features;
    }

    @Override
    protected void change(String key, String name, String text) throws Exception {
        chatMediumService.change(key, name, text);
    }

    @Override
    protected void delete(String key) throws Exception {
        chatMediumService.delete(key);
    }
}
