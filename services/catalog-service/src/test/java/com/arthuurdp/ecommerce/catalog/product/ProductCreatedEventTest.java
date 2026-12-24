package com.arthuurdp.ecommerce.catalog.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.arthuurdp.ecommerce.catalog.category.CategoryApi;
import com.arthuurdp.ecommerce.catalog.support.AbstractIntegrationTest;
import com.jayway.jsonpath.JsonPath;

class ProductCreatedEventTest extends AbstractIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ProductApi productApi;
    private String booksId;

    @BeforeEach
    void setUp() throws Exception {
        productApi = new ProductApi(mockMvc);
        booksId = new CategoryApi(mockMvc).createAndGetId("Books");
    }

    @Test
    void creatingProductStoresEvent() throws Exception {
        String productId = productApi.createAndGetId(booksId, "Clean Code", 4990);

        Map<String, Object> row = jdbcTemplate.queryForMap("select id, topic, message_key, payload, sent_at from outbox");
        assertThat(row.get("topic")).isEqualTo("catalog.events");
        assertThat(row.get("message_key")).isEqualTo(productId);
        assertThat(row.get("sent_at")).isNull();

        String envelope = (String) row.get("payload");
        assertThat(JsonPath.<String>read(envelope, "$.eventId")).isEqualTo(row.get("id").toString());
        assertThat(JsonPath.<String>read(envelope, "$.type")).isEqualTo("ProductCreated");
        assertThat(Instant.parse(JsonPath.read(envelope, "$.occurredAt"))).isBeforeOrEqualTo(Instant.now());
        assertThat(JsonPath.<Map<String, Object>>read(envelope, "$.payload")).isEqualTo(Map.of("productId", productId));
    }

    @Test
    void rejectedProductStoresNoEvent() throws Exception {
        productApi.create(UUID.randomUUID().toString(), "Clean Code", 4990).andExpect(status().isBadRequest());

        assertThat(countEvents()).isZero();
    }

    @Test
    void updatingProductStoresNoEvent() throws Exception {
        String productId = productApi.createAndGetId(booksId, "Clean Code", 4990);

        productApi.update(productId, booksId, "Clean Architecture", 5990).andExpect(status().isOk());
        productApi.deactivate(productId).andExpect(status().isOk());
        productApi.activate(productId).andExpect(status().isOk());

        assertThat(countEvents()).isEqualTo(1);
    }

    private int countEvents() {
        return jdbcTemplate.queryForObject("select count(*) from outbox", Integer.class);
    }
}
