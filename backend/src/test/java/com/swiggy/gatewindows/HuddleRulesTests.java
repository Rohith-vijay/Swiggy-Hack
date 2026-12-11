package com.swiggy.gatewindows;

import com.swiggy.gatewindows.config.OperationalConfigController;
import com.swiggy.gatewindows.huddle.*;
import com.swiggy.gatewindows.huddle.HuddlePricingService.CartLine;
import com.swiggy.gatewindows.huddle.HuddlePricingService.MemberPrice;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** One test (or more) per rule of the pooled-window model: no caps, time-driven orders, safe pricing, no fines. */
@SpringBootTest
class HuddleRulesTests {

    @Autowired private HuddleService huddle;
    @Autowired private HuddlePricingService pricing;
    @Autowired private OperationalConfigController config;

    private OperationalConfigController.OperationalSettings saved;

    private void change(Map<String, Object> settings) {
        if (saved == null) saved = config.current();
        config.updateSettings(settings);
    }

    @AfterEach
    void restoreConfig() throws Exception {
        if (saved != null) {
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            config.updateSettings(mapper.convertValue(saved, Map.class));
            saved = null;
        }
    }

    // ---- Task 1: one pooled model, no size caps ------------------------------------------------------

    @Test
    void sixtyPeopleJoinOneWindowAndFullBagsOnlyAddRiderRuns() {
        String id = openWindow("biryani 9pm");
        huddle.processChatCommand("STU-ROHITH", "Rohith", id, "1 chicken biryani", "REST-A");
        Map<String, Object> row = pool(huddle.simulateExternalJoins(id, 59));

        assertEquals(60, row.get("effectiveMembers"));
        assertEquals("OPEN", poolOf(row).getStatus());
        Map<?, ?> plan = (Map<?, ?>) row.get("runPlan");
        int bag = config.current().riderRunCapacity;
        assertEquals((int) Math.ceil(60.0 / bag), plan.get("runs"));  // more runs, same window
    }

    @Test
    void aFullKitchenClosesOnlyThatRestaurant() {
        change(Map.of("restaurantCapacityPerWindow", 2));
        String id = openWindow("biryani 9pm");
        huddle.processChatCommand("STU-ROHITH", "Rohith", id, "1 chicken biryani", "REST-A");
        huddle.processChatCommand("STU-MOBINA", "Mobina", id, "1 paneer biryani", "REST-A");

        IllegalStateException full = assertThrows(IllegalStateException.class, () -> huddle.addMatchedItemToPool(
                id, "STU-SNEHA", "Sneha", menuItem(id, "REST-A"), 1, "", false));
        assertTrue(full.getMessage().contains("is full for 9:00 PM"), full.getMessage());

        // The window stays open and another restaurant still takes orders.
        Map<String, Object> row = pool(huddle.addMatchedItemToPool(id, "STU-SNEHA", "Sneha", menuItem(id, "REST-B"), 1, "", false));
        assertEquals("OPEN", poolOf(row).getStatus());
        Map<String, Object> restA = restaurant(row, "REST-A");
        assertEquals(true, restA.get("full"));
        assertEquals(false, restaurant(row, "REST-B").get("full"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void theOneAccountMcpLimitSplitsTheHostOrderIntoLabelledCarts() {
        String id = openWindow("biryani 9pm");
        for (String[] m : List.of(new String[]{"STU-ROHITH", "Rohith"}, new String[]{"STU-MOBINA", "Mobina"},
                new String[]{"STU-SNEHA", "Sneha"}, new String[]{"STU-MEGHANA", "Meghana"}, new String[]{"STU-POOJA", "Pooja"})) {
            huddle.addMatchedItemToPool(id, m[0], m[1], menuItem(id, "REST-A"), 2, "", false);
        }
        List<Map<String, Object>> hostOrders = (List<Map<String, Object>>) pool(huddle.getState()).get("hostOrders");
        assertTrue(hostOrders.size() >= 2, "more than ₹1,000 from one restaurant needs several carts");
        assertTrue(hostOrders.stream().allMatch(o -> (double) o.get("totalInr") <= config.current().mcpCartCapInr));
        assertTrue(hostOrders.stream().allMatch(o -> "Demo constraint".equals(o.get("label"))));
    }

    // ---- Task 2: orders placed by time --------------------------------------------------------------

    @Test
    @SuppressWarnings("unchecked")
    void eachRestaurantClosesOnItsOwnClockAndConfirmsWhoeverJoined() {
        String id = openWindow("biryani 9pm");
        Map<String, Object> row = pool(huddle.getState());
        HuddlePool pool = poolOf(row);
        var cfg = config.current();
        for (Map<String, Object> r : (List<Map<String, Object>>) row.get("restaurants")) {
            int expected = pool.getStartMinuteOffset()
                    - ((int) r.get("prepMinutes") + (int) r.get("travelMinutes") + cfg.cutoffBufferMinutes);
            assertEquals(expected, r.get("cutoffMinute"));
            assertEquals(expected - pool.getClockMinute(), r.get("closesInMinutes"));
        }

        // Two restaurants whose prep + travel differ, so their cutoffs differ.
        List<Map<String, Object>> rows = new ArrayList<>((List<Map<String, Object>>) row.get("restaurants"));
        rows.sort(Comparator.comparingInt(r -> (int) r.get("cutoffMinute")));
        String first = (String) rows.get(0).get("id");
        String later = (String) rows.stream().filter(r -> (int) r.get("cutoffMinute") > (int) rows.get(0).get("cutoffMinute"))
                .findFirst().orElseThrow().get("id");
        joinThree(id, first);
        huddle.addMatchedItemToPool(id, "STU-POOJA", "Pooja", menuItem(id, later), 1, "", false);
        huddle.addMatchedItemToPool(id, "STU-SAITEJA", "Sai Teja", menuItem(id, later), 1, "", false);
        int cutFirst = (int) restaurant(pool(huddle.getState()), first).get("cutoffMinute");

        row = pool(huddle.advanceClock(id, cutFirst - poolOf(pool(huddle.getState())).getClockMinute()));
        assertEquals("LOCKED", restaurant(row, first).get("state"));
        assertEquals("OPEN", restaurant(row, later).get("state"));
        assertEquals("OPEN", poolOf(row).getStatus());
        Map<String, String> statuses = statuses(row);
        assertEquals("CONFIRMED", statuses.get("STU-ROHITH"));
        assertNotNull(memberState(row, "STU-ROHITH").get("payBy"));
        assertEquals("RESERVED", statuses.get("STU-POOJA"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void unpaidMembersAreDroppedBeforeOrderingAndTheHostIsTold() {
        String id = openWindow("biryani 9pm");
        joinThree(id, "REST-A");
        huddle.addMatchedItemToPool(id, "STU-MEGHANA", "Meghana", menuItem(id, "REST-A"), 1, "", false);
        Map<String, Object> row = pool(huddle.triggerCutoffAndOptimize(id));
        Map<String, String> statuses = statuses(row);
        assertTrue(statuses.values().stream().allMatch("CONFIRMED"::equals));

        List<HuddlePayment> payments = (List<HuddlePayment>) row.get("payments");
        payments.stream().filter(p -> !p.getMemberId().equals("STU-MEGHANA"))
                .forEach(p -> huddle.updatePaymentStatus(p.getId(), "MARKED_PAID"));
        Map<String, Object> state = huddle.hostConfirmDryRunAndGenerateSplitPay(id);
        row = pool(state);

        statuses = statuses(row);
        assertEquals("DROPPED_UNPAID", statuses.get("STU-MEGHANA"));
        assertEquals("PREPARING", statuses.get("STU-ROHITH"));
        assertEquals("ORDERED", poolOf(row).getStatus());
        assertTrue(((List<HuddleOrderLine>) row.get("lines")).stream().noneMatch(l -> l.getMemberId().equals("STU-MEGHANA")));
        assertTrue(((List<HuddlePayment>) row.get("payments")).stream()
                .anyMatch(p -> p.getMemberId().equals("STU-MEGHANA") && "EXPIRED".equals(p.getStatus())));
        assertTrue(((List<HuddleChatMessage>) state.get("chatMessages")).stream()
                .anyMatch(m -> m.getMessageText().startsWith("Host: Meghana hadn't paid")));
        assertEquals(3, ((List<?>) row.get("handovers")).size());

        // Then Preparing → On the way → Arrived → Collected.
        assertEquals("ON_THE_WAY", statuses(pool(huddle.dispatch(id))).get("STU-ROHITH"));
        row = pool(huddle.arrive(id, 0));
        assertEquals("ARRIVED", statuses(row).get("STU-ROHITH"));
        GateHandover h = ((List<GateHandover>) row.get("handovers")).stream()
                .filter(x -> x.getMemberId().equals("STU-ROHITH")).findFirst().orElseThrow();
        assertEquals("COLLECTED", statuses(pool(huddle.verifyPickup(id, "STU-ROHITH", h.getSecretCode(), null))).get("STU-ROHITH"));
    }

    @Test
    void underThreeAtCutoffEachMemberChoosesNormalDeliveryOrCancelsFree() {
        String id = openWindow("biryani 9pm");
        huddle.processChatCommand("STU-ROHITH", "Rohith", id, "1 chicken biryani", "REST-A");
        huddle.processChatCommand("STU-MOBINA", "Mobina", id, "1 paneer biryani", "REST-A");
        Map<String, Object> row = pool(huddle.triggerCutoffAndOptimize(id));

        assertEquals("FALLBACK", poolOf(row).getStatus());
        assertEquals("FALLBACK_CHOICE", statuses(row).get("STU-ROHITH"));
        double normal = (double) memberState(row, "STU-ROHITH").get("normalDeliveryInr");
        assertEquals(config.current().soloDeliveryFeeInr + config.current().platformFeeInr, normal, 0.01);

        huddle.chooseFallback(id, "STU-ROHITH", "NORMAL");
        row = pool(huddle.chooseFallback(id, "STU-MOBINA", "CANCEL"));
        assertEquals("NORMAL_DELIVERY", statuses(row).get("STU-ROHITH"));
        assertEquals("CANCELLED_FREE", statuses(row).get("STU-MOBINA"));
        assertTrue(((List<?>) row.get("payments")).isEmpty(), "nobody is charged in the fallback");
    }

    @Test
    @SuppressWarnings("unchecked")
    void joiningAfterARestaurantsCutoffOffersTheNextWindowOrNormalDelivery() {
        String id = openWindow("biryani 9pm");
        String next = openWindow("rolls 10pm");
        joinThree(id, "REST-A");
        huddle.triggerCutoffAndOptimize(id);

        IllegalStateException late = assertThrows(IllegalStateException.class, () -> huddle.addMatchedItemToPool(
                id, "STU-POOJA", "Pooja", menuItem(id, "REST-A"), 1, "", false));
        assertTrue(late.getMessage().contains("order normally"), late.getMessage());

        Map<String, Object> state = huddle.processChatCommand("STU-POOJA", "Pooja", id, "can i get a chicken biryani", null);
        String reply = ((List<HuddleChatMessage>) state.get("chatMessages")).stream()
                .reduce((a, b) -> b).orElseThrow().getMessageText();
        HuddlePool nextPool = huddle.getState().get("pools") instanceof List<?> l
                ? ((List<Map<String, Object>>) l).stream().map(HuddleRulesTests::poolOf)
                .filter(p -> p.getId().equals(next)).findFirst().orElseThrow() : null;
        assertTrue(reply.contains("Join the " + nextPool.getWindowLabel() + " window"), reply);
        assertTrue(reply.contains("order normally"), reply);
    }

    @Test
    @SuppressWarnings("unchecked")
    void anUnavailableItemOnlyAffectsThoseMembersAndTheWindowContinues() {
        String id = openWindow("biryani 9pm");
        var items = huddle.menu(id, "REST-A");
        huddle.addMatchedItemToPool(id, "STU-ROHITH", "Rohith", items.get(0), 1, "", false);
        huddle.addMatchedItemToPool(id, "STU-MOBINA", "Mobina", items.get(0), 1, "", false);
        huddle.addMatchedItemToPool(id, "STU-SNEHA", "Sneha", items.get(1), 1, "", false);
        huddle.triggerCutoffAndOptimize(id);

        Map<String, Object> row = pool(huddle.markUnavailable(id, null, items.get(0).getId()));
        List<HuddleOrderLine> hit = ((List<HuddleOrderLine>) row.get("lines")).stream().filter(HuddleOrderLine::isUnavailable).toList();
        assertEquals(2, hit.size());
        assertTrue(((List<HuddleOrderLine>) row.get("lines")).stream()
                .filter(l -> l.getMemberId().equals("STU-SNEHA")).noneMatch(HuddleOrderLine::isUnavailable));

        String rohithLine = hit.stream().filter(l -> l.getMemberId().equals("STU-ROHITH")).findFirst().orElseThrow().getId();
        String mobinaLine = hit.stream().filter(l -> l.getMemberId().equals("STU-MOBINA")).findFirst().orElseThrow().getId();
        huddle.resolveUnavailable(id, rohithLine, "SWAP", items.get(2).getId());
        row = pool(huddle.resolveUnavailable(id, mobinaLine, "REFUND", null));

        assertEquals("REFUNDED", statuses(row).get("STU-MOBINA"));
        assertTrue((double) memberState(row, "STU-MOBINA").get("refundedInr") > 0);
        assertEquals(items.get(2).getName(), ((List<HuddleOrderLine>) row.get("lines")).stream()
                .filter(l -> l.getMemberId().equals("STU-ROHITH")).findFirst().orElseThrow().getItemName());
        huddle.payAllForDemo(id);
        assertEquals("ORDERED", poolOf(pool(huddle.hostConfirmDryRunAndGenerateSplitPay(id))).getStatus());
    }

    // ---- Task 3: pricing that scales safely -------------------------------------------------------------

    @Test
    void feeIsSoloMinusSixtyPercentOfTheSavingAndNeverBelowTheFloor() {
        var cfg = config.current();
        // 3 at one restaurant: share = (30 + 35) / 3 = 21.67, saving 23.33, fee = ceil(45 − 14) = 31.
        assertEquals(31.0, pricing.feeFromShare(65.0 / 3, 45));
        assertEquals(cfg.floorFeeInr, pricing.feeFromShare(2, 16), "a cheap solo price still pays the floor");
        assertEquals(65.0, pricing.feeFromShare(65, 45), "no saving: pay the cost and be told so");
        assertEquals(690.0, pricing.deliveryCost(12, 9));

        change(Map.of("memberSavingSharePct", 100.0));
        assertEquals(cfg.floorFeeInr, pricing.fee(50, List.of(50)), "even giving members all the saving, the floor holds");
    }

    @Test
    @SuppressWarnings("unchecked")
    void theFeeLadderNeverGoesUpAsMorePeopleJoin() {
        List<Map<String, Object>> steps = (List<Map<String, Object>>) pricing.buildFeeLadder(1).get("steps");
        for (int i = 1; i < steps.size(); i++) {
            assertTrue((double) steps.get(i).get("feePerMemberInr") <= (double) steps.get(i - 1).get("feePerMemberInr"),
                    "ladder went up at " + steps.get(i).get("members"));
        }
    }

    @Test
    void theFeeShownWhenJoiningIsTheMostTheMemberPays() {
        String id = openWindow("biryani 9pm");
        joinThree(id, "REST-A");
        double atJoin = fee(huddle.getState(), "STU-SNEHA");

        huddle.simulateExternalJoins(id, 5);
        double withMore = fee(huddle.getState(), "STU-SNEHA");
        assertTrue(withMore < atJoin, "more people: cheaper");

        // Everyone else leaves: the cost per person rises, but Sneha's fee does not.
        Map<String, Object> state = huddle.getState();
        @SuppressWarnings("unchecked")
        List<HuddleOrderLine> lines = (List<HuddleOrderLine>) pool(state).get("lines");
        lines.stream().filter(l -> !l.getMemberId().equals("STU-SNEHA")).forEach(l -> huddle.removeLine(id, l.getId()));
        double alone = fee(huddle.getState(), "STU-SNEHA");
        assertEquals(withMore, alone, "the price lock only ever drops");
        assertTrue(alone < pricing.fee(1, List.of(1)), "Swiggy absorbs the higher cost");
    }

    @Test
    void joiningAloneIsFlaggedAsNoSaving() {
        var lone = List.of(new CartLine("M1", "A", "R1", 1, 250, false));
        MemberPrice m = pricing.price(lone, "R1", false, Map.of()).members().get(0);
        assertTrue(m.pooledPriceInr() > m.soloPriceInr());
        assertTrue(m.savesInr() < 0, "shown as \"joining doesn't save you money right now\"");
    }

    @Test
    @SuppressWarnings("unchecked")
    void aHundredPeopleNeedAboutNineRunsAndTwelvePickupsAndEveryoneStillSaves() {
        Map<String, Object> row = pool(huddle.triggerDemoHundredScenario(), "HUD-HUNDRED-DEMO");
        assertEquals(100, row.get("effectiveMembers"));
        Map<String, Object> plan = (Map<String, Object>) row.get("runPlan");
        assertEquals(9, plan.get("runs"));
        assertEquals(12, plan.get("pickups"));
        assertEquals(690.0, (double) plan.get("deliveryCostInr"), 0.01);

        List<MemberPrice> members = (List<MemberPrice>) row.get("members");
        double floor = config.current().floorFeeInr;
        assertTrue(members.stream().allMatch(m -> m.feeInr() >= floor), "every member pays at least the floor");
        assertTrue(members.stream().allMatch(m -> m.savesInr() != null && m.savesInr() > 0), "every member saves vs solo");

        Map<String, Object> money = (Map<String, Object>) row.get("economics");
        assertTrue((double) money.get("swiggyDeliverySurplusInr") > 0, "riders are paid from fees with money left over");
        assertTrue((double) money.get("feesCollectedInr") >= (double) money.get("deliveryCostInr"));
        assertTrue((double) money.get("studentsSavedInr") > 0);
        assertTrue(String.valueOf(money.get("commissionLabel")).contains("company-wide average"));
        assertNotNull(money.get("riderPayFormula"));
        assertNotNull(money.get("platformFeesInr"));
    }

    // ---- Task 4: pickup without penalties ---------------------------------------------------------------

    @Test
    @SuppressWarnings("unchecked")
    void afterTheGracePeriodBagsMoveToTheDelegateOrShelfAndNobodyIsFined() {
        String id = openWindow("biryani 9pm");
        joinThree(id, "REST-A");
        huddle.triggerCutoffAndOptimize(id);
        huddle.payAllForDemo(id);
        huddle.hostConfirmDryRunAndGenerateSplitPay(id);

        Map<String, Object> state = huddle.delegatePickup(id, "STU-ROHITH", "STU-MOBINA");
        FloorRunnerAssignment runner = (FloorRunnerAssignment) pool(state).get("runner");
        assertEquals("STU-MOBINA", runner.getMemberId(), "the delegate is the floor runner");
        assertTrue(runner.getRewardLabel().contains("proposed"));

        huddle.dispatch(id);
        huddle.arrive(id, 0);
        assertEquals(5, config.current().pickupGraceMinutes);
        Map<String, Object> row = pool(huddle.advanceSimulatedGateClock(id, 6));
        Map<String, String> where = new HashMap<>();
        ((List<GateHandover>) row.get("handovers")).forEach(h -> where.put(h.getMemberId(), h.getBagLocation()));
        assertEquals("WITH_DELEGATE", where.get("STU-ROHITH"));
        assertEquals("WITH_RUNNER", where.get("STU-SNEHA"));
        assertEquals("ON_SHELF", where.get("STU-MOBINA"), "the runner's own bag waits on the shelf");

        for (GateHandover h : (List<GateHandover>) row.get("handovers")) {
            row = pool(huddle.verifyPickup(id, h.getMemberId(), h.getSecretCode(), null));
        }
        assertTrue(((List<GateHandover>) row.get("handovers")).stream().allMatch(h -> h.getLateFeeInr() == 0.0));
        assertEquals("DELIVERED", poolOf(row).getStatus());
    }

    @Test
    @SuppressWarnings("unchecked")
    void aLateRiderCreditsEveryMemberAutomatically() {
        Map<String, Object> row = pool(huddle.triggerDemoMissedWindowScenario(), "HUD-MISSED-DEMO");
        assertEquals("CREDITED", poolOf(row).getStatus());
        List<WindowCredit> credits = (List<WindowCredit>) row.get("credits");
        assertEquals(3, credits.size());
        assertTrue(credits.stream().allMatch(c -> c.getAmountInr() == config.current().missedCreditInr));
    }

    // ---- helpers ------------------------------------------------------------------------------------------

    private String openWindow(String request) {
        if (request.contains("biryani")) huddle.resetForDemo(true);
        Map<String, Object> state = huddle.processChatCommand("STU-ROHITH", "Rohith", null, "/huddle " + request, null);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> pools = (List<Map<String, Object>>) state.get("pools");
        return poolOf(pools.get(pools.size() - 1)).getId();
    }

    private void joinThree(String id, String restaurantId) {
        huddle.addMatchedItemToPool(id, "STU-ROHITH", "Rohith", menuItem(id, restaurantId), 1, "", false);
        huddle.addMatchedItemToPool(id, "STU-MOBINA", "Mobina", menuItem(id, restaurantId), 1, "", false);
        huddle.addMatchedItemToPool(id, "STU-SNEHA", "Sneha", menuItem(id, restaurantId), 1, "", false);
    }

    private com.swiggy.gatewindows.orders.MenuItemEntity menuItem(String poolId, String restaurantId) {
        return huddle.menu(poolId, restaurantId).get(0);
    }

    private static Map<String, Object> pool(Map<String, Object> state) {
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> pools = (List<Map<String, Object>>) state.get("pools");
        return pools.get(0);
    }

    private static Map<String, Object> pool(Map<String, Object> state, String id) {
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> pools = (List<Map<String, Object>>) state.get("pools");
        return pools.stream().filter(p -> poolOf(p).getId().equals(id)).findFirst().orElseThrow();
    }

    private static HuddlePool poolOf(Map<String, Object> row) {
        return (HuddlePool) row.get("pool");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> restaurant(Map<String, Object> row, String id) {
        return ((List<Map<String, Object>>) row.get("restaurants")).stream()
                .filter(r -> id.equals(r.get("id"))).findFirst().orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> statuses(Map<String, Object> row) {
        Map<String, String> out = new HashMap<>();
        ((List<Map<String, Object>>) row.get("memberStates")).forEach(m -> out.put((String) m.get("memberId"), (String) m.get("status")));
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> memberState(Map<String, Object> row, String memberId) {
        return ((List<Map<String, Object>>) row.get("memberStates")).stream()
                .filter(m -> memberId.equals(m.get("memberId"))).findFirst().orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private static double fee(Map<String, Object> state, String memberId) {
        return ((List<MemberPrice>) pool(state).get("members")).stream()
                .filter(m -> m.memberId().equals(memberId)).findFirst().orElseThrow().feeInr();
    }
}
