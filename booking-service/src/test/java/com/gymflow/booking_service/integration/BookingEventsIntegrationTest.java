package com.gymflow.booking_service.integration;

import com.gymflow.booking_service.models.Booking;
import com.gymflow.booking_service.repositories.BookingRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.client.RestTemplate;

import java.net.ConnectException;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Provera da booking-service salje poruke na RabbitMQ (RabbitTemplate je mock)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookingEventsIntegrationTest {

    // vrednosti iz application-test.properties
    private static final String MEMBER_URL = "http://member-service-test";
    private static final String TRAINING_URL = "http://training-service-test";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private BookingRepository bookingRepository;

    @MockitoBean
    private RestTemplate restTemplate;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    @BeforeEach
    void cleanDatabase() {
        bookingRepository.deleteAll();
    }

    private void mockMemberAndTraining(boolean memberActive) {
        when(restTemplate.getForObject(MEMBER_URL + "/member/1", Map.class))
                .thenReturn(Map.of("memberId", 1L, "active", memberActive));
        when(restTemplate.getForObject(TRAINING_URL + "/training/3", Map.class))
                .thenReturn(Map.of("trainingId", 3L, "capacity", 15));
    }

    private MvcResult createBooking() throws Exception {
        return mockMvc.perform(post("/booking")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Booking(1L, 3L))))
                .andReturn();
    }

    @Test
    void testCreateBookingSendsCreatedEvent() throws Exception {
        mockMemberAndTraining(true);

        MvcResult result = createBooking();
        assertEquals(201, result.getResponse().getStatus());
        Booking created = objectMapper.readValue(result.getResponse().getContentAsString(), Booking.class);

        ArgumentCaptor<Object> message = ArgumentCaptor.forClass(Object.class);
        verify(rabbitTemplate).convertAndSend(eq("booking-exchange"), eq("booking.created"), message.capture());

        Map event = (Map) message.getValue();
        assertEquals("BOOKING_CREATED", event.get("event"));
        assertEquals(created.getBookingId(), event.get("bookingId"));
        assertEquals(1L, event.get("memberId"));
        assertEquals(3L, event.get("trainingId"));
        assertEquals(Booking.STATUS_CONFIRMED, event.get("status"));
    }

    @Test
    void testCancelBookingSendsCancelledEvent() throws Exception {
        Booking existing = bookingRepository.save(
                new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));

        mockMvc.perform(put("/booking/{bookingId}/cancel", existing.getBookingId()))
                .andExpect(status().isOk());

        ArgumentCaptor<Object> message = ArgumentCaptor.forClass(Object.class);
        verify(rabbitTemplate).convertAndSend(eq("booking-exchange"), eq("booking.cancelled"), message.capture());

        Map event = (Map) message.getValue();
        assertEquals("BOOKING_CANCELLED", event.get("event"));
        assertEquals(existing.getBookingId(), event.get("bookingId"));
        assertEquals(Booking.STATUS_CANCELLED, event.get("status"));
    }

    @Test
    void testFailedBookingSendsNoEvent() throws Exception {
        mockMemberAndTraining(false);

        MvcResult result = createBooking();

        assertEquals(400, result.getResponse().getStatus());
        verify(rabbitTemplate, never()).convertAndSend(anyString(), anyString(), any(Object.class));
    }

    @Test
    void testBookingSucceedsWhenRabbitMqIsDown() throws Exception {
        mockMemberAndTraining(true);
        doThrow(new AmqpConnectException(new ConnectException("Connection refused")))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class));

        MvcResult result = createBooking();

        // rezervacija je napravljena iako poruka nije poslata
        assertEquals(201, result.getResponse().getStatus());
        assertEquals(1, bookingRepository.count());
    }
}
