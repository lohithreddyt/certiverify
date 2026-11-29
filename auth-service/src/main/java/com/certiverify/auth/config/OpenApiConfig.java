package com.certiverify.auth.config;

import java.util.List;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI authOpenAPI() {
        return new OpenAPI()
                .servers(List.of(new Server().url("/").description("API Gateway")))
                .info(new Info()
                        .title("CertiVerify Auth Service API")
                        .description("Authentication and JWT token APIs")
                        .version("1.0.0"));
    }
}