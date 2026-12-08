package com.swiggy.gatewindows.mcp;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.swiggy.gatewindows.orders.MenuItemEntity;
import com.swiggy.gatewindows.orders.MenuItemRepository;
import com.swiggy.gatewindows.orders.Restaurant;
import com.swiggy.gatewindows.orders.RestaurantRepository;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Clean service layer separating Swiggy Food MCP integration from business logic and frontend.
 * Transparently marks LIVE Swiggy MCP responses vs SIMULATED_DEMO fallback data.
 */
@Service
public class SwiggyFoodService {

    private final SwiggyMcpClient mcpClient;
    private final SwiggyOAuthService oauthService;
    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;
    private final ObjectMapper objectMapper;

    public SwiggyFoodService(
            SwiggyMcpClient mcpClient,
            SwiggyOAuthService oauthService,
            RestaurantRepository restaurantRepository,
            MenuItemRepository menuItemRepository,
            ObjectMapper objectMapper
    ) {
        this.mcpClient = mcpClient;
        this.oauthService = oauthService;
        this.restaurantRepository = restaurantRepository;
        this.menuItemRepository = menuItemRepository;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> getAddresses(int page, int pageSize) {
        if (!oauthService.isAuthenticated()) {
            return Map.of(
                    "dataSource", "SIMULATED_DEMO",
                    "fallbackReason", "Swiggy OAuth 2.1 token not connected; returning Gate-Permitted Campus Hub presets.",
                    "addresses", List.of(
                            Map.of("id", "ADDR-SIM-KLU-MAIN", "addressLine", "Campus Main Perimeter Gate (Gate-Permitted Pilot Hub, Vaddeswaram Corridor 522302)", "addressCategory", "WORK", "addressTag", "Main Perimeter Gate"),
                            Map.of("id", "ADDR-SIM-KLU-NORTH", "addressLine", "Hostel North Perimeter Gate (Gate-Permitted Pilot Hub, Vaddeswaram Corridor 522302)", "addressCategory", "HOME", "addressTag", "Hostel North Gate")
                    ),
                    "pagination", Map.of("page", 1, "pageSize", 10, "total", 2, "totalPages", 1, "hasMore", false),
                    "resolution", Map.of("defaultAddressId", "ADDR-SIM-KLU-MAIN", "resolutionSource", "ranked_saved_address", "needsUserClarification", false)
            );
        }
        JsonNode data = mcpClient.callTool("get_addresses", Map.of("page", page, "pageSize", pageSize));
        Map<String, Object> res = objectMapper.convertValue(data, new TypeReference<>() {});
        res.put("dataSource", "SWIGGY_MCP_LIVE");
        return res;
    }

    public Map<String, Object> searchRestaurants(String query, String addressId, Double lat, Double lng) {
        if (oauthService.isAuthenticated()) {
            try {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("query", (query != null && !query.isBlank()) ? query : "biryani");
                if (addressId != null && !addressId.isBlank()) {
                    args.put("addressId", addressId);
                } else {
                    args.put("latitude", lat != null ? lat : 16.4419);
                    args.put("longitude", lng != null ? lng : 80.6226);
                }
                JsonNode data = mcpClient.callTool("search_restaurants", args);
                Map<String, Object> res = objectMapper.convertValue(data, new TypeReference<>() {});
                res.put("dataSource", "SWIGGY_MCP_LIVE");
                return res;
            } catch (Exception ex) {
                return fallbackRestaurants(query, "Live Swiggy MCP call failed (" + ex.getMessage() + "); showing Gate-Permitted Campus Hub simulated catalog.");
            }
        }
        return fallbackRestaurants(query, "Swiggy OAuth 2.1 PKCE not connected; showing Gate-Permitted Campus Hub simulated restaurant catalog.");
    }

    private Map<String, Object> fallbackRestaurants(String query, String reason) {
        List<Restaurant> all = restaurantRepository.findAll();
        String q = query == null ? "" : query.trim().toLowerCase();
        List<Restaurant> filtered = all.stream()
                .filter(r -> q.isEmpty()
                        || r.getName().toLowerCase().contains(q)
                        || r.getCuisineSummary().toLowerCase().contains(q)
                        || r.getAreaName().toLowerCase().contains(q))
                .toList();
        if (filtered.isEmpty()) {
            filtered = all;
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("dataSource", "SIMULATED_DEMO");
        res.put("fallbackReason", reason);
        res.put("query", query);
        res.put("restaurants", filtered);
        return res;
    }

    public Map<String, Object> getRestaurantMenu(String restaurantId, String addressId, Double lat, Double lng, int page) {
        if (oauthService.isAuthenticated() && !restaurantId.startsWith("REST-")) {
            try {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("restaurantId", restaurantId);
                args.put("page", page);
                args.put("pageSize", 8);
                if (addressId != null && !addressId.isBlank()) {
                    args.put("addressId", addressId);
                } else {
                    args.put("latitude", lat != null ? lat : 16.4419);
                    args.put("longitude", lng != null ? lng : 80.6226);
                }
                JsonNode data = mcpClient.callTool("get_restaurant_menu", args);
                Map<String, Object> res = objectMapper.convertValue(data, new TypeReference<>() {});
                res.put("dataSource", "SWIGGY_MCP_LIVE");
                return res;
            } catch (Exception ex) {
                return fallbackMenu(restaurantId, "Live MCP menu call failed (" + ex.getMessage() + "); showing simulated menu.");
            }
        }
        return fallbackMenu(restaurantId, oauthService.isAuthenticated()
                ? "Simulated Gate-Permitted Campus Hub demo restaurant selected."
                : "Swiggy OAuth 2.1 PKCE not connected; showing simulated restaurant menu.");
    }

    private Map<String, Object> fallbackMenu(String restaurantId, String reason) {
        Restaurant restaurant = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> new IllegalArgumentException("Restaurant not found: " + restaurantId));
        List<MenuItemEntity> items = menuItemRepository.findByRestaurantId(restaurantId);

        Map<String, List<MenuItemEntity>> byCat = new LinkedHashMap<>();
        for (MenuItemEntity item : items) {
            byCat.computeIfAbsent(item.getCategory(), k -> new ArrayList<>()).add(item);
        }
        List<Map<String, Object>> categories = new ArrayList<>();
        for (var entry : byCat.entrySet()) {
            categories.add(Map.of(
                    "title", entry.getKey(),
                    "totalItems", entry.getValue().size(),
                    "hasMoreItems", false,
                    "items", entry.getValue()
            ));
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("dataSource", "SIMULATED_DEMO");
        res.put("fallbackReason", reason);
        res.put("restaurant", restaurant);
        res.put("categories", categories);
        res.put("items", items);
        return res;
    }

    public Map<String, Object> searchMenu(String query, String restaurantId, String addressId) {
        if (oauthService.isAuthenticated()) {
            try {
                Map<String, Object> args = new LinkedHashMap<>();
                args.put("query", query);
                if (addressId != null && !addressId.isBlank()) {
                    args.put("addressId", addressId);
                } else {
                    args.put("latitude", 16.4419);
                    args.put("longitude", 80.6226);
                }
                if (restaurantId != null && !restaurantId.isBlank()) {
                    args.put("restaurantIdOfAddedItem", restaurantId);
                }
                JsonNode data = mcpClient.callTool("search_menu", args);
                Map<String, Object> res = objectMapper.convertValue(data, new TypeReference<>() {});
                res.put("dataSource", "SWIGGY_MCP_LIVE");
                return res;
            } catch (Exception ignored) {
            }
        }
        String q = query == null ? "" : query.toLowerCase();
        List<MenuItemEntity> matched = menuItemRepository.findAll().stream()
                .filter(m -> (restaurantId == null || restaurantId.isBlank() || m.getRestaurantId().equals(restaurantId))
                        && (q.isEmpty() || m.getName().toLowerCase().contains(q) || m.getCategory().toLowerCase().contains(q)))
                .toList();
        return Map.of(
                "dataSource", "SIMULATED_DEMO",
                "query", query == null ? "" : query,
                "items", matched,
                "totalItems", matched.size(),
                "hasMore", false
        );
    }

    public Map<String, Object> updateLiveCart(String restaurantId, String restaurantName, String addressId, List<Map<String, Object>> cartItems) {
        if (!oauthService.isAuthenticated()) {
            throw new SwiggyMcpClient.SwiggyMcpException("SWIGGY_MCP_UNAUTHENTICATED",
                    "Live Swiggy MCP cart requires OAuth 2.1 PKCE authentication.", 401);
        }
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("restaurantId", restaurantId);
        args.put("cartItems", cartItems);
        if (restaurantName != null) args.put("restaurantName", restaurantName);
        if (addressId != null && !addressId.isBlank()) {
            args.put("addressId", addressId);
        } else {
            args.put("latitude", 16.4419);
            args.put("longitude", 80.6226);
        }
        mcpClient.callTool("update_food_cart", args);
        JsonNode cart = mcpClient.callTool("get_food_cart", Map.of(
                "addressId", addressId != null ? addressId : "",
                "restaurantName", restaurantName != null ? restaurantName : ""
        ));
        Map<String, Object> res = objectMapper.convertValue(cart, new TypeReference<>() {});
        res.put("dataSource", "SWIGGY_MCP_LIVE");
        return res;
    }

    public Map<String, Object> fetchCoupons(String restaurantId, String addressId) {
        if (oauthService.isAuthenticated() && restaurantId != null && !restaurantId.startsWith("REST-")) {
            try {
                JsonNode data = mcpClient.callTool("fetch_food_coupons", Map.of(
                        "restaurantId", restaurantId,
                        "addressId", addressId != null ? addressId : ""
                ));
                Map<String, Object> res = objectMapper.convertValue(data, new TypeReference<>() {});
                res.put("dataSource", "SWIGGY_MCP_LIVE");
                return res;
            } catch (Exception ignored) {
            }
        }
        return Map.of(
                "dataSource", "SIMULATED_DEMO",
                "note", "Gate Windows coordination discount (₹4 illustrative) is separate from restaurant promo coupons.",
                "coupons", List.of(
                        Map.of("id", "KLCAMPUS20", "title", "Campus Bite ₹20 Off", "description", "Simulated demo coupon on orders above ₹199", "discountInr", 20.0, "applicable", true),
                        Map.of("id", "GATEWIN4", "title", "Gate Windows Coordination Credit", "description", "Illustrative ₹4 fee savings when matched into a feasible batch", "discountInr", 4.0, "applicable", true)
                )
        );
    }

    /**
     * Places a REAL Swiggy Food order ONLY when userConfirmed == true AND live MCP is authenticated.
     * Never invents fake Swiggy order IDs or claims placement if MCP fails.
     */
    public Map<String, Object> placeLiveSwiggyOrder(String addressId, String paymentMethod, String noteToRestaurant, boolean userConfirmed) {
        if (!userConfirmed) {
            throw new IllegalStateException("Explicit user confirmation (userConfirmed=true) is mandatory before placing a live Swiggy order.");
        }
        if (!oauthService.isAuthenticated()) {
            throw new SwiggyMcpClient.SwiggyMcpException("SWIGGY_MCP_UNAUTHENTICATED",
                    "Cannot call place_food_order without live Swiggy OAuth 2.1 session.", 401);
        }
        if (!mcpClient.isLiveOrderingAllowed()) {
            throw new SwiggyMcpClient.SwiggyMcpException("LIVE_ORDERS_DISABLED",
                    "Dry run: real order placement is switched off in this prototype.", 403);
        }
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("addressId", addressId);
        if (paymentMethod != null && !paymentMethod.isBlank()) {
            args.put("paymentMethod", paymentMethod);
        }
        if (noteToRestaurant != null && !noteToRestaurant.isBlank()) {
            args.put("noteToRestaurant", noteToRestaurant);
        }
        JsonNode data = mcpClient.callTool("place_food_order", args);
        Map<String, Object> res = objectMapper.convertValue(data, new TypeReference<>() {});
        res.put("dataSource", "SWIGGY_MCP_LIVE");
        return res;
    }

    public Map<String, Object> trackLiveOrder(String swiggyOrderId) {
        if (!oauthService.isAuthenticated()) {
            throw new SwiggyMcpClient.SwiggyMcpException("SWIGGY_MCP_UNAUTHENTICATED",
                    "Live tracking requires Swiggy OAuth 2.1 authentication.", 401);
        }
        JsonNode data;
        try {
            data = mcpClient.callTool("get_food_delivery_status", Map.of("orderId", swiggyOrderId));
        } catch (Exception primaryEx) {
            data = mcpClient.callTool("track_food_order", Map.of("orderId", swiggyOrderId));
        }
        Map<String, Object> res = objectMapper.convertValue(data, new TypeReference<>() {});
        res.put("dataSource", "SWIGGY_MCP_LIVE");
        return res;
    }

    public Map<String, Object> getLiveFoodOrders(int count) {
        if (!oauthService.isAuthenticated()) {
            return Map.of("dataSource", "SAMPLE_FIXTURE", "orders", List.of());
        }
        JsonNode data = mcpClient.callTool("get_food_orders", Map.of("count", count));
        Map<String, Object> res = objectMapper.convertValue(data, new TypeReference<>() {});
        res.put("dataSource", "SWIGGY_MCP_LIVE");
        return res;
    }

    public Map<String, Object> getCapabilityMatrix() {
        List<Map<String, Object>> realMcp = List.of(
                cap("get_addresses / create_address", "Discover", "SUPPORTED_LIVE", "Retrieve saved addresses or geocode serviceable gate addresses via Swiggy Food MCP."),
                cap("search_restaurants", "Discover", "SUPPORTED_LIVE", "Live restaurant search near address/lat-lng with availabilityStatus & deliveryTimeMinutes."),
                cap("get_restaurant_menu / search_menu", "Discover", "SUPPORTED_LIVE", "Live category menu browsing, dish search, variants, and add-ons."),
                cap("update_food_cart / get_food_cart / flush_food_cart", "Cart", "SUPPORTED_LIVE", "Single-restaurant Swiggy cart creation and real delivery_charge / to_pay breakdown (₹1,000 cap)."),
                cap("fetch_food_coupons / apply_food_coupon", "Cart", "SUPPORTED_LIVE", "Coupon discovery and application."),
                cap("get_payment_options / place_food_order", "Order", "SUPPORTED_LIVE", "Available in Swiggy MCP but switched off here (allow-live-orders=false). Dry run only."),
                cap("get_food_delivery_status / get_food_orders", "Track", "SUPPORTED_LIVE", "Live order status, deliveryBy/serverNow timestamps, pollIntervalSec, and order history.")
        );

        List<Map<String, Object>> simulated = List.of(
                cap("Mess-Menu Auto-Window & Join Forecast (MessGap)", "Demand", "SIMULATED_PROTOTYPE", "Hostel mess ratings (<=2.5) auto-open dinner windows & drive synthetic expected-joins forecast."),
                cap("Joinable Hostel Pools & Falling Fee Ladder", "Huddle Pool", "SIMULATED_PROTOTYPE", "Cross-user pooling and shared per-member delivery fee formula require platform-side pool support."),
                cap("Second Restaurant Same-Window Merge (DoubleDash)", "Huddle Pool", "SIMULATED_PROTOTYPE", "Swiggy MCP carts are single-restaurant; combining 2 nearby restaurants into one delivery is simulated."),
                cap("Cutoff Pool Assignment & Fair Rider Pay", "Optimizer", "SIMULATED_PROTOTYPE", "Python OR-Tools /assign-pools engine back-schedules cook times and models pickup+drop+item rider pay."),
                cap("UPI Split Pay, Floor Runner & On-Time Credit", "Settlement", "SIMULATED_PROTOTYPE", "Host-confirmed UPI deep links, runner gate checklists, and MISSED->CREDITED SLA refunds.")
        );

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("endpoint", "POST https://mcp.swiggy.com/food");
        out.put("protocol", "Model Context Protocol (JSON-RPC 2.0 over Streamable HTTP, stateless JSON mode)");
        out.put("auth", "OAuth 2.1 with PKCE (S256) + RFC 7591 Dynamic Client Registration");
        out.put("oauthStatus", oauthService.getStatus());
        out.put("supportedBySwiggyMcp", realMcp);
        out.put("simulatedByGateWindows", simulated);
        return out;
    }

    private Map<String, Object> cap(String name, String domain, String status, String notes) {
        return Map.of("capability", name, "domain", domain, "status", status, "notes", notes);
    }
}
