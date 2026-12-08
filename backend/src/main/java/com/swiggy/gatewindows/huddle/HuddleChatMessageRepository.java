package com.swiggy.gatewindows.huddle;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface HuddleChatMessageRepository extends JpaRepository<HuddleChatMessage, String> {
    List<HuddleChatMessage> findByHostelGroupIdOrderByCreatedAtAsc(String hostelGroupId);
}
