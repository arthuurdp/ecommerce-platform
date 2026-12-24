package com.arthuurdp.ecommerce.inventory.event;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import tools.jackson.core.JacksonException;

@Configuration
public class KafkaConsumerConfig {
    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, String> kafkaTemplate) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate, (message, exception) -> new TopicPartition(message.topic() + ".DLT", -1));
        DefaultErrorHandler errorHandler = new DefaultErrorHandler(recoverer, new FixedBackOff(1000, 3));
        errorHandler.addNotRetryableExceptions(JacksonException.class);
        return errorHandler;
    }

    @Bean
    NewTopic catalogEventsTopic() {
        return TopicBuilder.name("catalog.events").partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic catalogDltEventsTopic() {
        return TopicBuilder.name("catalog.events.DLT").partitions(1).replicas(1).build();
    }
}
