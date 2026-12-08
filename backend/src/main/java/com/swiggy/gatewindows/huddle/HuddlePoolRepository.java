package com.swiggy.gatewindows.huddle;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface HuddlePoolRepository extends JpaRepository<HuddlePool, String> {
    List<HuddlePool> findAllByOrderByCreatedAtAsc();
}
