package com.swiggy.gatewindows.orders;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CustomerOrderRepository extends JpaRepository<CustomerOrder, String> {
    Optional<CustomerOrder> findByClientRequestId(String clientRequestId);
    List<CustomerOrder> findByDeliveryModeOrderByCreatedAtAsc(String deliveryMode);
    List<CustomerOrder> findByStudentIdOrderByCreatedAtDesc(String studentId);
    List<CustomerOrder> findByBatchId(String batchId);
    List<CustomerOrder> findAllByOrderByCreatedAtAsc();
}
