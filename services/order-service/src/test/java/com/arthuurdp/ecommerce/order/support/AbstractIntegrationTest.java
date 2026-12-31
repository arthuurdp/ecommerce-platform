package com.arthuurdp.ecommerce.order.support;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.arthuurdp.ecommerce.order.TestcontainersConfiguration;

@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
@AutoConfigureMetrics
@Import({TestcontainersConfiguration.class, TestTokens.class})
public abstract class AbstractIntegrationTest {
    protected static final ServicesStub SERVICES = new ServicesStub();

    @DynamicPropertySource
    static void servicesAddress(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.client.simple.instances.cart-service[0].uri", SERVICES::url);
        registry.add("spring.cloud.discovery.client.simple.instances.catalog-service[0].uri", SERVICES::url);
    }

    @BeforeEach
    void resetServices() {
        SERVICES.reset();
    }
}
