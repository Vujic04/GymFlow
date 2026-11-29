package com.gymflow.member_service.controllers;

import com.gymflow.member_service.models.Member;
import com.gymflow.member_service.services.MemberService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/member")
public class MemberController {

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
    public ResponseEntity createMember(@RequestBody Member newMember) {
        try {
            Member addedMember = memberService.saveMember(newMember);
            return new ResponseEntity(addedMember, HttpStatus.CREATED);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @PutMapping("/{memberId}")
    public ResponseEntity updateMember(@PathVariable("memberId") Long id, @RequestBody Member updatedMember) {
        try {
            Member updated = memberService.updateMember(id, updatedMember);
            return ResponseEntity.ok(updated);
        } catch (Exception ex) {
            return new ResponseEntity(ex.getMessage(), HttpStatus.BAD_REQUEST);
        }
    }

    @DeleteMapping("/{memberId}")
    public ResponseEntity deleteMember(@PathVariable("memberId") Long id) {
        try {
            memberService.deleteMember(id);
            return ResponseEntity.ok("Successfully deleted member!");
        } catch (Exception ex) {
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
