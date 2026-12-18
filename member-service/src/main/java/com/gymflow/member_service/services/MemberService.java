package com.gymflow.member_service.services;

import com.gymflow.member_service.models.Member;
import com.gymflow.member_service.repositories.MemberRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class MemberService {

    private static final Logger log = LoggerFactory.getLogger(MemberService.class);

    @Autowired
    private MemberRepository memberRepository;

    public List<Member> getAllMembers() {
        return memberRepository.findAll();
    }

    public Member getMemberById(Long memberId) throws Exception {
        if (memberId == null || memberId < 0)
            throw new Exception("Invalid ID!");
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new Exception("Cannot find member with this ID!"));
    }

    public Member saveMember(Member newMember) throws Exception {
        if (newMember.getEmail() == null || newMember.getEmail().isBlank())
            throw new Exception("Email is required!");
        if (memberRepository.findByEmail(newMember.getEmail()).isPresent())
            throw new Exception("Member with this email already exists!");
        Member result = memberRepository.save(newMember);
        if (result == null) throw new Exception("Cannot save this member!");
        log.info("Created member {}", result.getMemberId());
        return result;
    }

    public Member updateMember(Long memberId, Member updatedMember) throws Exception {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new Exception("Cannot find member with this ID!"));

        Optional<Member> sameEmail = memberRepository.findByEmail(updatedMember.getEmail());
        if (sameEmail.isPresent() && !sameEmail.get().getMemberId().equals(memberId))
            throw new Exception("Member with this email already exists!");

        member.setFirstName(updatedMember.getFirstName());
        member.setLastName(updatedMember.getLastName());
        member.setEmail(updatedMember.getEmail());
        member.setMembershipType(updatedMember.getMembershipType());
        member.setActive(updatedMember.isActive());
        Member result = memberRepository.save(member);
        log.info("Updated member {}", memberId);
        return result;
    }

    public void deleteMember(Long memberId) throws Exception {
        if (memberId == null || memberId < 0)
            throw new Exception("Invalid ID!");
        if (!memberRepository.existsById(memberId))
            throw new Exception("Cannot find member with this ID!");
        memberRepository.deleteById(memberId);
        log.info("Deleted member {}", memberId);
    }

    public List<Member> getMembersByType(String membershipType) {
        return memberRepository.findByMembershipType(membershipType);
    }
}
