package com.swiggy.gatewindows.batches;

import com.fasterxml.jackson.databind.JsonNode;
import com.swiggy.gatewindows.campus.CampusGate;
import com.swiggy.gatewindows.campus.CampusGateRepository;
import com.swiggy.gatewindows.config.OperationalConfigController;
import com.swiggy.gatewindows.orders.CustomerOrder;
import com.swiggy.gatewindows.orders.CustomerOrderRepository;
import com.swiggy.gatewindows.orders.Restaurant;
import com.swiggy.gatewindows.orders.RestaurantRepository;
import com.swiggy.gatewindows.riders.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.util.*;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

@Service
public class OptimizationOrchestratorService {

    public static final ReentrantLock ENGINE_LOCK = new ReentrantLock();

    private final CustomerOrderRepository orderRepository;
    private final BatchRepository batchRepository;
    private final CampusGateRepository gateRepository;
    private final RestaurantRepository restaurantRepository;
    private final SimulatedRiderRepository riderRepository;
    private final GateNotificationRepository notificationRepository;
    private final DeliveryStatusLogRepository statusLogRepository;
    private final RestClient restClient;
    private final String optimizerBaseUrl;
    private final OperationalConfigController operationalConfig;

    public OptimizationOrchestratorService(
            CustomerOrderRepository orderRepository,
            BatchRepository batchRepository,
            CampusGateRepository gateRepository,
            RestaurantRepository restaurantRepository,
            SimulatedRiderRepository riderRepository,
            GateNotificationRepository notificationRepository,
            DeliveryStatusLogRepository statusLogRepository,
            OperationalConfigController operationalConfig,
            RestClient.Builder builder,
            @Value("${gatewindows.optimizer.base-url:http://localhost:8001}") String optimizerBaseUrl
    ) {
        this.orderRepository = orderRepository;
        this.batchRepository = batchRepository;
        this.gateRepository = gateRepository;
        this.restaurantRepository = restaurantRepository;
        this.riderRepository = riderRepository;
        this.notificationRepository = notificationRepository;
        this.statusLogRepository = statusLogRepository;
        this.operationalConfig = operationalConfig;
        this.restClient = builder.build();
        this.optimizerBaseUrl = optimizerBaseUrl;
    }

    @Transactional
    public synchronized Map<String, Object> runOptimization(String solverMode, Integer riderCapacityOverride, Double maxDetourKmOverride) {
        List<Batch> existingBatches = batchRepository.findAllByOrderByBatchCodeAsc();
        Set<String> lockedBatchIds = existingBatches.stream()
                .filter(b -> !"PLANNED".equals(b.getStatus()))
                .map(Batch::getId)
                .collect(Collectors.toSet());

        // Delete only PLANNED batches so active/dispatched/delivered batches remain intact in continuous demo
        List<Batch> plannedBatches = existingBatches.stream()
                .filter(b -> "PLANNED".equals(b.getStatus()))
                .toList();
        batchRepository.deleteAll(plannedBatches);
        batchRepository.flush();

        int maxNum = existingBatches.stream()
                .filter(b -> lockedBatchIds.contains(b.getId()))
                .mapToInt(b -> {
                    try {
                        return Integer.parseInt(b.getId().replace("BATCH-", ""));
                    } catch (Exception e) {
                        return 0;
                    }
                })
                .max()
                .orElse(0);

        List<CustomerOrder> openGateOrders = orderRepository.findByDeliveryModeOrderByCreatedAtAsc("GATE_WINDOW").stream()
                .filter(o -> o.getBatchId() == null || !lockedBatchIds.contains(o.getBatchId()))
                .filter(o -> !"AT_CAMPUS_GATE".equals(o.getStatus()) && !"DELIVERED".equals(o.getStatus()))
                .toList();

        if (openGateOrders.isEmpty()) {
            return Map.of(
                    "solverEngine", "OR_TOOLS_VRPTW",
                    "batches", batchRepository.findAllByOrderByBatchCodeAsc(),
                    "splitExplanations", List.of(),
                    "unfeasibleOrders", List.of()
            );
        }

        Map<String, List<CustomerOrder>> byGate = openGateOrders.stream()
                .collect(Collectors.groupingBy(CustomerOrder::getGateId, LinkedHashMap::new, Collectors.toList()));

        List<SimulatedRider> allRiders = riderRepository.findAll();
        Set<String> busyRiderIds = existingBatches.stream()
                .filter(b -> lockedBatchIds.contains(b.getId()) && !"DELIVERED".equals(b.getStatus()))
                .map(Batch::getRiderId)
                .collect(Collectors.toSet());
        List<SimulatedRider> availableRiders = allRiders.stream()
                .filter(r -> !busyRiderIds.contains(r.getId()))
                .toList();
        if (availableRiders.isEmpty()) {
            availableRiders = allRiders;
        }

        Map<String, Restaurant> restaurantMap = restaurantRepository.findAll().stream()
                .collect(Collectors.toMap(Restaurant::getId, r -> r));

        List<Batch> newlyFormed = new ArrayList<>();
        List<Map<String, Object>> allSplits = new ArrayList<>();
        List<Map<String, Object>> allUnfeasible = new ArrayList<>();
        String usedEngine = "OR_TOOLS_VRPTW";
        int batchCounter = maxNum + 1;

        for (var entry : byGate.entrySet()) {
            CampusGate gate = gateRepository.findById(entry.getKey())
                    .orElseThrow(() -> new IllegalArgumentException("Gate not found: " + entry.getKey()));

            Map<String, Object> payload = buildOptimizerPayload(
                    gate, entry.getValue(), availableRiders, restaurantMap,
                    solverMode != null ? solverMode : "auto",
                    riderCapacityOverride,
                    maxDetourKmOverride
            );

            JsonNode response;
            try {
                response = restClient.post()
                        .uri(optimizerBaseUrl + "/optimize")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(payload)
                        .retrieve()
                        .body(JsonNode.class);
                usedEngine = response.path("solver_engine").asText("OR_TOOLS_VRPTW");
            } catch (Exception ex) {
                usedEngine = "JAVA_FALLBACK_HEURISTIC";
                response = runJavaFallback(gate, entry.getValue(), availableRiders, restaurantMap);
            }

            if (response.has("split_explanations")) {
                for (JsonNode s : response.get("split_explanations")) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("orderId", s.path("order_id").asText());
                    item.put("studentName", s.path("student_name").asText());
                    item.put("restaurantName", s.path("restaurant_name").asText());
                    item.put("reasonCode", s.path("reason_code").asText());
                    item.put("explanation", s.path("explanation").asText());
                    allSplits.add(item);

                    orderRepository.findById(s.path("order_id").asText()).ifPresent(ord -> {
                        ord.setSplitReason(s.path("explanation").asText());
                        orderRepository.save(ord);
                    });
                }
            }

            if (response.has("unfeasible_orders")) {
                for (JsonNode u : response.get("unfeasible_orders")) {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("orderId", u.path("order_id").asText());
                    item.put("studentName", u.path("student_name").asText());
                    item.put("restaurantName", u.path("restaurant_name").asText());
                    item.put("reasonCode", u.path("reason_code").asText());
                    item.put("explanation", u.path("explanation").asText());
                    allUnfeasible.add(item);

                    orderRepository.findById(u.path("order_id").asText()).ifPresent(ord -> {
                        ord.setStatus("UNFEASIBLE_WINDOW");
                        ord.setBatchId(null);
                        ord.setSplitReason(u.path("explanation").asText());
                        orderRepository.save(ord);
                    });
                }
            }

            if (response.has("batches")) {
                for (JsonNode bNode : response.get("batches")) {
                    Batch batch = new Batch();
                    String batchId = "BATCH-" + batchCounter;
                    batch.setId(batchId);
                    batch.setBatchCode("BATCH " + batchCounter);
                    batchCounter++;
                    batch.setGateId(gate.getId());
                    batch.setGateName(gate.getName());
                    batch.setWindowId(bNode.path("window_id").asText());
                    batch.setWindowLabel(bNode.path("window_label").asText());
                    batch.setRiderId(bNode.path("rider_id").asText());
                    batch.setRiderName(bNode.path("rider_name").asText());
                    batch.setRiderCapacity(bNode.path("rider_capacity").asInt(3));
                    batch.setStatus("PLANNED");
                    batch.setTotalDistanceKm(bNode.path("total_distance_km").asDouble());
                    batch.setBaselineSoloDistanceKm(bNode.path("baseline_solo_distance_km").asDouble());
                    batch.setDistanceSavedKm(bNode.path("distance_saved_km").asDouble());
                    batch.setTotalTravelMinutes(bNode.path("total_travel_minutes").asInt());
                    batch.setTotalWaitMinutes(bNode.path("total_wait_minutes").asInt());
                    batch.setBagDwellMinutes(bNode.path("bag_dwell_minutes").asInt(0));
                    batch.setDispatchMinute(bNode.path("dispatch_minute").asInt(0));
                    batch.setGateArrivalMinute(bNode.path("expected_gate_arrival_minute").asInt(30));
                    batch.setExpectedGateArrivalStr(bNode.path("expected_gate_arrival_str").asText());
                    batch.setWindowFeasible(bNode.path("window_feasible").asBoolean(true));
                    batch.setLatenessMinutes(bNode.path("lateness_minutes").asInt(0));
                    batch.setBaselineFulfilmentCostInr(bNode.path("baseline_fulfilment_cost_inr").asDouble());
                    batch.setOptimizedFulfilmentCostInr(bNode.path("optimized_fulfilment_cost_inr").asDouble());
                    batch.setEstimatedSavingsInr(bNode.path("estimated_savings_inr").asDouble());
                    batch.setStudentDiscountsInr(bNode.path("student_discounts_inr").asDouble());
                    batch.setRiderIncentiveInr(bNode.path("rider_incentive_inr").asDouble());
                    batch.setSwiggyRetainedSavingsInr(bNode.path("swiggy_retained_savings_inr").asDouble());
                    batch.setSolverUsed(bNode.path("solver_used").asText(usedEngine));
                    batch.setGroupingRationale(bNode.path("grouping_rationale").asText());

                    List<String> orderIds = toStringList(bNode.path("order_ids"));
                    batch.setOrderIdsCsv(String.join(",", orderIds));
                    batch.setStudentNamesCsv(String.join(",", toStringList(bNode.path("student_names"))));
                    batch.setRestaurantNamesCsv(String.join(",", toStringList(bNode.path("restaurant_names"))));
                    batch.setPickupSequenceCsv(String.join(" → ", toStringList(bNode.path("pickup_sequence"))));

                    List<RouteStop> stops = new ArrayList<>();
                    for (JsonNode sNode : bNode.path("route_stops")) {
                        RouteStop stop = new RouteStop();
                        stop.setBatch(batch);
                        stop.setSequenceNum(sNode.path("sequence").asInt());
                        stop.setStopType(sNode.path("stop_type").asText());
                        stop.setLocationId(sNode.path("location_id").asText());
                        stop.setLocationName(sNode.path("location_name").asText());
                        stop.setLatitude(sNode.path("latitude").asDouble());
                        stop.setLongitude(sNode.path("longitude").asDouble());
                        stop.setArrivalMinute(sNode.path("arrival_minute").asInt());
                        stop.setDepartureMinute(sNode.path("departure_minute").asInt());
                        stop.setArrivalTimeStr(sNode.path("arrival_time_str").asText());
                        stop.setDepartureTimeStr(sNode.path("departure_time_str").asText());
                        stop.setWaitMinutes(sNode.path("wait_minutes").asInt());
                        stop.setLegDistanceKm(sNode.path("leg_distance_km").asDouble());
                        stop.setCumulativeDistanceKm(sNode.path("cumulative_distance_km").asDouble());
                        stop.setOrderIdsCsv(String.join(",", toStringList(sNode.path("order_ids"))));
                        stop.setStudentNamesCsv(String.join(",", toStringList(sNode.path("student_names"))));
                        stops.add(stop);
                    }
                    if (!stops.isEmpty()) {
                        batch.setLiveLat(stops.get(0).getLatitude());
                        batch.setLiveLng(stops.get(0).getLongitude());
                    } else {
                        batch.setLiveLat(gate.getLatitude());
                        batch.setLiveLng(gate.getLongitude());
                    }
                    batch.setProgressPct(0);
                    batch.setRouteStops(stops);
                    batchRepository.save(batch);
                    newlyFormed.add(batch);

                    boolean isCoordinated = orderIds.size() > 1;
                    for (String oid : orderIds) {
                        orderRepository.findById(oid).ifPresent(ord -> {
                            boolean wasUnassigned = ord.getBatchId() == null;
                            ord.setBatchId(batchId);
                            if (!"AT_CAMPUS_GATE".equals(ord.getStatus()) && !"DELIVERED".equals(ord.getStatus())) {
                                ord.setStatus("BATCH_ASSIGNED");
                            }
                            if (isCoordinated) {
                                ord.setStudentDiscountInr(4.0);
                                ord.setDeliveryFeeInr(41.0);
                                ord.setTotalPayableInr(round2(ord.getItemTotalInr() + ord.getTaxesInr() + 41.0));
                                ord.setSplitReason(null);
                            } else {
                                ord.setStudentDiscountInr(0.0);
                                ord.setDeliveryFeeInr(45.0);
                                ord.setTotalPayableInr(round2(ord.getItemTotalInr() + ord.getTaxesInr() + 45.0));
                            }
                            orderRepository.save(ord);

                            if (wasUnassigned) {
                                statusLogRepository.save(new DeliveryStatusLog(
                                        ord.getId(),
                                        "BATCH_ASSIGNED",
                                        isCoordinated
                                                ? "Grouped into " + batch.getBatchCode() + " with " + orderIds.size() + " coordinated orders. Expected gate arrival: " + batch.getExpectedGateArrivalStr()
                                                : "Assigned solo route " + batch.getBatchCode() + " to preserve window feasibility. Expected arrival: " + batch.getExpectedGateArrivalStr(),
                                        "GATE_WINDOWS_OPTIMIZER"
                                ));
                            }
                        });
                    }
                }
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("solverEngine", usedEngine);
        out.put("batches", batchRepository.findAllByOrderByBatchCodeAsc());
        out.put("newlyFormedCount", newlyFormed.size());
        out.put("splitExplanations", allSplits);
        out.put("unfeasibleOrders", allUnfeasible);
        return out;
    }

    @Transactional
    public Batch advanceBatchStatus(String batchId, String nextStatus) {
        Batch batch = batchRepository.findById(batchId)
                .orElseThrow(() -> new IllegalArgumentException("Batch not found: " + batchId));
        if (nextStatus.equals(batch.getStatus())) {
            return batch;
        }
        batch.setStatus(nextStatus);
        if ("AT_CAMPUS_GATE".equals(nextStatus) || "DELIVERED".equals(nextStatus)) {
            batch.setProgressPct(100);
            if (batch.getRouteStops() != null && !batch.getRouteStops().isEmpty()) {
                RouteStop gateStop = batch.getRouteStops().get(batch.getRouteStops().size() - 1);
                batch.setLiveLat(gateStop.getLatitude());
                batch.setLiveLng(gateStop.getLongitude());
            }
        }
        batchRepository.save(batch);

        if (batch.getOrderIdsCsv() != null && !batch.getOrderIdsCsv().isBlank()) {
            for (String oid : batch.getOrderIdsCsv().split(",")) {
                orderRepository.findById(oid).ifPresent(ord -> {
                    String orderStatus = switch (nextStatus) {
                        case "DISPATCHED", "PICKUP_IN_PROGRESS" -> "PICKUP_IN_PROGRESS";
                        case "AT_CAMPUS_GATE" -> "AT_CAMPUS_GATE";
                        case "DELIVERED" -> "DELIVERED";
                        default -> "BATCH_ASSIGNED";
                    };
                    ord.setStatus(orderStatus);
                    orderRepository.save(ord);

                    String msg = switch (orderStatus) {
                        case "PICKUP_IN_PROGRESS" -> "Simulated rider " + batch.getRiderName() + " is collecting orders along " + batch.getPickupSequenceCsv();
                        case "AT_CAMPUS_GATE" -> "Rider " + batch.getRiderName() + " has arrived at " + batch.getGateName() + " (" + batch.getBatchCode() + ")! Please collect your order.";
                        case "DELIVERED" -> "Order collected at " + batch.getGateName() + ". Thank you for using Gate Windows!";
                        default -> "Batch status updated to " + nextStatus;
                    };

                    statusLogRepository.save(new DeliveryStatusLog(ord.getId(), orderStatus, msg, "SIMULATED_DISPATCH"));

                    if ("AT_CAMPUS_GATE".equals(orderStatus) || "DELIVERED".equals(orderStatus)) {
                        String title = "AT_CAMPUS_GATE".equals(orderStatus)
                                ? "Arrived at " + batch.getGateName() + "!"
                                : "Order Delivered at Gate";
                        notificationRepository.save(new GateNotification(
                                ord.getStudentId(),
                                ord.getStudentName(),
                                ord.getId(),
                                batch.getId(),
                                batch.getGateName(),
                                title,
                                msg,
                                "AT_CAMPUS_GATE".equals(orderStatus) ? "ARRIVING_AT_GATE" : orderStatus
                        ));
                    }
                });
            }
        }
        return batch;
    }

    private Map<String, Object> buildOptimizerPayload(
            CampusGate gate,
            List<CustomerOrder> orders,
            List<SimulatedRider> riders,
            Map<String, Restaurant> restaurantMap,
            String solverMode,
            Integer riderCapacityOverride,
            Double maxDetourKmOverride
    ) {
        List<Map<String, Object>> orderInputs = new ArrayList<>();
        for (CustomerOrder o : orders) {
            Restaurant r = restaurantMap.get(o.getRestaurantId());
            double lat = r != null ? r.getLatitude() : 16.4500;
            double lng = r != null ? r.getLongitude() : 80.6180;
            String itemsSummary = o.getItems().stream()
                    .map(i -> i.getQuantity() + "x " + i.getItemName())
                    .collect(Collectors.joining(", "));
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("order_id", o.getId());
            m.put("student_id", o.getStudentId());
            m.put("student_name", o.getStudentName());
            m.put("restaurant_id", o.getRestaurantId());
            m.put("restaurant_name", o.getRestaurantName());
            m.put("dish_summary", itemsSummary.isBlank() ? "Meal" : itemsSummary);
            m.put("restaurant_lat", lat);
            m.put("restaurant_lng", lng);
            m.put("prep_time_minutes", o.getPrepTimeMinutes());
            m.put("placed_at_minute", o.getPlacedAtMinute());
            m.put("gate_id", gate.getId());
            m.put("window_id", o.getWindowId());
            m.put("window_label", o.getWindowLabel());
            m.put("window_start_minute", o.getWindowStartMinute() != null ? o.getWindowStartMinute() : 30);
            m.put("window_end_minute", o.getWindowEndMinute() != null ? o.getWindowEndMinute() : 45);
            m.put("unit_load", 1);
            m.put("order_value_inr", o.getItemTotalInr());
            orderInputs.add(m);
        }

        List<Map<String, Object>> riderInputs = new ArrayList<>();
        var opCfg = operationalConfig.current();
        for (SimulatedRider r : riders) {
            int rawCap = riderCapacityOverride != null ? riderCapacityOverride : Math.min(r.getCarryingCapacity(), opCfg.maxOrdersPerBatch);
            int cap = Math.max(1, Math.min(10, rawCap));
            riderInputs.add(Map.of(
                    "rider_id", r.getId(),
                    "name", r.getName(),
                    "start_lat", r.getCurrentLat(),
                    "start_lng", r.getCurrentLng(),
                    "capacity", cap,
                    "available_from_minute", r.getAvailableFromMinute()
            ));
        }

        Map<String, Object> cfg = new LinkedHashMap<>();
        cfg.put("solver_mode", solverMode);
        cfg.put("max_detour_km", maxDetourKmOverride != null ? maxDetourKmOverride : opCfg.maxDetourKm);
        cfg.put("max_bag_dwell_minutes", opCfg.maxBagDwellMinutes);
        cfg.put("max_rider_wait_minutes", opCfg.maxRiderWaitMinutes);
        cfg.put("pickup_service_minutes", opCfg.prepBufferMinutes);
        cfg.put("student_discount_inr", opCfg.studentDiscountInr);
        cfg.put("rider_incentive_inr", opCfg.riderIncentiveInr);

        return Map.of(
                "gate", Map.of(
                        "id", gate.getId(),
                        "name", gate.getName(),
                        "campus_name", "Campus Perimeter Hub (Gate-Permitted Pilot)",
                        "latitude", gate.getLatitude(),
                        "longitude", gate.getLongitude(),
                        "dropoff_dwell_minutes", 2
                ),
                "orders", orderInputs,
                "riders", riderInputs,
                "config", cfg
        );
    }

    private JsonNode runJavaFallback(CampusGate gate, List<CustomerOrder> orders, List<SimulatedRider> riders, Map<String, Restaurant> restaurantMap) {
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var root = mapper.createObjectNode();
        root.put("solver_engine", "JAVA_FALLBACK_HEURISTIC");
        var batchesArr = root.putArray("batches");
        root.putArray("split_explanations");
        root.putArray("unfeasible_orders");

        SimulatedRider rider = riders.isEmpty() ? new SimulatedRider("RDR-FB", "Fallback Rider", 3, gate.getLatitude(), gate.getLongitude(), 0) : riders.get(0);
        for (CustomerOrder o : orders) {
            Restaurant r = restaurantMap.get(o.getRestaurantId());
            double rLat = r != null ? r.getLatitude() : gate.getLatitude() + 0.01;
            double rLng = r != null ? r.getLongitude() : gate.getLongitude() - 0.01;
            int depMin = Math.max(0, o.getPlacedAtMinute() + o.getPrepTimeMinutes() - 3);
            int minTravelArrival = depMin + 10;
            int winEnd = o.getWindowEndMinute() != null ? o.getWindowEndMinute() : 45;
            int arrMin = Math.max(minTravelArrival, Math.min(winEnd, minTravelArrival));
            boolean winFeasible = arrMin <= winEnd;
            var b = batchesArr.addObject();
            b.put("window_id", o.getWindowId());
            b.put("window_label", o.getWindowLabel());
            b.put("rider_id", rider.getId());
            b.put("rider_name", rider.getName());
            b.put("rider_capacity", rider.getCarryingCapacity());
            b.putArray("order_ids").add(o.getId());
            b.putArray("student_names").add(o.getStudentName());
            b.putArray("restaurant_names").add(o.getRestaurantName());
            var seq = b.putArray("pickup_sequence");
            seq.add(o.getRestaurantName());
            seq.add(gate.getName());
            b.put("total_distance_km", 2.5);
            b.put("baseline_solo_distance_km", 2.5);
            b.put("distance_saved_km", 0.0);
            b.put("total_travel_minutes", 8);
            b.put("total_wait_minutes", 0);
            b.put("bag_dwell_minutes", 8);
            b.put("dispatch_minute", depMin);
            b.put("expected_gate_arrival_minute", arrMin);
            b.put("expected_gate_arrival_str", formatMin(arrMin));
            b.put("window_feasible", winFeasible);
            b.put("lateness_minutes", Math.max(0, arrMin - winEnd));
            b.put("baseline_fulfilment_cost_inr", 45.0);
            b.put("optimized_fulfilment_cost_inr", 45.0);
            b.put("estimated_savings_inr", 0.0);
            b.put("student_discounts_inr", 0.0);
            b.put("rider_incentive_inr", 0.0);
            b.put("swiggy_retained_savings_inr", 0.0);
            b.put("solver_used", "JAVA_FALLBACK_HEURISTIC");
            b.put("grouping_rationale", "Java deterministic fallback solo route.");
            var stops = b.putArray("route_stops");
            var s1 = stops.addObject();
            s1.put("sequence", 1); s1.put("stop_type", "RESTAURANT_PICKUP"); s1.put("location_id", o.getRestaurantId());
            s1.put("location_name", o.getRestaurantName()); s1.put("latitude", rLat); s1.put("longitude", rLng);
            s1.put("arrival_minute", depMin + 2); s1.put("departure_minute", depMin + 5);
            s1.put("arrival_time_str", formatMin(depMin + 2)); s1.put("departure_time_str", formatMin(depMin + 5));
            s1.put("wait_minutes", 0); s1.put("leg_distance_km", 0.5); s1.put("cumulative_distance_km", 0.5);
            s1.putArray("order_ids").add(o.getId()); s1.putArray("student_names").add(o.getStudentName());
            var s2 = stops.addObject();
            s2.put("sequence", 2); s2.put("stop_type", "CAMPUS_GATE"); s2.put("location_id", gate.getId());
            s2.put("location_name", gate.getName()); s2.put("latitude", gate.getLatitude()); s2.put("longitude", gate.getLongitude());
            s2.put("arrival_minute", arrMin); s2.put("departure_minute", arrMin + 2);
            s2.put("arrival_time_str", formatMin(arrMin)); s2.put("departure_time_str", formatMin(arrMin + 2));
            s2.put("wait_minutes", 0); s2.put("leg_distance_km", 2.0); s2.put("cumulative_distance_km", 2.5);
            s2.putArray("order_ids").add(o.getId()); s2.putArray("student_names").add(o.getStudentName());
        }
        return root;
    }

    public JsonNode compareBaseline(String scenario) {
        var opCfg = operationalConfig.current();
        Map<String, Object> body = Map.of(
                "scenario", scenario != null ? scenario : "NORMAL",
                "rider_capacity", opCfg.maxOrdersPerBatch,
                "max_detour_km", opCfg.maxDetourKm,
                "max_bag_dwell_minutes", opCfg.maxBagDwellMinutes,
                "window_duration_minutes", opCfg.windowDurationMinutes
        );
        return restClient.post()
                .uri(optimizerBaseUrl + "/compare-baseline")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
    }

    private String formatMin(int m) {
        int total = (20 * 60 + m) % (24 * 60);
        int h24 = total / 60;
        int min = total % 60;
        String p = h24 < 12 ? "AM" : "PM";
        int h12 = h24 % 12;
        if (h12 == 0) h12 = 12;
        return String.format("%d:%02d %s", h12, min, p);
    }

    private List<String> toStringList(JsonNode arr) {
        List<String> list = new ArrayList<>();
        if (arr != null && arr.isArray()) {
            arr.forEach(n -> list.add(n.asText()));
        }
        return list;
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
