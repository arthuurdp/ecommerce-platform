package com.arthuurdp.ecommerce.catalog.outbox;

import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OutboxPublisher {
    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxPublisher(OutboxRepository outboxRepository, KafkaTemplate<String, String> kafkaTemplate) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedDelayString = "${outbox.poll-interval:1s}")
    @Transactional
    public int publishPending() {
        int counter = 0;
        if (!outboxRepository.tryLock()) return 0;
        for (OutboxMessage outboxMessage : outboxRepository.findPending(100)) {
            try {
                kafkaTemplate.send(outboxMessage.topic(), outboxMessage.messageKey(), outboxMessage.payload())
                .get(10, TimeUnit.SECONDS);
            } catch (Exception e) {
                log.warn("Could not send outbox message {}, will retry: {}", outboxMessage.id(), e.toString());
                break;
            }
            outboxRepository.markSent(outboxMessage.id());
            counter++;
        }
        return counter;
    }
}
