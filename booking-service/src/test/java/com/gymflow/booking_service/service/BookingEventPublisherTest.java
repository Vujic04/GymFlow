package com.gymflow.booking_service.service;

import com.gymflow.booking_service.models.Booking;
import com.gymflow.booking_service.services.BookingEventPublisher;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.ConnectException;
import java.time.LocalDateTime;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
public class BookingEventPublisherTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @InjectMocks
    private BookingEventPublisher bookingEventPublisher;

    private SimpleMeterRegistry meterRegistry;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(bookingEventPublisher, "exchangeName", "booking-exchange");
        ReflectionTestUtils.setField(bookingEventPublisher, "createdRoutingKey", "booking.created");
        ReflectionTestUtils.setField(bookingEventPublisher, "cancelledRoutingKey", "booking.cancelled");
        meterRegistry = new SimpleMeterRegistry();
        ReflectionTestUtils.setField(bookingEventPublisher, "meterRegistry", meterRegistry);
    }

    private Booking booking(String status) {
        Booking booking = new Booking(1L, 3L, LocalDateTime.now(), status);
        booking.setBookingId(5L);
        return booking;
    }

    @Test
    public void testPublishBookingCreated() {
        bookingEventPublisher.publishBookingCreated(booking(Booking.STATUS_CONFIRMED));

        ArgumentCaptor<Object> message = ArgumentCaptor.forClass(Object.class);
        verify(rabbitTemplate).convertAndSend(eq("booking-exchange"), eq("booking.created"), message.capture());

        Map event = (Map) message.getValue();
        assertEquals("BOOKING_CREATED", event.get("event"));
        assertEquals(5L, event.get("bookingId"));
        assertEquals(1L, event.get("memberId"));
        assertEquals(3L, event.get("trainingId"));
        assertEquals("CONFIRMED", event.get("status"));
    }

    @Test
    public void testPublishBookingCancelled() {
        bookingEventPublisher.publishBookingCancelled(booking(Booking.STATUS_CANCELLED));

        ArgumentCaptor<Object> message = ArgumentCaptor.forClass(Object.class);
        verify(rabbitTemplate).convertAndSend(eq("booking-exchange"), eq("booking.cancelled"), message.capture());

        Map event = (Map) message.getValue();
        assertEquals("BOOKING_CANCELLED", event.get("event"));
        assertEquals("CANCELLED", event.get("status"));
    }

    @Test
    public void testPublishWhenRabbitMqIsDown() {
        doThrow(new AmqpConnectException(new ConnectException("Connection refused")))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class));

        // greska pri slanju se samo loguje, ne prosledjuje se dalje
        assertDoesNotThrow(() -> bookingEventPublisher.publishBookingCreated(booking(Booking.STATUS_CONFIRMED)));
    }

    private double eventCount(String event, String result) {
        return meterRegistry.counter(BookingEventPublisher.METRIC_NAME, "event", event, "result", result).count();
    }

    @Test
    public void testSentEventIsCounted() {
        bookingEventPublisher.publishBookingCreated(booking(Booking.STATUS_CONFIRMED));
        bookingEventPublisher.publishBookingCancelled(booking(Booking.STATUS_CANCELLED));

        assertEquals(1.0, eventCount("BOOKING_CREATED", "sent"));
        assertEquals(1.0, eventCount("BOOKING_CANCELLED", "sent"));
        assertEquals(0.0, eventCount("BOOKING_CREATED", "failed"));
    }

    @Test
    public void testFailedEventIsCounted() {
        doThrow(new AmqpConnectException(new ConnectException("Connection refused")))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class));

        bookingEventPublisher.publishBookingCreated(booking(Booking.STATUS_CONFIRMED));

        assertEquals(1.0, eventCount("BOOKING_CREATED", "failed"));
        assertEquals(0.0, eventCount("BOOKING_CREATED", "sent"));
    }
}
