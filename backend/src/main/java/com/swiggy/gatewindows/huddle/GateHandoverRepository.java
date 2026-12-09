package com.swiggy.gatewindows.huddle;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface GateHandoverRepository extends JpaRepository<GateHandover, String> {
    List<GateHandover> findByPoolIdOrderByMemberNameAsc(String poolId);
    Optional<GateHandover> findByPoolIdAndMemberId(String poolId, String memberId);
}
