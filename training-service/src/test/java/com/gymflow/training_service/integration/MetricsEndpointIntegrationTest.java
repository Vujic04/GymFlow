package com.gymflow.training_service.integration;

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

    @Test
    void testRequestMetricsAreExposed() throws Exception {
        mockMvc.perform(get("/training")).andExpect(status().isOk());

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                // broj zahteva i trajanje (throughput i latency), sa oznakom servisa
                .andExpect(content().string(containsString("http_server_requests_seconds_count{application=\"training-service\"")))
                .andExpect(content().string(containsString("uri=\"/training\"")))
                // histogram trajanja (za p95 latency)
                .andExpect(content().string(containsString("http_server_requests_seconds_bucket{application=\"training-service\"")));
    }

    @Test
    void testErrorResponsesAreCounted() throws Exception {
        mockMvc.perform(get("/training/999")).andExpect(status().isNotFound());

        // greske se vide po statusu (error rate)
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("status=\"404\"")));
    }
}
