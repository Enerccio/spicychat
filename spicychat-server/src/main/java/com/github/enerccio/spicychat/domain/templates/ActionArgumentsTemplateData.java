package com.github.enerccio.spicychat.domain.templates;

import java.util.List;

/** What the templates of an action with several arguments know: {@code {{arg1}}}, {@code {{arg2}}} and so on in place of {@code {{arg}}}. */
public class ActionArgumentsTemplateData extends ActionTemplateData {

    private final List<String> arguments;

    /** Without any, to see which names a template uses. */
    public ActionArgumentsTemplateData() {
        this(List.of());
    }

    public ActionArgumentsTemplateData(List<String> arguments) {
        this.arguments = List.copyOf(arguments);
    }

    /** The name of the argument in the templates, by its place from 0. */
    public static String name(int place) {
        return "arg" + (place + 1);
    }

    private int place(String name) {
        for (int i = 0; i < arguments.size(); i++) {
            if (name(i).equals(name)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean hasProperty(String name) {
        return !"arg".equals(name) && !"args".equals(name) && (place(name) >= 0 || super.hasProperty(name));
    }

    @Override
    public Object resolveProperty(String name) {
        int place = place(name);
        return place >= 0 ? arguments.get(place) : super.resolveProperty(name);
    }
}
