package com.gymflow.training_service.integration;

import com.gymflow.training_service.models.Training;
import com.gymflow.training_service.repositories.TrainingRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TrainingControllerIntegrationTest {

    private static final LocalDateTime START = LocalDateTime.of(2026, 12, 1, 18, 0);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TrainingRepository trainingRepository;

    @BeforeEach
    void cleanDatabase() {
        trainingRepository.deleteAll();
    }

    @Test
    void testCreateTraining() throws Exception {
        Training newTraining = new Training("Yoga", "Jovana Petrovic", START, 15);

        MvcResult result = mockMvc.perform(post("/training")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newTraining)))
                .andExpect(status().isCreated())
                .andReturn();

        Training createdTraining = objectMapper.readValue(
                result.getResponse().getContentAsString(), Training.class);

        assertNotNull(createdTraining.getTrainingId());
        assertEquals(START, createdTraining.getStartTime());
        assertTrue(trainingRepository.existsById(createdTraining.getTrainingId()));
    }

    @Test
    void testCreateTrainingInvalidCapacity() throws Exception {
        Training newTraining = new Training("Yoga", "Jovana Petrovic", START, 0);

        mockMvc.perform(post("/training")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newTraining)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testGetTrainingById() throws Exception {
        Training existingTraining = trainingRepository.save(
                new Training("Pilates", "Ana Anic", START, 12));

        mockMvc.perform(get("/training/{trainingId}", existingTraining.getTrainingId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Pilates"))
                .andExpect(jsonPath("$.capacity").value(12));
    }

    @Test
    void testGetTrainingByIdNotFound() throws Exception {
        mockMvc.perform(get("/training/{trainingId}", 999L))
                .andExpect(status().isNotFound());
    }

    @Test
    void testUpdateTraining() throws Exception {
        Training existingTraining = trainingRepository.save(
                new Training("Yoga", "Jovana Petrovic", START, 15));
        Training updatedTraining = new Training("Yoga Advanced", "Jovana Petrovic", START.plusHours(2), 20);

        MvcResult result = mockMvc.perform(put("/training/{trainingId}", existingTraining.getTrainingId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updatedTraining)))
                .andExpect(status().isOk())
                .andReturn();

        Training modifiedTraining = objectMapper.readValue(
                result.getResponse().getContentAsString(), Training.class);

        assertEquals(existingTraining.getTrainingId(), modifiedTraining.getTrainingId());
        assertEquals("Yoga Advanced", modifiedTraining.getName());
        assertEquals(20, modifiedTraining.getCapacity());
    }

    @Test
    void testDeleteTraining() throws Exception {
        Training existingTraining = trainingRepository.save(
                new Training("CrossFit", "Nikola Nikolic", START, 10));

        mockMvc.perform(delete("/training/{trainingId}", existingTraining.getTrainingId()))
                .andExpect(status().isOk());

        assertFalse(trainingRepository.existsById(existingTraining.getTrainingId()));
    }

    @Test
    void testSearchTrainingsByTrainer() throws Exception {
        trainingRepository.save(new Training("Yoga", "Jovana Petrovic", START, 15));
        trainingRepository.save(new Training("CrossFit", "Nikola Nikolic", START, 10));

        mockMvc.perform(get("/training/search").param("trainerName", "jovana"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Yoga"));
    }

    // ID poslat u zahtjevu se ignorise: POST uvijek pravi novi trening i ne mijenja postojeci
    @Test
    void testCreateTrainingIgnoresSentId() throws Exception {
        Training existingTraining = trainingRepository.save(
                new Training("Pilates", "Ana Anic", START, 12));
        Training newTraining = new Training("Yoga", "Jovana Petrovic", START, 15);
        newTraining.setTrainingId(existingTraining.getTrainingId());

        MvcResult result = mockMvc.perform(post("/training")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newTraining)))
                .andExpect(status().isCreated())
                .andReturn();

        Training createdTraining = objectMapper.readValue(
                result.getResponse().getContentAsString(), Training.class);

        assertNotEquals(existingTraining.getTrainingId(), createdTraining.getTrainingId());
        assertEquals("Pilates", trainingRepository.findById(existingTraining.getTrainingId()).get().getName());
        assertEquals(2, trainingRepository.count());
    }
}
