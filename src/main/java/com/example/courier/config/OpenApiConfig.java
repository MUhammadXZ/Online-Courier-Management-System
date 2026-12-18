package com.example.courier.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI courierOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Courier Management API")
                .version("1.0.0")
                .description("Customers, offices, managers, shipments with tracking, delivery history and payments."));
    }
}
