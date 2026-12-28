package com.arthuurdp.ecommerce.user.event;

import java.time.Instant;
import java.util.UUID;

import tools.jackson.databind.JsonNode;

public record EventEnvelope(UUID eventId, String type, Instant occurredAt, JsonNode payload) {
}
