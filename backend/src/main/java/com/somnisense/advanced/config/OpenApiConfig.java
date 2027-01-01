package com.somnisense.advanced.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI somnisenseOpenApi() {
        final String bearerScheme = "bearerAuth";
        final String sessionCookieScheme = "sessionCookie";
        final String csrfHeaderScheme = "csrfToken";
        return new OpenAPI()
                .info(new Info()
                        .title("SOMNISENSE ADVANCED Control-Plane API")
                        .version("v1")
                        .description("Non-clinical research prototype API (NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY). "
                                + "Production uses OIDC Authorization Code + PKCE S256 BFF sessions (__Host-SOMNISENSE_SESSION) "
                                + "with X-XSRF-TOKEN CSRF protection on state-changing requests. Tenant scope uses X-Tenant-ID."))
                .addSecurityItem(new SecurityRequirement().addList(bearerScheme))
                .addSecurityItem(new SecurityRequirement().addList(sessionCookieScheme).addList(csrfHeaderScheme))
                .components(new Components()
                        .addSecuritySchemes(bearerScheme,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT"))
                        .addSecuritySchemes(sessionCookieScheme,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.COOKIE)
                                        .name("__Host-SOMNISENSE_SESSION"))
                        .addSecuritySchemes(csrfHeaderScheme,
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.APIKEY)
                                        .in(SecurityScheme.In.HEADER)
                                        .name("X-XSRF-TOKEN")));
    }
}
