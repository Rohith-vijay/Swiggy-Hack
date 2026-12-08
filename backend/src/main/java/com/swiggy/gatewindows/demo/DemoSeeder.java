package com.swiggy.gatewindows.demo;

import com.swiggy.gatewindows.batches.BatchRepository;
import com.swiggy.gatewindows.batches.OptimizationOrchestratorService;
import com.swiggy.gatewindows.campus.*;
import com.swiggy.gatewindows.orders.*;
import com.swiggy.gatewindows.riders.*;
import com.swiggy.gatewindows.windows.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Component
public class DemoSeeder implements CommandLineRunner {

    private final CampusRepository campusRepository;
    private final CampusGateRepository gateRepository;
    private final CampusDeliveryRestrictionRepository restrictionRepository;
    private final StudentRepository studentRepository;
    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;
    private final DeliveryWindowRepository windowRepository;
    private final WindowCapacityRepository capacityRepository;
    private final SimulatedRiderRepository riderRepository;
    private final CustomerOrderRepository orderRepository;
    private final BatchRepository batchRepository;
    private final GateNotificationRepository notificationRepository;
    private final DeliveryStatusLogRepository statusLogRepository;
    private final OrderService orderService;
    private final OptimizationOrchestratorService orchestratorService;

    public DemoSeeder(
            CampusRepository campusRepository,
            CampusGateRepository gateRepository,
            CampusDeliveryRestrictionRepository restrictionRepository,
            StudentRepository studentRepository,
            RestaurantRepository restaurantRepository,
            MenuItemRepository menuItemRepository,
            DeliveryWindowRepository windowRepository,
            WindowCapacityRepository capacityRepository,
            SimulatedRiderRepository riderRepository,
            CustomerOrderRepository orderRepository,
            BatchRepository batchRepository,
            GateNotificationRepository notificationRepository,
            DeliveryStatusLogRepository statusLogRepository,
            OrderService orderService,
            OptimizationOrchestratorService orchestratorService
    ) {
        this.campusRepository = campusRepository;
        this.gateRepository = gateRepository;
        this.restrictionRepository = restrictionRepository;
        this.studentRepository = studentRepository;
        this.restaurantRepository = restaurantRepository;
        this.menuItemRepository = menuItemRepository;
        this.windowRepository = windowRepository;
        this.capacityRepository = capacityRepository;
        this.riderRepository = riderRepository;
        this.orderRepository = orderRepository;
        this.batchRepository = batchRepository;
        this.notificationRepository = notificationRepository;
        this.statusLogRepository = statusLogRepository;
        this.orderService = orderService;
        this.orchestratorService = orchestratorService;
    }

    @Override
    public void run(String... args) {
        seedReferenceData();
        if (orderRepository.count() == 0) {
            seedKlUniversityFourStudentScenario();
        }
    }

    @Transactional
    public void seedReferenceData() {
        campusRepository.save(new Campus(
                "CAMPUS-KLU",
                "Campus Perimeter Hub (Gate-Permitted Pilot Model)",
                "Amaravati / Vijayawada Region",
                "Andhra Pradesh",
                16.4419,
                80.6226,
                10000
        ));

        gateRepository.saveAll(List.of(
                new CampusGate("GATE-KL-MAIN", "CAMPUS-KLU", "Main Archway Security Gate", "MAIN", 16.4419, 80.6226, "Collect at Security Bay #2 near Main Archway (Verified Gate-Delivery Model)"),
                new CampusGate("GATE-KL-NORTH", "CAMPUS-KLU", "Hostel North Gate", "NORTH", 16.4442, 80.6208, "Boys Hostel Turnstile Dropoff Bay"),
                new CampusGate("GATE-KL-GIRLS", "CAMPUS-KLU", "Ladies Hostel Gate", "GIRLS", 16.4404, 80.6254, "Hostel Security Desk (Pre-Curfew Dropoff Zone)"),
                new CampusGate("GATE-KL-SOUTH", "CAMPUS-KLU", "South Academic Gate", "SOUTH", 16.4392, 80.6215, "R&D Academic Block Perimeter Dropoff")
        ));

        restrictionRepository.saveAll(List.of(
                new CampusDeliveryRestriction("RESTR-1", "CAMPUS-KLU", null, "NO_VEHICLE_ENTRY", "00:00", "23:59",
                        "Simulated gate-permitted university model (pattern verified at VIT-AP, SRM-AP, IITs & BITS where outside riders stop at perimeter gates). Note: KL University bans outside delivery completely."),
                new CampusDeliveryRestriction("RESTR-2", "CAMPUS-KLU", "GATE-KL-GIRLS", "HOSTEL_CURFEW", "21:30", "06:00",
                        "Hostel curfew gates enforce evening lockouts. Customer-selected windows provide predictable pre-curfew dropoffs.")
        ));

        studentRepository.saveAll(List.of(
                new Student("STU-ROHITH", "Rohith", "Boys Hostel Block A", "+91-98xxx-xx101", "GATE-KL-MAIN", "CAMPUS-KLU"),
                new Student("STU-MOBINA", "Mobina", "Girls Hostel Himalaya", "+91-98xxx-xx102", "GATE-KL-MAIN", "CAMPUS-KLU"),
                new Student("STU-SNEHA", "Sneha", "Girls Hostel Vindhya", "+91-98xxx-xx103", "GATE-KL-MAIN", "CAMPUS-KLU"),
                new Student("STU-MEGHANA", "Meghana", "Girls Hostel Satpura", "+91-98xxx-xx104", "GATE-KL-MAIN", "CAMPUS-KLU"),
                new Student("STU-ANANYA", "Ananya", "Girls Hostel Himalaya", "+91-98xxx-xx105", "GATE-KL-GIRLS", "CAMPUS-KLU"),
                new Student("STU-KARTHIK", "Karthik", "Boys Hostel Block B", "+91-98xxx-xx106", "GATE-KL-NORTH", "CAMPUS-KLU"),
                new Student("STU-PRIYA", "Priya", "Girls Hostel Vindhya", "+91-98xxx-xx107", "GATE-KL-GIRLS", "CAMPUS-KLU"),
                new Student("STU-VIKRAM", "Vikram", "Boys Hostel Block C", "+91-98xxx-xx108", "GATE-KL-NORTH", "CAMPUS-KLU"),
                new Student("STU-DIVYA", "Divya", "Girls Hostel Satpura", "+91-98xxx-xx109", "GATE-KL-GIRLS", "CAMPUS-KLU"),
                new Student("STU-SAITEJA", "Sai Teja", "Boys Hostel Block A", "+91-98xxx-xx110", "GATE-KL-MAIN", "CAMPUS-KLU"),
                new Student("STU-NIHARIKA", "Niharika", "Girls Hostel Himalaya", "+91-98xxx-xx111", "GATE-KL-SOUTH", "CAMPUS-KLU"),
                new Student("STU-ADITYA", "Aditya", "Boys Hostel Block B", "+91-98xxx-xx112", "GATE-KL-NORTH", "CAMPUS-KLU"),
                new Student("STU-POOJA", "Pooja", "Girls Hostel Vindhya", "+91-98xxx-xx113", "GATE-KL-MAIN", "CAMPUS-KLU"),
                new Student("STU-HARSHA", "Harsha", "Boys Hostel Block C", "+91-98xxx-xx114", "GATE-KL-SOUTH", "CAMPUS-KLU"),
                new Student("STU-KEERTHI", "Keerthi", "Girls Hostel Satpura", "+91-98xxx-xx115", "GATE-KL-GIRLS", "CAMPUS-KLU"),
                new Student("STU-SIDDHARTH", "Siddharth", "Boys Hostel Block A", "+91-98xxx-xx116", "GATE-KL-MAIN", "CAMPUS-KLU")
        ));

        restaurantRepository.saveAll(List.of(
                new Restaurant("REST-A", "Restaurant A — Royal Spice Biryani", "Biryani, Mughlai, Andhra", "Tadepalli Highway Corridor", 16.4565, 80.6140, 14, 4.5, 450, "CORRIDOR-NORTH"),
                new Restaurant("REST-B", "Restaurant B — Crust & Fire Pizza", "Wood-Fired Pizza, Italian, Sides", "Vaddeswaram Cross Road", 16.4518, 80.6175, 16, 4.4, 500, "CORRIDOR-NORTH"),
                new Restaurant("REST-C", "Restaurant C — Wok Express Noodles", "Chinese, Pan-Asian, Bowls", "KL Approach Road", 16.4475, 80.6202, 18, 4.3, 350, "CORRIDOR-NORTH"),
                new Restaurant("REST-D", "Restaurant D — Burger Barn", "Burgers, American, Shakes", "Mangalagiri East Bypass", 16.4220, 80.6590, 15, 4.4, 400, "CORRIDOR-EAST"),
                new Restaurant("REST-E", "Tadepalli Tiffins & Bowls", "South Indian, Rice Bowls", "Tadepalli Road", 16.4540, 80.6162, 12, 4.6, 280, "CORRIDOR-NORTH"),
                new Restaurant("REST-F", "Campus Chai & Rolls", "Rolls, Snacks, Beverages", "Green Fields Plaza", 16.4460, 80.6212, 10, 4.2, 220, "CORRIDOR-NORTH"),
                new Restaurant("REST-G", "Guntur Spice Kitchen", "Andhra Thalis, Curries, Pulav", "Ippatam South Road", 16.4305, 80.6195, 15, 4.5, 380, "CORRIDOR-SOUTH"),
                new Restaurant("REST-H", "Bowl & Shawarma Co.", "Lebanese Wraps, Rice Bowls", "Kunchanapalli Junction", 16.4610, 80.6115, 13, 4.3, 320, "CORRIDOR-NORTH"),
                new Restaurant("REST-I", "South Gate Momo Factory", "Momos, Bao, Iced Teas", "Ippatam Canal Bridge", 16.4342, 80.6206, 11, 4.4, 240, "CORRIDOR-SOUTH"),
                new Restaurant("REST-J", "Midnight Waffle & Shake Lab", "Waffles, Desserts, Cold Coffee", "East Bypass Enclave", 16.4275, 80.6520, 12, 4.6, 300, "CORRIDOR-EAST")
        ));

        menuItemRepository.saveAll(List.of(
                new MenuItemEntity("ITEM-A1", "REST-A", "Hyderabadi Chicken Dum Biryani", "Biryani Specials", "Slow-cooked aromatic basmati rice with spiced chicken & raita", 260, false, true),
                new MenuItemEntity("ITEM-A2", "REST-A", "Paneer Subz Dum Biryani", "Biryani Specials", "Fragrant saffron biryani with grilled malai paneer", 230, true, false),
                new MenuItemEntity("ITEM-A3", "REST-A", "Double Masala Mirchi Ka Salan", "Sides", "Rich peanut-sesame gravy accompaniment", 75, true, false),
                new MenuItemEntity("ITEM-A4", "REST-A", "Chicken 65", "Starters", "Deep-fried spicy chicken with curry leaves", 190, false, false),
                new MenuItemEntity("ITEM-A5", "REST-A", "Apricot Delight", "Desserts", "Hyderabadi apricot dessert with cream", 110, true, false),
                new MenuItemEntity("ITEM-A6", "REST-A", "Coke 300ml", "Drinks", "Chilled soft drink", 40, true, false),

                new MenuItemEntity("ITEM-B1", "REST-B", "Farmhouse Wood-Fired Pizza", "Artisan Pizzas", "Fresh mozzarella, bell peppers, mushrooms & basil", 290, true, true),
                new MenuItemEntity("ITEM-B2", "REST-B", "Peri-Peri Chicken Pizza", "Artisan Pizzas", "Charred peri-peri chicken, jalapeños & smoked cheese", 330, false, false),
                new MenuItemEntity("ITEM-B3", "REST-B", "Cheesy Garlic Breadsticks", "Sides", "Baked herb butter sticks with marinara dip", 130, true, false),
                new MenuItemEntity("ITEM-B4", "REST-B", "Creamy Alfredo Pasta", "Pasta", "Penne in white sauce with herbs", 240, true, false),
                new MenuItemEntity("ITEM-B5", "REST-B", "Choco Lava Cake", "Desserts", "Warm cake with a molten centre", 110, true, false),

                new MenuItemEntity("ITEM-C1", "REST-C", "Schezwan Hakka Noodles", "Wok Noodles", "Wok-tossed noodles with crisp veggies & smoky chili garlic", 210, true, true),
                new MenuItemEntity("ITEM-C2", "REST-C", "Chicken Burnt Garlic Noodles", "Wok Noodles", "Classic street-style wok noodles with roasted garlic", 240, false, false),
                new MenuItemEntity("ITEM-C3", "REST-C", "Crispy Veg Manchurian", "Starters", "Crispy vegetable dumplings in tangy soy-ginger glaze", 180, true, false),
                new MenuItemEntity("ITEM-C4", "REST-C", "Veg Fried Rice", "Rice", "Wok-tossed rice with spring onion", 190, true, false),

                new MenuItemEntity("ITEM-D1", "REST-D", "Crispy Smash Burger Combo", "Burgers", "Double-seared patty, cheddar melt, seasoned fries", 230, false, true),
                new MenuItemEntity("ITEM-D2", "REST-D", "Aloo Crunch Herb Burger", "Burgers", "Spiced potato patty with chipotle mayo & lettuce", 175, true, false),
                new MenuItemEntity("ITEM-D3", "REST-D", "Belgian Chocolate Shake", "Beverages", "Thick chilled cocoa shake (300ml)", 140, true, false),
                new MenuItemEntity("ITEM-D4", "REST-D", "Crispy Chicken Burger", "Burgers", "Fried chicken fillet with slaw", 210, false, false),

                new MenuItemEntity("ITEM-E1", "REST-E", "Guntur Karam Ghee Dosa", "Tiffins", "Crisp dosa roasted in cow ghee with spicy karam", 140, true, true),
                new MenuItemEntity("ITEM-E2", "REST-E", "Mini Andhra Meals Box", "Bowls", "Rice, pappu, sambar, fry & curd", 190, true, false),
                new MenuItemEntity("ITEM-E3", "REST-E", "Idli Vada Plate", "Tiffins", "Two idli, one vada, sambar and chutney", 110, true, false),
                new MenuItemEntity("ITEM-E4", "REST-E", "Filter Coffee", "Drinks", "South Indian filter coffee", 60, true, false),

                new MenuItemEntity("ITEM-F1", "REST-F", "Double Egg Chicken Kathi Roll", "Rolls", "Flaky paratha stuffed with tikka chicken & mint chutney", 160, false, true),
                new MenuItemEntity("ITEM-F2", "REST-F", "Paneer Tikka Roll", "Rolls", "Smoky tandoori paneer wrapped in roomali", 145, true, false),
                new MenuItemEntity("ITEM-F3", "REST-F", "Egg Maggi", "Snacks", "Masala noodles topped with egg", 90, false, false),
                new MenuItemEntity("ITEM-F4", "REST-F", "Masala Chai", "Drinks", "Two cups in a flask", 70, true, false),

                new MenuItemEntity("ITEM-G1", "REST-G", "Natukodi Pulav Box", "Andhra Specials", "Spiced country chicken pulav with gongura", 275, false, true),
                new MenuItemEntity("ITEM-G2", "REST-G", "Gutti Vankaya Rice Bowl", "Bowls", "Stuffed brinjal curry served over ghee rice", 195, true, false),

                new MenuItemEntity("ITEM-H1", "REST-H", "Smoked Chicken Shawarma Plate", "Wraps", "Charcoal chicken wrap with garlic toum & fries", 215, false, true),
                new MenuItemEntity("ITEM-H2", "REST-H", "Falafel Hummus Bowl", "Bowls", "Crispy herb falafel over herbed rice & tahini", 205, true, false),

                new MenuItemEntity("ITEM-I1", "REST-I", "Steamed Darjeeling Chicken Momos", "Momos", "8 pieces served with fiery red chili chutney", 150, false, true),
                new MenuItemEntity("ITEM-I2", "REST-I", "Crispy Kurkure Paneer Momos", "Momos", "Crunchy spiced momos with tandoori dip", 165, true, false),

                new MenuItemEntity("ITEM-J1", "REST-J", "Triple Chocolate Belgian Waffle", "Desserts", "Warm crisp waffle drizzled with dark & milk chocolate", 185, true, true),
                new MenuItemEntity("ITEM-J2", "REST-J", "Hazelnut Cold Brew Shake", "Beverages", "Rich cold brew blended with hazelnut cream", 165, true, false)
        ));

        List<DeliveryWindow> windows = List.of(
                new DeliveryWindow("WIN-2000-2015", "CAMPUS-KLU", "8:00 PM–8:15 PM", 0, 15, -10),
                new DeliveryWindow("WIN-2015-2030", "CAMPUS-KLU", "8:15 PM–8:30 PM", 15, 30, 5),
                new DeliveryWindow("WIN-2030-2045", "CAMPUS-KLU", "8:30 PM–8:45 PM", 30, 45, 20),
                new DeliveryWindow("WIN-2045-2100", "CAMPUS-KLU", "8:45 PM–9:00 PM", 45, 60, 35),
                new DeliveryWindow("WIN-2100-2115", "CAMPUS-KLU", "9:00 PM–9:15 PM", 60, 75, 50),
                new DeliveryWindow("WIN-2115-2130", "CAMPUS-KLU", "9:15 PM–9:30 PM", 75, 90, 65)
        );
        windowRepository.saveAll(windows);

        if (capacityRepository.count() < 24) {
            List<CampusGate> gates = gateRepository.findByCampusIdAndActiveTrue("CAMPUS-KLU");
            for (CampusGate g : gates) {
                for (DeliveryWindow w : windows) {
                    String id = g.getId() + "_" + w.getId();
                    if (!capacityRepository.existsById(id)) {
                        capacityRepository.save(new WindowCapacity(id, g.getId(), w.getId(), 20, 5, 0));
                    }
                }
            }
        }

        riderRepository.saveAll(List.of(
                new SimulatedRider("RDR-101", "Arjun K. (Simulated)", 3, 16.4580, 80.6130, 0),
                new SimulatedRider("RDR-102", "Karthik M. (Simulated)", 3, 16.4260, 80.6520, 0),
                new SimulatedRider("RDR-103", "Suresh P. (Simulated)", 3, 16.4430, 80.6240, 0),
                new SimulatedRider("RDR-104", "Ravi T. (Simulated)", 3, 16.4320, 80.6185, 0),
                new SimulatedRider("RDR-105", "Mahesh B. (Simulated)", 3, 16.4550, 80.6155, 0),
                new SimulatedRider("RDR-106", "Vamsi N. (Simulated)", 3, 16.4405, 80.6250, 0)
        ));
    }

    @Transactional
    public void resetDemoState() {
        notificationRepository.deleteAll();
        statusLogRepository.deleteAll();
        batchRepository.deleteAll();
        orderRepository.deleteAll();
        capacityRepository.findAll().forEach(c -> {
            c.setBookedOrders(0);
            capacityRepository.save(c);
        });
    }

    @Transactional
    public Map<String, Object> seedKlUniversityFourStudentScenario() {
        resetDemoState();

        placeDemoOrder("DEMO-ROHITH", "STU-ROHITH", "Rohith", "REST-A", "ITEM-A1", "Hyderabadi Chicken Dum Biryani", 260, "GATE-KL-MAIN", "WIN-2030-2045", 0);
        placeDemoOrder("DEMO-MOBINA", "STU-MOBINA", "Mobina", "REST-B", "ITEM-B1", "Farmhouse Wood-Fired Pizza", 290, "GATE-KL-MAIN", "WIN-2030-2045", 0);
        placeDemoOrder("DEMO-SNEHA", "STU-SNEHA", "Sneha", "REST-C", "ITEM-C1", "Schezwan Hakka Noodles", 210, "GATE-KL-MAIN", "WIN-2030-2045", 0);
        placeDemoOrder("DEMO-MEGHANA", "STU-MEGHANA", "Meghana", "REST-D", "ITEM-D1", "Crispy Smash Burger Combo", 230, "GATE-KL-MAIN", "WIN-2030-2045", 0);

        return orchestratorService.runOptimization("auto", null, null);
    }

    public void placeDemoOrder(String reqId, String studentId, String studentName, String restId,
                               String itemId, String itemName, double price, String gateId, String windowId, int placedAtMin) {
        OrderService.CreateOrderRequest req = new OrderService.CreateOrderRequest();
        req.clientRequestId = reqId;
        req.studentId = studentId;
        req.studentName = studentName;
        req.restaurantId = restId;
        req.deliveryMode = "GATE_WINDOW";
        req.gateId = gateId;
        req.windowId = windowId;
        req.placedAtMinute = placedAtMin;
        req.paymentMethod = "UPI";
        req.userConfirmed = true;
        req.autoOptimize = false;
        OrderService.CreateOrderItem item = new OrderService.CreateOrderItem();
        item.menuItemId = itemId;
        item.itemName = itemName;
        item.quantity = 1;
        item.unitPriceInr = price;
        req.items = List.of(item);
        orderService.placeOrder(req);
    }
}
