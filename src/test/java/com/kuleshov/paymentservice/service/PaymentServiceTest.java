package com.kuleshov.paymentservice.service;

import com.kuleshov.paymentservice.dto.PaymentRequest;
import com.kuleshov.paymentservice.dto.PaymentResponse;
import com.kuleshov.paymentservice.dto.PaymentSummaryResponse;
import com.kuleshov.paymentservice.entity.Payment;
import com.kuleshov.paymentservice.entity.PaymentStatus;
import com.kuleshov.paymentservice.exception.NotFoundException;
import com.kuleshov.paymentservice.mapper.PaymentMapper;
import com.kuleshov.paymentservice.repository.PaymentRepository;
import com.kuleshov.paymentservice.repository.PaymentSummaryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("PaymentService unit tests")
class PaymentServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private PaymentSummaryRepository paymentSummaryRepository;

    @Mock
    private PaymentMapper paymentMapper;

    @Mock
    private PaymentProcessingService paymentProcessingService;

    @InjectMocks
    private PaymentService paymentService;

    private Payment payment;
    private PaymentResponse response;

    @BeforeEach
    void setUp() {
        payment = new Payment();
        payment.setId("payment-1");
        payment.setOrderId(105L);
        payment.setUserId(7L);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setTimestamp(Instant.parse("2026-01-15T10:00:00Z"));
        payment.setPaymentAmount(new BigDecimal("150.50"));

        response = new PaymentResponse(
                "payment-1",
                105L,
                7L,
                PaymentStatus.PENDING,
                payment.getTimestamp(),
                new BigDecimal("150.50")
        );
    }

    @Test
    @DisplayName("createPayment: sets PENDING status, user id from token and triggers async processing")
    void createPayment_shouldPersistPendingAndTriggerProcessing() {
        PaymentRequest request = new PaymentRequest(105L, new BigDecimal("150.50"));
        when(paymentMapper.toEntity(request)).thenReturn(payment);
        when(paymentRepository.save(any(Payment.class))).thenReturn(payment);
        when(paymentMapper.toResponse(payment)).thenReturn(response);

        PaymentResponse result = paymentService.createPayment(request, 7L);

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository).save(captor.capture());
        Payment saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(7L);
        assertThat(saved.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(saved.getTimestamp()).isNotNull();
        assertThat(saved.getOrderId()).isEqualTo(105L);
        assertThat(saved.getPaymentAmount()).isEqualByComparingTo("150.50");

        verify(paymentProcessingService).process("payment-1");
        assertThat(result).isEqualTo(response);
    }

    @Test
    @DisplayName("getPayment: owner can read own payment")
    void getPayment_ownerCanRead() {
        when(paymentRepository.findById("payment-1")).thenReturn(Optional.of(payment));
        when(paymentMapper.toResponse(payment)).thenReturn(response);

        PaymentResponse result = paymentService.getPayment("payment-1", 7L, false);

        assertThat(result).isEqualTo(response);
    }

    @Test
    @DisplayName("getPayment: admin can read any payment")
    void getPayment_adminCanReadAny() {
        when(paymentRepository.findById("payment-1")).thenReturn(Optional.of(payment));
        when(paymentMapper.toResponse(payment)).thenReturn(response);

        PaymentResponse result = paymentService.getPayment("payment-1", 999L, true);

        assertThat(result).isEqualTo(response);
    }

    @Test
    @DisplayName("getPayment: another user gets 403")
    void getPayment_otherUserDenied() {
        when(paymentRepository.findById("payment-1")).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> paymentService.getPayment("payment-1", 8L, false))
                .isInstanceOf(AccessDeniedException.class);
        verify(paymentMapper, never()).toResponse(any());
    }

    @Test
    @DisplayName("getPayment: unknown id gets 404")
    void getPayment_notFound() {
        when(paymentRepository.findById("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.getPayment("missing", 7L, false))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    @DisplayName("getPayments: USER userId filter is overridden with JWT user id")
    void getPayments_userFilterIsOverridden() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<Payment> page = new PageImpl<>(List.of(payment), pageable, 1);
        when(paymentRepository.findByFilters(7L, 105L, PaymentStatus.SUCCESS, pageable)).thenReturn(page);
        when(paymentMapper.toResponse(payment)).thenReturn(response);

        Page<PaymentResponse> result =
                paymentService.getPayments(105L, PaymentStatus.SUCCESS, 999L, 7L, false, pageable);

        assertThat(result.getContent()).containsExactly(response);
        verify(paymentRepository).findByFilters(eq(7L), eq(105L), eq(PaymentStatus.SUCCESS), eq(pageable));
    }

    @Test
    @DisplayName("getPayments: ADMIN can filter by any userId")
    void getPayments_adminFilterIsPassedThrough() {
        Pageable pageable = PageRequest.of(0, 20);
        Page<Payment> page = new PageImpl<>(List.of(payment), pageable, 1);
        when(paymentRepository.findByFilters(999L, null, null, pageable)).thenReturn(page);
        when(paymentMapper.toResponse(payment)).thenReturn(response);

        Page<PaymentResponse> result =
                paymentService.getPayments(null, null, 999L, 1L, true, pageable);

        assertThat(result.getContent()).containsExactly(response);
        verify(paymentRepository).findByFilters(999L, null, null, pageable);
    }

    @Test
    @DisplayName("getUserSummary: owner gets aggregated total")
    void getUserSummary_owner() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-02-01T00:00:00Z");
        when(paymentSummaryRepository.sumSuccessfulPayments(7L, from, to))
                .thenReturn(new BigDecimal("300.00"));

        PaymentSummaryResponse result = paymentService.getUserSummary(7L, 7L, false, from, to);

        assertThat(result.userId()).isEqualTo(7L);
        assertThat(result.totalAmount()).isEqualByComparingTo("300.00");
        assertThat(result.from()).isEqualTo(from);
        assertThat(result.to()).isEqualTo(to);
    }

    @Test
    @DisplayName("getUserSummary: other user denied")
    void getUserSummary_otherUserDenied() {
        assertThatThrownBy(() -> paymentService.getUserSummary(7L, 8L, false, null, null))
                .isInstanceOf(AccessDeniedException.class);
        verify(paymentSummaryRepository, never()).sumSuccessfulPayments(any(), any(), any());
    }

    @Test
    @DisplayName("getUserSummary: admin can read any user summary")
    void getUserSummary_admin() {
        when(paymentSummaryRepository.sumSuccessfulPayments(7L, null, null)).thenReturn(BigDecimal.ZERO);

        PaymentSummaryResponse result = paymentService.getUserSummary(7L, 1L, true, null, null);

        assertThat(result.totalAmount()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("getAllUsersSummary: aggregates across all users")
    void getAllUsersSummary() {
        Instant from = Instant.parse("2026-01-01T00:00:00Z");
        Instant to = Instant.parse("2026-02-01T00:00:00Z");
        when(paymentSummaryRepository.sumSuccessfulPayments(null, from, to))
                .thenReturn(new BigDecimal("1000.00"));

        PaymentSummaryResponse result = paymentService.getAllUsersSummary(from, to);

        assertThat(result.userId()).isNull();
        assertThat(result.totalAmount()).isEqualByComparingTo("1000.00");
    }
}
