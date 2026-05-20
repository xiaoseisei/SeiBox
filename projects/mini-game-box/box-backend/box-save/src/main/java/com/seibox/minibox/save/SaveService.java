package com.seibox.minibox.save;

import org.springframework.stereotype.Service;

@Service
public class SaveService {

    private final SaveSnapshotRepository repository;

    public SaveService(SaveSnapshotRepository repository) {
        this.repository = repository;
    }

    public SavePayloadResponse save(Long userId, Long gameId, SavePayloadRequest request) {
        Integer currentVersion = repository.maxSaveVersion(userId, gameId);
        if (currentVersion != null && request.saveVersion() < currentVersion) {
            SavePayloadResponse current = new SavePayloadResponse(gameId, currentVersion,
                repository.findPayloadByGameId(userId, gameId));
            throw new SaveConflictException(current);
        }

        repository.save(userId, gameId, request.saveVersion(), request.deviceId(),
            request.payload(), currentVersion == null ? "NONE" : "OVERRIDE");
        return new SavePayloadResponse(gameId, request.saveVersion(), request.payload());
    }

    public SavePayloadResponse load(Long userId, Long gameId) {
        String payload = repository.findPayloadByGameId(userId, gameId);
        if (payload == null) return null;
        Integer version = repository.maxSaveVersion(userId, gameId);
        return new SavePayloadResponse(gameId, version, payload);
    }
}
