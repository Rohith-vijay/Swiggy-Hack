package com.swiggy.gatewindows.orders;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RestaurantRepository extends JpaRepository<Restaurant, String> {
    List<Restaurant> findByAvailabilityStatus(String availabilityStatus);
}
