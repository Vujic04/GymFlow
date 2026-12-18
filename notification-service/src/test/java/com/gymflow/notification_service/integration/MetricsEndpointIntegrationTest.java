package com.gymflow.notification_service.integration;

import com.gymflow.notification_service.services.BookingEventListener;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Provera da servis izlaze metrike na /actuator/prometheus.
// Spring u testovima podrazumevano iskljucuje metrike i trace-ove; @AutoConfigureObservability ukljucuje metrike,
// a trace-ovi ostaju iskljuceni (tracing = false), pa test ne trazi Zipkin.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureObservability(tracing = false)
@ActiveProfiles("test")
class MetricsEndpointIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookingEventListener bookingEventListener;

    @Test
    void testRequestMetricsAreExposed() throws Exception {
        mockMvc.perform(get("/notification")).andExpect(status().isOk());

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                // broj zahteva i trajanje (throughput i latency), sa oznakom servisa
                .andExpect(content().string(containsString("http_server_requests_seconds_count{application=\"notification-service\"")))
                .andExpect(content().string(containsString("uri=\"/notification\"")))
                // histogram trajanja (za p95 latency)
                .andExpect(content().string(containsString("http_server_requests_seconds_bucket{application=\"notification-service\"")));
    }

    @Test
    void testErrorResponsesAreCounted() throws Exception {
        mockMvc.perform(get("/notification/999")).andExpect(status().isNotFound());

        // greske se vide po statusu (error rate)
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("status=\"404\"")));
    }

    @Test
    void testNotificationMetricIsExposed() throws Exception {
        bookingEventListener.handleBookingEvent(
                Map.of("event", "BOOKING_CREATED", "bookingId", 5, "memberId", 1, "trainingId", 3));

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "gymflow_notifications_total{application=\"notification-service\",event=\"BOOKING_CREATED\",result=\"created\"}")));
    }
}
