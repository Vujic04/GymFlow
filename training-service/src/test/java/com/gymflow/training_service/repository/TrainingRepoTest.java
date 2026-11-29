package com.gymflow.training_service.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import com.gymflow.training_service.models.Training;
import com.gymflow.training_service.repositories.TrainingRepository;

@DataJpaTest
@ActiveProfiles("test")
public class TrainingRepoTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 1, 18, 0);

    @Autowired
    private TrainingRepository repo;

    @Test
    public void testFindByTrainerName() {
        repo.save(new Training("Yoga", "Jovana Petrovic", START, 15));
        repo.save(new Training("CrossFit", "Nikola Nikolic", START, 10));

        List<Training> found = repo.findByTrainerNameContainingIgnoreCase("jovana");

        assertEquals(1, found.size());
        assertEquals("Yoga", found.get(0).getName());
    }

    @Test
    public void testFindByTrainerNameNotFound() {
        repo.save(new Training("Yoga", "Jovana Petrovic", START, 15));

        List<Training> found = repo.findByTrainerNameContainingIgnoreCase("marko");

        assertTrue(found.isEmpty(), "The list should be empty!");
    }

    @Test
    public void testSave() {
        Training t1 = new Training("Pilates", "Ana Anic", START, 12);
        repo.save(t1);
        Long savedTrainingId = t1.getTrainingId();
        Training training = repo.findById(savedTrainingId).orElseThrow();

        assertEquals(savedTrainingId, training.getTrainingId());
        assertEquals("Pilates", training.getName());
        assertEquals(START, training.getStartTime());
        assertEquals(12, training.getCapacity());
    }
}
