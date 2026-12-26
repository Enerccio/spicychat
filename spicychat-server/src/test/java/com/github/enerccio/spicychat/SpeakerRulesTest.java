package com.github.enerccio.spicychat;

import com.github.enerccio.spicychat.chat.Names;
import com.github.enerccio.spicychat.chat.SpeakerRules;
import com.github.enerccio.spicychat.chat.SpeakerRules.Candidate;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/** Who is spoken to, who speaks next, and which words are a persona's own. */
class SpeakerRulesTest {

    private static final List<List<String>> NAMES = Names.aliases(List.of("Mira Vale", "Bram", "Lena"));

    private static Candidate one(int index, int talkativeness, int silent, boolean last) {
        return new Candidate(NAMES.get(index), talkativeness, silent, last);
    }

    private static List<Integer> addressed(String text) {
        return SpeakerRules.addressed(text, List.of(one(0, 3, 0, false), one(1, 3, 0, false), one(2, 3, 0, false)));
    }

    @Test
    void theFirstNameIsEnoughWhenItIsOneOnly() {
        assertThat(NAMES.getFirst()).containsExactly("Mira Vale", "Mira");
        assertThat(Names.aliases(List.of("Mira Vale", "Mira Stone"))).containsExactly(List.of("Mira Vale"), List.of("Mira Stone"));
        assertThat(Names.find(" @mira. ", NAMES)).isZero();
        assertThat(Names.find("\"Bram\"", NAMES)).isEqualTo(1);
        assertThat(Names.find("Bramble", NAMES)).isEqualTo(-1);
        assertThat(Names.find(null, NAMES)).isEqualTo(-1);
    }

    @Test
    void whoIsSpokenToIsNotWhoIsSpokenOf() {
        assertThat(addressed("Lena, what do you think? And you, Mira?")).containsExactly(2, 0);
        assertThat(addressed("Hey Bram, more ale!")).containsExactly(1);
        assertThat(addressed("*looks up* Bram! Come here.")).containsExactly(1);
        assertThat(addressed("What does @lena say")).containsExactly(2);
        assertThat(addressed("Good night, Mira Vale.")).containsExactly(0);
        assertThat(addressed("Lena?")).containsExactly(2);
        assertThat(addressed("I saw Lena with Bram at the well")).isEmpty();
        assertThat(addressed("Lena is late again.")).isEmpty();
        assertThat(addressed("The brambles, Lenas and all")).isEmpty();
    }

    @Test
    void theTalkativeAndTheQuietAreDrawnMoreOften() {
        Random random = new Random(7);
        List<Candidate> candidates = List.of(one(0, 5, 3, false), one(1, 1, 3, false), one(2, 5, 0, true));
        int[] count = new int[3];
        for (int i = 0; i < 1000; i++) {
            count[SpeakerRules.draw("Well.", candidates, 0, true, random)]++;
        }
        assertThat(count[2]).as("she just spoke").isZero();
        assertThat(count[0]).isGreaterThan(3 * count[1]);
        assertThat(count[1]).isPositive();
        int nobody = 0;
        for (int i = 0; i < 1000; i++) {
            nobody += SpeakerRules.draw("Well.", candidates, 3, false, random) < 0 ? 1 : 0;
        }
        assertThat(nobody).isBetween(200, 700);
        assertThat(SpeakerRules.draw("Well.", List.of(one(2, 5, 0, true)), 1, true, random)).isEqualTo(-1);
    }

    @Test
    void herWordsEndWhereAnotherBegins() {
        List<String> others = List.of("Bram", "Alex");
        assertThat(Names.ownWords("Mira: Hello there.", NAMES.getFirst(), others)).isEqualTo("Hello there.");
        assertThat(Names.ownWords("**Mira Vale:** Hello.\nStay.\n\nBram: I will.\nMira: Good.", NAMES.getFirst(), others)).isEqualTo("Hello.\nStay.");
        assertThat(Names.ownWords("I told Bram: no.", NAMES.getFirst(), others)).isEqualTo("I told Bram: no.");
        assertThat(Names.ownWords("Alone.", NAMES.getFirst(), List.of())).isEqualTo("Alone.");
    }
}
