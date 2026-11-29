package com.certiverify.verification.config;

import java.util.List;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI verificationOpenAPI() {
        return new OpenAPI()
                .servers(List.of(new Server().url("/").description("API Gateway")))
                .info(new Info()
                        .title("CertiVerify Verification Service API")
                        .description("Online certificate verification APIs")
                        .version("1.0.0"));
    }
}