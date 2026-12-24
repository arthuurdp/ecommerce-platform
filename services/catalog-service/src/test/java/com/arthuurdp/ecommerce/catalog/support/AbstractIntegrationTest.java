package com.arthuurdp.ecommerce.catalog.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.arthuurdp.ecommerce.catalog.TestcontainersConfiguration;

@SpringBootTest(properties = {"eureka.client.enabled=false", "outbox.poll-interval=1h"})
@AutoConfigureMockMvc
@AutoConfigureMetrics
@Import({TestcontainersConfiguration.class, TestTokens.class})
public abstract class AbstractIntegrationTest {
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.execute("truncate table outbox, products, categories");
    }
}