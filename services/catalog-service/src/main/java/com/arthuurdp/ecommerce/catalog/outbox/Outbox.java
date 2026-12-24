package com.arthuurdp.ecommerce.catalog.outbox;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.json.JsonMapper;

@Component
public class Outbox {
    private final OutboxRepository outboxRepository;
    private final JsonMapper jsonMapper;

    public Outbox(OutboxRepository outboxRepository, JsonMapper jsonMapper) {
        this.outboxRepository = outboxRepository;
        this.jsonMapper = jsonMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(String topic, String messageKey, String type, Object payload) {
        UUID eventId = UUID.randomUUID();
        EventEnvelope<Object> eventEnvelope = new EventEnvelope<>(eventId, type, Instant.now(), payload);
        outboxRepository.append(new OutboxMessage(eventId, topic, messageKey, jsonMapper.writeValueAsString(eventEnvelope)));
    }
}
