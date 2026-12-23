package com.arthuurdp.ecommerce.auth.support;

import com.arthuurdp.ecommerce.auth.TestcontainersConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(properties = {"eureka.client.enabled=false", "outbox.poll-interval=1h"})
@AutoConfigureMockMvc
@AutoConfigureMetrics
@Import(TestcontainersConfiguration.class)
public abstract class AbstractIntegrationTest {
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void jwtKeys(DynamicPropertyRegistry registry) {
        registry.add("auth.jwt.private-key-path", () -> TestKeys.privateKeyPath().toString());
        registry.add("auth.jwt.public-key-path", () -> TestKeys.publicKeyPath().toString());
    }

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.execute("truncate table outbox, refresh_tokens, accounts");
    }
}
