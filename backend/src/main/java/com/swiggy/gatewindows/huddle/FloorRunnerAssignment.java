package com.swiggy.gatewindows.huddle;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "huddle_runner_assignments")
public class FloorRunnerAssignment {
    @Id
    private String id;
    private String poolId;
    private String memberId;
    private String runnerName;
    private double rewardInr = 15.0;
    private String rewardLabel = "+₹15 Swiggy Money (proposed)";
    private String status = "ASSIGNED"; // ASSIGNED, COLLECTED
    @Column(length = 1000)
    private String checkedOrderIdsCsv = "";
    private Instant assignedAt = Instant.now();

    public FloorRunnerAssignment() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getPoolId() { return poolId; }
    public void setPoolId(String poolId) { this.poolId = poolId; }
    public String getMemberId() { return memberId; }
    public void setMemberId(String memberId) { this.memberId = memberId; }
    public String getRunnerName() { return runnerName; }
    public void setRunnerName(String runnerName) { this.runnerName = runnerName; }
    public double getRewardInr() { return rewardInr; }
    public void setRewardInr(double rewardInr) { this.rewardInr = rewardInr; }
    public String getRewardLabel() { return rewardLabel; }
    public void setRewardLabel(String rewardLabel) { this.rewardLabel = rewardLabel; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getCheckedOrderIdsCsv() { return checkedOrderIdsCsv; }
    public void setCheckedOrderIdsCsv(String checkedOrderIdsCsv) { this.checkedOrderIdsCsv = checkedOrderIdsCsv; }
    public Instant getAssignedAt() { return assignedAt; }
    public void setAssignedAt(Instant assignedAt) { this.assignedAt = assignedAt; }
}
