package com.arthuurdp.ecommerce.auth.outbox;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class OutboxConfig {
    @Bean
    NewTopic authEventsTopic() {
        return TopicBuilder.name("auth.events").partitions(3).replicas(1).build();
    }
}
