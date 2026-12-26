package com.github.enerccio.spicychat.push;

import com.github.enerccio.joi.domain.service.JoiAppSettingsService;
import com.github.enerccio.llm.commons.domain.security.model.ApiKey;
import com.github.enerccio.llm.commons.domain.service.ExtendableService;
import com.github.enerccio.spicychat.api.ApiRecords.PushRegistration;
import com.github.enerccio.spicychat.api.ApiRecords.PushState;
import com.github.enerccio.spicychat.domain.model.PushDevice;
import com.github.enerccio.spicychat.domain.repository.PushDeviceRepository;
import java.util.List;

/** The phones that are told by a push, one for each pairing. */
public interface PushDevices extends ExtendableService<PushDevice, PushDeviceRepository> {

    /** What the phone of the pairing is told of; null is a call without one. */
    PushState state(ApiKey credential) throws Exception;

    /** @throws IllegalArgumentException when the token is none, or the call is not of a paired phone */
    PushState register(ApiKey credential, PushRegistration asked) throws Exception;

    void forget(ApiKey credential) throws Exception;

    /** The phones of the user whose pairing still counts; those of an ended pairing are deleted. */
    List<PushDevice> findPaired(Long user) throws Exception;

    /** Apple says that the app is not there any more. */
    void drop(PushDevice device) throws Exception;

    /** What the administrator set up, for the sender. */
    static PushSettings settings(JoiAppSettingsService settings) throws Exception {
        return settings.part(PushSettings.class, PushSettings.NONE);
    }
}
