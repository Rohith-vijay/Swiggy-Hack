package com.swiggy.gatewindows.huddle;

import com.swiggy.gatewindows.config.OperationalConfigController;
import com.swiggy.gatewindows.huddle.HuddlePricingService.CartLine;
import com.swiggy.gatewindows.huddle.HuddlePricingService.WindowPrice;
import com.swiggy.gatewindows.orders.MenuItemEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/huddle")
public class HuddleController {

    private final HuddleService huddleService;
    private final HuddleCatalogService catalog;
    private final HuddlePricingService pricing;
    private final OperationalConfigController config;

    public HuddleController(HuddleService huddleService, HuddleCatalogService catalog,
                            HuddlePricingService pricing, OperationalConfigController config) {
        this.huddleService = huddleService;
        this.catalog = catalog;
        this.pricing = pricing;
        this.config = config;
    }

    /** Money for a hypothetical window, priced by the same rules as real windows. */
    @GetMapping("/economics")
    public Map<String, Object> economics(@RequestParam(defaultValue = "8") int members,
                                         @RequestParam(defaultValue = "2") int restaurants,
                                         @RequestParam(defaultValue = "2") int secondMembers) {
        var cfg = config.current();
        int m = Math.max(2, Math.min(200, members));
        boolean two = restaurants > 1;
        int second = two ? Math.max(HuddlePricingService.SECOND_RESTAURANT_MIN_MEMBERS, Math.min(m, secondMembers)) : 0;
        List<CartLine> lines = new ArrayList<>();
        for (int i = 0; i < m; i++) {
            lines.add(new CartLine("M" + i, "Student " + (i + 1), i < second ? "B" : "A", 1,
                    cfg.illustrativeOrderValueInr, false));
        }
        WindowPrice price = pricing.price(lines, "A", false, Map.of());
        int runs = price.plan().runs();
        int pickups = price.plan().pickups();
        Map<String, Object> out = new LinkedHashMap<>(pricing.economics(price, runs, pickups,
                pricing.riderPay(runs, pickups, m), 0.0, 0));
        out.put("memberPrices", price.members());
        out.put("secondMembers", second);
        out.put("orderValueInr", cfg.illustrativeOrderValueInr);
        out.put("pooled", m >= cfg.minPoolSize);
        out.put("minPoolSize", cfg.minPoolSize);
        return out;
    }

    @GetMapping("/state")
    public Map<String, Object> state() {
        return huddleService.getState();
    }

    @PostMapping("/reset")
    public Map<String, Object> reset() {
        return huddleService.resetForDemo(true);
    }

    @PostMapping("/catalog/address")
    public Map<String, Object> selectAddress(@RequestBody Map<String, String> body) {
        catalog.selectAddress(body.get("addressId"), body.get("label"));
        return huddleService.getState();
    }

    @PostMapping("/mess/menu")
    public Map<String, Object> postMessMenu(@RequestBody(required = false) Map<String, String> body) {
        String sender = body != null ? body.getOrDefault("senderName", "Rohith") : "Rohith";
        return huddleService.postMessMenuCommand(sender);
    }

    @PostMapping("/mess/rate")
    public Map<String, Object> rateMess(@RequestBody Map<String, Object> body) {
        String name = String.valueOf(body.getOrDefault("memberName", "Rohith"));
        int score = ((Number) body.getOrDefault("score", 2)).intValue();
        String comment = body.get("comment") != null ? String.valueOf(body.get("comment")) : "";
        return huddleService.submitMessRating(name, score, comment);
    }

    @PostMapping("/chat/command")
    public Map<String, Object> chatCommand(@RequestBody Map<String, Object> body) {
        String memberId = String.valueOf(body.getOrDefault("memberId", "STU-ROHITH"));
        String memberName = String.valueOf(body.getOrDefault("memberName", "Rohith"));
        String poolId = body.get("poolId") != null ? String.valueOf(body.get("poolId")) : null;
        String text = String.valueOf(body.getOrDefault("text", ""));
        String restaurantId = body.get("restaurantId") != null ? String.valueOf(body.get("restaurantId")) : null;
        return huddleService.processChatCommand(memberId, memberName, poolId, text, restaurantId);
    }

    @GetMapping("/pools/{poolId}/restaurants/{restaurantId}/menu")
    public List<MenuItemEntity> menu(@PathVariable String poolId, @PathVariable String restaurantId) {
        return huddleService.menu(poolId, restaurantId);
    }

    @PostMapping("/pools/{poolId}/add-item")
    public Map<String, Object> addItem(@PathVariable String poolId, @RequestBody Map<String, Object> body) {
        String memberId = String.valueOf(body.getOrDefault("memberId", "STU-ROHITH"));
        String memberName = String.valueOf(body.getOrDefault("memberName", "Rohith"));
        String menuItemId = String.valueOf(body.get("menuItemId"));
        int qty = ((Number) body.getOrDefault("quantity", 1)).intValue();
        String notes = body.get("notes") != null ? String.valueOf(body.get("notes")) : "";
        MenuItemEntity item = catalog.item(menuItemId)
                .orElseThrow(() -> new IllegalArgumentException("Menu item not found: " + menuItemId));
        return huddleService.addMatchedItemToPool(poolId, memberId, memberName, item, qty, notes, true);
    }

    @DeleteMapping("/pools/{poolId}/lines/{lineId}")
    public Map<String, Object> removeLine(@PathVariable String poolId, @PathVariable String lineId) {
        return huddleService.removeLine(poolId, lineId);
    }

    @PostMapping("/pools/{poolId}/simulate-joins")
    public Map<String, Object> simulateJoins(@PathVariable String poolId,
                                             @RequestBody(required = false) Map<String, Object> body) {
        int count = body != null && body.get("count") != null ? ((Number) body.get("count")).intValue() : 4;
        return huddleService.simulateExternalJoins(poolId, count);
    }

    @PostMapping("/pools/{poolId}/cutoff")
    public Map<String, Object> triggerCutoff(@PathVariable String poolId) {
        return huddleService.triggerCutoffAndOptimize(poolId);
    }

    @PostMapping("/pools/{poolId}/quote")
    public Map<String, Object> quote(@PathVariable String poolId,
                                     @RequestBody(required = false) Map<String, Object> body) {
        boolean replace = body != null && Boolean.TRUE.equals(body.get("replaceExistingCart"));
        return huddleService.quote(poolId, replace);
    }

    @PostMapping("/pools/{poolId}/confirm-dry-run")
    public Map<String, Object> confirmDryRun(@PathVariable String poolId) {
        return huddleService.hostConfirmDryRunAndGenerateSplitPay(poolId);
    }

    @PostMapping("/payments/{paymentId}/status")
    public Map<String, Object> updatePaymentStatus(@PathVariable String paymentId,
                                                   @RequestBody Map<String, String> body) {
        return huddleService.updatePaymentStatus(paymentId, body.get("status"));
    }

    @PostMapping("/pools/{poolId}/dispatch")
    public Map<String, Object> dispatch(@PathVariable String poolId) {
        return huddleService.dispatch(poolId);
    }

    @PostMapping("/pools/{poolId}/arrive")
    public Map<String, Object> arrive(@PathVariable String poolId,
                                      @RequestBody(required = false) Map<String, Object> body) {
        int delay = body != null && body.get("delayMinutes") != null
                ? ((Number) body.get("delayMinutes")).intValue() : 0;
        return huddleService.arrive(poolId, delay);
    }

    @PostMapping("/pools/{poolId}/runner")
    public Map<String, Object> runnerAction(@PathVariable String poolId, @RequestBody Map<String, String> body) {
        return huddleService.assignOrCollectRunner(poolId, body.get("memberId"), body.get("runnerName"),
                body.getOrDefault("action", "ASSIGNED"));
    }

    @PostMapping("/pools/{poolId}/delegate")
    public Map<String, Object> delegatePickup(@PathVariable String poolId, @RequestBody Map<String, String> body) {
        return huddleService.delegatePickup(poolId, body.get("memberId"), body.get("trustedMemberId"));
    }

    @PostMapping("/pools/{poolId}/simulate-wait")
    public Map<String, Object> simulateWait(@PathVariable String poolId,
                                            @RequestBody(required = false) Map<String, Object> body) {
        int minutes = body != null && body.get("minutes") instanceof Number n ? n.intValue() : 2;
        return huddleService.advanceSimulatedGateClock(poolId, minutes);
    }

    @PostMapping("/pools/{poolId}/verify-pickup")
    public Map<String, Object> verifyPickup(@PathVariable String poolId, @RequestBody Map<String, Object> body) {
        String memberId = body.get("memberId") != null ? String.valueOf(body.get("memberId")) : null;
        String code = body.get("code") != null ? String.valueOf(body.get("code")) : "";
        String collectorMemberId = body.get("collectorMemberId") != null ? String.valueOf(body.get("collectorMemberId")) : null;
        return huddleService.verifyPickup(poolId, memberId, code, collectorMemberId);
    }

    @PostMapping("/pools/{poolId}/clock")
    public Map<String, Object> advanceClock(@PathVariable String poolId,
                                            @RequestBody(required = false) Map<String, Object> body) {
        if (body != null && Boolean.TRUE.equals(body.get("nextEvent"))) {
            return huddleService.advanceToNextEvent(poolId);
        }
        int minutes = body != null && body.get("minutes") instanceof Number n ? n.intValue() : 5;
        return huddleService.advanceClock(poolId, minutes);
    }

    @PostMapping("/pools/{poolId}/fallback-choice")
    public Map<String, Object> fallbackChoice(@PathVariable String poolId, @RequestBody Map<String, String> body) {
        return huddleService.chooseFallback(poolId, body.get("memberId"), body.getOrDefault("choice", "CANCEL"));
    }

    @PostMapping("/pools/{poolId}/unavailable")
    public Map<String, Object> markUnavailable(@PathVariable String poolId, @RequestBody Map<String, String> body) {
        return huddleService.markUnavailable(poolId, body.get("restaurantId"), body.get("menuItemId"));
    }

    @PostMapping("/pools/{poolId}/lines/{lineId}/resolve")
    public Map<String, Object> resolveUnavailable(@PathVariable String poolId, @PathVariable String lineId,
                                                  @RequestBody Map<String, String> body) {
        return huddleService.resolveUnavailable(poolId, lineId, body.getOrDefault("action", "REFUND"), body.get("menuItemId"));
    }

    @PostMapping("/pools/{poolId}/pay-all")
    public Map<String, Object> payAll(@PathVariable String poolId) {
        return huddleService.payAllForDemo(poolId);
    }

    @PostMapping("/demo/trigger-hundred")
    public Map<String, Object> triggerHundredDemo() {
        return huddleService.triggerDemoHundredScenario();
    }

    @PostMapping("/demo/trigger-missed")
    public Map<String, Object> triggerMissedDemo() {
        return huddleService.triggerDemoMissedWindowScenario();
    }

    @PostMapping("/demo/trigger-fallback")
    public Map<String, Object> triggerFallbackDemo() {
        return huddleService.triggerDemoFallbackScenario();
    }
}
