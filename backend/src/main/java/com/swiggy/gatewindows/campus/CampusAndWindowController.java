package com.swiggy.gatewindows.campus;

import com.swiggy.gatewindows.orders.*;
import com.swiggy.gatewindows.riders.SimulatedRider;
import com.swiggy.gatewindows.riders.SimulatedRiderRepository;
import com.swiggy.gatewindows.simulation.ContinuousSimulationService;
import com.swiggy.gatewindows.windows.DeliveryWindow;
import com.swiggy.gatewindows.windows.DeliveryWindowRepository;
import com.swiggy.gatewindows.windows.WindowCapacity;
import com.swiggy.gatewindows.windows.WindowCapacityRepository;
import org.springframework.context.annotation.Lazy;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api")
public class CampusAndWindowController {

    private final CampusRepository campusRepository;
    private final CampusGateRepository gateRepository;
    private final CampusDeliveryRestrictionRepository restrictionRepository;
    private final DeliveryWindowRepository windowRepository;
    private final WindowCapacityRepository capacityRepository;
    private final StudentRepository studentRepository;
    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;
    private final CustomerOrderRepository orderRepository;
    private final SimulatedRiderRepository riderRepository;
    private final ContinuousSimulationService simulationService;

    public CampusAndWindowController(
            CampusRepository campusRepository,
            CampusGateRepository gateRepository,
            CampusDeliveryRestrictionRepository restrictionRepository,
            DeliveryWindowRepository windowRepository,
            WindowCapacityRepository capacityRepository,
            StudentRepository studentRepository,
            RestaurantRepository restaurantRepository,
            MenuItemRepository menuItemRepository,
            CustomerOrderRepository orderRepository,
            SimulatedRiderRepository riderRepository,
            @Lazy ContinuousSimulationService simulationService
    ) {
        this.campusRepository = campusRepository;
        this.gateRepository = gateRepository;
        this.restrictionRepository = restrictionRepository;
        this.windowRepository = windowRepository;
        this.capacityRepository = capacityRepository;
        this.studentRepository = studentRepository;
        this.restaurantRepository = restaurantRepository;
        this.menuItemRepository = menuItemRepository;
        this.orderRepository = orderRepository;
        this.riderRepository = riderRepository;
        this.simulationService = simulationService;
    }

    @GetMapping("/campuses")
    public List<Campus> campuses() {
        return campusRepository.findAll();
    }

    @GetMapping("/gates")
    public Map<String, Object> gates(@RequestParam(defaultValue = "CAMPUS-KLU") String campusId) {
        List<CampusGate> gates = gateRepository.findByCampusIdAndActiveTrue(campusId);
        List<CampusDeliveryRestriction> restrictions = restrictionRepository.findByCampusId(campusId);
        return Map.of("gates", gates, "restrictions", restrictions);
    }

    @GetMapping("/windows")
    public List<Map<String, Object>> windows(
            @RequestParam(defaultValue = "CAMPUS-KLU") String campusId,
            @RequestParam(defaultValue = "GATE-KL-MAIN") String gateId,
            @RequestParam(required = false) String restaurantId
    ) {
        List<DeliveryWindow> windows = windowRepository.findByCampusIdAndActiveTrueOrderByStartMinuteOffsetAsc(campusId);
        List<CustomerOrder> activeOrders = orderRepository.findByDeliveryModeOrderByCreatedAtAsc("GATE_WINDOW");
        Restaurant restaurant = restaurantId != null ? restaurantRepository.findById(restaurantId).orElse(null) : null;
        CampusGate gate = gateRepository.findById(gateId).orElse(null);

        int estPrepPlusTravel = 15 + 8;
        if (restaurant != null && gate != null) {
            double dist = haversineKm(restaurant.getLatitude(), restaurant.getLongitude(), gate.getLatitude(), gate.getLongitude()) * 1.28;
            int travel = Math.max(2, (int) Math.round((dist / 24.0) * 60.0));
            estPrepPlusTravel = restaurant.getAvgPrepMinutes() + 3 + travel;
        }

        int nowMin = simulationService.getCurrentSimMinute();
        List<Map<String, Object>> result = new ArrayList<>();
        for (DeliveryWindow w : windows) {
            WindowCapacity cap = capacityRepository.findByGateIdAndWindowId(gateId, w.getId()).orElse(null);
            long compatibleCount = activeOrders.stream()
                    .filter(o -> gateId.equals(o.getGateId()) && w.getId().equals(o.getWindowId()))
                    .count();
            boolean feasible = (nowMin + estPrepPlusTravel) <= w.getEndMinuteOffset();
            int maxOrders = cap != null ? cap.getMaxOrders() : 20;
            int remaining = Math.max(0, maxOrders - (int) compatibleCount);
            if (remaining == 0) {
                feasible = false;
            }
            String demandLevel = compatibleCount >= 4 ? "HIGH" : (compatibleCount >= 1 ? "BUILDING" : "QUIET");
            int slackMinutes = w.getEndMinuteOffset() - (nowMin + estPrepPlusTravel);
            String confidence = !feasible ? "UNAVAILABLE" : (slackMinutes >= 10 ? "HIGH" : "MODERATE");
            boolean recommended = feasible && compatibleCount >= 1 && slackMinutes >= 8;

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", w.getId());
            row.put("label", w.getLabel());
            row.put("startMinuteOffset", w.getStartMinuteOffset());
            row.put("endMinuteOffset", w.getEndMinuteOffset());
            row.put("maxOrders", maxOrders);
            row.put("slotsRemaining", remaining);
            row.put("bookedOrders", compatibleCount);
            row.put("compatibleActiveOrders", compatibleCount);
            row.put("feasibleForSelection", feasible);
            row.put("coordinationEligible", compatibleCount >= 1);
            row.put("demandLevel", demandLevel);
            row.put("confidence", confidence);
            row.put("recommended", recommended);
            row.put("potentialDiscountInr", compatibleCount >= 1 ? 4.0 : 0.0);
            row.put("estimatedReadyArrivalMinutes", estPrepPlusTravel);
            row.put("estimatedDeliveryRangeStr", feasible ? w.getLabel() + " (" + confidence.toLowerCase() + " confidence)" : "Closed for prep/cutoff");
            result.add(row);
        }
        return result;
    }

    @GetMapping("/students")
    public List<Student> students() {
        return studentRepository.findAll();
    }

    @GetMapping("/restaurants")
    public List<Restaurant> restaurants() {
        return restaurantRepository.findAll();
    }

    @GetMapping("/restaurants/{id}/menu")
    public Map<String, Object> restaurantMenu(@PathVariable String id) {
        Restaurant r = restaurantRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Restaurant not found: " + id));
        List<MenuItemEntity> items = menuItemRepository.findByRestaurantId(id);
        return Map.of("restaurant", r, "items", items, "dataSource", r.getDataSource());
    }

    @GetMapping("/riders")
    public List<SimulatedRider> riders() {
        return riderRepository.findAll();
    }

    private double haversineKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 6371.0088 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
