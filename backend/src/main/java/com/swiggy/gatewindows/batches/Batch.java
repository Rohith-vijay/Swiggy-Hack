package com.swiggy.gatewindows.batches;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "batches")
public class Batch {
    @Id
    private String id;
    private String batchCode;
    private String gateId;
    private String gateName;
    private String windowId;
    private String windowLabel;
    private String riderId;
    private String riderName;
    private int riderCapacity;
    private String status = "PLANNED"; // PLANNED, DISPATCHED, PICKUP_IN_PROGRESS, AT_CAMPUS_GATE, DELIVERED
    private double totalDistanceKm;
    private double baselineSoloDistanceKm;
    private double distanceSavedKm;
    private int totalTravelMinutes;
    private int totalWaitMinutes;
    private int bagDwellMinutes = 0;
    private int dispatchMinute = 0;
    private int gateArrivalMinute = 30;
    private double liveLat;
    private double liveLng;
    private int progressPct = 0;
    private String expectedGateArrivalStr;
    private boolean windowFeasible = true;
    private int latenessMinutes = 0;
    private double baselineFulfilmentCostInr;
    private double optimizedFulfilmentCostInr;
    private double estimatedSavingsInr;
    private double studentDiscountsInr;
    private double riderIncentiveInr;
    private double swiggyRetainedSavingsInr;
    private String solverUsed;
    @Column(length = 1000)
    private String groupingRationale;
    private String pickupSequenceCsv;
    private String orderIdsCsv;
    private String studentNamesCsv;
    private String restaurantNamesCsv;
    private Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "batch", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @OrderBy("sequenceNum ASC")
    private List<RouteStop> routeStops = new ArrayList<>();

    public Batch() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getBatchCode() { return batchCode; }
    public void setBatchCode(String batchCode) { this.batchCode = batchCode; }
    public String getGateId() { return gateId; }
    public void setGateId(String gateId) { this.gateId = gateId; }
    public String getGateName() { return gateName; }
    public void setGateName(String gateName) { this.gateName = gateName; }
    public String getWindowId() { return windowId; }
    public void setWindowId(String windowId) { this.windowId = windowId; }
    public String getWindowLabel() { return windowLabel; }
    public void setWindowLabel(String windowLabel) { this.windowLabel = windowLabel; }
    public String getRiderId() { return riderId; }
    public void setRiderId(String riderId) { this.riderId = riderId; }
    public String getRiderName() { return riderName; }
    public void setRiderName(String riderName) { this.riderName = riderName; }
    public int getRiderCapacity() { return riderCapacity; }
    public void setRiderCapacity(int riderCapacity) { this.riderCapacity = riderCapacity; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public double getTotalDistanceKm() { return totalDistanceKm; }
    public void setTotalDistanceKm(double totalDistanceKm) { this.totalDistanceKm = totalDistanceKm; }
    public double getBaselineSoloDistanceKm() { return baselineSoloDistanceKm; }
    public void setBaselineSoloDistanceKm(double baselineSoloDistanceKm) { this.baselineSoloDistanceKm = baselineSoloDistanceKm; }
    public double getDistanceSavedKm() { return distanceSavedKm; }
    public void setDistanceSavedKm(double distanceSavedKm) { this.distanceSavedKm = distanceSavedKm; }
    public int getTotalTravelMinutes() { return totalTravelMinutes; }
    public void setTotalTravelMinutes(int totalTravelMinutes) { this.totalTravelMinutes = totalTravelMinutes; }
    public int getTotalWaitMinutes() { return totalWaitMinutes; }
    public void setTotalWaitMinutes(int totalWaitMinutes) { this.totalWaitMinutes = totalWaitMinutes; }
    public int getBagDwellMinutes() { return bagDwellMinutes; }
    public void setBagDwellMinutes(int bagDwellMinutes) { this.bagDwellMinutes = bagDwellMinutes; }
    public int getDispatchMinute() { return dispatchMinute; }
    public void setDispatchMinute(int dispatchMinute) { this.dispatchMinute = dispatchMinute; }

    public String getDispatchTimeStr() {
        int totalMinutes = 20 * 60 + dispatchMinute;
        int hour24 = (totalMinutes / 60) % 24;
        int min = Math.floorMod(totalMinutes, 60);
        String ampm = hour24 >= 12 ? "PM" : "AM";
        int hour12 = hour24 % 12;
        if (hour12 == 0) hour12 = 12;
        return String.format("%d:%02d %s", hour12, min, ampm);
    }
    public int getGateArrivalMinute() { return gateArrivalMinute; }
    public void setGateArrivalMinute(int gateArrivalMinute) { this.gateArrivalMinute = gateArrivalMinute; }
    public double getLiveLat() { return liveLat; }
    public void setLiveLat(double liveLat) { this.liveLat = liveLat; }
    public double getLiveLng() { return liveLng; }
    public void setLiveLng(double liveLng) { this.liveLng = liveLng; }
    public int getProgressPct() { return progressPct; }
    public void setProgressPct(int progressPct) { this.progressPct = progressPct; }
    public String getExpectedGateArrivalStr() { return expectedGateArrivalStr; }
    public void setExpectedGateArrivalStr(String expectedGateArrivalStr) { this.expectedGateArrivalStr = expectedGateArrivalStr; }
    public boolean isWindowFeasible() { return windowFeasible; }
    public void setWindowFeasible(boolean windowFeasible) { this.windowFeasible = windowFeasible; }
    public int getLatenessMinutes() { return latenessMinutes; }
    public void setLatenessMinutes(int latenessMinutes) { this.latenessMinutes = latenessMinutes; }
    public double getBaselineFulfilmentCostInr() { return baselineFulfilmentCostInr; }
    public void setBaselineFulfilmentCostInr(double baselineFulfilmentCostInr) { this.baselineFulfilmentCostInr = baselineFulfilmentCostInr; }
    public double getOptimizedFulfilmentCostInr() { return optimizedFulfilmentCostInr; }
    public void setOptimizedFulfilmentCostInr(double optimizedFulfilmentCostInr) { this.optimizedFulfilmentCostInr = optimizedFulfilmentCostInr; }
    public double getEstimatedSavingsInr() { return estimatedSavingsInr; }
    public void setEstimatedSavingsInr(double estimatedSavingsInr) { this.estimatedSavingsInr = estimatedSavingsInr; }
    public double getStudentDiscountsInr() { return studentDiscountsInr; }
    public void setStudentDiscountsInr(double studentDiscountsInr) { this.studentDiscountsInr = studentDiscountsInr; }
    public double getRiderIncentiveInr() { return riderIncentiveInr; }
    public void setRiderIncentiveInr(double riderIncentiveInr) { this.riderIncentiveInr = riderIncentiveInr; }
    public double getSwiggyRetainedSavingsInr() { return swiggyRetainedSavingsInr; }
    public void setSwiggyRetainedSavingsInr(double swiggyRetainedSavingsInr) { this.swiggyRetainedSavingsInr = swiggyRetainedSavingsInr; }
    public String getSolverUsed() { return solverUsed; }
    public void setSolverUsed(String solverUsed) { this.solverUsed = solverUsed; }
    public String getGroupingRationale() { return groupingRationale; }
    public void setGroupingRationale(String groupingRationale) { this.groupingRationale = groupingRationale; }
    public String getPickupSequenceCsv() { return pickupSequenceCsv; }
    public void setPickupSequenceCsv(String pickupSequenceCsv) { this.pickupSequenceCsv = pickupSequenceCsv; }
    public String getOrderIdsCsv() { return orderIdsCsv; }
    public void setOrderIdsCsv(String orderIdsCsv) { this.orderIdsCsv = orderIdsCsv; }
    public String getStudentNamesCsv() { return studentNamesCsv; }
    public void setStudentNamesCsv(String studentNamesCsv) { this.studentNamesCsv = studentNamesCsv; }
    public String getRestaurantNamesCsv() { return restaurantNamesCsv; }
    public void setRestaurantNamesCsv(String restaurantNamesCsv) { this.restaurantNamesCsv = restaurantNamesCsv; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public List<RouteStop> getRouteStops() { return routeStops; }
    public void setRouteStops(List<RouteStop> routeStops) { this.routeStops = routeStops; }
}
