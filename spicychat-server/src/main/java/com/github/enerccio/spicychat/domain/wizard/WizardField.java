package com.github.enerccio.spicychat.domain.wizard;

import com.github.enerccio.spicychat.domain.service.Ages;
import com.github.enerccio.spicychat.domain.schedule.Timetable;
import com.github.enerccio.spicychat.loc.S_L;
import java.util.Arrays;
import java.util.Optional;
import org.apache.commons.lang3.StringUtils;

/** The fields of a persona the wizard writes. The key is the name of the argument of the model's function and of the value in the draft. */
public enum WizardField {

    NAME("name", S_L.LABEL_WIZARD_NAME, "Her, his or their name, as the others would say it."),
    AGE("age", S_L.LABEL_AGE, "The age in whole years, 18 or more."),
    ABOUT("about", S_L.LABEL_ABOUT, "Who {{char}} is and how {{char}} talks: character, wishes, faults, habits, opinions, way of speaking, how {{char}} stands to {{user}}. "
            + "Written about {{char}} in the third person, one to three paragraphs. The first two sentences introduce {{char}} to someone who browses."),
    BACKSTORY("backstory", S_L.LABEL_BACKSTORY, "The past of {{char}}: what made {{char}} who {{char}} is, with concrete people, places and events. One to three paragraphs."),
    LOOKS("looks", S_L.LABEL_LOOKS, "How {{char}} looks and dresses, what one notices first. A short paragraph."),
    EXAMPLES("examples", S_L.LABEL_EXAMPLES, "Three to six lines as {{char}} would say them in different moods, a line each, only what {{char}} says."),
    FIRST_MESSAGE("first_message", S_L.LABEL_FIRST_MESSAGE, "The message {{char}} opens the first chat with {{user}} with, as {{char}} would write it. It gives {{user}} something to answer to."),
    TALKATIVENESS("talkativeness", S_L.LABEL_TALKATIVENESS, "How often {{char}} speaks up in a group, from 1 (hardly ever) to 5 (all the time)."),
    SCHEDULE("schedule", S_L.LABEL_SCHEDULE, "The fixed hours of the week of {{char}}, such as work, school or training, a line each: the days, the time from and until, what {{char}} does and where, "
            + "as in: Mon-Fri 09:00-17:00 | Work at the front desk | the city archive. Days are Mon, Tue, Wed, Thu, Fri, Sat, Sun, ranges, or Daily; an end before the start is on the next day. "
            + "Only when the user wants a schedule: without one {{char}} decides from moment to moment. Give all lines every time, also those that stay.");

    private final String key;
    private final S_L label;
    private final String description;

    WizardField(String key, S_L label, String description) {
        this.key = key;
        this.label = label;
        this.description = description;
    }

    public String key() {
        return key;
    }

    public S_L label() {
        return label;
    }

    /** What the model is told of it. */
    public String description() {
        return description;
    }

    public boolean number() {
        return this == AGE || this == TALKATIVENESS;
    }

    public static Optional<WizardField> byKey(String key) {
        return Arrays.stream(values()).filter(field -> field.key.equals(key)).findFirst();
    }

    /**
     * @return the value as the draft keeps it, null when it is blank
     * @throws IllegalArgumentException with what is wrong, in words for the model
     */
    public String check(String value) {
        String text = StringUtils.trimToNull(value);
        if (this == SCHEDULE) {
            return Timetable.text(Timetable.parse(text));
        }
        if (text == null || !number()) {
            return text;
        }
        int number;
        try {
            number = new java.math.BigDecimal(text).intValueExact();
        } catch (ArithmeticException | NumberFormatException e) {
            throw new IllegalArgumentException(key + " is a whole number");
        }
        if (this == AGE) {
            Ages.check(number);
        } else if (number < 1 || number > 5) {
            throw new IllegalArgumentException(key + " goes from 1 to 5");
        }
        return String.valueOf(number);
    }
}
