package com.gymflow.member_service.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import com.gymflow.member_service.models.Member;
import com.gymflow.member_service.repositories.MemberRepository;

@DataJpaTest
@ActiveProfiles("test")
public class MemberRepoTest {

    @Autowired
    private MemberRepository repo;

    @Test
    public void testFindByEmail() {
        repo.save(new Member("Marko", "Markovic", "marko@gmail.com", "MONTHLY", true));

        Optional<Member> found = repo.findByEmail("marko@gmail.com");

        assertTrue(found.isPresent(), "Member should be found by email!");
        assertEquals("Marko", found.get().getFirstName());
    }

    @Test
    public void testFindByEmailNotFound() {
        Optional<Member> found = repo.findByEmail("nobody@gmail.com");

        assertFalse(found.isPresent(), "Member should not be found!");
    }

    @Test
    public void testFindByMembershipType() {
        repo.save(new Member("Ana", "Anic", "ana@gmail.com", "YEARLY", true));
        repo.save(new Member("Jovan", "Jovic", "jovan@gmail.com", "MONTHLY", true));

        List<Member> found = repo.findByMembershipType("YEARLY");

        assertEquals(1, found.size());
        assertEquals("ana@gmail.com", found.get(0).getEmail());
    }

    @Test
    public void testSave() {
        Member m1 = new Member("Ivana", "Ivic", "ivana@gmail.com", "MONTHLY", true);
        repo.save(m1);
        Long savedMemberId = m1.getMemberId();
        Member member = repo.findById(savedMemberId).orElseThrow();

        assertEquals(savedMemberId, member.getMemberId());
        assertEquals("Ivana", member.getFirstName());
        assertEquals("MONTHLY", member.getMembershipType());
        assertTrue(member.isActive());
    }
}
