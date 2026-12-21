package com.gymflow.training_service.controllers;

import com.gymflow.training_service.models.Training;
import com.gymflow.training_service.models.TrainingRequest;
import com.gymflow.training_service.services.TrainingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/training")
public class TrainingController {

    private static final Logger log = LoggerFactory.getLogger(TrainingController.class);

    @Autowired
    private TrainingService trainingService;

    @GetMapping
    public ResponseEntity getAllTrainings() {
        try {
            List<Training> trainings = trainingService.getAllTrainings();
            return ResponseEntity.ok(trainings);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/{trainingId}")
    public ResponseEntity getTrainingById(@PathVariable("trainingId") Long id) {
        try {
            Training training = trainingService.getTrainingById(id);
            return ResponseEntity.ok(training);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @PostMapping
    public ResponseEntity createTraining(@RequestBody TrainingRequest request) {
        try {
            Training addedTraining = trainingService.saveTraining(request.toTraining());
            return new ResponseEntity(addedTraining, HttpStatus.CREATED);
        } catch (Exception ex) {
            log.warn("Cannot create training: {}", ex.getMessage());
            return new ResponseEntity(ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @PutMapping("/{trainingId}")
    public ResponseEntity updateTraining(@PathVariable("trainingId") Long id, @RequestBody TrainingRequest request) {
        try {
            Training updated = trainingService.updateTraining(id, request.toTraining());
            return ResponseEntity.ok(updated);
        } catch (Exception ex) {
            log.warn("Cannot update training: {}", ex.getMessage());
            return new ResponseEntity(ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @DeleteMapping("/{trainingId}")
    public ResponseEntity deleteTraining(@PathVariable("trainingId") Long id) {
        try {
            trainingService.deleteTraining(id);
            return ResponseEntity.ok("Successfully deleted training!");
        } catch (Exception ex) {
            log.warn("Cannot delete training: {}", ex.getMessage());
            return new ResponseEntity(ex.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/search")
    public ResponseEntity searchTrainingsByTrainer(@RequestParam("trainerName") String trainerName) {
        try {
            List<Training> trainings = trainingService.searchTrainingsByTrainer(trainerName);
            return ResponseEntity.ok(trainings);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
