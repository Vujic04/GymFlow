package com.gymflow.e2e;

import io.restassured.RestAssured;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeAll;

import java.util.Map;
import java.util.UUID;

import static io.restassured.RestAssured.given;

// Zajednicka podesavanja i pomocne metode za sve e2e testove.
// Testovi salju HTTP zahteve na pokrenut sistem; adrese se mogu promeniti sa -D<ime>=<adresa>.
public abstract class E2eTestBase {

    protected static final String GATEWAY_URL = System.getProperty("e2e.gateway.url", "http://localhost:8080");
    protected static final String MEMBER_URL = System.getProperty("e2e.member.url", "http://localhost:8081");
    protected static final String TRAINING_URL = System.getProperty("e2e.training.url", "http://localhost:8082");
    protected static final String BOOKING_URL = System.getProperty("e2e.booking.url", "http://localhost:8083");
    protected static final String NOTIFICATION_URL = System.getProperty("e2e.notification.url", "http://localhost:8084");
    protected static final String ZIPKIN_URL = System.getProperty("e2e.zipkin.url", "http://localhost:9411");

    @BeforeAll
    static void setUpRestAssured() {
        // svi zahtevi idu preko gateway-a, kao kod pravog korisnika
        RestAssured.baseURI = GATEWAY_URL;
        RestAssured.enableLoggingOfRequestAndResponseIfValidationFails();
    }

    // Jedinstveni deo imena, da se testovi mogu pokretati vise puta nad istom bazom
    protected static String unique() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    protected static long createMember(boolean active) {
        return given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "firstName", "E2E",
                        "lastName", "Member",
                        "email", "e2e-" + unique() + "@gymflow.test",
                        "membershipType", "MONTHLY",
                        "active", active))
                .when().post("/member")
                .then().statusCode(201)
                .extract().jsonPath().getLong("memberId");
    }

    protected static long createTraining(int capacity) {
        return given()
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "name", "E2E training " + unique(),
                        "trainerName", "E2E Trainer",
                        "startTime", "2027-01-15T18:00:00",
                        "capacity", capacity))
                .when().post("/training")
                .then().statusCode(201)
                .extract().jsonPath().getLong("trainingId");
    }

    protected static Response postBooking(long memberId, long trainingId) {
        return given()
                .contentType(ContentType.JSON)
                .body(Map.of("memberId", memberId, "trainingId", trainingId))
                .when().post("/booking");
    }
}
