package com.swiggy.gatewindows.orders;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
public class CustomerOrder {
    @Id
    private String id;
    @Column(unique = true)
    private String clientRequestId;
    private String studentId;
    private String studentName;
    private String restaurantId;
    private String restaurantName;
    private String deliveryMode; // GATE_WINDOW or ASAP
    private String gateId;
    private String gateName;
    private String windowId;
    private String windowLabel;
    private String gateWindowId;
    private Integer windowStartMinute;
    private Integer windowEndMinute;
    private int placedAtMinute = 0;
    private int prepTimeMinutes;
    private double itemTotalInr;
    private double deliveryFeeInr;
    private double studentDiscountInr;
    private double taxesInr;
    private double totalPayableInr;
    private String paymentMethod = "Cash";
    private String status; // PLACED, PREPARING, BATCH_ASSIGNED, PICKUP_IN_PROGRESS, AT_CAMPUS_GATE, DELIVERED, UNFEASIBLE_WINDOW
    private String batchId;
    @Column(length = 500)
    private String splitReason;
    private String dataSource = "SIMULATED_DEMO"; // SIMULATED_DEMO or SWIGGY_MCP_LIVE
    private String swiggyMcpOrderId;
    private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<OrderItemEntity> items = new ArrayList<>();

    public CustomerOrder() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getClientRequestId() { return clientRequestId; }
    public void setClientRequestId(String clientRequestId) { this.clientRequestId = clientRequestId; }
    public String getStudentId() { return studentId; }
    public void setStudentId(String studentId) { this.studentId = studentId; }
    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }
    public String getRestaurantId() { return restaurantId; }
    public void setRestaurantId(String restaurantId) { this.restaurantId = restaurantId; }
    public String getRestaurantName() { return restaurantName; }
    public void setRestaurantName(String restaurantName) { this.restaurantName = restaurantName; }
    public String getDeliveryMode() { return deliveryMode; }
    public void setDeliveryMode(String deliveryMode) { this.deliveryMode = deliveryMode; }
    public String getGateId() { return gateId; }
    public void setGateId(String gateId) { this.gateId = gateId; }
    public String getGateName() { return gateName; }
    public void setGateName(String gateName) { this.gateName = gateName; }
    public String getWindowId() { return windowId; }
    public void setWindowId(String windowId) { this.windowId = windowId; }
    public String getWindowLabel() { return windowLabel; }
    public void setWindowLabel(String windowLabel) { this.windowLabel = windowLabel; }
    public String getGateWindowId() { return gateWindowId; }
    public void setGateWindowId(String gateWindowId) { this.gateWindowId = gateWindowId; }
    public Integer getWindowStartMinute() { return windowStartMinute; }
    public void setWindowStartMinute(Integer windowStartMinute) { this.windowStartMinute = windowStartMinute; }
    public Integer getWindowEndMinute() { return windowEndMinute; }
    public void setWindowEndMinute(Integer windowEndMinute) { this.windowEndMinute = windowEndMinute; }
    public int getPlacedAtMinute() { return placedAtMinute; }
    public void setPlacedAtMinute(int placedAtMinute) { this.placedAtMinute = placedAtMinute; }
    public int getPrepTimeMinutes() { return prepTimeMinutes; }
    public void setPrepTimeMinutes(int prepTimeMinutes) { this.prepTimeMinutes = prepTimeMinutes; }
    public double getItemTotalInr() { return itemTotalInr; }
    public void setItemTotalInr(double itemTotalInr) { this.itemTotalInr = itemTotalInr; }
    public double getDeliveryFeeInr() { return deliveryFeeInr; }
    public void setDeliveryFeeInr(double deliveryFeeInr) { this.deliveryFeeInr = deliveryFeeInr; }
    public double getStudentDiscountInr() { return studentDiscountInr; }
    public void setStudentDiscountInr(double studentDiscountInr) { this.studentDiscountInr = studentDiscountInr; }
    public double getTaxesInr() { return taxesInr; }
    public void setTaxesInr(double taxesInr) { this.taxesInr = taxesInr; }
    public double getTotalPayableInr() { return totalPayableInr; }
    public void setTotalPayableInr(double totalPayableInr) { this.totalPayableInr = totalPayableInr; }
    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getBatchId() { return batchId; }
    public void setBatchId(String batchId) { this.batchId = batchId; }
    public String getSplitReason() { return splitReason; }
    public void setSplitReason(String splitReason) { this.splitReason = splitReason; }
    public String getDataSource() { return dataSource; }
    public void setDataSource(String dataSource) { this.dataSource = dataSource; }
    public String getSwiggyMcpOrderId() { return swiggyMcpOrderId; }
    public void setSwiggyMcpOrderId(String swiggyMcpOrderId) { this.swiggyMcpOrderId = swiggyMcpOrderId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public List<OrderItemEntity> getItems() { return items; }
    public void setItems(List<OrderItemEntity> items) { this.items = items; }
}
