package com.gymflow.booking_service.services;

import com.gymflow.booking_service.models.Booking;
import com.gymflow.booking_service.repositories.BookingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
public class BookingService {

    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private RestTemplate restTemplate;

    @Autowired
    private BookingEventPublisher bookingEventPublisher;

    @Value("${member.service.url}")
    private String memberServiceUrl;

    @Value("${training.service.url}")
    private String trainingServiceUrl;

    public List<Booking> getAllBookings() {
        return bookingRepository.findAll();
    }

    public Booking getBookingById(Long bookingId) throws Exception {
        if (bookingId == null || bookingId < 0)
            throw new Exception("Invalid ID!");
        return bookingRepository.findById(bookingId)
                .orElseThrow(() -> new Exception("Cannot find booking with this ID!"));
    }

    public List<Booking> getBookingsByMember(Long memberId) {
        return bookingRepository.findByMemberId(memberId);
    }

    public List<Booking> getBookingsByTraining(Long trainingId) {
        return bookingRepository.findByTrainingId(trainingId);
    }

    public Booking createBooking(Booking newBooking) throws Exception {
        if (newBooking.getMemberId() == null || newBooking.getTrainingId() == null)
            throw new Exception("Member ID and training ID are required!");

        Map member = getMember(newBooking.getMemberId());
        if (!Boolean.TRUE.equals(member.get("active")))
            throw new Exception("Member is not active!");

        Map training = getTraining(newBooking.getTrainingId());

        if (bookingRepository.existsByMemberIdAndTrainingIdAndStatus(
                newBooking.getMemberId(), newBooking.getTrainingId(), Booking.STATUS_CONFIRMED))
            throw new Exception("Member already booked this training!");

        int capacity = ((Number) training.get("capacity")).intValue();
        long confirmedBookings = bookingRepository.countByTrainingIdAndStatus(
                newBooking.getTrainingId(), Booking.STATUS_CONFIRMED);
        if (confirmedBookings >= capacity)
            throw new Exception("Training is full!");

        newBooking.setBookingDate(LocalDateTime.now());
        newBooking.setStatus(Booking.STATUS_CONFIRMED);
        Booking result = bookingRepository.save(newBooking);
        if (result == null) throw new Exception("Cannot save this booking!");
        log.info("Created booking {} for member {} and training {}", result.getBookingId(), result.getMemberId(), result.getTrainingId());
        bookingEventPublisher.publishBookingCreated(result);
        return result;
    }

    public Booking cancelBooking(Long bookingId) throws Exception {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new Exception("Cannot find booking with this ID!"));
        if (Booking.STATUS_CANCELLED.equals(booking.getStatus()))
            throw new Exception("Booking is already cancelled!");
        booking.setStatus(Booking.STATUS_CANCELLED);
        Booking result = bookingRepository.save(booking);
        log.info("Cancelled booking {}", bookingId);
        bookingEventPublisher.publishBookingCancelled(result);
        return result;
    }

    public void deleteBooking(Long bookingId) throws Exception {
        if (bookingId == null || bookingId < 0)
            throw new Exception("Invalid ID!");
        if (!bookingRepository.existsById(bookingId))
            throw new Exception("Cannot find booking with this ID!");
        bookingRepository.deleteById(bookingId);
        log.info("Deleted booking {}", bookingId);
    }

    private Map getMember(Long memberId) throws Exception {
        Map member;
        try {
            member = restTemplate.getForObject(memberServiceUrl + "/member/" + memberId, Map.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new Exception("Member does not exist!");
        } catch (RestClientException ex) {
            throw new Exception("Member service is unavailable!");
        }
        if (member == null) throw new Exception("Member does not exist!");
        return member;
    }

    private Map getTraining(Long trainingId) throws Exception {
        Map training;
        try {
            training = restTemplate.getForObject(trainingServiceUrl + "/training/" + trainingId, Map.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw new Exception("Training does not exist!");
        } catch (RestClientException ex) {
            throw new Exception("Training service is unavailable!");
        }
        if (training == null) throw new Exception("Training does not exist!");
        return training;
    }
}
