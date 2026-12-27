package com.github.enerccio.spicychat.domain.service;

import com.github.enerccio.spicychat.domain.model.Ability;
import com.github.enerccio.spicychat.domain.model.PersonaCard;
import com.github.enerccio.spicychat.domain.model.PersonaGroup;
import java.util.Set;

/** What a persona may do by herself: what is chosen on her counts, else on the nearest group that has a choice, else the user's default. */
public interface AbilityService {

    /** @param group the group it comes from, null for the user's default */
    record Inherited(boolean allowed, PersonaGroup group) {
    }

    /** What counts where nothing is chosen on a persona or a group. */
    boolean standard(Ability ability) throws Exception;

    void setStandard(Ability ability, boolean allowed) throws Exception;

    /** What counts where nothing is chosen, in the group or at the top (null). */
    Inherited inherited(Ability ability, PersonaGroup group) throws Exception;

    boolean allowed(PersonaCard card, Ability ability) throws Exception;

    /** The names of the functions she does not have. */
    Set<String> withheld(PersonaCard card) throws Exception;
}
