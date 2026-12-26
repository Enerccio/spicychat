package com.github.enerccio.spicychat.domain.repository.impl;

import com.github.enerccio.llm.commons.domain.repository.impl.JpaExtendableRepository;
import com.github.enerccio.spicychat.domain.model.PushDevice;
import com.github.enerccio.spicychat.domain.repository.PushDeviceRepository;
import java.util.List;

public class JpaPushDeviceRepository extends JpaExtendableRepository<PushDevice> implements PushDeviceRepository {

    @Override
    protected Class<PushDevice> getEntityClass() {
        return PushDevice.class;
    }

    @Override
    public PushDevice findOf(String credential) throws Exception {
        return entityManager.createQuery("SELECT d FROM PushDevice d WHERE d.deleted = false AND d.credential = :credential", PushDevice.class)
                .setParameter("credential", credential).setMaxResults(1).getResultList().stream().findFirst().orElse(null);
    }

    @Override
    public List<PushDevice> findAllOf(Long user) throws Exception {
        return entityManager.createQuery("SELECT d FROM PushDevice d WHERE d.deleted = false AND d.owner.id = :user ORDER BY d.id ASC", PushDevice.class)
                .setParameter("user", user).getResultList();
    }
}
