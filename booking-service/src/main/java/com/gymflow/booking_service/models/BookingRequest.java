package com.gymflow.booking_service.models;

// Podaci koje klijent salje za novu rezervaciju.
// Nema bookingId, status ni datum: njih postavlja servis (SonarCloud java:S4684).
public record BookingRequest(Long memberId, Long trainingId) {

    public Booking toBooking() {
        return new Booking(memberId, trainingId);
    }
}
