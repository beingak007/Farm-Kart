package com.farmkart.rest.configuration;

import com.farmkart.common.rest.configuration.CommonRestConfig;
import com.farmkart.framework.client.annotations.EnableFarmKartFramework;
import com.farmkart.framework.repository.config.FrameworkDataSourceConfig;
import com.farmkart.framework.service.config.FrameworkServiceConfig;
import com.farmkart.starter.common.events.FkKafkaConsumerConfiguration;
import com.farmkart.starter.common.migration.ContextFlywayRunner;
import com.farmkart.starter.common.migration.FlywayMigrationDefaults;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.annotation.Qualifier;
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

import javax.sql.DataSource;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Single Farm Kart application: farm-kart-app plus all merged domain modules.
 *
 * <p>Two databases, split by the kind of data:
 * <ul>
 *   <li><b>MySQL</b> (primary, spring.datasource) — configuration, application
 *       and login data: users, refresh_tokens, notifications, sheet_uploads,
 *       audit_logs, processed_domain_events, event_outbox.</li>
 *   <li><b>Postgres</b> (spring.app-postgres-datasource) — business read/write
 *       data: trade (sellers, products, orders, payments), farmer, buyer,
 *       logistics, warehouse, market_price, product_catalog, reporting,
 *       ai_advisory.</li>
 * </ul>
 * Notification and agent remain separate services with their own databases.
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
// MySQL side: com.farmkart.repository (auth/application) is registered by
// CommonRestConfig on the default EMF/transaction manager; admin joins it here.
@EnableJpaRepositories(basePackages = "com.farmkart.admin.repository")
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
     * unit is declared explicitly.
     */
    @Bean(name = "entityManagerFactory")
    @Primary
    @DependsOn("farmKartFlyway")
    public LocalContainerEntityManagerFactoryBean entityManagerFactory(EntityManagerFactoryBuilder builder) {
        return builder
                .dataSource(dataSource())
                .packages(
                        "com.farmkart.repository.entity",
                        "com.farmkart.admin.repository.entity")
                .persistenceUnit("farm-kart")
                .properties(jpaProperties("org.hibernate.dialect.MySQLDialect"))
                .build();
    }

    @Bean(name = "transactionManager")
    @Primary
    public PlatformTransactionManager transactionManager(
            @Qualifier("entityManagerFactory") EntityManagerFactory entityManagerFactory) {
        return new JpaTransactionManager(entityManagerFactory);
    }

    /**
     * One Flyway run for the shared MySQL database, from the flat central
     * location in the db-migration module. Environments migrated during the
     * per-context split era are upgraded in place: the runner merges every
     * flyway_schema_history_<context> table back into the combined history
     * before migrating (nothing is re-applied).
     */
    @Bean(initMethod = "run")
    public ContextFlywayRunner farmKartFlyway(DataSource dataSource) {
        return new ContextFlywayRunner(dataSource, "classpath:db/migration/mysql", List.of(
                "flyway_schema_history_core",
                "flyway_schema_history_farmer",
                "flyway_schema_history_buyer",
                "flyway_schema_history_logistics",
                "flyway_schema_history_warehouse",
                "flyway_schema_history_market_price",
                "flyway_schema_history_admin",
                "flyway_schema_history_product_catalog",
                "flyway_schema_history_reporting",
                "flyway_schema_history_ai_advisory"));
    }

    private static Map<String, Object> jpaProperties(String dialect) {
        Map<String, Object> properties = new HashMap<>();
        properties.put("hibernate.hbm2ddl.auto", "validate");
        properties.put("hibernate.dialect", dialect);
        // Boot's defaults, restated because these EMFs are built manually.
        properties.put("hibernate.implicit_naming_strategy",
                "org.springframework.boot.orm.jpa.hibernate.SpringImplicitNamingStrategy");
        properties.put("hibernate.physical_naming_strategy",
                "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy");
        return properties;
    }

    /**
     * Postgres side: business read/write data. Its migrations live flat in the
     * central db-migration module under db/migration/postgresql.
     */
    @Configuration
    @EnableJpaRepositories(
            basePackages = {
                    "com.farmkart.trade.repository",
                    "com.farmkart.farmer.repository",
                    "com.farmkart.buyer.repository",
                    "com.farmkart.logistics.repository",
                    "com.farmkart.warehouse.repository",
                    "com.farmkart.market_price.repository",
                    "com.farmkart.product_catalog.repository",
                    "com.farmkart.reporting.repository",
                    "com.farmkart.ai_advisory.repository"},
            entityManagerFactoryRef = "appPostgresEntityManagerFactory",
            transactionManagerRef = "appPostgresTransactionManager")
    public static class AppPostgresJpaConfig {

        @Bean
        @ConfigurationProperties("spring.app-postgres-datasource")
        public DataSourceProperties appPostgresDataSourceProperties() {
            return new DataSourceProperties();
        }

        @Bean(name = "appPostgresDataSource")
        @ConfigurationProperties("spring.app-postgres-datasource.hikari")
        public DataSource appPostgresDataSource() {
            return appPostgresDataSourceProperties()
                    .initializeDataSourceBuilder()
                    .type(HikariDataSource.class)
                    .build();
        }

        @Bean(initMethod = "migrate")
        public Flyway appPostgresFlyway(@Qualifier("appPostgresDataSource") DataSource dataSource) {
            return FlywayMigrationDefaults.load(dataSource, "classpath:db/migration/postgresql");
        }

        @Bean(name = "appPostgresEntityManagerFactory")
        @DependsOn("appPostgresFlyway")
        public LocalContainerEntityManagerFactoryBean appPostgresEntityManagerFactory(
                EntityManagerFactoryBuilder builder) {
            return builder
                    .dataSource(appPostgresDataSource())
                    .packages(
                            "com.farmkart.trade.repository.entity",
                            "com.farmkart.farmer.repository.entity",
                            "com.farmkart.buyer.repository.entity",
                            "com.farmkart.logistics.repository.entity",
                            "com.farmkart.warehouse.repository.entity",
                            "com.farmkart.market_price.repository.entity",
                            "com.farmkart.product_catalog.repository.entity",
                            "com.farmkart.reporting.repository.entity",
                            "com.farmkart.ai_advisory.repository.entity")
                    .persistenceUnit("farm-kart-business")
                    .properties(jpaProperties("org.hibernate.dialect.PostgreSQLDialect"))
                    .build();
        }

        @Bean(name = "appPostgresTransactionManager")
        public PlatformTransactionManager appPostgresTransactionManager(
                @Qualifier("appPostgresEntityManagerFactory") EntityManagerFactory entityManagerFactory) {
            return new JpaTransactionManager(entityManagerFactory);
        }
    }
}
