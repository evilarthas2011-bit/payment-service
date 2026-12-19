package com.kuleshov.paymentservice.mapper;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.kuleshov.paymentservice.dto.PaymentRequest;
import com.kuleshov.paymentservice.dto.PaymentResponse;
import com.kuleshov.paymentservice.entity.Payment;
import com.kuleshov.paymentservice.entity.PaymentStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("PaymentMapper and JSON contract tests")
class PaymentMapperTest {

    private final PaymentMapper mapper = Mappers.getMapper(PaymentMapper.class);
    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    @DisplayName("toEntity maps request fields only")
    void toEntity_shouldMapRequestFields() {
        PaymentRequest request = new PaymentRequest(105L, new BigDecimal("150.50"));

        Payment payment = mapper.toEntity(request);

        assertThat(payment.getOrderId()).isEqualTo(105L);
        assertThat(payment.getPaymentAmount()).isEqualByComparingTo("150.50");
        assertThat(payment.getId()).isNull();
        assertThat(payment.getUserId()).isNull();
        assertThat(payment.getStatus()).isNull();
        assertThat(payment.getTimestamp()).isNull();
    }

    @Test
    @DisplayName("toResponse maps all fields")
    void toResponse_shouldMapAllFields() {
        Payment payment = new Payment();
        payment.setId("payment-1");
        payment.setOrderId(105L);
        payment.setUserId(7L);
        payment.setStatus(PaymentStatus.SUCCESS);
        payment.setTimestamp(Instant.parse("2026-01-15T10:00:00Z"));
        payment.setPaymentAmount(new BigDecimal("150.50"));

        PaymentResponse response = mapper.toResponse(payment);

        assertThat(response.id()).isEqualTo("payment-1");
        assertThat(response.orderId()).isEqualTo(105L);
        assertThat(response.userId()).isEqualTo(7L);
        assertThat(response.status()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(response.timestamp()).isEqualTo(Instant.parse("2026-01-15T10:00:00Z"));
        assertThat(response.paymentAmount()).isEqualByComparingTo("150.50");
    }

    @Test
    @DisplayName("request accepts snake_case and camelCase payload fields")
    void requestJson_shouldAcceptSnakeAndCamelCase() throws Exception {
        PaymentRequest snake = objectMapper.readValue(
                "{\"order_id\":105,\"payment_amount\":150.50}", PaymentRequest.class);
        PaymentRequest camel = objectMapper.readValue(
                "{\"orderId\":105,\"paymentAmount\":150.50}", PaymentRequest.class);

        assertThat(snake.orderId()).isEqualTo(105L);
        assertThat(snake.paymentAmount()).isEqualByComparingTo("150.50");
        assertThat(camel.orderId()).isEqualTo(105L);
        assertThat(camel.paymentAmount()).isEqualByComparingTo("150.50");
    }

    @Test
    @DisplayName("response serializes document field names in snake_case")
    void responseJson_shouldUseSnakeCase() throws Exception {
        PaymentResponse response = new PaymentResponse(
                "payment-1",
                105L,
                7L,
                PaymentStatus.PENDING,
                Instant.parse("2026-01-15T10:00:00Z"),
                new BigDecimal("150.50")
        );

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsString(response));

        assertThat(json.get("order_id").asLong()).isEqualTo(105L);
        assertThat(json.get("user_id").asLong()).isEqualTo(7L);
        assertThat(json.get("payment_amount").decimalValue()).isEqualByComparingTo("150.50");
        assertThat(json.get("status").asText()).isEqualTo("PENDING");
        assertThat(json.get("timestamp").asText()).isEqualTo("2026-01-15T10:00:00Z");
        assertThat(json.has("orderId")).isFalse();
    }
}
