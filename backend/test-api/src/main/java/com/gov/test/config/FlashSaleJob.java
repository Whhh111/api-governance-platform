package com.gov.test.config;

import com.gov.test.service.FlashSaleService;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.executor.impl.XxlJobSpringExecutor;
import com.xxl.job.core.handler.annotation.XxlJob;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "app.xxl-job.enabled", havingValue = "true")
public class FlashSaleJob {
    private final FlashSaleService flash;

    FlashSaleJob(FlashSaleService flash) {
        this.flash = flash;
    }

    @Bean
    XxlJobSpringExecutor xxlJobExecutor(
            @Value("${app.xxl-job.admin-addresses}") String adminAddresses,
            @Value("${app.xxl-job.access-token}") String accessToken,
            @Value("${app.xxl-job.executor-address}") String executorAddress,
            @Value("${app.xxl-job.executor-port}") int executorPort,
            @Value("${app.xxl-job.log-path}") String logPath) {
        if (accessToken.isBlank()) throw new IllegalArgumentException("请设置 XXL_JOB_ACCESS_TOKEN");
        var executor = new XxlJobSpringExecutor();
        executor.setAdminAddresses(adminAddresses);
        executor.setAccessToken(accessToken);
        executor.setAppname("mall-flash-sale");
        if (!executorAddress.isBlank()) executor.setAddress(executorAddress);
        executor.setPort(executorPort);
        executor.setLogPath(logPath);
        executor.setLogRetentionDays(14);
        return executor;
    }

    @XxlJob("openMallFlashSale")
    public void openMallFlashSale() {
        int count = flash.openToday();
        XxlJobHelper.log("已生成 {} 条今日抢购商品快照", count);
    }
}
