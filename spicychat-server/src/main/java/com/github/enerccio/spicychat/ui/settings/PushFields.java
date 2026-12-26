package com.github.enerccio.spicychat.ui.settings;

import com.github.enerccio.joi.domain.service.JoiAppSettingsService;
import com.github.enerccio.joi.ui.tabs.SettingsFieldsContributor;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.spicychat.loc.S_L;
import com.github.enerccio.spicychat.push.Apns;
import com.github.enerccio.spicychat.push.PushDevices;
import com.github.enerccio.spicychat.push.PushSettings;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.H4;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

/** Administration → App settings: the key of the team whose app is told by a push. The key itself is never shown again. */
@Configurable
public class PushFields implements SettingsFieldsContributor.AppFields {

    @Autowired
    private Localization loc;
    @Autowired
    private JoiAppSettingsService appSettingsService;
    @Autowired
    private InferenceServices inferenceServices;

    private TextField team;
    private TextField keyId;
    private TextField topic;
    private TextArea key;

    @Override
    public List<Component> create() {
        H4 title = new H4(loc.getValue(S_L.LABEL_PUSH));
        Span help = new Span(loc.getValue(S_L.HELP_PUSH));
        help.addClassName(CssStyles.HINT_TEXT);
        team = field(S_L.LABEL_PUSH_TEAM);
        keyId = field(S_L.LABEL_PUSH_KEY_ID);
        topic = field(S_L.LABEL_PUSH_TOPIC);
        topic.setPlaceholder(PushSettings.TOPIC);
        key = new TextArea(loc.getValue(S_L.LABEL_PUSH_KEY));
        key.setWidth("30em");
        key.setMaxRows(6);
        return List.of(title, help, team, keyId, topic, key);
    }

    private TextField field(S_L label) {
        TextField field = new TextField(loc.getValue(label));
        field.setWidth("20em");
        return field;
    }

    @Override
    public void refresh() throws Exception {
        PushSettings now = PushDevices.settings(appSettingsService);
        team.setValue(StringUtils.defaultString(now.pushTeam()));
        keyId.setValue(StringUtils.defaultString(now.pushKeyId()));
        topic.setValue(StringUtils.defaultString(now.pushTopic()));
        key.clear();
        key.setPlaceholder(loc.getValue(StringUtils.isBlank(now.protectedPushKey()) ? S_L.HELP_PUSH_KEY : S_L.HELP_PUSH_KEY_KEPT));
    }

    /** An empty key keeps the one there is; without a team there is none. */
    @Override
    public void save() throws Exception {
        String kept = PushDevices.settings(appSettingsService).protectedPushKey();
        String entered = StringUtils.strip(key.getValue());
        if (StringUtils.isNotBlank(entered)) {
            Apns.key(entered);
            kept = inferenceServices.protectSecret(entered);
        }
        String of = StringUtils.strip(team.getValue());
        // a value that is null is left as it was: an empty one is stored
        appSettingsService.savePart(new PushSettings(of, StringUtils.strip(keyId.getValue()), StringUtils.strip(topic.getValue()), StringUtils.isBlank(of) ? "" : StringUtils.defaultString(kept)));
        refresh();
    }

    /** For tests. */
    public void fillForTest(String team, String keyId, String key) {
        this.team.setValue(team);
        this.keyId.setValue(keyId);
        this.key.setValue(key);
    }
}
