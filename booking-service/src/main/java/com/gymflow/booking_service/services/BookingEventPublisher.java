package com.gymflow.booking_service.services;

import com.gymflow.booking_service.models.Booking;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

// Salje poruke o rezervacijama na RabbitMQ (prima ih notification-service)
@Service
public class BookingEventPublisher {

    public static final String BOOKING_CREATED = "BOOKING_CREATED";
    public static final String BOOKING_CANCELLED = "BOOKING_CANCELLED";

    private static final Logger log = LoggerFactory.getLogger(BookingEventPublisher.class);

    // Sopstvena metrika: gymflow_booking_events_total{event="BOOKING_CREATED", result="sent" ili "failed"}
    public static final String METRIC_NAME = "gymflow.booking.events";

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private MeterRegistry meterRegistry;

    @Value("${gymflow.rabbitmq.exchange}")
    private String exchangeName;

    @Value("${gymflow.rabbitmq.routing-key.created}")
    private String createdRoutingKey;

    @Value("${gymflow.rabbitmq.routing-key.cancelled}")
    private String cancelledRoutingKey;

    public void publishBookingCreated(Booking booking) {
        publish(createdRoutingKey, BOOKING_CREATED, booking);
    }

    public void publishBookingCancelled(Booking booking) {
        publish(cancelledRoutingKey, BOOKING_CANCELLED, booking);
    }

    // Greska pri slanju ne obara rezervaciju: samo se zapise u log
    private void publish(String routingKey, String eventType, Booking booking) {
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("event", eventType);
        event.put("bookingId", booking.getBookingId());
        event.put("memberId", booking.getMemberId());
        event.put("trainingId", booking.getTrainingId());
        event.put("status", booking.getStatus());

        try {
            rabbitTemplate.convertAndSend(exchangeName, routingKey, event);
            log.info("Sent booking event to {} with routing key {}: {}", exchangeName, routingKey, event);
            meterRegistry.counter(METRIC_NAME, "event", eventType, "result", "sent").increment();
        } catch (Exception ex) {
            log.error("Cannot send booking event {}: {}", event, ex.getMessage());
            meterRegistry.counter(METRIC_NAME, "event", eventType, "result", "failed").increment();
        }
    }
}
