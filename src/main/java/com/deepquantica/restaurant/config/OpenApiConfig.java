package com.deepquantica.restaurant.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    private static final String BEARER = "bearerAuth";

    @Bean
    public OpenAPI restaurantOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Restaurant Order & Inventory API")
                        .version("v1")
                        .description("""
                                Branch-scoped restaurant order and inventory management with an AI assistant.
                                Log in via POST /api/v1/auth/login, then click "Authorize" and paste the access token.
                                Dev users (dev profile): manager.blr, waiter.blr, manager.del, waiter.del / Password@123"""))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER));
    }
}
