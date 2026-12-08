package com.swiggy.gatewindows.huddle;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface FloorRunnerAssignmentRepository extends JpaRepository<FloorRunnerAssignment, String> {
    Optional<FloorRunnerAssignment> findByPoolId(String poolId);
}
