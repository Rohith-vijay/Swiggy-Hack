package com.swiggy.gatewindows.campus;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CampusGateRepository extends JpaRepository<CampusGate, String> {
    List<CampusGate> findByCampusIdAndActiveTrue(String campusId);
}
