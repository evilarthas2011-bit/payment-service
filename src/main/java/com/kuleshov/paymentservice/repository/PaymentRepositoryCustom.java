package com.kuleshov.paymentservice.repository;

import com.kuleshov.paymentservice.entity.Payment;
import com.kuleshov.paymentservice.entity.PaymentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface PaymentRepositoryCustom {

    Page<Payment> findByFilters(Long userId, Long orderId, PaymentStatus status, Pageable pageable);
}
