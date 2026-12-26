package com.github.enerccio.spicychat.push;

import org.apache.commons.lang3.StringUtils;

/**
 * The key of an Apple developer team that pushes to the app, entered in the administration; kept with the settings of the application.
 *
 * @param pushTeam         the id of the team
 * @param pushKeyId        the id of the key
 * @param pushTopic        the bundle id of the app
 * @param protectedPushKey the {@code .p8} file, encrypted with the key of the installation
 */
public record PushSettings(String pushTeam, String pushKeyId, String pushTopic, String protectedPushKey) {

    /** The bundle id of the app as it is built here. */
    public static final String TOPIC = "io.github.enerccio.spicychat";

    public static final PushSettings NONE = new PushSettings(null, null, null, null);

    public boolean complete() {
        return StringUtils.isNoneBlank(pushTeam, pushKeyId, protectedPushKey);
    }

    public String topic() {
        return StringUtils.defaultIfBlank(pushTopic, TOPIC);
    }
}
