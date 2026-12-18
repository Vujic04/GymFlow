package com.gymflow.e2e;

import io.restassured.path.json.JsonPath;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static io.restassured.RestAssured.given;
import static io.restassured.RestAssured.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

// Ceo tok kroz svih 5 servisa: clan -> trening -> rezervacija -> detalji -> notifikacija -> otkazivanje
class BookingFlowE2eTest extends E2eTestBase {

    // notifikacija stize asinhrono preko RabbitMQ-a, pa se na nju ceka
    private static final Duration NOTIFICATION_TIMEOUT = Duration.ofSeconds(15);

    private static List<String> notificationEvents(long memberId) {
        return when().get("/notification/member/{memberId}", memberId)
                .then().statusCode(200)
                .extract().jsonPath().getList("eventType", String.class);
    }

    @Test
    void testFullBookingFlow() {
        // 1. clan (member-service) i trening (training-service)
        long memberId = createMember(true);
        long trainingId = createTraining(10);

        // 2. rezervacija (booking-service proverava clana i trening preko REST-a)
        long bookingId = postBooking(memberId, trainingId)
                .then().statusCode(201)
                .body("status", equalTo("CONFIRMED"))
                .body("bookingDate", notNullValue())
                .extract().jsonPath().getLong("bookingId");

        // 3. detalji (booking-service reaktivno i paralelno pita member- i training-service)
        when().get("/booking/{bookingId}/details", bookingId)
                .then().statusCode(200)
                .body("booking.bookingId", equalTo((int) bookingId))
                .body("member.memberId", equalTo((int) memberId))
                .body("member.firstName", equalTo("E2E"))
                .body("training.trainingId", equalTo((int) trainingId))
                .body("training.capacity", equalTo(10));

        // 4. notifikacija nastaje iz RabbitMQ poruke (booking-service -> RabbitMQ -> notification-service)
        await().atMost(NOTIFICATION_TIMEOUT).untilAsserted(() ->
                assertThat(notificationEvents(memberId)).containsExactly("BOOKING_CREATED"));

        JsonPath notification = when().get("/notification/member/{memberId}", memberId)
                .then().extract().jsonPath();
        assertThat(notification.getLong("[0].bookingId")).isEqualTo(bookingId);
        assertThat(notification.getString("[0].message"))
                .isEqualTo("Member " + memberId + " booked training " + trainingId + " (booking " + bookingId + ").");

        // 5. otkazivanje -> nova notifikacija (najnovija je prva)
        when().put("/booking/{bookingId}/cancel", bookingId)
                .then().statusCode(200)
                .body("status", equalTo("CANCELLED"));

        await().atMost(NOTIFICATION_TIMEOUT).untilAsserted(() ->
                assertThat(notificationEvents(memberId)).containsExactly("BOOKING_CANCELLED", "BOOKING_CREATED"));

        // 6. rezervacija je u bazi otkazana
        when().get("/booking/{bookingId}", bookingId)
                .then().statusCode(200)
                .body("status", equalTo("CANCELLED"));
    }

    @Test
    void testCancelledPlaceCanBeBookedAgain() {
        // termin sa jednim mestom: posle otkazivanja mesto se oslobadja
        long trainingId = createTraining(1);
        long firstMember = createMember(true);
        long secondMember = createMember(true);

        long bookingId = postBooking(firstMember, trainingId)
                .then().statusCode(201)
                .extract().jsonPath().getLong("bookingId");

        given().when().put("/booking/{bookingId}/cancel", bookingId)
                .then().statusCode(200);

        postBooking(secondMember, trainingId)
                .then().statusCode(201)
                .body("memberId", equalTo((int) secondMember));
    }
}
