package com.seibox.minibox.save;

import org.springframework.stereotype.Service;

@Service
public class SaveService {

    private final SaveSnapshotRepository repository;

    public SaveService(SaveSnapshotRepository repository) {
        this.repository = repository;
    }

    public SavePayloadResponse save(Long gameId, SavePayloadRequest request) {
        Integer currentVersion = repository.maxSaveVersion(gameId);
        if (currentVersion != null && request.saveVersion() < currentVersion) {
            SavePayloadResponse current = new SavePayloadResponse(gameId, currentVersion,
                repository.findPayloadByGameId(gameId));
            throw new SaveConflictException(current);
        }

        repository.save(gameId, request.saveVersion(), request.deviceId(),
            request.payload(), currentVersion == null ? "NONE" : "OVERRIDE");
        return new SavePayloadResponse(gameId, request.saveVersion(), request.payload());
    }

    public SavePayloadResponse load(Long gameId) {
        String payload = repository.findPayloadByGameId(gameId);
        if (payload == null) return null;
        Integer version = repository.maxSaveVersion(gameId);
        return new SavePayloadResponse(gameId, version, payload);
    }
}
