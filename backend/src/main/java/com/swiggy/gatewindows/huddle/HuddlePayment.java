package com.swiggy.gatewindows.huddle;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "huddle_payments")
public class HuddlePayment {
    @Id
    private String id;
    private String poolId;
    private String memberId;
    private String memberName;
    private double foodSubtotalInr;
    private double deliveryShareInr;
    private Double platformFeeInr;
    private double creditAppliedInr = 0.0;
    private double totalPayableInr;
    @Column(length = 600)
    private String upiDeepLink;
    private String status = "PENDING"; // PENDING, MARKED_PAID, HOST_CONFIRMED, EXPIRED (unpaid at pay-window end)
    private Instant updatedAt = Instant.now();

    public HuddlePayment() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getPoolId() { return poolId; }
    public void setPoolId(String poolId) { this.poolId = poolId; }
    public String getMemberId() { return memberId; }
    public void setMemberId(String memberId) { this.memberId = memberId; }
    public String getMemberName() { return memberName; }
    public void setMemberName(String memberName) { this.memberName = memberName; }
    public double getFoodSubtotalInr() { return foodSubtotalInr; }
    public void setFoodSubtotalInr(double foodSubtotalInr) { this.foodSubtotalInr = foodSubtotalInr; }
    public double getDeliveryShareInr() { return deliveryShareInr; }
    public void setDeliveryShareInr(double deliveryShareInr) { this.deliveryShareInr = deliveryShareInr; }
    public Double getPlatformFeeInr() { return platformFeeInr; }
    public void setPlatformFeeInr(Double platformFeeInr) { this.platformFeeInr = platformFeeInr; }
    public double getCreditAppliedInr() { return creditAppliedInr; }
    public void setCreditAppliedInr(double creditAppliedInr) { this.creditAppliedInr = creditAppliedInr; }
    public double getTotalPayableInr() { return totalPayableInr; }
    public void setTotalPayableInr(double totalPayableInr) { this.totalPayableInr = totalPayableInr; }
    public String getUpiDeepLink() { return upiDeepLink; }
    public void setUpiDeepLink(String upiDeepLink) { this.upiDeepLink = upiDeepLink; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
