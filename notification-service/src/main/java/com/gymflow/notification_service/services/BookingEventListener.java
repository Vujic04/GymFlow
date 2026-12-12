package com.gymflow.notification_service.services;

import com.gymflow.notification_service.models.Notification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Map;

// Prima poruke o rezervacijama sa RabbitMQ-a i prosledjuje ih NotificationService-u
@Service
public class BookingEventListener {

    private static final Logger log = LoggerFactory.getLogger(BookingEventListener.class);

    @Autowired
    private NotificationService notificationService;

    @RabbitListener(queues = "${gymflow.rabbitmq.queue}")
    public void handleBookingEvent(Map<String, Object> event) {
        log.info("Received booking event: {}", event);
        try {
            Notification notification = notificationService.createFromBookingEvent(event);
            log.info("Created notification {}: {}", notification.getNotificationId(), notification.getMessage());
        } catch (Exception ex) {
            log.error("Cannot process booking event {}: {}", event, ex.getMessage());
            // poruka se odbacuje i ne vraca se u red
            throw new AmqpRejectAndDontRequeueException(ex.getMessage(), ex);
        }
    }
}
