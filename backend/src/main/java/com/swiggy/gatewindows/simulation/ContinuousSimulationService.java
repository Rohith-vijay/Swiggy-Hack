package com.swiggy.gatewindows.simulation;

import com.swiggy.gatewindows.batches.Batch;
import com.swiggy.gatewindows.batches.BatchRepository;
import com.swiggy.gatewindows.batches.OptimizationOrchestratorService;
import com.swiggy.gatewindows.batches.RouteStop;
import com.swiggy.gatewindows.demo.DemoSeeder;
import com.swiggy.gatewindows.orders.*;
import com.swiggy.gatewindows.riders.DeliveryStatusLog;
import com.swiggy.gatewindows.riders.DeliveryStatusLogRepository;
import com.swiggy.gatewindows.riders.GateNotification;
import com.swiggy.gatewindows.riders.GateNotificationRepository;
import com.swiggy.gatewindows.windows.DeliveryWindow;
import com.swiggy.gatewindows.windows.DeliveryWindowRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class ContinuousSimulationService {

    private final CustomerOrderRepository orderRepository;
    private final BatchRepository batchRepository;
    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;
    private final StudentRepository studentRepository;
    private final DeliveryWindowRepository windowRepository;
    private final GateNotificationRepository notificationRepository;
    private final DeliveryStatusLogRepository statusLogRepository;
    private final OrderService orderService;
    private final OptimizationOrchestratorService orchestratorService;
    private final DemoSeeder demoSeeder;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicInteger simMinute = new AtomicInteger(0); // 0 = 8:00 PM
    private final AtomicInteger speed = new AtomicInteger(1); // 1x, 2x, 5x
    private final AtomicInteger tickCounter = new AtomicInteger(0);
    private final AtomicInteger waveCursor = new AtomicInteger(0);
    private final Set<String> sentHeadToGateBatches = Collections.synchronizedSet(new HashSet<>());
    private volatile String lastEventMessage = "Live Gate-Permitted Campus evening simulation initialized at 8:00 PM.";

    @Value("${gatewindows.simulation.auto-start:true}")
    private boolean autoStart;

    private record WaveTemplate(
            int triggerMin,
            String studentId,
            String restId,
            String gateId,
            String windowId,
            String deliveryMode
    ) {}

    private static final List<WaveTemplate> EVENING_STREAM = List.of(
            // Early 8:15-8:30 & 8:30-8:45 North/Girls gate wave (minutes 1-8)
            new WaveTemplate(1, "STU-ANANYA", "REST-E", "GATE-KL-GIRLS", "WIN-2030-2045", "GATE_WINDOW"),
            new WaveTemplate(2, "STU-PRIYA", "REST-F", "GATE-KL-GIRLS", "WIN-2030-2045", "GATE_WINDOW"),
            new WaveTemplate(3, "STU-KARTHIK", "REST-A", "GATE-KL-NORTH", "WIN-2030-2045", "GATE_WINDOW"),
            new WaveTemplate(4, "STU-VIKRAM", "REST-B", "GATE-KL-NORTH", "WIN-2030-2045", "GATE_WINDOW"),
            new WaveTemplate(5, "STU-NIHARIKA", "REST-G", "GATE-KL-SOUTH", "WIN-2030-2045", "GATE_WINDOW"),
            new WaveTemplate(6, "STU-HARSHA", "REST-I", "GATE-KL-SOUTH", "WIN-2030-2045", "GATE_WINDOW"),
            new WaveTemplate(7, "STU-SAITEJA", "REST-C", "GATE-KL-NORTH", "WIN-2030-2045", "GATE_WINDOW"),
            new WaveTemplate(8, "STU-ADITYA", "REST-D", "GATE-KL-NORTH", "WIN-2030-2045", "ASAP"),
            // 8:45-9:00 PM wave (minutes 12-25)
            new WaveTemplate(12, "STU-DIVYA", "REST-E", "GATE-KL-MAIN", "WIN-2045-2100", "GATE_WINDOW"),
            new WaveTemplate(14, "STU-POOJA", "REST-F", "GATE-KL-MAIN", "WIN-2045-2100", "GATE_WINDOW"),
            new WaveTemplate(16, "STU-SIDDHARTH", "REST-H", "GATE-KL-MAIN", "WIN-2045-2100", "GATE_WINDOW"),
            new WaveTemplate(18, "STU-KEERTHI", "REST-J", "GATE-KL-GIRLS", "WIN-2045-2100", "GATE_WINDOW"),
            new WaveTemplate(20, "STU-ROHITH", "REST-A", "GATE-KL-MAIN", "WIN-2045-2100", "GATE_WINDOW"),
            new WaveTemplate(22, "STU-MOBINA", "REST-G", "GATE-KL-GIRLS", "WIN-2045-2100", "GATE_WINDOW"),
            new WaveTemplate(24, "STU-SNEHA", "REST-I", "GATE-KL-GIRLS", "WIN-2045-2100", "GATE_WINDOW"),
            new WaveTemplate(25, "STU-MEGHANA", "REST-B", "GATE-KL-MAIN", "WIN-2045-2100", "ASAP"),
            // 9:00-9:15 PM peak late dinner wave (minutes 28-44)
            new WaveTemplate(28, "STU-KARTHIK", "REST-H", "GATE-KL-NORTH", "WIN-2100-2115", "GATE_WINDOW"),
            new WaveTemplate(31, "STU-VIKRAM", "REST-E", "GATE-KL-NORTH", "WIN-2100-2115", "GATE_WINDOW"),
            new WaveTemplate(33, "STU-ADITYA", "REST-C", "GATE-KL-NORTH", "WIN-2100-2115", "GATE_WINDOW"),
            new WaveTemplate(36, "STU-ANANYA", "REST-A", "GATE-KL-GIRLS", "WIN-2100-2115", "GATE_WINDOW"),
            new WaveTemplate(38, "STU-PRIYA", "REST-B", "GATE-KL-GIRLS", "WIN-2100-2115", "GATE_WINDOW"),
            new WaveTemplate(40, "STU-DIVYA", "REST-J", "GATE-KL-GIRLS", "WIN-2100-2115", "GATE_WINDOW"),
            new WaveTemplate(42, "STU-HARSHA", "REST-G", "GATE-KL-SOUTH", "WIN-2100-2115", "GATE_WINDOW"),
            new WaveTemplate(44, "STU-NIHARIKA", "REST-I", "GATE-KL-SOUTH", "WIN-2100-2115", "GATE_WINDOW"),
            // 9:15-9:30 PM pre-curfew dessert & snack wave (minutes 48-62)
            new WaveTemplate(48, "STU-POOJA", "REST-F", "GATE-KL-MAIN", "WIN-2115-2130", "GATE_WINDOW"),
            new WaveTemplate(51, "STU-SAITEJA", "REST-B", "GATE-KL-MAIN", "WIN-2115-2130", "GATE_WINDOW"),
            new WaveTemplate(54, "STU-SIDDHARTH", "REST-C", "GATE-KL-MAIN", "WIN-2115-2130", "GATE_WINDOW"),
            new WaveTemplate(57, "STU-KEERTHI", "REST-E", "GATE-KL-GIRLS", "WIN-2115-2130", "GATE_WINDOW"),
            new WaveTemplate(60, "STU-MEGHANA", "REST-D", "GATE-KL-GIRLS", "WIN-2115-2130", "GATE_WINDOW")
    );

    public ContinuousSimulationService(
            CustomerOrderRepository orderRepository,
            BatchRepository batchRepository,
            RestaurantRepository restaurantRepository,
            MenuItemRepository menuItemRepository,
            StudentRepository studentRepository,
            DeliveryWindowRepository windowRepository,
            GateNotificationRepository notificationRepository,
            DeliveryStatusLogRepository statusLogRepository,
            OrderService orderService,
            OptimizationOrchestratorService orchestratorService,
            DemoSeeder demoSeeder
    ) {
        this.orderRepository = orderRepository;
        this.batchRepository = batchRepository;
        this.restaurantRepository = restaurantRepository;
        this.menuItemRepository = menuItemRepository;
        this.studentRepository = studentRepository;
        this.windowRepository = windowRepository;
        this.notificationRepository = notificationRepository;
        this.statusLogRepository = statusLogRepository;
        this.orderService = orderService;
        this.orchestratorService = orchestratorService;
        this.demoSeeder = demoSeeder;
    }

    @PostConstruct
    public void init() {
        if (autoStart) {
            running.set(true);
        }
    }

    /**
     * Background continuous ticker running every 1500ms; advances 1 simulated minute per interval at 1x,
     * 2 minutes at 2x, or 5 minutes at 5x when running == true.
     */
    @Scheduled(fixedDelay = 1500)
    public void scheduledPulse() {
        if (!running.get()) {
            return;
        }
        if (!OptimizationOrchestratorService.ENGINE_LOCK.tryLock()) {
            return;
        }
        try {
            int step = Math.max(1, speed.get());
            for (int i = 0; i < step; i++) {
                tickOneMinute();
            }
        } finally {
            OptimizationOrchestratorService.ENGINE_LOCK.unlock();
        }
    }

    @Transactional
    public synchronized Map<String, Object> tickOneMinute() {
        int current = simMinute.incrementAndGet();
        tickCounter.incrementAndGet();

        // Loop smoothly back to 8:00 PM after full evening cycle completes at 9:40 PM (minute 100)
        if (current > 100) {
            return resetContinuousDemo();
        }

        boolean spawnedAny = false;
        for (WaveTemplate w : EVENING_STREAM) {
            if (w.triggerMin == current) {
                spawnTemplateOrder(w, current);
                spawnedAny = true;
            }
        }

        if (spawnedAny) {
            orchestratorService.runOptimization("auto", null, null);
        }

        updateActiveBatchTelemetry(current);
        return getState();
    }

    private void spawnTemplateOrder(WaveTemplate w, int placedAtMin) {
        String reqId = "SIM-M" + placedAtMin + "-" + w.studentId + "-" + w.restId;
        if (orderRepository.findByClientRequestId(reqId).isPresent()) {
            return;
        }
        Student student = studentRepository.findById(w.studentId).orElse(null);
        Restaurant rest = restaurantRepository.findById(w.restId).orElse(null);
        List<MenuItemEntity> items = menuItemRepository.findByRestaurantId(w.restId);
        if (student == null || rest == null || items.isEmpty()) {
            return;
        }
        MenuItemEntity picked = items.get(placedAtMin % items.size());

        OrderService.CreateOrderRequest req = new OrderService.CreateOrderRequest();
        req.clientRequestId = reqId;
        req.studentId = student.getId();
        req.studentName = student.getName();
        req.restaurantId = rest.getId();
        req.deliveryMode = w.deliveryMode;
        req.gateId = w.gateId;
        req.windowId = w.windowId;
        req.placedAtMinute = placedAtMin;
        req.paymentMethod = "GATE_WINDOW".equals(w.deliveryMode) ? "UPI" : "Cash";
        req.userConfirmed = true;
        req.autoOptimize = false;

        OrderService.CreateOrderItem item = new OrderService.CreateOrderItem();
        item.menuItemId = picked.getId();
        item.itemName = picked.getName();
        item.quantity = 1;
        item.unitPriceInr = picked.getPriceInr();
        req.items = List.of(item);

        orderService.placeOrder(req);
        lastEventMessage = String.format("[%s] %s ordered %s from %s (%s).",
                formatMin(placedAtMin), student.getName(), picked.getName(), rest.getName(),
                "GATE_WINDOW".equals(w.deliveryMode) ? w.windowId.replace("WIN-", "") : "ASAP");
    }

    private void updateActiveBatchTelemetry(int currentMin) {
        List<Batch> batches = batchRepository.findAllByOrderByBatchCodeAsc();
        for (Batch batch : batches) {
            if ("DELIVERED".equals(batch.getStatus())) {
                continue;
            }
            List<RouteStop> stops = batch.getRouteStops();
            if (stops == null || stops.isEmpty()) {
                continue;
            }
            int dispatch = batch.getDispatchMinute();
            int arrival = batch.getGateArrivalMinute();

            if (currentMin >= arrival + 3) {
                orchestratorService.advanceBatchStatus(batch.getId(), "DELIVERED");
                lastEventMessage = String.format("[%s] %s delivered at %s (%s).",
                        formatMin(currentMin), batch.getBatchCode(), batch.getGateName(), batch.getStudentNamesCsv());
                continue;
            }

            if (currentMin >= arrival) {
                if (!"AT_CAMPUS_GATE".equals(batch.getStatus())) {
                    orchestratorService.advanceBatchStatus(batch.getId(), "AT_CAMPUS_GATE");
                    lastEventMessage = String.format("[%s] %s arrived at %s! Pickup alerts sent to %s.",
                            formatMin(currentMin), batch.getBatchCode(), batch.getGateName(), batch.getStudentNamesCsv());
                }
                continue;
            }

            if (currentMin >= dispatch) {
                if ("PLANNED".equals(batch.getStatus())) {
                    orchestratorService.advanceBatchStatus(batch.getId(), "PICKUP_IN_PROGRESS");
                    lastEventMessage = String.format("[%s] Rider %s dispatched for %s.",
                            formatMin(currentMin), batch.getRiderName(), batch.getBatchCode());
                }

                // T-7 minute "Leave Hostel Now!" gate nudge
                int minsRemaining = arrival - currentMin;
                if (minsRemaining <= 7 && sentHeadToGateBatches.add(batch.getId())) {
                    fireHeadToGateNotifications(batch, minsRemaining);
                }

                // Interpolate live GPS position along route stops
                interpolateRiderPosition(batch, stops, currentMin, dispatch, arrival);
                batchRepository.save(batch);
            }
        }
    }

    private void fireHeadToGateNotifications(Batch batch, int minsRemaining) {
        if (batch.getOrderIdsCsv() == null || batch.getOrderIdsCsv().isBlank()) return;
        for (String oid : batch.getOrderIdsCsv().split(",")) {
            orderRepository.findById(oid).ifPresent(ord -> {
                String msg = String.format("Walk to %s now — %s arrives in ~%d min (%s).",
                        batch.getGateName(), batch.getRiderName(), minsRemaining, batch.getExpectedGateArrivalStr());
                notificationRepository.save(new GateNotification(
                        ord.getStudentId(),
                        ord.getStudentName(),
                        ord.getId(),
                        batch.getId(),
                        batch.getGateName(),
                        "Leave Hostel Now (T-" + minsRemaining + "m)",
                        msg,
                        "HEAD_TO_GATE"
                ));
                statusLogRepository.save(new DeliveryStatusLog(ord.getId(), "HEAD_TO_GATE", msg, "SIMULATED_TELEMETRY"));
            });
        }
        lastEventMessage = String.format("[%s] T-%dm Walk-to-Gate alert sent for %s (%s).",
                formatMin(simMinute.get()), minsRemaining, batch.getBatchCode(), batch.getStudentNamesCsv());
    }

    private void interpolateRiderPosition(Batch batch, List<RouteStop> stops, int curMin, int dispatch, int arrival) {
        int span = Math.max(1, arrival - dispatch);
        int pct = Math.min(98, Math.max(2, (int) Math.round(((curMin - dispatch) * 100.0) / span)));
        batch.setProgressPct(pct);

        for (int i = 0; i < stops.size() - 1; i++) {
            RouteStop a = stops.get(i);
            RouteStop b = stops.get(i + 1);
            int t0 = a.getDepartureMinute();
            int t1 = b.getArrivalMinute();
            if (curMin <= t0) {
                batch.setLiveLat(a.getLatitude());
                batch.setLiveLng(a.getLongitude());
                return;
            }
            if (curMin <= t1 && t1 > t0) {
                double alpha = (curMin - t0) / (double) (t1 - t0);
                batch.setLiveLat(a.getLatitude() + (b.getLatitude() - a.getLatitude()) * alpha);
                batch.setLiveLng(a.getLongitude() + (b.getLongitude() - a.getLongitude()) * alpha);
                return;
            }
            if (curMin <= b.getDepartureMinute()) {
                batch.setLiveLat(b.getLatitude());
                batch.setLiveLng(b.getLongitude());
                return;
            }
        }
        RouteStop last = stops.get(stops.size() - 1);
        batch.setLiveLat(last.getLatitude());
        batch.setLiveLng(last.getLongitude());
    }

    @Transactional
    public synchronized Map<String, Object> spawnManualWave() {
        int idx = waveCursor.getAndIncrement();
        int nowMin = simMinute.get();
        List<DeliveryWindow> wins = windowRepository.findByCampusIdAndActiveTrueOrderByStartMinuteOffsetAsc("CAMPUS-KLU");
        DeliveryWindow targetWin = wins.stream()
                .filter(w -> w.getEndMinuteOffset() >= nowMin + 24)
                .findFirst()
                .orElse(wins.get(wins.size() - 1));

        List<String> gates = List.of("GATE-KL-MAIN", "GATE-KL-NORTH", "GATE-KL-GIRLS", "GATE-KL-SOUTH");
        String gateId = gates.get(idx % gates.size());
        List<Student> students = studentRepository.findAll();
        List<Restaurant> rests = restaurantRepository.findAll();

        for (int k = 0; k < 3; k++) {
            Student s = students.get((idx * 3 + k) % students.size());
            Restaurant r = rests.get((idx * 2 + k) % rests.size());
            List<MenuItemEntity> items = menuItemRepository.findByRestaurantId(r.getId());
            if (items.isEmpty()) continue;
            MenuItemEntity item = items.get(0);
            String reqId = "WAVE-" + idx + "-" + k + "-" + System.currentTimeMillis();
            demoSeeder.placeDemoOrder(reqId, s.getId(), s.getName(), r.getId(), item.getId(), item.getName(),
                    item.getPriceInr(), gateId, targetWin.getId(), nowMin);
        }
        orchestratorService.runOptimization("auto", null, null);
        lastEventMessage = String.format("[%s] Spawned 3-order campus wave for %s (%s).",
                formatMin(nowMin), gateId, targetWin.getLabel());
        return getState();
    }

    @Transactional
    public synchronized Map<String, Object> injectKitchenDelay() {
        List<CustomerOrder> planned = orderRepository.findByDeliveryModeOrderByCreatedAtAsc("GATE_WINDOW").stream()
                .filter(o -> "BATCH_ASSIGNED".equals(o.getStatus()) || "PLACED".equals(o.getStatus()))
                .toList();
        if (!planned.isEmpty()) {
            CustomerOrder target = planned.get(planned.size() - 1);
            target.setPrepTimeMinutes(target.getPrepTimeMinutes() + 16);
            orderRepository.save(target);
            orchestratorService.runOptimization("auto", null, null);
            lastEventMessage = String.format("[%s] +16m kitchen delay injected at %s (%s's order) — VRPTW re-evaluated batches!",
                    formatMin(simMinute.get()), target.getRestaurantName(), target.getStudentName());
        }
        return getState();
    }

    @Transactional
    public synchronized Map<String, Object> resetContinuousDemo() {
        simMinute.set(0);
        tickCounter.set(0);
        waveCursor.set(0);
        sentHeadToGateBatches.clear();
        demoSeeder.seedKlUniversityFourStudentScenario();
        lastEventMessage = "[8:00 PM] Reset to Gate-Permitted Campus anchor wave (Rohith, Mobina, Sneha, Meghana) + streaming ready.";
        return getState();
    }

    public Map<String, Object> start() {
        running.set(true);
        return getState();
    }

    public Map<String, Object> pause() {
        running.set(false);
        return getState();
    }

    public Map<String, Object> setSpeed(int newSpeed) {
        speed.set(Math.max(1, Math.min(5, newSpeed)));
        return getState();
    }

    public Map<String, Object> getState() {
        int m = simMinute.get();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("running", running.get());
        out.put("simMinute", m);
        out.put("simTimeStr", formatMin(m));
        out.put("speed", speed.get());
        out.put("ticks", tickCounter.get());
        out.put("lastEventMessage", lastEventMessage);
        out.put("totalOrders", orderRepository.count());
        out.put("totalBatches", batchRepository.count());
        return out;
    }

    public int getCurrentSimMinute() {
        return simMinute.get();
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
}
