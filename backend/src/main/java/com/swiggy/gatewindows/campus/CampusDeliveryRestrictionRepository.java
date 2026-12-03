package com.swiggy.gatewindows.campus;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CampusDeliveryRestrictionRepository extends JpaRepository<CampusDeliveryRestriction, String> {
    List<CampusDeliveryRestriction> findByCampusId(String campusId);
}
