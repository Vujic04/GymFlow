package com.gymflow.training_service.services;

import com.gymflow.training_service.models.Training;
import com.gymflow.training_service.repositories.TrainingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class TrainingService {

    private static final Logger log = LoggerFactory.getLogger(TrainingService.class);

    @Autowired
    private TrainingRepository trainingRepository;

    public List<Training> getAllTrainings() {
        return trainingRepository.findAll();
    }

    public Training getTrainingById(Long trainingId) throws Exception {
        if (trainingId == null || trainingId < 0)
            throw new Exception("Invalid ID!");
        return trainingRepository.findById(trainingId)
                .orElseThrow(() -> new Exception("Cannot find training with this ID!"));
    }

    public Training saveTraining(Training newTraining) throws Exception {
        validateTraining(newTraining);
        Training result = trainingRepository.save(newTraining);
        if (result == null) throw new Exception("Cannot save this training!");
        log.info("Created training {} ({}, capacity {})", result.getTrainingId(), result.getName(), result.getCapacity());
        return result;
    }

    public Training updateTraining(Long trainingId, Training updatedTraining) throws Exception {
        validateTraining(updatedTraining);
        Training training = trainingRepository.findById(trainingId)
                .orElseThrow(() -> new Exception("Cannot find training with this ID!"));

        training.setName(updatedTraining.getName());
        training.setTrainerName(updatedTraining.getTrainerName());
        training.setStartTime(updatedTraining.getStartTime());
        training.setCapacity(updatedTraining.getCapacity());
        Training result = trainingRepository.save(training);
        log.info("Updated training {}", trainingId);
        return result;
    }

    public void deleteTraining(Long trainingId) throws Exception {
        if (trainingId == null || trainingId < 0)
            throw new Exception("Invalid ID!");
        if (!trainingRepository.existsById(trainingId))
            throw new Exception("Cannot find training with this ID!");
        trainingRepository.deleteById(trainingId);
        log.info("Deleted training {}", trainingId);
    }

    public List<Training> searchTrainingsByTrainer(String trainerName) {
        return trainingRepository.findByTrainerNameContainingIgnoreCase(trainerName);
    }

    private void validateTraining(Training training) throws Exception {
        if (training.getName() == null || training.getName().isBlank())
            throw new Exception("Training name is required!");
        if (training.getCapacity() <= 0)
            throw new Exception("Capacity must be greater than 0!");
    }
}
