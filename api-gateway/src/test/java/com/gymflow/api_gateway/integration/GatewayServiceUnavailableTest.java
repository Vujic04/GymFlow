package com.gymflow.api_gateway.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertTrue;

// member-service "ne radi": ruta pokazuje na port na kome niko ne slusa
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "member.service.url=http://localhost:1")
class GatewayServiceUnavailableTest {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void testServiceUnavailable() {
        long start = System.currentTimeMillis();

        webTestClient.get().uri("/member/1")
                .exchange()
                .expectStatus().isEqualTo(500);

        // gateway odmah vraca gresku, ne ceka beskonacno
        long elapsed = System.currentTimeMillis() - start;
        assertTrue(elapsed < Duration.ofSeconds(5).toMillis(), "Gateway waited " + elapsed + " ms");
    }
}
