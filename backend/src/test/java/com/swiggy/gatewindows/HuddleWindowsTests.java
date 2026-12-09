package com.swiggy.gatewindows;

import com.swiggy.gatewindows.huddle.*;
import com.swiggy.gatewindows.orders.MenuItemRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class HuddleWindowsTests {

    @Autowired
    private HuddleService huddleService;

    @Autowired
    private HuddlePricingService pricingService;

    @Autowired
    private HuddleMenuMatcher menuMatcher;

    @Autowired
    private MenuItemRepository menuItemRepository;

    @Test
    void pricingEngineDropsFeeWithPoolSizeAndRespectsFloor() {
        assertEquals(65.0, pricingService.fee(1, List.of(1)));  // 30 + 35, no cap any more
        assertEquals(33.0, pricingService.fee(2, List.of(2)));  // ceil(32.5)
        assertEquals(22.0, pricingService.fee(3, List.of(3)));  // ceil(21.67)
        assertEquals(15.0, pricingService.fee(8, List.of(8)));  // ceil(8.13), ₹15 floor
        // 8 members, 6 at the first restaurant and 2 at the second: each pays their own pickup.
        assertEquals(15.0, pricingService.fee(8, List.of(6)));
        assertEquals(22.0, pricingService.fee(8, List.of(2)));  // ceil(3.75 + 17.5)
        // Fees cover rider pay plus the runner reward from the minimum pool upwards.
        assertTrue(3 * 22.0 >= pricingService.riderPay(1, 1, 3) + 15);
        assertTrue(6 * 15.0 + 2 * 22.0 >= pricingService.riderPay(1, 2, 8) + 15);

        assertEquals("Illustrative assumption (config-driven)", pricingService.buildFeeLadder(2).get("label"));
    }

    @Test
    void soloPriceIsComparedHonestly() {
        var lone = List.of(new HuddlePricingService.CartLine("M1", "A", "R1", 1, 250, false));

        // Sample window: ₹45 illustrative solo delivery + ₹17.58 platform fee on both sides.
        var sample = pricingService.price(lone, "R1", false, Map.of()).members().get(0);
        assertEquals(62.58, sample.soloPriceInr(), 0.001);
        assertEquals(82.58, sample.pooledPriceInr(), 0.001);
        assertEquals(-20.0, sample.savesInr(), 0.001);  // flagged, never shown as a saving

        // Live window without a real cart price: no comparison at all.
        var unquoted = pricingService.price(lone, "R1", true, Map.of()).members().get(0);
        assertNull(unquoted.soloPriceInr());
        assertNull(unquoted.savesInr());
    }

    @Test
    @SuppressWarnings("unchecked")
    void secondRestaurantUnlocksAtTwoMembersAndNeverRaisesOtherFees() {
        huddleService.resetForDemo(true);
        Map<String, Object> state = huddleService.processChatCommand("STU-ROHITH", "Rohith", null, "/huddle biryani 9pm", null);
        String id = ((HuddlePool) firstPool(state).get("pool")).getId();
        huddleService.processChatCommand("STU-ROHITH", "Rohith", id, "1 chicken biryani", "REST-A");
        huddleService.processChatCommand("STU-MOBINA", "Mobina", id, "1 paneer biryani", "REST-A");
        huddleService.processChatCommand("STU-SNEHA", "Sneha", id, "1 chicken biryani", "REST-A");

        // One person at the second restaurant: locked, told their extra cost, nobody else moves.
        state = huddleService.processChatCommand("STU-MEGHANA", "Meghana", id, "1 farmhouse pizza", "REST-B");
        var members = (List<HuddlePricingService.MemberPrice>) firstPool(state).get("members");
        var pending = (List<HuddlePricingService.Pending>) firstPool(state).get("pending");
        assertEquals(3, members.size());
        assertTrue(members.stream().allMatch(m -> m.feeInr() == 22.0));
        assertEquals(25.0, pending.get(0).extraDeliveryInr());  // ceil(30/4 + 35/2)
        assertEquals(17.58, pending.get(0).platformFeeInr(), 0.001);
        assertNull(((HuddlePool) firstPool(state).get("pool")).getSecondRestaurantId());

        // A second person unlocks it. The one-restaurant members only get cheaper.
        state = huddleService.processChatCommand("STU-ROHITH", "Rohith", id, "1 farmhouse pizza", "REST-B");
        members = (List<HuddlePricingService.MemberPrice>) firstPool(state).get("members");
        assertTrue(((List<?>) firstPool(state).get("pending")).isEmpty());
        assertEquals(20.0, feeOf(members, "STU-MOBINA"));
        assertEquals(25.0, feeOf(members, "STU-MEGHANA"));
        assertEquals(37.0, feeOf(members, "STU-ROHITH"));  // pays a share of both pickups

        // Rohith drops the pizza: it locks again, and Meghana's order is left out at cutoff.
        var lines = (List<HuddleOrderLine>) firstPool(state).get("lines");
        String lineId = lines.stream().filter(l -> l.getMemberId().equals("STU-ROHITH") && "REST-B".equals(l.getRestaurantId()))
                .findFirst().orElseThrow().getId();
        huddleService.removeLine(id, lineId);
        state = huddleService.triggerCutoffAndOptimize(id);
        lines = (List<HuddleOrderLine>) firstPool(state).get("lines");
        assertEquals(3, lines.size());
        assertTrue(lines.stream().allMatch(l -> "REST-A".equals(l.getRestaurantId())));
    }

    @Test
    @SuppressWarnings("unchecked")
    void ordinaryChatOpensOrdersCopiesAndStaysQuietOnSmallTalk() {
        huddleService.resetForDemo(true);
        huddleService.processChatCommand("STU-ROHITH", "Rohith", null, "bro the mess dal is cold again 😩", null);
        Map<String, Object> state = huddleService.processChatCommand("STU-MOBINA", "Mobina", null, "yeah mess food is terrible today", null);
        String id = ((HuddlePool) firstPool(state).get("pool")).getId();

        state = huddleService.processChatCommand("STU-MOBINA", "Mobina", id, "2 biryani please", null);
        assertNotNull(state.get("pendingDisambiguation"));

        int before = ((List<?>) state.get("chatMessages")).size();
        for (String smallTalk : List.of("the biryani from there is so good btw", "i don't want pizza today",
                "is anyone awake", "how much homework do we have")) {
            state = huddleService.processChatCommand("STU-SNEHA", "Sneha", id, smallTalk, null);
        }
        // Only the students' own messages were added: the bot said nothing.
        assertTrue(((List<?>) firstPool(state).get("lines")).isEmpty());
        assertEquals(before + 4, ((List<?>) state.get("chatMessages")).size());

        huddleService.processChatCommand("STU-ROHITH", "Rohith", id, "get me a chicken biryani no raita", null);
        huddleService.processChatCommand("STU-SNEHA", "Sneha", id, "can i get a farmhouse pizza?", null);
        huddleService.processChatCommand("STU-MEGHANA", "Meghana", id, "same pizza for me", null);
        huddleService.processChatCommand("STU-SAITEJA", "Sai Teja", id, "i want a paneer tikka roll", null);
        state = huddleService.processChatCommand("STU-POOJA", "Pooja", id, "count me in, add a chicken 65 and a coke", null);

        var lines = (List<HuddleOrderLine>) firstPool(state).get("lines");
        assertEquals(List.of("Chicken 65", "Coke 300ml", "Farmhouse Wood-Fired Pizza", "Farmhouse Wood-Fired Pizza",
                "Hyderabadi Chicken Dum Biryani"), lines.stream().map(HuddleOrderLine::getItemName).sorted().toList());
        assertEquals("no raita", lines.get(0).getNotes());
        assertTrue(lines.stream().noneMatch(l -> l.getMemberId().equals("STU-SAITEJA")), "no third restaurant");

        state = huddleService.processChatCommand("STU-POOJA", "Pooja", id, "count me out", null);
        assertEquals(3, ((List<?>) firstPool(state).get("lines")).size());

        state = huddleService.processChatCommand("STU-SAITEJA", "Sai Teja", id, "anyone up for rolls at 10?", null);
        var pools = (List<Map<String, Object>>) state.get("pools");
        assertEquals(2, pools.size());
        assertEquals("REST-F", ((HuddlePool) pools.get(1).get("pool")).getPrimaryRestaurantId());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> firstPool(Map<String, Object> state) {
        return ((List<Map<String, Object>>) state.get("pools")).get(0);
    }

    private static double feeOf(List<HuddlePricingService.MemberPrice> members, String id) {
        return members.stream().filter(m -> m.memberId().equals(id)).findFirst().orElseThrow().feeInr();
    }

    @Test
    void menuMatcherHandlesValidAmbiguousAndInvalidInputs() {
        var restAMenu = menuItemRepository.findByRestaurantId("REST-A");

        var valid = menuMatcher.matchTextOrder("1 chicken biryani no raita", restAMenu);
        assertEquals("MATCHED", valid.status());
        assertEquals(1, valid.quantity());
        assertEquals("no raita", valid.notes().toLowerCase());
        assertTrue(valid.matchedItem().getName().toLowerCase().contains("chicken"));

        var ambiguous = menuMatcher.matchTextOrder("biryani", restAMenu);
        assertEquals("AMBIGUOUS", ambiguous.status());
        assertTrue(ambiguous.candidates().size() >= 2);

        var invalid = menuMatcher.matchTextOrder("sushi platter", restAMenu);
        assertEquals("UNMATCHED", invalid.status());
    }

    @Test
    @SuppressWarnings("unchecked")
    void messSignalTwoRestaurantsCutoffSplitPayRunnerAndFallbacksWorkEndToEnd() {
        huddleService.resetForDemo(true);

        // 1. Mess ratings <= 2.5 auto-open Gate 2 window
        huddleService.submitMessRating("Rohith", 2, "Dal was cold");
        Map<String, Object> state = huddleService.submitMessRating("Mobina", 2, "Skipping mess");
        List<Map<String, Object>> pools = (List<Map<String, Object>>) state.get("pools");
        assertEquals(1, pools.size());
        HuddlePool pool = (HuddlePool) pools.get(0).get("pool");
        assertEquals("MESS_GAP", pool.getTriggerSource());
        assertEquals("OPEN", pool.getStatus());

        // 2. Four members join + Rohith also orders from 2nd restaurant (F5 DoubleDash)
        huddleService.processChatCommand("STU-ROHITH", "Rohith", pool.getId(), "1 chicken biryani no raita", "REST-A");
        huddleService.processChatCommand("STU-MOBINA", "Mobina", pool.getId(), "1 paneer biryani", "REST-A");
        huddleService.processChatCommand("STU-SNEHA", "Sneha", pool.getId(), "1 chicken biryani", "REST-A");
        huddleService.processChatCommand("STU-ROHITH", "Rohith", pool.getId(), "1 farmhouse pizza", "REST-B");
        state = huddleService.processChatCommand("STU-MEGHANA", "Meghana", pool.getId(), "1 farmhouse pizza", "REST-B");
        pools = (List<Map<String, Object>>) state.get("pools");
        List<HuddleOrderLine> lines = (List<HuddleOrderLine>) pools.get(0).get("lines");
        assertEquals(5, lines.size());
        assertTrue(lines.stream().anyMatch(HuddleOrderLine::isSecondRestaurant));

        // 3. Cutoff + Optimizer (F9) -> Dry-Run Confirm + Split Pay (F6) -> Floor Runner (F7)
        huddleService.triggerCutoffAndOptimize(pool.getId());
        state = huddleService.hostConfirmDryRunAndGenerateSplitPay(pool.getId());
        pools = (List<Map<String, Object>>) state.get("pools");
        HuddlePool orderedPool = (HuddlePool) pools.get(0).get("pool");
        assertEquals("ORDERED", orderedPool.getStatus());
        assertTrue(orderedPool.isDryRun());
        List<HuddlePayment> payments = (List<HuddlePayment>) pools.get(0).get("payments");
        assertEquals(4, payments.size());
        assertTrue(payments.stream().allMatch(p -> p.getUpiDeepLink().startsWith("upi://pay?")));

        // Steps cannot be skipped or repeated.
        String id = pool.getId();
        assertThrows(IllegalStateException.class, () -> huddleService.triggerCutoffAndOptimize(id));
        assertThrows(IllegalStateException.class,
                () -> huddleService.updatePaymentStatus(payments.get(0).getId(), "HOST_CONFIRMED"));

        // Per-member 4-digit secret codes are generated, and cannot be collected before arrival.
        List<GateHandover> handovers = (List<GateHandover>) pools.get(0).get("handovers");
        assertEquals(4, handovers.size());
        assertTrue(handovers.stream().allMatch(h -> h.getSecretCode() != null && h.getSecretCode().matches("\\d{4}")));
        GateHandover rohithHandover = handovers.stream().filter(h -> "STU-ROHITH".equals(h.getMemberId())).findFirst().orElseThrow();
        String initialCode = rohithHandover.getSecretCode();
        assertThrows(IllegalStateException.class,
                () -> huddleService.verifyPickup(id, "STU-ROHITH", initialCode, "STU-ROHITH"));

        huddleService.dispatch(id);
        huddleService.arrive(id, 0);

        // Wrong secret code is rejected; entrusting -> switching delegate or switching back to self rotates secret code; Mobina collects within 1-min grace (₹0 fee).
        assertThrows(IllegalStateException.class,
                () -> huddleService.verifyPickup(id, "STU-ROHITH", "0000", "STU-ROHITH"));
        huddleService.delegatePickup(id, "STU-ROHITH", "STU-SNEHA");
        state = huddleService.delegatePickup(id, "STU-ROHITH", "");
        String selfRotatedCode = ((List<GateHandover>) firstPool(state).get("handovers")).stream()
                .filter(h -> "STU-ROHITH".equals(h.getMemberId())).findFirst().orElseThrow().getSecretCode();
        assertNotEquals(initialCode, selfRotatedCode, "switching from trusted delegate back to self must rotate secret code");
        state = huddleService.delegatePickup(id, "STU-ROHITH", "STU-MOBINA");
        String rotatedCode = ((List<GateHandover>) firstPool(state).get("handovers")).stream()
                .filter(h -> "STU-ROHITH".equals(h.getMemberId())).findFirst().orElseThrow().getSecretCode();
        assertEquals(selfRotatedCode, rotatedCode, "entrusting first delegate from self shares the current secret code");
        state = huddleService.verifyPickup(id, "STU-ROHITH", rotatedCode, "STU-MOBINA");
        pools = (List<Map<String, Object>>) state.get("pools");
        // Pool is still DISPATCHED until all 4 members collect.
        assertEquals("DISPATCHED", ((HuddlePool) pools.get(0).get("pool")).getStatus());

        // Meantime Mobina & Meghana collect within 1-min grace (₹0); then server clock advances +4 min so Sneha pays (4 - 1) * ₹2 = ₹6.
        for (GateHandover h : handovers) {
            if ("STU-ROHITH".equals(h.getMemberId()) || "STU-SNEHA".equals(h.getMemberId())) continue;
            state = huddleService.verifyPickup(id, h.getMemberId(), h.getSecretCode(), h.getMemberId());
        }
        huddleService.advanceSimulatedGateClock(id, 4);
        GateHandover snehaHandover = handovers.stream().filter(h -> "STU-SNEHA".equals(h.getMemberId())).findFirst().orElseThrow();
        state = huddleService.verifyPickup(id, "STU-SNEHA", snehaHandover.getSecretCode(), "STU-SNEHA");
        pools = (List<Map<String, Object>>) state.get("pools");
        assertEquals("DELIVERED", ((HuddlePool) pools.get(0).get("pool")).getStatus());
        List<GateHandover> doneHandovers = (List<GateHandover>) pools.get(0).get("handovers");
        GateHandover snehaDone = doneHandovers.stream().filter(h -> "STU-SNEHA".equals(h.getMemberId())).findFirst().orElseThrow();
        assertEquals(6.0, snehaDone.getLateFeeInr(), 0.001);
        GateHandover rohithDone = doneHandovers.stream().filter(h -> "STU-ROHITH".equals(h.getMemberId())).findFirst().orElseThrow();
        assertEquals(0.0, rohithDone.getLateFeeInr(), 0.001);
        assertEquals("STU-MOBINA", rohithDone.getCollectedByMemberId());

        // 4. Missed window -> auto credit (F8) & <3 pool -> fallback (F11)
        huddleService.triggerDemoMissedWindowScenario();
        state = huddleService.triggerDemoFallbackScenario();
        pools = (List<Map<String, Object>>) state.get("pools");
        assertTrue(pools.stream().anyMatch(p -> "CREDITED".equals(((HuddlePool) p.get("pool")).getStatus())));
        assertTrue(pools.stream().anyMatch(p -> "FALLBACK".equals(((HuddlePool) p.get("pool")).getStatus())));
    }

    @Test
    @SuppressWarnings("unchecked")
    void oneVotePerStudentAndSimulatedNeighboursNeverPay() {
        huddleService.resetForDemo(true);
        huddleService.submitMessRating("Rohith", 1, "");
        Map<String, Object> state = huddleService.submitMessRating("Rohith", 1, "again");
        assertTrue(((List<?>) state.get("pools")).isEmpty(), "one student voting twice must not open a window");

        state = huddleService.processChatCommand("STU-ROHITH", "Rohith", null, "/huddle pizza 9:30pm", null);
        HuddlePool pool = (HuddlePool) ((List<Map<String, Object>>) state.get("pools")).get(0).get("pool");
        assertEquals("9:30 PM–9:45 PM", pool.getWindowLabel());
        assertEquals("REST-B", pool.getPrimaryRestaurantId());
        assertEquals("SAMPLE_DATA", pool.getDataSource());

        // A student who collects at another gate cannot join.
        assertThrows(IllegalStateException.class, () -> huddleService.processChatCommand(
                "STU-HARSHA", "Harsha", pool.getId(), "1 farmhouse pizza", null));

        huddleService.processChatCommand("STU-ROHITH", "Rohith", pool.getId(), "1 farmhouse pizza", null);
        huddleService.simulateExternalJoins(pool.getId(), 7);
        state = huddleService.hostConfirmDryRunAndGenerateSplitPay(pool.getId());
        Map<String, Object> row = ((List<Map<String, Object>>) state.get("pools")).get(0);
        assertEquals(8, row.get("effectiveMembers"));
        assertEquals(1, ((List<?>) row.get("payments")).size());
        assertEquals(8, ((Map<String, Object>) row.get("economics")).get("soloTrips"));
    }
}
