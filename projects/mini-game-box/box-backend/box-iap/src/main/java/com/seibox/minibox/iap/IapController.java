package com.seibox.minibox.iap;

import com.seibox.minibox.common.ApiResponse;
import com.seibox.minibox.common.CurrentUserContext;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/iap")
public class IapController {

    private final IapService iapService;

    public IapController(IapService iapService) {
        this.iapService = iapService;
    }

    @PostMapping("/order")
    public ApiResponse<PurchaseOrderResponse> createOrder(@RequestBody CreateOrderRequest request) {
        return ApiResponse.ok(iapService.createOrder(CurrentUserContext.getUserId(), request));
    }

    @PostMapping("/order/{orderNo}/pay")
    public ResponseEntity<?> pay(@PathVariable String orderNo) {
        try {
            return ResponseEntity.ok(ApiResponse.ok(iapService.pay(CurrentUserContext.getUserId(), orderNo)));
        } catch (IllegalStateException ex) {
            String code = ex.getMessage() == null ? "UNKNOWN_ERROR" : ex.getMessage();
            return ResponseEntity.status(resolveHttpStatus(code)).body(Map.of(
                "error", Map.of(
                    "code", code,
                    "message", errorMessage(code)
                )
            ));
        }
    }

    private HttpStatus resolveHttpStatus(String code) {
        return switch (code) {
            case "ORDER_ALREADY_PAID", "INSUFFICIENT_WALLET_BALANCE" -> HttpStatus.CONFLICT;
            case "ORDER_NOT_FOUND", "USER_NOT_FOUND" -> HttpStatus.NOT_FOUND;
            default -> HttpStatus.BAD_REQUEST;
        };
    }

    private String errorMessage(String code) {
        return switch (code) {
            case "ORDER_ALREADY_PAID" -> "Order has already been paid";
            case "INSUFFICIENT_WALLET_BALANCE" -> "Wallet balance is not enough";
            case "ORDER_NOT_FOUND" -> "Order does not exist";
            case "USER_NOT_FOUND" -> "User does not exist";
            default -> "Request cannot be processed";
        };
    }
}
