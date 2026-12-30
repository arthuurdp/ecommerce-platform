package com.arthuurdp.ecommerce.cart.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.arthuurdp.ecommerce.cart.TestcontainersConfiguration;

@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
@AutoConfigureMetrics
@Import({TestcontainersConfiguration.class, TestTokens.class})
public abstract class AbstractIntegrationTest {
    @Autowired
    private JdbcTemplate jdbcTemplate;

    protected static final CatalogStub CATALOG = new CatalogStub();

    @DynamicPropertySource
    static void catalogAddress(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.client.simple.instances.catalog-service[0].uri", CATALOG::url);
    }

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.execute("truncate table cart_items");
    }

    @BeforeEach
    void resetCatalog() {
        CATALOG.reset();
    }
}