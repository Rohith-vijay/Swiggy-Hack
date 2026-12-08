package com.swiggy.gatewindows.huddle;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface HuddlePaymentRepository extends JpaRepository<HuddlePayment, String> {
    List<HuddlePayment> findByPoolIdOrderByMemberNameAsc(String poolId);
    Optional<HuddlePayment> findByPoolIdAndMemberId(String poolId, String memberId);
}
