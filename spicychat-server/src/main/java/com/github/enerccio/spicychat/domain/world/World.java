package com.github.enerccio.spicychat.domain.world;

import com.github.enerccio.spicychat.domain.model.NamedText;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What a persona lives in: the properties of her group and the groups above it put together. The nearest value wins; the lore adds up.
 *
 * @param fields the values of the built-in properties but the lore; one that is set nowhere is missing
 * @param custom the user's own properties, by their name in lower case, in the order the outermost group has them first
 * @param lore   the lore of all the groups, the outermost first; empty when there is none
 * @param categories what the personas fill in themselves, by the name in lower case, with what it is about (may be empty)
 */
public record World(Map<GroupField, Value> fields, Map<String, Value> custom, List<Value> lore, Map<String, Value> categories) {

    /** A value and the group it comes from. */
    public record Value(String name, String text, PersonaGroup group) {
    }

    /** @param chain a group and the groups above it, the nearest first; empty for a persona in no group */
    public static World of(List<PersonaGroup> chain) {
        Map<GroupField, Value> fields = new EnumMap<>(GroupField.class);
        Map<String, Value> custom = new LinkedHashMap<>();
        List<Value> lore = new ArrayList<>();
        Map<String, Value> categories = new LinkedHashMap<>();
        for (PersonaGroup group : chain.reversed()) {
            for (GroupField field : GroupField.values()) {
                String text = StringUtils.strip(field.of(group));
                if (StringUtils.isEmpty(text)) {
                    continue;
                }
                Value value = new Value(field.promptName(), text, group);
                if (field == GroupField.LORE) {
                    lore.add(value);
                } else {
                    fields.put(field, value);
                }
            }
            for (NamedText own : group.getCustom()) {
                if (StringUtils.isNoneBlank(own.getName(), own.getText())) {
                    custom.put(own.getName().strip().toLowerCase(Locale.ROOT), new Value(own.getName().strip(), own.getText().strip(), group));
                }
            }
            for (NamedText category : group.getCategories()) {
                String name = StringUtils.normalizeSpace(StringUtils.defaultString(category.getName()));
                if (!name.isEmpty()) {
                    categories.put(name.toLowerCase(Locale.ROOT), new Value(name, StringUtils.normalizeSpace(StringUtils.defaultString(category.getText())), group));
                }
            }
        }
        return new World(fields, custom, lore, categories);
    }

    /** The properties as a prompt has them, a line or a paragraph each; null when there are none. */
    public String text() {
        List<String> lines = new ArrayList<>();
        fields.values().forEach(value -> lines.add(value.name() + ": " + value.text()));
        custom.values().forEach(value -> lines.add(value.name() + ": " + value.text()));
        return lines.isEmpty() ? null : String.join("\n", lines);
    }

    /** The lore as a prompt has it; null when there is none. */
    public String loreText() {
        return lore.isEmpty() ? null : String.join("\n\n", lore.stream().map(Value::text).toList());
    }
}
