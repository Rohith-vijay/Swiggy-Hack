package com.swiggy.gatewindows.windows;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface WindowCapacityRepository extends JpaRepository<WindowCapacity, String> {
    List<WindowCapacity> findByGateId(String gateId);
    Optional<WindowCapacity> findByGateIdAndWindowId(String gateId, String windowId);
}
