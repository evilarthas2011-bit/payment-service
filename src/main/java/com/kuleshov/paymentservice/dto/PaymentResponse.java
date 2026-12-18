package com.kuleshov.paymentservice.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.kuleshov.paymentservice.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentResponse(

        String id,

        @JsonProperty("order_id")
        Long orderId,

        @JsonProperty("user_id")
        Long userId,

        PaymentStatus status,

        Instant timestamp,

        @JsonProperty("payment_amount")
        BigDecimal paymentAmount
) {
}
