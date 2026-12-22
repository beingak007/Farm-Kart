package com.farmkart.rest.configuration;

import com.farmkart.common.rest.configuration.CommonRestConfig;
import com.farmkart.framework.client.annotations.EnableFarmKartFramework;
import com.farmkart.framework.repository.config.FrameworkDataSourceConfig;
import com.farmkart.framework.service.config.FrameworkServiceConfig;
import com.farmkart.starter.common.events.FkKafkaConsumerConfiguration;
import com.farmkart.starter.common.migration.ContextFlywayRunner;
import com.farmkart.starter.common.migration.FlywayContextDescriptor;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.orm.jpa.EntityManagerFactoryBuilder;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import javax.sql.DataSource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Single Farm Kart application: farm-kart-app plus all merged domain modules
 * (farmer, buyer, logistics, warehouse, market-price, admin, product-catalog,
 * reporting, ai-advisory). Notification and agent remain separate services.
 */
@Configuration
@Import({CommonRestConfig.class, FrameworkDataSourceConfig.class, FrameworkServiceConfig.class,
        FkKafkaConsumerConfiguration.class})
@ComponentScan(basePackages = {
        "com.farmkart.rest",
        "com.farmkart.service",
        "com.farmkart.farmer",
        "com.farmkart.buyer",
        "com.farmkart.logistics",
        "com.farmkart.warehouse",
        "com.farmkart.market_price",
        "com.farmkart.admin",
        "com.farmkart.product_catalog",
        "com.farmkart.reporting",
        "com.farmkart.ai_advisory"
})
// Domain repositories/entities on the primary MySQL datasource.
// (com.farmkart.repository is registered by CommonRestConfig; the warehouse
// Postgres side lives in com.farmkart.warehouse.app.* via WarehouseAppDataSourceConfig.)
@EnableJpaRepositories(basePackages = {
        "com.farmkart.farmer.repository",
        "com.farmkart.buyer.repository",
        "com.farmkart.logistics.repository",
        "com.farmkart.warehouse.repository",
        "com.farmkart.market_price.repository",
        "com.farmkart.admin.repository",
        "com.farmkart.product_catalog.repository",
        "com.farmkart.reporting.repository",
        "com.farmkart.ai_advisory.repository"
})
@EntityScan(basePackages = {
        "com.farmkart.farmer.repository.entity",
        "com.farmkart.buyer.repository.entity",
        "com.farmkart.logistics.repository.entity",
        "com.farmkart.warehouse.repository.entity",
        "com.farmkart.market_price.repository.entity",
        "com.farmkart.admin.repository.entity",
        "com.farmkart.product_catalog.repository.entity",
        "com.farmkart.reporting.repository.entity",
        "com.farmkart.ai_advisory.repository.entity"
})
@EnableFarmKartFramework
@EnableAsync
public class FarmKartAppConfig {

    /*
     * Boot's DataSource auto-configuration backs off because the framework and
     * warehouse-app configs contribute their own DataSource beans, so the primary
     * MySQL datasource (spring.datasource.*) must be defined explicitly. @Primary
     * keeps JPA, Flyway and transaction wiring unambiguous, and lets every REST
     * module start with a plain `java -jar` or an IDE debugger.
     */
    @Bean
    @Primary
    @ConfigurationProperties("spring.datasource")
    public DataSourceProperties dataSourceProperties() {
        return new DataSourceProperties();
    }

    @Bean(name = "dataSource")
    @Primary
    @ConfigurationProperties("spring.datasource.hikari")
    public DataSource dataSource() {
        return dataSourceProperties()
                .initializeDataSourceBuilder()
                .type(HikariDataSource.class)
                .build();
    }

    /*
     * Same back-off story as the datasource: with the framework and warehouse-app
     * EntityManagerFactory beans present, Boot does not create the default
     * "entityManagerFactory"/"transactionManager" pair, so the primary MySQL JPA
     * unit for the merged domain modules is declared explicitly.
     */
    @Bean(name = "entityManagerFactory")
    @Primary
    @DependsOn("farmKartFlyway")
    public LocalContainerEntityManagerFactoryBean entityManagerFactory(EntityManagerFactoryBuilder builder) {
        Map<String, Object> properties = new HashMap<>();
        properties.put("hibernate.hbm2ddl.auto", "validate");
        properties.put("hibernate.dialect", "org.hibernate.dialect.MySQLDialect");
        // Boot's defaults, restated because this EMF is built manually.
        properties.put("hibernate.implicit_naming_strategy",
                "org.springframework.boot.orm.jpa.hibernate.SpringImplicitNamingStrategy");
        properties.put("hibernate.physical_naming_strategy",
                "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy");

        return builder
                .dataSource(dataSource())
                .packages(
                        "com.farmkart.repository.entity",
                        "com.farmkart.farmer.repository.entity",
                        "com.farmkart.buyer.repository.entity",
                        "com.farmkart.logistics.repository.entity",
                        "com.farmkart.warehouse.repository.entity",
                        "com.farmkart.market_price.repository.entity",
                        "com.farmkart.admin.repository.entity",
                        "com.farmkart.product_catalog.repository.entity",
                        "com.farmkart.reporting.repository.entity",
                        "com.farmkart.ai_advisory.repository.entity")
                .persistenceUnit("farm-kart")
                .properties(properties)
                .build();
    }

    @Bean(name = "transactionManager")
    @Primary
    public PlatformTransactionManager transactionManager(
            @Qualifier("entityManagerFactory") EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }

    /**
     * Per-context migrations against the single MySQL database (ADR-0005 Stage 1a):
     * every context keeps its own Flyway history table, so schema evolution is
     * independently owned. Environments migrated before the split are upgraded in
     * place: the runner seeds each context's history from the legacy combined
     * {@code flyway_schema_history} before migrating (nothing is re-applied).
     */
    @Bean(initMethod = "run")
    public ContextFlywayRunner farmKartFlyway(DataSource dataSource) {
        return new ContextFlywayRunner(dataSource, List.of(
                new FlywayContextDescriptor("core", "classpath:db/migration/mysql/core"),
                new FlywayContextDescriptor("farmer", "classpath:db/migration/mysql/farmer"),
                new FlywayContextDescriptor("buyer", "classpath:db/migration/mysql/buyer"),
                new FlywayContextDescriptor("logistics", "classpath:db/migration/mysql/logistics"),
                new FlywayContextDescriptor("warehouse", "classpath:db/migration/mysql/warehouse"),
                new FlywayContextDescriptor("market_price", "classpath:db/migration/mysql/market_price"),
                new FlywayContextDescriptor("admin", "classpath:db/migration/mysql/admin"),
                new FlywayContextDescriptor("product_catalog", "classpath:db/migration/mysql/product_catalog"),
                new FlywayContextDescriptor("reporting", "classpath:db/migration/mysql/reporting"),
                new FlywayContextDescriptor("ai_advisory", "classpath:db/migration/mysql/ai_advisory")));
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
