package com.swiggy.gatewindows.windows;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DeliveryWindowRepository extends JpaRepository<DeliveryWindow, String> {
    List<DeliveryWindow> findByCampusIdAndActiveTrueOrderByStartMinuteOffsetAsc(String campusId);
}
