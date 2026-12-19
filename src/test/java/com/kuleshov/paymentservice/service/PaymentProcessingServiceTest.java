package com.kuleshov.paymentservice.service;

import com.kuleshov.paymentservice.entity.Payment;
import com.kuleshov.paymentservice.entity.PaymentStatus;
import com.kuleshov.paymentservice.event.PaymentCreatedEvent;
import com.kuleshov.paymentservice.event.PaymentEventPublisher;
import com.kuleshov.paymentservice.exception.ExternalServiceException;
import com.kuleshov.paymentservice.external.RandomNumberClient;
import com.kuleshov.paymentservice.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("PaymentProcessingService unit tests")
class PaymentProcessingServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private RandomNumberClient randomNumberClient;

    @Mock
    private PaymentEventPublisher eventPublisher;

    @InjectMocks
    private PaymentProcessingService processingService;

    private Payment payment;

    @BeforeEach
    void setUp() {
        payment = new Payment();
        payment.setId("payment-1");
        payment.setOrderId(105L);
        payment.setUserId(7L);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setTimestamp(Instant.parse("2026-01-15T10:00:00Z"));
        payment.setPaymentAmount(new BigDecimal("150.50"));
    }

    @Test
    @DisplayName("even random number -> SUCCESS and CREATE_PAYMENT event")
    void evenNumber_shouldResolveSuccess() {
        when(paymentRepository.findById("payment-1")).thenReturn(Optional.of(payment));
        when(randomNumberClient.generate()).thenReturn(42);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        processingService.process("payment-1");

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.SUCCESS);
        ArgumentCaptor<PaymentCreatedEvent> captor = ArgumentCaptor.forClass(PaymentCreatedEvent.class);
        verify(eventPublisher).publish(captor.capture());
        PaymentCreatedEvent event = captor.getValue();
        assertThat(event.eventType()).isEqualTo("CREATE_PAYMENT");
        assertThat(event.paymentId()).isEqualTo("payment-1");
        assertThat(event.orderId()).isEqualTo(105L);
        assertThat(event.userId()).isEqualTo(7L);
        assertThat(event.status()).isEqualTo(PaymentStatus.SUCCESS);
        assertThat(event.paymentAmount()).isEqualByComparingTo("150.50");
    }

    @Test
    @DisplayName("odd random number -> FAILED and CREATE_PAYMENT event")
    void oddNumber_shouldResolveFailed() {
        when(paymentRepository.findById("payment-1")).thenReturn(Optional.of(payment));
        when(randomNumberClient.generate()).thenReturn(7);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        processingService.process("payment-1");

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        ArgumentCaptor<PaymentCreatedEvent> captor = ArgumentCaptor.forClass(PaymentCreatedEvent.class);
        verify(eventPublisher).publish(captor.capture());
        assertThat(captor.getValue().status()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    @DisplayName("external API failure -> FAILED, event still published")
    void externalApiFailure_shouldResolveFailedAndPublish() {
        when(paymentRepository.findById("payment-1")).thenReturn(Optional.of(payment));
        when(randomNumberClient.generate()).thenThrow(new ExternalServiceException("API down"));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(invocation -> invocation.getArgument(0));

        processingService.process("payment-1");

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.FAILED);
        ArgumentCaptor<PaymentCreatedEvent> captor = ArgumentCaptor.forClass(PaymentCreatedEvent.class);
        verify(eventPublisher).publish(captor.capture());
        assertThat(captor.getValue().status()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    @DisplayName("missing payment -> no external call, no event")
    void missingPayment_shouldDoNothing() {
        when(paymentRepository.findById("missing")).thenReturn(Optional.empty());

        processingService.process("missing");

        verify(paymentRepository, never()).save(any());
        verifyNoInteractions(randomNumberClient, eventPublisher);
    }
}
