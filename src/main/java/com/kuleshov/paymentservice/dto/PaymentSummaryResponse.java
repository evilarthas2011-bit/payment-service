package com.kuleshov.paymentservice.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentSummaryResponse(

        @JsonProperty("user_id")
        Long userId,

        @JsonProperty("total_amount")
        BigDecimal totalAmount,

        Instant from,

        Instant to
) {
}
