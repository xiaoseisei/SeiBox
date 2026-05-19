package com.seibox.minibox.save;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

@Service
public class SaveService {

    private final Map<Long, SavePayloadResponse> saves = new ConcurrentHashMap<>();

    public SavePayloadResponse save(Long gameId, SavePayloadRequest request) {
        SavePayloadResponse current = saves.get(gameId);
        if (current != null && request.saveVersion() < current.saveVersion()) {
            throw new SaveConflictException(current);
        }

        SavePayloadResponse latest = new SavePayloadResponse(gameId, request.saveVersion(), request.payload());
        saves.put(gameId, latest);
        return latest;
    }

    public SavePayloadResponse load(Long gameId) {
        return saves.get(gameId);
    }
}
