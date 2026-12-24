package com.arthuurdp.ecommerce.catalog.outbox;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class OutboxConfig {
    @Bean
    NewTopic catalogEventsTopic() {
        return TopicBuilder.name("catalog.events").partitions(3).replicas(1).build();
    }
}
