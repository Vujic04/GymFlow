package com.gymflow.member_service.service;

import com.gymflow.member_service.models.Member;
import com.gymflow.member_service.repositories.MemberRepository;
import com.gymflow.member_service.services.MemberService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
public class MemberServiceTest {

    @Mock
    private MemberRepository memberRepository;

    @InjectMocks
    private MemberService memberService;

    @Test
    public void testGetAllMembers() {
        List<Member> members = Arrays.asList(
                new Member("Marko", "Markovic", "marko@gmail.com", "MONTHLY", true),
                new Member("Ana", "Anic", "ana@gmail.com", "YEARLY", true)
        );

        when(memberRepository.findAll()).thenReturn(members);

        List<Member> result = memberService.getAllMembers();

        assertEquals(2, result.size());
    }

    @Test
    public void testGetMemberById() throws Exception {
        Member member = new Member("Marko", "Markovic", "marko@gmail.com", "MONTHLY", true);
        member.setMemberId(1L);

        when(memberRepository.findById(1L)).thenReturn(Optional.of(member));

        Member result = memberService.getMemberById(1L);

        assertEquals("Marko", result.getFirstName());
    }

    @Test
    public void testGetMemberByIdNotFound() {
        when(memberRepository.findById(99L)).thenReturn(Optional.empty());

        Exception ex = assertThrows(Exception.class, () -> memberService.getMemberById(99L));

        assertEquals("Cannot find member with this ID!", ex.getMessage());
    }

    @Test
    public void testGetMemberByIdInvalid() {
        Exception ex = assertThrows(Exception.class, () -> memberService.getMemberById(-1L));

        assertEquals("Invalid ID!", ex.getMessage());
    }

    @Test
    public void testSaveMember() throws Exception {
        Member memberToSave = new Member("Ana", "Anic", "ana@gmail.com", "YEARLY", true);
        Member savedMember = new Member("Ana", "Anic", "ana@gmail.com", "YEARLY", true);
        savedMember.setMemberId(1L);

        when(memberRepository.findByEmail("ana@gmail.com")).thenReturn(Optional.empty());
        when(memberRepository.save(memberToSave)).thenReturn(savedMember);

        Member result = memberService.saveMember(memberToSave);

        assertNotNull(result);
        assertEquals(savedMember.getMemberId(), result.getMemberId());
        verify(memberRepository, times(1)).save(memberToSave);
    }

    @Test
    public void testSaveMemberDuplicateEmail() {
        Member existing = new Member("Ana", "Anic", "ana@gmail.com", "YEARLY", true);
        Member memberToSave = new Member("Ana", "Petrovic", "ana@gmail.com", "MONTHLY", true);

        when(memberRepository.findByEmail("ana@gmail.com")).thenReturn(Optional.of(existing));

        Exception ex = assertThrows(Exception.class, () -> memberService.saveMember(memberToSave));

        assertEquals("Member with this email already exists!", ex.getMessage());
        verify(memberRepository, never()).save(any(Member.class));
    }

    @Test
    public void testSaveMemberWithoutEmail() {
        Member memberToSave = new Member("Ana", "Anic", "", "YEARLY", true);

        Exception ex = assertThrows(Exception.class, () -> memberService.saveMember(memberToSave));

        assertEquals("Email is required!", ex.getMessage());
        verify(memberRepository, never()).save(any(Member.class));
    }

    @Test
    public void testUpdateMember() throws Exception {
        Member existingMember = new Member("Marko", "Markovic", "marko@gmail.com", "MONTHLY", true);
        existingMember.setMemberId(1L);
        Member updatedDetails = new Member("Marko", "Markovic", "marko@gmail.com", "YEARLY", false);

        when(memberRepository.findById(1L)).thenReturn(Optional.of(existingMember));
        when(memberRepository.findByEmail("marko@gmail.com")).thenReturn(Optional.of(existingMember));
        when(memberRepository.save(any(Member.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Member result = memberService.updateMember(1L, updatedDetails);

        assertEquals("YEARLY", result.getMembershipType());
        assertFalse(result.isActive());
        verify(memberRepository).save(existingMember);
    }

    @Test
    public void testUpdateMemberNotFound() {
        Member updatedDetails = new Member("Marko", "Markovic", "marko@gmail.com", "YEARLY", true);

        when(memberRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(Exception.class, () -> memberService.updateMember(99L, updatedDetails));
        verify(memberRepository, never()).save(any(Member.class));
    }

    @Test
    public void testDeleteMember() throws Exception {
        when(memberRepository.existsById(10L)).thenReturn(true);

        memberService.deleteMember(10L);

        verify(memberRepository, times(1)).deleteById(10L);
    }

    @Test
    public void testDeleteMemberNotFound() {
        when(memberRepository.existsById(10L)).thenReturn(false);

        assertThrows(Exception.class, () -> memberService.deleteMember(10L));
        verify(memberRepository, never()).deleteById(10L);
    }

    @Test
    public void testGetMembersByType() {
        List<Member> members = Arrays.asList(
                new Member("Ana", "Anic", "ana@gmail.com", "YEARLY", true)
        );

        when(memberRepository.findByMembershipType("YEARLY")).thenReturn(members);

        List<Member> result = memberService.getMembersByType("YEARLY");

        assertEquals(1, result.size());
        assertEquals("YEARLY", result.get(0).getMembershipType());
    }
}
