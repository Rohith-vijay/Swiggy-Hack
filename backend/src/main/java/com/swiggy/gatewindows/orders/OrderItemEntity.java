package com.swiggy.gatewindows.orders;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

@Entity
@Table(name = "order_items")
public class OrderItemEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    @JsonIgnore
    private CustomerOrder order;

    private String menuItemId;
    private String itemName;
    private int quantity;
    private double unitPriceInr;
    private double lineTotalInr;

    public OrderItemEntity() {}

    public OrderItemEntity(CustomerOrder order, String menuItemId, String itemName, int quantity, double unitPriceInr) {
        this.order = order;
        this.menuItemId = menuItemId;
        this.itemName = itemName;
        this.quantity = quantity;
        this.unitPriceInr = unitPriceInr;
        this.lineTotalInr = Math.round(unitPriceInr * quantity * 100.0) / 100.0;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public CustomerOrder getOrder() { return order; }
    public void setOrder(CustomerOrder order) { this.order = order; }
    public String getMenuItemId() { return menuItemId; }
    public void setMenuItemId(String menuItemId) { this.menuItemId = menuItemId; }
    public String getItemName() { return itemName; }
    public void setItemName(String itemName) { this.itemName = itemName; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public double getUnitPriceInr() { return unitPriceInr; }
    public void setUnitPriceInr(double unitPriceInr) { this.unitPriceInr = unitPriceInr; }
    public double getLineTotalInr() { return lineTotalInr; }
    public void setLineTotalInr(double lineTotalInr) { this.lineTotalInr = lineTotalInr; }
}
