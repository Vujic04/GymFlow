package com.gymflow.e2e;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static io.restassured.RestAssured.when;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItems;

// Gateway i dostupnost svih servisa
class GatewayE2eTest extends E2eTestBase {

    @ParameterizedTest
    @ValueSource(strings = {"gateway", "member", "training", "booking", "notification"})
    void testServiceIsUp(String service) {
        String url = switch (service) {
            case "gateway" -> GATEWAY_URL;
            case "member" -> MEMBER_URL;
            case "training" -> TRAINING_URL;
            case "booking" -> BOOKING_URL;
            default -> NOTIFICATION_URL;
        };

        given().baseUri(url)
                .when().get("/actuator/health")
                .then().statusCode(200)
                .body("status", equalTo("UP"));
    }

    @Test
    void testGatewayHasRoutesToAllServices() {
        when().get("/actuator/gateway/routes")
                .then().statusCode(200)
                .body("route_id", hasItems("member-service", "training-service", "booking-service", "notification-service"));
    }

    @Test
    void testEveryRouteReachesItsService() {
        when().get("/member").then().statusCode(200);
        when().get("/training").then().statusCode(200);
        when().get("/booking").then().statusCode(200);
        when().get("/notification").then().statusCode(200);
    }

    @Test
    void testUnknownPathReturnsNotFound() {
        when().get("/unknown-path").then().statusCode(404);
    }

    @Test
    void testServiceErrorIsPassedThroughGateway() {
        when().get("/member/{memberId}", 999_999_999L)
                .then().statusCode(404)
                .body(equalTo("Cannot find member with this ID!"));
    }
}
