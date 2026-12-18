package com.kuleshov.paymentservice.repository;

import com.kuleshov.paymentservice.entity.Payment;
import com.kuleshov.paymentservice.entity.PaymentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class PaymentRepositoryCustomImpl implements PaymentRepositoryCustom {

    private final MongoTemplate mongoTemplate;

    public PaymentRepositoryCustomImpl(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public Page<Payment> findByFilters(Long userId, Long orderId, PaymentStatus status, Pageable pageable) {
        Pageable effectivePageable = pageable == null ? PageRequest.of(0, 20) : pageable;

        Query query = new Query();
        if (userId != null) {
            query.addCriteria(Criteria.where("user_id").is(userId));
        }
        if (orderId != null) {
            query.addCriteria(Criteria.where("order_id").is(orderId));
        }
        if (status != null) {
            query.addCriteria(Criteria.where("status").is(status));
        }

        long total = mongoTemplate.count(query, Payment.class);

        query.with(effectivePageable);
        if (effectivePageable.getSort().isUnsorted()) {
            query.with(Sort.by(Sort.Direction.DESC, "timestamp"));
        }

        List<Payment> content = mongoTemplate.find(query, Payment.class);
        return new PageImpl<>(content, effectivePageable, total);
    }
}
