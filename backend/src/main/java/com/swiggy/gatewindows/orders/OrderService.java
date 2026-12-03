package com.swiggy.gatewindows.orders;

import com.swiggy.gatewindows.batches.OptimizationOrchestratorService;
import com.swiggy.gatewindows.campus.CampusGate;
import com.swiggy.gatewindows.campus.CampusGateRepository;
import com.swiggy.gatewindows.mcp.SwiggyFoodService;
import com.swiggy.gatewindows.riders.DeliveryStatusLog;
import com.swiggy.gatewindows.riders.DeliveryStatusLogRepository;
import com.swiggy.gatewindows.riders.GateNotification;
import com.swiggy.gatewindows.riders.GateNotificationRepository;
import com.swiggy.gatewindows.windows.DeliveryWindow;
import com.swiggy.gatewindows.windows.DeliveryWindowRepository;
import com.swiggy.gatewindows.windows.WindowCapacityRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class OrderService {

    private final CustomerOrderRepository orderRepository;
    private final RestaurantRepository restaurantRepository;
    private final CampusGateRepository gateRepository;
    private final DeliveryWindowRepository windowRepository;
    private final WindowCapacityRepository capacityRepository;
    private final DeliveryStatusLogRepository statusLogRepository;
    private final GateNotificationRepository notificationRepository;
    private final OptimizationOrchestratorService orchestratorService;
    private final SwiggyFoodService swiggyFoodService;

    public OrderService(
            CustomerOrderRepository orderRepository,
            RestaurantRepository restaurantRepository,
            CampusGateRepository gateRepository,
            DeliveryWindowRepository windowRepository,
            WindowCapacityRepository capacityRepository,
            DeliveryStatusLogRepository statusLogRepository,
            GateNotificationRepository notificationRepository,
            OptimizationOrchestratorService orchestratorService,
            SwiggyFoodService swiggyFoodService
    ) {
        this.orderRepository = orderRepository;
        this.restaurantRepository = restaurantRepository;
        this.gateRepository = gateRepository;
        this.windowRepository = windowRepository;
        this.capacityRepository = capacityRepository;
        this.statusLogRepository = statusLogRepository;
        this.notificationRepository = notificationRepository;
        this.orchestratorService = orchestratorService;
        this.swiggyFoodService = swiggyFoodService;
    }

    public static class CreateOrderItem {
        public String menuItemId;
        public String itemName;
        public int quantity = 1;
        public double unitPriceInr;
    }

    public static class CreateOrderRequest {
        public String clientRequestId;
        public String studentId;
        public String studentName;
        public String restaurantId;
        public String restaurantName;
        public int prepTimeMinutes = 15;
        public String deliveryMode = "GATE_WINDOW"; // GATE_WINDOW or ASAP
        public String gateId = "GATE-KL-MAIN";
        public String windowId = "WIN-2030-2045";
        public int placedAtMinute = 0;
        public String paymentMethod = "Cash";
        public boolean userConfirmed = false;
        public boolean useLiveSwiggyMcp = false;
        public String swiggyAddressId;
        public String noteToRestaurant;
        public boolean autoOptimize = true;
        public List<CreateOrderItem> items = new ArrayList<>();
    }

    @Transactional
    public CustomerOrder placeOrder(CreateOrderRequest req) {
        if (!req.userConfirmed) {
            throw new IllegalStateException("Explicit user confirmation is required before placing an order.");
        }
        if (req.items == null || req.items.isEmpty()) {
            throw new IllegalArgumentException("Order must contain at least one item.");
        }

        if (req.clientRequestId != null && !req.clientRequestId.isBlank()) {
            Optional<CustomerOrder> existing = orderRepository.findByClientRequestId(req.clientRequestId);
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        Restaurant restaurant = restaurantRepository.findById(req.restaurantId).orElse(null);
        String resolvedRestName = restaurant != null ? restaurant.getName()
                : (req.restaurantName != null ? req.restaurantName : req.restaurantId);
        int prepMinutes = restaurant != null ? restaurant.getAvgPrepMinutes() : req.prepTimeMinutes;

        // Optional real Swiggy MCP placement ONLY when explicitly requested and authenticated
        String swiggyOrderId = null;
        String dataSource = "SIMULATED_DEMO";
        if (req.useLiveSwiggyMcp) {
            Map<String, Object> mcpRes = swiggyFoodService.placeLiveSwiggyOrder(
                    req.swiggyAddressId, req.paymentMethod, req.noteToRestaurant, true
            );
            Object oid = mcpRes.get("orderId");
            if (oid == null) {
                throw new IllegalStateException("Swiggy MCP did not return an orderId; order was not placed.");
            }
            swiggyOrderId = String.valueOf(oid);
            dataSource = "SWIGGY_MCP_LIVE";
        }

        CustomerOrder order = new CustomerOrder();
        order.setId("ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        order.setClientRequestId(req.clientRequestId != null && !req.clientRequestId.isBlank()
                ? req.clientRequestId : UUID.randomUUID().toString());
        order.setStudentId(req.studentId);
        order.setStudentName(req.studentName);
        order.setRestaurantId(req.restaurantId);
        order.setRestaurantName(resolvedRestName);
        order.setDeliveryMode(req.deliveryMode);
        order.setPlacedAtMinute(req.placedAtMinute);
        order.setPrepTimeMinutes(prepMinutes);
        order.setPaymentMethod(req.paymentMethod);
        order.setDataSource(dataSource);
        order.setSwiggyMcpOrderId(swiggyOrderId);
        order.setStatus("PLACED");

        if ("GATE_WINDOW".equals(req.deliveryMode)) {
            CampusGate gate = gateRepository.findById(req.gateId)
                    .orElseThrow(() -> new IllegalArgumentException("Invalid gate: " + req.gateId));
            DeliveryWindow window = windowRepository.findById(req.windowId)
                    .orElseThrow(() -> new IllegalArgumentException("Invalid delivery window: " + req.windowId));
            order.setGateId(gate.getId());
            order.setGateName(gate.getName());
            order.setWindowId(window.getId());
            order.setWindowLabel(window.getLabel());
            order.setWindowStartMinute(window.getStartMinuteOffset());
            order.setWindowEndMinute(window.getEndMinuteOffset());
            order.setDeliveryFeeInr(45.0); // Updated to 41.0 when coordinated into multi-order batch

            capacityRepository.findByGateIdAndWindowId(gate.getId(), window.getId()).ifPresent(wc -> {
                wc.setBookedOrders(wc.getBookedOrders() + 1);
                capacityRepository.save(wc);
            });
        } else {
            order.setGateId(req.gateId);
            order.setGateName("Direct ASAP Gate Drop");
            order.setDeliveryFeeInr(45.0);
        }

        double itemTotal = 0.0;
        List<OrderItemEntity> itemEntities = new ArrayList<>();
        for (CreateOrderItem ci : req.items) {
            OrderItemEntity e = new OrderItemEntity(order, ci.menuItemId, ci.itemName, ci.quantity, ci.unitPriceInr);
            itemTotal += e.getLineTotalInr();
            itemEntities.add(e);
        }
        order.setItems(itemEntities);
        order.setItemTotalInr(round2(itemTotal));
        order.setTaxesInr(round2(itemTotal * 0.05));
        order.setStudentDiscountInr(0.0);
        order.setTotalPayableInr(round2(order.getItemTotalInr() + order.getTaxesInr() + order.getDeliveryFeeInr()));

        orderRepository.save(order);

        statusLogRepository.save(new DeliveryStatusLog(
                order.getId(),
                "PLACED",
                "Independent order placed by " + order.getStudentName() + " at " + order.getRestaurantName()
                        + ("GATE_WINDOW".equals(order.getDeliveryMode())
                        ? " for " + order.getGateName() + " (" + order.getWindowLabel() + ")."
                        : " via ASAP delivery."),
                dataSource
        ));

        notificationRepository.save(new GateNotification(
                order.getStudentId(),
                order.getStudentName(),
                order.getId(),
                null,
                order.getGateName(),
                "Order Confirmed",
                "Your order from " + order.getRestaurantName() + " is confirmed (" + order.getDeliveryMode() + ").",
                "ORDER_PLACED"
        ));

        if (req.autoOptimize && "GATE_WINDOW".equals(req.deliveryMode)) {
            orchestratorService.runOptimization("auto", null, null);
            return orderRepository.findById(order.getId()).orElse(order);
        }
        return order;
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
