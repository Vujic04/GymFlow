package com.gymflow.e2e;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static io.restassured.RestAssured.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;

// Pravila rezervacije provereno kroz ceo sistem (booking-service pita pravi member- i training-service)
class BusinessRulesE2eTest extends E2eTestBase {

    // ID koji sigurno ne postoji u bazi
    private static final long MISSING_ID = 999_999_999L;

    @Test
    void testInactiveMemberCannotBook() {
        long memberId = createMember(false);
        long trainingId = createTraining(10);

        postBooking(memberId, trainingId)
                .then().statusCode(400)
                .body(equalTo("Member is not active!"));
    }

    @Test
    void testMissingMemberCannotBook() {
        long trainingId = createTraining(10);

        postBooking(MISSING_ID, trainingId)
                .then().statusCode(400)
                .body(equalTo("Member does not exist!"));
    }

    @Test
    void testMissingTrainingCannotBeBooked() {
        long memberId = createMember(true);

        postBooking(memberId, MISSING_ID)
                .then().statusCode(400)
                .body(equalTo("Training does not exist!"));
    }

    @Test
    void testFullTrainingCannotBeBooked() {
        long trainingId = createTraining(1);
        postBooking(createMember(true), trainingId).then().statusCode(201);

        postBooking(createMember(true), trainingId)
                .then().statusCode(400)
                .body(equalTo("Training is full!"));
    }

    @Test
    void testMemberCannotBookSameTrainingTwice() {
        long memberId = createMember(true);
        long trainingId = createTraining(10);
        postBooking(memberId, trainingId).then().statusCode(201);

        postBooking(memberId, trainingId)
                .then().statusCode(400)
                .body(equalTo("Member already booked this training!"));
    }

    @Test
    void testRejectedBookingsCreateNoNotifications() {
        long memberId = createMember(true);
        long fullTraining = createTraining(1);
        postBooking(createMember(true), fullTraining).then().statusCode(201);
        long firstTraining = createTraining(10);
        long lastTraining = createTraining(10);

        // odbijene: nepostojeci trening, pun termin
        postBooking(memberId, MISSING_ID).then().statusCode(400);
        postBooking(memberId, fullTraining).then().statusCode(400);
        // uspesna, pa odbijena dupla rezervacija istog termina
        long firstBooking = postBooking(memberId, firstTraining).then().statusCode(201)
                .extract().jsonPath().getLong("bookingId");
        postBooking(memberId, firstTraining).then().statusCode(400);
        // poslednja uspesna rezervacija: kad njena notifikacija stigne, sve ranije poruke su vec obradjene
        long lastBooking = postBooking(memberId, lastTraining).then().statusCode(201)
                .extract().jsonPath().getLong("bookingId");

        // notifikacije postoje samo za dve uspesne rezervacije (najnovija je prva)
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            List<Long> bookingIds = when().get("/notification/member/{memberId}", memberId)
                    .then().statusCode(200)
                    .extract().jsonPath().getList("bookingId", Long.class);
            assertThat(bookingIds).containsExactly(lastBooking, firstBooking);
        });
    }
}
