package com.swiggy.gatewindows.huddle;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface HuddleOrderLineRepository extends JpaRepository<HuddleOrderLine, String> {
    List<HuddleOrderLine> findByPoolIdOrderByCreatedAtAsc(String poolId);
}
