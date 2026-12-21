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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;

@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final PaymentSummaryRepository paymentSummaryRepository;
    private final PaymentMapper paymentMapper;
    private final PaymentProcessingService paymentProcessingService;

    public PaymentService(PaymentRepository paymentRepository,
                          PaymentSummaryRepository paymentSummaryRepository,
                          PaymentMapper paymentMapper,
                          PaymentProcessingService paymentProcessingService) {
        this.paymentRepository = paymentRepository;
        this.paymentSummaryRepository = paymentSummaryRepository;
        this.paymentMapper = paymentMapper;
        this.paymentProcessingService = paymentProcessingService;
    }

    public PaymentResponse createPayment(PaymentRequest request, Long userId) {
        Payment payment = paymentMapper.toEntity(request);
        payment.setUserId(userId);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setTimestamp(Instant.now());

        Payment saved = paymentRepository.save(payment);
        log.info("Created payment id={} orderId={} userId={} amount={}",
                saved.getId(), saved.getOrderId(), saved.getUserId(), saved.getPaymentAmount());

        paymentProcessingService.process(saved.getId());
        return paymentMapper.toResponse(saved);
    }

    public PaymentResponse getPayment(String id, Long requesterId, boolean admin) {
        Payment payment = findById(id);
        if (!admin && !payment.getUserId().equals(requesterId)) {
            throw new AccessDeniedException("Access to another user's payment is denied");
        }
        return paymentMapper.toResponse(payment);
    }

    public Page<PaymentResponse> getPayments(Long orderId,
                                             PaymentStatus status,
                                             Long userIdFilter,
                                             Long requesterId,
                                             boolean admin,
                                             Pageable pageable) {
        Long effectiveUserId = admin ? userIdFilter : requesterId;
        return paymentRepository
                .findByFilters(effectiveUserId, orderId, status, pageable)
                .map(paymentMapper::toResponse);
    }

    public PaymentSummaryResponse getUserSummary(Long userId,
                                                 Long requesterId,
                                                 boolean admin,
                                                 Instant from,
                                                 Instant to) {
        if (!admin && !userId.equals(requesterId)) {
            throw new AccessDeniedException("Access to another user's summary is denied");
        }
        BigDecimal total = paymentSummaryRepository.sumSuccessfulPayments(userId, from, to);
        return new PaymentSummaryResponse(userId, total, from, to);
    }

    public PaymentSummaryResponse getAllUsersSummary(Instant from, Instant to) {
        BigDecimal total = paymentSummaryRepository.sumSuccessfulPayments(null, from, to);
        return new PaymentSummaryResponse(null, total, from, to);
    }

    private Payment findById(String id) {
        return paymentRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Payment not found with id: " + id));
    }
}
