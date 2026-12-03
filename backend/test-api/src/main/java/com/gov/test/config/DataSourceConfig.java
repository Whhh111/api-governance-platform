package com.gov.test.config;

import org.apache.ibatis.session.LocalCacheScope;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.type.JdbcType;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;

/**
 * 双数据源：治理库（默认）+ 电商库（ecommerce）。
 */
@Configuration
@MapperScan(basePackages = "com.gov.test.mapper.governance", sqlSessionFactoryRef = "governanceSqlSessionFactory")
@MapperScan(basePackages = "com.gov.test.mapper.ecommerce", sqlSessionFactoryRef = "ecommerceSqlSessionFactory")
public class DataSourceConfig {

    @Bean
    @ConfigurationProperties("spring.datasource")
    public DataSource governanceDataSource() {
        return DataSourceBuilder.create().build();
    }

    @Bean(name = "governanceJdbc")
    public JdbcTemplate governanceJdbc(@Qualifier("governanceDataSource") DataSource governanceDataSource) {
        return new JdbcTemplate(governanceDataSource);
    }

    @Bean
    @ConfigurationProperties("app.datasource.ecommerce")
    public DataSource ecommerceDataSource() {
        return DataSourceBuilder.create().build();
    }

    @Bean
    public SqlSessionFactory governanceSqlSessionFactory(@Qualifier("governanceDataSource") DataSource dataSource) throws Exception {
        return mapperFactory(dataSource, "governance");
    }

    @Bean
    public SqlSessionFactory ecommerceSqlSessionFactory(@Qualifier("ecommerceDataSource") DataSource dataSource) throws Exception {
        return mapperFactory(dataSource, "ecommerce");
    }

    @Bean(name = "ecommerceTxManager")
    public PlatformTransactionManager ecommerceTxManager(@Qualifier("ecommerceDataSource") DataSource ecommerceDataSource) {
        return new DataSourceTransactionManager(ecommerceDataSource);
    }

    @Bean(name = "ecommerceTx")
    public TransactionTemplate ecommerceTx(@Qualifier("ecommerceTxManager") PlatformTransactionManager tm) {
        return new TransactionTemplate(tm);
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
