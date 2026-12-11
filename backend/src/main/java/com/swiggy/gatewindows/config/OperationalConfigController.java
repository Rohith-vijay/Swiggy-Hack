package com.swiggy.gatewindows.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/config")
public class OperationalConfigController {

    public static class OperationalSettings {
        public int windowDurationMinutes = 15;
        public int maxOrdersPerBatch = 3;
        public double maxDetourKm = 2.5;
        public int maxBagDwellMinutes = 20;
        public int maxRiderWaitMinutes = 12;
        public int prepBufferMinutes = 3;
        public double studentDiscountInr = 4.0;
        public double riderIncentiveInr = 2.0;

        // Huddle Windows illustrative pricing & lifecycle config (NOT Swiggy confidential financials)
        // Fee = dropCost / all members + pickupCost / members at your restaurant, never below the floor.
        // Defaults chosen so pooled fees cover rider pay and the runner reward from 3 members up.
        public double pickupCostInr = 35.0;
        public double dropCostInr = 30.0;
        public double floorFeeInr = 15.0;
        public double soloDeliveryCostInr = 45.0;   // what one solo trip costs to deliver (assumed)
        public double soloDeliveryFeeInr = 45.0;    // what a student pays for it, sample windows only (assumed)
        // Swiggy's published company-wide figures, not measured for this product.
        public double platformFeeInr = 17.58;       // per order incl. GST, since March 2026
        public double takeRatePct = 26.1;           // food delivery take rate, Q2 FY27
        public double illustrativeOrderValueInr = 250.0;
        public int maxItemsPerRun = 10;
        public int minPoolSize = 3;
        public int cutoffLeadMinutes = 40;
        public double missedCreditInr = 25.0;
        public double runnerRewardInr = 15.0;        // proposed reward for the delegate / floor runner
        public int pickupGraceMinutes = 5;           // then the bag goes to the delegate/runner or the gate shelf
        // Rider bag: orders (one member's cart at one restaurant) per run. When full, another run is added to the
        // same window; the window never closes because of it.
        public int riderRunCapacity = 12;
        // Kitchen: orders one restaurant takes for one window. When full only that restaurant shows "Full".
        public int restaurantCapacityPerWindow = 40;
        public int maxRestaurantsPerWindow = 4;      // route length and food age, not headcount
        // Per-restaurant cutoff = window start - (prep + travel + buffer). Buffer covers the pay window.
        public int cutoffBufferMinutes = 10;
        public int payWindowMinutes = 5;
        // Share of each member's saving that goes to the member; the rest is Swiggy's delivery surplus.
        public double memberSavingSharePct = 60.0;
        // Prototype-only Swiggy MCP limit: one account, one restaurant, this much per cart.
        public double mcpCartCapInr = 1000.0;
        public double riderPickupPayInr = 20.0;
        public double riderDropPayInr = 15.0;
        public double riderItemBonusInr = 4.0;
        public double messAutoOpenThreshold = 2.5;
        public int messMinVotes = 2;
    }

    private final ObjectMapper objectMapper;
    private volatile OperationalSettings settings = new OperationalSettings();

    public OperationalConfigController(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @GetMapping
    public OperationalSettings getSettings() {
        return settings;
    }

    /** Applies only the fields that were sent; everything else keeps its current value. */
    @PostMapping
    public synchronized OperationalSettings updateSettings(@RequestBody Map<String, Object> changes) {
        OperationalSettings next;
        try {
            next = objectMapper.convertValue(settings, OperationalSettings.class);
            objectMapper.updateValue(next, changes);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Unknown or invalid setting: " + ex.getMessage());
        }
        next.windowDurationMinutes = clamp(next.windowDurationMinutes, 10, 30);
        next.maxOrdersPerBatch = clamp(next.maxOrdersPerBatch, 1, 6);
        next.maxDetourKm = clamp(next.maxDetourKm, 0.5, 10.0);
        next.maxBagDwellMinutes = clamp(next.maxBagDwellMinutes, 8, 40);
        next.maxRiderWaitMinutes = clamp(next.maxRiderWaitMinutes, 5, 30);
        next.prepBufferMinutes = clamp(next.prepBufferMinutes, 1, 10);
        next.studentDiscountInr = clamp(next.studentDiscountInr, 0.0, 15.0);
        next.riderIncentiveInr = clamp(next.riderIncentiveInr, 0.0, 15.0);
        next.pickupCostInr = clamp(next.pickupCostInr, 0.0, 100.0);
        next.dropCostInr = clamp(next.dropCostInr, 0.0, 100.0);
        next.floorFeeInr = clamp(next.floorFeeInr, 0.0, 60.0);
        next.soloDeliveryCostInr = clamp(next.soloDeliveryCostInr, 10.0, 150.0);
        next.soloDeliveryFeeInr = clamp(next.soloDeliveryFeeInr, 0.0, 150.0);
        next.platformFeeInr = clamp(next.platformFeeInr, 0.0, 50.0);
        next.takeRatePct = clamp(next.takeRatePct, 0.0, 40.0);
        next.illustrativeOrderValueInr = clamp(next.illustrativeOrderValueInr, 50.0, 1000.0);
        next.maxItemsPerRun = clamp(next.maxItemsPerRun, 2, 20);
        next.minPoolSize = clamp(next.minPoolSize, 2, 10);
        next.cutoffLeadMinutes = clamp(next.cutoffLeadMinutes, 15, 90);
        next.missedCreditInr = clamp(next.missedCreditInr, 0.0, 100.0);
        next.runnerRewardInr = clamp(next.runnerRewardInr, 0.0, 100.0);
        next.pickupGraceMinutes = clamp(next.pickupGraceMinutes, 0, 15);
        next.riderRunCapacity = clamp(next.riderRunCapacity, 2, 20);
        next.restaurantCapacityPerWindow = clamp(next.restaurantCapacityPerWindow, 1, 500);
        next.maxRestaurantsPerWindow = clamp(next.maxRestaurantsPerWindow, 1, 8);
        next.cutoffBufferMinutes = clamp(next.cutoffBufferMinutes, 0, 30);
        next.payWindowMinutes = clamp(next.payWindowMinutes, 1, 15);
        next.memberSavingSharePct = clamp(next.memberSavingSharePct, 0.0, 100.0);
        next.mcpCartCapInr = clamp(next.mcpCartCapInr, 100.0, 5000.0);
        next.riderPickupPayInr = clamp(next.riderPickupPayInr, 0.0, 100.0);
        next.riderDropPayInr = clamp(next.riderDropPayInr, 0.0, 100.0);
        next.riderItemBonusInr = clamp(next.riderItemBonusInr, 0.0, 30.0);
        next.messAutoOpenThreshold = clamp(next.messAutoOpenThreshold, 1.0, 5.0);
        next.messMinVotes = clamp(next.messMinVotes, 1, 10);
        this.settings = next;
        return next;
    }

    public OperationalSettings current() {
        return settings;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
