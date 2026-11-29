package com.gymflow.training_service.controllers;

import com.gymflow.training_service.models.Training;
import com.gymflow.training_service.services.TrainingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/training")
public class TrainingController {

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
    public ResponseEntity createTraining(@RequestBody Training newTraining) {
        try {
            Training addedTraining = trainingService.saveTraining(newTraining);
            return new ResponseEntity(addedTraining, HttpStatus.CREATED);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @PutMapping("/{trainingId}")
    public ResponseEntity updateTraining(@PathVariable("trainingId") Long id, @RequestBody Training updatedTraining) {
        try {
            Training updated = trainingService.updateTraining(id, updatedTraining);
            return ResponseEntity.ok(updated);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @DeleteMapping("/{trainingId}")
    public ResponseEntity deleteTraining(@PathVariable("trainingId") Long id) {
        try {
            trainingService.deleteTraining(id);
            return ResponseEntity.ok("Successfully deleted training!");
        } catch (Exception ex) {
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
