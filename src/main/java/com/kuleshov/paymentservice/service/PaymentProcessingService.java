package com.kuleshov.paymentservice.service;

import com.kuleshov.paymentservice.entity.Payment;
import com.kuleshov.paymentservice.entity.PaymentStatus;
import com.kuleshov.paymentservice.event.PaymentCreatedEvent;
import com.kuleshov.paymentservice.event.PaymentEventPublisher;
import com.kuleshov.paymentservice.external.RandomNumberClient;
import com.kuleshov.paymentservice.repository.PaymentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class PaymentProcessingService {

    private static final Logger log = LoggerFactory.getLogger(PaymentProcessingService.class);

    private final PaymentRepository paymentRepository;
    private final RandomNumberClient randomNumberClient;
    private final PaymentEventPublisher eventPublisher;

    public PaymentProcessingService(PaymentRepository paymentRepository,
                                    RandomNumberClient randomNumberClient,
                                    PaymentEventPublisher eventPublisher) {
        this.paymentRepository = paymentRepository;
        this.randomNumberClient = randomNumberClient;
        this.eventPublisher = eventPublisher;
    }

    @Async("paymentTaskExecutor")
    public void process(String paymentId) {
        Payment payment = paymentRepository.findById(paymentId).orElse(null);
        if (payment == null) {
            log.warn("Payment id={} was not found for processing", paymentId);
            return;
        }

        PaymentStatus status;
        try {
            int randomNumber = randomNumberClient.generate();
            status = randomNumber % 2 == 0 ? PaymentStatus.SUCCESS : PaymentStatus.FAILED;
            log.info("Payment id={} randomNumber={} resolvedStatus={}", paymentId, randomNumber, status);
        } catch (Exception ex) {
            status = PaymentStatus.FAILED;
            log.error("Payment id={} failed: external random number API error: {}", paymentId, ex.getMessage());
        }

        payment.setStatus(status);
        Payment saved = paymentRepository.save(payment);
        eventPublisher.publish(PaymentCreatedEvent.from(saved));
    }
}
