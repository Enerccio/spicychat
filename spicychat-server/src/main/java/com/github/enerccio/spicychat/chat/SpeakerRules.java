package com.github.enerccio.spicychat.chat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.random.RandomGenerator;

/** Who speaks next in a group chat when no model is asked. */
public final class SpeakerRules {

    /** How much a persona who was named, without being spoken to, is likelier to speak. */
    private static final int NAMED = 3;
    /** The weight of nobody speaking, for each line the personas said since the user. */
    private static final int NOBODY = 5;
    /** More lines of silence than this don't make her likelier to speak. */
    private static final int LONG_SILENCE = 5;

    /**
     * Someone who may speak.
     *
     * @param talkativeness from 1 to 5
     * @param silent        how many lines were said since she last spoke
     * @param last          whether she had the word last: she does not get it again unless she is spoken to
     */
    public record Candidate(List<String> aliases, int talkativeness, int silent, boolean last) {
    }

    private SpeakerRules() {
    }

    /** Those the text speaks to, in the order it does. */
    public static List<Integer> addressed(String text, List<Candidate> candidates) {
        record Found(int index, int at) {
        }
        List<Found> found = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            int at = Names.addressed(text, candidates.get(i).aliases());
            if (at >= 0) {
                found.add(new Found(i, at));
            }
        }
        return found.stream().sorted(Comparator.comparingInt(Found::at)).map(Found::index).toList();
    }

    /**
     * Draws one of them, by how talkative they are and how long they have been silent.
     *
     * @param text the last line
     * @param said how many lines the personas said since the user
     * @param must whether someone has to speak
     * @return -1 for nobody
     */
    public static int draw(String text, List<Candidate> candidates, int said, boolean must, RandomGenerator random) {
        int[] weights = new int[candidates.size()];
        int sum = 0;
        for (int i = 0; i < weights.length; i++) {
            Candidate candidate = candidates.get(i);
            weights[i] = candidate.last() ? 0 : candidate.talkativeness() * (1 + Math.min(LONG_SILENCE, candidate.silent())) * (Names.mentioned(text, candidate.aliases()) ? NAMED : 1);
            sum += weights[i];
        }
        if (sum == 0) {
            return -1;
        }
        int at = random.nextInt(sum + (must ? 0 : NOBODY * said));
        for (int i = 0; i < weights.length; i++) {
            at -= weights[i];
            if (at < 0) {
                return i;
            }
        }
        return -1;
    }
}
