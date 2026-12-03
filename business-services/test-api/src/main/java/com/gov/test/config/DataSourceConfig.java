package com.gov.test.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;

/**
 * 双数据源：治理库（默认）+ 电商库（ecommerce）。
 */
@Configuration
public class DataSourceConfig {

    @Bean
    @ConfigurationProperties("spring.datasource")
    public DataSource governanceDataSource() {
        return DataSourceBuilder.create().build();
    }

    @Bean(name = "governanceJdbc")
    public JdbcTemplate governanceJdbc(DataSource governanceDataSource) {
        return new JdbcTemplate(governanceDataSource);
    }

    @Bean
    @ConfigurationProperties("app.datasource.ecommerce")
    public DataSource ecommerceDataSource() {
        return DataSourceBuilder.create().build();
    }

    @Bean(name = "ecommerceJdbc")
    public JdbcTemplate ecommerceJdbc(DataSource ecommerceDataSource) {
        return new JdbcTemplate(ecommerceDataSource);
    }

    @Bean(name = "ecommerceTxManager")
    public PlatformTransactionManager ecommerceTxManager(DataSource ecommerceDataSource) {
        return new DataSourceTransactionManager(ecommerceDataSource);
    }

    @Bean(name = "ecommerceTx")
    public TransactionTemplate ecommerceTx(@Qualifier("ecommerceTxManager") PlatformTransactionManager tm) {
        return new TransactionTemplate(tm);
    }
}
