package com.seibox.minibox.iap;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IapService {

    private static final int DEMO_ORDER_AMOUNT_FEN = 600;
    private static final Long DEMO_GAME_ID = 1L;
    private static final String DEMO_SKU_CODE = "unknown";
    private static final String DEMO_SKU_NAME = "未知商品";

    private final PurchaseOrderRepository repository;
    private final WalletLedgerRepository walletLedgerRepository;

    public IapService(PurchaseOrderRepository repository, WalletLedgerRepository walletLedgerRepository) {
        this.repository = repository;
        this.walletLedgerRepository = walletLedgerRepository;
    }

    public PurchaseOrderResponse createOrder(Long userId, CreateOrderRequest request) {
        String orderNo = "IAP-" + UUID.randomUUID();
        int amount = DEMO_ORDER_AMOUNT_FEN;
        repository.createOrder(
            orderNo,
            userId,
            request.gameId(),
            request.skuId() != null ? request.skuId() : DEMO_SKU_CODE,
            request.skuId() != null ? request.skuId() : DEMO_SKU_NAME,
            amount,
            "CREATED"
        );
        return new PurchaseOrderResponse(orderNo, "CREATED", amount);
    }

    @Transactional
    public PurchaseOrderResponse pay(Long userId, String orderNo) {
        ensureDemoOrderExists(userId, orderNo);

        PurchaseOrderRepository.PurchaseOrder order = repository.findByOrderNoForUpdate(userId, orderNo);
        if (order == null) {
            throw new IllegalStateException("ORDER_NOT_FOUND");
        }
        if ("PAID".equals(order.status())) {
            throw new IllegalStateException("ORDER_ALREADY_PAID");
        }

        Integer walletBalanceFen = walletLedgerRepository.lockWalletBalance(userId);
        if (walletBalanceFen == null) {
            throw new IllegalStateException("USER_NOT_FOUND");
        }
        if (walletBalanceFen < order.amountFen()) {
            throw new IllegalStateException("INSUFFICIENT_WALLET_BALANCE");
        }

        int balanceAfterFen = walletBalanceFen - order.amountFen();
        walletLedgerRepository.updateWalletBalance(userId, balanceAfterFen);
        repository.markPaid(userId, orderNo);
        walletLedgerRepository.createLedgerEntry(
            userId,
            orderNo,
            "IAP_PAY",
            -order.amountFen(),
            balanceAfterFen,
            "支付订单 " + order.skuName()
        );
        return new PurchaseOrderResponse(orderNo, "PAID", order.amountFen());
    }

    private void ensureDemoOrderExists(Long userId, String orderNo) {
        PurchaseOrderRepository.PurchaseOrder existing = repository.findByOrderNo(userId, orderNo);
        if (existing != null) {
            return;
        }

        // 保留现有演示行为，方便测试游戏直接用 pay 拉起默认订单。
        repository.createOrderIfAbsent(
            orderNo,
            userId,
            DEMO_GAME_ID,
            DEMO_SKU_CODE,
            DEMO_SKU_NAME,
            DEMO_ORDER_AMOUNT_FEN,
            "CREATED"
        );
    }
}
