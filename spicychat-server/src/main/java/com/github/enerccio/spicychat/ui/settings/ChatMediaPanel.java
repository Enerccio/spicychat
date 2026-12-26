package com.github.enerccio.spicychat.ui.settings;

import com.github.enerccio.spicychat.domain.service.ChatMediumService;
import com.github.enerccio.spicychat.domain.service.ChatMediumService.Medium;
import com.github.enerccio.spicychat.loc.S_L;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.select.Select;
import java.util.List;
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
    protected void create(String name, String text) throws Exception {
        chatMediumService.create(name, text);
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
