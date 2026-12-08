package com.swiggy.gatewindows.batches;

import com.swiggy.gatewindows.campus.CampusGate;
import com.swiggy.gatewindows.campus.CampusGateRepository;
import com.swiggy.gatewindows.orders.CustomerOrder;
import com.swiggy.gatewindows.orders.CustomerOrderRepository;
import com.swiggy.gatewindows.windows.DeliveryWindow;
import com.swiggy.gatewindows.windows.DeliveryWindowRepository;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/batches")
public class BatchController {

    private final BatchRepository batchRepository;
    private final CustomerOrderRepository orderRepository;
    private final CampusGateRepository gateRepository;
    private final DeliveryWindowRepository windowRepository;
    private final OptimizationOrchestratorService orchestratorService;

    public BatchController(
            BatchRepository batchRepository,
            CustomerOrderRepository orderRepository,
            CampusGateRepository gateRepository,
            DeliveryWindowRepository windowRepository,
            OptimizationOrchestratorService orchestratorService
    ) {
        this.batchRepository = batchRepository;
        this.orderRepository = orderRepository;
        this.gateRepository = gateRepository;
        this.windowRepository = windowRepository;
        this.orchestratorService = orchestratorService;
    }

    @GetMapping
    public Map<String, Object> listBatches() {
        List<Batch> batches = batchRepository.findAllByOrderByBatchCodeAsc();
        List<CustomerOrder> orders = orderRepository.findAllByOrderByCreatedAtAsc();
        long eligibleCount = orders.stream().filter(o -> "GATE_WINDOW".equals(o.getDeliveryMode())).count();
        long waitingCount = orders.stream()
                .filter(o -> "GATE_WINDOW".equals(o.getDeliveryMode()) && o.getBatchId() == null && !"UNFEASIBLE_WINDOW".equals(o.getStatus()))
                .count();
        long coordinatedCount = batches.stream()
                .filter(b -> b.getOrderIdsCsv() != null && b.getOrderIdsCsv().contains(","))
                .mapToLong(b -> b.getOrderIdsCsv().split(",").length)
                .sum();
        double totalSavings = batches.stream().mapToDouble(Batch::getEstimatedSavingsInr).sum();
        double totalDistanceSaved = batches.stream().mapToDouble(Batch::getDistanceSavedKm).sum();

        List<Map<String, Object>> splitExplanations = orders.stream()
                .filter(o -> o.getSplitReason() != null && !o.getSplitReason().isBlank())
                .map(o -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("orderId", o.getId());
                    m.put("studentName", o.getStudentName());
                    m.put("restaurantName", o.getRestaurantName());
                    m.put("status", o.getStatus());
                    m.put("explanation", o.getSplitReason());
                    return m;
                })
                .toList();

        // Build Gate x Window Demand Matrix
        List<CampusGate> gates = gateRepository.findByCampusIdAndActiveTrue("CAMPUS-KLU");
        List<DeliveryWindow> windows = windowRepository.findByCampusIdAndActiveTrueOrderByStartMinuteOffsetAsc("CAMPUS-KLU");
        List<Map<String, Object>> matrix = new ArrayList<>();
        for (CampusGate g : gates) {
            List<Map<String, Object>> cells = new ArrayList<>();
            for (DeliveryWindow w : windows) {
                long orderCnt = orders.stream()
                        .filter(o -> "GATE_WINDOW".equals(o.getDeliveryMode())
                                && g.getId().equals(o.getGateId())
                                && w.getId().equals(o.getWindowId()))
                        .count();
                long batchCnt = batches.stream()
                        .filter(b -> g.getId().equals(b.getGateId()) && w.getId().equals(b.getWindowId()))
                        .count();
                cells.add(Map.of(
                        "windowId", w.getId(),
                        "windowLabel", w.getLabel(),
                        "orders", orderCnt,
                        "batches", batchCnt
                ));
            }
            matrix.add(Map.of("gateId", g.getId(), "gateName", g.getName(), "code", g.getCode(), "cells", cells));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("batches", batches);
        out.put("eligibleOrdersCount", eligibleCount);
        out.put("coordinatedOrdersCount", coordinatedCount);
        out.put("waitingOrdersCount", waitingCount);
        out.put("totalSavingsInr", Math.round(totalSavings * 100.0) / 100.0);
        out.put("totalDistanceSavedKm", Math.round(totalDistanceSaved * 100.0) / 100.0);
        out.put("splitExplanations", splitExplanations);
        out.put("gateWindowMatrix", matrix);
        return out;
    }

    @GetMapping("/{id}")
    public Map<String, Object> getBatch(@PathVariable String id) {
        Batch batch = batchRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Batch not found: " + id));
        List<CustomerOrder> orders = orderRepository.findByBatchId(id);
        return Map.of("batch", batch, "orders", orders);
    }

    @PostMapping("/optimize")
    public Map<String, Object> optimize(
            @RequestParam(defaultValue = "auto") String solverMode,
            @RequestParam(required = false) Integer riderCapacity,
            @RequestParam(required = false) Double maxDetourKm
    ) {
        OptimizationOrchestratorService.ENGINE_LOCK.lock();
        try {
            return orchestratorService.runOptimization(solverMode, riderCapacity, maxDetourKm);
        } finally {
            OptimizationOrchestratorService.ENGINE_LOCK.unlock();
        }
    }

    @PostMapping("/{id}/status")
    public Batch updateStatus(@PathVariable String id, @RequestBody Map<String, String> body) {
        OptimizationOrchestratorService.ENGINE_LOCK.lock();
        try {
            String status = body.getOrDefault("status", "AT_CAMPUS_GATE");
            return orchestratorService.advanceBatchStatus(id, status);
        } finally {
            OptimizationOrchestratorService.ENGINE_LOCK.unlock();
        }
    }
}
