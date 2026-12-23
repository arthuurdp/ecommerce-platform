package com.arthuurdp.ecommerce.auth.outbox;

import com.arthuurdp.ecommerce.auth.account.RegistrationService;
import com.arthuurdp.ecommerce.auth.account.Role;
import com.arthuurdp.ecommerce.auth.support.AbstractIntegrationTest;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OutboxTest extends AbstractIntegrationTest {
    private static final String TOPIC = "auth.events";

    @Autowired
    Outbox outbox;

    @Autowired
    OutboxRepository outboxRepository;

    @Autowired
    OutboxPublisher outboxPublisher;

    @Autowired
    ConsumerFactory<String, String> consumerFactory;

    @Autowired
    RegistrationService registrationService;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void rolledBackTransactionStoresNothing() {
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(transaction -> {
            registrationService.register("alice@example.com", "correct-horse-1", Role.CUSTOMER);
            assertThat(countRows("outbox")).isEqualTo(1);
            throw new IllegalStateException("failure after the event was stored");
        })).isInstanceOf(IllegalStateException.class).hasMessage("failure after the event was stored");

        assertThat(countRows("accounts")).isZero();
        assertThat(countRows("outbox")).isZero();
    }

    @Test
    void requiresTransaction() {
        assertThatThrownBy(() -> outbox.publish("auth.events", "key", "Test", Map.of())).isInstanceOf(IllegalTransactionStateException.class);

        assertThat(countRows("outbox")).isZero();
    }

    @Test
    void publishesPendingMessagesInOrder() {
        String key = UUID.randomUUID().toString();
        append(key, "first");
        append(key, "second");
        append(key, "third");

        assertThat(outboxPublisher.publishPending()).isEqualTo(3);

        assertThat(readFromKafka(key, 3)).containsExactly("first", "second", "third");
        assertThat(outboxRepository.findPending(10)).isEmpty();
        assertThat(outboxPublisher.publishPending()).isZero();
    }

    @Test
    void keepsMessagesWhenKafkaFails() {
        String key = UUID.randomUUID().toString();
        append(key, "first");
        append(key, "second");
        append(key, "third");
        KafkaTemplate<String, String> failingTemplate = mock();
        when(failingTemplate.send(TOPIC, key, "first")).thenReturn(CompletableFuture.completedFuture(null));
        when(failingTemplate.send(TOPIC, key, "second")).thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Kafka is down")));
        OutboxPublisher failingPublisher = new OutboxPublisher(outboxRepository, failingTemplate);

        Integer sent = transactionTemplate.execute(transaction -> failingPublisher.publishPending());

        assertThat(sent).isEqualTo(1);
        assertThat(outboxRepository.findPending(10)).extracting(OutboxMessage::payload).containsExactly("second", "third");
        verify(failingTemplate, never()).send(anyString(), anyString(), eq("third"));
    }

    private void append(String key, String payload) {
        outboxRepository.append(new OutboxMessage(UUID.randomUUID(), TOPIC, key, payload));
    }

    private List<String> readFromKafka(String key, int expected) {
        Properties fromBeginning = new Properties();
        fromBeginning.setProperty(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        List<String> payloads = new ArrayList<>();
        try (Consumer<String, String> consumer = consumerFactory.createConsumer("outbox-test-" + key, null, null, fromBeginning)) {
            consumer.subscribe(List.of(TOPIC));
            Instant deadline = Instant.now().plusSeconds(20);
            while (payloads.size() < expected && Instant.now().isBefore(deadline)) {
                for (ConsumerRecord<String, String> message : consumer.poll(Duration.ofMillis(500))) {
                    if (key.equals(message.key())) {
                        payloads.add(message.value());
                    }
                }
            }
        }
        return payloads;
    }

    private int countRows(String table) {
        return jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
    }
}
