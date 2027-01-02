package io.github.surmani.ticketflow.event.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI description of the API, served at {@code /v3/api-docs} with Swagger UI at {@code /swagger-ui.html} when
 * {@code EVENT_API_DOCS_ENABLED=true}. Off by default, so a deployment does not publish its API map unless asked to.
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

    @Bean
    OpenAPI eventServiceOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("TicketFlow event-service")
                        .description("Event catalog and venues. Admin routes need an access token from the auth-service"
                                + " with the ADMIN role.")
                        .version("v1")
                        .license(new License().name("MIT")))
                .components(new Components()
                        .addSecuritySchemes(
                                "bearer",
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("Access token from POST /api/v1/auth/login on the auth-service")));
    }
}
