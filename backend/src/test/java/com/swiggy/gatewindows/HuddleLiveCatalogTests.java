package com.swiggy.gatewindows;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.swiggy.gatewindows.huddle.*;
import com.swiggy.gatewindows.mcp.SwiggyMcpClient;
import com.swiggy.gatewindows.mcp.SwiggyOAuthService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** The live Swiggy path against responses shaped like the published MCP reference (no real account). */
@SpringBootTest
class HuddleLiveCatalogTests {

    @Autowired private HuddleService huddleService;
    @Autowired private HuddleCatalogService catalog;
    @MockitoBean private SwiggyMcpClient mcpClient;
    @MockitoBean private SwiggyOAuthService oauthService;

    private final ObjectMapper json = new ObjectMapper();

    @AfterEach
    void disconnect() {
        huddleService.resetForDemo(true);
        catalog.selectAddress(null, null);
    }

    @Test
    @SuppressWarnings("unchecked")
    void liveWindowUsesSwiggyDataAndRealCartPriceWithoutOrdering() throws Exception {
        when(oauthService.isAuthenticated()).thenReturn(true);
        reply("search_restaurants", """
                {"restaurants":[
                  {"id":"101","name":"Live Biryani House","cuisines":["Biryani"],"deliveryTimeMinutes":35,"distanceKm":2.1,"availabilityStatus":"OPEN"},
                  {"id":"102","name":"Too Slow","cuisines":[],"deliveryTimeMinutes":90,"distanceKm":6,"availabilityStatus":"OPEN"},
                  {"id":"103","name":"Shut","cuisines":[],"deliveryTimeMinutes":20,"distanceKm":1,"availabilityStatus":"CLOSED"}]}""");
        reply("get_restaurant_menu", """
                {"categories":[{"title":"Biryani","items":[
                  {"id":"9001","name":"Chicken Biryani","price":249,"inStock":1,"isVeg":false}]}]}""");
        reply("get_food_cart", "{}");
        reply("update_food_cart", "{}");
        reply("flush_food_cart", "{}");

        huddleService.resetForDemo(true);
        catalog.selectAddress("addr-1", "Hostel gate");
        Map<String, Object> state = huddleService.processChatCommand("STU-ROHITH", "Rohith", null, "/huddle biryani 9pm", null);
        Map<String, Object> row = ((List<Map<String, Object>>) state.get("pools")).get(0);
        HuddlePool pool = (HuddlePool) row.get("pool");
        assertEquals("SWIGGY_MCP_LIVE", pool.getDataSource());
        assertEquals(1, ((List<?>) row.get("curatedRestaurants")).size(), "slow and closed restaurants are excluded");

        huddleService.processChatCommand("STU-ROHITH", "Rohith", pool.getId(), "1 chicken biryani", null);

        reply("get_food_cart", """
                {"data":{"items":[],"pricing":{"item_total":249,"delivery_charge":38,"taxes_and_charges":30,"to_pay":317}}}""");
        // The first cart read must look empty; the second returns the priced cart.
        when(mcpClient.callTool(eq("get_food_cart"), any())).thenReturn(
                json.readTree("{}"),
                json.readTree("""
                        {"data":{"items":[{}],"pricing":{"item_total":249,"delivery_charge":38,"taxes_and_charges":30,"to_pay":317}}}"""));
        state = huddleService.quote(pool.getId(), false);
        row = ((List<Map<String, Object>>) state.get("pools")).get(0);
        List<Map<String, Object>> quotes = (List<Map<String, Object>>) row.get("quotes");
        assertEquals(317.0, ((Number) quotes.get(0).get("toPayInr")).doubleValue());
        // A lone member pays more pooled than alone with the real ₹38 delivery, and that is reported as such.
        var member = ((List<HuddlePricingService.MemberPrice>) row.get("members")).get(0);
        assertEquals(55.58, member.soloPriceInr(), 0.001);  // 38 + 17.58 platform fee (cart has no such field)
        assertEquals(-27.0, member.savesInr(), 0.001);

        verify(mcpClient).callTool(eq("flush_food_cart"), any());
        verify(mcpClient, never()).callTool(eq("place_food_order"), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void failedLiveSearchFallsBackAndIsLabelledSample() {
        when(oauthService.isAuthenticated()).thenReturn(true);
        when(mcpClient.callTool(anyString(), any()))
                .thenThrow(new SwiggyMcpClient.SwiggyMcpException("DOWN", "Swiggy unavailable", 503));
        huddleService.resetForDemo(true);
        catalog.selectAddress("addr-1", "Hostel gate");
        Map<String, Object> state = huddleService.processChatCommand("STU-ROHITH", "Rohith", null, "/huddle biryani", null);
        HuddlePool pool = (HuddlePool) ((List<Map<String, Object>>) state.get("pools")).get(0).get("pool");
        assertEquals("SAMPLE_DATA", pool.getDataSource());
        assertNotNull(((Map<String, Object>) state.get("catalog")).get("lastError"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void sponsoredListingIsNeverTheMainRestaurantAndOptionalAddOnsStillGetPriced() throws Exception {
        // Seen live on 11 Dec 2026: Swiggy's first search result was an "(Ad)" listing nobody ordered from,
        // and most real dishes have optional add-ons.
        when(oauthService.isAuthenticated()).thenReturn(true);
        reply("search_restaurants", """
                {"restaurants":[
                  {"id":"201","name":"Promoted Meals (Ad)","cuisines":["Biryani"],"deliveryTimeMinutes":30,"distanceKm":4,"availabilityStatus":"OPEN"},
                  {"id":"202","name":"Hotel Local","cuisines":["Biryani"],"deliveryTimeMinutes":25,"distanceKm":1.2,"availabilityStatus":"OPEN"}]}""");
        reply("get_restaurant_menu", """
                {"categories":[{"title":"Mains","items":[
                  {"id":"9101","name":"Chicken Fry","price":295,"inStock":1,"hasVariants":false,"hasAddons":true},
                  {"id":"9102","name":"Family Pack","price":999,"inStock":1,"hasVariants":true}]}]}""");
        reply("update_food_cart", "{}");
        reply("flush_food_cart", "{}");

        huddleService.resetForDemo(true);
        catalog.selectAddress("addr-1", "Hostel gate");
        Map<String, Object> state = huddleService.processChatCommand("STU-ROHITH", "Rohith", null, "/huddle biryani 9pm", null);
        HuddlePool pool = (HuddlePool) ((List<Map<String, Object>>) state.get("pools")).get(0).get("pool");
        assertEquals("202", pool.getPrimaryRestaurantId(), "an organic result leads, the ad goes last");
        List<HuddleCatalogService.HuddleRestaurant> shortlist = (List<HuddleCatalogService.HuddleRestaurant>)
                ((List<Map<String, Object>>) state.get("pools")).get(0).get("curatedRestaurants");
        assertEquals("Promoted Meals (Ad)", shortlist.get(shortlist.size() - 1).name());

        catalog.menu("202", HuddleCatalogService.LIVE);
        when(mcpClient.callTool(eq("get_food_cart"), any())).thenReturn(
                json.readTree("{}"),
                json.readTree("""
                        {"data":{"items":[{}],"pricing":{"item_total":295,"delivery_charge":25,"taxes_and_charges":34,"to_pay":354}}}"""));
        Map<String, Object> quote = catalog.quote("202", "Hotel Local", Map.of("9101", 1), false);
        assertEquals(354.0, ((Number) quote.get("toPayInr")).doubleValue(), "optional add-ons do not block pricing");

        IllegalStateException sized = assertThrows(IllegalStateException.class,
                () -> catalog.quote("202", "Hotel Local", Map.of("9102", 1), false));
        assertTrue(sized.getMessage().contains("size choice"));
        verify(mcpClient, never()).callTool(eq("place_food_order"), any());
    }

    private void reply(String tool, String body) throws Exception {
        when(mcpClient.callTool(eq(tool), any())).thenReturn(json.readTree(body));
    }
}
