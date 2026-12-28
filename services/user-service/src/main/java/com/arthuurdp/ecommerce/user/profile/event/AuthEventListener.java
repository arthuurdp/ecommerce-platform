package com.arthuurdp.ecommerce.user.profile.event;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.arthuurdp.ecommerce.user.event.EventEnvelope;

import tools.jackson.databind.json.JsonMapper;

@Component
public class AuthEventListener {
    private final JsonMapper jsonMapper;
    private final UserRegisteredHandler userRegisteredEventHandler;

    public AuthEventListener(JsonMapper jsonMapper, UserRegisteredHandler userRegisteredEventHandler) {
        this.jsonMapper = jsonMapper;
        this.userRegisteredEventHandler = userRegisteredEventHandler;
    }

    @KafkaListener(topics = "auth.events")
    public void onMessage(String message) {
        EventEnvelope envelope = jsonMapper.readValue(message, EventEnvelope.class);
        if (!envelope.type().equals("UserRegistered")) return;
        userRegisteredEventHandler.handle(envelope.eventId(), jsonMapper.treeToValue(envelope.payload(), UserRegistered.class));
    }

}
