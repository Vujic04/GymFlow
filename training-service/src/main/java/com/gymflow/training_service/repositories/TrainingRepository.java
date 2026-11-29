package com.gymflow.training_service.repositories;

import com.gymflow.training_service.models.Training;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TrainingRepository extends JpaRepository<Training, Long> {

    List<Training> findByTrainerNameContainingIgnoreCase(String trainerName);
}
