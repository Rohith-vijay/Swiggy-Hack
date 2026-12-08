package com.swiggy.gatewindows.demo;

import com.swiggy.gatewindows.batches.Batch;
import com.swiggy.gatewindows.batches.BatchRepository;
import com.swiggy.gatewindows.batches.OptimizationOrchestratorService;
import com.swiggy.gatewindows.orders.CustomerOrder;
import com.swiggy.gatewindows.orders.CustomerOrderRepository;
import com.swiggy.gatewindows.orders.OrderService;
import com.swiggy.gatewindows.simulation.ContinuousSimulationService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/demo")
public class DemoController {

    private final DemoSeeder demoSeeder;
    private final CustomerOrderRepository orderRepository;
    private final BatchRepository batchRepository;
    private final OptimizationOrchestratorService orchestratorService;
    private final OrderService orderService;
    private final ContinuousSimulationService simulationService;

    public DemoController(
            DemoSeeder demoSeeder,
            CustomerOrderRepository orderRepository,
            BatchRepository batchRepository,
            OptimizationOrchestratorService orchestratorService,
            OrderService orderService,
            ContinuousSimulationService simulationService
    ) {
        this.demoSeeder = demoSeeder;
        this.orderRepository = orderRepository;
        this.batchRepository = batchRepository;
        this.orchestratorService = orchestratorService;
        this.orderService = orderService;
        this.simulationService = simulationService;
    }

    @PostMapping("/reset")
    public Map<String, Object> reset() {
        OptimizationOrchestratorService.ENGINE_LOCK.lock();
        try {
            simulationService.pause();
            demoSeeder.resetDemoState();
            return Map.of("status", "reset_complete", "orders", 0, "batches", 0);
        } finally {
            OptimizationOrchestratorService.ENGINE_LOCK.unlock();
        }
    }

    @PostMapping("/run-kl-scenario")
    public Map<String, Object> runKlScenario() {
        OptimizationOrchestratorService.ENGINE_LOCK.lock();
        try {
            return simulationService.resetContinuousDemo();
        } finally {
            OptimizationOrchestratorService.ENGINE_LOCK.unlock();
        }
    }

    @PostMapping("/simulate-arrival")
    public Map<String, Object> simulateAllBatchArrivals() {
        OptimizationOrchestratorService.ENGINE_LOCK.lock();
        try {
            List<Batch> batches = batchRepository.findAllByOrderByBatchCodeAsc();
            for (Batch b : batches) {
                orchestratorService.advanceBatchStatus(b.getId(), "AT_CAMPUS_GATE");
            }
            return Map.of("updatedBatches", batches.size(), "status", "AT_CAMPUS_GATE");
        } finally {
            OptimizationOrchestratorService.ENGINE_LOCK.unlock();
        }
    }

    @PostMapping("/stress-test/{scenario}")
    public Map<String, Object> runStressTest(@PathVariable String scenario) {
        OptimizationOrchestratorService.ENGINE_LOCK.lock();
        try {
            demoSeeder.seedKlUniversityFourStudentScenario();
        List<CustomerOrder> orders = orderRepository.findAllByOrderByCreatedAtAsc();

        return switch (scenario) {
            case "delay-c" -> {
                orders.stream().filter(o -> "REST-C".equals(o.getRestaurantId())).findFirst().ifPresent(o -> {
                    o.setPrepTimeMinutes(36);
                    orderRepository.save(o);
                });
                yield orchestratorService.runOptimization("auto", null, null);
            }
            case "capacity-2" -> orchestratorService.runOptimization("auto", 2, null);
            case "impossible-window" -> {
                orders.stream().filter(o -> "REST-A".equals(o.getRestaurantId())).findFirst().ifPresent(o -> {
                    o.setPrepTimeMinutes(52);
                    orderRepository.save(o);
                });
                yield orchestratorService.runOptimization("auto", null, null);
            }
            case "non-overlapping-window" -> {
                orders.stream().filter(o -> "REST-C".equals(o.getRestaurantId())).findFirst().ifPresent(o -> {
                    o.setWindowId("WIN-2100-2115");
                    o.setWindowLabel("9:00 PM–9:15 PM");
                    o.setWindowStartMinute(60);
                    o.setWindowEndMinute(75);
                    orderRepository.save(o);
                });
                yield orchestratorService.runOptimization("auto", null, null);
            }
            case "extra-order-near-a" -> {
                OrderService.CreateOrderRequest req = new OrderService.CreateOrderRequest();
                req.clientRequestId = "DEMO-STRESS-5";
                req.studentId = "STU-ROHITH";
                req.studentName = "Vikram";
                req.restaurantId = "REST-E";
                req.deliveryMode = "GATE_WINDOW";
                req.gateId = "GATE-KL-MAIN";
                req.windowId = "WIN-2030-2045";
                req.userConfirmed = true;
                req.autoOptimize = true;
                OrderService.CreateOrderItem item = new OrderService.CreateOrderItem();
                item.menuItemId = "ITEM-E2";
                item.itemName = "Mini Andhra Meals Box";
                item.quantity = 1;
                item.unitPriceInr = 190;
                req.items = List.of(item);
                orderService.placeOrder(req);
                yield orchestratorService.runOptimization("auto", 4, null);
            }
            default -> throw new IllegalArgumentException("Unknown stress test scenario: " + scenario);
        };
        } finally {
            OptimizationOrchestratorService.ENGINE_LOCK.unlock();
        }
    }
}
