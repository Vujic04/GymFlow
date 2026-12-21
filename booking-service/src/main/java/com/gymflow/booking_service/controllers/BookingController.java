package com.gymflow.booking_service.controllers;

import com.gymflow.booking_service.models.Booking;
import com.gymflow.booking_service.models.BookingRequest;
import com.gymflow.booking_service.services.BookingDetailsService;
import com.gymflow.booking_service.services.BookingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.util.List;

@RestController
@RequestMapping("/booking")
public class BookingController {

    private static final Logger log = LoggerFactory.getLogger(BookingController.class);

    @Autowired
    private BookingService bookingService;

    @Autowired
    private BookingDetailsService bookingDetailsService;

    @GetMapping
    public ResponseEntity getAllBookings() {
        try {
            List<Booking> bookings = bookingService.getAllBookings();
            return ResponseEntity.ok(bookings);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/{bookingId}")
    public ResponseEntity getBookingById(@PathVariable("bookingId") Long id) {
        try {
            Booking booking = bookingService.getBookingById(id);
            return ResponseEntity.ok(booking);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    // Reaktivni endpoint: podaci o clanu i treningu se dohvataju paralelno preko WebClient-a
    @GetMapping("/{bookingId}/details")
    public Mono<ResponseEntity> getBookingDetails(@PathVariable("bookingId") Long id) {
        return bookingDetailsService.getBookingDetails(id)
                .map(details -> new ResponseEntity(details, HttpStatus.OK))
                .onErrorResume(ex -> {
                    if (ex instanceof ResponseStatusException statusEx)
                        return Mono.just(new ResponseEntity(statusEx.getReason(), statusEx.getStatusCode()));
                    return Mono.just(new ResponseEntity(ex.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR));
                });
    }

    @PostMapping
    public ResponseEntity createBooking(@RequestBody BookingRequest request) {
        try {
            Booking createdBooking = bookingService.createBooking(request.toBooking());
            return new ResponseEntity(createdBooking, HttpStatus.CREATED);
        } catch (Exception ex) {
            log.warn("Cannot create booking: {}", ex.getMessage());
            return new ResponseEntity(ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @PutMapping("/{bookingId}/cancel")
    public ResponseEntity cancelBooking(@PathVariable("bookingId") Long id) {
        try {
            Booking cancelledBooking = bookingService.cancelBooking(id);
            return ResponseEntity.ok(cancelledBooking);
        } catch (Exception ex) {
            log.warn("Cannot cancel booking: {}", ex.getMessage());
            return new ResponseEntity(ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @DeleteMapping("/{bookingId}")
    public ResponseEntity deleteBooking(@PathVariable("bookingId") Long id) {
        try {
            bookingService.deleteBooking(id);
            return ResponseEntity.ok("Successfully deleted booking!");
        } catch (Exception ex) {
            log.warn("Cannot delete booking: {}", ex.getMessage());
            return new ResponseEntity(ex.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/member/{memberId}")
    public ResponseEntity getBookingsByMember(@PathVariable("memberId") Long memberId) {
        try {
            List<Booking> bookings = bookingService.getBookingsByMember(memberId);
            return ResponseEntity.ok(bookings);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/training/{trainingId}")
    public ResponseEntity getBookingsByTraining(@PathVariable("trainingId") Long trainingId) {
        try {
            List<Booking> bookings = bookingService.getBookingsByTraining(trainingId);
            return ResponseEntity.ok(bookings);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
