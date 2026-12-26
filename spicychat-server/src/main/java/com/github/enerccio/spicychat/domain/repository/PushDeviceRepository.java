package com.github.enerccio.spicychat.domain.repository;

import com.github.enerccio.llm.commons.domain.repository.ExtendableRepository;
import com.github.enerccio.spicychat.domain.model.PushDevice;
import java.util.List;

public interface PushDeviceRepository extends ExtendableRepository<PushDevice> {

    /** The phone of the pairing, null for none. */
    PushDevice findOf(String credential) throws Exception;

    /** The phones of a user. */
    List<PushDevice> findAllOf(Long user) throws Exception;
}
