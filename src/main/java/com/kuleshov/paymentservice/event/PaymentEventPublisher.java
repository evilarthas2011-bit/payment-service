package com.kuleshov.paymentservice.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class PaymentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventPublisher.class);

    private final KafkaTemplate<String, PaymentCreatedEvent> kafkaTemplate;
    private final String topic;

    public PaymentEventPublisher(KafkaTemplate<String, PaymentCreatedEvent> kafkaTemplate,
                                 @Value("${app.kafka.payment-topic:payment-events}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    public void publish(PaymentCreatedEvent event) {
        kafkaTemplate.send(topic, String.valueOf(event.orderId()), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish {} for payment id={} orderId={}: {}",
                                event.eventType(), event.paymentId(), event.orderId(), ex.getMessage());
                    } else {
                        log.info("Published {} for payment id={} orderId={} status={}",
                                event.eventType(), event.paymentId(), event.orderId(), event.status());
                    }
                });
    }
}
