package com.swiggy.gatewindows.huddle;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.swiggy.gatewindows.campus.CampusGate;
import com.swiggy.gatewindows.campus.CampusGateRepository;
import com.swiggy.gatewindows.config.OperationalConfigController;
import com.swiggy.gatewindows.huddle.HuddleCatalogService.HuddleRestaurant;
import com.swiggy.gatewindows.huddle.HuddlePricingService.CartLine;
import com.swiggy.gatewindows.huddle.HuddlePricingService.MemberPrice;
import com.swiggy.gatewindows.huddle.HuddlePricingService.Pending;
import com.swiggy.gatewindows.huddle.HuddlePricingService.SoloCart;
import com.swiggy.gatewindows.huddle.HuddlePricingService.WindowPrice;
import com.swiggy.gatewindows.orders.MenuItemEntity;
import com.swiggy.gatewindows.orders.Student;
import com.swiggy.gatewindows.orders.StudentRepository;
import com.swiggy.gatewindows.riders.GateNotification;
import com.swiggy.gatewindows.riders.GateNotificationRepository;
import com.swiggy.gatewindows.riders.SimulatedRider;
import com.swiggy.gatewindows.riders.SimulatedRiderRepository;
import com.swiggy.gatewindows.simulation.ContinuousSimulationService;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Window lifecycle:
 * OPEN → CUTOFF → OPTIMISED → ORDERED → DISPATCHED → DELIVERED, with FALLBACK (pool too small)
 * and MISSED → CREDITED (arrived after the window).
 * Times are minute offsets from 8:00 PM, the same base the optimiser uses.
 */
@Service
@Transactional
public class HuddleService {

    public static final String DEFAULT_HOSTEL_GROUP = "HOSTEL-GEM-G2";
    public static final String PRIMARY_POOL_ID = "HUD-GATE2-2100";
    private static final String CHAT_GATE_ID = "GATE-KL-MAIN";
    private static final int DEFAULT_WINDOW_START = 60; // 9:00 PM
    private static final Pattern TIME_SUFFIX =
            Pattern.compile("(?i)(?:^|\\s)(\\d{1,2})(?::(\\d{2}))?\\s*(pm|am)?\\s*$");
    private static final SecureRandom SECRET_RANDOM = new SecureRandom();

    private final HuddlePoolRepository poolRepository;
    private final HuddleOrderLineRepository lineRepository;
    private final HuddlePaymentRepository paymentRepository;
    private final FloorRunnerAssignmentRepository runnerRepository;
    private final GateHandoverRepository handoverRepository;
    private final MessRatingRepository messRatingRepository;
    private final WindowCreditRepository creditRepository;
    private final HuddleChatMessageRepository chatRepository;
    private final CampusGateRepository gateRepository;
    private final StudentRepository studentRepository;
    private final SimulatedRiderRepository riderRepository;
    private final GateNotificationRepository notificationRepository;
    private final OperationalConfigController configController;
    private final HuddlePricingService pricingService;
    private final HuddleMenuMatcher menuMatcher;
    private final HuddleChatInterpreter interpreter;
    private final HuddleCatalogService catalog;
    private final ContinuousSimulationService simulationService;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String optimizerBaseUrl;
    private final String hostVpa;
    private final String hostName;

    public HuddleService(
            HuddlePoolRepository poolRepository,
            HuddleOrderLineRepository lineRepository,
            HuddlePaymentRepository paymentRepository,
            FloorRunnerAssignmentRepository runnerRepository,
            GateHandoverRepository handoverRepository,
            MessRatingRepository messRatingRepository,
            WindowCreditRepository creditRepository,
            HuddleChatMessageRepository chatRepository,
            CampusGateRepository gateRepository,
            StudentRepository studentRepository,
            SimulatedRiderRepository riderRepository,
            GateNotificationRepository notificationRepository,
            OperationalConfigController configController,
            HuddlePricingService pricingService,
            HuddleMenuMatcher menuMatcher,
            HuddleChatInterpreter interpreter,
            HuddleCatalogService catalog,
            @Lazy ContinuousSimulationService simulationService,
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${gatewindows.optimizer.base-url:http://localhost:8001}") String optimizerBaseUrl,
            @Value("${gatewindows.huddle.host-vpa:demo-host@invalid}") String hostVpa,
            @Value("${gatewindows.huddle.host-name:Demo Host}") String hostName
    ) {
        this.poolRepository = poolRepository;
        this.lineRepository = lineRepository;
        this.paymentRepository = paymentRepository;
        this.runnerRepository = runnerRepository;
        this.handoverRepository = handoverRepository;
        this.messRatingRepository = messRatingRepository;
        this.creditRepository = creditRepository;
        this.chatRepository = chatRepository;
        this.gateRepository = gateRepository;
        this.studentRepository = studentRepository;
        this.riderRepository = riderRepository;
        this.notificationRepository = notificationRepository;
        this.configController = configController;
        this.pricingService = pricingService;
        this.menuMatcher = menuMatcher;
        this.interpreter = interpreter;
        this.catalog = catalog;
        this.simulationService = simulationService;
        this.restClient = restClientBuilder.build();
        this.objectMapper = objectMapper;
        this.optimizerBaseUrl = optimizerBaseUrl;
        this.hostVpa = hostVpa;
        this.hostName = hostName;
    }

    @PostConstruct
    public void ensureSeeded() {
        if (chatRepository.count() == 0 && poolRepository.count() == 0) {
            welcomeMessage();
        }
    }

    public Map<String, Object> resetForDemo(boolean pauseAutoClock) {
        if (pauseAutoClock && simulationService != null) {
            simulationService.pause();
        }
        creditRepository.deleteAll();
        runnerRepository.deleteAll();
        handoverRepository.deleteAll();
        paymentRepository.deleteAll();
        lineRepository.deleteAll();
        poolRepository.deleteAll();
        messRatingRepository.deleteAll();
        chatRepository.deleteAll();
        welcomeMessage();
        return getState();
    }

    private void welcomeMessage() {
        addChat("Huddle Bot", "BOT", "/welcome",
                "It's 6:30 PM in Block A. Chat as usual. If the mess dinner gets rated low, or someone asks "
                        + "\"anyone up for biryani at 9?\", I'll open a shared delivery window. "
                        + "Ask me \"what's in the mess?\" or \"how much do I pay?\" any time.",
                null);
    }

    // ---- mess signal -------------------------------------------------------------------------

    public List<String> messMenu() {
        return List.of("Yellow dal tadka and steamed rice", "Aloo gobi with 3 phulkas", "Curd and papad");
    }

    public Map<String, Object> postMessMenuCommand(String senderName) {
        return postMessMenu(senderName, "/menu");
    }

    private Map<String, Object> postMessMenu(String senderName, String chatText) {
        addChat(senderName, "STUDENT", "/menu", chatText, null);
        addChat("Huddle Bot", "BOT", "/menu",
                "Tonight's mess dinner:\n• " + String.join("\n• ", messMenu())
                        + "\nWhat did you think? Say it in your own words or give it x/5.",
                "Sample menu");
        return getState();
    }

    public Map<String, Object> submitMessRating(String memberName, int score, String comment) {
        return recordRating(memberName, score, comment,
                "/rate " + score + (comment != null && !comment.isBlank() ? " " + comment : ""), "");
    }

    private Map<String, Object> recordRating(String memberName, int score, String comment, String chatText, String note) {
        if (score < 1 || score > 5) {
            throw new IllegalArgumentException("Rating must be between 1 and 5.");
        }
        // One vote per student; voting again replaces the earlier score.
        messRatingRepository.deleteAll(ratings().stream()
                .filter(r -> r.getMemberName().equals(memberName)).toList());
        messRatingRepository.save(new MessRating(newId("RAT"), DEFAULT_HOSTEL_GROUP, memberName, score, comment));
        addChat(memberName, "STUDENT", "/rate " + score, chatText, null);

        List<MessRating> all = ratings();
        double avg = average(all);
        var cfg = configController.current();
        HuddlePool pool = poolRepository.findById(PRIMARY_POOL_ID).orElse(null);
        if (pool != null) {
            pool.setExpectedJoinsForecast(pricingService.forecastJoinsFromMessRating(avg));
            poolRepository.save(pool);
        } else if (all.size() >= cfg.messMinVotes && avg <= cfg.messAutoOpenThreshold) {
            pool = createWindowPool(PRIMARY_POOL_ID, CHAT_GATE_ID, DEFAULT_WINDOW_START, "MESS_GAP", null, avg, false);
            addChat("Huddle Bot", "BOT", "AUTO_WINDOW",
                    note + String.format("Mess dinner averages %.1f/5 from %d votes. I opened a %s window at %s with %s. "
                                    + "Just tell me what you want; orders close %s.",
                            avg, all.size(), pool.getWindowLabel(), pool.getGateName(), pool.getPrimaryRestaurantName(),
                            clock(pool.getCutoffMinuteOffset())),
                    "Opened by mess rating");
        } else if (all.size() < cfg.messMinVotes) {
            addChat("Huddle Bot", "BOT", "VOTE_COUNTED",
                    note + "Vote counted. " + (cfg.messMinVotes - all.size()) + " more vote needed before a window can open.", null);
        }
        return getState();
    }

    // ---- opening windows ---------------------------------------------------------------------

    public Map<String, Object> openManualHuddle(String senderName, String request) {
        return openWindow(senderName, request, ("/huddle " + request).trim());
    }

    private Map<String, Object> openWindow(String senderName, String request, String chatText) {
        addChat(senderName, "STUDENT", "/huddle", chatText, null);
        String food = request == null ? "" : request.trim();
        int start = DEFAULT_WINDOW_START;
        Matcher m = TIME_SUFFIX.matcher(food);
        if (m.find()) {
            int hour = Integer.parseInt(m.group(1));
            int minute = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
            if (hour < 12 && !"am".equalsIgnoreCase(m.group(3))) hour += 12;
            int offset = hour * 60 + minute - 20 * 60;
            offset = Math.floorDiv(offset, 15) * 15;
            if (hour > 23 || minute > 59 || offset < -30 || offset > 195) {
                addChat("Huddle Bot", "BOT", "/huddle", "Pick a window between 7:30 PM and 11:15 PM, for example /huddle biryani 9pm.", null);
                return getState();
            }
            start = offset;
            food = food.substring(0, m.start()).trim();
        }

        int startMinute = start;
        Optional<HuddlePool> existing = poolRepository.findAllByOrderByCreatedAtAsc().stream()
                .filter(p -> "OPEN".equals(p.getStatus()) && CHAT_GATE_ID.equals(p.getGateId())
                        && p.getStartMinuteOffset() == startMinute)
                .findFirst();
        if (existing.isPresent()) {
            addChat("Huddle Bot", "BOT", "/huddle",
                    "A " + existing.get().getWindowLabel() + " window is already open here. Join that one.", null);
            return getState();
        }
        HuddlePool pool = createWindowPool(newId("HUD"), CHAT_GATE_ID, start, "MANUAL", food, 3.0, false);
        addChat("Huddle Bot", "BOT", "/huddle",
                String.format("Opened %s at %s with %s. Orders close %s; at least %d students needed.",
                        pool.getWindowLabel(), pool.getGateName(), pool.getPrimaryRestaurantName(),
                        clock(pool.getCutoffMinuteOffset()), pool.getMinPoolSize())
                        + (food.isBlank() || servesFood(pool, food) ? ""
                        : " No " + food + " place can make this window, so I picked this one."),
                null);
        return getState();
    }

    private HuddlePool createWindowPool(String poolId, String gateId, int start, String trigger,
                                        String foodHint, double messAvg, boolean sampleOnly) {
        var cfg = configController.current();
        CampusGate gate = gate(gateId);
        int end = start + cfg.windowDurationMinutes;
        int cutoff = start - cfg.cutoffLeadMinutes;

        List<HuddleRestaurant> shortlist = sampleOnly ? List.of() : catalog.liveShortlist(poolId, gate, end - cutoff);
        String source = shortlist.isEmpty() ? HuddleCatalogService.SAMPLE : HuddleCatalogService.LIVE;
        if (shortlist.isEmpty()) {
            shortlist = catalog.sampleShortlist(gate, end - cutoff);
        }
        if (shortlist.isEmpty()) {
            throw new IllegalStateException("No restaurant can reach this window in time.");
        }
        HuddleRestaurant primary = pickRestaurant(shortlist, foodHint, source);

        HuddlePool p = new HuddlePool();
        p.setId(poolId);
        p.setHostelGroupId(DEFAULT_HOSTEL_GROUP);
        p.setWindowId(poolId);
        p.setGateId(gate.getId());
        p.setGateName(CHAT_GATE_ID.equals(gate.getId()) ? "Gate 2" : gate.getName());
        p.setWindowLabel(clock(start) + "–" + clock(end));
        p.setStartMinuteOffset(start);
        p.setEndMinuteOffset(end);
        p.setCutoffMinuteOffset(cutoff);
        p.setMinPoolSize(cfg.minPoolSize);
        p.setStatus("OPEN");
        p.setStatusTrail("OPEN");
        p.setTriggerSource(trigger);
        p.setPrimaryRestaurantId(primary.id());
        p.setPrimaryRestaurantName(primary.name());
        p.setPerMemberFeeInr(pricingService.fee(1, List.of(1)));
        p.setExpectedJoinsForecast(pricingService.forecastJoinsFromMessRating(messAvg));
        p.setDryRun(true);
        p.setPromisedCreditInr(cfg.missedCreditInr);
        p.setDataSource(source);
        return poolRepository.save(p);
    }

    private HuddleRestaurant pickRestaurant(List<HuddleRestaurant> shortlist, String hint, String source) {
        if (hint != null && !hint.isBlank()) {
            String q = hint.toLowerCase();
            for (HuddleRestaurant r : shortlist) {
                if ((r.name() + " " + r.cuisineSummary()).toLowerCase().contains(q)) return r;
            }
            for (HuddleRestaurant r : shortlist) {
                if (catalog.menu(r.id(), source).stream().anyMatch(i -> i.getName().toLowerCase().contains(q))) return r;
            }
        }
        return shortlist.get(0);
    }

    public List<HuddleRestaurant> shortlist(HuddlePool pool) {
        CampusGate gate = gate(pool.getGateId());
        int available = pool.getEndMinuteOffset() - pool.getCutoffMinuteOffset();
        if (HuddleCatalogService.LIVE.equals(pool.getDataSource())) {
            return catalog.liveShortlist(pool.getId(), gate, available);
        }
        return catalog.sampleShortlist(gate, available);
    }

    public List<MenuItemEntity> menu(String poolId, String restaurantId) {
        HuddlePool pool = requirePool(poolId);
        return catalog.menu(restaurantId, pool.getDataSource());
    }

    // ---- chat --------------------------------------------------------------------------------

    public Map<String, Object> processChatCommand(String memberId, String memberName, String poolId,
                                                  String text, String restaurantIdOverride) {
        if (text == null || text.isBlank()) {
            return getState();
        }
        String trimmed = text.trim();
        String lower = trimmed.toLowerCase();
        if (lower.equals("/menu")) {
            return postMessMenuCommand(memberName);
        }
        if (lower.startsWith("/rate")) {
            String[] parts = trimmed.split("\\s+", 3);
            if (parts.length < 2 || !parts[1].matches("[1-5]")) {
                addChat("Huddle Bot", "BOT", "/rate", "Rate with a number from 1 to 5, for example /rate 2.", null);
                return getState();
            }
            return submitMessRating(memberName, Integer.parseInt(parts[1]), parts.length > 2 ? parts[2] : "");
        }
        if (lower.startsWith("/huddle")) {
            return openManualHuddle(memberName, trimmed.substring(7).trim());
        }

        HuddleChatInterpreter.Reading reading = interpreter.read(trimmed);
        if (lower.equals("/status")) {
            reading = HuddleChatInterpreter.Reading.of(HuddleChatInterpreter.Intent.STATUS);
        }
        switch (reading.intent()) {
            case RATE -> {
                return recordRating(memberName, reading.score(), trimmed, trimmed,
                        "Counted " + memberName + "'s message as " + reading.score() + "/5. ");
            }
            case MESS_MENU -> {
                return postMessMenu(memberName, trimmed);
            }
            case OPEN_WINDOW -> {
                return openWindow(memberName, reading.detail(), trimmed);
            }
            default -> {
            }
        }

        HuddlePool pool = resolveTargetPool(poolId);
        if (reading.intent() == HuddleChatInterpreter.Intent.STATUS) {
            addChat(memberName, "STUDENT", "/status", trimmed, null);
            addChat("Huddle Bot", "BOT", "/status", pool == null
                    ? "No window yet. Ask the group \"anyone up for biryani at 9?\""
                    : String.format("%s at %s: %s, %d joined. %s: %s", pool.getWindowLabel(), pool.getGateName(),
                            pool.getStatus().toLowerCase(), pool.getMemberCount(), memberName,
                            describeOwnPrice(pool, memberId)),
                    null);
            return getState();
        }
        return handleOrderTalk(pool, memberId, memberName, trimmed, reading, restaurantIdOverride);
    }

    /** Orders, "same for me", cancelling, and small talk (which gets no reply). */
    private Map<String, Object> handleOrderTalk(HuddlePool pool, String memberId, String memberName, String message,
                                                HuddleChatInterpreter.Reading reading, String restaurantIdOverride) {
        addChat(memberName, "STUDENT", "CHAT", message, null);
        String body = message.toLowerCase().startsWith("/join") ? message.substring(5).trim() : message;
        HuddleChatInterpreter.OrderText order = interpreter.order(body);
        boolean askedExplicitly = order.orderCue() || message.startsWith("/join")
                || reading.intent() != HuddleChatInterpreter.Intent.OTHER;

        if (pool == null || !"OPEN".equals(pool.getStatus())) {
            if (askedExplicitly) {
                addChat("Huddle Bot", "BOT", "NO_WINDOW", pool == null
                        ? "No window open yet. Ask the group \"anyone up for biryani at 9?\" to start one."
                        : "Orders for " + pool.getWindowLabel() + " are closed. Ask \"anyone up for rolls at 10?\" to start another.",
                        null);
            }
            return getState();
        }
        if (reading.intent() == HuddleChatInterpreter.Intent.CANCEL) {
            return cancelOrders(pool, memberId, memberName);
        }
        if (reading.intent() == HuddleChatInterpreter.Intent.JOIN || message.equalsIgnoreCase("/join")) {
            addChat("Huddle Bot", "BOT", "JOIN_PROMPT",
                    "Nice, " + memberName + ". What are you having? For example \"1 chicken biryani no raita\".", null);
            return getState();
        }
        if (reading.intent() == HuddleChatInterpreter.Intent.SAME) {
            return copyOrder(pool, memberId, memberName, reading.detail());
        }

        List<HuddleRestaurant> shortlist = shortlist(pool);
        List<MenuItemEntity> all = new ArrayList<>();
        List<MenuItemEntity> inWindow = new ArrayList<>();
        if (restaurantIdOverride != null && !restaurantIdOverride.isBlank()) {
            inWindow.addAll(catalog.menu(restaurantIdOverride, pool.getDataSource()));
            all.addAll(inWindow);
        } else {
            for (HuddleRestaurant r : shortlist) {
                List<MenuItemEntity> menu = catalog.menu(r.id(), pool.getDataSource());
                all.addAll(menu);
                if (r.id().equals(pool.getPrimaryRestaurantId()) || r.id().equals(pool.getSecondRestaurantId())) {
                    inWindow.addAll(menu);
                }
            }
        }

        Map<String, Object> disambiguation = null;
        for (String phrase : order.items()) {
            HuddleMenuMatcher.MatchResult here = menuMatcher.matchTextOrder(phrase, inWindow);
            HuddleMenuMatcher.MatchResult anywhere = menuMatcher.matchTextOrder(phrase, all);
            // Restaurants already in the window win ties.
            HuddleMenuMatcher.MatchResult matched = here.score() > 0 && here.score() >= anywhere.score() ? here : anywhere;

            if (matched.score() == 0) {
                if (askedExplicitly) {
                    addChat("Huddle Bot", "BOT", "UNMATCHED", "I couldn't find \"" + phrase
                            + "\" on the menus for this window. Pick from the menu on the right.", null);
                }
                continue;
            }
            MenuItemEntity best = "MATCHED".equals(matched.status()) ? matched.matchedItem() : matched.candidates().get(0);
            if (!askedExplicitly && !menuMatcher.namesOnly(phrase, best)) {
                continue;
            }
            if (!"MATCHED".equals(matched.status())) {
                addChat("Huddle Bot", "BOT", "AMBIGUOUS", memberName + ", which one? Tap to pick.", null);
                disambiguation = Map.of(
                        "memberId", memberId,
                        "memberName", memberName,
                        "poolId", pool.getId(),
                        "notes", matched.notes(),
                        "quantity", matched.quantity(),
                        "candidates", matched.candidates());
                continue;
            }
            addFromChat(pool, memberId, memberName, matched.matchedItem(), matched.quantity(), matched.notes());
        }
        Map<String, Object> state = getState();
        if (disambiguation != null) {
            state.put("pendingDisambiguation", disambiguation);
        }
        return state;
    }

    /** Like addMatchedItemToPool, but a third restaurant gets a friendly reply instead of an error. */
    private void addFromChat(HuddlePool pool, String memberId, String memberName, MenuItemEntity item,
                             int quantity, String notes) {
        String second = pool.getSecondRestaurantId();
        if (second != null && !item.getRestaurantId().equals(pool.getPrimaryRestaurantId())
                && !item.getRestaurantId().equals(second)) {
            addChat("Huddle Bot", "BOT", "TOO_MANY_RESTAURANTS", String.format(
                    "Sorry %s, one window takes at most 2 restaurants and this one has %s and %s. "
                            + "Ask the group \"anyone up for %s at 10?\" to open another window.",
                    memberName, pool.getPrimaryRestaurantName(), pool.getSecondRestaurantName(),
                    item.getCategory().toLowerCase()), "Two restaurant limit");
            return;
        }
        addMatchedItemToPool(pool.getId(), memberId, memberName, item, quantity, notes, true);
    }

    private Map<String, Object> copyOrder(HuddlePool pool, String memberId, String memberName, String detail) {
        List<String> words = Arrays.stream(detail.split("\\W+"))
                .filter(w -> w.length() > 2 && !Set.of("for", "here", "pls", "please", "plz").contains(w))
                .toList();
        List<HuddleOrderLine> others = new ArrayList<>(lines(pool).stream()
                .filter(l -> !l.isSimulated() && !l.getMemberId().equals(memberId)).toList());
        Collections.reverse(others);
        HuddleOrderLine source = others.stream()
                .filter(l -> {
                    String described = (l.getItemName() + " " + l.getMemberName()).toLowerCase();
                    return words.isEmpty() || words.stream().anyMatch(w -> described.contains(w) || "as".equals(w));
                })
                .findFirst().orElse(null);
        if (source == null) {
            addChat("Huddle Bot", "BOT", "NOTHING_TO_COPY", "I don't see an order to copy yet. What would you like?", null);
            return getState();
        }
        MenuItemEntity item = catalog.menu(source.getRestaurantId(), pool.getDataSource()).stream()
                .filter(i -> i.getId().equals(source.getMenuItemId()))
                .findFirst().orElseThrow();
        addFromChat(pool, memberId, memberName, item, 1, "");
        return getState();
    }

    private Map<String, Object> cancelOrders(HuddlePool pool, String memberId, String memberName) {
        List<HuddleOrderLine> mine = lines(pool).stream().filter(l -> l.getMemberId().equals(memberId)).toList();
        lineRepository.deleteAll(mine);
        lineRepository.flush();
        recalculate(pool);
        addChat("Huddle Bot", "BOT", "CANCELLED", mine.isEmpty()
                ? memberName + ", you have nothing in this window."
                : "Removed " + memberName + "'s order. " + pool.getMemberCount() + " still in.", null);
        return getState();
    }

    private boolean servesFood(HuddlePool pool, String food) {
        String q = food.toLowerCase();
        return shortlist(pool).stream()
                .filter(r -> r.id().equals(pool.getPrimaryRestaurantId()))
                .anyMatch(r -> (r.name() + " " + r.cuisineSummary()).toLowerCase().contains(q)
                        || catalog.menu(r.id(), pool.getDataSource()).stream()
                        .anyMatch(i -> i.getName().toLowerCase().contains(q)));
    }

    // ---- order lines -------------------------------------------------------------------------

    public Map<String, Object> addMatchedItemToPool(String poolId, String memberId, String memberName,
                                                    MenuItemEntity item, int quantity, String notes,
                                                    boolean postChatReply) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "add items", "OPEN");
        Student student = studentRepository.findById(memberId).orElse(null);
        if (student != null && student.getDefaultGateId() != null && !student.getDefaultGateId().equals(pool.getGateId())) {
            throw new IllegalStateException(memberName + " collects at a different gate and cannot join this window.");
        }
        HuddleRestaurant restaurant = shortlist(pool).stream()
                .filter(r -> r.id().equals(item.getRestaurantId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("That restaurant cannot reach this window."));

        boolean isSecond = !pool.getPrimaryRestaurantId().equals(restaurant.id());
        if (isSecond) {
            if (pool.getSecondRestaurantId() != null && !pool.getSecondRestaurantId().equals(restaurant.id())) {
                throw new IllegalStateException("A window takes at most 2 restaurants: "
                        + pool.getPrimaryRestaurantName() + " and " + pool.getSecondRestaurantName() + ".");
            }
            pool.setSecondRestaurantId(restaurant.id());
            pool.setSecondRestaurantName(restaurant.name());
        }

        int qty = Math.max(1, Math.min(10, quantity));
        double lineTotal = round2(item.getPriceInr() * qty);
        double already = lines(pool).stream()
                .filter(l -> l.getMemberId().equals(memberId) && l.getRestaurantId().equals(restaurant.id()))
                .mapToDouble(HuddleOrderLine::getLineTotalInr).sum();
        if (already + lineTotal > HuddleCatalogService.CART_CAP_INR) {
            throw new IllegalStateException("Swiggy limits each cart to ₹" + HuddleCatalogService.CART_CAP_INR + ".");
        }

        boolean wasLocked = priceOf(pool, lines(pool)).lockedRestaurantIds().contains(restaurant.id());
        saveLine(pool, memberId, memberName, restaurant, item, qty, notes, isSecond, false);
        recalculate(pool);
        if (restaurant.id().equals(pool.getSecondRestaurantId())) {
            releaseOtherWaitingOrders(pool);
        }

        if (postChatReply) {
            WindowPrice price = priceOf(pool, lines(pool));
            String added = String.format("%s: %d × %s from %s.", memberName, qty, item.getName(), restaurant.name());
            if (price.lockedRestaurantIds().contains(restaurant.id())) {
                Pending mine = price.pending().stream()
                        .filter(x -> x.memberId().equals(memberId) && x.restaurantId().equals(restaurant.id()))
                        .findFirst().orElseThrow();
                addChat("Huddle Bot", "BOT", "WAITING", String.format(Locale.ROOT,
                        "%s Waiting: %s needs 1 more person. %s will be at most ₹%.0f delivery + ₹%.2f platform fee. "
                                + "Nobody else's fee changes.", added, restaurant.name(),
                        price.member(memberId).isPresent() ? "Your extra" : "Your cost",
                        mine.extraDeliveryInr(), mine.platformFeeInr()), "Second restaurant not unlocked yet");
            } else {
                String unlocked = wasLocked ? restaurant.name() + " is unlocked. " : "";
                addChat("Huddle Bot", "BOT", "ADDED",
                        added + " " + unlocked + pool.getMemberCount() + " joined. " + describeOwnPrice(pool, memberId),
                        isSecond ? "Second restaurant, same window" : null);
            }
        }
        return getState();
    }

    private void releaseOtherWaitingOrders(HuddlePool pool) {
        List<HuddleOrderLine> extra = lines(pool).stream()
                .filter(l -> !l.getRestaurantId().equals(pool.getPrimaryRestaurantId())
                        && !l.getRestaurantId().equals(pool.getSecondRestaurantId()))
                .toList();
        if (extra.isEmpty()) return;
        lineRepository.deleteAll(extra);
        lineRepository.flush();
        for (HuddleOrderLine l : extra) {
            addChat("Huddle Bot", "BOT", "NOT_UNLOCKED", String.format(
                    "%s: %s unlocked first as the second restaurant, so your %s from %s is not in this window.",
                    l.getMemberName(), pool.getSecondRestaurantName(), l.getItemName(), l.getRestaurantName()),
                    "Two restaurant limit");
        }
        recalculate(pool);
    }

    private String describeOwnPrice(HuddlePool pool, String memberId) {
        MemberPrice m = priceOf(pool, lines(pool)).member(memberId).orElse(null);
        if (m == null) {
            return String.format("Delivery if you join now: ₹%.0f.", pool.getPerMemberFeeInr());
        }
        String text = String.format("Your delivery fee: ₹%.0f.", m.feeInr());
        if (m.savesInr() != null && m.savesInr() < 0) {
            text += " Joining doesn't save you money right now.";
        }
        return text;
    }

    private void saveLine(HuddlePool pool, String memberId, String memberName, HuddleRestaurant restaurant,
                          MenuItemEntity item, int qty, String notes, boolean second, boolean simulated) {
        HuddleOrderLine line = new HuddleOrderLine();
        line.setId(newId("LINE"));
        line.setPoolId(pool.getId());
        line.setMemberId(memberId);
        line.setMemberName(memberName);
        line.setRestaurantId(restaurant.id());
        line.setRestaurantName(restaurant.name());
        line.setSecondRestaurant(second);
        line.setMenuItemId(item.getId());
        line.setItemName(item.getName());
        line.setQuantity(qty);
        line.setNotes(notes);
        line.setUnitPriceInr(item.getPriceInr());
        line.setLineTotalInr(round2(item.getPriceInr() * qty));
        line.setDataSource(pool.getDataSource());
        line.setSimulated(simulated);
        line.setRestaurantLat(restaurant.latitude());
        line.setRestaurantLng(restaurant.longitude());
        line.setPrepMinutes(restaurant.prepMinutes());
        lineRepository.save(line);
    }

    public Map<String, Object> removeLine(String poolId, String lineId) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "remove items", "OPEN");
        HuddleOrderLine line = lineRepository.findById(lineId)
                .filter(l -> l.getPoolId().equals(poolId))
                .orElseThrow(() -> new IllegalArgumentException("Order line not found: " + lineId));
        lineRepository.delete(line);
        lineRepository.flush();
        recalculate(pool);
        return getState();
    }

    /** Adds clearly-labelled simulated neighbours so the falling fee can be shown with one presenter. */
    public Map<String, Object> simulateExternalJoins(String poolId, int countToAdd) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "join", "OPEN");
        int add = Math.max(1, Math.min(12, countToAdd));
        HuddleRestaurant primary = shortlist(pool).stream()
                .filter(r -> r.id().equals(pool.getPrimaryRestaurantId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("The window's restaurant is no longer available."));
        List<MenuItemEntity> menu = catalog.menu(primary.id(), pool.getDataSource());
        int already = pool.getSimulatedExternalJoins();
        for (int i = 1; i <= add; i++) {
            int n = already + i;
            saveLine(pool, "SIM-" + n, "Neighbour " + n, primary, menu.get(n % menu.size()), 1, "", false, true);
        }
        recalculate(pool);
        addChat("Simulator", "SYSTEM", "SIM_JOINS",
                String.format("%d simulated neighbours joined %s. %d joined; delivery if you join now: ₹%.0f.",
                        add, pool.getWindowLabel(), pool.getMemberCount(), pool.getPerMemberFeeInr()),
                "Simulated");
        return getState();
    }

    // ---- cutoff and optimisation ---------------------------------------------------------------

    public Map<String, Object> triggerCutoffAndOptimize(String poolId) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "close orders", "OPEN");
        dropLockedLines(pool);
        List<HuddleOrderLine> lines = lines(pool);
        int members = memberCount(lines);
        moveTo(pool, "CUTOFF");

        if (members < pool.getMinPoolSize()) {
            moveTo(pool, "FALLBACK");
            pool.setTripsBefore(soloTrips(lines));
            pool.setTripsAfter(soloTrips(lines));
            pool.setTripsSaved(0);
            pool.setFallbackReason(String.format(
                    "Only %d joined by %s (minimum %d). Each order goes as a normal delivery, about ₹%.0f delivery plus the platform fee.",
                    members, clock(pool.getCutoffMinuteOffset()), pool.getMinPoolSize(),
                    configController.current().soloDeliveryFeeInr));
            poolRepository.save(pool);
            addChat("Huddle Bot", "BOT", "FALLBACK", pool.getFallbackReason(), "Normal delivery");
            return getState();
        }

        try {
            applyAssignment(pool, requestAssignment(pool, lines));
        } catch (Exception ex) {
            applyOfflineEstimate(pool, lines);
        }
        moveTo(pool, "OPTIMISED");
        pool.setRouteApproximate(HuddleCatalogService.LIVE.equals(pool.getDataSource()));
        poolRepository.save(pool);
        addChat("Huddle Bot", "BOT", "OPTIMISED",
                String.format("Orders closed. %d rider run(s) instead of %d separate deliveries.",
                        pool.getTripsAfter(), pool.getTripsBefore()),
                "Simulated: needs Swiggy dispatch");
        return getState();
    }

    private JsonNode requestAssignment(HuddlePool pool, List<HuddleOrderLine> lines) {
        var cfg = configController.current();
        CampusGate gate = gate(pool.getGateId());

        List<Map<String, Object>> orders = new ArrayList<>();
        for (HuddleOrderLine l : lines) {
            orders.add(Map.of(
                    "order_id", l.getId(),
                    "member_id", l.getMemberId(),
                    "member_name", l.getMemberName(),
                    "restaurant_id", l.getRestaurantId(),
                    "restaurant_name", l.getRestaurantName(),
                    "restaurant_lat", l.getRestaurantLat(),
                    "restaurant_lng", l.getRestaurantLng(),
                    "prep_time_minutes", l.getPrepMinutes(),
                    "unit_load", Math.min(l.getQuantity(), cfg.maxItemsPerRun),
                    "item_count", l.getQuantity()));
        }
        List<Map<String, Object>> riders = new ArrayList<>();
        for (SimulatedRider r : riderRepository.findAll()) {
            riders.add(Map.of(
                    "rider_id", r.getId(),
                    "name", r.getName(),
                    "start_lat", r.getCurrentLat(),
                    "start_lng", r.getCurrentLng(),
                    "capacity", cfg.maxItemsPerRun,
                    "available_from_minute", r.getAvailableFromMinute()));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("window_id", pool.getId());
        body.put("window_label", pool.getWindowLabel());
        body.put("window_start_minute", pool.getStartMinuteOffset());
        body.put("window_end_minute", pool.getEndMinuteOffset());
        body.put("cutoff_minute", pool.getCutoffMinuteOffset());
        body.put("gate", Map.of(
                "id", pool.getGateId(), "name", pool.getGateName(), "campus_name", "Pilot hostel",
                "latitude", gate.getLatitude(), "longitude", gate.getLongitude(), "dropoff_dwell_minutes", 2));
        body.put("orders", orders);
        body.put("riders", riders);
        body.put("min_pool_size", pool.getMinPoolSize());
        body.put("max_orders_per_run", cfg.maxItemsPerRun);
        body.put("max_food_age_minutes", cfg.maxBagDwellMinutes);
        body.put("max_detour_km", cfg.maxDetourKm + 1.5);
        body.put("rider_pickup_pay_inr", cfg.riderPickupPayInr);
        body.put("rider_drop_pay_inr", cfg.riderDropPayInr);
        body.put("rider_item_bonus_inr", cfg.riderItemBonusInr);

        return restClient.post()
                .uri(optimizerBaseUrl + "/assign-pools")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
    }

    private void applyAssignment(HuddlePool pool, JsonNode res) throws Exception {
        if (!"OPTIMISED".equals(res.path("status").asText())) {
            throw new IllegalStateException("Optimiser could not assign this pool.");
        }
        pool.setTripsBefore(res.path("trips_before").asInt());
        pool.setTripsAfter(res.path("trips_after").asInt());
        pool.setTripsSaved(res.path("trips_saved").asInt());
        pool.setRiderPayoutInr(res.path("total_rider_payout_inr").asDouble());
        pool.setSolver(res.path("solver").asText("OPTIMISER"));

        List<JsonNode> cooks = new ArrayList<>();
        List<JsonNode> stops = new ArrayList<>();
        List<String> breakdowns = new ArrayList<>();
        int arrival = pool.getStartMinuteOffset();
        JsonNode runs = res.path("runs");
        for (int i = 0; i < runs.size(); i++) {
            JsonNode run = runs.get(i);
            breakdowns.add((runs.size() > 1 ? "Run " + (i + 1) + ": " : "") + run.path("payout_breakdown").asText());
            run.path("cook_schedules").forEach(cooks::add);
            run.path("route_stops").forEach(stops::add);
            arrival = Math.max(arrival, run.path("gate_arrival_minute").asInt(arrival));
        }
        pool.setPayoutBreakdown(String.join("; ", breakdowns));
        pool.setCookSchedulesJson(objectMapper.writeValueAsString(cooks));
        pool.setRouteStopsJson(objectMapper.writeValueAsString(stops));
        pool.setPlannedArrivalMinute(arrival);
    }

    /** Used when the optimiser service is down. It is labelled as an estimate and has no schedule. */
    private void applyOfflineEstimate(HuddlePool pool, List<HuddleOrderLine> lines) {
        var cfg = configController.current();
        int items = lines.stream().mapToInt(HuddleOrderLine::getQuantity).sum();
        int pickups = distinctPickups(lines);
        int runs = Math.max(1, (int) Math.ceil(items / (double) cfg.maxItemsPerRun));
        pool.setTripsBefore(soloTrips(lines));
        pool.setTripsAfter(runs);
        pool.setTripsSaved(Math.max(0, soloTrips(lines) - runs));
        pool.setRiderPayoutInr(pricingService.riderPay(runs, pickups, items));
        pool.setSolver("OFFLINE_ESTIMATE");
        pool.setPayoutBreakdown(String.format("Estimate (optimiser offline): %d pickup(s), %d drop(s), %d item(s)",
                pickups, runs, items));
        pool.setCookSchedulesJson("[]");
        pool.setRouteStopsJson("[]");
        pool.setPlannedArrivalMinute(pool.getStartMinuteOffset()
                + (pool.getEndMinuteOffset() - pool.getStartMinuteOffset()) / 2);
    }

    // ---- ordering and split pay ----------------------------------------------------------------

    public Map<String, Object> hostConfirmDryRunAndGenerateSplitPay(String poolId) {
        HuddlePool pool = requirePool(poolId);
        if ("OPEN".equals(pool.getStatus())) {
            triggerCutoffAndOptimize(poolId);
        }
        requireStatus(pool, "confirm", "OPTIMISED");
        moveTo(pool, "ORDERED");
        pool.setDryRun(true);
        poolRepository.save(pool);

        Map<String, List<HuddleOrderLine>> byMember = new LinkedHashMap<>();
        lines(pool).stream().filter(l -> !l.isSimulated())
                .forEach(l -> byMember.computeIfAbsent(l.getMemberId(), k -> new ArrayList<>()).add(l));

        WindowPrice price = priceOf(pool, lines(pool));
        byMember.forEach((memberId, memberLines) -> {
            MemberPrice mine = price.member(memberId).orElseThrow();
            double food = round2(memberLines.stream().mapToDouble(HuddleOrderLine::getLineTotalInr).sum());
            double share = mine.feeInr();
            double total = round2(food + mine.pooledPriceInr());
            HuddlePayment p = new HuddlePayment();
            p.setId(newId("PAY"));
            p.setPoolId(pool.getId());
            p.setMemberId(memberId);
            p.setMemberName(memberLines.get(0).getMemberName());
            p.setFoodSubtotalInr(food);
            p.setDeliveryShareInr(share);
            p.setPlatformFeeInr(mine.platformFeeInr());
            p.setTotalPayableInr(total);
            p.setUpiDeepLink(String.format(Locale.ROOT, "upi://pay?pa=%s&pn=%s&am=%.2f&cu=INR&tn=%s",
                    urlEnc(hostVpa), urlEnc(hostName), total, urlEnc(pool.getId() + " " + p.getMemberName())));
            p.setStatus("PENDING");
            paymentRepository.save(p);

            GateHandover handover = new GateHandover();
            handover.setId(newId("HND"));
            handover.setPoolId(pool.getId());
            handover.setMemberId(memberId);
            handover.setMemberName(memberLines.get(0).getMemberName());
            handover.setItemsSummary(memberLines.stream()
                    .map(l -> l.getQuantity() + "× " + l.getItemName())
                    .collect(Collectors.joining(", ")));
            handover.setSecretCode(String.format("%04d", 1000 + SECRET_RANDOM.nextInt(9000)));
            handover.setStatus("PENDING");
            handoverRepository.save(handover);
        });

        addChat("Huddle Bot", "BOT", "ORDERED_DRY_RUN",
                "Host confirmed. Dry run: nothing was sent to Swiggy. " + byMember.size()
                        + " payment links and private 4-digit gate pickup codes are ready.",
                "Dry run: order not placed");
        return getState();
    }

    public Map<String, Object> updatePaymentStatus(String paymentId, String nextStatus) {
        HuddlePayment pay = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found: " + paymentId));
        boolean allowed = ("PENDING".equals(pay.getStatus()) && "MARKED_PAID".equals(nextStatus))
                || ("MARKED_PAID".equals(pay.getStatus()) && "HOST_CONFIRMED".equals(nextStatus));
        if (!allowed) {
            throw new IllegalStateException("A payment goes pending → I paid → host confirmed.");
        }
        pay.setStatus(nextStatus);
        pay.setUpdatedAt(Instant.now());
        paymentRepository.save(pay);
        return getState();
    }

    // ---- delivery, runner, on-time promise -------------------------------------------------------

    public Map<String, Object> dispatch(String poolId) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "dispatch", "ORDERED");
        moveTo(pool, "DISPATCHED");
        poolRepository.save(pool);
        addChat("Simulator", "SYSTEM", "DISPATCHED",
                "Rider picked up and is on the way to " + pool.getGateName() + ".", "Simulated");
        return getState();
    }

    /** Rider reaches the gate, optionally late. Arriving after the window end issues the promised credit. */
    public Map<String, Object> arrive(String poolId, int delayMinutes) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "mark arrival", "DISPATCHED");
        if (pool.getArrivedMinute() != null) {
            throw new IllegalStateException("The rider has already arrived.");
        }
        int arrived = pool.getPlannedArrivalMinute() + Math.max(0, Math.min(60, delayMinutes));
        pool.setArrivedMinute(arrived);
        pool.setArrivedAt(Instant.now());
        pool.setSimClockOffsetMinutes(0);
        List<GateHandover> handovers = handoverRepository.findByPoolIdOrderByMemberNameAsc(poolId);
        for (GateHandover h : handovers) {
            if ("PENDING".equals(h.getStatus())) {
                h.setStatus("READY");
                handoverRepository.save(h);
            }
        }
        String walk = String.format(
                "Everyone walk to %s now with your private 4-digit secret code (%d min free grace, then ₹%.0f/min late-pickup fee).",
                pool.getGateName(), configController.current().pickupGraceMinutes,
                configController.current().latePickupFeePerMinInr);

        if (arrived > pool.getEndMinuteOffset()) {
            moveTo(pool, "MISSED");
            Map<String, String> members = new LinkedHashMap<>();
            lines(pool).stream().filter(l -> !l.isSimulated())
                    .forEach(l -> members.put(l.getMemberId(), l.getMemberName()));
            int lateBy = arrived - pool.getEndMinuteOffset();
            members.forEach((id, name) -> creditRepository.save(new WindowCredit(newId("CRD"), poolId, id, name,
                    pool.getPromisedCreditInr(), "Arrived " + lateBy + " min after " + pool.getWindowLabel())));
            pool.setIssuedCreditInr(pool.getPromisedCreditInr() * members.size());
            pool.setFallbackReason(String.format("Arrived %s, %d min after the window.", clock(arrived), lateBy));
            moveTo(pool, "CREDITED");
            addChat("Huddle Bot", "BOT", "MISSED_CREDITED",
                    String.format("%s ₹%.0f credit for each of %d members. %s",
                            pool.getFallbackReason(), pool.getPromisedCreditInr(), members.size(), walk),
                    "Late: credit issued");
        } else {
            addChat("Huddle Bot", "BOT", "ARRIVED", "Arrived " + clock(arrived) + ", on time. " + walk, "On time");
        }
        poolRepository.save(pool);
        notificationRepository.save(new GateNotification("ALL", "Huddle", poolId, poolId, pool.getGateName(),
                "Food is at the gate", walk, "ARRIVING_AT_GATE"));
        return getState();
    }

    public Map<String, Object> assignOrCollectRunner(String poolId, String memberId, String runnerName, String action) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "use a floor runner", "ORDERED", "DISPATCHED", "CREDITED");
        var cfg = configController.current();
        FloorRunnerAssignment runner = runnerRepository.findByPoolId(poolId).orElse(null);

        if ("COLLECTED".equalsIgnoreCase(action)) {
            if (runner == null) throw new IllegalStateException("Choose a floor runner first.");
            if (pool.getArrivedMinute() == null) throw new IllegalStateException("The rider has not arrived yet.");
            if ("COLLECTED".equals(runner.getStatus())) throw new IllegalStateException("Already collected.");
            runner.setStatus("COLLECTED");
            pool.setRunnerStatus("COLLECTED");
            if ("DISPATCHED".equals(pool.getStatus())) moveTo(pool, "DELIVERED");
            addChat("Huddle Bot", "BOT", "RUNNER_COLLECTED",
                    runner.getRunnerName() + " collected everything at " + pool.getGateName() + ".", null);
        } else {
            boolean isMember = lines(pool).stream().anyMatch(l -> !l.isSimulated() && l.getMemberId().equals(memberId));
            if (!isMember) throw new IllegalStateException("The floor runner must be someone in this window.");
            if (runner != null) throw new IllegalStateException(runner.getRunnerName() + " is already the runner.");
            runner = new FloorRunnerAssignment();
            runner.setId(newId("RUNR"));
            runner.setPoolId(poolId);
            runner.setMemberId(memberId);
            runner.setRunnerName(runnerName);
            runner.setRewardInr(cfg.runnerRewardInr);
            runner.setRewardLabel(String.format("+₹%.0f Swiggy Money (proposed)", cfg.runnerRewardInr));
            runner.setStatus("ASSIGNED");
            pool.setRunnerStatus("ASSIGNED");
            addChat("Huddle Bot", "BOT", "RUNNER_ASSIGNED",
                    runnerName + " is the floor runner: " + runner.getRewardLabel() + ".", null);
        }
        runnerRepository.save(runner);
        poolRepository.save(pool);
        return getState();
    }

    /**
     * Entrusts another real member in the same window to collect this member's bag at the gate.
     * The ordering student still shares their private 4-digit secret code with that trusted person directly.
     */
    public Map<String, Object> delegatePickup(String poolId, String memberId, String trustedMemberId) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "update pickup delegation", "ORDERED", "DISPATCHED", "CREDITED");
        GateHandover handover = handoverRepository.findByPoolIdAndMemberId(poolId, memberId)
                .orElseThrow(() -> new IllegalStateException("No gate pickup order found for this member."));
        if ("COLLECTED".equals(handover.getStatus())) {
            throw new IllegalStateException("This order has already been collected.");
        }

        if (trustedMemberId == null || trustedMemberId.isBlank()) {
            boolean hadDelegate = handover.getTrustedMemberId() != null;
            handover.setTrustedMemberId(null);
            handover.setTrustedMemberName(null);
            if (hadDelegate) {
                handover.setSecretCode(generateDistinctCode(handover.getSecretCode()));
            }
            handoverRepository.save(handover);
            addChat("Huddle Bot", "BOT", "DELEGATE_CLEARED",
                    handover.getMemberName() + " switched back to self-pickup at " + pool.getGateName()
                            + (hadDelegate ? " (secret code rotated)." : "."), null);
            return getState();
        }
        if (trustedMemberId.equals(memberId)) {
            throw new IllegalArgumentException("Choose another student in this window to entrust your pickup.");
        }
        String trustedName = lines(pool).stream()
                .filter(l -> !l.isSimulated() && l.getMemberId().equals(trustedMemberId))
                .map(HuddleOrderLine::getMemberName)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Trusted person must be a member of this window."));

        boolean delegateChanged = handover.getTrustedMemberId() != null
                && !handover.getTrustedMemberId().equals(trustedMemberId);
        if (delegateChanged) {
            handover.setSecretCode(generateDistinctCode(handover.getSecretCode()));
        }
        handover.setTrustedMemberId(trustedMemberId);
        handover.setTrustedMemberName(trustedName);
        handoverRepository.save(handover);
        addChat("Huddle Bot", "BOT", "DELEGATE_ASSIGNED",
                handover.getMemberName() + " entrusted " + trustedName + " to pick up their bag at "
                        + pool.getGateName() + " — secret code delivered privately to " + trustedName + ".", null);
        return getState();
    }

    private static String generateDistinctCode(String previousCode) {
        String code;
        do {
            code = String.format("%04d", 1000 + SECRET_RANDOM.nextInt(9000));
        } while (code.equals(previousCode));
        return code;
    }

    /**
     * Demo-only simulator helper to advance the gate clock without waiting real wall-clock minutes.
     * In production, elapsed wait time is strictly server-clock driven from gate GPS arrival.
     */
    public Map<String, Object> advanceSimulatedGateClock(String poolId, int minutes) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "advance simulated wait clock", "DISPATCHED", "CREDITED", "DELIVERED");
        if (pool.getArrivedMinute() == null) {
            throw new IllegalStateException("The rider has not arrived at the gate yet.");
        }
        if (pool.getArrivedAt() == null) {
            pool.setArrivedAt(Instant.now());
        }
        int add = Math.max(1, Math.min(15, minutes));
        int next = (pool.getSimClockOffsetMinutes() != null ? pool.getSimClockOffsetMinutes() : 0) + add;
        pool.setSimClockOffsetMinutes(next);
        poolRepository.save(pool);
        addChat("Simulator", "SYSTEM", "SIM_CLOCK",
                String.format("Simulator advanced gate wait clock by +%d min (total simulated offset: %d min).", add, next),
                "Simulated clock");
        return getState();
    }

    /**
     * Verifies the ordering student's 4-digit secret code at the gate and hands over only their bag.
     * Elapsed wait time is always calculated server-side from {@code arrivedAt} (+ demo simulator offset).
     */
    public Map<String, Object> verifyPickup(String poolId, String memberId, String code, String collectorMemberId) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "verify gate pickup", "ORDERED", "DISPATCHED", "CREDITED", "DELIVERED");
        if (pool.getArrivedMinute() == null) {
            throw new IllegalStateException("The rider has not arrived at the gate yet.");
        }
        if (pool.getArrivedAt() == null) {
            pool.setArrivedAt(Instant.now());
        }
        GateHandover handover = handoverRepository.findByPoolIdAndMemberId(poolId, memberId)
                .orElseThrow(() -> new IllegalStateException("No gate pickup order found for this member."));
        if ("COLLECTED".equals(handover.getStatus())) {
            throw new IllegalStateException(handover.getMemberName() + "'s order has already been collected.");
        }
        String submitted = code == null ? "" : code.trim();
        if (!submitted.equals(handover.getSecretCode())) {
            throw new IllegalStateException("Invalid secret code for " + handover.getMemberName()
                    + "'s bag. Ask the ordering student for their 4-digit code.");
        }

        var cfg = configController.current();
        long realElapsedMins = Math.max(0, Duration.between(pool.getArrivedAt(), Instant.now()).toMinutes());
        int simOffset = pool.getSimClockOffsetMinutes() != null ? pool.getSimClockOffsetMinutes() : 0;
        int lateMins = (int) Math.min(60, realElapsedMins + Math.max(0, simOffset));
        int billableLateMins = Math.max(0, lateMins - cfg.pickupGraceMinutes);
        double lateFee = round2(billableLateMins * cfg.latePickupFeePerMinInr);

        String collectorId = (collectorMemberId != null && !collectorMemberId.isBlank()) ? collectorMemberId : memberId;
        String collectorLabel;
        if (!collectorId.equals(memberId)) {
            String resolvedName = collectorId.equals(handover.getTrustedMemberId())
                    ? handover.getTrustedMemberName()
                    : lines(pool).stream()
                            .filter(l -> !l.isSimulated() && l.getMemberId().equals(collectorId))
                            .map(HuddleOrderLine::getMemberName)
                            .findFirst()
                            .orElse(studentRepository.findById(collectorId).map(Student::getName).orElse(collectorId));
            collectorLabel = resolvedName + (collectorId.equals(handover.getTrustedMemberId())
                    ? " (trusted delegate)" : " (via secret code)");
        } else {
            collectorLabel = handover.getMemberName();
        }

        handover.setStatus("COLLECTED");
        handover.setCollectedByMemberId(collectorId);
        handover.setCollectedByName(collectorLabel);
        handover.setDelayMinutes(lateMins);
        handover.setLateFeeInr(lateFee);
        handover.setCollectedAt(Instant.now());
        handoverRepository.save(handover);

        List<GateHandover> all = handoverRepository.findByPoolIdOrderByMemberNameAsc(poolId);
        boolean allCollected = !all.isEmpty() && all.stream().allMatch(h -> "COLLECTED".equals(h.getStatus()));
        if (allCollected) {
            pool.setRunnerStatus("COLLECTED");
            if ("DISPATCHED".equals(pool.getStatus())) {
                moveTo(pool, "DELIVERED");
            }
            poolRepository.save(pool);
        }

        String whose = collectorId.equals(memberId) ? "their order" : handover.getMemberName() + "'s order";
        String msg = lateFee > 0
                ? String.format("%s collected %s at %s (%d min after arrival; %d min over %d-min grace → ₹%.0f late-pickup fee proposed).",
                        collectorLabel, whose, pool.getGateName(), lateMins, billableLateMins, cfg.pickupGraceMinutes, lateFee)
                : String.format("%s collected %s at %s (secret code verified%s).",
                        collectorLabel, whose, pool.getGateName(),
                        lateMins > 0 ? ", within " + cfg.pickupGraceMinutes + "-min grace" : "");
        addChat("Huddle Bot", "BOT", "PICKUP_VERIFIED", msg, lateFee > 0 ? String.format("+₹%.0f late fee", lateFee) : "Code verified");
        return getState();
    }

    // ---- real price from Swiggy --------------------------------------------------------------------

    public Map<String, Object> quote(String poolId, boolean replaceExistingCart) {
        HuddlePool pool = requirePool(poolId);
        if (!HuddleCatalogService.LIVE.equals(pool.getDataSource())) {
            throw new IllegalStateException("This window uses sample data, so there is no real Swiggy price.");
        }
        Map<String, List<HuddleOrderLine>> carts = cartsByMember(lines(pool));
        if (carts.isEmpty()) {
            throw new IllegalStateException("Add an order first.");
        }
        List<Map<String, Object>> quotes = new ArrayList<>();
        carts.forEach((key, cartLines) -> {
            HuddleOrderLine first = cartLines.get(0);
            Map<String, Integer> quantities = new LinkedHashMap<>();
            cartLines.forEach(l -> quantities.merge(l.getMenuItemId(), l.getQuantity(), Integer::sum));
            // After the first cart we have emptied it ourselves, so replacing it is safe.
            Map<String, Object> quote = catalog.quote(first.getRestaurantId(), first.getRestaurantName(), quantities,
                    replaceExistingCart || !quotes.isEmpty());
            quote.put("memberId", first.getMemberId());
            quote.put("memberName", first.getMemberName());
            quote.put("signature", signature(cartLines));
            quotes.add(quote);
        });
        try {
            pool.setQuoteJson(objectMapper.writeValueAsString(quotes));
        } catch (Exception ex) {
            throw new IllegalStateException("Could not store the quote.");
        }
        poolRepository.save(pool);
        return getState();
    }

    // ---- guided scenarios --------------------------------------------------------------------------

    /** A second window at another gate, run through the real rules with a 15-minute delay. */
    public Map<String, Object> triggerDemoMissedWindowScenario() {
        String poolId = "HUD-MISSED-DEMO";
        deletePool(poolId);
        HuddlePool pool = createWindowPool(poolId, "GATE-KL-GIRLS", 30, "MANUAL", "pizza", 3.0, true);
        addSampleOrders(pool, Map.of("STU-ANANYA", "Ananya", "STU-PRIYA", "Priya", "STU-DIVYA", "Divya"));
        triggerCutoffAndOptimize(poolId);
        hostConfirmDryRunAndGenerateSplitPay(poolId);
        dispatch(poolId);
        return arrive(poolId, 15);
    }

    /** Two students only, so the window falls back to normal delivery at cutoff. */
    public Map<String, Object> triggerDemoFallbackScenario() {
        String poolId = "HUD-FALLBACK-DEMO";
        deletePool(poolId);
        HuddlePool pool = createWindowPool(poolId, "GATE-KL-SOUTH", 90, "MANUAL", "noodles", 4.0, true);
        addSampleOrders(pool, Map.of("STU-HARSHA", "Harsha", "STU-NIHARIKA", "Niharika"));
        return triggerCutoffAndOptimize(poolId);
    }

    private void addSampleOrders(HuddlePool pool, Map<String, String> students) {
        MenuItemEntity item = catalog.menu(pool.getPrimaryRestaurantId(), pool.getDataSource()).get(0);
        new TreeMap<>(students).forEach((id, name) -> addMatchedItemToPool(pool.getId(), id, name, item, 1, "", false));
    }

    private void deletePool(String poolId) {
        creditRepository.deleteAll(creditRepository.findByPoolIdOrderByIssuedAtAsc(poolId));
        runnerRepository.findByPoolId(poolId).ifPresent(runnerRepository::delete);
        handoverRepository.deleteAll(handoverRepository.findByPoolIdOrderByMemberNameAsc(poolId));
        paymentRepository.deleteAll(paymentRepository.findByPoolIdOrderByMemberNameAsc(poolId));
        lineRepository.deleteAll(lineRepository.findByPoolIdOrderByCreatedAtAsc(poolId));
        poolRepository.findById(poolId).ifPresent(poolRepository::delete);
        poolRepository.flush();
    }

    // ---- state ------------------------------------------------------------------------------------------

    public Map<String, Object> getState() {
        var cfg = configController.current();
        List<MessRating> ratings = ratings();
        double avgMess = ratings.isEmpty() ? 0.0 : round2(average(ratings));

        List<Map<String, Object>> richPools = new ArrayList<>();
        for (HuddlePool p : poolRepository.findAllByOrderByCreatedAtAsc()) {
            richPools.add(describe(p));
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("productName", "Swiggy Huddle Windows");
        out.put("hostelGroupId", DEFAULT_HOSTEL_GROUP);
        out.put("messMenu", messMenu());
        out.put("messRatings", ratings);
        out.put("messAverageRating", avgMess);
        out.put("messThreshold", cfg.messAutoOpenThreshold);
        out.put("messMinVotes", cfg.messMinVotes);
        out.put("pickupGraceMinutes", cfg.pickupGraceMinutes);
        out.put("latePickupFeePerMinInr", cfg.latePickupFeePerMinInr);
        out.put("expectedJoinsForecast", ratings.isEmpty() ? 0 : pricingService.forecastJoinsFromMessRating(avgMess));
        out.put("chatMessages", chatRepository.findByHostelGroupIdOrderByCreatedAtAsc(DEFAULT_HOSTEL_GROUP));
        out.put("pools", richPools);
        out.put("catalog", catalog.status());
        out.put("host", Map.of("name", hostName, "vpa", hostVpa, "placeholderVpa", hostVpa.endsWith("@invalid")));
        out.put("sampleCarts", loadSampleCarts());
        return out;
    }

    private Map<String, Object> describe(HuddlePool p) {
        var cfg = configController.current();
        List<HuddleOrderLine> lines = lines(p);
        WindowPrice price = priceOf(p, lines);
        List<HuddleOrderLine> active = lines.stream()
                .filter(l -> !price.lockedRestaurantIds().contains(l.getRestaurantId())).toList();
        int members = price.memberCount();
        int pickups = distinctPickups(active);
        int items = active.stream().mapToInt(HuddleOrderLine::getQuantity).sum();
        FloorRunnerAssignment runner = runnerRepository.findByPoolId(p.getId()).orElse(null);
        List<GateHandover> handovers = handoverRepository.findByPoolIdOrderByMemberNameAsc(p.getId());
        double latePickupFees = round2(handovers.stream().mapToDouble(GateHandover::getLateFeeInr).sum());

        boolean assigned = p.getTripsAfter() > 0 && !"FALLBACK".equals(p.getStatus());
        int runs = assigned ? p.getTripsAfter() : (items == 0 ? 0 : (int) Math.ceil(items / (double) cfg.maxItemsPerRun));
        double riderPay = assigned ? p.getRiderPayoutInr() : pricingService.riderPay(runs, pickups, items);

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("pool", p);
        row.put("lines", lines);
        row.put("payments", paymentRepository.findByPoolIdOrderByMemberNameAsc(p.getId()));
        row.put("runner", runner);
        row.put("handovers", handovers);
        row.put("pickupGraceMinutes", cfg.pickupGraceMinutes);
        row.put("latePickupFeePerMinInr", cfg.latePickupFeePerMinInr);
        row.put("credits", creditRepository.findByPoolIdOrderByIssuedAtAsc(p.getId()));
        row.put("effectiveMembers", members);
        row.put("simulatedMembers", p.getSimulatedExternalJoins());
        row.put("distinctPickups", pickups);
        row.put("feeLadder", pricingService.buildFeeLadder(members));
        row.put("members", price.members());
        row.put("pending", price.pending());
        row.put("joinFeeInr", price.joinFeeInr());
        row.put("economics", "FALLBACK".equals(p.getStatus()) || active.isEmpty() ? null
                : pricingService.economics(price, runs, riderPay,
                        runner != null ? runner.getRewardInr() : 0, p.getIssuedCreditInr(), latePickupFees));
        row.put("curatedRestaurants", shortlist(p));
        row.put("cookSchedules", parseJsonList(p.getCookSchedulesJson()));
        row.put("routeStops", parseJsonList(p.getRouteStopsJson()));
        row.put("quotes", parseJsonList(p.getQuoteJson()));
        Map<String, Object> times = new LinkedHashMap<>();
        times.put("cutoff", clock(p.getCutoffMinuteOffset()));
        times.put("start", clock(p.getStartMinuteOffset()));
        times.put("end", clock(p.getEndMinuteOffset()));
        times.put("plannedArrival", p.getPlannedArrivalMinute() == null ? null : clock(p.getPlannedArrivalMinute()));
        times.put("arrived", p.getArrivedMinute() == null ? null : clock(p.getArrivedMinute()));
        row.put("times", times);
        return row;
    }

    // ---- helpers ------------------------------------------------------------------------------------------

    static String clock(int minuteOffset) {
        int total = Math.floorMod(20 * 60 + minuteOffset, 24 * 60);
        int hour = total / 60;
        int h12 = hour % 12 == 0 ? 12 : hour % 12;
        return String.format("%d:%02d %s", h12, total % 60, hour < 12 ? "AM" : "PM");
    }

    private HuddlePool resolveTargetPool(String poolId) {
        if (poolId != null && !poolId.isBlank()) {
            return poolRepository.findById(poolId).orElse(null);
        }
        List<HuddlePool> pools = poolRepository.findAllByOrderByCreatedAtAsc();
        return pools.stream().filter(p -> "OPEN".equals(p.getStatus())).reduce((a, b) -> b).orElse(null);
    }

    private HuddlePool requirePool(String poolId) {
        return poolRepository.findById(poolId)
                .orElseThrow(() -> new IllegalArgumentException("Window not found: " + poolId));
    }

    private void requireStatus(HuddlePool pool, String action, String... allowed) {
        if (!List.of(allowed).contains(pool.getStatus())) {
            throw new IllegalStateException("Can't " + action + " while the window is " + pool.getStatus() + ".");
        }
    }

    private void moveTo(HuddlePool pool, String status) {
        pool.setStatus(status);
        pool.setStatusTrail(pool.getStatusTrail() == null ? status : pool.getStatusTrail() + "," + status);
    }

    private CampusGate gate(String gateId) {
        return gateRepository.findById(gateId)
                .orElseThrow(() -> new IllegalStateException("Drop point not found: " + gateId));
    }

    private List<HuddleOrderLine> lines(HuddlePool pool) {
        return lineRepository.findByPoolIdOrderByCreatedAtAsc(pool.getId());
    }

    private void recalculate(HuddlePool pool) {
        List<HuddleOrderLine> lines = lines(pool);
        WindowPrice price = priceOf(pool, lines);
        HuddleOrderLine second = lines.stream()
                .filter(l -> !l.getRestaurantId().equals(pool.getPrimaryRestaurantId())
                        && !price.lockedRestaurantIds().contains(l.getRestaurantId()))
                .findFirst().orElse(null);
        pool.setSecondRestaurantId(second == null ? null : second.getRestaurantId());
        pool.setSecondRestaurantName(second == null ? null : second.getRestaurantName());
        pool.setMemberCount(price.memberCount());
        pool.setSimulatedExternalJoins((int) price.members().stream().filter(MemberPrice::simulated).count());
        pool.setPerMemberFeeInr(price.joinFeeInr());
        poolRepository.save(pool);
    }

    private WindowPrice priceOf(HuddlePool pool, List<HuddleOrderLine> lines) {
        List<CartLine> carts = lines.stream()
                .map(l -> new CartLine(l.getMemberId(), l.getMemberName(), l.getRestaurantId(),
                        l.getQuantity(), l.getLineTotalInr(), l.isSimulated()))
                .toList();
        return pricingService.price(carts, pool.getPrimaryRestaurantId(),
                HuddleCatalogService.LIVE.equals(pool.getDataSource()), realPrices(pool, lines));
    }

    /** Real quotes that still match what the member has in the window. */
    private Map<String, SoloCart> realPrices(HuddlePool pool, List<HuddleOrderLine> lines) {
        Map<String, List<HuddleOrderLine>> carts = cartsByMember(lines);
        Map<String, SoloCart> out = new HashMap<>();
        for (Map<String, Object> q : parseJsonList(pool.getQuoteJson())) {
            String key = q.get("memberId") + "|" + q.get("restaurantId");
            if (carts.containsKey(key) && signature(carts.get(key)).equals(q.get("signature"))) {
                double platform = q.get("platformFeeInr") instanceof Number n
                        ? n.doubleValue() : configController.current().platformFeeInr;
                out.put(key, new SoloCart(((Number) q.get("deliveryChargeInr")).doubleValue(), platform));
            }
        }
        return out;
    }

    private static Map<String, List<HuddleOrderLine>> cartsByMember(List<HuddleOrderLine> lines) {
        Map<String, List<HuddleOrderLine>> carts = new LinkedHashMap<>();
        lines.stream().filter(l -> !l.isSimulated())
                .forEach(l -> carts.computeIfAbsent(l.getMemberId() + "|" + l.getRestaurantId(), k -> new ArrayList<>()).add(l));
        return carts;
    }

    private static String signature(List<HuddleOrderLine> cart) {
        Map<String, Integer> quantities = new TreeMap<>();
        cart.forEach(l -> quantities.merge(l.getMenuItemId(), l.getQuantity(), Integer::sum));
        return quantities.toString();
    }

    /** At cutoff, orders from a restaurant that never reached 2 members leave the window. */
    private void dropLockedLines(HuddlePool pool) {
        List<HuddleOrderLine> lines = lines(pool);
        Set<String> locked = priceOf(pool, lines).lockedRestaurantIds();
        List<HuddleOrderLine> dropped = lines.stream().filter(l -> locked.contains(l.getRestaurantId())).toList();
        if (dropped.isEmpty()) return;
        lineRepository.deleteAll(dropped);
        lineRepository.flush();
        for (HuddleOrderLine l : dropped) {
            addChat("Huddle Bot", "BOT", "NOT_UNLOCKED", String.format(
                    "%s: %s never reached 2 people, so your %s is not in this window. Order it separately.",
                    l.getMemberName(), l.getRestaurantName(), l.getItemName()), "Left out at cutoff");
        }
        recalculate(pool);
    }

    private static int memberCount(List<HuddleOrderLine> lines) {
        return (int) lines.stream().map(HuddleOrderLine::getMemberId).distinct().count();
    }

    private static int distinctPickups(List<HuddleOrderLine> lines) {
        return (int) lines.stream().map(HuddleOrderLine::getRestaurantId).distinct().count();
    }

    /** Deliveries needed today: one per member per restaurant. */
    private static int soloTrips(List<HuddleOrderLine> lines) {
        return (int) lines.stream().map(l -> l.getMemberId() + "|" + l.getRestaurantId()).distinct().count();
    }

    private List<MessRating> ratings() {
        return messRatingRepository.findByHostelGroupIdOrderByCreatedAtAsc(DEFAULT_HOSTEL_GROUP);
    }

    private static double average(List<MessRating> ratings) {
        return ratings.stream().mapToInt(MessRating::getScore).average().orElse(0.0);
    }

    private void addChat(String sender, String role, String command, String message, String badge) {
        chatRepository.save(new HuddleChatMessage(newId("CHAT"), DEFAULT_HOSTEL_GROUP, sender, role, command, message, badge));
    }

    private static String newId(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private List<Map<String, Object>> parseJsonList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private List<Map<String, Object>> loadSampleCarts() {
        try {
            JsonNode root = objectMapper.readTree(new ClassPathResource("fixtures/swiggy_food_fixtures.json").getInputStream());
            return objectMapper.convertValue(root.path("sampleCarts"), new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private static String urlEnc(String s) {
        return URLEncoder.encode(s != null ? s : "", StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
