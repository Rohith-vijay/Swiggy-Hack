package com.swiggy.gatewindows.windows;

import com.swiggy.gatewindows.campus.CampusGate;
import com.swiggy.gatewindows.campus.CampusGateRepository;
import com.swiggy.gatewindows.huddle.HuddleChatMessage;
import com.swiggy.gatewindows.huddle.HuddleChatMessageRepository;
import com.swiggy.gatewindows.orders.CustomerOrder;
import com.swiggy.gatewindows.orders.CustomerOrderRepository;
import com.swiggy.gatewindows.orders.OrderItemEntity;
import com.swiggy.gatewindows.orders.Student;
import com.swiggy.gatewindows.orders.StudentRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
@Transactional
public class StudentGateWindowService {

    public static final int MAX_INDIVIDUAL_ITEMS = 15;
    private static final Duration JOIN_TIMEOUT = Duration.ofMinutes(5);

    private final StudentGateWindowRepository gateWindowRepository;
    private final DeliveryWindowRepository deliveryWindowRepository;
    private final WindowCapacityRepository capacityRepository;
    private final CampusGateRepository gateRepository;
    private final CustomerOrderRepository orderRepository;
    private final StudentRepository studentRepository;
    private final HuddleChatMessageRepository chatRepository;

    public StudentGateWindowService(
            StudentGateWindowRepository gateWindowRepository,
            DeliveryWindowRepository deliveryWindowRepository,
            WindowCapacityRepository capacityRepository,
            CampusGateRepository gateRepository,
            CustomerOrderRepository orderRepository,
            StudentRepository studentRepository,
            HuddleChatMessageRepository chatRepository
    ) {
        this.gateWindowRepository = gateWindowRepository;
        this.deliveryWindowRepository = deliveryWindowRepository;
        this.capacityRepository = capacityRepository;
        this.gateRepository = gateRepository;
        this.orderRepository = orderRepository;
        this.studentRepository = studentRepository;
        this.chatRepository = chatRepository;
    }

    public void ensureSeededDefaults() {
        if (gateWindowRepository.count() > 0) {
            return;
        }
        List<CampusGate> gates = gateRepository.findByCampusIdAndActiveTrue("CAMPUS-KLU");
        List<DeliveryWindow> windows = deliveryWindowRepository.findByCampusIdAndActiveTrueOrderByStartMinuteOffsetAsc("CAMPUS-KLU");
        if (gates.isEmpty() || windows.isEmpty()) {
            return;
        }
        createSeededIfPresent("SGW-MAIN-2030", "Main Archway Dinner Window", "GATE-KL-MAIN", "WIN-2030-2045",
                "STU-ROHITH", "Rohith", List.of("STU-ROHITH", "STU-MOBINA", "STU-SNEHA", "STU-MEGHANA"));
        createSeededIfPresent("SGW-NORTH-2045", "Hostel North Evening Slot", "GATE-KL-NORTH", "WIN-2045-2100",
                "STU-KARTHIK", "Karthik", List.of("STU-KARTHIK", "STU-VIKRAM"));
        createSeededIfPresent("SGW-GIRLS-2100", "Ladies Hostel Pre-Curfew Window", "GATE-KL-GIRLS", "WIN-2100-2115",
                "STU-ANANYA", "Ananya", List.of("STU-ANANYA", "STU-PRIYA"));
        createSeededIfPresent("SGW-SOUTH-2115", "South Academic Late Snack Slot", "GATE-KL-SOUTH", "WIN-2115-2130",
                "STU-HARSHA", "Harsha", List.of("STU-HARSHA", "STU-NIHARIKA"));
    }

    private void createSeededIfPresent(String id, String title, String gateId, String windowId,
                                       String creatorId, String creatorName, List<String> initialParticipants) {
        CampusGate gate = gateRepository.findById(gateId).orElse(null);
        DeliveryWindow win = deliveryWindowRepository.findById(windowId).orElse(null);
        if (gate == null || win == null) return;

        StudentGateWindow w = new StudentGateWindow();
        w.setId(id);
        w.setTitle(title);
        w.setCampusId(gate.getCampusId());
        w.setGateId(gate.getId());
        w.setGateName(gate.getName());
        w.setWindowId(win.getId());
        w.setWindowLabel(win.getLabel());
        w.setStartMinuteOffset(win.getStartMinuteOffset());
        w.setEndMinuteOffset(win.getEndMinuteOffset());
        w.setCutoffMinuteOffset(win.getCutoffMinuteOffset());
        w.setMaxItemCapacity(MAX_INDIVIDUAL_ITEMS);
        w.setChatGroupId("GWCHAT-" + id);
        w.setCreatedByStudentId(creatorId);
        w.setCreatedByStudentName(creatorName);
        w.setParticipantIdsCsv(String.join(",", initialParticipants));
        w.setSeededDefault(true);
        w.setStatus("OPEN");
        gateWindowRepository.save(w);

        if (chatRepository.findByHostelGroupIdOrderByCreatedAtAsc(w.getChatGroupId()).isEmpty()) {
            postSystemOrBot(w.getChatGroupId(), "Huddle Bot", "BOT", "WINDOW_OPENED",
                    String.format("%s is open for %s (%s). Max capacity: %d individual food items. Browse restaurants and add items to your personal cart!",
                            w.getTitle(), w.getGateName(), w.getWindowLabel(), MAX_INDIVIDUAL_ITEMS),
                    "Window Chat");
        }
    }

    public List<Map<String, Object>> listWindows() {
        ensureSeededDefaults();
        terminateUnjoinedWindows();
        List<StudentGateWindow> windows = gateWindowRepository.findAllByOrderByStartMinuteOffsetAscCreatedAtAsc();
        List<CustomerOrder> allGateOrders = orderRepository.findByDeliveryModeOrderByCreatedAtAsc("GATE_WINDOW");
        Map<String, Student> studentMap = new HashMap<>();
        studentRepository.findAll().forEach(s -> studentMap.put(s.getId(), s));

        List<Map<String, Object>> out = new ArrayList<>();
        for (StudentGateWindow w : windows) {
            out.add(toWindowDto(w, allGateOrders, studentMap));
        }
        return out;
    }

    public Map<String, Object> getWindowDetail(String id) {
        ensureSeededDefaults();
        StudentGateWindow w = requireWindow(id);
        terminateIfExpiredAndUnjoined(w);
        List<CustomerOrder> allGateOrders = orderRepository.findByDeliveryModeOrderByCreatedAtAsc("GATE_WINDOW");
        Map<String, Student> studentMap = new HashMap<>();
        studentRepository.findAll().forEach(s -> studentMap.put(s.getId(), s));

        Map<String, Object> dto = toWindowDto(w, allGateOrders, studentMap);
        List<HuddleChatMessage> messages = chatRepository.findByHostelGroupIdOrderByCreatedAtAsc(w.getChatGroupId());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("window", dto);
        out.put("chatMessages", messages);
        return out;
    }

    public Map<String, Object> createWindow(String gateId, String windowId, Integer startMinuteOffset,
                                            String title, String studentId, String studentName) {
        ensureSeededDefaults();
        String resolvedStudentId = studentId != null && !studentId.isBlank() ? studentId : "STU-ROHITH";
        assertStudentCanJoinWindow(resolvedStudentId, null);
        CampusGate gate = gateRepository.findById(gateId)
                .orElseThrow(() -> new IllegalArgumentException("Campus gate not found: " + gateId));

        DeliveryWindow deliveryWindow = resolveOrCreateDeliveryWindow(gate.getCampusId(), windowId, startMinuteOffset);
        Student student = studentId != null ? studentRepository.findById(studentId).orElse(null) : null;
        resolvedStudentId = student != null ? student.getId() : resolvedStudentId;
        String resolvedStudentName = student != null ? student.getName() : (studentName != null && !studentName.isBlank() ? studentName : "Rohith");

        String id = "SGW-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String resolvedTitle = (title != null && !title.isBlank())
                ? title.trim()
                : gate.getName() + " • " + deliveryWindow.getLabel();

        StudentGateWindow w = new StudentGateWindow();
        w.setId(id);
        w.setTitle(resolvedTitle);
        w.setCampusId(gate.getCampusId());
        w.setGateId(gate.getId());
        w.setGateName(gate.getName());
        w.setWindowId(deliveryWindow.getId());
        w.setWindowLabel(deliveryWindow.getLabel());
        w.setStartMinuteOffset(deliveryWindow.getStartMinuteOffset());
        w.setEndMinuteOffset(deliveryWindow.getEndMinuteOffset());
        w.setCutoffMinuteOffset(deliveryWindow.getCutoffMinuteOffset());
        w.setMaxItemCapacity(MAX_INDIVIDUAL_ITEMS);
        w.setChatGroupId("GWCHAT-" + id);
        w.setCreatedByStudentId(resolvedStudentId);
        w.setCreatedByStudentName(resolvedStudentName);
        w.setParticipantIdsCsv(resolvedStudentId);
        w.setSeededDefault(false);
        w.setStatus("OPEN");
        gateWindowRepository.save(w);

        postSystemOrBot(w.getChatGroupId(), "Huddle Bot", "BOT", "WINDOW_CREATED",
                String.format("%s created a new Gate Window at %s for %s. Max capacity: %d individual food items. Share this window or start ordering!",
                        resolvedStudentName, gate.getName(), deliveryWindow.getLabel(), MAX_INDIVIDUAL_ITEMS),
                "New Window");

        return getWindowDetail(id);
    }

    @Scheduled(fixedDelay = 10_000)
    public void terminateUnjoinedWindows() {
        Instant cutoff = Instant.now().minus(JOIN_TIMEOUT);
        List<StudentGateWindow> expiredWindows =
                gateWindowRepository.findAllBySeededDefaultFalseAndStatusAndCreatedAtBefore("OPEN", cutoff);
        for (StudentGateWindow window : expiredWindows) {
            terminateIfExpiredAndUnjoined(window);
        }
    }

    @Transactional(noRollbackFor = IllegalStateException.class)
    public Map<String, Object> joinWindow(String windowRoomId, String studentId, String studentName) {
        ensureSeededDefaults();
        StudentGateWindow w = requireWindow(windowRoomId);
        terminateIfExpiredAndUnjoined(w);
        if ("TERMINATED".equals(w.getStatus())) {
            throw new IllegalStateException("This gate window was terminated because no one joined within 5 minutes.");
        }
        Student student = studentId != null ? studentRepository.findById(studentId).orElse(null) : null;
        String resolvedStudentId = student != null ? student.getId() : (studentId != null && !studentId.isBlank() ? studentId : "STU-ROHITH");
        String resolvedStudentName = student != null ? student.getName() : (studentName != null && !studentName.isBlank() ? studentName : "Student");
        assertStudentCanJoinWindow(resolvedStudentId, w);

        List<CustomerOrder> matchingOrders = ordersForWindow(w, orderRepository.findByDeliveryModeOrderByCreatedAtAsc("GATE_WINDOW"));
        int currentItems = countOrderItems(matchingOrders);
        int maxCap = w.getMaxItemCapacity() > 0 ? w.getMaxItemCapacity() : MAX_INDIVIDUAL_ITEMS;

        Set<String> participants = parseParticipantIds(w, matchingOrders);
        boolean alreadyMember = participants.contains(resolvedStudentId);
        if (!alreadyMember && participants.size() >= maxCap) {
            throw new IllegalStateException("This gate window has reached its participant limit (" + participants.size() + "/" + maxCap + " students).");
        }
        if (!alreadyMember && currentItems >= maxCap) {
            throw new IllegalStateException("This gate window is full (" + currentItems + "/" + maxCap + " individual food items).");
        }

        if (!parseCsvSet(w.getParticipantIdsCsv()).contains(resolvedStudentId)) {
            Set<String> csvSet = parseCsvSet(w.getParticipantIdsCsv());
            csvSet.add(resolvedStudentId);
            w.setParticipantIdsCsv(String.join(",", csvSet));
            gateWindowRepository.save(w);

            if (!alreadyMember) {
                postSystemOrBot(w.getChatGroupId(), "System", "SYSTEM", "MEMBER_JOINED",
                        resolvedStudentName + " joined the gate window.", null);
            }
        }
        return getWindowDetail(windowRoomId);
    }

    public void assertStudentCanJoinWindow(String studentId, StudentGateWindow targetWindow) {
        if (studentId == null || studentId.isBlank()) {
            return;
        }

        List<CustomerOrder> allGateOrders = orderRepository.findByDeliveryModeOrderByCreatedAtAsc("GATE_WINDOW");
        for (StudentGateWindow existingWindow : gateWindowRepository.findAll()) {
            if (existingWindow.getId().equals(targetWindow != null ? targetWindow.getId() : null)
                    || "TERMINATED".equals(existingWindow.getStatus())) {
                continue;
            }
            if (parseParticipantIds(existingWindow, ordersForWindow(existingWindow, allGateOrders)).contains(studentId)) {
                throw new IllegalStateException("You can join only one gate window at a time. You are already in "
                        + existingWindow.getTitle() + ".");
            }
        }
    }

    public Map<String, Object> getChat(String windowRoomId) {
        StudentGateWindow w = requireWindow(windowRoomId);
        List<HuddleChatMessage> messages = chatRepository.findByHostelGroupIdOrderByCreatedAtAsc(w.getChatGroupId());
        return Map.of(
                "windowId", w.getId(),
                "chatGroupId", w.getChatGroupId(),
                "messages", messages
        );
    }

    public Map<String, Object> postChat(String windowRoomId, String studentId, String studentName, String text) {
        StudentGateWindow w = requireWindow(windowRoomId);
        if (text == null || text.isBlank()) {
            return getWindowDetail(windowRoomId);
        }
        Student student = studentId != null ? studentRepository.findById(studentId).orElse(null) : null;
        String resolvedName = student != null ? student.getName() : (studentName != null && !studentName.isBlank() ? studentName : "Student");
        String trimmed = text.trim();

        postSystemOrBot(w.getChatGroupId(), resolvedName, "STUDENT", "CHAT", trimmed, null);

        String lower = trimmed.toLowerCase();
        if (lower.equals("/status") || lower.contains("how many items") || lower.contains("capacity") || lower.contains("items left")) {
            List<CustomerOrder> orders = ordersForWindow(w, orderRepository.findByDeliveryModeOrderByCreatedAtAsc("GATE_WINDOW"));
            int itemCount = countOrderItems(orders);
            int maxCap = w.getMaxItemCapacity() > 0 ? w.getMaxItemCapacity() : MAX_INDIVIDUAL_ITEMS;
            Set<String> participantIds = parseParticipantIds(w, orders);
            postSystemOrBot(w.getChatGroupId(), "Huddle Bot", "BOT", "STATUS",
                    String.format("%s (%s): %d participant(s), %d/%d individual food items ordered (%d slot(s) remaining).",
                            w.getGateName(), w.getWindowLabel(), participantIds.size(), itemCount, maxCap, Math.max(0, maxCap - itemCount)),
                    itemCount >= maxCap ? "Window Full" : "Open");
        }

        return getWindowDetail(windowRoomId);
    }

    public static List<CustomerOrder> ordersForWindow(StudentGateWindow w, List<CustomerOrder> allGateOrders) {
        List<CustomerOrder> list = new ArrayList<>();
        for (CustomerOrder o : allGateOrders) {
            if (w.getId().equals(o.getGateWindowId())) {
                list.add(o);
            } else if (o.getGateWindowId() == null && w.isSeededDefault()
                    && w.getGateId().equals(o.getGateId())
                    && w.getWindowId().equals(o.getWindowId())) {
                list.add(o);
            }
        }
        return list;
    }

    public static int countOrderItems(List<CustomerOrder> orders) {
        int total = 0;
        for (CustomerOrder o : orders) {
            if (o.getItems() != null && !o.getItems().isEmpty()) {
                for (OrderItemEntity item : o.getItems()) {
                    total += item.getQuantity();
                }
            } else {
                total += 1;
            }
        }
        return total;
    }

    private DeliveryWindow resolveOrCreateDeliveryWindow(String campusId, String windowId, Integer startMinuteOffset) {
        if (windowId != null && !windowId.isBlank()) {
            Optional<DeliveryWindow> existing = deliveryWindowRepository.findById(windowId);
            if (existing.isPresent()) {
                return existing.get();
            }
        }
        int start = startMinuteOffset != null ? startMinuteOffset : 60;
        start = Math.floorDiv(start, 15) * 15;
        int end = start + 15;
        int cutoff = start - 10;

        int targetStart = start;
        Optional<DeliveryWindow> byOffset = deliveryWindowRepository
                .findByCampusIdAndActiveTrueOrderByStartMinuteOffsetAsc(campusId).stream()
                .filter(dw -> dw.getStartMinuteOffset() == targetStart)
                .findFirst();
        if (byOffset.isPresent()) {
            return byOffset.get();
        }

        String label = formatClock(start) + "–" + formatClock(end);
        String newWinId = "WIN-" + formatCompact24(start) + "-" + formatCompact24(end);
        DeliveryWindow dw = deliveryWindowRepository.findById(newWinId).orElseGet(() -> {
            DeliveryWindow created = new DeliveryWindow(newWinId, campusId, label, targetStart, end, cutoff);
            return deliveryWindowRepository.save(created);
        });

        List<CampusGate> gates = gateRepository.findByCampusIdAndActiveTrue(campusId);
        for (CampusGate g : gates) {
            String capId = g.getId() + "_" + dw.getId();
            if (!capacityRepository.existsById(capId)) {
                capacityRepository.save(new WindowCapacity(capId, g.getId(), dw.getId(), 20, 5, 0));
            }
        }
        return dw;
    }

    private Map<String, Object> toWindowDto(StudentGateWindow w, List<CustomerOrder> allGateOrders, Map<String, Student> studentMap) {
        List<CustomerOrder> matchingOrders = ordersForWindow(w, allGateOrders);
        int currentItems = countOrderItems(matchingOrders);
        int maxCap = w.getMaxItemCapacity() > 0 ? w.getMaxItemCapacity() : MAX_INDIVIDUAL_ITEMS;
        int remaining = Math.max(0, maxCap - currentItems);

        Map<String, Integer> itemsByStudent = new LinkedHashMap<>();
        Map<String, Integer> ordersByStudent = new LinkedHashMap<>();
        Map<String, String> namesByStudent = new LinkedHashMap<>();

        for (CustomerOrder o : matchingOrders) {
            int qty = (o.getItems() != null && !o.getItems().isEmpty())
                    ? o.getItems().stream().mapToInt(OrderItemEntity::getQuantity).sum() : 1;
            itemsByStudent.merge(o.getStudentId(), qty, Integer::sum);
            ordersByStudent.merge(o.getStudentId(), 1, Integer::sum);
            namesByStudent.putIfAbsent(o.getStudentId(), o.getStudentName());
        }

        Set<String> allParticipantIds = parseParticipantIds(w, matchingOrders);
        int remainingParticipantCapacity = Math.max(0, maxCap - allParticipantIds.size());
        List<Map<String, Object>> participants = new ArrayList<>();
        for (String pid : allParticipantIds) {
            Student s = studentMap.get(pid);
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("id", pid);
            p.put("name", s != null ? s.getName() : namesByStudent.getOrDefault(pid, pid));
            p.put("hostelBlock", s != null ? s.getHostelBlock() : "Campus Hostel");
            p.put("itemCount", itemsByStudent.getOrDefault(pid, 0));
            p.put("orderCount", ordersByStudent.getOrDefault(pid, 0));
            participants.add(p);
        }

        List<Map<String, Object>> orderSummaries = new ArrayList<>();
        for (CustomerOrder o : matchingOrders) {
            Map<String, Object> om = new LinkedHashMap<>();
            om.put("id", o.getId());
            om.put("studentId", o.getStudentId());
            om.put("studentName", o.getStudentName());
            om.put("restaurantId", o.getRestaurantId());
            om.put("restaurantName", o.getRestaurantName());
            om.put("status", o.getStatus());
            om.put("totalPayableInr", o.getTotalPayableInr());
            om.put("deliveryFeeInr", o.getDeliveryFeeInr());
            om.put("studentDiscountInr", o.getStudentDiscountInr());
            om.put("batchId", o.getBatchId());
            om.put("windowLabel", o.getWindowLabel());
            om.put("gateName", o.getGateName());
            om.put("itemCount", (o.getItems() != null && !o.getItems().isEmpty())
                    ? o.getItems().stream().mapToInt(OrderItemEntity::getQuantity).sum() : 1);
            om.put("items", o.getItems());
            orderSummaries.add(om);
        }

        int chatMessageCount = chatRepository.findByHostelGroupIdOrderByCreatedAtAsc(w.getChatGroupId()).size();

        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", w.getId());
        dto.put("title", w.getTitle());
        dto.put("campusId", w.getCampusId());
        dto.put("gateId", w.getGateId());
        dto.put("gateName", w.getGateName());
        dto.put("windowId", w.getWindowId());
        dto.put("windowLabel", w.getWindowLabel());
        dto.put("startMinuteOffset", w.getStartMinuteOffset());
        dto.put("endMinuteOffset", w.getEndMinuteOffset());
        dto.put("cutoffMinuteOffset", w.getCutoffMinuteOffset());
        dto.put("maxItemCapacity", maxCap);
        dto.put("currentItemCount", currentItems);
        dto.put("remainingItemCapacity", remaining);
        dto.put("participants", participants);
        dto.put("participantCount", participants.size());
        dto.put("remainingParticipantCapacity", remainingParticipantCapacity);
        dto.put("orders", orderSummaries);
        dto.put("chatGroupId", w.getChatGroupId());
        dto.put("chatMessageCount", chatMessageCount);
        dto.put("createdByStudentId", w.getCreatedByStudentId());
        dto.put("createdByStudentName", w.getCreatedByStudentName());
        dto.put("status", "TERMINATED".equals(w.getStatus())
                ? w.getStatus()
                : remaining == 0 || remainingParticipantCapacity == 0 ? "FULL" : w.getStatus());
        dto.put("createdAt", w.getCreatedAt());
        return dto;
    }

    private Set<String> parseParticipantIds(StudentGateWindow w, List<CustomerOrder> matchingOrders) {
        Set<String> set = parseCsvSet(w.getParticipantIdsCsv());
        for (CustomerOrder o : matchingOrders) {
            if (o.getStudentId() != null && !o.getStudentId().isBlank()) {
                set.add(o.getStudentId());
            }
        }
        return set;
    }

    private void terminateIfExpiredAndUnjoined(StudentGateWindow window) {
        if (window.isSeededDefault()
                || !"OPEN".equals(window.getStatus())
                || window.getCreatedAt() == null
                || window.getCreatedAt().plus(JOIN_TIMEOUT).isAfter(Instant.now())) {
            return;
        }

        Set<String> participants = parseCsvSet(window.getParticipantIdsCsv());
        participants.remove(window.getCreatedByStudentId());
        if (!participants.isEmpty()) {
            return;
        }

        window.setStatus("TERMINATED");
        gateWindowRepository.save(window);
        postSystemOrBot(window.getChatGroupId(), "Huddle Bot", "BOT", "WINDOW_TERMINATED",
                "This gate window was terminated because no one joined within 5 minutes.", "Window Terminated");
    }

    private static Set<String> parseCsvSet(String csv) {
        Set<String> set = new LinkedHashSet<>();
        if (csv != null && !csv.isBlank()) {
            for (String part : csv.split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) set.add(trimmed);
            }
        }
        return set;
    }

    private StudentGateWindow requireWindow(String id) {
        return gateWindowRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Gate window not found: " + id));
    }

    private void postSystemOrBot(String chatGroupId, String senderName, String role, String tag, String text, String badge) {
        String id = "CHAT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        chatRepository.save(new HuddleChatMessage(id, chatGroupId, senderName, role, tag, text, badge));
    }

    private static String formatClock(int minuteOffset) {
        int total = Math.floorMod(20 * 60 + minuteOffset, 24 * 60);
        int hour = total / 60;
        int h12 = hour % 12 == 0 ? 12 : hour % 12;
        return String.format("%d:%02d %s", h12, total % 60, hour < 12 ? "AM" : "PM");
    }

    private static String formatCompact24(int minuteOffset) {
        int total = Math.floorMod(20 * 60 + minuteOffset, 24 * 60);
        return String.format("%02d%02d", total / 60, total % 60);
    }
}
