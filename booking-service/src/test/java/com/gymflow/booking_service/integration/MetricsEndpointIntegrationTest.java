package com.gymflow.booking_service.integration;

import com.gymflow.booking_service.models.Booking;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.RestTemplate;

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
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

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
    private ObjectMapper objectMapper;

    @MockitoBean
    private RestTemplate restTemplate;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    @Test
    void testRequestMetricsAreExposed() throws Exception {
        mockMvc.perform(get("/booking")).andExpect(status().isOk());

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                // broj zahteva i trajanje (throughput i latency), sa oznakom servisa
                .andExpect(content().string(containsString("http_server_requests_seconds_count{application=\"booking-service\"")))
                .andExpect(content().string(containsString("uri=\"/booking\"")))
                // histogram trajanja (za p95 latency)
                .andExpect(content().string(containsString("http_server_requests_seconds_bucket{application=\"booking-service\"")));
    }

    @Test
    void testErrorResponsesAreCounted() throws Exception {
        mockMvc.perform(get("/booking/999")).andExpect(status().isNotFound());

        // greske se vide po statusu (error rate)
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("status=\"404\"")));
    }

    @Test
    void testBookingEventMetricIsExposed() throws Exception {
        when(restTemplate.getForObject("http://member-service-test/member/1", Map.class))
                .thenReturn(Map.of("memberId", 1L, "active", true));
        when(restTemplate.getForObject("http://training-service-test/training/3", Map.class))
                .thenReturn(Map.of("trainingId", 3L, "capacity", 15));

        mockMvc.perform(post("/booking")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Booking(1L, 3L))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "gymflow_booking_events_total{application=\"booking-service\",event=\"BOOKING_CREATED\",result=\"sent\"}")));
    }
}
