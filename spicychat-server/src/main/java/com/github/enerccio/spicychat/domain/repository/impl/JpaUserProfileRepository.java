package com.github.enerccio.spicychat.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.spicychat.domain.model.UserProfile;
import com.github.enerccio.spicychat.domain.repository.UserProfileRepository;

public class JpaUserProfileRepository extends JpaExtendableRepository<UserProfile> implements UserProfileRepository {

    @Override
    protected Class<UserProfile> getEntityClass() {
        return UserProfile.class;
    }
}
