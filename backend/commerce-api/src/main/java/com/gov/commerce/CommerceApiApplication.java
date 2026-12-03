package com.gov.commerce;

import com.gov.cache.InventoryLockConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.backoff.FixedBackOff;

@EnableScheduling
@SpringBootApplication
@Import(InventoryLockConfiguration.class)
public class CommerceApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(CommerceApiApplication.class, args);
    }

    @Bean
    @ConditionalOnProperty(prefix = "app.payment.kafka", name = "enabled", havingValue = "true", matchIfMissing = true)
    DefaultErrorHandler paymentKafkaErrorHandler() {
        // 无法写入消费结果时，保留消息等待数据库恢复。
        return new DefaultErrorHandler(new FixedBackOff(1000, FixedBackOff.UNLIMITED_ATTEMPTS));
    }
}
