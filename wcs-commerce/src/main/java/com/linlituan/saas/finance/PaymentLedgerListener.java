package com.linlituan.saas.finance;

import com.linlituan.saas.order.Order;
import com.linlituan.saas.order.OrderLifecycleListener;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
public class PaymentLedgerListener implements OrderLifecycleListener {
    private final GatewayTransactionRepository transactions;

    public PaymentLedgerListener(GatewayTransactionRepository transactions) {
        this.transactions = transactions;
    }

    @Override
    public void onPaid(Order order) {
        recordPayment(order);
    }

    @Override
    public void onLatePaid(Order order) {
        recordPayment(order);
    }

    private void recordPayment(Order order) {
        String no = "PAY-" + order.getOrderNo();
        if (transactions.findByTenantIdAndTransactionNo(order.getTenantId(), no).isPresent()) return;
        record(order, no, "IN", order.getPayAmountCent(), "SUCCESS");
    }

    @Override
    public void onRefunded(Order order, long refundAmountCent, boolean fullRefund) {
        record(order, "REF-" + order.getOrderNo() + "-" + UUID.randomUUID().toString().substring(0, 8),
                "OUT", refundAmountCent, "SUCCESS");
    }

    private void record(Order order, String transactionNo, String direction, long amount, String status) {
        GatewayTransaction transaction = new GatewayTransaction();
        transaction.setTenantId(order.getTenantId());
        transaction.setOrderId(order.getId());
        transaction.setOrderNo(order.getOrderNo());
        transaction.setTransactionNo(transactionNo);
        transaction.setChannel(order.getPaymentMode());
        transaction.setDirection(direction);
        transaction.setAmountCent(amount);
        transaction.setStatus(status);
        transaction.setOccurredAt(Instant.now());
        transactions.save(transaction);
    }
}
