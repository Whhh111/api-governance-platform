package com.gov.reconcile;

import org.apache.dubbo.config.spring.context.annotation.EnableDubbo;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableDiscoveryClient
@EnableDubbo
@EnableScheduling
public class ReconcileApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(ReconcileApiApplication.class, args);
    }
}
