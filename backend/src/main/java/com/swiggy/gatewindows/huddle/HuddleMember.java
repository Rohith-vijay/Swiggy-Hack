package com.swiggy.gatewindows.huddle;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * One student's place in a window.
 * Status: RESERVED (joined; can edit or leave free) → CONFIRMED (restaurant cutoff, final fee shown)
 * → PAID → PREPARING → ON_THE_WAY → ARRIVED → COLLECTED.
 * Branches: DROPPED_UNPAID (pay window ran out, dropped before ordering), FALLBACK_CHOICE (under the
 * minimum at cutoff) → NORMAL_DELIVERY or CANCELLED_FREE, REFUNDED (everything they ordered became unavailable).
 */
@Entity
@Table(name = "huddle_members")
public class HuddleMember {
    @Id
    private String id;
    private String poolId;
    private String memberId;
    private String memberName;
    private Boolean simulated;
    private String status = "RESERVED";
    /** Lowest delivery fee this member has been shown; they never pay more. */
    private Double lockedFeeInr;
    /** The member's restaurants when the lock was set; ordering from a new one resets the lock. */
    private String lockKey;
    private Double confirmedFeeInr;
    private Integer confirmedAtMinute;
    private Integer payDeadlineMinute;
    private Double normalDeliveryInr;
    private Double refundedInr;
    @Column(length = 500)
    private String note;
    private Instant joinedAt = Instant.now();

    public HuddleMember() {}

    public HuddleMember(String poolId, String memberId, String memberName, boolean simulated) {
        this.id = poolId + "|" + memberId;
        this.poolId = poolId;
        this.memberId = memberId;
        this.memberName = memberName;
        this.simulated = simulated;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getPoolId() { return poolId; }
    public void setPoolId(String poolId) { this.poolId = poolId; }
    public String getMemberId() { return memberId; }
    public void setMemberId(String memberId) { this.memberId = memberId; }
    public String getMemberName() { return memberName; }
    public void setMemberName(String memberName) { this.memberName = memberName; }
    public boolean isSimulated() { return Boolean.TRUE.equals(simulated); }
    public void setSimulated(boolean simulated) { this.simulated = simulated; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Double getLockedFeeInr() { return lockedFeeInr; }
    public void setLockedFeeInr(Double lockedFeeInr) { this.lockedFeeInr = lockedFeeInr; }
    public String getLockKey() { return lockKey; }
    public void setLockKey(String lockKey) { this.lockKey = lockKey; }
    public Double getConfirmedFeeInr() { return confirmedFeeInr; }
    public void setConfirmedFeeInr(Double confirmedFeeInr) { this.confirmedFeeInr = confirmedFeeInr; }
    public Integer getConfirmedAtMinute() { return confirmedAtMinute; }
    public void setConfirmedAtMinute(Integer confirmedAtMinute) { this.confirmedAtMinute = confirmedAtMinute; }
    public Integer getPayDeadlineMinute() { return payDeadlineMinute; }
    public void setPayDeadlineMinute(Integer payDeadlineMinute) { this.payDeadlineMinute = payDeadlineMinute; }
    public Double getNormalDeliveryInr() { return normalDeliveryInr; }
    public void setNormalDeliveryInr(Double normalDeliveryInr) { this.normalDeliveryInr = normalDeliveryInr; }
    public Double getRefundedInr() { return refundedInr; }
    public void setRefundedInr(Double refundedInr) { this.refundedInr = refundedInr; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public Instant getJoinedAt() { return joinedAt; }
    public void setJoinedAt(Instant joinedAt) { this.joinedAt = joinedAt; }
}
