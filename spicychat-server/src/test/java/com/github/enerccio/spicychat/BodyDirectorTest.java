package com.github.enerccio.spicychat;

import com.github.enerccio.joi.domain.animations.AnimationRoles;
import com.github.enerccio.spicychat.video.BodyDirector;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** What her body does in a video chat. */
class BodyDirectorTest {

    private static final AnimationRoles ROLES = new AnimationRoles(null, null, null, List.of("idle1", "idle2"), List.of("talk"));

    private final List<String> played = new ArrayList<>();
    private final BodyDirector director = new BodyDirector((animation, loop) -> played.add(animation + (loop ? "*" : "")), () -> 0L);

    @Test
    void sheWaitsAndTalks() {
        director.start(ROLES, null);
        director.talks();
        director.talks();
        director.waits();
        director.waits();
        assertThat(played).containsExactly("idle1*", "talk*", "idle2*");
    }

    @Test
    void aGestureIsPlayedToItsEndAndThenSheGoesOnWithWhatSheDoesNow() {
        director.start(ROLES, null);
        director.gesture("wave");
        director.talks();
        assertThat(played).containsExactly("idle1*", "wave");
        director.animationEnded();
        assertThat(played).containsExactly("idle1*", "wave", "talk*");
        // one that ended before is not told twice
        director.animationEnded();
        assertThat(played).hasSize(3);
    }

    @Test
    void aStanceIsHeldWhileSheTalksAndNoGesturePlaysOverIt() {
        director.start(ROLES, null);
        director.stance("dance");
        director.talks();
        director.gesture("wave");
        director.waits();
        assertThat(played).containsExactly("idle1*", "dance*");
        director.stance(null);
        assertThat(played).containsExactly("idle1*", "dance*", "idle2*");
    }

    @Test
    void withoutAnimationsSheStands() {
        director.start(AnimationRoles.NONE, null);
        director.talks();
        director.waits();
        assertThat(played).containsExactly("null*");
        director.gesture("wave");
        director.animationEnded();
        assertThat(played).containsExactly("null*", "wave", "null*");
    }
}
