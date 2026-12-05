package com.gymflow.booking_service.services;

import com.gymflow.booking_service.models.Booking;
import com.gymflow.booking_service.repositories.BookingRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class BookingDetailsService {

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private WebClient.Builder webClientBuilder;

    @Value("${member.service.url}")
    private String memberServiceUrl;

    @Value("${training.service.url}")
    private String trainingServiceUrl;

    @Value("${booking.details.timeout-ms:3000}")
    private long timeoutMs;

    // Vraca rezervaciju zajedno sa podacima o clanu i treningu.
    // Pozivi ka member-service i training-service idu paralelno (Mono.zip).
    public Mono<Map<String, Object>> getBookingDetails(Long bookingId) {
        Optional<Booking> result = bookingRepository.findById(bookingId);
        if (result.isEmpty())
            return Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, "Cannot find booking with this ID!"));
        Booking booking = result.get();

        Mono<Map> member = fetch(memberServiceUrl + "/member/" + booking.getMemberId(),
                "Member does not exist!", "Member service is unavailable!");
        Mono<Map> training = fetch(trainingServiceUrl + "/training/" + booking.getTrainingId(),
                "Training does not exist!", "Training service is unavailable!");

        return Mono.zip(member, training)
                .map(tuple -> {
                    Map<String, Object> details = new LinkedHashMap<>();
                    details.put("booking", booking);
                    details.put("member", tuple.getT1());
                    details.put("training", tuple.getT2());
                    return details;
                });
    }

    private Mono<Map> fetch(String url, String notFoundMessage, String unavailableMessage) {
        return webClientBuilder.build()
                .get()
                .uri(url)
                .retrieve()
                .bodyToMono(Map.class)
                .timeout(Duration.ofMillis(timeoutMs))
                .onErrorResume(ex -> {
                    if (ex instanceof WebClientResponseException.NotFound)
                        return Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND, notFoundMessage));
                    return Mono.error(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, unavailableMessage));
                });
    }
}
