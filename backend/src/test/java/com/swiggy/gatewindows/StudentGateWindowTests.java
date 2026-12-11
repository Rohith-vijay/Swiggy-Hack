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
    void windowsHaveSeparateChatsAndNoHeadcountOrItemCap() {
        demoSeeder.resetDemoState();
        huddleService.resetForDemo(true);

        Map<String, Object> first = windowService.createWindow(
                "GATE-KL-NORTH", "WIN-2100-2115", 60, "North Gate Dinner", "TEST-HOST-A", "Test Host A");
        String firstId = (String) ((Map<String, Object>) first.get("window")).get("id");
        Map<String, Object> second = windowService.createWindow(
                "GATE-KL-SOUTH", null, 120, "South Gate Late Snacks", "TEST-HOST-B", "Test Host B");
        String secondId = (String) ((Map<String, Object>) second.get("window")).get("id");
        assertNotEquals(((Map<String, Object>) first.get("window")).get("chatGroupId"),
                ((Map<String, Object>) second.get("window")).get("chatGroupId"));

        // Thirty students join: nobody is turned away and the chat never reports "full".
        for (int i = 0; i < 30; i++) {
            assertDoesNotThrow(() -> windowService.joinWindow(firstId, "NOCAP-" + Math.random(), "Student"));
        }
        windowService.postChat(firstId, "TEST-HOST-A", "Test Host A", "Hey North Gate crew!");
        windowService.postChat(secondId, "TEST-HOST-B", "Test Host B", "Anyone at South Gate?");
        List<HuddleChatMessage> firstChat = (List<HuddleChatMessage>) windowService.getChat(firstId).get("messages");
        List<HuddleChatMessage> secondChat = (List<HuddleChatMessage>) windowService.getChat(secondId).get("messages");
        assertTrue(firstChat.stream().anyMatch(m -> m.getMessageText().contains("Hey North Gate crew!")));
        assertFalse(firstChat.stream().anyMatch(m -> m.getMessageText().contains("Anyone at South Gate?")));
        assertTrue(secondChat.stream().anyMatch(m -> m.getMessageText().contains("Anyone at South Gate?")));
        assertTrue(firstChat.stream().noneMatch(m -> m.getMessageText().toLowerCase().contains("max capacity")));

        // Sixteen items in one order is fine: there is no 15-item cap any more.
        OrderService.CreateOrderRequest req = new OrderService.CreateOrderRequest();
        req.clientRequestId = "NOCAP-16";
        req.studentId = "TEST-HOST-A";
        req.studentName = "Test Host A";
        req.restaurantId = "REST-A";
        req.gateId = "GATE-KL-NORTH";
        req.windowId = "WIN-2100-2115";
        req.gateWindowId = firstId;
        req.userConfirmed = true;
        req.autoOptimize = false;
        OrderService.CreateOrderItem item = new OrderService.CreateOrderItem();
        item.menuItemId = "ITEM-A1";
        item.itemName = "Hyderabadi Chicken Dum Biryani";
        item.quantity = 16;
        item.unitPriceInr = 260;
        req.items = List.of(item);
        assertDoesNotThrow(() -> orderService.placeOrder(req));

        Map<String, Object> win = (Map<String, Object>) windowService.getWindowDetail(firstId).get("window");
        assertEquals("OPEN", win.get("status"));
        assertEquals(31, win.get("participantCount"));
        assertNull(win.get("maxItemCapacity"));
    }
}
