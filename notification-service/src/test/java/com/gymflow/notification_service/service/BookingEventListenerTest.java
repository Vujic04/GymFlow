package com.gymflow.notification_service.service;

import com.gymflow.notification_service.models.Notification;
import com.gymflow.notification_service.services.BookingEventListener;
import com.gymflow.notification_service.services.NotificationService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
public class BookingEventListenerTest {

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private BookingEventListener bookingEventListener;

    private SimpleMeterRegistry meterRegistry;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        ReflectionTestUtils.setField(bookingEventListener, "meterRegistry", meterRegistry);
    }

    private double notificationCount(String event, String result) {
        return meterRegistry.counter(BookingEventListener.METRIC_NAME, "event", event, "result", result).count();
    }

    @Test
    public void testHandleBookingEventCallsService() throws Exception {
        Map<String, Object> event = Map.of("event", "BOOKING_CREATED", "bookingId", 5, "memberId", 1, "trainingId", 3);
        Notification notification = new Notification(5L, 1L, 3L, "BOOKING_CREATED",
                "Member 1 booked training 3 (booking 5).", LocalDateTime.now());

        when(notificationService.createFromBookingEvent(event)).thenReturn(notification);

        bookingEventListener.handleBookingEvent(event);

        verify(notificationService, times(1)).createFromBookingEvent(event);
    }

    @Test
    public void testHandleInvalidEventIsRejected() throws Exception {
        Map<String, Object> event = Map.of("event", "UNKNOWN");

        when(notificationService.createFromBookingEvent(event))
                .thenThrow(new Exception("Event is missing booking, member or training ID!"));

        // poruka mora biti odbacena (ne vraca se u red)
        AmqpRejectAndDontRequeueException ex = assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> bookingEventListener.handleBookingEvent(event));

        assertEquals("Event is missing booking, member or training ID!", ex.getMessage());
    }

    @Test
    public void testCreatedNotificationIsCounted() throws Exception {
        Map<String, Object> event = Map.of("event", "BOOKING_CREATED", "bookingId", 5, "memberId", 1, "trainingId", 3);
        when(notificationService.createFromBookingEvent(event)).thenReturn(
                new Notification(5L, 1L, 3L, "BOOKING_CREATED", "msg", LocalDateTime.now()));

        bookingEventListener.handleBookingEvent(event);

        assertEquals(1.0, notificationCount("BOOKING_CREATED", "created"));
        assertEquals(0.0, notificationCount("BOOKING_CREATED", "rejected"));
    }

    @Test
    public void testRejectedEventIsCounted() throws Exception {
        Map<String, Object> event = Map.of("bookingId", 5);
        when(notificationService.createFromBookingEvent(event)).thenThrow(new Exception("Unknown event type: null"));

        assertThrows(AmqpRejectAndDontRequeueException.class, () -> bookingEventListener.handleBookingEvent(event));

        // poruka bez polja "event" broji se kao UNKNOWN
        assertEquals(1.0, notificationCount("UNKNOWN", "rejected"));
    }
}
