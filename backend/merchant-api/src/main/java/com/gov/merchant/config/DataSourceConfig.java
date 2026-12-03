package com.gov.merchant.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;

@Configuration
public class DataSourceConfig {

    @Bean
    @ConfigurationProperties("spring.datasource")
    public DataSource merchantDataSource() {
        return DataSourceBuilder.create().build();
    }

    @Bean(name = "merchantJdbc")
    public JdbcTemplate merchantJdbc(DataSource merchantDataSource) {
        return new JdbcTemplate(merchantDataSource);
    }

    @Bean(name = "merchantTx")
    public TransactionTemplate merchantTx(@Qualifier("merchantTxManager") PlatformTransactionManager tm) {
        return new TransactionTemplate(tm);
    }

    @Bean(name = "merchantTxManager")
    public PlatformTransactionManager merchantTxManager(DataSource merchantDataSource) {
        return new DataSourceTransactionManager(merchantDataSource);
    }

    @Bean
    @ConfigurationProperties("app.datasource.ecommerce")
    public DataSource ecommerceDataSource() {
        return DataSourceBuilder.create().build();
    }

    @Bean(name = "ecommerceJdbc")
    public JdbcTemplate ecommerceJdbc(@Qualifier("ecommerceDataSource") DataSource ds) {
        return new JdbcTemplate(ds);
    }
}
