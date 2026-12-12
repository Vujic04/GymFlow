package com.gymflow.notification_service.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import com.gymflow.notification_service.models.Notification;
import com.gymflow.notification_service.repositories.NotificationRepository;

@DataJpaTest
@ActiveProfiles("test")
public class NotificationRepoTest {

    private static final LocalDateTime TIME = LocalDateTime.of(2026, 12, 12, 10, 0);

    @Autowired
    private NotificationRepository repo;

    @Test
    public void testFindAllOrderedByNewestFirst() {
        repo.save(new Notification(1L, 1L, 3L, "BOOKING_CREATED", "older", TIME));
        repo.save(new Notification(2L, 2L, 3L, "BOOKING_CREATED", "newest", TIME.plusMinutes(10)));
        repo.save(new Notification(3L, 3L, 3L, "BOOKING_CREATED", "middle", TIME.plusMinutes(5)));

        List<Notification> found = repo.findAllByOrderByCreatedAtDesc();

        assertEquals(3, found.size());
        assertEquals("newest", found.get(0).getMessage());
        assertEquals("middle", found.get(1).getMessage());
        assertEquals("older", found.get(2).getMessage());
    }

    @Test
    public void testFindByMemberId() {
        repo.save(new Notification(1L, 1L, 3L, "BOOKING_CREATED", "member 1 first", TIME));
        repo.save(new Notification(2L, 1L, 4L, "BOOKING_CREATED", "member 1 second", TIME.plusMinutes(1)));
        repo.save(new Notification(3L, 2L, 3L, "BOOKING_CREATED", "member 2", TIME));

        List<Notification> found = repo.findByMemberIdOrderByCreatedAtDesc(1L);

        assertEquals(2, found.size());
        assertEquals("member 1 second", found.get(0).getMessage());
    }

    @Test
    public void testSave() {
        Notification n1 = new Notification(5L, 1L, 3L, "BOOKING_CANCELLED", "cancelled", TIME);
        repo.save(n1);
        Long savedId = n1.getNotificationId();
        Notification notification = repo.findById(savedId).orElseThrow();

        assertEquals(savedId, notification.getNotificationId());
        assertEquals(5L, notification.getBookingId());
        assertEquals("BOOKING_CANCELLED", notification.getEventType());
        assertEquals(TIME, notification.getCreatedAt());
    }
}
