package com.swiggy.gatewindows.windows;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface StudentGateWindowRepository extends JpaRepository<StudentGateWindow, String> {
    List<StudentGateWindow> findAllByOrderByStartMinuteOffsetAscCreatedAtAsc();
    List<StudentGateWindow> findAllBySeededDefaultFalseAndStatusAndCreatedAtBefore(String status, Instant createdAt);
}
