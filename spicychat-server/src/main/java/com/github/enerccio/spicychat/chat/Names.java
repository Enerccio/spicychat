package com.github.enerccio.spicychat.chat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** How those in a group chat are called: by their whole name, or by the first word of it when no one else has it. */
public final class Names {

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    /** What may stand before a name at the start of a sentence. */
    private static final String GREETING = "(?:(?:hey|hi|hello|and|so|well|okay|ok|oh|ah|yes|no|dear|thanks|sorry)[ ,]+)?";

    private Names() {
    }

    /** The names each one of the list answers to, in its order. */
    public static List<List<String>> aliases(List<String> names) {
        Map<String, Integer> count = new LinkedHashMap<>();
        for (String name : names) {
            count.merge(first(name), 1, Integer::sum);
        }
        List<List<String>> aliases = new ArrayList<>();
        for (String name : names) {
            String whole = name.strip();
            List<String> own = new ArrayList<>(List.of(whole));
            if (!first(name).equalsIgnoreCase(whole) && first(name).length() > 1 && count.get(first(name)) == 1) {
                own.add(whole.split("\\s+")[0]);
            }
            aliases.add(own);
        }
        return aliases;
    }

    private static String first(String name) {
        return name.strip().split("\\s+")[0].toLowerCase(java.util.Locale.ROOT);
    }

    private static String any(List<String> aliases) {
        // the longest first: the whole name is tried before its first word
        return "(?:" + String.join("|", aliases.stream().sorted((a, b) -> b.length() - a.length()).map(Pattern::quote).toList()) + ")";
    }

    /** Where the text speaks to one of the names ("Mira, ...", "..., Mira?", "@Mira"), -1 when it does not. */
    public static int addressed(String text, List<String> aliases) {
        String name = any(aliases);
        Matcher matcher = Pattern.compile("@" + name + "\\b"
                + "|(?:^|[.!?…\\n*\"“”]\\s*)" + GREETING + name + "\\s*[,:!?…—–]"
                + "|,\\s*" + name + "\\s*(?:[.!?…*\"”]|$|\\n)"
                + "|^" + GREETING + name + "$", FLAGS).matcher(text);
        return matcher.find() ? matcher.start() : -1;
    }

    /** Whether one of the names is in the text. */
    public static boolean mentioned(String text, List<String> aliases) {
        return Pattern.compile("\\b" + any(aliases) + "\\b", FLAGS).matcher(text).find();
    }

    /** Which of the lists of names the name is of, -1 for none. */
    public static int find(String name, List<List<String>> aliases) {
        String wanted = name == null ? "" : name.strip().replaceAll("^[\"'“@]+|[\"'”.!]+$", "");
        for (int i = 0; i < aliases.size(); i++) {
            if (aliases.get(i).stream().anyMatch(wanted::equalsIgnoreCase)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * What a persona said, without her own name before it and without what the model wrote for the others: it ends where a line begins with
     * the name of another one.
     */
    public static String ownWords(String text, List<String> own, List<String> others) {
        String words = Pattern.compile("(?m)^[ \\t]*\\**" + any(own) + "\\**[ \\t]*:[ \\t]*\\**[ \\t]*", FLAGS).matcher(text).replaceAll("");
        if (others.isEmpty()) {
            return words.strip();
        }
        Matcher other = Pattern.compile("(?m)^[ \\t]*\\**" + any(others) + "\\**[ \\t]*:", FLAGS).matcher(words);
        return (other.find() ? words.substring(0, other.start()) : words).strip();
    }
}
