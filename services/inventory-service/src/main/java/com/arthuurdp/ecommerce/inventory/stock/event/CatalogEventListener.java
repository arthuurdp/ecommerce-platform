package com.arthuurdp.ecommerce.inventory.stock.event;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.arthuurdp.ecommerce.inventory.event.EventEnvelope;

import tools.jackson.databind.json.JsonMapper;

@Component
public class CatalogEventListener {
    private final JsonMapper jsonMapper;
    private final ProductCreatedHandler productCreatedHandler;

    public CatalogEventListener(JsonMapper jsonMapper, ProductCreatedHandler productCreatedHandler) {
        this.jsonMapper = jsonMapper;
        this.productCreatedHandler = productCreatedHandler;
    }

    @KafkaListener(topics = "catalog.events")
    public void onMessage(String message) {
        EventEnvelope envelope = jsonMapper.readValue(message, EventEnvelope.class);
        if (!envelope.type().equals("ProductCreated")) return;
        productCreatedHandler.handle(envelope.eventId(), jsonMapper.treeToValue(envelope.payload(), ProductCreated.class));
    }
} 
