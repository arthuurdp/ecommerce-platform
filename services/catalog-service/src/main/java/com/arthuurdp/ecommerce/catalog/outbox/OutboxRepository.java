package com.arthuurdp.ecommerce.catalog.outbox;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class OutboxRepository {
    private static final long LOCK_KEY = 7_201_001L;
    private final JdbcClient jdbcClient;

    public OutboxRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public void append(OutboxMessage outboxMessage) {
        jdbcClient.sql("insert into outbox (id, topic, message_key, payload) values (:id, :topic, :messageKey, :payload)")
        .paramSource(outboxMessage).update();
    }

    public boolean tryLock() {
        return jdbcClient.sql("select pg_try_advisory_xact_lock(:key)")
        .param("key", LOCK_KEY).query(Boolean.class).single();
    }

    public List<OutboxMessage> findPending(int limit) {
        return jdbcClient.sql("select id, topic, message_key, payload from outbox where sent_at is null order by seq limit :limit")
        .param("limit", limit).query(OutboxMessage.class).list();
    }

    public void markSent(UUID id) {
        jdbcClient.sql("update outbox set sent_at = now() where id = :id").param("id", id).update();
    }
}
