package com.swiggy.gatewindows.huddle;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "huddle_pools")
public class HuddlePool {
    @Id
    private String id;
    private String hostelGroupId;
    private String windowId;
    private String gateId;
    private String gateName;
    private String windowLabel;
    private int startMinuteOffset;
    private int endMinuteOffset;
    private int cutoffMinuteOffset;
    private int minPoolSize = 3;
    private String status = "OPEN"; // OPEN, CUTOFF, OPTIMISED, ORDERED, DISPATCHED, DELIVERED, MISSED, CREDITED, FALLBACK, CANCELLED
    private String triggerSource = "MANUAL"; // MANUAL or MESS_GAP
    private String primaryRestaurantId;
    private String primaryRestaurantName;
    private String secondRestaurantId;
    private String secondRestaurantName;
    private int memberCount = 0;
    private int simulatedExternalJoins = 0;
    private double perMemberFeeInr = 30.0;
    private int expectedJoinsForecast = 0;
    private boolean dryRun = true;
    private String dataSource = "SAMPLE_DATA";
    private int tripsBefore = 0;
    private int tripsAfter = 0;
    private int tripsSaved = 0;
    private double riderPayoutInr = 0.0;
    @Column(length = 400)
    private String payoutBreakdown;
    @Column(name = "cook_schedules_v2", length = 8000)
    private String cookSchedulesJson;
    @Column(name = "route_stops_v2", length = 16000)
    private String routeStopsJson;
    @Column(length = 500)
    private String fallbackReason;
    private double promisedCreditInr = 25.0;
    private double issuedCreditInr = 0.0;
    private String runnerStatus = "NONE"; // NONE, ASSIGNED, COLLECTED
    private Instant createdAt = Instant.now();
    // Nullable so existing local databases upgrade cleanly.
    private Integer plannedArrivalMinute;
    private Integer arrivedMinute;
    private Instant arrivedAt;
    private Integer simClockOffsetMinutes = 0;
    private String solver;
    private Boolean routeApproximate;
    @Column(length = 300)
    private String statusTrail;
    @Column(name = "quote_v2", length = 16000)
    private String quoteJson;
    /** Simulated "now" for this window, minutes from 8:00 PM. */
    private Integer clockMinute;
    /** Per restaurant: LOCKED (cutoff reached) or SENT (order sent after the pay window), with the minute. */
    @Column(name = "restaurant_state_v1", length = 8000)
    private String restaurantStateJson;
    private Integer pickupCount;

    public HuddlePool() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getHostelGroupId() { return hostelGroupId; }
    public void setHostelGroupId(String hostelGroupId) { this.hostelGroupId = hostelGroupId; }
    public String getWindowId() { return windowId; }
    public void setWindowId(String windowId) { this.windowId = windowId; }
    public String getGateId() { return gateId; }
    public void setGateId(String gateId) { this.gateId = gateId; }
    public String getGateName() { return gateName; }
    public void setGateName(String gateName) { this.gateName = gateName; }
    public String getWindowLabel() { return windowLabel; }
    public void setWindowLabel(String windowLabel) { this.windowLabel = windowLabel; }
    public int getStartMinuteOffset() { return startMinuteOffset; }
    public void setStartMinuteOffset(int startMinuteOffset) { this.startMinuteOffset = startMinuteOffset; }
    public int getEndMinuteOffset() { return endMinuteOffset; }
    public void setEndMinuteOffset(int endMinuteOffset) { this.endMinuteOffset = endMinuteOffset; }
    public int getCutoffMinuteOffset() { return cutoffMinuteOffset; }
    public void setCutoffMinuteOffset(int cutoffMinuteOffset) { this.cutoffMinuteOffset = cutoffMinuteOffset; }
    public int getMinPoolSize() { return minPoolSize; }
    public void setMinPoolSize(int minPoolSize) { this.minPoolSize = minPoolSize; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getTriggerSource() { return triggerSource; }
    public void setTriggerSource(String triggerSource) { this.triggerSource = triggerSource; }
    public String getPrimaryRestaurantId() { return primaryRestaurantId; }
    public void setPrimaryRestaurantId(String primaryRestaurantId) { this.primaryRestaurantId = primaryRestaurantId; }
    public String getPrimaryRestaurantName() { return primaryRestaurantName; }
    public void setPrimaryRestaurantName(String primaryRestaurantName) { this.primaryRestaurantName = primaryRestaurantName; }
    public String getSecondRestaurantId() { return secondRestaurantId; }
    public void setSecondRestaurantId(String secondRestaurantId) { this.secondRestaurantId = secondRestaurantId; }
    public String getSecondRestaurantName() { return secondRestaurantName; }
    public void setSecondRestaurantName(String secondRestaurantName) { this.secondRestaurantName = secondRestaurantName; }
    public int getMemberCount() { return memberCount; }
    public void setMemberCount(int memberCount) { this.memberCount = memberCount; }
    public int getSimulatedExternalJoins() { return simulatedExternalJoins; }
    public void setSimulatedExternalJoins(int simulatedExternalJoins) { this.simulatedExternalJoins = simulatedExternalJoins; }
    public double getPerMemberFeeInr() { return perMemberFeeInr; }
    public void setPerMemberFeeInr(double perMemberFeeInr) { this.perMemberFeeInr = perMemberFeeInr; }
    public int getExpectedJoinsForecast() { return expectedJoinsForecast; }
    public void setExpectedJoinsForecast(int expectedJoinsForecast) { this.expectedJoinsForecast = expectedJoinsForecast; }
    public boolean isDryRun() { return dryRun; }
    public void setDryRun(boolean dryRun) { this.dryRun = dryRun; }
    public String getDataSource() { return dataSource; }
    public void setDataSource(String dataSource) { this.dataSource = dataSource; }
    public int getTripsBefore() { return tripsBefore; }
    public void setTripsBefore(int tripsBefore) { this.tripsBefore = tripsBefore; }
    public int getTripsAfter() { return tripsAfter; }
    public void setTripsAfter(int tripsAfter) { this.tripsAfter = tripsAfter; }
    public int getTripsSaved() { return tripsSaved; }
    public void setTripsSaved(int tripsSaved) { this.tripsSaved = tripsSaved; }
    public double getRiderPayoutInr() { return riderPayoutInr; }
    public void setRiderPayoutInr(double riderPayoutInr) { this.riderPayoutInr = riderPayoutInr; }
    public String getPayoutBreakdown() { return payoutBreakdown; }
    public void setPayoutBreakdown(String payoutBreakdown) { this.payoutBreakdown = payoutBreakdown; }
    public String getCookSchedulesJson() { return cookSchedulesJson; }
    public void setCookSchedulesJson(String cookSchedulesJson) { this.cookSchedulesJson = cookSchedulesJson; }
    public String getRouteStopsJson() { return routeStopsJson; }
    public void setRouteStopsJson(String routeStopsJson) { this.routeStopsJson = routeStopsJson; }
    public String getFallbackReason() { return fallbackReason; }
    public void setFallbackReason(String fallbackReason) { this.fallbackReason = fallbackReason; }
    public double getPromisedCreditInr() { return promisedCreditInr; }
    public void setPromisedCreditInr(double promisedCreditInr) { this.promisedCreditInr = promisedCreditInr; }
    public double getIssuedCreditInr() { return issuedCreditInr; }
    public void setIssuedCreditInr(double issuedCreditInr) { this.issuedCreditInr = issuedCreditInr; }
    public String getRunnerStatus() { return runnerStatus; }
    public void setRunnerStatus(String runnerStatus) { this.runnerStatus = runnerStatus; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Integer getPlannedArrivalMinute() { return plannedArrivalMinute; }
    public void setPlannedArrivalMinute(Integer plannedArrivalMinute) { this.plannedArrivalMinute = plannedArrivalMinute; }
    public Integer getArrivedMinute() { return arrivedMinute; }
    public void setArrivedMinute(Integer arrivedMinute) { this.arrivedMinute = arrivedMinute; }
    public Instant getArrivedAt() { return arrivedAt; }
    public void setArrivedAt(Instant arrivedAt) { this.arrivedAt = arrivedAt; }
    public Integer getSimClockOffsetMinutes() { return simClockOffsetMinutes; }
    public void setSimClockOffsetMinutes(Integer simClockOffsetMinutes) { this.simClockOffsetMinutes = simClockOffsetMinutes; }
    public String getSolver() { return solver; }
    public void setSolver(String solver) { this.solver = solver; }
    public Boolean getRouteApproximate() { return routeApproximate; }
    public void setRouteApproximate(Boolean routeApproximate) { this.routeApproximate = routeApproximate; }
    public String getStatusTrail() { return statusTrail; }
    public void setStatusTrail(String statusTrail) { this.statusTrail = statusTrail; }
    public String getQuoteJson() { return quoteJson; }
    public void setQuoteJson(String quoteJson) { this.quoteJson = quoteJson; }
    public Integer getClockMinute() { return clockMinute; }
    public void setClockMinute(Integer clockMinute) { this.clockMinute = clockMinute; }
    public String getRestaurantStateJson() { return restaurantStateJson; }
    public void setRestaurantStateJson(String restaurantStateJson) { this.restaurantStateJson = restaurantStateJson; }
    public Integer getPickupCount() { return pickupCount; }
    public void setPickupCount(Integer pickupCount) { this.pickupCount = pickupCount; }
}
