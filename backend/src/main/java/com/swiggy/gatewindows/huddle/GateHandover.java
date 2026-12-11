package com.swiggy.gatewindows.huddle;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "huddle_gate_handovers")
public class GateHandover {
    @Id
    private String id;
    private String poolId;
    private String memberId;
    private String memberName;
    @Column(length = 600)
    private String itemsSummary;
    private String secretCode;
    private String trustedMemberId;
    private String trustedMemberName;
    private String status = "PENDING"; // PENDING, READY, COLLECTED
    private String collectedByMemberId;
    private String collectedByName;
    private int delayMinutes = 0;
    private double lateFeeInr = 0.0;
    private Instant collectedAt;
    /** WITH_RIDER, AT_GATE, then after the grace period WITH_DELEGATE, WITH_RUNNER or ON_SHELF. */
    private String bagLocation;

    public GateHandover() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getPoolId() { return poolId; }
    public void setPoolId(String poolId) { this.poolId = poolId; }
    public String getMemberId() { return memberId; }
    public void setMemberId(String memberId) { this.memberId = memberId; }
    public String getMemberName() { return memberName; }
    public void setMemberName(String memberName) { this.memberName = memberName; }
    public String getItemsSummary() { return itemsSummary; }
    public void setItemsSummary(String itemsSummary) { this.itemsSummary = itemsSummary; }
    public String getSecretCode() { return secretCode; }
    public void setSecretCode(String secretCode) { this.secretCode = secretCode; }
    public String getTrustedMemberId() { return trustedMemberId; }
    public void setTrustedMemberId(String trustedMemberId) { this.trustedMemberId = trustedMemberId; }
    public String getTrustedMemberName() { return trustedMemberName; }
    public void setTrustedMemberName(String trustedMemberName) { this.trustedMemberName = trustedMemberName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getCollectedByMemberId() { return collectedByMemberId; }
    public void setCollectedByMemberId(String collectedByMemberId) { this.collectedByMemberId = collectedByMemberId; }
    public String getCollectedByName() { return collectedByName; }
    public void setCollectedByName(String collectedByName) { this.collectedByName = collectedByName; }
    public int getDelayMinutes() { return delayMinutes; }
    public void setDelayMinutes(int delayMinutes) { this.delayMinutes = delayMinutes; }
    public double getLateFeeInr() { return lateFeeInr; }
    public void setLateFeeInr(double lateFeeInr) { this.lateFeeInr = lateFeeInr; }
    public Instant getCollectedAt() { return collectedAt; }
    public void setCollectedAt(Instant collectedAt) { this.collectedAt = collectedAt; }
    public String getBagLocation() { return bagLocation; }
    public void setBagLocation(String bagLocation) { this.bagLocation = bagLocation; }
}
