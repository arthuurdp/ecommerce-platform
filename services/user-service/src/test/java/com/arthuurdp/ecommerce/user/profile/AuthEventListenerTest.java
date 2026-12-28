package com.arthuurdp.ecommerce.user.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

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

import com.arthuurdp.ecommerce.user.profile.event.UserRegistered;
import com.arthuurdp.ecommerce.user.profile.event.UserRegisteredHandler;
import com.arthuurdp.ecommerce.user.support.AbstractIntegrationTest;

class AuthEventListenerTest extends AbstractIntegrationTest {
    private static final String TOPIC = "auth.events";
    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    ConsumerFactory<String, String> consumerFactory;

    @Autowired
    ProfileRepository profileRepository;

    @Autowired
    UserRegisteredHandler userRegisteredHandler;

    @Test
    void userRegisteredCreatesEmptyProfile() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        send(userId.toString(), event(eventId, "UserRegistered", userId));

        awaitProcessed(eventId);
        Profile profile = profileRepository.findById(userId).orElseThrow();
        assertThat(profile.getFullName()).isNull();
        assertThat(profile.getPhone()).isNull();
    }

    @Test
    void repeatedEventIsAppliedOnce() {
        UUID eventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        userRegisteredHandler.handle(eventId, new UserRegistered(userId));
        assertThat(profileRepository.existsById(userId)).isTrue();
        profileRepository.deleteById(userId);
        userRegisteredHandler.handle(eventId, new UserRegistered(userId));

        assertThat(profileRepository.existsById(userId)).isFalse();
        assertThat(countProcessed(eventId)).isEqualTo(1);
    }

    @Test
    void eventDoesNotOverwriteProfile() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        jdbcTemplate.update("insert into profiles (user_id, full_name, phone) values (?, ?, ?)", userId, "Alice Smith", "+5511987654321");

        send(userId.toString(), event(eventId, "UserRegistered", userId));

        awaitProcessed(eventId);
        Profile profile = profileRepository.findById(userId).orElseThrow();
        assertThat(profile.getFullName()).isEqualTo("Alice Smith");
        assertThat(profile.getPhone()).isEqualTo("+5511987654321");
    }

    @Test
    void unknownEventTypeIsIgnored() throws Exception {
        String key = UUID.randomUUID().toString();
        UUID changedEventId = UUID.randomUUID();
        UUID changedUserId = UUID.randomUUID();
        UUID registeredEventId = UUID.randomUUID();
        UUID registeredUserId = UUID.randomUUID();

        send(key, event(changedEventId, "EmailChanged", changedUserId));
        send(key, event(registeredEventId, "UserRegistered", registeredUserId));

        awaitProcessed(registeredEventId);
        assertThat(profileRepository.existsById(registeredUserId)).isTrue();
        assertThat(profileRepository.existsById(changedUserId)).isFalse();
        assertThat(countProcessed(changedEventId)).isZero();
    }

    @Test
    void malformedMessageGoesToDeadLetterTopic() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String key = userId.toString();

        send(key, "not json");
        send(key, event(eventId, "UserRegistered", userId));

        awaitProcessed(eventId);
        assertThat(profileRepository.existsById(userId)).isTrue();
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

    private static String event(UUID eventId, String type, UUID userId) {
        return """
                {"eventId": "%s", "type": "%s", "occurredAt": "2026-12-24T11:17:35.030662625Z", "payload": {"userId": "%s", "email": "alice@example.com"}}
                """.formatted(eventId, type, userId);
    }
}
