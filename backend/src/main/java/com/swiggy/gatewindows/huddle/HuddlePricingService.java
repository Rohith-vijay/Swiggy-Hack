package com.swiggy.gatewindows.huddle;

import com.swiggy.gatewindows.config.OperationalConfigController;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Window pricing rules.
 * <ul>
 *   <li>Delivery cost of a window = pickups × pickup cost + rider runs × run cost (illustrative assumption).
 *       Runs come from packing orders into rider bags; a full bag adds a run to the same window.</li>
 *   <li>A member's cost share = run cost ÷ all members + each of their restaurants' pickup cost ÷ its members.</li>
 *   <li>Fee = max(floor, solo fee − member share × saving), saving = solo fee − cost share (60/40 by default).
 *       With no saving the fee is the cost share and the member is told joining doesn't save money.</li>
 *   <li>Price lock: a member's fee never rises above the lowest fee they have been shown.</li>
 *   <li>A restaurant other than the first counts only once 2 members order from it.</li>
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
                              Double soloPriceInr, Double savesInr, double costShareInr, Double lockedFeeInr) {
        public MemberPrice(String memberId, String memberName, boolean simulated, int carts, double feeInr,
                           double platformFeeInr, double pooledPriceInr, Double soloPriceInr, Double savesInr) {
            this(memberId, memberName, simulated, carts, feeInr, platformFeeInr, pooledPriceInr, soloPriceInr,
                    savesInr, feeInr, null);
        }
    }

    /**
     * Rider runs for a window. Orders (one member's cart at one restaurant) are packed restaurant by
     * restaurant into bags of {@code riderRunCapacity}; a run that takes the tail of one restaurant and
     * the head of the next makes two pickups.
     */
    public record RunPlan(int runs, int pickups, Map<String, Integer> pickupsByRestaurant,
                          List<Map<String, Integer>> bags) {}

    /** An order from a restaurant that does not yet have enough members. */
    public record Pending(String memberId, String memberName, String restaurantId,
                          double extraDeliveryInr, double platformFeeInr) {}

    public record WindowPrice(List<MemberPrice> members, List<Pending> pending, Set<String> lockedRestaurantIds,
                              List<CartLine> activeLines, double joinFeeInr, RunPlan plan, double deliveryCostInr) {
        public WindowPrice(List<MemberPrice> members, List<Pending> pending, Set<String> lockedRestaurantIds,
                           List<CartLine> activeLines, double joinFeeInr) {
            this(members, pending, lockedRestaurantIds, activeLines, joinFeeInr, new RunPlan(0, 0, Map.of(), List.of()), 0);
        }

        public int memberCount() {
            return members.size();
        }

        public Optional<MemberPrice> member(String memberId) {
            return members.stream().filter(m -> m.memberId().equals(memberId)).findFirst();
        }
    }

    /** Packs orders into rider bags, largest restaurant first, keeping each restaurant's orders together. */
    public RunPlan planRuns(Map<String, Integer> ordersByRestaurant) {
        int cap = Math.max(1, configController.current().riderRunCapacity);
        List<Map.Entry<String, Integer>> order = new ArrayList<>(ordersByRestaurant.entrySet());
        order.removeIf(e -> e.getValue() <= 0);
        order.sort(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()));
        List<Map<String, Integer>> bags = new ArrayList<>();
        Map<String, Integer> bag = new LinkedHashMap<>();
        int load = 0;
        for (var e : order) {
            int left = e.getValue();
            while (left > 0) {
                if (load == cap) {
                    bags.add(bag);
                    bag = new LinkedHashMap<>();
                    load = 0;
                }
                int take = Math.min(left, cap - load);
                bag.merge(e.getKey(), take, Integer::sum);
                load += take;
                left -= take;
            }
        }
        if (load > 0) bags.add(bag);
        Map<String, Integer> pickups = new LinkedHashMap<>();
        bags.forEach(b -> b.keySet().forEach(r -> pickups.merge(r, 1, Integer::sum)));
        int totalPickups = pickups.values().stream().mapToInt(Integer::intValue).sum();
        return new RunPlan(bags.size(), totalPickups, pickups, bags);
    }

    /** Illustrative assumption: every pickup and every rider run has a fixed cost. */
    public double deliveryCost(int pickups, int runs) {
        var cfg = configController.current();
        return round2(pickups * cfg.pickupCostInr + runs * cfg.dropCostInr);
    }

    /**
     * Fee from a member's cost share and what the same delivery costs them alone. The member keeps
     * {@code memberSavingSharePct} of the saving; the floor always applies.
     */
    public double feeFromShare(double costShare, double soloDelivery) {
        var cfg = configController.current();
        double saving = soloDelivery - costShare;
        double raw = saving > 0
                ? soloDelivery - cfg.memberSavingSharePct / 100.0 * saving
                : costShare;
        return Math.max(cfg.floorFeeInr, Math.ceil(raw - 1e-9));
    }

    /**
     * Fee for one member when the run plan is estimated: one restaurant's orders fill bags on their own.
     * @param restaurantMemberCounts for each restaurant this member orders from, how many members order there
     */
    public double fee(int allMembers, Collection<Integer> restaurantMemberCounts) {
        var cfg = configController.current();
        int cap = Math.max(1, cfg.riderRunCapacity);
        int all = Math.max(1, allMembers);
        double share = Math.ceil(all / (double) cap) * cfg.dropCostInr / all;
        for (int count : restaurantMemberCounts) {
            int c = Math.max(1, count);
            share += Math.ceil(c / (double) cap) * cfg.pickupCostInr / c;
        }
        return feeFromShare(share, cfg.soloDeliveryFeeInr * Math.max(1, restaurantMemberCounts.size()));
    }

    /**
     * @param live       true when solo prices must come from real Swiggy carts
     * @param liveQuotes real prices keyed by "memberId|restaurantId"; ignored for sample windows
     */
    public WindowPrice price(List<CartLine> lines, String primaryRestaurantId, boolean live,
                             Map<String, SoloCart> liveQuotes) {
        return price(lines, primaryRestaurantId, live, liveQuotes, Map.of());
    }

    /** @param priceLocks lowest fee each member has been shown; their fee never goes above it */
    public WindowPrice price(List<CartLine> lines, String primaryRestaurantId, boolean live,
                             Map<String, SoloCart> liveQuotes, Map<String, Double> priceLocks) {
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

        // Orders per restaurant among unlocked restaurants, packed into rider bags.
        Map<String, Integer> ordersByRestaurant = new LinkedHashMap<>();
        membersByRestaurant.forEach((r, m) -> {
            if (!locked.contains(r)) ordersByRestaurant.put(r, m.size());
        });
        RunPlan plan = planRuns(ordersByRestaurant);
        double runShare = total == 0 ? 0 : plan.runs() * cfg.dropCostInr / total;

        List<MemberPrice> members = new ArrayList<>();
        byMember.forEach((memberId, own) -> {
            List<String> restaurants = own.stream().map(CartLine::restaurantId).distinct().toList();
            double share = runShare;
            for (String r : restaurants) {
                share += plan.pickupsByRestaurant().getOrDefault(r, 1) * cfg.pickupCostInr
                        / membersByRestaurant.get(r).size();
            }

            double platform = 0;
            double soloDeliveryForFee = 0;
            Double solo = 0.0;
            for (String restaurantId : restaurants) {
                SoloCart quote = live ? liveQuotes.get(memberId + "|" + restaurantId) : null;
                double cartPlatform = quote != null ? quote.platformInr() : cfg.platformFeeInr;
                platform += cartPlatform;
                soloDeliveryForFee += quote != null ? quote.deliveryInr() : cfg.soloDeliveryFeeInr;
                if (live && quote == null) {
                    solo = null;
                } else if (solo != null) {
                    solo += (live ? quote.deliveryInr() : cfg.soloDeliveryFeeInr) + cartPlatform;
                }
            }
            double fee = feeFromShare(share, soloDeliveryForFee);
            Double lock = priceLocks.get(memberId);
            if (lock != null) {
                fee = Math.min(fee, lock);
            }
            double pooled = round2(fee + platform);
            members.add(new MemberPrice(memberId, own.get(0).memberName(), own.get(0).simulated(), restaurants.size(),
                    fee, round2(platform), pooled,
                    solo == null ? null : round2(solo),
                    solo == null ? null : round2(solo - pooled),
                    round2(share), lock));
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
        return new WindowPrice(members, pending, locked, active, joinFee, plan,
                deliveryCost(plan.pickups(), plan.runs()));
    }

    public double riderPay(int runs, int pickups, int items) {
        var cfg = configController.current();
        return runs * cfg.riderDropPayInr + pickups * cfg.riderPickupPayInr + items * cfg.riderItemBonusInr;
    }

    /** Fee by pool size when everyone orders from one restaurant. */
    public Map<String, Object> buildFeeLadder(int currentMembers) {
        var cfg = configController.current();
        List<Map<String, Object>> steps = new ArrayList<>();
        // Full bags: a part-filled extra run makes the estimate jump, so show bag-size multiples.
        int bag = Math.max(1, cfg.riderRunCapacity);
        for (int checkpoint : new int[]{cfg.minPoolSize, Math.max(cfg.minPoolSize + 1, bag / 2), bag, bag * 2, bag * 8}) {
            if (steps.stream().anyMatch(s -> (int) s.get("members") >= checkpoint)) continue;
            steps.add(Map.of(
                    "members", checkpoint,
                    "feePerMemberInr", fee(checkpoint, List.of(checkpoint)),
                    "reached", currentMembers >= checkpoint));
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("label", "Illustrative assumption (config-driven)");
        out.put("formula", String.format(Locale.ROOT,
                "fee = max(₹%.0f, solo fee − %.0f%% of your saving); saving = solo fee − your share of "
                        + "(pickups × ₹%.0f + rider runs × ₹%.0f); bags hold %d orders",
                cfg.floorFeeInr, cfg.memberSavingSharePct, cfg.pickupCostInr, cfg.dropCostInr, cfg.riderRunCapacity));
        out.put("memberSavingSharePct", cfg.memberSavingSharePct);
        out.put("floorFeeInr", cfg.floorFeeInr);
        out.put("soloDeliveryFeeInr", cfg.soloDeliveryFeeInr);
        out.put("platformFeeInr", cfg.platformFeeInr);
        out.put("steps", steps);
        return out;
    }

    public Map<String, Object> economics(WindowPrice price, int runs, double riderPay, double runnerReward,
                                         double credits) {
        return economics(price, runs, price.plan().pickups(), riderPay, runnerReward, credits);
    }

    /** Money for one window. "Alone" means one delivery per member per restaurant. */
    public Map<String, Object> economics(WindowPrice price, int runs, int pickups, double riderPay,
                                         double runnerReward, double credits) {
        var cfg = configController.current();
        int carts = price.members().stream().mapToInt(MemberPrice::carts).sum();
        double foodValue = price.activeLines().stream().mapToDouble(CartLine::totalInr).sum();
        double fees = price.members().stream().mapToDouble(MemberPrice::feeInr).sum();
        double platformFees = price.members().stream().mapToDouble(MemberPrice::platformFeeInr).sum();
        List<MemberPrice> compared = price.members().stream().filter(m -> m.savesInr() != null).toList();
        double commission = foodValue * cfg.takeRatePct / 100.0;
        double soloCost = carts * cfg.soloDeliveryCostInr;
        double deliveryCost = deliveryCost(pickups, runs);
        double surplus = round2(fees - riderPay - runnerReward - credits);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("label", "Delivery costs and fees are our assumptions, not Swiggy figures");
        out.put("soloTrips", carts);
        out.put("pooledRuns", runs);
        out.put("pickups", pickups);
        out.put("tripsAvoided", Math.max(0, carts - runs));
        out.put("members", price.memberCount());
        out.put("membersCompared", compared.size());
        out.put("membersPayingMore", (int) compared.stream().filter(m -> m.savesInr() < 0).count());
        out.put("membersAtFloor", (int) price.members().stream().filter(m -> m.feeInr() <= cfg.floorFeeInr).count());
        // Net across members, so anyone paying more is subtracted rather than hidden.
        out.put("studentsSavedInr", compared.isEmpty() ? null
                : round2(compared.stream().mapToDouble(MemberPrice::savesInr).sum()));
        out.put("deliveryCostInr", deliveryCost);
        out.put("deliveryCostFormula", String.format(Locale.ROOT, "%d pickups × ₹%.0f + %d rider runs × ₹%.0f",
                pickups, cfg.pickupCostInr, runs, cfg.dropCostInr));
        out.put("deliveryCostLabel", "Illustrative assumption");
        out.put("memberSavingSharePct", cfg.memberSavingSharePct);
        out.put("floorFeeInr", cfg.floorFeeInr);
        out.put("soloTripCostInr", cfg.soloDeliveryCostInr);
        out.put("soloDeliveryCostInr", soloCost);
        out.put("deliveryCostSavedInr", round2(soloCost - riderPay));
        out.put("riderPayInr", riderPay);
        out.put("riderPayFormula", String.format(Locale.ROOT, "₹%.0f per pickup + ₹%.0f per drop + ₹%.0f per item",
                cfg.riderPickupPayInr, cfg.riderDropPayInr, cfg.riderItemBonusInr));
        out.put("riderPayPerRunInr", runs == 0 ? 0 : Math.round(riderPay / runs));
        out.put("feesCollectedInr", round2(fees));
        out.put("runnerRewardInr", runnerReward);
        out.put("creditsInr", credits);
        out.put("deliveryMarginInr", surplus);
        out.put("swiggyDeliverySurplusInr", surplus);
        out.put("foodValueInr", round2(foodValue));
        out.put("takeRatePct", cfg.takeRatePct);
        out.put("commissionInr", round2(commission));
        out.put("commissionLabel", String.format(Locale.ROOT,
                "Estimate at %.1f%%, Swiggy's reported company-wide average take rate (Q2 FY27), "
                        + "not this product's real number", cfg.takeRatePct));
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
