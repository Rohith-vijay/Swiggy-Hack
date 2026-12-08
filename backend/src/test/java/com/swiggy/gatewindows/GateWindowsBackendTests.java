package com.swiggy.gatewindows;

import com.swiggy.gatewindows.analytics.BusinessModelService;
import com.swiggy.gatewindows.demo.DemoSeeder;
import com.swiggy.gatewindows.mcp.SwiggyFoodService;
import com.swiggy.gatewindows.mcp.SwiggyMcpClient;
import com.swiggy.gatewindows.orders.CustomerOrder;
import com.swiggy.gatewindows.orders.CustomerOrderRepository;
import com.swiggy.gatewindows.orders.OrderService;
import com.swiggy.gatewindows.simulation.ContinuousSimulationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class GateWindowsBackendTests {

    @Autowired
    private OrderService orderService;

    @Autowired
    private CustomerOrderRepository orderRepository;

    @Autowired
    private SwiggyFoodService swiggyFoodService;

    @Autowired
    private BusinessModelService businessModelService;

    @Autowired
    private DemoSeeder demoSeeder;

    @Autowired
    private ContinuousSimulationService simulationService;

    @Test
    void explicitConfirmationIsRequiredBeforePlacingOrder() {
        OrderService.CreateOrderRequest req = new OrderService.CreateOrderRequest();
        req.studentId = "STU-ROHITH";
        req.studentName = "Rohith";
        req.restaurantId = "REST-A";
        req.userConfirmed = false;
        OrderService.CreateOrderItem item = new OrderService.CreateOrderItem();
        item.menuItemId = "ITEM-A1";
        item.itemName = "Biryani";
        item.quantity = 1;
        item.unitPriceInr = 260;
        req.items = List.of(item);

        assertThrows(IllegalStateException.class, () -> orderService.placeOrder(req));
        assertThrows(IllegalStateException.class,
                () -> swiggyFoodService.placeLiveSwiggyOrder("addr_1", "Cash", null, false));
    }

    @Test
    void duplicateClientRequestIdIsIdempotent() {
        demoSeeder.resetDemoState();

        OrderService.CreateOrderRequest req = new OrderService.CreateOrderRequest();
        req.clientRequestId = "IDEMP-TEST-001";
        req.studentId = "STU-ROHITH";
        req.studentName = "Rohith";
        req.restaurantId = "REST-A";
        req.userConfirmed = true;
        req.autoOptimize = false;
        OrderService.CreateOrderItem item = new OrderService.CreateOrderItem();
        item.menuItemId = "ITEM-A1";
        item.itemName = "Hyderabadi Chicken Dum Biryani";
        item.quantity = 1;
        item.unitPriceInr = 260;
        req.items = List.of(item);

        CustomerOrder first = orderService.placeOrder(req);
        CustomerOrder second = orderService.placeOrder(req);

        assertEquals(first.getId(), second.getId());
        assertEquals(1, orderRepository.count());
    }

    @Test
    void unauthenticatedMcpSearchFallsBackTransparentlyAndLiveOrderBlocks() {
        Map<String, Object> search = swiggyFoodService.searchRestaurants("biryani", null, null, null);
        assertEquals("SIMULATED_DEMO", search.get("dataSource"));
        assertNotNull(search.get("restaurants"));

        assertThrows(SwiggyMcpClient.SwiggyMcpException.class,
                () -> swiggyFoodService.placeLiveSwiggyOrder("addr_1", "Cash", null, true));
    }

    @Test
    @SuppressWarnings("unchecked")
    void businessModelCalculationsAreAccurateAndHaveNoDoubleCounting() {
        Map<String, Object> impact = businessModelService.calculateImpact(new BusinessModelService.Assumptions());
        Map<String, Object> base = (Map<String, Object>) impact.get("baseProjection");
        List<Map<String, Object>> scenarios = (List<Map<String, Object>>) impact.get("scenarios");

        assertEquals(4800.0, base.get("coordinatedOrders"));
        assertEquals(9.0, base.get("savingPerCoordinatedOrderInr"));
        assertEquals(43200.0, base.get("totalGrossDeliverySavingsInr"));
        assertEquals(19200.0, base.get("totalStudentDiscountsInr"));
        assertEquals(9600.0, base.get("totalRiderIncentivesInr"));
        assertEquals(14400.0, base.get("swiggyRetainedContributionFromSavingsInr"));
        assertEquals(1600.0, base.get("additionalOrdersGenerated"));
        assertEquals(400000.0, base.get("incrementalGovInr"));
        assertEquals(28800.0, base.get("incrementalOrderContributionInr"));
        assertEquals(43200.0, base.get("combinedSwiggyIncrementalContributionInr"));
        assertEquals(3, scenarios.size());
    }

    @Test
    void continuousSimulationStreamsMultiGateOrdersAndAdvancesLifecycle() {
        simulationService.resetContinuousDemo();
        long initialOrders = orderRepository.count();
        assertEquals(4, initialOrders);

        for (int i = 0; i < 10; i++) {
            simulationService.tickOneMinute();
        }
        Map<String, Object> state = simulationService.getState();
        assertEquals(10, state.get("simMinute"));
        assertTrue(orderRepository.count() > 10);
        assertTrue(((Number) state.get("totalBatches")).longValue() >= 3);
    }

    @Test
    void customerCanModifyDeliveryWindowOrSwitchToAsapBeforePickup() {
        demoSeeder.resetDemoState();
        OrderService.CreateOrderRequest req = new OrderService.CreateOrderRequest();
        req.clientRequestId = "WIN-MOD-001";
        req.studentId = "STU-ROHITH";
        req.studentName = "Rohith";
        req.restaurantId = "REST-A";
        req.deliveryMode = "GATE_WINDOW";
        req.gateId = "GATE-KL-MAIN";
        req.windowId = "WIN-2030-2045";
        req.userConfirmed = true;
        req.autoOptimize = false;
        OrderService.CreateOrderItem item = new OrderService.CreateOrderItem();
        item.menuItemId = "ITEM-A1";
        item.itemName = "Biryani";
        item.quantity = 1;
        item.unitPriceInr = 260;
        req.items = List.of(item);

        CustomerOrder placed = orderService.placeOrder(req);
        CustomerOrder moved = orderService.modifyOrderWindow(placed.getId(), "GATE_WINDOW", "GATE-KL-NORTH", "WIN-2100-2115");
        assertEquals("GATE-KL-NORTH", moved.getGateId());
        assertEquals("WIN-2100-2115", moved.getWindowId());

        CustomerOrder asap = orderService.modifyOrderWindow(placed.getId(), "ASAP", null, null);
        assertEquals("ASAP", asap.getDeliveryMode());
        assertNull(asap.getWindowId());
        assertEquals(0.0, asap.getStudentDiscountInr());
    }
}
