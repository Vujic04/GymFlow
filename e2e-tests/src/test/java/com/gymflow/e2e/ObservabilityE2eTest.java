package com.gymflow.e2e;

import io.restassured.path.json.JsonPath;
import org.junit.jupiter.api.Test;

import java.net.HttpURLConnection;
import java.net.URI;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

// Servisi salju metrike i trace-ove
class ObservabilityE2eTest extends E2eTestBase {

    private static final Pattern SENT_EVENTS = Pattern.compile(
            "gymflow_booking_events_total\\{[^}]*event=\"BOOKING_CREATED\"[^}]*result=\"sent\"[^}]*} ([0-9.E]+)");

    private static double sentBookingEvents() {
        String metrics = given().baseUri(BOOKING_URL)
                .when().get("/actuator/prometheus")
                .then().statusCode(200)
                .extract().asString();
        Matcher matcher = SENT_EVENTS.matcher(metrics);
        return matcher.find() ? Double.parseDouble(matcher.group(1)) : 0.0;
    }

    private static boolean zipkinIsRunning() {
        try {
            HttpURLConnection connection = (HttpURLConnection) URI.create(ZIPKIN_URL + "/health").toURL().openConnection();
            connection.setConnectTimeout(1000);
            return connection.getResponseCode() == 200;
        } catch (Exception ex) {
            return false;
        }
    }

    @Test
    void testBookingEventMetricIncreases() {
        double before = sentBookingEvents();

        postBooking(createMember(true), createTraining(10)).then().statusCode(201);

        assertThat(sentBookingEvents()).isGreaterThanOrEqualTo(before + 1);
    }

    @Test
    void testBookingTraceContainsAllServices() {
        // lokalno Zipkin ne mora da radi: tada se test preskace (u CI-ju uvek radi)
        assumeTrue(zipkinIsRunning(), "Zipkin is not running on " + ZIPKIN_URL);

        long memberId = createMember(true);
        postBooking(memberId, createTraining(10)).then().statusCode(201);

        // trace se trazi po span-u member-service-a za bas ovog clana (tag http.url = /member/{memberId})
        await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofSeconds(1)).untilAsserted(() -> {
            JsonPath traces = given().baseUri(ZIPKIN_URL)
                    .queryParam("serviceName", "member-service")
                    .queryParam("annotationQuery", "http.url=/member/" + memberId)
                    .when().get("/api/v2/traces")
                    .then().statusCode(200)
                    .extract().jsonPath();

            List<String> services = traces.getList("[0].localEndpoint.serviceName", String.class);
            assertThat(services).isNotNull();
            Set<String> uniqueServices = new HashSet<>(services);
            // jedan trace: gateway -> booking -> member, training -> RabbitMQ -> notification
            assertThat(uniqueServices).containsExactlyInAnyOrder(
                    "api-gateway", "booking-service", "member-service", "training-service", "notification-service");
        });
    }
}
