package com.github.enerccio.spicychat.domain.service;

import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.repository.UserProfileRepository;
import java.util.List;

/** Who the user is in the chats, see {@link UserProfile}. */
public interface UserProfileService extends ExtendableService<UserProfile, UserProfileRepository> {

    /** The profiles of the user, the preferred one first, the others by handle. The first one is made when there is none, with the name of the user as its handle. */
    List<UserProfile> findProfiles() throws Exception;

    /** The one a new chat starts with. */
    UserProfile preferred() throws Exception;

    /** Makes it the one a new chat starts with. */
    void prefer(UserProfile profile) throws Exception;

    /**
     * Deletes the profile (soft) with its chats and what the personas remember of them. Its place as the preferred one goes to another.
     *
     * @throws IllegalStateException when it is the last one
     */
    void deleteProfile(UserProfile profile) throws Exception;
}
