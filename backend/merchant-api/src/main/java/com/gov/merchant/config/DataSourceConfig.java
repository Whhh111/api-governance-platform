package com.gov.merchant.config;

import org.apache.ibatis.session.LocalCacheScope;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.type.JdbcType;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;

@Configuration
@MapperScan(basePackages = "com.gov.merchant.mapper.merchant", sqlSessionFactoryRef = "merchantSqlSessionFactory")
@MapperScan(basePackages = "com.gov.merchant.mapper.ecommerce", sqlSessionFactoryRef = "ecommerceSqlSessionFactory")
public class DataSourceConfig {

    @Bean
    @ConfigurationProperties("spring.datasource")
    public DataSource merchantDataSource() {
        return DataSourceBuilder.create().build();
    }

    @Bean
    public SqlSessionFactory merchantSqlSessionFactory(@Qualifier("merchantDataSource") DataSource dataSource) throws Exception {
        return mapperFactory(dataSource, "merchant");
    }

    @Bean(name = "merchantTx")
    public TransactionTemplate merchantTx(@Qualifier("merchantTxManager") PlatformTransactionManager tm) {
        return new TransactionTemplate(tm);
    }

    @Bean(name = "merchantTxManager")
    public PlatformTransactionManager merchantTxManager(@Qualifier("merchantDataSource") DataSource merchantDataSource) {
        return new DataSourceTransactionManager(merchantDataSource);
    }

    @Bean
    @ConfigurationProperties("app.datasource.ecommerce")
    public DataSource ecommerceDataSource() {
        return DataSourceBuilder.create().build();
    }

    @Bean
    public SqlSessionFactory ecommerceSqlSessionFactory(@Qualifier("ecommerceDataSource") DataSource dataSource) throws Exception {
        return mapperFactory(dataSource, "ecommerce");
    }

    private static SqlSessionFactory mapperFactory(DataSource dataSource, String mapperGroup) throws Exception {
        var settings = new org.apache.ibatis.session.Configuration();
        settings.setCallSettersOnNulls(true);
        settings.setLocalCacheScope(LocalCacheScope.STATEMENT);
        settings.setJdbcTypeForNull(JdbcType.NULL);
        var factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setConfiguration(settings);
        factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                .getResources("classpath*:mapper/" + mapperGroup + "/*.xml"));
        return factory.getObject();
    }
}
