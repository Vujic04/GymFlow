package com.gymflow.booking_service.service;

import com.gymflow.booking_service.models.Booking;
import com.gymflow.booking_service.repositories.BookingRepository;
import com.gymflow.booking_service.services.BookingEventPublisher;
import com.gymflow.booking_service.services.BookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.Arrays;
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
public class BookingServiceTest {

    private static final String MEMBER_URL = "http://member-service";
    private static final String TRAINING_URL = "http://training-service";

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private RestTemplate restTemplate;

    @Mock
    private BookingEventPublisher bookingEventPublisher;

    @InjectMocks
    private BookingService bookingService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(bookingService, "memberServiceUrl", MEMBER_URL);
        ReflectionTestUtils.setField(bookingService, "trainingServiceUrl", TRAINING_URL);
    }

    private HttpClientErrorException notFound() {
        return HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", HttpHeaders.EMPTY, null, null);
    }

    private void mockMember(Long memberId, boolean active) {
        when(restTemplate.getForObject(MEMBER_URL + "/member/" + memberId, Map.class))
                .thenReturn(Map.of("memberId", memberId, "active", active));
    }

    private void mockTraining(Long trainingId, int capacity) {
        when(restTemplate.getForObject(TRAINING_URL + "/training/" + trainingId, Map.class))
                .thenReturn(Map.of("trainingId", trainingId, "capacity", capacity));
    }

    @Test
    public void testGetAllBookings() {
        List<Booking> bookings = Arrays.asList(
                new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED),
                new Booking(2L, 3L, LocalDateTime.now(), Booking.STATUS_CANCELLED)
        );

        when(bookingRepository.findAll()).thenReturn(bookings);

        List<Booking> result = bookingService.getAllBookings();

        assertEquals(2, result.size());
    }

    @Test
    public void testGetBookingById() throws Exception {
        Booking booking = new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED);
        booking.setBookingId(5L);

        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));

        Booking result = bookingService.getBookingById(5L);

        assertEquals(1L, result.getMemberId());
        assertEquals(3L, result.getTrainingId());
    }

    @Test
    public void testGetBookingByIdNotFound() {
        when(bookingRepository.findById(99L)).thenReturn(Optional.empty());

        Exception ex = assertThrows(Exception.class, () -> bookingService.getBookingById(99L));

        assertEquals("Cannot find booking with this ID!", ex.getMessage());
    }

    @Test
    public void testCreateBooking() throws Exception {
        Booking newBooking = new Booking(1L, 3L);

        mockMember(1L, true);
        mockTraining(3L, 15);
        when(bookingRepository.existsByMemberIdAndTrainingIdAndStatus(1L, 3L, Booking.STATUS_CONFIRMED)).thenReturn(false);
        when(bookingRepository.countByTrainingIdAndStatus(3L, Booking.STATUS_CONFIRMED)).thenReturn(4L);
        when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Booking result = bookingService.createBooking(newBooking);

        assertEquals(Booking.STATUS_CONFIRMED, result.getStatus());
        assertNotNull(result.getBookingDate());
        verify(bookingRepository, times(1)).save(newBooking);
        verify(bookingEventPublisher, times(1)).publishBookingCreated(newBooking);
    }

    @Test
    public void testCreateBookingMissingIds() {
        Booking newBooking = new Booking(null, 3L);

        Exception ex = assertThrows(Exception.class, () -> bookingService.createBooking(newBooking));

        assertEquals("Member ID and training ID are required!", ex.getMessage());
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    public void testCreateBookingMemberNotFound() {
        Booking newBooking = new Booking(99L, 3L);

        when(restTemplate.getForObject(MEMBER_URL + "/member/99", Map.class)).thenThrow(notFound());

        Exception ex = assertThrows(Exception.class, () -> bookingService.createBooking(newBooking));

        assertEquals("Member does not exist!", ex.getMessage());
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    public void testCreateBookingMemberNotActive() {
        Booking newBooking = new Booking(1L, 3L);

        mockMember(1L, false);

        Exception ex = assertThrows(Exception.class, () -> bookingService.createBooking(newBooking));

        assertEquals("Member is not active!", ex.getMessage());
        verify(bookingRepository, never()).save(any(Booking.class));
        verify(bookingEventPublisher, never()).publishBookingCreated(any(Booking.class));
    }

    @Test
    public void testCreateBookingMemberServiceUnavailable() {
        Booking newBooking = new Booking(1L, 3L);

        when(restTemplate.getForObject(MEMBER_URL + "/member/1", Map.class))
                .thenThrow(new ResourceAccessException("Connection refused"));

        Exception ex = assertThrows(Exception.class, () -> bookingService.createBooking(newBooking));

        assertEquals("Member service is unavailable!", ex.getMessage());
    }

    @Test
    public void testCreateBookingTrainingNotFound() {
        Booking newBooking = new Booking(1L, 99L);

        mockMember(1L, true);
        when(restTemplate.getForObject(TRAINING_URL + "/training/99", Map.class)).thenThrow(notFound());

        Exception ex = assertThrows(Exception.class, () -> bookingService.createBooking(newBooking));

        assertEquals("Training does not exist!", ex.getMessage());
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    public void testCreateBookingTrainingServiceUnavailable() {
        Booking newBooking = new Booking(1L, 3L);

        mockMember(1L, true);
        when(restTemplate.getForObject(TRAINING_URL + "/training/3", Map.class))
                .thenThrow(new ResourceAccessException("Connection refused"));

        Exception ex = assertThrows(Exception.class, () -> bookingService.createBooking(newBooking));

        assertEquals("Training service is unavailable!", ex.getMessage());
    }

    @Test
    public void testCreateBookingAlreadyBooked() {
        Booking newBooking = new Booking(1L, 3L);

        mockMember(1L, true);
        mockTraining(3L, 15);
        when(bookingRepository.existsByMemberIdAndTrainingIdAndStatus(1L, 3L, Booking.STATUS_CONFIRMED)).thenReturn(true);

        Exception ex = assertThrows(Exception.class, () -> bookingService.createBooking(newBooking));

        assertEquals("Member already booked this training!", ex.getMessage());
        verify(bookingRepository, never()).save(any(Booking.class));
    }

    @Test
    public void testCreateBookingTrainingFull() {
        Booking newBooking = new Booking(1L, 3L);

        mockMember(1L, true);
        mockTraining(3L, 2);
        when(bookingRepository.existsByMemberIdAndTrainingIdAndStatus(1L, 3L, Booking.STATUS_CONFIRMED)).thenReturn(false);
        when(bookingRepository.countByTrainingIdAndStatus(3L, Booking.STATUS_CONFIRMED)).thenReturn(2L);

        Exception ex = assertThrows(Exception.class, () -> bookingService.createBooking(newBooking));

        assertEquals("Training is full!", ex.getMessage());
        verify(bookingRepository, never()).save(any(Booking.class));
        verify(bookingEventPublisher, never()).publishBookingCreated(any(Booking.class));
    }

    @Test
    public void testCancelBooking() throws Exception {
        Booking booking = new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED);
        booking.setBookingId(5L);

        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Booking result = bookingService.cancelBooking(5L);

        assertEquals(Booking.STATUS_CANCELLED, result.getStatus());
        verify(bookingRepository).save(booking);
        verify(bookingEventPublisher, times(1)).publishBookingCancelled(booking);
    }

    @Test
    public void testCancelBookingAlreadyCancelled() {
        Booking booking = new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CANCELLED);
        booking.setBookingId(5L);

        when(bookingRepository.findById(5L)).thenReturn(Optional.of(booking));

        Exception ex = assertThrows(Exception.class, () -> bookingService.cancelBooking(5L));

        assertEquals("Booking is already cancelled!", ex.getMessage());
        verify(bookingRepository, never()).save(any(Booking.class));
        verify(bookingEventPublisher, never()).publishBookingCancelled(any(Booking.class));
    }

    @Test
    public void testDeleteBooking() throws Exception {
        when(bookingRepository.existsById(5L)).thenReturn(true);

        bookingService.deleteBooking(5L);

        verify(bookingRepository, times(1)).deleteById(5L);
    }

    @Test
    public void testDeleteBookingNotFound() {
        when(bookingRepository.existsById(5L)).thenReturn(false);

        assertThrows(Exception.class, () -> bookingService.deleteBooking(5L));
        verify(bookingRepository, never()).deleteById(5L);
    }

    @Test
    public void testGetBookingsByMember() {
        List<Booking> bookings = Arrays.asList(
                new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED),
                new Booking(1L, 4L, LocalDateTime.now(), Booking.STATUS_CONFIRMED)
        );

        when(bookingRepository.findByMemberId(1L)).thenReturn(bookings);

        List<Booking> result = bookingService.getBookingsByMember(1L);

        assertEquals(2, result.size());
    }
}
