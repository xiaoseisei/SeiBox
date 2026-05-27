package com.seibox.seibox.store;

/**
 * 游戏包校验异常。
 * code 与设计文档中的错误码矩阵一致。
 */
public class PackageValidationException extends RuntimeException {

    private final String code;

    public PackageValidationException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
