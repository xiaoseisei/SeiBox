package com.seibox.minibox.iap;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

@Service
public class IapService {

    private final Map<String, PurchaseOrderResponse> orders = new ConcurrentHashMap<>();

    public PurchaseOrderResponse createOrder(CreateOrderRequest request) {
        String orderNo = "IAP-" + UUID.randomUUID();
        PurchaseOrderResponse order = new PurchaseOrderResponse(orderNo, "CREATED", 600);
        orders.put(orderNo, order);
        return order;
    }

    public PurchaseOrderResponse pay(String orderNo) {
        PurchaseOrderResponse existing = orders.get(orderNo);
        if (existing == null) {
            PurchaseOrderResponse seeded = new PurchaseOrderResponse(orderNo, "CREATED", 600);
            orders.put(orderNo, seeded);
            existing = seeded;
        }

        if ("PAID".equals(existing.status())) {
            throw new IllegalStateException("ORDER_ALREADY_PAID");
        }

        PurchaseOrderResponse paid = new PurchaseOrderResponse(orderNo, "PAID", existing.amountFen());
        orders.put(orderNo, paid);
        return paid;
    }
}
