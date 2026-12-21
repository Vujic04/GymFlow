package com.gymflow.member_service.integration;

import com.gymflow.member_service.models.Member;
import com.gymflow.member_service.repositories.MemberRepository;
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
class MemberControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MemberRepository memberRepository;

    @BeforeEach
    void cleanDatabase() {
        memberRepository.deleteAll();
    }

    @Test
    void testCreateMember() throws Exception {
        Member newMember = new Member("Marko", "Markovic", "marko@gmail.com", "MONTHLY", true);

        MvcResult result = mockMvc.perform(post("/member")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newMember)))
                .andExpect(status().isCreated())
                .andReturn();

        Member createdMember = objectMapper.readValue(
                result.getResponse().getContentAsString(), Member.class);

        assertNotNull(createdMember.getMemberId());
        assertTrue(memberRepository.existsById(createdMember.getMemberId()));
    }

    @Test
    void testCreateMemberDuplicateEmail() throws Exception {
        memberRepository.save(new Member("Marko", "Markovic", "marko@gmail.com", "MONTHLY", true));
        Member duplicate = new Member("Petar", "Petrovic", "marko@gmail.com", "YEARLY", true);

        mockMvc.perform(post("/member")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(duplicate)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testGetMemberById() throws Exception {
        Member existingMember = memberRepository.save(
                new Member("Ana", "Anic", "ana@gmail.com", "YEARLY", true));

        mockMvc.perform(get("/member/{memberId}", existingMember.getMemberId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ana@gmail.com"));
    }

    @Test
    void testGetMemberByIdNotFound() throws Exception {
        mockMvc.perform(get("/member/{memberId}", 999L))
                .andExpect(status().isNotFound());
    }

    @Test
    void testUpdateMember() throws Exception {
        Member existingMember = memberRepository.save(
                new Member("Ana", "Anic", "ana@gmail.com", "MONTHLY", true));
        Member updatedMember = new Member("Ana", "Anic", "ana@gmail.com", "YEARLY", false);

        MvcResult result = mockMvc.perform(put("/member/{memberId}", existingMember.getMemberId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updatedMember)))
                .andExpect(status().isOk())
                .andReturn();

        Member modifiedMember = objectMapper.readValue(
                result.getResponse().getContentAsString(), Member.class);

        assertEquals(existingMember.getMemberId(), modifiedMember.getMemberId());
        assertEquals("YEARLY", modifiedMember.getMembershipType());
        assertFalse(modifiedMember.isActive());
    }

    @Test
    void testDeleteMember() throws Exception {
        Member existingMember = memberRepository.save(
                new Member("Jovan", "Jovic", "jovan@gmail.com", "MONTHLY", true));

        mockMvc.perform(delete("/member/{memberId}", existingMember.getMemberId()))
                .andExpect(status().isOk());

        assertFalse(memberRepository.existsById(existingMember.getMemberId()));
    }

    @Test
    void testSearchMembersByType() throws Exception {
        memberRepository.save(new Member("Ana", "Anic", "ana@gmail.com", "YEARLY", true));
        memberRepository.save(new Member("Jovan", "Jovic", "jovan@gmail.com", "MONTHLY", true));

        mockMvc.perform(get("/member/search").param("membershipType", "YEARLY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].email").value("ana@gmail.com"));
    }

    // ID poslat u zahtjevu se ignorise: POST uvijek pravi novog clana i ne mijenja postojeceg
    @Test
    void testCreateMemberIgnoresSentId() throws Exception {
        Member existingMember = memberRepository.save(
                new Member("Ana", "Anic", "ana@gmail.com", "YEARLY", true));
        Member newMember = new Member("Petar", "Petrovic", "petar@gmail.com", "MONTHLY", true);
        newMember.setMemberId(existingMember.getMemberId());

        MvcResult result = mockMvc.perform(post("/member")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(newMember)))
                .andExpect(status().isCreated())
                .andReturn();

        Member createdMember = objectMapper.readValue(
                result.getResponse().getContentAsString(), Member.class);

        assertNotEquals(existingMember.getMemberId(), createdMember.getMemberId());
        assertEquals("Ana", memberRepository.findById(existingMember.getMemberId()).get().getFirstName());
        assertEquals(2, memberRepository.count());
    }
}
