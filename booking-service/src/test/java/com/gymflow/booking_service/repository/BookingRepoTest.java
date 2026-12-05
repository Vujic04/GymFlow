package com.gymflow.booking_service.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import com.gymflow.booking_service.models.Booking;
import com.gymflow.booking_service.repositories.BookingRepository;

@DataJpaTest
@ActiveProfiles("test")
public class BookingRepoTest {

    @Autowired
    private BookingRepository repo;

    @Test
    public void testFindByMemberId() {
        repo.save(new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));
        repo.save(new Booking(1L, 4L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));
        repo.save(new Booking(2L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));

        List<Booking> found = repo.findByMemberId(1L);

        assertEquals(2, found.size());
    }

    @Test
    public void testCountByTrainingIdAndStatus() {
        repo.save(new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));
        repo.save(new Booking(2L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));
        repo.save(new Booking(3L, 3L, LocalDateTime.now(), Booking.STATUS_CANCELLED));
        repo.save(new Booking(4L, 5L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));

        long confirmed = repo.countByTrainingIdAndStatus(3L, Booking.STATUS_CONFIRMED);

        assertEquals(2, confirmed, "Cancelled bookings and other trainings should not be counted!");
    }

    @Test
    public void testExistsByMemberIdAndTrainingIdAndStatus() {
        repo.save(new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));
        repo.save(new Booking(2L, 3L, LocalDateTime.now(), Booking.STATUS_CANCELLED));

        assertTrue(repo.existsByMemberIdAndTrainingIdAndStatus(1L, 3L, Booking.STATUS_CONFIRMED));
        assertFalse(repo.existsByMemberIdAndTrainingIdAndStatus(2L, 3L, Booking.STATUS_CONFIRMED));
    }

    @Test
    public void testSave() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 5, 10, 15);
        Booking b1 = new Booking(1L, 3L, now, Booking.STATUS_CONFIRMED);
        repo.save(b1);
        Long savedBookingId = b1.getBookingId();
        Booking booking = repo.findById(savedBookingId).orElseThrow();

        assertEquals(savedBookingId, booking.getBookingId());
        assertEquals(1L, booking.getMemberId());
        assertEquals(3L, booking.getTrainingId());
        assertEquals(now, booking.getBookingDate());
        assertEquals(Booking.STATUS_CONFIRMED, booking.getStatus());
    }
}
