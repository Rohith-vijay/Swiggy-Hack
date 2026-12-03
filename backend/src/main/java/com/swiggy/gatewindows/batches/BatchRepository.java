package com.swiggy.gatewindows.batches;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BatchRepository extends JpaRepository<Batch, String> {
    List<Batch> findAllByOrderByBatchCodeAsc();
}
