package com.github.enerccio.spicychat.domain.service.impl;

import com.github.enerccio.joi.domain.service.PersonaService;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.repository.UserProfileRepository;
import com.github.enerccio.spicychat.domain.service.Ages;
import com.github.enerccio.spicychat.domain.service.GroupChatService;
import com.github.enerccio.spicychat.domain.service.PrivateChatService;
import com.github.enerccio.spicychat.domain.service.UserProfileService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;

public class UserProfileServiceImpl extends ExtendableServiceImpl<UserProfile, UserProfileRepository> implements UserProfileService {

    @Autowired
    private PersonaService personaService;
    @Autowired
    @Lazy
    private PrivateChatService privateChatService;
    @Autowired
    @Lazy
    private GroupChatService groupChatService;

    @Override
    @CommonTx
    public UserProfile save(UserProfile profile) throws Exception {
        // one with a name alone is shown by it
        String handle = StringUtils.strip(StringUtils.defaultIfBlank(profile.getHandle(), profile.getGivenName()));
        if (StringUtils.isEmpty(handle)) {
            throw new IllegalArgumentException("A profile needs a handle");
        }
        Ages.check(profile.getAge());
        profile.setHandle(StringUtils.abbreviate(handle, 255));
        profile.setName(StringUtils.abbreviate(StringUtils.stripToNull(profile.getGivenName()), 255));
        return super.save(profile);
    }

    @Override
    @CommonTx
    public List<UserProfile> findProfiles() throws Exception {
        List<UserProfile> profiles = new ArrayList<>(findAllForUser());
        if (profiles.isEmpty()) {
            UserProfile first = new UserProfile();
            first.setHandle(StringUtils.defaultIfBlank(personaService.userName(), "User"));
            first.setPreferred(true);
            profiles.add(save(first));
        }
        profiles.sort(Comparator.comparing((UserProfile profile) -> !profile.isPreferred()).thenComparing(UserProfile::getHandle, String.CASE_INSENSITIVE_ORDER));
        return profiles;
    }

    @Override
    @CommonTx
    public UserProfile preferred() throws Exception {
        return findProfiles().getFirst();
    }

    @Override
    @CommonTx
    public void prefer(UserProfile profile) throws Exception {
        for (UserProfile other : findAllForUser()) {
            boolean preferred = other.getId().equals(profile.getId());
            if (other.isPreferred() != preferred) {
                other.setPreferred(preferred);
                save(other);
            }
        }
    }

    @Override
    @CommonTx
    public void deleteProfile(UserProfile profile) throws Exception {
        UserProfile stored = findForUser(profile.getUuid());
        if (stored == null) {
            return;
        }
        List<UserProfile> others = findProfiles().stream().filter(other -> !other.getId().equals(stored.getId())).toList();
        if (others.isEmpty()) {
            throw new IllegalStateException("The last profile stays");
        }
        groupChatService.deleteOf(stored);
        privateChatService.deleteOf(stored);
        delete(stored, false);
        if (stored.isPreferred()) {
            prefer(others.getFirst());
        }
    }
}
