package com.gymflow.notification_service.integration;

import com.gymflow.notification_service.models.Notification;
import com.gymflow.notification_service.repositories.NotificationRepository;
import com.gymflow.notification_service.services.BookingEventListener;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private NotificationRepository notificationRepository;

    // Listener pozivamo direktno, kao da je poruka stigla sa RabbitMQ-a
    @Autowired
    private BookingEventListener bookingEventListener;

    @Autowired
    private TopicExchange bookingExchange;

    @Autowired
    private Queue notificationQueue;

    @Autowired
    private Binding notificationBinding;

    @BeforeEach
    void cleanDatabase() {
        notificationRepository.deleteAll();
    }

    @Test
    void testReceivedEventIsSavedAndReturned() throws Exception {
        bookingEventListener.handleBookingEvent(
                Map.of("event", "BOOKING_CREATED", "bookingId", 5, "memberId", 1, "trainingId", 3));

        mockMvc.perform(get("/notification"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].eventType").value("BOOKING_CREATED"))
                .andExpect(jsonPath("$[0].message").value("Member 1 booked training 3 (booking 5)."));
    }

    @Test
    void testInvalidEventIsNotSaved() {
        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> bookingEventListener.handleBookingEvent(Map.of("event", "UNKNOWN", "bookingId", 5)));

        assertEquals(0, notificationRepository.count());
    }

    @Test
    void testGetNotificationById() throws Exception {
        Notification saved = notificationRepository.save(
                new Notification(5L, 1L, 3L, "BOOKING_CANCELLED", "Member 1 cancelled booking 5 for training 3.",
                        LocalDateTime.now()));

        mockMvc.perform(get("/notification/{notificationId}", saved.getNotificationId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId").value(5))
                .andExpect(jsonPath("$.eventType").value("BOOKING_CANCELLED"));
    }

    @Test
    void testGetNotificationByIdNotFound() throws Exception {
        mockMvc.perform(get("/notification/{notificationId}", 999L))
                .andExpect(status().isNotFound());
    }

    @Test
    void testGetNotificationsByMember() throws Exception {
        notificationRepository.save(new Notification(5L, 1L, 3L, "BOOKING_CREATED", "a", LocalDateTime.now()));
        notificationRepository.save(new Notification(6L, 1L, 4L, "BOOKING_CREATED", "b", LocalDateTime.now()));
        notificationRepository.save(new Notification(7L, 2L, 3L, "BOOKING_CREATED", "c", LocalDateTime.now()));

        mockMvc.perform(get("/notification/member/{memberId}", 1L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void testDeleteNotification() throws Exception {
        Notification saved = notificationRepository.save(
                new Notification(5L, 1L, 3L, "BOOKING_CREATED", "msg", LocalDateTime.now()));

        mockMvc.perform(delete("/notification/{notificationId}", saved.getNotificationId()))
                .andExpect(status().isOk());

        assertFalse(notificationRepository.existsById(saved.getNotificationId()));
    }

    @Test
    void testRabbitConfiguration() {
        assertEquals("booking-exchange", bookingExchange.getName());
        assertEquals("notification-queue", notificationQueue.getName());
        assertTrue(notificationQueue.isDurable());
        assertEquals("notification-queue", notificationBinding.getDestination());
        assertEquals("booking-exchange", notificationBinding.getExchange());
        assertEquals("booking.#", notificationBinding.getRoutingKey());
    }
}
