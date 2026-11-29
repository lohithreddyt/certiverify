package com.certiverify.verification.contract;

import static com.certiverify.verification.support.TestCertificates.genuine;
import static com.certiverify.verification.support.TestCertificates.issuerPublicKey;
import static com.certiverify.verification.support.TestCertificates.json;
import static com.certiverify.verification.support.TestCertificates.publicKeyJson;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.certiverify.verification.dto.CertificateResponse;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Contract + load-balancing test over REAL HTTP.
 *
 * A tiny stub plays Certificate Service and answers with the JSON shape that
 * Certificate Service's own integration test asserts. Verification Service uses
 * its real Feign client and real client-side load balancer to call it, so this
 * proves the two services agree on the wire format, field names and signature
 * rules. Two "instances" are registered: one is dead and one is alive, which
 * proves a failed instance does not break verification (retry + load balancing).
 */
@SpringBootTest
@ActiveProfiles("test")
class CertificateServiceContractTest {

    private static final CertificateResponse GENUINE = genuine();

    private static final HttpServer LIVE_INSTANCE = startStub();
    private static final int DEAD_PORT = unusedPort();

    @DynamicPropertySource
    static void instances(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.client.simple.instances[CERTIFICATE-SERVICE][0].uri",
                () -> "http://127.0.0.1:" + DEAD_PORT);
        registry.add("spring.cloud.discovery.client.simple.instances[CERTIFICATE-SERVICE][1].uri",
                () -> "http://127.0.0.1:" + LIVE_INSTANCE.getAddress().getPort());
    }

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @AfterAll
    static void stopStub() {
        LIVE_INSTANCE.stop(0);
    }

    @Test
    @DisplayName("contract: the real Feign client reads the real JSON and verification succeeds")
    void verify_overHttp_succeeds() throws Exception {

        mockMvc.perform(get("/api/verify/{id}", GENUINE.getCertificateId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.certificateId").value("CERT-GENUINE01"))
                .andExpect(jsonPath("$.signingKeyId").value("test-key"))
                .andExpect(jsonPath("$.verified").value(true));
    }

    @Test
    @DisplayName("load balancing: with one dead instance every request still succeeds")
    void verify_survivesADeadInstance() throws Exception {

        for (int i = 0; i < 6; i++) {
            mockMvc.perform(get("/api/verify/{id}", GENUINE.getCertificateId()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.verified").value(true));
        }
    }

    @Test
    @DisplayName("contract: a 404 from Certificate Service becomes a 404 for the caller")
    void verify_unknownCertificate_overHttp_returns404() throws Exception {

        mockMvc.perform(get("/api/verify/{id}", "CERT-UNKNOWN"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("not found")));
    }

    // ----------------------------------------------------------------- stub server

    private static HttpServer startStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);

            server.createContext("/api/certificates/public-key",
                    exchange -> reply(exchange, 200, publicKeyJson(issuerPublicKey())));

            server.createContext("/api/certificates/", exchange -> {
                boolean known = exchange.getRequestURI().getPath()
                        .endsWith("/" + GENUINE.getCertificateId());
                reply(exchange, known ? 200 : 404,
                        known ? json(GENUINE) : "{\"status\":404,\"message\":\"not found\"}");
            });

            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static int unusedPort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
