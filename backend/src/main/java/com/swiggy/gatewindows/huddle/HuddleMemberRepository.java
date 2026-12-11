package com.swiggy.gatewindows.huddle;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface HuddleMemberRepository extends JpaRepository<HuddleMember, String> {
    List<HuddleMember> findByPoolIdOrderByJoinedAtAsc(String poolId);
}
