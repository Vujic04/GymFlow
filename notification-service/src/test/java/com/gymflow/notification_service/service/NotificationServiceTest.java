package com.gymflow.notification_service.service;

import com.gymflow.notification_service.models.Notification;
import com.gymflow.notification_service.repositories.NotificationRepository;
import com.gymflow.notification_service.services.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.any;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
public class NotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @InjectMocks
    private NotificationService notificationService;

    // Poruka kakvu salje booking-service (brojevi iz JSON-a stizu kao Integer)
    private Map<String, Object> event(String eventType) {
        Map<String, Object> event = new HashMap<>();
        event.put("event", eventType);
        event.put("bookingId", 5);
        event.put("memberId", 1);
        event.put("trainingId", 3);
        event.put("status", "CONFIRMED");
        return event;
    }

    @Test
    public void testCreateFromBookingCreatedEvent() throws Exception {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Notification result = notificationService.createFromBookingEvent(event(NotificationService.BOOKING_CREATED));

        assertEquals(5L, result.getBookingId());
        assertEquals(1L, result.getMemberId());
        assertEquals(3L, result.getTrainingId());
        assertEquals(NotificationService.BOOKING_CREATED, result.getEventType());
        assertEquals("Member 1 booked training 3 (booking 5).", result.getMessage());
        assertNotNull(result.getCreatedAt());
        verify(notificationRepository, times(1)).save(any(Notification.class));
    }

    @Test
    public void testCreateFromBookingCancelledEvent() throws Exception {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Notification result = notificationService.createFromBookingEvent(event(NotificationService.BOOKING_CANCELLED));

        assertEquals(NotificationService.BOOKING_CANCELLED, result.getEventType());
        assertEquals("Member 1 cancelled booking 5 for training 3.", result.getMessage());
    }

    @Test
    public void testCreateFromUnknownEvent() {
        Exception ex = assertThrows(Exception.class,
                () -> notificationService.createFromBookingEvent(event("BOOKING_DELETED")));

        assertEquals("Unknown event type: BOOKING_DELETED", ex.getMessage());
        verify(notificationRepository, never()).save(any(Notification.class));
    }

    @Test
    public void testCreateFromEventMissingIds() {
        Map<String, Object> event = event(NotificationService.BOOKING_CREATED);
        event.remove("memberId");

        Exception ex = assertThrows(Exception.class, () -> notificationService.createFromBookingEvent(event));

        assertEquals("Event is missing booking, member or training ID!", ex.getMessage());
        verify(notificationRepository, never()).save(any(Notification.class));
    }

    @Test
    public void testCreateFromEmptyEvent() {
        Exception ex = assertThrows(Exception.class, () -> notificationService.createFromBookingEvent(null));

        assertEquals("Event is empty!", ex.getMessage());
    }

    @Test
    public void testGetAllNotifications() {
        List<Notification> notifications = Arrays.asList(
                new Notification(5L, 1L, 3L, NotificationService.BOOKING_CREATED, "msg 1", LocalDateTime.now()),
                new Notification(6L, 2L, 3L, NotificationService.BOOKING_CREATED, "msg 2", LocalDateTime.now())
        );

        when(notificationRepository.findAllByOrderByCreatedAtDesc()).thenReturn(notifications);

        List<Notification> result = notificationService.getAllNotifications();

        assertEquals(2, result.size());
    }

    @Test
    public void testGetNotificationById() throws Exception {
        Notification notification = new Notification(5L, 1L, 3L, NotificationService.BOOKING_CREATED, "msg", LocalDateTime.now());
        notification.setNotificationId(10L);

        when(notificationRepository.findById(10L)).thenReturn(Optional.of(notification));

        Notification result = notificationService.getNotificationById(10L);

        assertEquals(5L, result.getBookingId());
    }

    @Test
    public void testGetNotificationByIdNotFound() {
        when(notificationRepository.findById(99L)).thenReturn(Optional.empty());

        Exception ex = assertThrows(Exception.class, () -> notificationService.getNotificationById(99L));

        assertEquals("Cannot find notification with this ID!", ex.getMessage());
    }

    @Test
    public void testDeleteNotification() throws Exception {
        when(notificationRepository.existsById(10L)).thenReturn(true);

        notificationService.deleteNotification(10L);

        verify(notificationRepository, times(1)).deleteById(10L);
    }

    @Test
    public void testDeleteNotificationNotFound() {
        when(notificationRepository.existsById(10L)).thenReturn(false);

        assertThrows(Exception.class, () -> notificationService.deleteNotification(10L));
        verify(notificationRepository, never()).deleteById(10L);
    }

    @Test
    public void testGetNotificationsByMember() {
        List<Notification> notifications = Arrays.asList(
                new Notification(5L, 1L, 3L, NotificationService.BOOKING_CREATED, "msg", LocalDateTime.now())
        );

        when(notificationRepository.findByMemberIdOrderByCreatedAtDesc(1L)).thenReturn(notifications);

        List<Notification> result = notificationService.getNotificationsByMember(1L);

        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).getMemberId());
    }
}
