package com.kuleshov.paymentservice.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record PaymentRequest(

        @NotNull(message = "order_id is required")
        @Positive(message = "order_id must be positive")
        @JsonProperty("order_id")
        @JsonAlias("orderId")
        Long orderId,

        @NotNull(message = "payment_amount is required")
        @DecimalMin(value = "0.01", message = "payment_amount must be greater than zero")
        @JsonProperty("payment_amount")
        @JsonAlias("paymentAmount")
        BigDecimal paymentAmount
) {
}
