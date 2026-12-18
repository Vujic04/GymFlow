package com.gymflow.api_gateway.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.contract.wiremock.AutoConfigureWireMock;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;

// Gateway se pokrece na slucajnom portu, a sve rute pokazuju na WireMock (application-test.properties)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWireMock(port = 0)
@ActiveProfiles("test")
class GatewayRoutingIntegrationTest {

    @Autowired
    private WebTestClient webTestClient;

    @Test
    void testMemberRoute() {
        stubFor(get("/member/1").willReturn(okJson("{\"memberId\":1,\"firstName\":\"Marko\"}")));

        webTestClient.get().uri("/member/1")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.firstName").isEqualTo("Marko");

        verify(getRequestedFor(urlEqualTo("/member/1")));
    }

    @Test
    void testMemberRouteWithQueryParameter() {
        stubFor(get("/member/search?membershipType=MONTHLY").willReturn(okJson("[{\"memberId\":1}]")));

        webTestClient.get().uri("/member/search?membershipType=MONTHLY")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(1);
    }

    @Test
    void testTrainingRoute() {
        stubFor(get("/training").willReturn(okJson("[{\"trainingId\":1,\"name\":\"Yoga\"},{\"trainingId\":2,\"name\":\"Pilates\"}]")));

        webTestClient.get().uri("/training")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(2)
                .jsonPath("$[0].name").isEqualTo("Yoga");
    }

    @Test
    void testBookingRoutePostWithBody() {
        stubFor(post("/booking").willReturn(aResponse()
                .withStatus(201)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"bookingId\":1,\"memberId\":1,\"trainingId\":3,\"status\":\"CONFIRMED\"}")));

        webTestClient.post().uri("/booking")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"memberId\":1,\"trainingId\":3}")
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.status").isEqualTo("CONFIRMED");

        // telo zahteva stiglo je do servisa nepromenjeno
        verify(postRequestedFor(urlEqualTo("/booking"))
                .withRequestBody(equalToJson("{\"memberId\":1,\"trainingId\":3}")));
    }

    @Test
    void testBookingDetailsRoute() {
        stubFor(get("/booking/1/details").willReturn(okJson("{\"booking\":{\"bookingId\":1},\"member\":{},\"training\":{}}")));

        webTestClient.get().uri("/booking/1/details")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.booking.bookingId").isEqualTo(1);
    }

    @Test
    void testNotificationRoute() {
        stubFor(get("/notification/member/1").willReturn(okJson("[{\"notificationId\":1,\"eventType\":\"BOOKING_CREATED\"}]")));

        webTestClient.get().uri("/notification/member/1")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$[0].eventType").isEqualTo("BOOKING_CREATED");
    }

    @Test
    void testServiceErrorStatusIsPassedThrough() {
        stubFor(get("/member/99").willReturn(aResponse()
                .withStatus(404)
                .withBody("Cannot find member with this ID!")));

        webTestClient.get().uri("/member/99")
                .exchange()
                .expectStatus().isNotFound()
                .expectBody(String.class).isEqualTo("Cannot find member with this ID!");
    }

    @Test
    void testUnknownPathIsNotRouted() {
        webTestClient.get().uri("/abc")
                .exchange()
                .expectStatus().isNotFound();

        // zahtev nije prosledjen nijednom servisu
        verify(0, anyRequestedFor(anyUrl()));
    }

    @Test
    void testGatewayRoutesEndpoint() {
        webTestClient.get().uri("/actuator/gateway/routes")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.length()").isEqualTo(4)
                .jsonPath("$[?(@.route_id == 'member-service')]").exists()
                .jsonPath("$[?(@.route_id == 'training-service')]").exists()
                .jsonPath("$[?(@.route_id == 'booking-service')]").exists()
                .jsonPath("$[?(@.route_id == 'notification-service')]").exists();
    }
}
