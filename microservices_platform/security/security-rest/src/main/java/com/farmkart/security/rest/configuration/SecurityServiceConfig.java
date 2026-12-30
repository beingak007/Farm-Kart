package com.farmkart.security.rest.configuration;

import com.farmkart.common.rest.configuration.CommonRestConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Security Service: owns every login path — password, mobile OTP, Google and
 * Microsoft OAuth, and the enterprise SSO stub — plus registration, password
 * reset and logout/token revocation.
 *
 * <p>{@link CommonRestConfig} registers the shared user store
 * ({@code com.farmkart.repository}: User, RefreshToken) against this service's
 * datasource. The service points at the same {@code farmkart} MySQL schema the
 * core app owns and migrates; it runs no Flyway of its own, so the core app
 * must have migrated the schema before this service starts on a fresh DB.</p>
 */
@Configuration
@Import(CommonRestConfig.class)
@ComponentScan(basePackages = "com.farmkart.security")
public class SecurityServiceConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
