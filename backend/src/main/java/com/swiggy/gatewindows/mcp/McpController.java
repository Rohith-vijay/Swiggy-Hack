package com.swiggy.gatewindows.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/mcp")
public class McpController {

    private final SwiggyOAuthService oauthService;
    private final SwiggyMcpClient mcpClient;
    private final SwiggyFoodService foodService;

    public McpController(SwiggyOAuthService oauthService, SwiggyMcpClient mcpClient, SwiggyFoodService foodService) {
        this.oauthService = oauthService;
        this.mcpClient = mcpClient;
        this.foodService = foodService;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> status = oauthService.getStatus();
        status.put("liveOrdersEnabled", mcpClient.isLiveOrderingAllowed());
        return status;
    }

    @GetMapping("/capabilities")
    public Map<String, Object> capabilities() {
        return foodService.getCapabilityMatrix();
    }

    @PostMapping("/oauth/start")
    public Map<String, Object> startOAuth(@RequestBody(required = false) Map<String, String> body) {
        String redirectUri = body != null ? body.get("redirectUri") : null;
        return oauthService.startOAuthFlow(redirectUri);
    }

    @GetMapping("/oauth/callback")
    public ResponseEntity<String> oauthCallback(@RequestParam String code, @RequestParam String state) {
        oauthService.exchangeCode(code, state);
        return ResponseEntity.ok("""
                <html><body style="font-family:sans-serif;padding:40px;background:#0f172a;color:#f8fafc;">
                <h2>Swiggy MCP Connected Successfully</h2>
                <p>OAuth 2.1 PKCE token exchange succeeded. You may close this window and return to Gate Windows.</p>
                </body></html>
                """);
    }

    @PostMapping("/oauth/token")
    public Map<String, Object> setToken(@RequestBody Map<String, String> body) {
        oauthService.setManualToken(body.get("token"));
        return oauthService.getStatus();
    }

    @PostMapping("/oauth/disconnect")
    public Map<String, Object> disconnect() {
        oauthService.disconnect();
        return oauthService.getStatus();
    }

    @GetMapping("/tools/list")
    public JsonNode listTools() {
        mcpClient.initializeSession();
        return mcpClient.listTools();
    }

    private static final java.util.Set<String> CONSOLE_TOOLS = java.util.Set.of(
            "get_addresses", "search_restaurants", "search_menu", "get_restaurant_menu",
            "fetch_food_coupons", "get_food_cart", "get_food_orders", "get_food_order_details",
            "get_food_delivery_status", "track_food_order", "get_payment_options");

    @PostMapping("/tools/call")
    public JsonNode callTool(@RequestBody Map<String, Object> body) {
        String name = String.valueOf(body.get("name"));
        if (!CONSOLE_TOOLS.contains(name)) {
            throw new SwiggyMcpClient.SwiggyMcpException("TOOL_NOT_ALLOWED",
                    "The console only runs read-only Food tools. Not allowed: " + name, 403);
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> args = (Map<String, Object>) body.getOrDefault("arguments", Map.of());
        return mcpClient.callTool(name, args);
    }

    @GetMapping("/addresses")
    public Map<String, Object> addresses(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize
    ) {
        return foodService.getAddresses(page, pageSize);
    }

    @GetMapping("/restaurants/search")
    public Map<String, Object> searchRestaurants(
            @RequestParam(required = false) String query,
            @RequestParam(required = false) String addressId,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng
    ) {
        return foodService.searchRestaurants(query, addressId, lat, lng);
    }

    @GetMapping("/restaurants/{restaurantId}/menu")
    public Map<String, Object> restaurantMenu(
            @PathVariable String restaurantId,
            @RequestParam(required = false) String addressId,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng,
            @RequestParam(defaultValue = "1") int page
    ) {
        return foodService.getRestaurantMenu(restaurantId, addressId, lat, lng, page);
    }

    @GetMapping("/menu/search")
    public Map<String, Object> searchMenu(
            @RequestParam String query,
            @RequestParam(required = false) String restaurantId,
            @RequestParam(required = false) String addressId
    ) {
        return foodService.searchMenu(query, restaurantId, addressId);
    }

    @PostMapping("/cart")
    @SuppressWarnings("unchecked")
    public Map<String, Object> updateCart(@RequestBody Map<String, Object> body) {
        return foodService.updateLiveCart(
                (String) body.get("restaurantId"),
                (String) body.get("restaurantName"),
                (String) body.get("addressId"),
                (List<Map<String, Object>>) body.get("cartItems")
        );
    }

    @GetMapping("/coupons")
    public Map<String, Object> coupons(
            @RequestParam(required = false) String restaurantId,
            @RequestParam(required = false) String addressId
    ) {
        return foodService.fetchCoupons(restaurantId, addressId);
    }

    @ExceptionHandler(SwiggyMcpClient.SwiggyMcpException.class)
    public ResponseEntity<Map<String, Object>> handleMcpError(SwiggyMcpClient.SwiggyMcpException ex) {
        return ResponseEntity.status(ex.getHttpStatus())
                .body(Map.of("error", ex.getCode(), "message", ex.getMessage()));
    }
}
