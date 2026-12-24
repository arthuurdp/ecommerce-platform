package com.arthuurdp.ecommerce.inventory.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.arthuurdp.ecommerce.inventory.stock.event.ProductCreated;
import com.arthuurdp.ecommerce.inventory.stock.event.ProductCreatedHandler;
import com.arthuurdp.ecommerce.inventory.support.AbstractIntegrationTest;

class CatalogEventListenerTest extends AbstractIntegrationTest {
    private static final String TOPIC = "catalog.events";
    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    ConsumerFactory<String, String> consumerFactory;

    @Autowired
    StockRepository stockRepository;

    @Autowired
    ProductCreatedHandler productCreatedHandler;

    @Test
    void productCreatedCreatesEmptyStock() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();

        send(productId.toString(), event(eventId, "ProductCreated", productId));

        awaitProcessed(eventId);
        Stock stock = stockRepository.findById(productId).orElseThrow();
        assertThat(stock.getAvailable()).isZero();
        assertThat(stock.getReserved()).isZero();
    }

    @Test
    void keepsStockAlreadySetByAdmin() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        new StockApi(mvc).set(productId.toString(), 10).andExpect(status().isOk());

        send(productId.toString(), event(eventId, "ProductCreated", productId));

        awaitProcessed(eventId);
        assertThat(stockRepository.findById(productId).orElseThrow().getAvailable()).isEqualTo(10);
    }

    @Test
    void repeatedEventIsAppliedOnce() {
        UUID eventId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();

        productCreatedHandler.handle(eventId, new ProductCreated(productId));
        assertThat(stockRepository.existsById(productId)).isTrue();
        stockRepository.deleteById(productId);
        productCreatedHandler.handle(eventId, new ProductCreated(productId));

        assertThat(stockRepository.existsById(productId)).isFalse();
        assertThat(countProcessed(eventId)).isEqualTo(1);
    }

    @Test
    void unknownEventTypeIsIgnored() throws Exception {
        String key = UUID.randomUUID().toString();
        UUID renamedEventId = UUID.randomUUID();
        UUID renamedProductId = UUID.randomUUID();
        UUID createdEventId = UUID.randomUUID();
        UUID createdProductId = UUID.randomUUID();

        send(key, event(renamedEventId, "ProductRenamed", renamedProductId));
        send(key, event(createdEventId, "ProductCreated", createdProductId));

        awaitProcessed(createdEventId);
        assertThat(stockRepository.existsById(createdProductId)).isTrue();
        assertThat(stockRepository.existsById(renamedProductId)).isFalse();
        assertThat(countProcessed(renamedEventId)).isZero();
    }

    @Test
    void malformedMessageGoesToDeadLetterTopic() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID productId = UUID.randomUUID();
        String key = productId.toString();

        send(key, "not json");
        send(key, event(eventId, "ProductCreated", productId));

        awaitProcessed(eventId);
        assertThat(stockRepository.existsById(productId)).isTrue();
        assertThat(readDeadLetters(key)).containsExactly("not json");
    }

    private void send(String key, String message) throws Exception {
        kafkaTemplate.send(TOPIC, key, message).get(10, TimeUnit.SECONDS);
    }

    private void awaitProcessed(UUID eventId) {
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(countProcessed(eventId)).isEqualTo(1));
    }

    private int countProcessed(UUID eventId) {
        return jdbcTemplate.queryForObject("select count(*) from processed_events where event_id = ?", Integer.class, eventId);
    }

    private List<String> readDeadLetters(String key) {
        List<String> messages = new ArrayList<>();
        try (Consumer<String, String> consumer = consumerFactory.createConsumer("dead-letter-test-" + key, null)) {
            consumer.subscribe(List.of(TOPIC + ".DLT"));
            Instant deadline = Instant.now().plus(TIMEOUT);
            while (messages.isEmpty() && Instant.now().isBefore(deadline)) {
                for (ConsumerRecord<String, String> message : consumer.poll(Duration.ofMillis(500))) {
                    if (key.equals(message.key())) {
                        messages.add(message.value());
                    }
                }
            }
        }
        return messages;
    }

    private static String event(UUID eventId, String type, UUID productId) {
        return """
                {"eventId": "%s", "type": "%s", "occurredAt": "2026-12-24T11:17:35.030662625Z", "payload": {"productId": "%s"}}
                """.formatted(eventId, type, productId);
    }
}
