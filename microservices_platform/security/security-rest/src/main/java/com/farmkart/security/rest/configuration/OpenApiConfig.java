package com.farmkart.security.rest.configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI securityServiceOpenApi(@Value("${server.servlet.context-path:}") String contextPath) {
        String serverUrl = contextPath.isBlank() ? "/" : contextPath;

        return new OpenAPI()
                .addServersItem(new Server().url(serverUrl).description("Farm Kart Security Service"))
                .info(new Info()
                        .title("Farm Kart Security Service API")
                        .description("""
                                Authentication for the Farm Kart platform — registration, password \
                                login, mobile OTP, Google/Microsoft OAuth, enterprise SSO (stub), \
                                password reset and logout.

                                **OTP login flow**
                                1. `POST /api/v1/auth/send-otp` — send 6-digit OTP via SMS
                                2. `POST /api/v1/auth/verify-otp` — verify OTP and receive JWT

                                **Google login flow**
                                1. Obtain Google ID token on the frontend
                                2. `POST /api/v1/auth/oauth/login` with provider `GOOGLE`

                                **Enterprise SSO (stub)**
                                `GET /api/v1/auth/sso/providers` lists providers; \
                                `POST /api/v1/auth/sso/login` answers 501 until SAML/OIDC goes live.
                                """)
                        .version("v1")
                        .contact(new Contact().name("Farm Kart").email("support@farmkart.local"))
                        .license(new License().name("Proprietary")))
                .components(new Components()
                        .addSecuritySchemes("BearerAuth", new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("JWT access token returned by verify-otp, login, or oauth/login")));
    }
}
