package com.gymflow.training_service.service;

import com.gymflow.training_service.models.Training;
import com.gymflow.training_service.repositories.TrainingRepository;
import com.gymflow.training_service.services.TrainingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.any;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
public class TrainingServiceTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 1, 18, 0);

    @Mock
    private TrainingRepository trainingRepository;

    @InjectMocks
    private TrainingService trainingService;

    @Test
    public void testGetAllTrainings() {
        List<Training> trainings = Arrays.asList(
                new Training("Yoga", "Jovana Petrovic", START, 15),
                new Training("CrossFit", "Nikola Nikolic", START.plusDays(1), 10)
        );

        when(trainingRepository.findAll()).thenReturn(trainings);

        List<Training> result = trainingService.getAllTrainings();

        assertEquals(2, result.size());
    }

    @Test
    public void testGetTrainingById() throws Exception {
        Training training = new Training("Yoga", "Jovana Petrovic", START, 15);
        training.setTrainingId(1L);

        when(trainingRepository.findById(1L)).thenReturn(Optional.of(training));

        Training result = trainingService.getTrainingById(1L);

        assertEquals("Yoga", result.getName());
        assertEquals(15, result.getCapacity());
    }

    @Test
    public void testGetTrainingByIdNotFound() {
        when(trainingRepository.findById(99L)).thenReturn(Optional.empty());

        Exception ex = assertThrows(Exception.class, () -> trainingService.getTrainingById(99L));

        assertEquals("Cannot find training with this ID!", ex.getMessage());
    }

    @Test
    public void testGetTrainingByIdInvalid() {
        Exception ex = assertThrows(Exception.class, () -> trainingService.getTrainingById(-1L));

        assertEquals("Invalid ID!", ex.getMessage());
    }

    @Test
    public void testSaveTraining() throws Exception {
        Training trainingToSave = new Training("Pilates", "Ana Anic", START, 12);
        Training savedTraining = new Training("Pilates", "Ana Anic", START, 12);
        savedTraining.setTrainingId(1L);

        when(trainingRepository.save(trainingToSave)).thenReturn(savedTraining);

        Training result = trainingService.saveTraining(trainingToSave);

        assertNotNull(result);
        assertEquals(savedTraining.getTrainingId(), result.getTrainingId());
        verify(trainingRepository, times(1)).save(trainingToSave);
    }

    @Test
    public void testSaveTrainingWithoutName() {
        Training trainingToSave = new Training("", "Ana Anic", START, 12);

        Exception ex = assertThrows(Exception.class, () -> trainingService.saveTraining(trainingToSave));

        assertEquals("Training name is required!", ex.getMessage());
        verify(trainingRepository, never()).save(any(Training.class));
    }

    @Test
    public void testSaveTrainingInvalidCapacity() {
        Training trainingToSave = new Training("Pilates", "Ana Anic", START, 0);

        Exception ex = assertThrows(Exception.class, () -> trainingService.saveTraining(trainingToSave));

        assertEquals("Capacity must be greater than 0!", ex.getMessage());
        verify(trainingRepository, never()).save(any(Training.class));
    }

    @Test
    public void testUpdateTraining() throws Exception {
        Training existingTraining = new Training("Yoga", "Jovana Petrovic", START, 15);
        existingTraining.setTrainingId(1L);
        Training updatedDetails = new Training("Yoga Advanced", "Jovana Petrovic", START.plusHours(1), 20);

        when(trainingRepository.findById(1L)).thenReturn(Optional.of(existingTraining));
        when(trainingRepository.save(any(Training.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Training result = trainingService.updateTraining(1L, updatedDetails);

        assertEquals("Yoga Advanced", result.getName());
        assertEquals(20, result.getCapacity());
        assertEquals(START.plusHours(1), result.getStartTime());
        verify(trainingRepository).save(existingTraining);
    }

    @Test
    public void testUpdateTrainingNotFound() {
        Training updatedDetails = new Training("Yoga", "Jovana Petrovic", START, 15);

        when(trainingRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(Exception.class, () -> trainingService.updateTraining(99L, updatedDetails));
        verify(trainingRepository, never()).save(any(Training.class));
    }

    @Test
    public void testDeleteTraining() throws Exception {
        when(trainingRepository.existsById(10L)).thenReturn(true);

        trainingService.deleteTraining(10L);

        verify(trainingRepository, times(1)).deleteById(10L);
    }

    @Test
    public void testDeleteTrainingNotFound() {
        when(trainingRepository.existsById(10L)).thenReturn(false);

        assertThrows(Exception.class, () -> trainingService.deleteTraining(10L));
        verify(trainingRepository, never()).deleteById(10L);
    }

    @Test
    public void testSearchTrainingsByTrainer() {
        List<Training> trainings = Arrays.asList(
                new Training("Yoga", "Jovana Petrovic", START, 15)
        );

        when(trainingRepository.findByTrainerNameContainingIgnoreCase("jovana")).thenReturn(trainings);

        List<Training> result = trainingService.searchTrainingsByTrainer("jovana");

        assertEquals(1, result.size());
        assertEquals("Jovana Petrovic", result.get(0).getTrainerName());
    }
}
