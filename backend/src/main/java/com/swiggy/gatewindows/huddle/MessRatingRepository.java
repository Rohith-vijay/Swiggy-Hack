package com.swiggy.gatewindows.huddle;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MessRatingRepository extends JpaRepository<MessRating, String> {
    List<MessRating> findByHostelGroupIdOrderByCreatedAtAsc(String hostelGroupId);
}
