package com.gymflow.notification_service.services;

import com.gymflow.notification_service.models.Notification;
import com.gymflow.notification_service.repositories.NotificationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class NotificationService {

    public static final String BOOKING_CREATED = "BOOKING_CREATED";
    public static final String BOOKING_CANCELLED = "BOOKING_CANCELLED";

    @Autowired
    private NotificationRepository notificationRepository;

    public List<Notification> getAllNotifications() {
        return notificationRepository.findAllByOrderByCreatedAtDesc();
    }

    public Notification getNotificationById(Long notificationId) throws Exception {
        if (notificationId == null || notificationId < 0)
            throw new Exception("Invalid ID!");
        return notificationRepository.findById(notificationId)
                .orElseThrow(() -> new Exception("Cannot find notification with this ID!"));
    }

    public List<Notification> getNotificationsByMember(Long memberId) {
        return notificationRepository.findByMemberIdOrderByCreatedAtDesc(memberId);
    }

    public void deleteNotification(Long notificationId) throws Exception {
        if (notificationId == null || notificationId < 0)
            throw new Exception("Invalid ID!");
        if (!notificationRepository.existsById(notificationId))
            throw new Exception("Cannot find notification with this ID!");
        notificationRepository.deleteById(notificationId);
    }

    // Pravi notifikaciju iz poruke koju je booking-service poslao preko RabbitMQ-a
    public Notification createFromBookingEvent(Map<String, Object> event) throws Exception {
        if (event == null)
            throw new Exception("Event is empty!");

        Object eventType = event.get("event");
        Long bookingId = toLong(event.get("bookingId"));
        Long memberId = toLong(event.get("memberId"));
        Long trainingId = toLong(event.get("trainingId"));

        if (bookingId == null || memberId == null || trainingId == null)
            throw new Exception("Event is missing booking, member or training ID!");

        String message;
        if (BOOKING_CREATED.equals(eventType)) {
            message = "Member " + memberId + " booked training " + trainingId + " (booking " + bookingId + ").";
        } else if (BOOKING_CANCELLED.equals(eventType)) {
            message = "Member " + memberId + " cancelled booking " + bookingId + " for training " + trainingId + ".";
        } else {
            throw new Exception("Unknown event type: " + eventType);
        }

        Notification notification = new Notification(bookingId, memberId, trainingId,
                (String) eventType, message, LocalDateTime.now());
        return notificationRepository.save(notification);
    }

    // Brojevi iz JSON-a stizu kao Integer ili Long, zato ih pretvaramo u Long
    private Long toLong(Object value) {
        if (value instanceof Number number)
            return number.longValue();
        return null;
    }
}
