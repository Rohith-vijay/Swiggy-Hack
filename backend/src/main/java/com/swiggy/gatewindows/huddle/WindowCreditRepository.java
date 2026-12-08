package com.swiggy.gatewindows.huddle;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface WindowCreditRepository extends JpaRepository<WindowCredit, String> {
    List<WindowCredit> findByPoolIdOrderByIssuedAtAsc(String poolId);
}
