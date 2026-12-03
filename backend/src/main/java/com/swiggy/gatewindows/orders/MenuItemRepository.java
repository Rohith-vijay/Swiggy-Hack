package com.swiggy.gatewindows.orders;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MenuItemRepository extends JpaRepository<MenuItemEntity, String> {
    List<MenuItemEntity> findByRestaurantId(String restaurantId);
}
