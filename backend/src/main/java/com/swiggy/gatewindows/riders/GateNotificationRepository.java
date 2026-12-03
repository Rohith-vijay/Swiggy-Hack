package com.swiggy.gatewindows.riders;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface GateNotificationRepository extends JpaRepository<GateNotification, Long> {
    List<GateNotification> findByStudentIdOrderByCreatedAtDesc(String studentId);
    List<GateNotification> findAllByOrderByCreatedAtDesc();
}
