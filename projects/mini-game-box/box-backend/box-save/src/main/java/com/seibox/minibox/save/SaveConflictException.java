package com.seibox.minibox.save;

public class SaveConflictException extends RuntimeException {

    private final SavePayloadResponse latest;

    public SaveConflictException(SavePayloadResponse latest) {
        super("SAVE_VERSION_CONFLICT");
        this.latest = latest;
    }

    public SavePayloadResponse latest() {
        return latest;
    }
}
