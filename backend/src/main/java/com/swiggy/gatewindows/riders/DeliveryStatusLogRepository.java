package com.swiggy.gatewindows.riders;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DeliveryStatusLogRepository extends JpaRepository<DeliveryStatusLog, Long> {
    List<DeliveryStatusLog> findByOrderIdOrderByLoggedAtAsc(String orderId);
}
