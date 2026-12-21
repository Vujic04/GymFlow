package com.gymflow.member_service.models;

// Podaci koje klijent salje za novog ili izmijenjenog clana.
// Nema memberId, pa klijent ne moze da izabere ili prepise tudji zapis (SonarCloud java:S4684).
public record MemberRequest(String firstName, String lastName, String email,
                            String membershipType, boolean active) {

    public Member toMember() {
        return new Member(firstName, lastName, email, membershipType, active);
    }
}
