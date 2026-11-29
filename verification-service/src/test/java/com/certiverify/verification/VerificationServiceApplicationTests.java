package com.certiverify.verification;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** Smoke test: the whole Spring context (security, JPA, Feign, ...) starts. */
@SpringBootTest
@ActiveProfiles("test")
class VerificationServiceApplicationTests {

    @Test
    void contextLoads() {
    }

}
