package com.gymflow.api_gateway.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.contract.wiremock.AutoConfigureWireMock;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static org.assertj.core.api.Assertions.assertThat;

// Provera da gateway izlaze metrike na /actuator/prometheus (trace-ovi su u testu iskljuceni)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWireMock(port = 0)
@AutoConfigureObservability(tracing = false)
@ActiveProfiles("test")
class GatewayMetricsIntegrationTest {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void testRequestMetricsAreExposed() {
        stubFor(get("/member").willReturn(okJson("[]")));

        webTestClient.get().uri("/member").exchange().expectStatus().isOk();

        String metrics = webTestClient.get().uri("/actuator/prometheus")
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();

        assertThat(metrics).contains("http_server_requests_seconds_count{application=\"api-gateway\"");
        assertThat(metrics).contains("http_server_requests_seconds_bucket{application=\"api-gateway\"");
    }
}
