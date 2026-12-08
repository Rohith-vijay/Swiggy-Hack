package com.swiggy.gatewindows.analytics;

import com.swiggy.gatewindows.batches.Batch;
import com.swiggy.gatewindows.batches.BatchRepository;
import com.swiggy.gatewindows.orders.CustomerOrder;
import com.swiggy.gatewindows.orders.CustomerOrderRepository;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
public class BusinessModelService {

    private final CustomerOrderRepository orderRepository;
    private final BatchRepository batchRepository;

    public BusinessModelService(CustomerOrderRepository orderRepository, BatchRepository batchRepository) {
        this.orderRepository = orderRepository;
        this.batchRepository = batchRepository;
    }

    public static class Assumptions {
        public int hostelStudents = 10000;
        public int monthlyOrders = 16000;
        public double avgOrderValueInr = 250.0;
        public double adoptionRatePct = 30.0;
        public double incrementalOrderGrowthPct = 10.0;
        public double normalFulfilmentCostInr = 45.0;
        public double costReductionPct = 20.0;
        public double studentDiscountInr = 4.0;
        public double riderIncentiveInr = 2.0;
        public double incrementalContributionPerOrderInr = 18.0;
    }

    public Map<String, Object> calculateImpact(Assumptions a) {
        // 1. Actual Prototype Session Metrics (Observed in current database)
        List<CustomerOrder> orders = orderRepository.findAll();
        List<Batch> batches = batchRepository.findAll();

        long totalOrders = orders.size();
        long gateWindowOrders = orders.stream().filter(o -> "GATE_WINDOW".equals(o.getDeliveryMode())).count();
        long coordinatedOrders = batches.stream()
                .filter(b -> b.getOrderIdsCsv() != null && b.getOrderIdsCsv().split(",").length > 1)
                .mapToLong(b -> b.getOrderIdsCsv().split(",").length)
                .sum();
        double avgBatchSize = batches.isEmpty() ? 0.0
                : Math.round((double) batches.stream()
                        .filter(b -> b.getOrderIdsCsv() != null && !b.getOrderIdsCsv().isBlank())
                        .mapToInt(b -> b.getOrderIdsCsv().split(",").length)
                        .sum() / batches.size() * 100.0) / 100.0;

        double sessionBaselineCost = batches.stream().mapToDouble(Batch::getBaselineFulfilmentCostInr).sum();
        double sessionOptimizedCost = batches.stream().mapToDouble(Batch::getOptimizedFulfilmentCostInr).sum();
        double sessionSavings = batches.stream().mapToDouble(Batch::getEstimatedSavingsInr).sum();
        double sessionStudentDiscounts = batches.stream().mapToDouble(Batch::getStudentDiscountsInr).sum();
        double sessionRiderIncentives = batches.stream().mapToDouble(Batch::getRiderIncentiveInr).sum();
        double sessionSwiggyRetained = batches.stream().mapToDouble(Batch::getSwiggyRetainedSavingsInr).sum();
        double sessionDistSavedKm = batches.stream().mapToDouble(Batch::getDistanceSavedKm).sum();

        Map<String, Object> actualSession = new LinkedHashMap<>();
        actualSession.put("label", "PROTOTYPE_SIMULATION_OUTPUT (Synthetic Seed + OR-Tools Model — NOT Measured Swiggy Savings or Demand)");
        actualSession.put("isSimulatedModelOutput", true);
        actualSession.put("totalOrders", totalOrders);
        actualSession.put("gateWindowOrders", gateWindowOrders);
        actualSession.put("adoptionRatePct", totalOrders == 0 ? 0.0 : Math.round((gateWindowOrders * 100.0 / totalOrders) * 10.0) / 10.0);
        actualSession.put("ordersCoordinated", coordinatedOrders);
        actualSession.put("activeBatches", batches.size());
        actualSession.put("averageBatchSize", avgBatchSize);
        actualSession.put("distanceSavedKm", Math.round(sessionDistSavedKm * 100.0) / 100.0);
        actualSession.put("baselineFulfilmentCostInr", round2(sessionBaselineCost));
        actualSession.put("optimizedFulfilmentCostInr", round2(sessionOptimizedCost));
        actualSession.put("estimatedSavingsInr", round2(sessionSavings));
        actualSession.put("studentDiscountsInr", round2(sessionStudentDiscounts));
        actualSession.put("riderIncentivesInr", round2(sessionRiderIncentives));
        actualSession.put("swiggyRetainedContributionInr", round2(sessionSwiggyRetained));

        // 2. Illustrative Monthly Campus Model (Editable Assumptions, NOT verified Swiggy financials)
        Map<String, Object> baseProjection = computeScenario("Base (Illustrative)", a);

        Assumptions low = copy(a);
        low.adoptionRatePct = Math.max(5.0, a.adoptionRatePct * 0.6);
        low.costReductionPct = Math.max(8.0, a.costReductionPct * 0.75);
        low.incrementalOrderGrowthPct = Math.max(2.0, a.incrementalOrderGrowthPct * 0.5);

        Assumptions high = copy(a);
        high.adoptionRatePct = Math.min(70.0, a.adoptionRatePct * 1.4);
        high.costReductionPct = Math.min(35.0, a.costReductionPct * 1.25);
        high.incrementalOrderGrowthPct = Math.min(25.0, a.incrementalOrderGrowthPct * 1.5);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("disclaimer", "SIMULATION MODEL NOTICE: Both the live prototype session metrics (seeded orders & OR-Tools output) and the monthly scenarios use synthetic/illustrative assumptions for a sample 10,000-student campus. Neither represents measured Swiggy customer adoption, demand, or financial savings. Published Swiggy FY26 food figures are shown separately.");
        out.put("swiggyOfficialContext", Map.of(
                "fy26FoodGovInrCrores", 34593,
                "fy26FoodOrdersMillions", 714.3,
                "fy26FoodAovInr", 484,
                "fy26FoodContribMarginPct", 7.5,
                "fy26FoodAdjEbitdaPct", 2.9,
                "platformFeeInr", 17.58
        ));
        out.put("assumptions", a);
        out.put("actualSessionMetrics", actualSession);
        out.put("baseProjection", baseProjection);
        out.put("scenarios", List.of(
                computeScenario("Low Case", low),
                baseProjection,
                computeScenario("High Case", high)
        ));
        return out;
    }

    public Map<String, Object> computeScenario(String name, Assumptions a) {
        double baseMonthlyGov = a.monthlyOrders * a.avgOrderValueInr;
        double coordinatedOrders = Math.round(a.monthlyOrders * (a.adoptionRatePct / 100.0));
        double savingPerCoordinatedOrder = round2(a.normalFulfilmentCostInr * (a.costReductionPct / 100.0));
        double swiggyRetainedPerOrder = round2(savingPerCoordinatedOrder - a.studentDiscountInr - a.riderIncentiveInr);

        // Savings on existing baseline orders that convert to Gate Windows
        double grossDeliverySavings = round2(coordinatedOrders * savingPerCoordinatedOrder);
        double totalStudentDiscounts = round2(coordinatedOrders * a.studentDiscountInr);
        double totalRiderIncentives = round2(coordinatedOrders * a.riderIncentiveInr);
        double swiggyRetainedSavings = round2(coordinatedOrders * swiggyRetainedPerOrder);

        // Incremental orders generated (tracked on incremental volume only, NO double-counting of baseline savings)
        double additionalOrders = Math.round(a.monthlyOrders * (a.incrementalOrderGrowthPct / 100.0));
        double incrementalGov = round2(additionalOrders * a.avgOrderValueInr);
        double incrementalOrderContribution = round2(additionalOrders * a.incrementalContributionPerOrderInr);

        double combinedMonthlyContribution = round2(swiggyRetainedSavings + incrementalOrderContribution);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("scenarioName", name);
        m.put("isIllustrativeAssumption", true);
        m.put("monthlyBaseOrders", a.monthlyOrders);
        m.put("monthlyBaseGovInr", round2(baseMonthlyGov));
        m.put("adoptionRatePct", a.adoptionRatePct);
        m.put("coordinatedOrders", coordinatedOrders);
        m.put("normalFulfilmentCostPerOrderInr", a.normalFulfilmentCostInr);
        m.put("coordinatedFulfilmentCostPerOrderInr", round2(a.normalFulfilmentCostInr - savingPerCoordinatedOrder));
        m.put("savingPerCoordinatedOrderInr", savingPerCoordinatedOrder);
        m.put("studentDiscountPerOrderInr", a.studentDiscountInr);
        m.put("riderIncentivePerOrderInr", a.riderIncentiveInr);
        m.put("swiggyRetainedPerOrderInr", swiggyRetainedPerOrder);
        m.put("totalGrossDeliverySavingsInr", grossDeliverySavings);
        m.put("totalStudentDiscountsInr", totalStudentDiscounts);
        m.put("totalRiderIncentivesInr", totalRiderIncentives);
        m.put("swiggyRetainedContributionFromSavingsInr", swiggyRetainedSavings);
        m.put("additionalOrdersGenerated", additionalOrders);
        m.put("incrementalGovInr", incrementalGov);
        m.put("totalMonthlyGovWithIncrementalInr", round2(baseMonthlyGov + incrementalGov));
        m.put("incrementalOrderContributionInr", incrementalOrderContribution);
        m.put("combinedSwiggyIncrementalContributionInr", combinedMonthlyContribution);
        return m;
    }

    private Assumptions copy(Assumptions src) {
        Assumptions c = new Assumptions();
        c.hostelStudents = src.hostelStudents;
        c.monthlyOrders = src.monthlyOrders;
        c.avgOrderValueInr = src.avgOrderValueInr;
        c.adoptionRatePct = src.adoptionRatePct;
        c.incrementalOrderGrowthPct = src.incrementalOrderGrowthPct;
        c.normalFulfilmentCostInr = src.normalFulfilmentCostInr;
        c.costReductionPct = src.costReductionPct;
        c.studentDiscountInr = src.studentDiscountInr;
        c.riderIncentiveInr = src.riderIncentiveInr;
        c.incrementalContributionPerOrderInr = src.incrementalContributionPerOrderInr;
        return c;
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
