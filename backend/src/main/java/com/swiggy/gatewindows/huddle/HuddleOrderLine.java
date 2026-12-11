package com.swiggy.gatewindows.huddle;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "huddle_order_lines")
public class HuddleOrderLine {
    @Id
    private String id;
    private String poolId;
    private String memberId;
    private String memberName;
    private String restaurantId;
    private String restaurantName;
    private boolean secondRestaurant = false;
    private String menuItemId;
    private String itemName;
    private int quantity = 1;
    private String notes;
    private double unitPriceInr;
    private double lineTotalInr;
    private String dataSource = "SAMPLE_DATA";
    private Instant createdAt = Instant.now();
    private Boolean simulated;
    private Double restaurantLat;
    private Double restaurantLng;
    private Integer prepMinutes;
    /** Set when the item or restaurant became unavailable after confirmation; the member swaps or is refunded. */
    private Boolean unavailable;

    public HuddleOrderLine() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getPoolId() { return poolId; }
    public void setPoolId(String poolId) { this.poolId = poolId; }
    public String getMemberId() { return memberId; }
    public void setMemberId(String memberId) { this.memberId = memberId; }
    public String getMemberName() { return memberName; }
    public void setMemberName(String memberName) { this.memberName = memberName; }
    public String getRestaurantId() { return restaurantId; }
    public void setRestaurantId(String restaurantId) { this.restaurantId = restaurantId; }
    public String getRestaurantName() { return restaurantName; }
    public void setRestaurantName(String restaurantName) { this.restaurantName = restaurantName; }
    public boolean isSecondRestaurant() { return secondRestaurant; }
    public void setSecondRestaurant(boolean secondRestaurant) { this.secondRestaurant = secondRestaurant; }
    public String getMenuItemId() { return menuItemId; }
    public void setMenuItemId(String menuItemId) { this.menuItemId = menuItemId; }
    public String getItemName() { return itemName; }
    public void setItemName(String itemName) { this.itemName = itemName; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public double getUnitPriceInr() { return unitPriceInr; }
    public void setUnitPriceInr(double unitPriceInr) { this.unitPriceInr = unitPriceInr; }
    public double getLineTotalInr() { return lineTotalInr; }
    public void setLineTotalInr(double lineTotalInr) { this.lineTotalInr = lineTotalInr; }
    public String getDataSource() { return dataSource; }
    public void setDataSource(String dataSource) { this.dataSource = dataSource; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public boolean isSimulated() { return Boolean.TRUE.equals(simulated); }
    public void setSimulated(boolean simulated) { this.simulated = simulated; }
    public Double getRestaurantLat() { return restaurantLat; }
    public void setRestaurantLat(Double restaurantLat) { this.restaurantLat = restaurantLat; }
    public Double getRestaurantLng() { return restaurantLng; }
    public void setRestaurantLng(Double restaurantLng) { this.restaurantLng = restaurantLng; }
    public Integer getPrepMinutes() { return prepMinutes; }
    public void setPrepMinutes(Integer prepMinutes) { this.prepMinutes = prepMinutes; }
    public boolean isUnavailable() { return Boolean.TRUE.equals(unavailable); }
    public void setUnavailable(boolean unavailable) { this.unavailable = unavailable; }
}
