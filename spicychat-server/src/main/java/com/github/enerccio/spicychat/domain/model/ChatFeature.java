package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.spicychat.loc.S_L;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/** What can be done in a chat beside writing, when its medium has it: the functions of a persona and the part of the page follow from it. */
public enum ChatFeature {

    /** She tags a message with an emoji, and the user hers. */
    REACTIONS("reactions", S_L.LABEL_FEATURE_REACTIONS),
    /** She sends photos of herself, drawn from her 3D body. */
    PHOTOS("photos", S_L.LABEL_FEATURE_PHOTOS),
    /** She sends voice messages, spoken with the voice she has. */
    VOICE("voice", S_L.LABEL_FEATURE_VOICE);

    private final String key;
    private final S_L label;

    ChatFeature(String key, S_L label) {
        this.key = key;
        this.label = label;
    }

    /** As it is stored with a medium. */
    public String key() {
        return key;
    }

    public S_L label() {
        return label;
    }

    /** Those of the keys, in the order of this list; a key nobody knows is left out. */
    public static List<ChatFeature> of(Collection<String> keys) {
        return Arrays.stream(values()).filter(feature -> keys.contains(feature.key)).toList();
    }
}
