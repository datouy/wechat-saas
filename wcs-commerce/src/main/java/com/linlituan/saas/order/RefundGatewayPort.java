package com.linlituan.saas.order;

public interface RefundGatewayPort {
    Result refund(Long tenantId, Order order, String refundNo, long amountCent, String reason);

    record Result(String status) {
        public boolean successful() {
            return "SUCCESS".equalsIgnoreCase(status);
        }

        public static Result success() {
            return new Result("SUCCESS");
        }

        public static Result processing() {
            return new Result("PROCESSING");
        }
    }
}
