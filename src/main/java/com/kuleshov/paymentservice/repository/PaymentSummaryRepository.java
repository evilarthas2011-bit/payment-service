package com.kuleshov.paymentservice.repository;

import com.kuleshov.paymentservice.entity.PaymentStatus;
import org.bson.Document;
import org.bson.types.Decimal128;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.aggregation.AggregationResults;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Repository
public class PaymentSummaryRepository {

    private static final String COLLECTION = "payments";

    private final MongoTemplate mongoTemplate;

    public PaymentSummaryRepository(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    public BigDecimal sumSuccessfulPayments(Long userId, Instant from, Instant to) {
        Criteria criteria = Criteria.where("status").is(PaymentStatus.SUCCESS);
        if (userId != null) {
            criteria.and("user_id").is(userId);
        }
        if (from != null) {
            criteria.and("timestamp").gte(from);
        }
        if (to != null) {
            criteria.and("timestamp").lt(to);
        }

        Aggregation aggregation = Aggregation.newAggregation(
                Aggregation.match(criteria),
                Aggregation.group().sum("$payment_amount").as("total")
        );

        AggregationResults<Document> results =
                mongoTemplate.aggregate(aggregation, COLLECTION, Document.class);
        List<Document> documents = results.getMappedResults();
        if (documents.isEmpty()) {
            return BigDecimal.ZERO;
        }

        Object total = documents.get(0).get("total");
        if (total instanceof Decimal128 decimal128) {
            return decimal128.bigDecimalValue();
        }
        return total == null ? BigDecimal.ZERO : new BigDecimal(total.toString());
    }
}
