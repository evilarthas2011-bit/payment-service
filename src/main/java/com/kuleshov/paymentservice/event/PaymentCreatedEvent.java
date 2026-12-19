package com.kuleshov.paymentservice.event;

import com.kuleshov.paymentservice.entity.Payment;
import com.kuleshov.paymentservice.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentCreatedEvent(
        String eventType,
        String paymentId,
        Long orderId,
        Long userId,
        PaymentStatus status,
        BigDecimal paymentAmount,
        Instant timestamp
) {

    public static final String CREATE_PAYMENT = "CREATE_PAYMENT";

    public static PaymentCreatedEvent from(Payment payment) {
        return new PaymentCreatedEvent(
                CREATE_PAYMENT,
                payment.getId(),
                payment.getOrderId(),
                payment.getUserId(),
                payment.getStatus(),
                payment.getPaymentAmount(),
                payment.getTimestamp()
        );
    }
}
