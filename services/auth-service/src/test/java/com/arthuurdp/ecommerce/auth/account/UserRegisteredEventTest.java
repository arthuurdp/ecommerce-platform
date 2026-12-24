package com.arthuurdp.ecommerce.auth.account;

import com.arthuurdp.ecommerce.auth.support.AbstractIntegrationTest;
import com.arthuurdp.ecommerce.auth.support.AuthApi;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UserRegisteredEventTest extends AbstractIntegrationTest {
    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbcTemplate;

    AuthApi authApi;

    @BeforeEach
    void setUp() {
        authApi = new AuthApi(mvc);
    }

    @Test
    void registrationStoresEventInOutbox() throws Exception {
        String response = authApi.register(" Alice@Example.com ", "correct-horse-1").andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String accountId = JsonPath.read(response, "$.id");

        Map<String, Object> row = jdbcTemplate.queryForMap("select id, topic, message_key, payload, sent_at from outbox");
        assertThat(row.get("topic")).isEqualTo("auth.events");
        assertThat(row.get("message_key")).isEqualTo(accountId);
        assertThat(row.get("sent_at")).isNull();

        String envelope = (String) row.get("payload");
        assertThat(JsonPath.<String>read(envelope, "$.eventId")).isEqualTo(row.get("id").toString());
        assertThat(JsonPath.<String>read(envelope, "$.type")).isEqualTo("UserRegistered");
        assertThat(Instant.parse(JsonPath.read(envelope, "$.occurredAt"))).isBeforeOrEqualTo(Instant.now());
        assertThat(JsonPath.<Map<String, Object>>read(envelope, "$.payload")).isEqualTo(Map.of("userId", accountId, "email", "alice@example.com"));
    }

    @Test
    void rejectedRegistrationStoresNoEvent() throws Exception {
        authApi.register("alice@example.com", "correct-horse-1").andExpect(status().isCreated());
        authApi.register("alice@example.com", "another-pass-2").andExpect(status().isConflict());

        assertThat(jdbcTemplate.queryForObject("select count(*) from outbox", Integer.class)).isEqualTo(1);
    }
}
