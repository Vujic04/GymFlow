package com.gymflow.booking_service.service;

import com.gymflow.booking_service.models.Booking;
import com.gymflow.booking_service.repositories.BookingRepository;
import com.gymflow.booking_service.services.BookingDetailsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.net.ConnectException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
public class BookingDetailsServiceTest {

    private static final String MEMBER_URL = "http://member-service";
    private static final String TRAINING_URL = "http://training-service";

    private static final String MEMBER_JSON =
            "{\"memberId\":1,\"firstName\":\"Marko\",\"lastName\":\"Markovic\",\"active\":true}";
    private static final String TRAINING_JSON =
            "{\"trainingId\":3,\"name\":\"Yoga\",\"trainerName\":\"Jovana Petrovic\",\"capacity\":15}";

    @Mock
    private BookingRepository bookingRepository;

    @InjectMocks
    private BookingDetailsService bookingDetailsService;

    // Lazni odgovori "servisa": putanja zahteva -> odgovor
    private final Map<String, Mono<ClientResponse>> responses = new HashMap<>();

    @BeforeEach
    void setUp() {
        // WebClient ne salje prave HTTP zahteve, nego vraca odgovore iz mape "responses"
        WebClient.Builder testBuilder = WebClient.builder()
                .exchangeFunction(request -> responses.getOrDefault(
                        request.url().getPath(),
                        Mono.error(new ConnectException("Connection refused"))));

        ReflectionTestUtils.setField(bookingDetailsService, "webClientBuilder", testBuilder);
        ReflectionTestUtils.setField(bookingDetailsService, "memberServiceUrl", MEMBER_URL);
        ReflectionTestUtils.setField(bookingDetailsService, "trainingServiceUrl", TRAINING_URL);
        ReflectionTestUtils.setField(bookingDetailsService, "timeoutMs", 3000L);
    }

    private Mono<ClientResponse> ok(String json) {
        return Mono.just(ClientResponse.create(HttpStatus.OK)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(json)
                .build());
    }

    private Mono<ClientResponse> notFound() {
        return Mono.just(ClientResponse.create(HttpStatus.NOT_FOUND).build());
    }

    private void mockBooking() {
        Booking booking = new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED);
        booking.setBookingId(5L);
        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
    }

    private boolean isError(Throwable ex, HttpStatus status, String message) {
        return ex instanceof ResponseStatusException statusEx
                && statusEx.getStatusCode() == status
                && message.equals(statusEx.getReason());
    }

    @Test
    public void testGetBookingDetails() {
        mockBooking();
        responses.put("/member/1", ok(MEMBER_JSON));
        responses.put("/training/3", ok(TRAINING_JSON));

        StepVerifier.create(bookingDetailsService.getBookingDetails(5L))
                .assertNext(details -> {
                    Booking booking = (Booking) details.get("booking");
                    Map member = (Map) details.get("member");
                    Map training = (Map) details.get("training");

                    assertEquals(5L, booking.getBookingId());
                    assertEquals("Marko", member.get("firstName"));
                    assertEquals("Yoga", training.get("name"));
                })
                .verifyComplete();
    }

    @Test
    public void testGetBookingDetailsBookingNotFound() {
        when(bookingRepository.findById(99L)).thenReturn(Optional.empty());

        StepVerifier.create(bookingDetailsService.getBookingDetails(99L))
                .expectErrorMatches(ex -> isError(ex, HttpStatus.NOT_FOUND, "Cannot find booking with this ID!"))
                .verify();
    }

    @Test
    public void testGetBookingDetailsMemberNotFound() {
        mockBooking();
        responses.put("/member/1", notFound());
        responses.put("/training/3", ok(TRAINING_JSON));

        StepVerifier.create(bookingDetailsService.getBookingDetails(5L))
                .expectErrorMatches(ex -> isError(ex, HttpStatus.NOT_FOUND, "Member does not exist!"))
                .verify();
    }

    @Test
    public void testGetBookingDetailsTrainingNotFound() {
        mockBooking();
        responses.put("/member/1", ok(MEMBER_JSON));
        responses.put("/training/3", notFound());

        StepVerifier.create(bookingDetailsService.getBookingDetails(5L))
                .expectErrorMatches(ex -> isError(ex, HttpStatus.NOT_FOUND, "Training does not exist!"))
                .verify();
    }

    @Test
    public void testGetBookingDetailsMemberServiceUnavailable() {
        mockBooking();
        // za /member/1 nema odgovora -> "Connection refused"
        responses.put("/training/3", ok(TRAINING_JSON));

        StepVerifier.create(bookingDetailsService.getBookingDetails(5L))
                .expectErrorMatches(ex -> isError(ex, HttpStatus.SERVICE_UNAVAILABLE, "Member service is unavailable!"))
                .verify();
    }

    @Test
    public void testGetBookingDetailsTrainingServiceTimeout() {
        ReflectionTestUtils.setField(bookingDetailsService, "timeoutMs", 200L);
        mockBooking();
        responses.put("/member/1", ok(MEMBER_JSON));
        // training-service odgovara tek posle 2 sekunde, a timeout je 200 ms
        responses.put("/training/3", Mono.delay(Duration.ofSeconds(2)).then(ok(TRAINING_JSON)));

        StepVerifier.create(bookingDetailsService.getBookingDetails(5L))
                .expectErrorMatches(ex -> isError(ex, HttpStatus.SERVICE_UNAVAILABLE, "Training service is unavailable!"))
                .verify(Duration.ofSeconds(1));
    }

    @Test
    public void testServicesAreCalledInParallel() {
        mockBooking();
        // svaki servis odgovara posle 500 ms
        responses.put("/member/1", Mono.delay(Duration.ofMillis(500)).then(ok(MEMBER_JSON)));
        responses.put("/training/3", Mono.delay(Duration.ofMillis(500)).then(ok(TRAINING_JSON)));

        Duration duration = StepVerifier.create(bookingDetailsService.getBookingDetails(5L))
                .expectNextCount(1)
                .verifyComplete();

        // redom bi trajalo ~1000 ms, paralelno ~500 ms
        assertTrue(duration.toMillis() < 900,
                "Calls should run in parallel, but took " + duration.toMillis() + " ms");
    }
}
