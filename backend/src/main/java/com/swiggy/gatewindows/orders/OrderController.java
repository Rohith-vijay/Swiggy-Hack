package com.swiggy.gatewindows.orders;

import com.swiggy.gatewindows.riders.DeliveryStatusLog;
import com.swiggy.gatewindows.riders.DeliveryStatusLogRepository;
import com.swiggy.gatewindows.riders.GateNotification;
import com.swiggy.gatewindows.riders.GateNotificationRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class OrderController {

    private final OrderService orderService;
    private final CustomerOrderRepository orderRepository;
    private final DeliveryStatusLogRepository statusLogRepository;
    private final GateNotificationRepository notificationRepository;

    public OrderController(
            OrderService orderService,
            CustomerOrderRepository orderRepository,
            DeliveryStatusLogRepository statusLogRepository,
            GateNotificationRepository notificationRepository
    ) {
        this.orderService = orderService;
        this.orderRepository = orderRepository;
        this.statusLogRepository = statusLogRepository;
        this.notificationRepository = notificationRepository;
    }

    @GetMapping("/orders")
    public List<CustomerOrder> listOrders(@RequestParam(required = false) String studentId) {
        if (studentId != null && !studentId.isBlank()) {
            return orderRepository.findByStudentIdOrderByCreatedAtDesc(studentId);
        }
        return orderRepository.findAllByOrderByCreatedAtAsc();
    }

    @GetMapping("/orders/{id}")
    public Map<String, Object> getOrder(@PathVariable String id) {
        CustomerOrder order = orderRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Order not found: " + id));
        List<DeliveryStatusLog> timeline = statusLogRepository.findByOrderIdOrderByLoggedAtAsc(id);
        return Map.of("order", order, "timeline", timeline);
    }

    @PostMapping("/orders")
    public CustomerOrder placeOrder(@RequestBody OrderService.CreateOrderRequest request) {
        com.swiggy.gatewindows.batches.OptimizationOrchestratorService.ENGINE_LOCK.lock();
        try {
            return orderService.placeOrder(request);
        } finally {
            com.swiggy.gatewindows.batches.OptimizationOrchestratorService.ENGINE_LOCK.unlock();
        }
    }

    @PatchMapping("/orders/{id}/window")
    public CustomerOrder modifyOrderWindow(@PathVariable String id, @RequestBody Map<String, String> body) {
        com.swiggy.gatewindows.batches.OptimizationOrchestratorService.ENGINE_LOCK.lock();
        try {
            return orderService.modifyOrderWindow(
                    id,
                    body.get("deliveryMode"),
                    body.get("gateId"),
                    body.get("windowId")
            );
        } finally {
            com.swiggy.gatewindows.batches.OptimizationOrchestratorService.ENGINE_LOCK.unlock();
        }
    }

    @GetMapping("/notifications")
    public List<GateNotification> notifications(@RequestParam(required = false) String studentId) {
        if (studentId != null && !studentId.isBlank()) {
            return notificationRepository.findByStudentIdOrderByCreatedAtDesc(studentId);
        }
        return notificationRepository.findAllByOrderByCreatedAtDesc();
    }

    @ExceptionHandler({IllegalStateException.class, IllegalArgumentException.class})
    public ResponseEntity<Map<String, Object>> handleBadRequest(RuntimeException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }
}
