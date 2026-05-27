package com.seibox.seibox.storage;

/**
 * 存储层统一异常, 携带错误码。
 * 错误码与设计文档 Section 4.5 管线错误码矩阵一致。
 */
public class StorageException extends RuntimeException {

    private final String code;

    public StorageException(String code, String message) {
        super(message);
        this.code = code;
    }

    public StorageException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
