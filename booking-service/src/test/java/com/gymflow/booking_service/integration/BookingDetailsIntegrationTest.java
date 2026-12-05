package com.gymflow.booking_service.integration;

import com.gymflow.booking_service.models.Booking;
import com.gymflow.booking_service.repositories.BookingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.net.ConnectException;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookingDetailsIntegrationTest {

    // Lazni odgovori member-service i training-service: putanja zahteva -> odgovor
    private static final Map<String, Mono<ClientResponse>> RESPONSES = new ConcurrentHashMap<>();

    @TestConfiguration
    static class TestWebClientConfig {
        // WebClient u testu ne salje prave HTTP zahteve, nego vraca odgovore iz mape RESPONSES
        @Bean
        @Primary
        WebClient.Builder testWebClientBuilder() {
            return WebClient.builder()
                    .exchangeFunction(request -> RESPONSES.getOrDefault(
                            request.url().getPath(),
                            Mono.error(new ConnectException("Connection refused"))));
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private BookingRepository bookingRepository;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAll();
        RESPONSES.clear();
    }

    private Mono<ClientResponse> ok(String json) {
        return Mono.just(ClientResponse.create(HttpStatus.OK)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(json)
                .build());
    }

    private Booking saveBooking() {
        return bookingRepository.save(new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));
    }

    // Endpoint vraca Mono, pa je odgovor asinhron: prvo se proveri da je obrada pocela, pa se preuzme rezultat
    private MvcResult startRequest(Long bookingId) throws Exception {
        return mockMvc.perform(get("/booking/{bookingId}/details", bookingId))
                .andExpect(request().asyncStarted())
                .andReturn();
    }

    @Test
    void testGetBookingDetails() throws Exception {
        Booking booking = saveBooking();
        RESPONSES.put("/member/1", ok("{\"memberId\":1,\"firstName\":\"Marko\",\"active\":true}"));
        RESPONSES.put("/training/3", ok("{\"trainingId\":3,\"name\":\"Yoga\",\"capacity\":15}"));

        mockMvc.perform(asyncDispatch(startRequest(booking.getBookingId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.booking.bookingId").value(booking.getBookingId()))
                .andExpect(jsonPath("$.member.firstName").value("Marko"))
                .andExpect(jsonPath("$.training.name").value("Yoga"));
    }

    @Test
    void testGetBookingDetailsBookingNotFound() throws Exception {
        mockMvc.perform(asyncDispatch(startRequest(999L)))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Cannot find booking with this ID!"));
    }

    @Test
    void testGetBookingDetailsTrainingNotFound() throws Exception {
        Booking booking = saveBooking();
        RESPONSES.put("/member/1", ok("{\"memberId\":1,\"firstName\":\"Marko\",\"active\":true}"));
        RESPONSES.put("/training/3", Mono.just(ClientResponse.create(HttpStatus.NOT_FOUND).build()));

        mockMvc.perform(asyncDispatch(startRequest(booking.getBookingId())))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Training does not exist!"));
    }

    @Test
    void testGetBookingDetailsMemberServiceUnavailable() throws Exception {
        Booking booking = saveBooking();
        // za /member/1 nema odgovora -> "Connection refused"
        RESPONSES.put("/training/3", ok("{\"trainingId\":3,\"name\":\"Yoga\",\"capacity\":15}"));

        mockMvc.perform(asyncDispatch(startRequest(booking.getBookingId())))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string("Member service is unavailable!"));
    }
}
