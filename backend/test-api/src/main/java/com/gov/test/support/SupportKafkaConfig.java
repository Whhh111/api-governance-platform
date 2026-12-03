package com.gov.test.support;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
class SupportKafkaConfig {
    @Bean
    NewTopic supportMessages(@Value("${app.support.topic}") String topic) {
        return TopicBuilder.name(topic).partitions(3).build();
    }

    @Bean
    DefaultErrorHandler supportKafkaErrorHandler() {
        return new DefaultErrorHandler(new FixedBackOff(1500, FixedBackOff.UNLIMITED_ATTEMPTS));
    }
}
