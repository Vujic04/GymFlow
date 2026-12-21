package com.gymflow.training_service.models;

import java.time.LocalDateTime;

// Podaci koje klijent salje za novi ili izmijenjeni trening.
// Nema trainingId, pa klijent ne moze da izabere ili prepise tudji zapis (SonarCloud java:S4684).
public record TrainingRequest(String name, String trainerName, LocalDateTime startTime, int capacity) {

    public Training toTraining() {
        return new Training(name, trainerName, startTime, capacity);
    }
}
