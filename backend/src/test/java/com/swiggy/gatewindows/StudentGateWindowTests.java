package com.swiggy.gatewindows;

import com.swiggy.gatewindows.demo.DemoSeeder;
import com.swiggy.gatewindows.huddle.HuddleChatMessage;
import com.swiggy.gatewindows.huddle.HuddleService;
import com.swiggy.gatewindows.orders.CustomerOrder;
import com.swiggy.gatewindows.orders.OrderService;
import com.swiggy.gatewindows.windows.StudentGateWindow;
import com.swiggy.gatewindows.windows.StudentGateWindowRepository;
import com.swiggy.gatewindows.windows.StudentGateWindowService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class StudentGateWindowTests {

    @Autowired
    private StudentGateWindowService windowService;

    @Autowired
    private StudentGateWindowRepository gateWindowRepository;

    @Autowired
    private OrderService orderService;

    @Autowired
    private HuddleService huddleService;

    @Autowired
    private DemoSeeder demoSeeder;

    @Test
    @SuppressWarnings("unchecked")
    void terminatesOnlyWindowsWithNoAdditionalJoinersAfterFiveMinutes() {
        demoSeeder.resetDemoState();
        huddleService.resetForDemo(true);

        Map<String, Object> abandoned = windowService.createWindow(
                "GATE-KL-NORTH", null, 60, "Abandoned Window", "TEST-ABANDONED", "Test Abandoned");
        Map<String, Object> abandonedWindow = (Map<String, Object>) abandoned.get("window");
        String abandonedId = (String) abandonedWindow.get("id");
        StudentGateWindow abandonedEntity = gateWindowRepository.findById(abandonedId).orElseThrow();
        abandonedEntity.setCreatedAt(Instant.now().minusSeconds(301));
        gateWindowRepository.save(abandonedEntity);

        Map<String, Object> active = windowService.createWindow(
                "GATE-KL-SOUTH", null, 120, "Joined Window", "TEST-ACTIVE", "Test Active");
        Map<String, Object> activeWindow = (Map<String, Object>) active.get("window");
        String activeId = (String) activeWindow.get("id");
        windowService.joinWindow(activeId, "TEST-JOINER", "Test Joiner");
        StudentGateWindow activeEntity = gateWindowRepository.findById(activeId).orElseThrow();
        activeEntity.setCreatedAt(Instant.now().minusSeconds(301));
        gateWindowRepository.save(activeEntity);

        Map<String, Object> lateJoin = windowService.createWindow(
                "GATE-KL-MAIN", null, 180, "Late Join Window", "TEST-LATE", "Test Late");
        Map<String, Object> lateJoinWindow = (Map<String, Object>) lateJoin.get("window");
        String lateJoinId = (String) lateJoinWindow.get("id");
        StudentGateWindow lateJoinEntity = gateWindowRepository.findById(lateJoinId).orElseThrow();
        lateJoinEntity.setCreatedAt(Instant.now().minusSeconds(301));
        gateWindowRepository.save(lateJoinEntity);
        assertThrows(IllegalStateException.class,
                () -> windowService.joinWindow(lateJoinId, "STU-PRIYA", "Priya"));
        assertEquals("TERMINATED", gateWindowRepository.findById(lateJoinId).orElseThrow().getStatus());

        windowService.terminateUnjoinedWindows();

        assertEquals("TERMINATED", gateWindowRepository.findById(abandonedId).orElseThrow().getStatus());
        assertEquals("OPEN", gateWindowRepository.findById(activeId).orElseThrow().getStatus());
        assertThrows(IllegalStateException.class,
                () -> windowService.joinWindow(abandonedId, "STU-PRIYA", "Priya"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void studentCanJoinOnlyOneGateWindowAndCannotOrderInAnother() {
        demoSeeder.resetDemoState();
        huddleService.resetForDemo(true);

        Map<String, Object> first = windowService.createWindow(
                "GATE-KL-NORTH", null, 60, "First Test Window", "TEST-OWNER-ONE", "Owner One");
        String firstId = (String) ((Map<String, Object>) first.get("window")).get("id");
        Map<String, Object> second = windowService.createWindow(
                "GATE-KL-SOUTH", null, 120, "Second Test Window", "TEST-OWNER-TWO", "Owner Two");
        String secondId = (String) ((Map<String, Object>) second.get("window")).get("id");

        assertThrows(IllegalStateException.class,
                () -> windowService.joinWindow(secondId, "TEST-OWNER-ONE", "Owner One"));
        assertDoesNotThrow(() -> windowService.joinWindow(firstId, "TEST-OWNER-ONE", "Owner One"));
        assertThrows(IllegalStateException.class,
                () -> windowService.createWindow(
                        "GATE-KL-MAIN", null, 180, "Third Test Window", "TEST-OWNER-ONE", "Owner One"));

        OrderService.CreateOrderRequest request = new OrderService.CreateOrderRequest();
        request.studentId = "TEST-OWNER-ONE";
        request.studentName = "Owner One";
        request.gateWindowId = secondId;
        request.userConfirmed = true;
        OrderService.CreateOrderItem item = new OrderService.CreateOrderItem();
        item.menuItemId = "ITEM-A1";
        item.itemName = "Test item";
        item.quantity = 1;
        item.unitPriceInr = 100;
        request.items = List.of(item);

        assertThrows(IllegalStateException.class, () -> orderService.placeOrder(request));
    }

    @Test
    @SuppressWarnings("unchecked")
    void createJoinSeparateChatAndEnforceFifteenItemCapacity() {
        demoSeeder.resetDemoState();
        huddleService.resetForDemo(true);

        List<Map<String, Object>> initial = windowService.listWindows();
        assertFalse(initial.isEmpty());
        assertEquals(15, initial.get(0).get("maxItemCapacity"));

        // Create two separate gate windows
        Map<String, Object> first = windowService.createWindow(
                "GATE-KL-NORTH", "WIN-2100-2115", 60, "North Gate Dinner", "TEST-HOST-A", "Test Host A");
        Map<String, Object> firstWin = (Map<String, Object>) first.get("window");
        String firstId = (String) firstWin.get("id");

        Map<String, Object> second = windowService.createWindow(
                "GATE-KL-SOUTH", null, 120, "South Gate Late Snacks", "TEST-HOST-B", "Test Host B");
        Map<String, Object> secondWin = (Map<String, Object>) second.get("window");
        String secondId = (String) secondWin.get("id");

        assertNotEquals(firstWin.get("chatGroupId"), secondWin.get("chatGroupId"));
        Map<String, Object> listedFirstWindow = windowService.listWindows().stream()
                .filter(w -> firstId.equals(w.get("id")))
                .findFirst()
                .orElseThrow();
        assertEquals(1, listedFirstWindow.get("participantCount"));
        assertEquals(14, listedFirstWindow.get("remainingParticipantCapacity"));
        assertEquals(15, listedFirstWindow.get("remainingItemCapacity"));

        // Join first window and chat separately in each window
        windowService.joinWindow(firstId, "TEST-JOINER-A", "Test Joiner A");
        for (int i = 0; i < 13; i++) {
            windowService.joinWindow(firstId, "CAP-STUDENT-" + i, "Capacity Student " + i);
        }
        assertThrows(IllegalStateException.class,
                () -> windowService.joinWindow(firstId, "CAP-STUDENT-OVER", "Over Capacity Student"));
        windowService.postChat(firstId, "TEST-JOINER-A", "Test Joiner A", "Hey North Gate crew!");
        windowService.postChat(secondId, "TEST-HOST-B", "Test Host B", "Anyone at South Gate?");

        List<HuddleChatMessage> firstChat = (List<HuddleChatMessage>) windowService.getChat(firstId).get("messages");
        List<HuddleChatMessage> secondChat = (List<HuddleChatMessage>) windowService.getChat(secondId).get("messages");
        List<HuddleChatMessage> mainHuddleChat = (List<HuddleChatMessage>) huddleService.getState().get("chatMessages");

        assertTrue(firstChat.stream().anyMatch(m -> m.getMessageText().contains("Hey North Gate crew!")));
        assertFalse(firstChat.stream().anyMatch(m -> m.getMessageText().contains("Anyone at South Gate?")));
        assertTrue(secondChat.stream().anyMatch(m -> m.getMessageText().contains("Anyone at South Gate?")));
        assertFalse(mainHuddleChat.stream().anyMatch(m -> m.getMessageText().contains("Hey North Gate crew!")));

        // Place individual order for 14 items (within 15 cap)
        OrderService.CreateOrderRequest req14 = new OrderService.CreateOrderRequest();
        req14.clientRequestId = "CAP-TEST-14";
        req14.studentId = "TEST-HOST-A";
        req14.studentName = "Test Host A";
        req14.restaurantId = "REST-A";
        req14.deliveryMode = "GATE_WINDOW";
        req14.gateId = "GATE-KL-NORTH";
        req14.windowId = "WIN-2100-2115";
        req14.gateWindowId = firstId;
        req14.userConfirmed = true;
        req14.autoOptimize = false;
        OrderService.CreateOrderItem item14 = new OrderService.CreateOrderItem();
        item14.menuItemId = "ITEM-A1";
        item14.itemName = "Hyderabadi Chicken Dum Biryani";
        item14.quantity = 14;
        item14.unitPriceInr = 260;
        req14.items = List.of(item14);

        CustomerOrder placed = orderService.placeOrder(req14);
        assertEquals(firstId, placed.getGateWindowId());

        // Ordering 2 more items (14 + 2 = 16 > 15) must be rejected
        OrderService.CreateOrderRequest req2 = new OrderService.CreateOrderRequest();
        req2.clientRequestId = "CAP-TEST-2";
        req2.studentId = "TEST-JOINER-A";
        req2.studentName = "Test Joiner A";
        req2.restaurantId = "REST-B";
        req2.deliveryMode = "GATE_WINDOW";
        req2.gateId = "GATE-KL-NORTH";
        req2.windowId = "WIN-2100-2115";
        req2.gateWindowId = firstId;
        req2.userConfirmed = true;
        req2.autoOptimize = false;
        OrderService.CreateOrderItem item2 = new OrderService.CreateOrderItem();
        item2.menuItemId = "ITEM-B1";
        item2.itemName = "Farmhouse Wood-Fired Pizza";
        item2.quantity = 2;
        item2.unitPriceInr = 290;
        req2.items = List.of(item2);

        assertThrows(IllegalStateException.class, () -> orderService.placeOrder(req2));

        // Ordering 1 more item (14 + 1 = 15) succeeds and marks window FULL
        item2.quantity = 1;
        req2.clientRequestId = "CAP-TEST-1";
        orderService.placeOrder(req2);

        Map<String, Object> updatedWin = (Map<String, Object>) windowService.getWindowDetail(firstId).get("window");
        assertEquals(15, updatedWin.get("currentItemCount"));
        assertEquals(0, updatedWin.get("remainingItemCapacity"));
        assertEquals("FULL", updatedWin.get("status"));
    }
}
