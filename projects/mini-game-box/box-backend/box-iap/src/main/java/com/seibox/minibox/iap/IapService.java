package com.seibox.minibox.iap;

import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class IapService {

    private final PurchaseOrderRepository repository;

    public IapService(PurchaseOrderRepository repository) {
        this.repository = repository;
    }

    public PurchaseOrderResponse createOrder(Long userId, CreateOrderRequest request) {
        String orderNo = "IAP-" + UUID.randomUUID();
        int amount = 600;
        repository.createOrder(
            orderNo,
            userId,
            request.gameId(),
            request.skuId() != null ? request.skuId() : "unknown",
            request.skuId() != null ? request.skuId() : "未知商品",
            amount,
            "CREATED"
        );
        return new PurchaseOrderResponse(orderNo, "CREATED", amount);
    }

    public PurchaseOrderResponse pay(Long userId, String orderNo) {
        Object[] existing = repository.findByOrderNo(userId, orderNo);
        if (existing == null) {
            int amount = 600;
            repository.createOrder(orderNo, userId, 1L, "unknown", "未知商品", amount, "CREATED");
            repository.markPaid(userId, orderNo);
            return new PurchaseOrderResponse(orderNo, "PAID", amount);
        }

        String status = (String) existing[0];
        if ("PAID".equals(status)) {
            throw new IllegalStateException("ORDER_ALREADY_PAID");
        }

        int amountFen = (int) existing[1];
        repository.markPaid(userId, orderNo);
        return new PurchaseOrderResponse(orderNo, "PAID", amountFen);
    }
}
