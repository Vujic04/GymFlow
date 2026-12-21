package com.gymflow.member_service.controllers;

import com.gymflow.member_service.models.Member;
import com.gymflow.member_service.models.MemberRequest;
import com.gymflow.member_service.services.MemberService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/member")
public class MemberController {

    private static final Logger log = LoggerFactory.getLogger(MemberController.class);

    @Autowired
    private MemberService memberService;

    @GetMapping
    public ResponseEntity getAllMembers() {
        try {
            List<Member> members = memberService.getAllMembers();
            return ResponseEntity.ok(members);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @GetMapping("/{memberId}")
    public ResponseEntity getMemberById(@PathVariable("memberId") Long id) {
        try {
            Member member = memberService.getMemberById(id);
            return ResponseEntity.ok(member);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @PostMapping
    public ResponseEntity createMember(@RequestBody MemberRequest request) {
        try {
            Member addedMember = memberService.saveMember(request.toMember());
            return new ResponseEntity(addedMember, HttpStatus.CREATED);
        } catch (Exception ex) {
            log.warn("Cannot create member: {}", ex.getMessage());
            return new ResponseEntity(ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @PutMapping("/{memberId}")
    public ResponseEntity updateMember(@PathVariable("memberId") Long id, @RequestBody MemberRequest request) {
        try {
            Member updated = memberService.updateMember(id, request.toMember());
            return ResponseEntity.ok(updated);
        } catch (Exception ex) {
            log.warn("Cannot update member: {}", ex.getMessage());
            return new ResponseEntity(ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @DeleteMapping("/{memberId}")
    public ResponseEntity deleteMember(@PathVariable("memberId") Long id) {
        try {
            memberService.deleteMember(id);
            return ResponseEntity.ok("Successfully deleted member!");
        } catch (Exception ex) {
            log.warn("Cannot delete member: {}", ex.getMessage());
            return new ResponseEntity(ex.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/search")
    public ResponseEntity getMembersByType(@RequestParam("membershipType") String membershipType) {
        try {
            List<Member> members = memberService.getMembersByType(membershipType);
            return ResponseEntity.ok(members);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
