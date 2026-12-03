package com.swiggy.gatewindows.orders;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "menu_items")
public class MenuItemEntity {
    @Id
    private String id;
    private String restaurantId;
    private String swiggyMenuItemId;
    private String name;
    private String category;
    private String description;
    private double priceInr;
    private boolean veg = true;
    private boolean bestseller = false;
    private boolean inStock = true;
    private String dataSource = "SIMULATED_DEMO";

    public MenuItemEntity() {}

    public MenuItemEntity(String id, String restaurantId, String name, String category, String description,
                          double priceInr, boolean veg, boolean bestseller) {
        this.id = id;
        this.restaurantId = restaurantId;
        this.name = name;
        this.category = category;
        this.description = description;
        this.priceInr = priceInr;
        this.veg = veg;
        this.bestseller = bestseller;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getRestaurantId() { return restaurantId; }
    public void setRestaurantId(String restaurantId) { this.restaurantId = restaurantId; }
    public String getSwiggyMenuItemId() { return swiggyMenuItemId; }
    public void setSwiggyMenuItemId(String swiggyMenuItemId) { this.swiggyMenuItemId = swiggyMenuItemId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public double getPriceInr() { return priceInr; }
    public void setPriceInr(double priceInr) { this.priceInr = priceInr; }
    public boolean isVeg() { return veg; }
    public void setVeg(boolean veg) { this.veg = veg; }
    public boolean isBestseller() { return bestseller; }
    public void setBestseller(boolean bestseller) { this.bestseller = bestseller; }
    public boolean isInStock() { return inStock; }
    public void setInStock(boolean inStock) { this.inStock = inStock; }
    public String getDataSource() { return dataSource; }
    public void setDataSource(String dataSource) { this.dataSource = dataSource; }
}
