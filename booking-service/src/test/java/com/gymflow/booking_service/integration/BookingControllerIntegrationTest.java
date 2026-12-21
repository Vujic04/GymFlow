package com.gymflow.booking_service.integration;

import com.gymflow.booking_service.models.Booking;
import com.gymflow.booking_service.repositories.BookingRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BookingControllerIntegrationTest {

    // vrednosti iz application-test.properties
    private static final String MEMBER_URL = "http://member-service-test";
    private static final String TRAINING_URL = "http://training-service-test";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private BookingRepository bookingRepository;

    @MockitoBean
    private RestTemplate restTemplate;

    // u testovima se poruke ne salju na pravi RabbitMQ
    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    @BeforeEach
    void cleanDatabase() {
        bookingRepository.deleteAll();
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
    void testCreateBooking() throws Exception {
        mockMember(1L, true);
        mockTraining(3L, 15);

        MvcResult result = mockMvc.perform(post("/booking")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Booking(1L, 3L))))
                .andExpect(status().isCreated())
                .andReturn();

        Booking createdBooking = objectMapper.readValue(
                result.getResponse().getContentAsString(), Booking.class);

        assertNotNull(createdBooking.getBookingId());
        assertNotNull(createdBooking.getBookingDate());
        assertEquals(Booking.STATUS_CONFIRMED, createdBooking.getStatus());
        assertEquals(1, bookingRepository.count());
    }

    @Test
    void testCreateBookingMemberNotActive() throws Exception {
        mockMember(1L, false);

        mockMvc.perform(post("/booking")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Booking(1L, 3L))))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Member is not active!"));

        assertEquals(0, bookingRepository.count());
    }

    @Test
    void testCreateBookingTrainingFull() throws Exception {
        bookingRepository.save(new Booking(2L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));
        mockMember(1L, true);
        mockTraining(3L, 1);

        mockMvc.perform(post("/booking")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Booking(1L, 3L))))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Training is full!"));
    }

    @Test
    void testCreateBookingMemberServiceUnavailable() throws Exception {
        when(restTemplate.getForObject(MEMBER_URL + "/member/1", Map.class))
                .thenThrow(new ResourceAccessException("Connection refused"));

        mockMvc.perform(post("/booking")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new Booking(1L, 3L))))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Member service is unavailable!"));
    }

    @Test
    void testGetBookingById() throws Exception {
        Booking existingBooking = bookingRepository.save(
                new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));

        mockMvc.perform(get("/booking/{bookingId}", existingBooking.getBookingId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberId").value(1))
                .andExpect(jsonPath("$.trainingId").value(3));
    }

    @Test
    void testGetBookingByIdNotFound() throws Exception {
        mockMvc.perform(get("/booking/{bookingId}", 999L))
                .andExpect(status().isNotFound());
    }

    @Test
    void testCancelBooking() throws Exception {
        Booking existingBooking = bookingRepository.save(
                new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));

        mockMvc.perform(put("/booking/{bookingId}/cancel", existingBooking.getBookingId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(Booking.STATUS_CANCELLED));

        Booking cancelled = bookingRepository.findById(existingBooking.getBookingId()).orElseThrow();
        assertEquals(Booking.STATUS_CANCELLED, cancelled.getStatus());
    }

    @Test
    void testDeleteBooking() throws Exception {
        Booking existingBooking = bookingRepository.save(
                new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));

        mockMvc.perform(delete("/booking/{bookingId}", existingBooking.getBookingId()))
                .andExpect(status().isOk());

        assertFalse(bookingRepository.existsById(existingBooking.getBookingId()));
    }

    @Test
    void testGetBookingsByMember() throws Exception {
        bookingRepository.save(new Booking(1L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));
        bookingRepository.save(new Booking(1L, 4L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));
        bookingRepository.save(new Booking(2L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));

        mockMvc.perform(get("/booking/member/{memberId}", 1L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    // ID poslat u zahtjevu se ignorise: POST uvijek pravi novu rezervaciju i ne mijenja postojecu
    @Test
    void testCreateBookingIgnoresSentId() throws Exception {
        Booking existingBooking = bookingRepository.save(
                new Booking(2L, 3L, LocalDateTime.now(), Booking.STATUS_CONFIRMED));
        mockMember(1L, true);
        mockTraining(4L, 15);
        Booking newBooking = new Booking(1L, 4L);
        newBooking.setBookingId(existingBooking.getBookingId());

        MvcResult result = mockMvc.perform(post("/booking")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newBooking)))
                .andExpect(status().isCreated())
                .andReturn();

        Booking createdBooking = objectMapper.readValue(
                result.getResponse().getContentAsString(), Booking.class);

        assertNotEquals(existingBooking.getBookingId(), createdBooking.getBookingId());
        assertEquals(2L, bookingRepository.findById(existingBooking.getBookingId()).get().getMemberId());
        assertEquals(2, bookingRepository.count());
    }
}
