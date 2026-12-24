package com.arthuurdp.ecommerce.inventory.event;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class ProcessedEventRepository {
    private final JdbcClient jdbcClient;

    public ProcessedEventRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public boolean markProcessed(UUID eventId) {
        int rows = jdbcClient.sql("insert into processed_events (event_id) values (:eventId) on conflict do nothing")
        .param("eventId", eventId).update();
        return rows > 0;
    }
}
