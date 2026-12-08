package com.swiggy.gatewindows.huddle;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "huddle_credits")
public class WindowCredit {
    @Id
    private String id;
    private String poolId;
    private String memberId;
    private String memberName;
    private double amountInr;
    private String reason;
    private Instant issuedAt = Instant.now();

    public WindowCredit() {}

    public WindowCredit(String id, String poolId, String memberId, String memberName, double amountInr, String reason) {
        this.id = id;
        this.poolId = poolId;
        this.memberId = memberId;
        this.memberName = memberName;
        this.amountInr = amountInr;
        this.reason = reason;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getPoolId() { return poolId; }
    public void setPoolId(String poolId) { this.poolId = poolId; }
    public String getMemberId() { return memberId; }
    public void setMemberId(String memberId) { this.memberId = memberId; }
    public String getMemberName() { return memberName; }
    public void setMemberName(String memberName) { this.memberName = memberName; }
    public double getAmountInr() { return amountInr; }
    public void setAmountInr(double amountInr) { this.amountInr = amountInr; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public Instant getIssuedAt() { return issuedAt; }
    public void setIssuedAt(Instant issuedAt) { this.issuedAt = issuedAt; }
}
