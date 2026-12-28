package com.github.enerccio.spicychat.domain.model;

import com.github.enerccio.joi.domain.chat.BodyTools;
import com.github.enerccio.joi.domain.chat.MoodTools;
import com.github.enerccio.joi.domain.chat.WorkspaceTools;
import com.github.enerccio.spicychat.chat.Lore;
import com.github.enerccio.spicychat.loc.S_L;
import java.util.Set;

/**
 * What a persona may do by herself, beside talking and remembering: each one is a few functions. A persona or a group
 * allows it or not, else what is inherited counts ({@code AbilityService}). The order is that of the pages.
 */
public enum Ability {

    FILES("files", true, S_L.LABEL_ABILITY_FILES, S_L.HELP_ABILITY_FILES, "write_file", "append_file", "read_file", "list_files", WorkspaceTools.VIEW_IMAGE),
    /** Of no use without {@link #FILES}. */
    SORT_FILES("sort-files", false, S_L.LABEL_ABILITY_SORT_FILES, S_L.HELP_ABILITY_SORT_FILES, "copy_file", "delete_file", "grep_files", "merge_files", "move_file",
            "regex_replace_in_file", "replace_in_file", "unzip_file", WorkspaceTools.LIST_IMAGES, WorkspaceTools.SAVE_IMAGE),
    LORE("lore", true, S_L.LABEL_ABILITY_LORE, S_L.HELP_ABILITY_LORE, Lore.ADD_LORE),
    /** The functions are those of the extensions that are installed: {@code NameTools} offers them. */
    NAMES("names", false, S_L.LABEL_ABILITY_NAMES, S_L.HELP_ABILITY_NAMES),
    MOOD("mood", true, S_L.LABEL_ABILITY_MOOD, S_L.HELP_ABILITY_MOOD, MoodTools.SET_MOOD),
    CLOTHES("clothes", true, S_L.LABEL_ABILITY_CLOTHES, S_L.HELP_ABILITY_CLOTHES, BodyTools.CHANGE_BODY_PART, BodyTools.LIST_OUTFITS, BodyTools.SET_OUTFIT),
    BODIES("bodies", false, S_L.LABEL_ABILITY_BODIES, S_L.HELP_ABILITY_BODIES, BodyTools.LIST_BODIES, BodyTools.SWITCH_BODY);

    private final String key;
    private final boolean standard;
    private final S_L label;
    private final S_L help;
    private final Set<String> functions;

    Ability(String key, boolean standard, S_L label, S_L help, String... functions) {
        this.key = key;
        this.standard = standard;
        this.label = label;
        this.help = help;
        this.functions = Set.of(functions);
    }

    /** As it is stored. */
    public String key() {
        return key;
    }

    /** Whether it is allowed where nobody chose anything. */
    public boolean standard() {
        return standard;
    }

    public S_L label() {
        return label;
    }

    public S_L help() {
        return help;
    }

    /** The names of the functions she has with it. */
    public Set<String> functions() {
        return functions;
    }
}
