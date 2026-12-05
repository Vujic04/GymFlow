package com.gymflow.booking_service.repositories;

import com.gymflow.booking_service.models.Booking;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BookingRepository extends JpaRepository<Booking, Long> {

    List<Booking> findByMemberId(Long memberId);

    List<Booking> findByTrainingId(Long trainingId);

    long countByTrainingIdAndStatus(Long trainingId, String status);

    boolean existsByMemberIdAndTrainingIdAndStatus(Long memberId, Long trainingId, String status);
}
