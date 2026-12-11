package com.swiggy.gatewindows.huddle;

import com.fasterxml.jackson.databind.JsonNode;
import com.swiggy.gatewindows.campus.CampusGate;
import com.swiggy.gatewindows.mcp.SwiggyMcpClient;
import com.swiggy.gatewindows.mcp.SwiggyOAuthService;
import com.swiggy.gatewindows.orders.MenuItemEntity;
import com.swiggy.gatewindows.orders.MenuItemRepository;
import com.swiggy.gatewindows.orders.Restaurant;
import com.swiggy.gatewindows.orders.RestaurantRepository;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Restaurants and menus for Huddle windows, from either Swiggy Food MCP or the local sample catalog.
 * A window uses exactly one source, so the badge shown for it is always true.
 */
@Service
public class HuddleCatalogService {

    public static final String LIVE = "SWIGGY_MCP_LIVE";
    public static final String SAMPLE = "SAMPLE_DATA";
    public static final int CART_CAP_INR = 1000;
    private static final int SHORTLIST_SIZE = 6;
    private static final List<String> LIVE_QUERIES = List.of("biryani", "pizza", "noodles", "meals");

    public record HuddleRestaurant(
            String id, String name, String cuisineSummary, int deliveryTimeMinutes, Double distanceKm,
            Double rating, double latitude, double longitude, int prepMinutes, String source) {}

    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;
    private final SwiggyMcpClient mcpClient;
    private final SwiggyOAuthService oauthService;

    private volatile String addressId;
    private volatile String addressLabel;
    private volatile String lastLiveError;
    private final Map<String, List<HuddleRestaurant>> liveShortlists = new ConcurrentHashMap<>();
    private final Map<String, HuddleRestaurant> liveRestaurants = new ConcurrentHashMap<>();
    private final Map<String, List<MenuItemEntity>> liveMenus = new ConcurrentHashMap<>();
    private final Map<String, MenuItemEntity> liveItems = new ConcurrentHashMap<>();
    /** Items with a size/variant choice: the prototype cannot pick one, so they are not priced. */
    private final Set<String> itemsNeedingCustomisation = ConcurrentHashMap.newKeySet();

    public HuddleCatalogService(RestaurantRepository restaurantRepository, MenuItemRepository menuItemRepository,
                                SwiggyMcpClient mcpClient, SwiggyOAuthService oauthService) {
        this.restaurantRepository = restaurantRepository;
        this.menuItemRepository = menuItemRepository;
        this.mcpClient = mcpClient;
        this.oauthService = oauthService;
    }

    /** Which saved Swiggy address live searches deliver to. */
    public void selectAddress(String id, String label) {
        this.addressId = (id == null || id.isBlank()) ? null : id.trim();
        this.addressLabel = this.addressId == null ? null : label;
        this.lastLiveError = null;
        liveShortlists.clear();
    }

    public boolean liveReady() {
        return oauthService.isAuthenticated() && addressId != null;
    }

    public Map<String, Object> status() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("connected", oauthService.isAuthenticated());
        out.put("addressId", addressId);
        out.put("addressLabel", addressLabel);
        out.put("liveReady", liveReady());
        out.put("lastError", lastLiveError);
        return out;
    }

    // ---- shortlist -------------------------------------------------------------------------

    /** Live shortlist for a window, or an empty list when live data cannot be used. */
    public List<HuddleRestaurant> liveShortlist(String poolId, CampusGate gate, int minutesAvailable) {
        List<HuddleRestaurant> cached = liveShortlists.get(poolId);
        if (cached != null) return cached;
        if (!liveReady()) return List.of();
        Map<String, HuddleRestaurant> found = new LinkedHashMap<>();
        try {
            for (String query : LIVE_QUERIES) {
                JsonNode data = mcpClient.callTool("search_restaurants", Map.of("query", query, "addressId", addressId));
                for (JsonNode r : find(data, "restaurants")) {
                    String id = r.path("id").asText("");
                    int eta = r.path("deliveryTimeMinutes").asInt(0);
                    String availability = r.path("availabilityStatus").asText("OPEN");
                    if (id.isBlank() || eta <= 0 || eta > minutesAvailable || !"OPEN".equalsIgnoreCase(availability)) continue;
                    found.putIfAbsent(id, toLiveRestaurant(r, id, eta, gate));
                    if (found.size() >= SHORTLIST_SIZE * 2) break;
                }
                if (found.size() >= SHORTLIST_SIZE * 2) break;
            }
            lastLiveError = found.isEmpty() ? "Swiggy returned no open restaurant that can reach this window." : null;
        } catch (RuntimeException ex) {
            lastLiveError = "Live Swiggy search failed: " + ex.getMessage();
            return List.of();
        }
        // Sponsored "(Ad)" listings go last, so the window's main restaurant is an organic result.
        List<HuddleRestaurant> out = found.values().stream()
                .sorted(java.util.Comparator.comparing(HuddleCatalogService::isSponsored))
                .limit(SHORTLIST_SIZE)
                .toList();
        if (!out.isEmpty()) {
            liveShortlists.put(poolId, out);
            out.forEach(r -> liveRestaurants.put(r.id(), r));
        }
        return out;
    }

    static boolean isSponsored(HuddleRestaurant r) {
        return r.name() != null && r.name().trim().toLowerCase(java.util.Locale.ROOT).endsWith("(ad)");
    }

    private HuddleRestaurant toLiveRestaurant(JsonNode r, String id, int eta, CampusGate gate) {
        Double distance = r.hasNonNull("distanceKm") ? r.get("distanceKm").asDouble() : null;
        // Search results carry a distance but no coordinates, so the map position is an approximation.
        double km = distance != null ? distance / 1.28 : 2.0;
        double bearing = Math.floorMod(id.hashCode(), 360) * Math.PI / 180.0;
        double lat = gate.getLatitude() + (km / 111.0) * Math.cos(bearing);
        double lng = gate.getLongitude() + (km / (111.0 * Math.cos(Math.toRadians(gate.getLatitude())))) * Math.sin(bearing);
        List<String> cuisines = new ArrayList<>();
        r.path("cuisines").forEach(c -> cuisines.add(c.asText()));
        int travel = Math.max(3, (int) Math.round(km * 1.28 / 24.0 * 60.0));
        return new HuddleRestaurant(id, r.path("name").asText("Restaurant " + id), String.join(", ", cuisines), eta,
                distance, r.hasNonNull("avgRating") ? r.get("avgRating").asDouble() : null,
                lat, lng, Math.max(5, eta - travel), LIVE);
    }

    /** Sample restaurants whose estimated delivery time can make the window. */
    public List<HuddleRestaurant> sampleShortlist(CampusGate gate, int minutesAvailable) {
        return restaurantRepository.findAll().stream()
                .sorted(Comparator.comparing(Restaurant::getId))
                .map(r -> toSampleRestaurant(r, gate))
                .filter(r -> r.deliveryTimeMinutes() <= minutesAvailable && r.distanceKm() <= 6.5)
                .limit(SHORTLIST_SIZE)
                .toList();
    }

    private HuddleRestaurant toSampleRestaurant(Restaurant r, CampusGate gate) {
        double distKm = haversineKm(r.getLatitude(), r.getLongitude(), gate.getLatitude(), gate.getLongitude()) * 1.28;
        int travel = Math.max(3, (int) Math.round(distKm / 24.0 * 60.0));
        return new HuddleRestaurant(r.getId(), r.getName().replaceFirst("^Restaurant [A-Z] \u2014 ", ""), r.getCuisineSummary(),
                r.getAvgPrepMinutes() + travel + 3, Math.round(distKm * 100.0) / 100.0, r.getRating(),
                r.getLatitude(), r.getLongitude(), r.getAvgPrepMinutes(), SAMPLE);
    }

    // ---- menus -----------------------------------------------------------------------------

    public List<MenuItemEntity> menu(String restaurantId, String source) {
        if (!LIVE.equals(source)) {
            return menuItemRepository.findByRestaurantId(restaurantId);
        }
        List<MenuItemEntity> cached = liveMenus.get(restaurantId);
        if (cached != null) return cached;
        if (!liveReady()) {
            throw new IllegalStateException("This window uses live Swiggy data. Reconnect Swiggy to load its menu.");
        }
        JsonNode data = mcpClient.callTool("get_restaurant_menu",
                Map.of("restaurantId", restaurantId, "addressId", addressId, "page", 1, "pageSize", 8));
        List<MenuItemEntity> items = new ArrayList<>();
        for (JsonNode category : find(data, "categories")) {
            collectItems(restaurantId, category, items);
        }
        if (!items.isEmpty()) {
            liveMenus.put(restaurantId, items);
            items.forEach(i -> liveItems.put(i.getId(), i));
        }
        return items;
    }

    private void collectItems(String restaurantId, JsonNode category, List<MenuItemEntity> out) {
        for (JsonNode sub : category.path("subcategories")) {
            collectItems(restaurantId, sub, out);
        }
        for (JsonNode i : category.path("items")) {
            String id = i.path("id").asText("");
            double price = i.path("price").asDouble(0);
            boolean inStock = !i.has("inStock") || i.get("inStock").asInt(1) != 0;
            if (id.isBlank() || price <= 0 || !inStock || out.stream().anyMatch(x -> x.getId().equals(id))) continue;
            MenuItemEntity item = new MenuItemEntity(id, restaurantId, i.path("name").asText("Item"),
                    category.path("title").asText("Menu"), i.path("description").asText(""), price,
                    i.path("isVeg").asBoolean(false), i.path("isBestseller").asBoolean(false));
            item.setSwiggyMenuItemId(id);
            item.setDataSource(LIVE);
            // Add-ons are usually optional, so those items are tried plain; Swiggy says if one is required.
            if (i.path("hasVariants").asBoolean(false)) {
                itemsNeedingCustomisation.add(id);
            }
            out.add(item);
        }
    }

    public Optional<MenuItemEntity> item(String itemId) {
        MenuItemEntity live = liveItems.get(itemId);
        return live != null ? Optional.of(live) : menuItemRepository.findById(itemId);
    }

    // ---- real cart price -------------------------------------------------------------------

    /**
     * Prices one restaurant's items through the connected Swiggy account's cart, then empties the cart.
     * Never places an order.
     */
    public Map<String, Object> quote(String restaurantId, String restaurantName, Map<String, Integer> quantities,
                                     boolean replaceExistingCart) {
        if (!liveReady()) {
            throw new IllegalStateException("Connect Swiggy and choose a delivery address to get a real price.");
        }
        for (String itemId : quantities.keySet()) {
            if (itemsNeedingCustomisation.contains(itemId)) {
                throw new IllegalStateException("An item from " + restaurantName
                        + " needs a size choice, which this prototype does not collect yet.");
            }
        }
        Map<String, Object> cartArgs = Map.of("addressId", addressId, "restaurantName", restaurantName);
        if (!replaceExistingCart && !find(readCart(cartArgs), "items").isEmpty()) {
            throw new IllegalStateException("Your Swiggy cart already has items. Empty it in Swiggy first, then retry.");
        }
        List<Map<String, Object>> cartItems = new ArrayList<>();
        quantities.forEach((id, qty) -> cartItems.add(Map.of("menu_item_id", id, "quantity", qty)));
        try {
            try {
                mcpClient.callTool("update_food_cart", Map.of("restaurantId", restaurantId, "restaurantName", restaurantName,
                        "addressId", addressId, "cartItems", cartItems));
            } catch (SwiggyMcpClient.SwiggyMcpException ex) {
                if (ex.getHttpStatus() == 401) throw ex;
                throw new IllegalStateException("Swiggy would not add " + restaurantName + "'s items to the cart"
                        + " (an add-on may be required): " + ex.getMessage());
            }
            JsonNode pricing = find(mcpClient.callTool("get_food_cart", cartArgs), "pricing");
            if (!pricing.hasNonNull("to_pay")) {
                throw new IllegalStateException("Swiggy returned no price for this cart.");
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("restaurantId", restaurantId);
            out.put("restaurantName", restaurantName);
            out.put("itemTotalInr", pricing.path("item_total").asDouble());
            out.put("deliveryChargeInr", pricing.path("delivery_charge").asDouble());
            out.put("taxesAndChargesInr", pricing.path("taxes_and_charges").asDouble());
            // Not part of the published cart schema; used only if Swiggy sends it.
            out.put("platformFeeInr", pricing.hasNonNull("platform_fee") ? pricing.get("platform_fee").asDouble() : null);
            out.put("toPayInr", pricing.path("to_pay").asDouble());
            out.put("overCartCap", pricing.path("to_pay").asDouble() > CART_CAP_INR);
            return out;
        } finally {
            mcpClient.callTool("flush_food_cart", Map.of());
        }
    }

    private JsonNode readCart(Map<String, Object> args) {
        try {
            return mcpClient.callTool("get_food_cart", args);
        } catch (SwiggyMcpClient.SwiggyMcpException ex) {
            if (ex.getHttpStatus() == 401) throw ex;
            return com.fasterxml.jackson.databind.node.JsonNodeFactory.instance.objectNode();
        }
    }

    /** Swiggy nests payloads under data / data.data, so look the field up at any depth. */
    private static JsonNode find(JsonNode root, String field) {
        JsonNode hit = root.findValue(field);
        return hit != null ? hit : com.fasterxml.jackson.databind.node.MissingNode.getInstance();
    }

    private static double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 6371.0088 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
