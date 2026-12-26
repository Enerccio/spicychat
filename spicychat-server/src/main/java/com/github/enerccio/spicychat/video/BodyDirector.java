package com.github.enerccio.spicychat.video;

import com.github.enerccio.joi.domain.animations.AnimationRoles;
import java.util.List;
import java.util.Objects;
import java.util.random.RandomGenerator;

/**
 * What the body of a persona does in a video chat, without anything of the page: one of her idle animations while she waits, one of the talking ones
 * while she speaks, and the gestures she chooses in between. An animation she holds (her stance) takes the place of both, and no gesture plays over it.
 * What it is told comes from one thread at a time, that of the page.
 */
public class BodyDirector {

    /** Plays an animation of the user on her body, null for her rest pose. One that does not loop is told back with {@link #animationEnded}. */
    public interface Body {
        void play(String animation, boolean loop);
    }

    private final Body body;
    private final RandomGenerator random;
    private AnimationRoles roles = AnimationRoles.NONE;
    private String stance;
    private boolean talking;
    /** A gesture plays; what she does otherwise goes on after it. */
    private boolean gesturing;
    private String current;
    private String lastIdle;
    private String lastTalking;

    public BodyDirector(Body body, RandomGenerator random) {
        this.body = body;
        this.random = random;
    }

    /** She is shown, or her body was read again: she begins with waiting. */
    public void start(AnimationRoles roles, String stance) {
        this.roles = roles;
        this.stance = stance;
        talking = false;
        gesturing = false;
        current = null;
        go(true);
    }

    public boolean isTalking() {
        return talking;
    }

    /** She speaks from now on. */
    public void talks() {
        if (!talking) {
            talking = true;
            go(false);
        }
    }

    /** She is done speaking. */
    public void waits() {
        if (talking) {
            talking = false;
            go(false);
        }
    }

    /** The animation she holds from now on, null for none. */
    public void stance(String animation) {
        if (!Objects.equals(stance, animation)) {
            stance = animation;
            gesturing = false;
            go(true);
        }
    }

    /** An animation of her choice, once. */
    public void gesture(String animation) {
        if (animation != null && stance == null) {
            gesturing = true;
            body.play(animation, false);
        }
    }

    /** An animation that does not loop came to its end, or could not be played. */
    public void animationEnded() {
        if (gesturing) {
            gesturing = false;
            body.play(current, true);
        }
    }

    /** @param anew whether it is played even when it plays already */
    private void go(boolean anew) {
        String next;
        if (stance != null) {
            next = stance;
        } else if (talking && !roles.talking().isEmpty()) {
            next = lastTalking = pick(roles.talking(), lastTalking);
        } else if (talking) {
            // without one for it she goes on as she stands
            next = current;
        } else {
            next = lastIdle = pick(roles.idle(), lastIdle);
        }
        boolean same = Objects.equals(next, current);
        current = next;
        if (!gesturing && (anew || !same)) {
            body.play(next, true);
        }
    }

    /** One of them, another than the last when there is one. */
    private String pick(List<String> animations, String last) {
        List<String> others = animations.size() < 2 ? animations : animations.stream().filter(animation -> !animation.equals(last)).toList();
        return others.isEmpty() ? null : others.get(random.nextInt(others.size()));
    }
}
