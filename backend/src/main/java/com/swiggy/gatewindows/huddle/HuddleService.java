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
 * <p>
 * Orders are placed by time, never by headcount. Each restaurant has its own cutoff
 * (window start − prep − travel − buffer). At that minute its list locks however many joined, its
 * members are confirmed at their final fee and get a pay window; unpaid members are dropped before
 * the restaurant's order is sent. There is no member cap: a full rider bag adds a run to the same
 * window and a full kitchen closes only that restaurant.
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
    private final HuddleMemberRepository memberRepository;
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
            HuddleMemberRepository memberRepository,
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
        this.memberRepository = memberRepository;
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
        memberRepository.deleteAll();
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
                                    + "Just tell me what you want. %s",
                            avg, all.size(), pool.getWindowLabel(), pool.getGateName(), pool.getPrimaryRestaurantName(),
                            closesText(pool, pool.getPrimaryRestaurantId())),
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
                String.format("Opened %s at %s with %s. %s Needs %d to pool, no upper limit.",
                        pool.getWindowLabel(), pool.getGateName(), pool.getPrimaryRestaurantName(),
                        closesText(pool, pool.getPrimaryRestaurantId()), pool.getMinPoolSize())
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
        // "Now" starts 20 minutes before the first restaurant closes, so every countdown is visible.
        int firstCutoff = shortlist.stream().mapToInt(r -> restaurantCutoff(p, r)).min().orElse(cutoff);
        p.setClockMinute(Math.min(firstCutoff - 20, start - 30));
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
                        : lateJoinText(pool, null, memberName), pool == null ? null : "Join after cutoff");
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

    /** Like addMatchedItemToPool, but limits and closed restaurants get a friendly reply instead of an error. */
    private void addFromChat(HuddlePool pool, String memberId, String memberName, MenuItemEntity item,
                             int quantity, String notes) {
        String problem = joinProblem(pool, memberId, memberName, item.getRestaurantId());
        if (problem != null) {
            addChat("Huddle Bot", "BOT", "CANNOT_ADD", problem, null);
            return;
        }
        addMatchedItemToPool(pool.getId(), memberId, memberName, item, quantity, notes, true);
    }

    /**
     * Why this member cannot add from this restaurant right now, or null. Only real limits apply:
     * the restaurant's own cutoff and kitchen capacity, the member's confirmed order, and route length.
     */
    private String joinProblem(HuddlePool pool, String memberId, String memberName, String restaurantId) {
        var cfg = configController.current();
        HuddleMember member = memberRepository.findById(memberKey(pool, memberId)).orElse(null);
        if (member != null && !List.of("RESERVED", "DROPPED_UNPAID", "CANCELLED_FREE").contains(member.getStatus())) {
            return memberName + ", your order in " + pool.getWindowLabel() + " is already confirmed, so it can't change. "
                    + "Order more in the next window.";
        }
        HuddleRestaurant restaurant = shortlist(pool).stream().filter(r -> r.id().equals(restaurantId)).findFirst().orElse(null);
        if (restaurant == null) {
            return "That restaurant can't reach " + pool.getWindowLabel() + ".";
        }
        if (!"OPEN".equals(restaurantState(pool, restaurantId))) {
            return lateJoinText(pool, restaurant.name(), memberName);
        }
        List<HuddleOrderLine> lines = lines(pool);
        long others = lines.stream().filter(l -> l.getRestaurantId().equals(restaurantId) && !l.getMemberId().equals(memberId))
                .map(HuddleOrderLine::getMemberId).distinct().count();
        boolean alreadyThere = lines.stream().anyMatch(l -> l.getRestaurantId().equals(restaurantId) && l.getMemberId().equals(memberId));
        if (!alreadyThere && others >= cfg.restaurantCapacityPerWindow) {
            return String.format("%s is full for %s (its kitchen takes %d orders per window). The window is still open: "
                    + "pick another restaurant.", restaurant.name(), clock(pool.getStartMinuteOffset()), cfg.restaurantCapacityPerWindow);
        }
        Set<String> active = new LinkedHashSet<>(activeRestaurants(pool, lines));
        if (!active.contains(restaurantId) && active.size() >= cfg.maxRestaurantsPerWindow) {
            return String.format("Sorry %s, this window already picks up from %d restaurants (%s), the most one route "
                    + "keeps warm. Ask the group \"anyone up for %s at 10?\" to open another window.", memberName,
                    active.size(), String.join(", ", active.stream().map(id -> restaurantName(pool, id)).toList()),
                    restaurant.cuisineSummary().split(",")[0].trim().toLowerCase());
        }
        return null;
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
        HuddleMember member = memberRepository.findById(memberKey(pool, memberId)).orElse(null);
        if (member != null && !"RESERVED".equals(member.getStatus())) {
            addChat("Huddle Bot", "BOT", "CANCELLED", memberName + ", your order is confirmed at the restaurant's cutoff, "
                    + "so it can't be cancelled for free now.", null);
            return getState();
        }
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
        if (!"OPEN".equals(pool.getStatus())) {
            throw new IllegalStateException(lateJoinText(pool, null, memberName));
        }
        Student student = studentRepository.findById(memberId).orElse(null);
        if (student != null && student.getDefaultGateId() != null && !student.getDefaultGateId().equals(pool.getGateId())) {
            throw new IllegalStateException(memberName + " collects at a different gate and cannot join this window.");
        }
        HuddleRestaurant restaurant = shortlist(pool).stream()
                .filter(r -> r.id().equals(item.getRestaurantId()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("That restaurant cannot reach this window."));
        String problem = joinProblem(pool, memberId, memberName, restaurant.id());
        if (problem != null) {
            throw new IllegalStateException(problem);
        }
        boolean isSecond = !pool.getPrimaryRestaurantId().equals(restaurant.id());

        int qty = Math.max(1, Math.min(10, quantity));
        double lineTotal = round2(item.getPriceInr() * qty);
        double already = lines(pool).stream()
                .filter(l -> l.getMemberId().equals(memberId) && l.getRestaurantId().equals(restaurant.id()))
                .mapToDouble(HuddleOrderLine::getLineTotalInr).sum();
        double cartCap = configController.current().mcpCartCapInr;
        if (already + lineTotal > cartCap) {
            throw new IllegalStateException(String.format(
                    "One person's cart at one restaurant can be at most ₹%.0f (demo constraint of the Swiggy MCP).", cartCap));
        }

        boolean wasLocked = priceOf(pool, lines(pool)).lockedRestaurantIds().contains(restaurant.id());
        saveLine(pool, memberId, memberName, restaurant, item, qty, notes, isSecond, false);
        recalculate(pool);
        releaseOtherWaitingOrders(pool);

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
                        added + " " + unlocked + pool.getMemberCount() + " joined. " + describeOwnPrice(pool, memberId)
                                + " " + closesText(pool, restaurant.id()),
                        isSecond ? "Another restaurant, same window" : null);
            }
        }
        return getState();
    }

    /** Once the window picks up from the most restaurants a route allows, orders waiting elsewhere leave. */
    private void releaseOtherWaitingOrders(HuddlePool pool) {
        List<HuddleOrderLine> lines = lines(pool);
        Set<String> active = new LinkedHashSet<>(activeRestaurants(pool, lines));
        if (active.size() < configController.current().maxRestaurantsPerWindow) return;
        List<HuddleOrderLine> extra = lines.stream().filter(l -> !active.contains(l.getRestaurantId())).toList();
        if (extra.isEmpty()) return;
        lineRepository.deleteAll(extra);
        lineRepository.flush();
        for (HuddleOrderLine l : extra) {
            addChat("Huddle Bot", "BOT", "NOT_UNLOCKED", String.format(
                    "%s: this window now picks up from %d restaurants, the most one route keeps warm, so your %s from %s "
                            + "is not in it.", l.getMemberName(), active.size(), l.getItemName(), l.getRestaurantName()),
                    "Route limit");
        }
        recalculate(pool);
    }

    private String describeOwnPrice(HuddlePool pool, String memberId) {
        MemberPrice m = priceOf(pool, lines(pool)).member(memberId).orElse(null);
        if (m == null) {
            return String.format("Delivery if you join now: ₹%.0f.", pool.getPerMemberFeeInr());
        }
        String text = String.format("Your delivery fee: ₹%.0f%s.", m.feeInr(),
                m.lockedFeeInr() != null ? " (locked: it can only drop)" : "");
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
        HuddleMember member = memberRepository.findById(memberKey(pool, line.getMemberId())).orElse(null);
        if (member != null && !"RESERVED".equals(member.getStatus())) {
            throw new IllegalStateException(line.getMemberName() + "'s order is confirmed, so it can't be edited now.");
        }
        lineRepository.delete(line);
        lineRepository.flush();
        recalculate(pool);
        return getState();
    }

    /**
     * Adds clearly-labelled simulated neighbours so the falling fee can be shown with one presenter.
     * They join the first restaurant until its kitchen is full, then spill over to the next open one.
     */
    public Map<String, Object> simulateExternalJoins(String poolId, int countToAdd) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "join", "OPEN");
        var cfg = configController.current();
        int add = Math.max(1, Math.min(200, countToAdd));
        List<HuddleRestaurant> order = new ArrayList<>(shortlist(pool).stream()
                .filter(r -> "OPEN".equals(restaurantState(pool, r.id()))).toList());
        order.sort(Comparator.comparing((HuddleRestaurant r) -> !r.id().equals(pool.getPrimaryRestaurantId())));
        int seq = (int) memberRepository.findByPoolIdOrderByJoinedAtAsc(pool.getId()).stream()
                .filter(HuddleMember::isSimulated).count();
        int added = 0;
        Set<String> touched = new LinkedHashSet<>();
        for (int i = 0; i < add; i++) {
            List<HuddleOrderLine> lines = lines(pool);
            Set<String> active = new LinkedHashSet<>(activeRestaurants(pool, lines));
            HuddleRestaurant target = order.stream()
                    .filter(r -> lines.stream().filter(l -> l.getRestaurantId().equals(r.id()))
                            .map(HuddleOrderLine::getMemberId).distinct().count() < cfg.restaurantCapacityPerWindow)
                    .filter(r -> active.contains(r.id()) || active.size() < cfg.maxRestaurantsPerWindow)
                    .findFirst().orElse(null);
            if (target == null) break;
            List<MenuItemEntity> menu = catalog.menu(target.id(), pool.getDataSource());
            int n = seq + i + 1;
            saveLine(pool, "SIM-" + n, "Neighbour " + n, target, menu.get(n % menu.size()), 1, "",
                    !target.id().equals(pool.getPrimaryRestaurantId()), true);
            touched.add(target.name());
            added++;
        }
        recalculate(pool);
        releaseOtherWaitingOrders(pool);
        addChat("Simulator", "SYSTEM", "SIM_JOINS",
                String.format("%d simulated neighbours joined %s (%s). %d joined; delivery if you join now: ₹%.0f.%s",
                        added, pool.getWindowLabel(), String.join(", ", touched), pool.getMemberCount(),
                        pool.getPerMemberFeeInr(),
                        added < add ? " Every open restaurant's kitchen is full for this window." : ""),
                "Simulated");
        return getState();
    }

    // ---- cutoff and optimisation ---------------------------------------------------------------

    /**
     * "Skip to cutoff": runs the clock to the last restaurant cutoff and closes every restaurant, so all
     * lists lock and members are confirmed. Payment windows are then running.
     */
    public Map<String, Object> triggerCutoffAndOptimize(String poolId) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "close orders", "OPEN");
        Set<String> withOrders = lines(pool).stream().map(HuddleOrderLine::getRestaurantId).collect(Collectors.toSet());
        int target = shortlist(pool).stream().filter(r -> withOrders.contains(r.id()))
                .mapToInt(r -> restaurantCutoff(pool, r)).max().orElse(now(pool));
        advanceTo(pool, Math.max(now(pool), target), true);
        return getState();
    }

    /** Moves this window's clock forward. Cutoffs, pay windows and sending happen as their minute passes. */
    public Map<String, Object> advanceClock(String poolId, int minutes) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "move the clock", "OPEN", "CUTOFF", "OPTIMISED");
        advanceTo(pool, now(pool) + Math.max(1, Math.min(120, minutes)), false);
        return getState();
    }

    /** Moves the clock to the next cutoff, pay-window end or send, whichever comes first. */
    public Map<String, Object> advanceToNextEvent(String poolId) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "move the clock", "OPEN", "CUTOFF", "OPTIMISED");
        Integer next = nextEvent(pool, Integer.MIN_VALUE);
        advanceTo(pool, next == null ? now(pool) + 1 : Math.max(now(pool), next), false);
        return getState();
    }

    private void advanceTo(HuddlePool pool, int target, boolean closeEverything) {
        Integer next;
        int guard = 0;
        while ((next = nextEvent(pool, Integer.MIN_VALUE)) != null && next <= target && guard++ < 500) {
            pool.setClockMinute(Math.max(now(pool), next));
            processEventsAt(pool, now(pool));
        }
        pool.setClockMinute(Math.max(now(pool), target));
        if (closeEverything) {
            for (HuddleRestaurant r : shortlist(pool)) {
                if ("OPEN".equals(restaurantState(pool, r.id()))) lockRestaurant(pool, r, now(pool));
            }
        }
        finishCutoffIfAllLocked(pool);
        poolRepository.save(pool);
    }

    /** Earliest restaurant cutoff, pay deadline or send time after {@code after}. */
    private Integer nextEvent(HuddlePool pool, int after) {
        var cfg = configController.current();
        List<Integer> events = new ArrayList<>();
        for (HuddleRestaurant r : shortlist(pool)) {
            String state = restaurantState(pool, r.id());
            if ("OPEN".equals(state)) events.add(restaurantCutoff(pool, r));
            if ("LOCKED".equals(state)) events.add(restaurantLockedAt(pool, r.id()) + cfg.payWindowMinutes);
        }
        for (HuddleMember m : memberRepository.findByPoolIdOrderByJoinedAtAsc(pool.getId())) {
            if ("CONFIRMED".equals(m.getStatus()) && m.getPayDeadlineMinute() != null) events.add(m.getPayDeadlineMinute());
        }
        return events.stream().filter(e -> e > after).min(Integer::compareTo).orElse(null);
    }

    private void processEventsAt(HuddlePool pool, int minute) {
        var cfg = configController.current();
        List<HuddleRestaurant> due = shortlist(pool).stream()
                .filter(r -> "OPEN".equals(restaurantState(pool, r.id())) && restaurantCutoff(pool, r) <= minute)
                .sorted(Comparator.comparingInt(r -> restaurantCutoff(pool, r)))
                .toList();
        for (HuddleRestaurant r : due) lockRestaurant(pool, r, minute);
        for (HuddleMember m : memberRepository.findByPoolIdOrderByJoinedAtAsc(pool.getId())) {
            if ("CONFIRMED".equals(m.getStatus()) && m.getPayDeadlineMinute() != null && m.getPayDeadlineMinute() <= minute) {
                dropUnpaid(pool, m);
            }
        }
        for (HuddleRestaurant r : shortlist(pool)) {
            if ("LOCKED".equals(restaurantState(pool, r.id()))
                    && restaurantLockedAt(pool, r.id()) + cfg.payWindowMinutes <= minute) {
                sendRestaurant(pool, r, minute);
            }
        }
        finishCutoffIfAllLocked(pool);
    }

    /** A restaurant's cutoff: its list locks however many joined, and its members are confirmed. */
    private void lockRestaurant(HuddlePool pool, HuddleRestaurant r, int minute) {
        var cfg = configController.current();
        setRestaurantState(pool, r.id(), "LOCKED", minute);
        List<HuddleOrderLine> lines = lines(pool);
        if (priceOf(pool, lines).lockedRestaurantIds().contains(r.id())) {
            List<HuddleOrderLine> dropped = lines.stream().filter(l -> l.getRestaurantId().equals(r.id())).toList();
            lineRepository.deleteAll(dropped);
            lineRepository.flush();
            for (HuddleOrderLine l : dropped) {
                addChat("Huddle Bot", "BOT", "NOT_UNLOCKED", String.format(
                        "%s: %s never reached 2 people by its %s cutoff, so your %s is not in this window. Order it separately.",
                        l.getMemberName(), l.getRestaurantName(), clock(minute), l.getItemName()), "Left out at cutoff");
            }
            recalculate(pool);
            lines = lines(pool);
        }
        List<HuddleOrderLine> current = lines;
        List<HuddleMember> here = memberRepository.findByPoolIdOrderByJoinedAtAsc(pool.getId()).stream()
                .filter(m -> "RESERVED".equals(m.getStatus()))
                .filter(m -> current.stream().anyMatch(l -> l.getMemberId().equals(m.getMemberId())
                        && l.getRestaurantId().equals(r.id())))
                .toList();
        if (here.isEmpty()) {
            poolRepository.save(pool);
            return;
        }
        WindowPrice price = priceOf(pool, current);
        if (price.memberCount() < pool.getMinPoolSize()) {
            offerFallback(pool, r, here, price, minute);
            return;
        }
        List<String> fees = new ArrayList<>();
        for (HuddleMember m : here) {
            MemberPrice mp = price.member(m.getMemberId()).orElse(null);
            if (mp == null) continue;
            m.setConfirmedFeeInr(mp.feeInr());
            m.setLockedFeeInr(mp.feeInr());
            m.setConfirmedAtMinute(minute);
            if (m.isSimulated()) {
                m.setStatus("PAID");
            } else {
                m.setStatus("CONFIRMED");
                m.setPayDeadlineMinute(minute + cfg.payWindowMinutes);
                createPayment(pool, m, mp, current);
                fees.add(String.format("%s ₹%.0f", m.getMemberName(), mp.feeInr()));
            }
            memberRepository.save(m);
        }
        long sims = here.stream().filter(HuddleMember::isSimulated).count();
        addChat("Huddle Bot", "BOT", "RESTAURANT_CUTOFF", String.format(
                "%s orders closed at %s with %d in the window. Confirmed, final delivery fee: %s%s. "
                        + "Pay by %s; anyone unpaid is dropped before the order is sent.",
                r.name(), clock(minute), price.memberCount(),
                fees.isEmpty() ? "none to pay" : String.join(", ", fees),
                sims > 0 ? " (+" + sims + " simulated)" : "", clock(minute + cfg.payWindowMinutes)),
                "Cutoff: " + r.name());
        poolRepository.save(pool);
    }

    /** Under the minimum at cutoff: each member chooses normal delivery or cancelling for free. */
    private void offerFallback(HuddlePool pool, HuddleRestaurant r, List<HuddleMember> members, WindowPrice price, int minute) {
        var cfg = configController.current();
        List<String> names = new ArrayList<>();
        for (HuddleMember m : members) {
            MemberPrice mp = price.member(m.getMemberId()).orElse(null);
            double normal = mp != null && mp.soloPriceInr() != null ? mp.soloPriceInr()
                    : round2(cfg.soloDeliveryFeeInr + cfg.platformFeeInr);
            m.setStatus("FALLBACK_CHOICE");
            m.setNormalDeliveryInr(normal);
            m.setNote(String.format("Only %d in the window at %s's %s cutoff (minimum %d).",
                    price.memberCount(), r.name(), clock(minute), pool.getMinPoolSize()));
            memberRepository.save(m);
            names.add(m.getMemberName());
            List<HuddleOrderLine> mine = lines(pool).stream().filter(l -> l.getMemberId().equals(m.getMemberId())).toList();
            lineRepository.deleteAll(mine);
        }
        lineRepository.flush();
        recalculate(pool);
        pool.setFallbackReason(String.format(
                "Only %d joined by %s's %s cutoff (minimum %d). Each person chooses: switch to normal delivery at about "
                        + "₹%.2f (delivery + platform fee), or cancel free.",
                price.memberCount(), r.name(), clock(minute), pool.getMinPoolSize(),
                round2(cfg.soloDeliveryFeeInr + cfg.platformFeeInr)));
        poolRepository.save(pool);
        addChat("Huddle Bot", "BOT", "FALLBACK", String.join(", ", names) + ": " + pool.getFallbackReason(), "Normal delivery or cancel");
    }

    /** Fallback branch: the member picks normal delivery at the quoted price, or cancels for free. */
    public Map<String, Object> chooseFallback(String poolId, String memberId, String choice) {
        HuddlePool pool = requirePool(poolId);
        HuddleMember m = memberRepository.findById(memberKey(pool, memberId))
                .orElseThrow(() -> new IllegalArgumentException("Not in this window: " + memberId));
        if (!"FALLBACK_CHOICE".equals(m.getStatus())) {
            throw new IllegalStateException(m.getMemberName() + " has nothing to choose.");
        }
        boolean normal = "NORMAL".equalsIgnoreCase(choice);
        m.setStatus(normal ? "NORMAL_DELIVERY" : "CANCELLED_FREE");
        memberRepository.save(m);
        addChat("Huddle Bot", "BOT", "FALLBACK_CHOICE", normal
                ? String.format("%s switched to normal delivery at ₹%.2f. It is ordered outside the window.",
                        m.getMemberName(), m.getNormalDeliveryInr())
                : m.getMemberName() + " cancelled. Nothing was charged.", normal ? "Normal delivery" : "Cancelled free");
        return getState();
    }

    /** Pay window over: an unpaid member is dropped before ordering and the host is told. */
    private void dropUnpaid(HuddlePool pool, HuddleMember m) {
        paymentRepository.findByPoolIdOrderByMemberNameAsc(pool.getId()).stream()
                .filter(p -> p.getMemberId().equals(m.getMemberId()) && "PENDING".equals(p.getStatus()))
                .forEach(p -> {
                    p.setStatus("EXPIRED");
                    p.setUpdatedAt(Instant.now());
                    paymentRepository.save(p);
                });
        lineRepository.deleteAll(lines(pool).stream().filter(l -> l.getMemberId().equals(m.getMemberId())).toList());
        lineRepository.flush();
        m.setStatus("DROPPED_UNPAID");
        m.setNote("Not paid by " + clock(m.getPayDeadlineMinute()) + ". Dropped before ordering; nothing was charged.");
        memberRepository.save(m);
        recalculate(pool);
        addChat("Huddle Bot", "BOT", "DROPPED_UNPAID", String.format(
                "Host: %s hadn't paid by %s, so they were dropped before the order was sent. Nothing was ordered for them, "
                        + "and you are not out of pocket.", m.getMemberName(), clock(m.getPayDeadlineMinute())),
                "Dropped: unpaid");
    }

    /** After the pay window the restaurant's locked list is sent (dry run). */
    private void sendRestaurant(HuddlePool pool, HuddleRestaurant r, int minute) {
        setRestaurantState(pool, r.id(), "SENT", minute);
        List<HuddleOrderLine> here = lines(pool).stream().filter(l -> l.getRestaurantId().equals(r.id())).toList();
        Set<String> memberIds = here.stream().map(HuddleOrderLine::getMemberId).collect(Collectors.toSet());
        for (HuddleMember m : memberRepository.findByPoolIdOrderByJoinedAtAsc(pool.getId())) {
            if (memberIds.contains(m.getMemberId()) && "PAID".equals(m.getStatus())) {
                m.setStatus("PREPARING");
                memberRepository.save(m);
            }
        }
        if (!here.isEmpty()) {
            addChat("Huddle Bot", "BOT", "RESTAURANT_SENT", String.format(
                    "Sent %s's order at %s (dry run): %d order(s) for %s. Cooking is timed to the window.",
                    r.name(), clock(minute), memberIds.size(), pool.getWindowLabel()), "Dry run: not placed");
        }
        poolRepository.save(pool);
    }

    /** When no restaurant is open any more: plan the runs, or fall back if nobody is pooled. */
    private void finishCutoffIfAllLocked(HuddlePool pool) {
        List<HuddleRestaurant> shortlist = shortlist(pool);
        boolean allLocked = shortlist.stream().noneMatch(r -> "OPEN".equals(restaurantState(pool, r.id())));
        if ("OPEN".equals(pool.getStatus()) && allLocked) {
            List<HuddleOrderLine> lines = lines(pool);
            moveTo(pool, "CUTOFF");
            if (lines.isEmpty()) {
                boolean anyFallback = memberRepository.findByPoolIdOrderByJoinedAtAsc(pool.getId()).stream()
                        .anyMatch(m -> m.getStatus().startsWith("FALLBACK") || "NORMAL_DELIVERY".equals(m.getStatus())
                                || "CANCELLED_FREE".equals(m.getStatus()));
                moveTo(pool, anyFallback ? "FALLBACK" : "CANCELLED");
                if (!anyFallback) pool.setFallbackReason("Nobody ordered before the cutoffs, so nothing was sent.");
                poolRepository.save(pool);
                return;
            }
            planRuns(pool, lines);
            moveTo(pool, "OPTIMISED");
            poolRepository.save(pool);
            addChat("Huddle Bot", "BOT", "OPTIMISED",
                    String.format("All orders closed. %d rider run(s) instead of %d separate deliveries.",
                            pool.getTripsAfter(), pool.getTripsBefore()),
                    "Simulated: needs Swiggy dispatch");
        }
        if ("OPTIMISED".equals(pool.getStatus())) {
            boolean allSent = shortlist.stream().noneMatch(r -> List.of("OPEN", "LOCKED").contains(restaurantState(pool, r.id())));
            boolean anyConfirmed = memberRepository.findByPoolIdOrderByJoinedAtAsc(pool.getId()).stream()
                    .anyMatch(m -> "CONFIRMED".equals(m.getStatus()));
            if (allSent && !anyConfirmed) markOrdered(pool);
        }
    }

    private void planRuns(HuddlePool pool, List<HuddleOrderLine> lines) {
        try {
            applyAssignment(pool, requestAssignment(pool, lines));
        } catch (Exception ex) {
            applyOfflineEstimate(pool, lines);
        }
        pool.setRouteApproximate(HuddleCatalogService.LIVE.equals(pool.getDataSource()));
    }

    /** Every restaurant has been sent: pickup codes go out to the members who paid. */
    private void markOrdered(HuddlePool pool) {
        List<HuddleOrderLine> lines = lines(pool);
        if (lines.isEmpty()) {
            moveTo(pool, "CANCELLED");
            pool.setFallbackReason("Nobody paid before the pay window closed, so nothing was ordered.");
            poolRepository.save(pool);
            addChat("Huddle Bot", "BOT", "CANCELLED", pool.getFallbackReason(), null);
            return;
        }
        if (soloTrips(lines) != pool.getTripsBefore()) {
            planRuns(pool, lines);  // someone was dropped: plan the runs again with who is left
        }
        moveTo(pool, "ORDERED");
        pool.setDryRun(true);
        Map<String, List<HuddleOrderLine>> byMember = new LinkedHashMap<>();
        lines.stream().filter(l -> !l.isSimulated())
                .forEach(l -> byMember.computeIfAbsent(l.getMemberId(), k -> new ArrayList<>()).add(l));
        byMember.forEach((memberId, memberLines) -> {
            if (handoverRepository.findByPoolIdAndMemberId(pool.getId(), memberId).isPresent()) return;
            GateHandover handover = new GateHandover();
            handover.setId(newId("HND"));
            handover.setPoolId(pool.getId());
            handover.setMemberId(memberId);
            handover.setMemberName(memberLines.get(0).getMemberName());
            handover.setItemsSummary(itemsSummary(memberLines));
            handover.setSecretCode(String.format("%04d", 1000 + SECRET_RANDOM.nextInt(9000)));
            handover.setStatus("PENDING");
            handover.setBagLocation("WITH_RIDER");
            handoverRepository.save(handover);
        });
        poolRepository.save(pool);
        addChat("Huddle Bot", "BOT", "ORDERED_DRY_RUN",
                "All restaurants sent. Dry run: nothing was sent to Swiggy. " + byMember.size()
                        + " private 4-digit gate pickup codes are ready.",
                "Dry run: order not placed");
    }

    private void createPayment(HuddlePool pool, HuddleMember m, MemberPrice mine, List<HuddleOrderLine> lines) {
        double food = round2(lines.stream().filter(l -> l.getMemberId().equals(m.getMemberId()))
                .mapToDouble(HuddleOrderLine::getLineTotalInr).sum());
        double total = round2(food + mine.pooledPriceInr());
        HuddlePayment p = new HuddlePayment();
        p.setId(newId("PAY"));
        p.setPoolId(pool.getId());
        p.setMemberId(m.getMemberId());
        p.setMemberName(m.getMemberName());
        p.setFoodSubtotalInr(food);
        p.setDeliveryShareInr(mine.feeInr());
        p.setPlatformFeeInr(mine.platformFeeInr());
        p.setTotalPayableInr(total);
        p.setUpiDeepLink(String.format(Locale.ROOT, "upi://pay?pa=%s&pn=%s&am=%.2f&cu=INR&tn=%s",
                urlEnc(hostVpa), urlEnc(hostName), total, urlEnc(pool.getId() + " " + m.getMemberName())));
        p.setStatus("PENDING");
        paymentRepository.save(p);
    }

    private JsonNode requestAssignment(HuddlePool pool, List<HuddleOrderLine> lines) {
        var cfg = configController.current();
        CampusGate gate = gate(pool.getGateId());

        // One order per member per restaurant: that is what takes a slot in the rider's bag.
        Map<String, List<HuddleOrderLine>> carts = new LinkedHashMap<>();
        lines.forEach(l -> carts.computeIfAbsent(l.getMemberId() + "|" + l.getRestaurantId(), k -> new ArrayList<>()).add(l));
        List<Map<String, Object>> orders = new ArrayList<>();
        for (List<HuddleOrderLine> cart : carts.values()) {
            HuddleOrderLine l = cart.get(0);
            orders.add(Map.of(
                    "order_id", l.getId(),
                    "member_id", l.getMemberId(),
                    "member_name", l.getMemberName(),
                    "restaurant_id", l.getRestaurantId(),
                    "restaurant_name", l.getRestaurantName(),
                    "restaurant_lat", l.getRestaurantLat(),
                    "restaurant_lng", l.getRestaurantLng(),
                    "prep_time_minutes", l.getPrepMinutes(),
                    "unit_load", 1,
                    "item_count", Math.max(1, cart.stream().mapToInt(HuddleOrderLine::getQuantity).sum())));
        }
        List<Map<String, Object>> riders = new ArrayList<>();
        for (SimulatedRider r : riderRepository.findAll()) {
            riders.add(Map.of(
                    "rider_id", r.getId(),
                    "name", r.getName(),
                    "start_lat", r.getCurrentLat(),
                    "start_lng", r.getCurrentLng(),
                    "capacity", cfg.riderRunCapacity,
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
        body.put("min_pool_size", 1);  // the minimum is applied at each restaurant's cutoff
        body.put("max_orders_per_run", cfg.riderRunCapacity);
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

    /** JSON for a stored column: a very big window keeps only as many entries as the column can hold. */
    private String fitJson(List<JsonNode> items, int maxChars) throws Exception {
        List<JsonNode> kept = new ArrayList<>(items);
        String json = objectMapper.writeValueAsString(kept);
        while (json.length() > maxChars && !kept.isEmpty()) {
            kept.remove(kept.size() - 1);
            json = objectMapper.writeValueAsString(kept);
        }
        return json;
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
        int pickups = 0;
        JsonNode runs = res.path("runs");
        for (int i = 0; i < runs.size(); i++) {
            JsonNode run = runs.get(i);
            breakdowns.add((runs.size() > 1 ? "Run " + (i + 1) + ": " : "") + run.path("payout_breakdown").asText());
            run.path("cook_schedules").forEach(cooks::add);
            pickups += run.path("cook_schedules").size();
            run.path("route_stops").forEach(stops::add);
            arrival = Math.max(arrival, run.path("gate_arrival_minute").asInt(arrival));
        }
        String breakdown = String.join("; ", breakdowns);
        if (breakdown.length() > 380) {
            // A big window has many runs; keep the stored line short and give the totals.
            breakdown = String.format(Locale.ROOT, "%d runs: %d pickup(s) and %d gate drop(s), rider payout ₹%.0f in total",
                    runs.size(), pickups, runs.size(), pool.getRiderPayoutInr());
        }
        pool.setPayoutBreakdown(breakdown);
        pool.setPickupCount(pickups);
        pool.setCookSchedulesJson(fitJson(cooks, 7900));
        pool.setRouteStopsJson(fitJson(stops, 15900));
        pool.setPlannedArrivalMinute(arrival);
    }

    /** Used when the optimiser service is down. It is labelled as an estimate and has no schedule. */
    private void applyOfflineEstimate(HuddlePool pool, List<HuddleOrderLine> lines) {
        int items = lines.stream().mapToInt(HuddleOrderLine::getQuantity).sum();
        HuddlePricingService.RunPlan plan = priceOf(pool, lines).plan();
        int pickups = Math.max(1, plan.pickups());
        int runs = Math.max(1, plan.runs());
        pool.setPickupCount(pickups);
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

    /**
     * Host's "send the order": closes every pay window. Unpaid members are dropped first, then each
     * restaurant's list is sent (dry run) and pickup codes go out.
     */
    public Map<String, Object> hostConfirmDryRunAndGenerateSplitPay(String poolId) {
        HuddlePool pool = requirePool(poolId);
        if ("OPEN".equals(pool.getStatus())) {
            triggerCutoffAndOptimize(poolId);
            pool = requirePool(poolId);
        }
        requireStatus(pool, "send the order", "OPTIMISED");
        var cfg = configController.current();
        HuddlePool p = pool;
        int lastSend = shortlist(p).stream().filter(r -> "LOCKED".equals(restaurantState(p, r.id())))
                .mapToInt(r -> restaurantLockedAt(p, r.id()) + cfg.payWindowMinutes).max().orElse(now(p));
        advanceTo(p, Math.max(now(p), lastSend), false);
        return getState();
    }

    public Map<String, Object> updatePaymentStatus(String paymentId, String nextStatus) {
        HuddlePayment pay = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new IllegalArgumentException("Payment not found: " + paymentId));
        boolean allowed = ("PENDING".equals(pay.getStatus()) && "MARKED_PAID".equals(nextStatus))
                || ("MARKED_PAID".equals(pay.getStatus()) && "HOST_CONFIRMED".equals(nextStatus));
        if ("EXPIRED".equals(pay.getStatus())) {
            throw new IllegalStateException("The pay window closed and " + pay.getMemberName() + " was dropped before ordering.");
        }
        if (!allowed) {
            throw new IllegalStateException("A payment goes pending → I paid → host confirmed.");
        }
        pay.setStatus(nextStatus);
        pay.setUpdatedAt(Instant.now());
        paymentRepository.save(pay);
        memberRepository.findById(pay.getPoolId() + "|" + pay.getMemberId()).ifPresent(m -> {
            if ("CONFIRMED".equals(m.getStatus())) {
                m.setStatus("PAID");
                memberRepository.save(m);
            }
        });
        HuddlePool pool = requirePool(pay.getPoolId());
        finishCutoffIfAllLocked(pool);
        poolRepository.save(pool);
        return getState();
    }

    // ---- delivery, runner, on-time promise -------------------------------------------------------

    public Map<String, Object> dispatch(String poolId) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "dispatch", "ORDERED");
        lines(pool).stream().filter(HuddleOrderLine::isUnavailable)
                .forEach(l -> resolveUnavailableLine(pool, l, "REFUND", null));
        moveTo(pool, "DISPATCHED");
        setMemberStatuses(pool, List.of("PREPARING", "PAID"), "ON_THE_WAY");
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
                h.setBagLocation("AT_GATE");
                handoverRepository.save(h);
            }
        }
        setMemberStatuses(pool, List.of("ON_THE_WAY"), "ARRIVED");
        String walk = String.format(
                "Everyone walk to %s now with your private 4-digit code. After %d minutes your bag goes to your "
                        + "delegate or the floor runner, or onto the gate shelf. No fines.",
                pool.getGateName(), configController.current().pickupGraceMinutes);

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
            setMemberStatuses(pool, List.of("ARRIVED"), "COLLECTED");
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
            syncDelegateRunner(pool, null);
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
        // The delegate is the floor runner: they carry bags up and get the proposed reward.
        FloorRunnerAssignment runner = syncDelegateRunner(pool, trustedMemberId);
        addChat("Huddle Bot", "BOT", "DELEGATE_ASSIGNED",
                handover.getMemberName() + " entrusted " + trustedName + " to pick up their bag at "
                        + pool.getGateName() + ". The code went privately to " + trustedName + ". "
                        + (runner.getMemberId().equals(trustedMemberId)
                        ? trustedName + " is the floor runner: " + runner.getRewardLabel() + "."
                        : runner.getRunnerName() + " is the floor runner."), null);
        return getState();
    }

    /**
     * Keeps the floor runner in step with delegation: a runner who came from delegation and no longer holds
     * anyone's bag stands down; with no runner, the newest delegate becomes it. A volunteer runner stays.
     */
    private FloorRunnerAssignment syncDelegateRunner(HuddlePool pool, String newDelegateId) {
        var cfg = configController.current();
        Set<String> delegates = handoverRepository.findByPoolIdOrderByMemberNameAsc(pool.getId()).stream()
                .map(GateHandover::getTrustedMemberId).filter(Objects::nonNull).collect(Collectors.toSet());
        FloorRunnerAssignment runner = runnerRepository.findByPoolId(pool.getId()).orElse(null);
        if (runner != null && runner.getId().startsWith("RUND") && "ASSIGNED".equals(runner.getStatus())
                && !delegates.contains(runner.getMemberId())) {
            runnerRepository.delete(runner);
            runnerRepository.flush();
            runner = null;
            pool.setRunnerStatus("NONE");
        }
        if (runner == null && newDelegateId != null) {
            String name = handoverRepository.findByPoolIdOrderByMemberNameAsc(pool.getId()).stream()
                    .filter(h -> newDelegateId.equals(h.getTrustedMemberId())).map(GateHandover::getTrustedMemberName)
                    .findFirst().orElse(newDelegateId);
            runner = new FloorRunnerAssignment();
            runner.setId(newId("RUND"));
            runner.setPoolId(pool.getId());
            runner.setMemberId(newDelegateId);
            runner.setRunnerName(name);
            runner.setRewardInr(cfg.runnerRewardInr);
            runner.setRewardLabel(String.format("+₹%.0f Swiggy Money (proposed)", cfg.runnerRewardInr));
            runner.setStatus("ASSIGNED");
            runnerRepository.save(runner);
            pool.setRunnerStatus("ASSIGNED");
        }
        poolRepository.save(pool);
        return runner;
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
        applyGracePeriod(pool);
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

        int lateMins = gateWaitMinutes(pool);
        double lateFee = 0.0;  // no fines: after the grace period the bag moves, nobody is charged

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

        String from = handover.getBagLocation();
        handover.setStatus("COLLECTED");
        handover.setCollectedByMemberId(collectorId);
        handover.setCollectedByName(collectorLabel);
        handover.setDelayMinutes(lateMins);
        handover.setLateFeeInr(lateFee);
        handover.setCollectedAt(Instant.now());
        handoverRepository.save(handover);
        memberRepository.findById(memberKey(pool, memberId)).ifPresent(m -> {
            m.setStatus("COLLECTED");
            memberRepository.save(m);
        });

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
        String where = "ON_SHELF".equals(from) ? " from the gate shelf"
                : "WITH_DELEGATE".equals(from) || "WITH_RUNNER".equals(from) ? " from the runner" : "";
        String msg = String.format("%s collected %s%s at %s (code verified%s).", collectorLabel, whose, where,
                pool.getGateName(), lateMins > 0 ? ", " + lateMins + " min after the rider" : "");
        addChat("Huddle Bot", "BOT", "PICKUP_VERIFIED", msg, "Code verified");
        return getState();
    }

    private int gateWaitMinutes(HuddlePool pool) {
        if (pool.getArrivedAt() == null) return 0;
        long real = Math.max(0, Duration.between(pool.getArrivedAt(), Instant.now()).toMinutes());
        int sim = pool.getSimClockOffsetMinutes() != null ? Math.max(0, pool.getSimClockOffsetMinutes()) : 0;
        return (int) Math.min(120, real + sim);
    }

    /**
     * After the grace period an uncollected bag goes to the owner's delegate, else the floor runner,
     * else the gate shelf. It still needs the owner's code. Nobody is fined.
     */
    private void applyGracePeriod(HuddlePool pool) {
        var cfg = configController.current();
        if (pool.getArrivedMinute() == null || gateWaitMinutes(pool) < cfg.pickupGraceMinutes) return;
        FloorRunnerAssignment runner = runnerRepository.findByPoolId(pool.getId()).orElse(null);
        List<String> moved = new ArrayList<>();
        for (GateHandover h : handoverRepository.findByPoolIdOrderByMemberNameAsc(pool.getId())) {
            if ("COLLECTED".equals(h.getStatus()) || !"AT_GATE".equals(h.getBagLocation())) continue;
            if (h.getTrustedMemberId() != null) {
                h.setBagLocation("WITH_DELEGATE");
                moved.add(h.getMemberName() + "'s bag → " + h.getTrustedMemberName());
            } else if (runner != null && !runner.getMemberId().equals(h.getMemberId())) {
                h.setBagLocation("WITH_RUNNER");
                moved.add(h.getMemberName() + "'s bag → " + runner.getRunnerName() + " (runner)");
            } else {
                h.setBagLocation("ON_SHELF");
                moved.add(h.getMemberName() + "'s bag → gate shelf");
            }
            handoverRepository.save(h);
        }
        if (!moved.isEmpty()) {
            addChat("Huddle Bot", "BOT", "GRACE_OVER", String.format(
                    "%d-minute grace is over. %s. Collect with your code any time; there is no fine.",
                    cfg.pickupGraceMinutes, String.join("; ", moved)), "No late fee");
        }
    }

    // ---- item or restaurant unavailable after confirmation -------------------------------------------------

    /**
     * Demo: the restaurant reports an item (or, with no item, everything it makes) unavailable after the
     * lists locked. Only the members who ordered it choose a swap or a refund; the window continues.
     */
    public Map<String, Object> markUnavailable(String poolId, String restaurantId, String menuItemId) {
        HuddlePool pool = requirePool(poolId);
        requireStatus(pool, "report an unavailable item", "OPEN", "CUTOFF", "OPTIMISED", "ORDERED");
        List<HuddleOrderLine> hit = lines(pool).stream()
                .filter(l -> !"OPEN".equals(restaurantState(pool, l.getRestaurantId())))
                .filter(l -> menuItemId != null && !menuItemId.isBlank()
                        ? l.getMenuItemId().equals(menuItemId)
                        : l.getRestaurantId().equals(restaurantId))
                .toList();
        if (hit.isEmpty()) {
            throw new IllegalStateException("Nothing confirmed uses that item. Only orders after a restaurant's cutoff can be affected.");
        }
        hit.forEach(l -> {
            l.setUnavailable(true);
            lineRepository.save(l);
        });
        String what = menuItemId != null && !menuItemId.isBlank() ? hit.get(0).getItemName() : "Everything from " + hit.get(0).getRestaurantName();
        addChat("Huddle Bot", "BOT", "UNAVAILABLE", String.format(
                "%s is no longer available. %s: swap it or take a refund. Everyone else's order is unchanged and the window goes ahead.",
                what, hit.stream().map(HuddleOrderLine::getMemberName).distinct().collect(Collectors.joining(", "))),
                "Swap or refund");
        return getState();
    }

    public Map<String, Object> resolveUnavailable(String poolId, String lineId, String action, String newMenuItemId) {
        HuddlePool pool = requirePool(poolId);
        HuddleOrderLine line = lineRepository.findById(lineId).filter(l -> l.getPoolId().equals(poolId))
                .orElseThrow(() -> new IllegalArgumentException("Order line not found: " + lineId));
        if (!line.isUnavailable()) throw new IllegalStateException("That item is available.");
        resolveUnavailableLine(pool, line, action, newMenuItemId);
        return getState();
    }

    private void resolveUnavailableLine(HuddlePool pool, HuddleOrderLine line, String action, String newMenuItemId) {
        HuddlePayment pay = paymentRepository.findByPoolIdOrderByMemberNameAsc(pool.getId()).stream()
                .filter(p -> p.getMemberId().equals(line.getMemberId()) && !"EXPIRED".equals(p.getStatus()))
                .findFirst().orElse(null);
        HuddleMember member = memberRepository.findById(memberKey(pool, line.getMemberId())).orElse(null);
        if ("SWAP".equalsIgnoreCase(action)) {
            MenuItemEntity item = catalog.item(newMenuItemId)
                    .filter(i -> i.getRestaurantId().equals(line.getRestaurantId()))
                    .orElseThrow(() -> new IllegalArgumentException("Pick a swap from the same restaurant."));
            double before = line.getLineTotalInr();
            line.setMenuItemId(item.getId());
            line.setItemName(item.getName());
            line.setUnitPriceInr(item.getPriceInr());
            line.setLineTotalInr(round2(item.getPriceInr() * line.getQuantity()));
            line.setUnavailable(false);
            lineRepository.save(line);
            double diff = round2(line.getLineTotalInr() - before);
            if (pay != null) {
                pay.setFoodSubtotalInr(round2(pay.getFoodSubtotalInr() + diff));
                pay.setTotalPayableInr(round2(pay.getTotalPayableInr() + diff));
                paymentRepository.save(pay);
            }
            addChat("Huddle Bot", "BOT", "SWAPPED", String.format("%s swapped to %s%s.", line.getMemberName(), item.getName(),
                    diff == 0 ? "" : diff > 0 ? String.format(" (₹%.0f more)", diff) : String.format(" (₹%.0f back)", -diff)), null);
        } else {
            double refund = line.getLineTotalInr();
            lineRepository.delete(line);
            lineRepository.flush();
            boolean nothingLeft = lines(pool).stream().noneMatch(l -> l.getMemberId().equals(line.getMemberId()));
            if (nothingLeft && pay != null) refund = pay.getTotalPayableInr();
            if (pay != null) {
                pay.setFoodSubtotalInr(round2(Math.max(0, pay.getFoodSubtotalInr() - line.getLineTotalInr())));
                pay.setTotalPayableInr(round2(Math.max(0, pay.getTotalPayableInr() - refund)));
                paymentRepository.save(pay);
            }
            if (member != null) {
                member.setRefundedInr(round2((member.getRefundedInr() == null ? 0 : member.getRefundedInr()) + refund));
                if (nothingLeft) member.setStatus("REFUNDED");
                memberRepository.save(member);
            }
            if (nothingLeft) {
                handoverRepository.findByPoolIdAndMemberId(pool.getId(), line.getMemberId()).ifPresent(handoverRepository::delete);
            }
            addChat("Huddle Bot", "BOT", "REFUNDED", String.format("%s refunded ₹%.2f for %s%s.", line.getMemberName(), refund,
                    line.getItemName(), nothingLeft ? ", including their delivery and platform fee" : ""), "Refund");
            recalculate(pool);
        }
        handoverRepository.findByPoolIdAndMemberId(pool.getId(), line.getMemberId()).ifPresent(h -> {
            h.setItemsSummary(itemsSummary(lines(pool).stream().filter(l -> l.getMemberId().equals(line.getMemberId())).toList()));
            handoverRepository.save(h);
        });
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
        payAllForDemo(poolId);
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

    /** Simulator: every confirmed member pays and the host confirms it. */
    public Map<String, Object> payAllForDemo(String poolId) {
        for (HuddlePayment p : paymentRepository.findByPoolIdOrderByMemberNameAsc(poolId)) {
            if ("PENDING".equals(p.getStatus())) updatePaymentStatus(p.getId(), "MARKED_PAID");
            if ("MARKED_PAID".equals(p.getStatus())) updatePaymentStatus(p.getId(), "HOST_CONFIRMED");
        }
        return getState();
    }

    /**
     * Demo of the pricing at scale: 100 simulated students across four restaurants (40/30/20/10). With
     * 12-order bags this needs about 9 rider runs and 12 pickups.
     */
    public Map<String, Object> triggerDemoHundredScenario() {
        String poolId = "HUD-HUNDRED-DEMO";
        deletePool(poolId);
        HuddlePool pool = createWindowPool(poolId, CHAT_GATE_ID, 120, "MANUAL", null, 3.0, true);
        List<HuddleRestaurant> four = shortlist(pool).stream().limit(4).toList();
        int[] sizes = {40, 30, 20, 10};
        int n = 0;
        for (int r = 0; r < four.size(); r++) {
            List<MenuItemEntity> menu = catalog.menu(four.get(r).id(), pool.getDataSource());
            for (int i = 0; i < sizes[r]; i++) {
                n++;
                saveLine(pool, "SIM-" + n, "Neighbour " + n, four.get(r), menu.get(n % menu.size()), 1, "", r > 0, true);
            }
        }
        recalculate(pool);
        addChat("Simulator", "SYSTEM", "SIM_JOINS", String.format(
                "100 simulated students joined %s across %d restaurants. No cap: full bags add rider runs.",
                pool.getWindowLabel(), four.size()), "Simulated");
        return getState();
    }

    private void addSampleOrders(HuddlePool pool, Map<String, String> students) {
        MenuItemEntity item = catalog.menu(pool.getPrimaryRestaurantId(), pool.getDataSource()).get(0);
        new TreeMap<>(students).forEach((id, name) -> addMatchedItemToPool(pool.getId(), id, name, item, 1, "", false));
    }

    private void deletePool(String poolId) {
        creditRepository.deleteAll(creditRepository.findByPoolIdOrderByIssuedAtAsc(poolId));
        memberRepository.deleteAll(memberRepository.findByPoolIdOrderByJoinedAtAsc(poolId));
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
        int items = active.stream().mapToInt(HuddleOrderLine::getQuantity).sum();
        FloorRunnerAssignment runner = runnerRepository.findByPoolId(p.getId()).orElse(null);
        List<GateHandover> handovers = handoverRepository.findByPoolIdOrderByMemberNameAsc(p.getId());

        boolean assigned = p.getTripsAfter() > 0 && !"FALLBACK".equals(p.getStatus());
        int runs = assigned ? p.getTripsAfter() : price.plan().runs();
        int pickups = assigned && p.getPickupCount() != null ? p.getPickupCount() : price.plan().pickups();
        double riderPay = assigned ? p.getRiderPayoutInr() : pricingService.riderPay(runs, pickups, items);

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("pool", p);
        row.put("lines", lines);
        row.put("payments", paymentRepository.findByPoolIdOrderByMemberNameAsc(p.getId()));
        row.put("runner", runner);
        row.put("handovers", handovers);
        row.put("pickupGraceMinutes", cfg.pickupGraceMinutes);
        row.put("runnerRewardInr", cfg.runnerRewardInr);
        row.put("payWindowMinutes", cfg.payWindowMinutes);
        row.put("credits", creditRepository.findByPoolIdOrderByIssuedAtAsc(p.getId()));
        row.put("effectiveMembers", members);
        row.put("simulatedMembers", p.getSimulatedExternalJoins());
        row.put("distinctPickups", pickups);
        row.put("feeLadder", pricingService.buildFeeLadder(members));
        row.put("members", price.members());
        row.put("memberStates", memberStates(p, price));
        row.put("pending", price.pending());
        row.put("joinFeeInr", price.joinFeeInr());
        row.put("economics", "FALLBACK".equals(p.getStatus()) || active.isEmpty() ? null
                : pricingService.economics(price, runs, pickups, riderPay,
                        runner != null ? runner.getRewardInr() : 0, p.getIssuedCreditInr()));
        Map<String, Object> plan = new LinkedHashMap<>();
        plan.put("runs", runs);
        plan.put("pickups", pickups);
        plan.put("bagCapacity", cfg.riderRunCapacity);
        plan.put("deliveryCostInr", pricingService.deliveryCost(pickups, runs));
        plan.put("bags", price.plan().bags());
        plan.put("label", "Illustrative assumption");
        row.put("runPlan", plan);
        row.put("restaurants", restaurantRows(p, lines, price));
        row.put("hostOrders", hostOrders(p, active));
        row.put("curatedRestaurants", shortlist(p));
        row.put("cookSchedules", parseJsonList(p.getCookSchedulesJson()));
        row.put("routeStops", parseJsonList(p.getRouteStopsJson()));
        row.put("quotes", parseJsonList(p.getQuoteJson()));
        Map<String, Object> times = new LinkedHashMap<>();
        Set<String> inWindow = lines.stream().map(HuddleOrderLine::getRestaurantId).collect(Collectors.toSet());
        inWindow.add(p.getPrimaryRestaurantId());
        int lastCutoff = shortlist(p).stream().filter(r -> inWindow.contains(r.id()))
                .mapToInt(r -> restaurantCutoff(p, r)).max().orElse(p.getCutoffMinuteOffset());
        times.put("now", clock(now(p)));
        times.put("nowMinute", now(p));
        times.put("cutoff", clock(lastCutoff));
        times.put("start", clock(p.getStartMinuteOffset()));
        times.put("end", clock(p.getEndMinuteOffset()));
        times.put("plannedArrival", p.getPlannedArrivalMinute() == null ? null : clock(p.getPlannedArrivalMinute()));
        times.put("arrived", p.getArrivedMinute() == null ? null : clock(p.getArrivedMinute()));
        Integer next = List.of("OPEN", "CUTOFF", "OPTIMISED").contains(p.getStatus()) ? nextEvent(p, Integer.MIN_VALUE) : null;
        times.put("nextEvent", next == null ? null : clock(next));
        row.put("times", times);
        return row;
    }

    /** Each restaurant's own clock and capacity. */
    private List<Map<String, Object>> restaurantRows(HuddlePool p, List<HuddleOrderLine> lines, WindowPrice price) {
        var cfg = configController.current();
        List<Map<String, Object>> out = new ArrayList<>();
        for (HuddleRestaurant r : shortlist(p)) {
            long count = lines.stream().filter(l -> l.getRestaurantId().equals(r.id()))
                    .map(HuddleOrderLine::getMemberId).distinct().count();
            int cutoff = restaurantCutoff(p, r);
            String state = restaurantState(p, r.id());
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", r.id());
            row.put("name", r.name());
            row.put("prepMinutes", r.prepMinutes());
            row.put("travelMinutes", travelMinutes(r));
            row.put("cutoffMinute", cutoff);
            row.put("cutoff", clock(cutoff));
            row.put("closesInMinutes", "OPEN".equals(state) ? Math.max(0, cutoff - now(p)) : null);
            row.put("state", state);
            row.put("members", count);
            row.put("capacity", cfg.restaurantCapacityPerWindow);
            row.put("full", count >= cfg.restaurantCapacityPerWindow);
            row.put("waiting", price.lockedRestaurantIds().contains(r.id()));
            row.put("inWindow", count > 0 && !price.lockedRestaurantIds().contains(r.id()));
            row.put("sentAt", "SENT".equals(state) ? clock(restaurantLockedAt(p, r.id())) : null);
            out.add(row);
        }
        return out;
    }

    /**
     * Prototype-only Swiggy MCP limit: one account orders from one restaurant per cart, up to the cart cap,
     * so the host's order is split into several carts under the same window.
     */
    private List<Map<String, Object>> hostOrders(HuddlePool p, List<HuddleOrderLine> active) {
        double cap = configController.current().mcpCartCapInr;
        Map<String, Map<String, Double>> byRestaurant = new LinkedHashMap<>();
        Map<String, String> names = new HashMap<>();
        for (HuddleOrderLine l : active) {
            byRestaurant.computeIfAbsent(l.getRestaurantId(), k -> new LinkedHashMap<>())
                    .merge(l.getMemberId(), l.getLineTotalInr(), Double::sum);
            names.put(l.getRestaurantId(), l.getRestaurantName());
        }
        List<Map<String, Object>> out = new ArrayList<>();
        byRestaurant.forEach((restaurantId, carts) -> {
            List<double[]> bins = new ArrayList<>();  // [total, members]
            for (double cart : carts.values()) {
                double[] bin = bins.stream().filter(b -> b[0] + cart <= cap + 1e-9).findFirst().orElse(null);
                if (bin == null) {
                    bin = new double[]{0, 0};
                    bins.add(bin);
                }
                bin[0] += cart;
                bin[1] += 1;
            }
            for (int i = 0; i < bins.size(); i++) {
                Map<String, Object> o = new LinkedHashMap<>();
                o.put("restaurantId", restaurantId);
                o.put("restaurantName", names.get(restaurantId));
                o.put("part", i + 1);
                o.put("parts", bins.size());
                o.put("totalInr", round2(bins.get(i)[0]));
                o.put("members", (int) bins.get(i)[1]);
                o.put("label", "Demo constraint");
                out.add(o);
            }
        });
        return out;
    }

    private List<Map<String, Object>> memberStates(HuddlePool p, WindowPrice price) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (HuddleMember m : memberRepository.findByPoolIdOrderByJoinedAtAsc(p.getId())) {
            if (m.isSimulated()) continue;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("memberId", m.getMemberId());
            row.put("memberName", m.getMemberName());
            row.put("status", m.getStatus());
            row.put("label", STATUS_LABELS.getOrDefault(m.getStatus(), m.getStatus()));
            row.put("feeInr", m.getConfirmedFeeInr() != null ? m.getConfirmedFeeInr()
                    : price.member(m.getMemberId()).map(MemberPrice::feeInr).orElse(null));
            row.put("lockedFeeInr", m.getLockedFeeInr());
            row.put("confirmedFeeInr", m.getConfirmedFeeInr());
            row.put("payBy", m.getPayDeadlineMinute() == null ? null : clock(m.getPayDeadlineMinute()));
            row.put("normalDeliveryInr", m.getNormalDeliveryInr());
            row.put("refundedInr", m.getRefundedInr());
            row.put("note", m.getNote());
            out.add(row);
        }
        return out;
    }

    private static final Map<String, String> STATUS_LABELS = Map.ofEntries(
            Map.entry("RESERVED", "Reserved"),
            Map.entry("CONFIRMED", "Confirmed"),
            Map.entry("PAID", "Paid"),
            Map.entry("PREPARING", "Preparing"),
            Map.entry("ON_THE_WAY", "On the way"),
            Map.entry("ARRIVED", "Arrived"),
            Map.entry("COLLECTED", "Collected"),
            Map.entry("DROPPED_UNPAID", "Dropped: not paid"),
            Map.entry("FALLBACK_CHOICE", "Too few joined: choose"),
            Map.entry("NORMAL_DELIVERY", "Normal delivery"),
            Map.entry("CANCELLED_FREE", "Cancelled free"),
            Map.entry("REFUNDED", "Refunded"));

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

    /**
     * Recomputes the window and keeps price locks: a member's fee only ever drops from the fee they were
     * shown, unless they themselves order from a new restaurant.
     */
    private void recalculate(HuddlePool pool) {
        List<HuddleOrderLine> lines = lines(pool);
        WindowPrice raw = rawPriceOf(pool, lines);
        Map<String, HuddleMember> states = new HashMap<>();
        memberRepository.findByPoolIdOrderByJoinedAtAsc(pool.getId()).forEach(m -> states.put(m.getMemberId(), m));
        for (MemberPrice mp : raw.members()) {
            String key = lines.stream().filter(l -> l.getMemberId().equals(mp.memberId())
                            && !raw.lockedRestaurantIds().contains(l.getRestaurantId()))
                    .map(HuddleOrderLine::getRestaurantId).distinct().sorted().collect(Collectors.joining(","));
            HuddleMember m = states.get(mp.memberId());
            if (m == null) {
                m = new HuddleMember(pool.getId(), mp.memberId(), mp.memberName(), mp.simulated());
            } else if (List.of("DROPPED_UNPAID", "CANCELLED_FREE").contains(m.getStatus())) {
                m.setStatus("RESERVED");  // re-joined while the restaurant is still open
                m.setLockedFeeInr(null);
            }
            if (!"RESERVED".equals(m.getStatus())) continue;
            if (m.getLockedFeeInr() == null || !key.equals(m.getLockKey())) {
                m.setLockedFeeInr(mp.feeInr());
                m.setLockKey(key);
            } else {
                m.setLockedFeeInr(Math.min(m.getLockedFeeInr(), mp.feeInr()));
            }
            memberRepository.save(m);
        }
        // Reserved members who no longer have anything in the window left for free.
        Set<String> present = raw.members().stream().map(MemberPrice::memberId).collect(Collectors.toSet());
        Set<String> pendingOnly = raw.pending().stream().map(Pending::memberId).collect(Collectors.toSet());
        states.values().stream()
                .filter(m -> "RESERVED".equals(m.getStatus()) && !present.contains(m.getMemberId())
                        && !pendingOnly.contains(m.getMemberId()))
                .forEach(memberRepository::delete);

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

    private WindowPrice rawPriceOf(HuddlePool pool, List<HuddleOrderLine> lines) {
        return pricingService.price(cartLines(lines), pool.getPrimaryRestaurantId(),
                HuddleCatalogService.LIVE.equals(pool.getDataSource()), realPrices(pool, lines), Map.of());
    }

    /** Prices with locks applied; a confirmed member's fee is final. */
    private WindowPrice priceOf(HuddlePool pool, List<HuddleOrderLine> lines) {
        Map<String, Double> locks = new HashMap<>();
        Map<String, Double> finals = new HashMap<>();
        for (HuddleMember m : memberRepository.findByPoolIdOrderByJoinedAtAsc(pool.getId())) {
            if (m.getConfirmedFeeInr() != null) finals.put(m.getMemberId(), m.getConfirmedFeeInr());
            else if (m.getLockedFeeInr() != null) locks.put(m.getMemberId(), m.getLockedFeeInr());
        }
        WindowPrice price = pricingService.price(cartLines(lines), pool.getPrimaryRestaurantId(),
                HuddleCatalogService.LIVE.equals(pool.getDataSource()), realPrices(pool, lines), locks);
        if (finals.isEmpty()) return price;
        List<MemberPrice> members = price.members().stream().map(mp -> {
            Double fee = finals.get(mp.memberId());
            if (fee == null) return mp;
            double pooled = round2(fee + mp.platformFeeInr());
            return new MemberPrice(mp.memberId(), mp.memberName(), mp.simulated(), mp.carts(), fee, mp.platformFeeInr(),
                    pooled, mp.soloPriceInr(), mp.soloPriceInr() == null ? null : round2(mp.soloPriceInr() - pooled),
                    mp.costShareInr(), fee);
        }).toList();
        return new WindowPrice(members, price.pending(), price.lockedRestaurantIds(), price.activeLines(),
                price.joinFeeInr(), price.plan(), price.deliveryCostInr());
    }

    private static List<CartLine> cartLines(List<HuddleOrderLine> lines) {
        return lines.stream()
                .map(l -> new CartLine(l.getMemberId(), l.getMemberName(), l.getRestaurantId(),
                        l.getQuantity(), l.getLineTotalInr(), l.isSimulated()))
                .toList();
    }

    // ---- clocks and restaurant state ----------------------------------------------------------------------

    private int now(HuddlePool pool) {
        return pool.getClockMinute() != null ? pool.getClockMinute() : pool.getCutoffMinuteOffset();
    }

    private static int travelMinutes(HuddleRestaurant r) {
        return Math.max(1, r.deliveryTimeMinutes() - r.prepMinutes());
    }

    /** Window start − (prep time + travel time + buffer). The buffer covers the pay window. */
    private int restaurantCutoff(HuddlePool pool, HuddleRestaurant r) {
        return pool.getStartMinuteOffset() - (r.prepMinutes() + travelMinutes(r) + configController.current().cutoffBufferMinutes);
    }

    private Map<String, Map<String, Object>> restaurantStates(HuddlePool pool) {
        if (pool.getRestaurantStateJson() == null || pool.getRestaurantStateJson().isBlank()) return new LinkedHashMap<>();
        try {
            return objectMapper.readValue(pool.getRestaurantStateJson(), new TypeReference<>() {});
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    /** OPEN, LOCKED (cutoff reached, pay window running) or SENT. */
    private String restaurantState(HuddlePool pool, String restaurantId) {
        Map<String, Object> st = restaurantStates(pool).get(restaurantId);
        if (st != null) return String.valueOf(st.get("state"));
        return "OPEN".equals(pool.getStatus()) ? "OPEN" : "SENT";
    }

    private int restaurantLockedAt(HuddlePool pool, String restaurantId) {
        Map<String, Object> st = restaurantStates(pool).get(restaurantId);
        return st != null && st.get("lockedAt") instanceof Number n ? n.intValue() : now(pool);
    }

    private void setRestaurantState(HuddlePool pool, String restaurantId, String state, int minute) {
        Map<String, Map<String, Object>> all = restaurantStates(pool);
        Map<String, Object> st = all.computeIfAbsent(restaurantId, k -> new LinkedHashMap<>());
        st.put("state", state);
        if ("LOCKED".equals(state)) st.put("lockedAt", minute);
        if ("SENT".equals(state)) st.put("sentAt", minute);
        try {
            pool.setRestaurantStateJson(objectMapper.writeValueAsString(all));
        } catch (Exception e) {
            throw new IllegalStateException("Could not store the restaurant state.");
        }
    }

    /** "Royal Spice orders close 8:12 PM (in 22 min)." */
    private String closesText(HuddlePool pool, String restaurantId) {
        return shortlist(pool).stream().filter(r -> r.id().equals(restaurantId)).findFirst()
                .map(r -> {
                    int cutoff = restaurantCutoff(pool, r);
                    int left = cutoff - now(pool);
                    return "OPEN".equals(restaurantState(pool, r.id()))
                            ? String.format("%s orders close %s (in %d min).", r.name(), clock(cutoff), Math.max(0, left))
                            : r.name() + " orders are closed.";
                })
                .orElse("");
    }

    /** Joining after cutoff: offer the next window at this gate, or normal delivery. */
    private String lateJoinText(HuddlePool pool, String restaurantName, String memberName) {
        var cfg = configController.current();
        HuddlePool next = poolRepository.findAllByOrderByCreatedAtAsc().stream()
                .filter(p -> "OPEN".equals(p.getStatus()) && p.getGateId().equals(pool.getGateId())
                        && p.getStartMinuteOffset() > pool.getStartMinuteOffset())
                .findFirst().orElse(null);
        String what = restaurantName == null ? "orders for " + pool.getWindowLabel() + " are closed"
                : restaurantName + " orders for " + clock(pool.getStartMinuteOffset()) + " have closed";
        return String.format("%s, %s. %s, or order normally at about ₹%.2f (delivery + platform fee).", memberName, what,
                next != null ? "Join the " + next.getWindowLabel() + " window"
                        : "Start the next window (\"anyone up for rolls at 10?\")",
                round2(cfg.soloDeliveryFeeInr + cfg.platformFeeInr));
    }

    /** Restaurants whose orders count in the window (the first one, and any that reached 2 members). */
    private List<String> activeRestaurants(HuddlePool pool, List<HuddleOrderLine> lines) {
        Set<String> locked = priceOf(pool, lines).lockedRestaurantIds();
        List<String> out = new ArrayList<>();
        lines.stream().map(HuddleOrderLine::getRestaurantId).distinct().filter(r -> !locked.contains(r)).forEach(out::add);
        return out;
    }

    private String restaurantName(HuddlePool pool, String restaurantId) {
        return shortlist(pool).stream().filter(r -> r.id().equals(restaurantId)).map(HuddleRestaurant::name)
                .findFirst().orElse(restaurantId);
    }

    private static String memberKey(HuddlePool pool, String memberId) {
        return pool.getId() + "|" + memberId;
    }

    private static String itemsSummary(List<HuddleOrderLine> lines) {
        return lines.stream().map(l -> l.getQuantity() + "× " + l.getItemName()).collect(Collectors.joining(", "));
    }

    private void setMemberStatuses(HuddlePool pool, List<String> from, String to) {
        for (HuddleMember m : memberRepository.findByPoolIdOrderByJoinedAtAsc(pool.getId())) {
            if (from.contains(m.getStatus())) {
                m.setStatus(to);
                memberRepository.save(m);
            }
        }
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
