package com.seibox.seibox.common;

import com.seibox.seibox.store.PackageValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.util.Map;

@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(PackageValidationException.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handleValidation(
            PackageValidationException exception) {
        log.warn("业务校验失败: code={}, message={}", exception.getCode(), exception.getMessage());
        ApiResponse<Map<String, String>> response = new ApiResponse<>(
                400, exception.getMessage(), Map.of("errorCode", exception.getCode())
        );
        return ResponseEntity.badRequest().body(response);
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalState(IllegalStateException exception) {
        log.warn("非法状态: {}", exception.getMessage());
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiResponse.fail(401, exception.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Map<String, String>>> handleUnexpected(Exception exception) {
        log.error("未预期异常", exception);
        ApiResponse<Map<String, String>> response = new ApiResponse<>(
                500, "服务器内部错误", Map.of("errorCode", "INTERNAL_SERVER_ERROR")
        );
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }
}
