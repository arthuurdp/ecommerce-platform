package com.arthuurdp.ecommerce.catalog.outbox;

import java.util.UUID;

public record OutboxMessage(UUID id, String topic, String messageKey, String payload) {
}
