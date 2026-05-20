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
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                "error", Map.of(
                    "code", "ORDER_ALREADY_PAID",
                    "message", "Order has already been paid"
                )
            ));
        }
    }
}
