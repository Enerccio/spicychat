package com.github.enerccio.spicychat.push;

import com.github.enerccio.joi.domain.service.JoiAppSettingsService;
import com.github.enerccio.llm.commons.domain.security.model.ApiKey;
import com.github.enerccio.llm.commons.domain.security.service.ApiKeyService;
import com.github.enerccio.llm.commons.domain.service.InferenceServices;
import com.github.enerccio.llm.commons.domain.service.impl.ExtendableServiceImpl;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import com.github.enerccio.spicychat.api.ApiRecords.PushRegistration;
import com.github.enerccio.spicychat.api.ApiRecords.PushState;
import com.github.enerccio.spicychat.domain.model.PushDevice;
import com.github.enerccio.spicychat.domain.repository.PushDeviceRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;

public class PushDevicesImpl extends ExtendableServiceImpl<PushDevice, PushDeviceRepository> implements PushDevices {

    @Autowired
    private JoiAppSettingsService appSettingsService;
    @Autowired
    private ApiKeyService apiKeyService;
    @Autowired
    private InferenceServices inferenceServices;

    @Override
    @CommonTxReadOnly
    public PushState state(ApiKey credential) throws Exception {
        PushDevice device = credential == null ? null : getRepository().findOf(credential.getUuid());
        return new PushState(PushDevices.settings(appSettingsService).complete(), device != null, device == null || !Boolean.FALSE.equals(device.getReplies()),
                device == null || !Boolean.FALSE.equals(device.getWakes()));
    }

    @Override
    @CommonTx
    public PushState register(ApiKey credential, PushRegistration asked) throws Exception {
        if (credential == null || !credential.getKind().isClient()) {
            throw new IllegalArgumentException("Only a paired phone can be told by a push");
        }
        if (asked.token() == null || !asked.token().matches("[0-9a-fA-F]{32,400}")) {
            throw new IllegalArgumentException("This is no device token");
        }
        if (!PushCipher.isKey(asked.key())) {
            throw new IllegalArgumentException("The key is not 32 bytes in Base64");
        }
        String token = asked.token().toLowerCase(Locale.ROOT);
        for (PushDevice other : getRepository().findAllOf(currentUser.getId())) {
            // the same app paired anew: it is not told twice
            if (token.equals(other.getToken()) && !other.getCredential().equals(credential.getUuid())) {
                delete(other, true);
            }
        }
        PushDevice device = getRepository().findOf(credential.getUuid());
        if (device == null) {
            device = new PushDevice();
            device.setCredential(credential.getUuid());
        }
        device.setToken(token);
        device.setProtectedKey(inferenceServices.protectSecret(asked.key()));
        device.setSandbox("sandbox".equals(asked.environment()));
        device.setReplies(!Boolean.FALSE.equals(asked.replies()));
        device.setWakes(!Boolean.FALSE.equals(asked.wakes()));
        save(device);
        return state(credential);
    }

    @Override
    @CommonTx
    public void forget(ApiKey credential) throws Exception {
        PushDevice device = credential == null ? null : getRepository().findOf(credential.getUuid());
        if (device != null) {
            delete(device, true);
        }
    }

    @Override
    @CommonTx
    public List<PushDevice> findPaired(Long user) throws Exception {
        List<PushDevice> paired = new ArrayList<>();
        for (PushDevice device : getRepository().findAllOf(user)) {
            Long key = apiKeyService.find(device.getCredential());
            ApiKey credential = key == null ? null : apiKeyService.find(key);
            if (credential == null || credential.isDeleted()) {
                delete(device, true);
            } else {
                paired.add(device);
            }
        }
        return paired;
    }

    @Override
    @CommonTx
    public void drop(PushDevice device) throws Exception {
        PushDevice stored = find(device.getId());
        // registered again meanwhile with another token: that one stays
        if (stored != null && java.util.Objects.equals(stored.getToken(), device.getToken())) {
            delete(stored, true);
        }
    }
}
