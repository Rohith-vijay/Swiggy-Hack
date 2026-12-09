package com.swiggy.gatewindows.huddle;

import com.swiggy.gatewindows.config.OperationalConfigController;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Window pricing rules.
 * <ul>
 *   <li>A member's delivery fee = drop cost / all members + pickup cost / members of each restaurant
 *       they order from, rounded up, never below the floor.</li>
 *   <li>A second restaurant counts only once 2 members order from it.</li>
 *   <li>Platform fees are paid per cart whether pooled or not, so they appear on both sides of the
 *       comparison with ordering alone.</li>
 * </ul>
 * Costs are illustrative. Take rate and platform fee are Swiggy's published company-wide figures.
 */
@Service
public class HuddlePricingService {

    public static final int SECOND_RESTAURANT_MIN_MEMBERS = 2;

    private final OperationalConfigController configController;

    public HuddlePricingService(OperationalConfigController configController) {
        this.configController = configController;
    }

    public record CartLine(String memberId, String memberName, String restaurantId,
                           int quantity, double totalInr, boolean simulated) {}

    /** What one cart would cost ordered alone, from a real Swiggy cart. */
    public record SoloCart(double deliveryInr, double platformInr) {}

    public record MemberPrice(String memberId, String memberName, boolean simulated, int carts,
                              double feeInr, double platformFeeInr, double pooledPriceInr,
                              Double soloPriceInr, Double savesInr) {}

    /** An order from a restaurant that does not yet have enough members. */
    public record Pending(String memberId, String memberName, String restaurantId,
                          double extraDeliveryInr, double platformFeeInr) {}

    public record WindowPrice(List<MemberPrice> members, List<Pending> pending, Set<String> lockedRestaurantIds,
                              List<CartLine> activeLines, double joinFeeInr) {
        public int memberCount() {
            return members.size();
        }

        public Optional<MemberPrice> member(String memberId) {
            return members.stream().filter(m -> m.memberId().equals(memberId)).findFirst();
        }
    }

    /** @param restaurantMemberCounts for each restaurant this member orders from, how many members order there */
    public double fee(int allMembers, Collection<Integer> restaurantMemberCounts) {
        var cfg = configController.current();
        double raw = cfg.dropCostInr / Math.max(1, allMembers);
        for (int count : restaurantMemberCounts) {
            raw += cfg.pickupCostInr / Math.max(1, count);
        }
        return Math.max(cfg.floorFeeInr, Math.ceil(raw - 1e-9));
    }

    /**
     * @param live       true when solo prices must come from real Swiggy carts
     * @param liveQuotes real prices keyed by "memberId|restaurantId"; ignored for sample windows
     */
    public WindowPrice price(List<CartLine> lines, String primaryRestaurantId, boolean live,
                             Map<String, SoloCart> liveQuotes) {
        var cfg = configController.current();
        Map<String, Set<String>> membersByRestaurant = new LinkedHashMap<>();
        lines.forEach(l -> membersByRestaurant.computeIfAbsent(l.restaurantId(), k -> new LinkedHashSet<>()).add(l.memberId()));

        Set<String> locked = new LinkedHashSet<>();
        membersByRestaurant.forEach((restaurantId, members) -> {
            if (!restaurantId.equals(primaryRestaurantId) && members.size() < SECOND_RESTAURANT_MIN_MEMBERS) {
                locked.add(restaurantId);
            }
        });
        List<CartLine> active = lines.stream().filter(l -> !locked.contains(l.restaurantId())).toList();

        Map<String, List<CartLine>> byMember = new LinkedHashMap<>();
        active.forEach(l -> byMember.computeIfAbsent(l.memberId(), k -> new ArrayList<>()).add(l));
        int total = byMember.size();

        List<MemberPrice> members = new ArrayList<>();
        byMember.forEach((memberId, own) -> {
            List<String> restaurants = own.stream().map(CartLine::restaurantId).distinct().toList();
            double fee = fee(total, restaurants.stream().map(r -> membersByRestaurant.get(r).size()).toList());

            double platform = 0;
            Double solo = 0.0;
            for (String restaurantId : restaurants) {
                SoloCart quote = live ? liveQuotes.get(memberId + "|" + restaurantId) : null;
                double cartPlatform = quote != null ? quote.platformInr() : cfg.platformFeeInr;
                platform += cartPlatform;
                if (live && quote == null) {
                    solo = null;
                } else if (solo != null) {
                    solo += (live ? quote.deliveryInr() : cfg.soloDeliveryFeeInr) + cartPlatform;
                }
            }
            double pooled = round2(fee + platform);
            members.add(new MemberPrice(memberId, own.get(0).memberName(), own.get(0).simulated(), restaurants.size(),
                    fee, round2(platform), pooled,
                    solo == null ? null : round2(solo),
                    solo == null ? null : round2(solo - pooled)));
        });

        List<Pending> pending = new ArrayList<>();
        for (String restaurantId : locked) {
            for (String memberId : membersByRestaurant.get(restaurantId)) {
                CartLine line = lines.stream()
                        .filter(l -> l.memberId().equals(memberId) && l.restaurantId().equals(restaurantId))
                        .findFirst().orElseThrow();
                // Worst case: the second person is already in the window, so the drop share does not fall.
                List<Integer> counts = new ArrayList<>();
                List<CartLine> own = byMember.getOrDefault(memberId, List.of());
                own.stream().map(CartLine::restaurantId).distinct()
                        .forEach(r -> counts.add(membersByRestaurant.get(r).size()));
                counts.add(SECOND_RESTAURANT_MIN_MEMBERS);
                int membersThen = own.isEmpty() ? Math.max(total + 1, SECOND_RESTAURANT_MIN_MEMBERS) : total;
                double current = members.stream().filter(m -> m.memberId().equals(memberId))
                        .mapToDouble(MemberPrice::feeInr).findFirst().orElse(0);
                pending.add(new Pending(memberId, line.memberName(), restaurantId,
                        Math.max(0, fee(membersThen, counts) - current), cfg.platformFeeInr));
            }
        }

        int primaryMembers = membersByRestaurant.getOrDefault(primaryRestaurantId, Set.of()).size();
        double joinFee = fee(total + 1, List.of(primaryMembers + 1));
        return new WindowPrice(members, pending, locked, active, joinFee);
    }

    public double riderPay(int runs, int pickups, int items) {
        var cfg = configController.current();
        return runs * cfg.riderDropPayInr + pickups * cfg.riderPickupPayInr + items * cfg.riderItemBonusInr;
    }

    /** Fee by pool size when everyone orders from one restaurant. */
    public Map<String, Object> buildFeeLadder(int currentMembers) {
        var cfg = configController.current();
        List<Map<String, Object>> steps = new ArrayList<>();
        for (int checkpoint : new int[]{cfg.minPoolSize, 4, 6, 8, 10}) {
            if (steps.stream().anyMatch(s -> (int) s.get("members") >= checkpoint)) continue;
            steps.add(Map.of(
                    "members", checkpoint,
                    "feePerMemberInr", fee(checkpoint, List.of(checkpoint)),
                    "reached", currentMembers >= checkpoint));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("label", "Illustrative assumption (config-driven)");
        out.put("formula", String.format("max(₹%.0f, ₹%.0f drop ÷ all members + ₹%.0f pickup ÷ members at your restaurant)",
                cfg.floorFeeInr, cfg.dropCostInr, cfg.pickupCostInr));
        out.put("soloDeliveryFeeInr", cfg.soloDeliveryFeeInr);
        out.put("platformFeeInr", cfg.platformFeeInr);
        out.put("steps", steps);
        return out;
    }

    public Map<String, Object> economics(WindowPrice price, int runs, double riderPay, double runnerReward,
                                         double credits) {
        return economics(price, runs, riderPay, runnerReward, credits, 0.0);
    }

    /** Money for one window. "Alone" means one delivery per member per restaurant. */
    public Map<String, Object> economics(WindowPrice price, int runs, double riderPay, double runnerReward,
                                         double credits, double latePickupFees) {
        var cfg = configController.current();
        int carts = price.members().stream().mapToInt(MemberPrice::carts).sum();
        double foodValue = price.activeLines().stream().mapToDouble(CartLine::totalInr).sum();
        double fees = price.members().stream().mapToDouble(MemberPrice::feeInr).sum();
        double platformFees = price.members().stream().mapToDouble(MemberPrice::platformFeeInr).sum();
        List<MemberPrice> compared = price.members().stream().filter(m -> m.savesInr() != null).toList();
        double commission = foodValue * cfg.takeRatePct / 100.0;
        double soloCost = carts * cfg.soloDeliveryCostInr;

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("label", "Delivery costs and fees are our assumptions, not Swiggy figures");
        out.put("soloTrips", carts);
        out.put("pooledRuns", runs);
        out.put("tripsAvoided", Math.max(0, carts - runs));
        out.put("members", price.memberCount());
        out.put("membersCompared", compared.size());
        out.put("membersPayingMore", (int) compared.stream().filter(m -> m.savesInr() < 0).count());
        // Net across members, so anyone paying more is subtracted rather than hidden.
        out.put("studentsSavedInr", compared.isEmpty() ? null
                : round2(compared.stream().mapToDouble(MemberPrice::savesInr).sum()));
        out.put("soloTripCostInr", cfg.soloDeliveryCostInr);
        out.put("soloDeliveryCostInr", soloCost);
        out.put("deliveryCostSavedInr", round2(soloCost - riderPay));
        out.put("riderPayInr", riderPay);
        out.put("riderPayPerRunInr", runs == 0 ? 0 : Math.round(riderPay / runs));
        out.put("feesCollectedInr", fees);
        out.put("runnerRewardInr", runnerReward);
        out.put("creditsInr", credits);
        out.put("latePickupFeesInr", round2(latePickupFees));
        out.put("deliveryMarginInr", round2(fees - riderPay - runnerReward - credits + latePickupFees));
        out.put("foodValueInr", round2(foodValue));
        out.put("takeRatePct", cfg.takeRatePct);
        out.put("commissionInr", round2(commission));
        out.put("platformFeesInr", round2(platformFees));
        out.put("swiggyEarnsInr", round2(commission + platformFees));
        out.put("swiggyEarnsNote", String.format(
                "%.1f%% is Swiggy's reported company-wide food delivery take rate (Q2 FY27), and ₹%.2f its platform fee; "
                        + "neither is measured for this product. A reported take rate may already include customer fees, "
                        + "so this total can overstate.", cfg.takeRatePct, cfg.platformFeeInr));
        return out;
    }

    /** Transparent rule-based demand forecast from the average mess rating (synthetic). */
    public int forecastJoinsFromMessRating(double avgRating) {
        if (avgRating <= 2.0) return 11;
        if (avgRating <= 2.5) return 8;
        if (avgRating <= 3.2) return 5;
        return 2;
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
