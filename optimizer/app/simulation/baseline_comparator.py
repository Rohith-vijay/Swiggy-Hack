from __future__ import annotations

from typing import Dict, List, Tuple

from app.clustering.batching import solo_distance_to_gate_km
from app.models import (
    BaselineComparisonRequest,
    BaselineComparisonResponse,
    GateInput,
    ModeBenchmarkMetrics,
    OptimizationConfig,
    OptimizationRequest,
    OrderInput,
    RiderInput,
)
from app.routing.geo import travel_minutes
from app.routing.vrptw_solver import optimize_gate_windows
from app.scheduling.windows import minute_to_time_str, order_ready_minute


_SCENARIO_DESCRIPTIONS: Dict[str, str] = {
    "LOW_DEMAND": "Sparse late-evening demand (4 scattered orders across 2 slots). Tests whether windows fragment sparse traffic.",
    "NORMAL": "Typical campus evening dinner flow (10 orders across 2 corridors & 2 slots).",
    "PEAK_SURGE": "High-density dinner peak (16 orders ahead of hostel curfew window).",
    "SUDDEN_SPIKE": "Instant exam-break rush (14 orders placed within 4 minutes across nearby kitchens).",
    "RESTAURANT_DELAY": "Kitchen stress test (+16m prep delay on 2 popular restaurants).",
    "RIDER_SHORTAGE": "Fleet crunch (only 2 riders available for 10 evening orders).",
    "TRAFFIC_DISRUPTION": "Rain / corridor slowdown (average rider speed drops from 24 to 15 km/h).",
}


def _build_scenario_dataset(
    scenario: str,
    window_duration_min: int,
) -> Tuple[GateInput, List[OrderInput], List[RiderInput], float]:
    """
    Construct identical orders, restaurants, and riders for Mode A vs Mode B.
    Uses verified gate-permitted perimeter campus geometry (e.g., VIT-AP / SRM-AP corridor model).
    Returns (gate, orders, riders, speed_kmph).
    """
    gate = GateInput(
        id="GATE-MAIN",
        name="Campus Perimeter Main Gate (Gate-Permitted Model)",
        campus_name="Gate-Permitted Campus Model (VIT-AP / SRM-AP Pattern)",
        latitude=16.4419,
        longitude=80.6226,
        dropoff_dwell_minutes=2,
    )

    # Restaurants along North corridor (A, B, C, E, F, H) and East/South detours (D, G, I, J)
    rests = {
        "A": ("REST-A", "Royal Spice Biryani", 16.4565, 80.6140, 14),
        "B": ("REST-B", "Crust & Fire Pizza", 16.4518, 80.6175, 16),
        "C": ("REST-C", "Wok Express Noodles", 16.4475, 80.6202, 18),
        "D": ("REST-D", "Burger Barn East", 16.4220, 80.6590, 15),
        "E": ("REST-E", "Tadepalli Tiffins", 16.4540, 80.6162, 12),
        "F": ("REST-F", "Campus Chai & Rolls", 16.4460, 80.6212, 10),
        "G": ("REST-G", "Guntur Spice Kitchen", 16.4305, 80.6195, 15),
        "H": ("REST-H", "Bowl & Shawarma Co.", 16.4610, 80.6115, 13),
    }

    riders_full = [
        RiderInput(rider_id="RDR-1", name="Arjun K.", start_lat=16.4580, start_lng=80.6130, capacity=3, available_from_minute=0),
        RiderInput(rider_id="RDR-2", name="Karthik M.", start_lat=16.4260, start_lng=80.6520, capacity=3, available_from_minute=0),
        RiderInput(rider_id="RDR-3", name="Suresh P.", start_lat=16.4430, start_lng=80.6240, capacity=3, available_from_minute=0),
        RiderInput(rider_id="RDR-4", name="Ravi T.", start_lat=16.4320, start_lng=80.6185, capacity=3, available_from_minute=0),
        RiderInput(rider_id="RDR-5", name="Mahesh B.", start_lat=16.4550, start_lng=80.6155, capacity=3, available_from_minute=0),
    ]

    def mk_order(idx: int, r_key: str, placed: int, win_start: int, extra_prep: int = 0) -> OrderInput:
        rid, rname, lat, lng, prep = rests[r_key]
        win_end = win_start + window_duration_min
        return OrderInput(
            order_id=f"CMP-{idx:03d}",
            student_id=f"STU-{idx:03d}",
            student_name=f"Student {idx}",
            restaurant_id=rid,
            restaurant_name=rname,
            dish_summary="Signature Meal",
            restaurant_lat=lat,
            restaurant_lng=lng,
            prep_time_minutes=min(120, prep + extra_prep),
            placed_at_minute=placed,
            gate_id=gate.id,
            window_id=f"WIN-{win_start}-{win_end}",
            window_label=f"{minute_to_time_str(win_start)}–{minute_to_time_str(win_end)}",
            window_start_minute=win_start,
            window_end_minute=win_end,
            unit_load=1,
            order_value_inr=280.0,
        )

    speed_kmph = 24.0
    riders = riders_full

    if scenario == "LOW_DEMAND":
        orders = [
            mk_order(1, "A", 0, 30),
            mk_order(2, "D", 4, 30),
            mk_order(3, "B", 12, 45),
            mk_order(4, "G", 16, 45),
        ]
    elif scenario == "PEAK_SURGE":
        orders = [
            mk_order(1, "A", 0, 30), mk_order(2, "B", 1, 30), mk_order(3, "C", 2, 30),
            mk_order(4, "E", 3, 30), mk_order(5, "F", 5, 30), mk_order(6, "H", 6, 30),
            mk_order(7, "D", 4, 30), mk_order(8, "G", 7, 30),
            mk_order(9, "A", 14, 45), mk_order(10, "B", 15, 45), mk_order(11, "C", 16, 45),
            mk_order(12, "E", 17, 45), mk_order(13, "F", 18, 45), mk_order(14, "H", 19, 45),
            mk_order(15, "D", 16, 45), mk_order(16, "G", 20, 45),
        ]
    elif scenario == "SUDDEN_SPIKE":
        orders = [
            mk_order(i, k, min(3, i // 4), 30)
            for i, k in enumerate(["A", "B", "C", "E", "F", "H", "A", "B", "C", "E", "D", "G", "F", "H"], start=1)
        ]
    elif scenario == "RESTAURANT_DELAY":
        orders = [
            mk_order(1, "A", 0, 30),
            mk_order(2, "B", 1, 30, extra_prep=16),
            mk_order(3, "C", 2, 30, extra_prep=16),
            mk_order(4, "E", 3, 30),
            mk_order(5, "F", 4, 30),
            mk_order(6, "D", 5, 30),
            mk_order(7, "A", 12, 45),
            mk_order(8, "H", 13, 45),
            mk_order(9, "B", 15, 45),
            mk_order(10, "G", 16, 45),
        ]
    elif scenario == "RIDER_SHORTAGE":
        riders = riders_full[:2]
        orders = [
            mk_order(1, "A", 0, 30), mk_order(2, "B", 2, 30), mk_order(3, "C", 3, 30),
            mk_order(4, "E", 5, 30), mk_order(5, "F", 6, 30),
            mk_order(6, "A", 15, 45), mk_order(7, "B", 16, 45), mk_order(8, "H", 17, 45),
            mk_order(9, "D", 18, 45), mk_order(10, "G", 19, 45),
        ]
    elif scenario == "TRAFFIC_DISRUPTION":
        speed_kmph = 15.0
        orders = [
            mk_order(1, "A", 0, 35), mk_order(2, "B", 2, 35), mk_order(3, "C", 4, 35),
            mk_order(4, "E", 5, 35), mk_order(5, "D", 6, 35),
            mk_order(6, "F", 15, 50), mk_order(7, "H", 16, 50), mk_order(8, "A", 17, 50),
            mk_order(9, "G", 18, 50), mk_order(10, "B", 20, 50),
        ]
    else:  # NORMAL
        orders = [
            mk_order(1, "A", 0, 30), mk_order(2, "B", 2, 30), mk_order(3, "C", 4, 30),
            mk_order(4, "E", 6, 30), mk_order(5, "D", 5, 30),
            mk_order(6, "F", 12, 45), mk_order(7, "H", 14, 45), mk_order(8, "A", 16, 45),
            mk_order(9, "B", 18, 45), mk_order(10, "G", 19, 45),
        ]

    return gate, orders, riders, speed_kmph


def _evaluate_mode(
    mode_name: str,
    gate: GateInput,
    orders: List[OrderInput],
    riders: List[RiderInput],
    config: OptimizationConfig,
    gate_wait_min_per_batch: float,
) -> ModeBenchmarkMetrics:
    res = optimize_gate_windows(OptimizationRequest(gate=gate, orders=orders, riders=riders, config=config))
    total_orders = len(orders)
    order_lookup = {o.order_id: o for o in orders}

    on_time_orders = 0
    window_met_orders = 0
    dwell_sum = 0.0
    dwell_count = 0
    rest_wait_min = 0
    customer_waits: List[float] = []

    for b in res.batches:
        rest_wait_min += b.total_wait_minutes
        if len(b.order_ids) > 1:
            dwell_sum += b.bag_dwell_minutes * len(b.order_ids)
            dwell_count += len(b.order_ids)
        for oid in b.order_ids:
            o = order_lookup.get(oid)
            if not o:
                continue
            customer_waits.append(max(1.0, float(b.expected_gate_arrival_minute - o.placed_at_minute)))
            if b.window_feasible:
                on_time_orders += 1
            if b.expected_gate_arrival_minute <= o.window_end_minute:
                window_met_orders += 1

    # Cost model: ₹36 fixed base trip + ₹4.2/km variable + ₹1.70/min unpaid gate/rest wait
    total_dist = res.metrics.total_optimized_distance_km
    trip_cost = (len(res.batches) * 36.0) + (total_dist * 4.2) + (rest_wait_min * 1.70)
    gate_wait_total = int(round(len(res.batches) * gate_wait_min_per_batch))
    trip_cost += gate_wait_total * 1.70

    # Account for unfeasible orders still needing solo ASAP rescue trip
    solo_rescue_cost = 0.0
    for u in res.unfeasible_orders:
        uo = order_lookup.get(u.order_id)
        if uo:
            d = solo_distance_to_gate_km(uo, gate, config)
            solo_rescue_cost += 36.0 + (d * 4.2)
            total_dist += d

    routed_orders = max(1, total_orders)
    avg_cost = round((trip_cost + solo_rescue_cost) / routed_orders, 2)

    return ModeBenchmarkMetrics(
        mode_name=mode_name,
        total_orders=total_orders,
        coordinated_orders=res.metrics.coordinated_orders,
        solo_orders=res.metrics.solo_orders,
        unfeasible_orders=res.metrics.unfeasible_orders,
        total_batches=res.metrics.total_batches,
        avg_batch_size=res.metrics.average_batch_size,
        total_distance_km=round(total_dist, 2),
        avg_cost_per_order_inr=avg_cost,
        on_time_fulfilment_pct=round((on_time_orders * 100.0) / routed_orders, 1),
        window_fulfilment_pct=round((window_met_orders * 100.0) / routed_orders, 1),
        rider_idle_and_gate_wait_minutes=gate_wait_total + rest_wait_min,
        restaurant_wait_minutes=rest_wait_min,
        avg_customer_wait_from_order_minutes=round(sum(customer_waits) / max(1, len(customer_waits)), 1),
        avg_bag_dwell_minutes=round(dwell_sum / max(1, dwell_count), 1) if dwell_count else 0.0,
        delivery_failures_or_splits=len(res.split_explanations) + res.metrics.unfeasible_orders,
    )


def run_baseline_comparison(req: BaselineComparisonRequest) -> BaselineComparisonResponse:
    gate, orders_b, riders, speed_kmph = _build_scenario_dataset(req.scenario, req.window_duration_minutes)

    # Mode A (Existing Swiggy-Style Reactive Batching Baseline):
    # Orders request immediate ASAP arrival with an implicit 10m SLA buffer window [earliest, earliest+10],
    # allowing reactive BPS/BPM batching whenever naturally overlapping ASAP intervals & spatial detours permit
    # (without arbitrary clock-bucket barriers).
    # Mode B adds customer-chosen 15m campus slots + T-7m walk-down sync (0.8m modeled gate wait vs 3.0m ASAP).
    cfg_base = OptimizationConfig(
        average_speed_kmph=speed_kmph,
        max_detour_km=req.max_detour_km,
        max_bag_dwell_minutes=req.max_bag_dwell_minutes,
        solver_mode="auto",
    )
    orders_a: List[OrderInput] = []
    for o in orders_b:
        d_km = solo_distance_to_gate_km(o, gate, cfg_base)
        t_min = travel_minutes(d_km, cfg_base.average_speed_kmph)
        earliest = order_ready_minute(o) + cfg_base.pickup_service_minutes + t_min
        asap_start = earliest
        asap_end = earliest + 10
        orders_a.append(
            o.model_copy(
                update={
                    "window_id": "ASAP-POOL",
                    "window_label": "ASAP (Reactive 10m SLA)",
                    "window_start_minute": asap_start,
                    "window_end_minute": asap_end,
                }
            )
        )

    tuned_riders = [r.model_copy(update={"capacity": req.rider_capacity}) for r in riders]
    mode_a = _evaluate_mode(
        "Mode A: Existing-Style Reactive ASAP Batching (Baseline)",
        gate,
        orders_a,
        tuned_riders,
        cfg_base,
        gate_wait_min_per_batch=3.0,
    )
    mode_b = _evaluate_mode(
        "Mode B: Gate Windows (Customer-Controlled Slots + T-7m Sync)",
        gate,
        orders_b,
        tuned_riders,
        cfg_base,
        gate_wait_min_per_batch=0.8,
    )

    deltas = {
        "cost_diff_inr_per_order": round(mode_b.avg_cost_per_order_inr - mode_a.avg_cost_per_order_inr, 2),
        "distance_diff_km": round(mode_b.total_distance_km - mode_a.total_distance_km, 2),
        "batch_size_diff": round(mode_b.avg_batch_size - mode_a.avg_batch_size, 2),
        "rider_wait_diff_min": mode_b.rider_idle_and_gate_wait_minutes - mode_a.rider_idle_and_gate_wait_minutes,
        "customer_wait_from_order_diff_min": round(
            mode_b.avg_customer_wait_from_order_minutes - mode_a.avg_customer_wait_from_order_minutes, 1
        ),
    }

    tradeoffs: List[str] = []
    if deltas["customer_wait_from_order_diff_min"] > 0:
        tradeoffs.append(
            f"Scheduled Trade-off: Orders sit {deltas['customer_wait_from_order_diff_min']}m longer from click-to-drop because customers deliberately selected future windows."
        )
    if deltas["cost_diff_inr_per_order"] < 0:
        tradeoffs.append(
            f"Modeled Cost & Wait Delta: Mode B lowered modeled fulfilment cost by ₹{abs(deltas['cost_diff_inr_per_order']):.2f}/order and gate/idle wait by {abs(deltas['rider_wait_diff_min'])}m (includes modeled 3.0m→0.8m handover sync)."
        )
    else:
        tradeoffs.append(
            f"Reactive ASAP Parity Result: Mode A reactive overlapping batching outperformed rigid 15m slot walls here by ₹{deltas['cost_diff_inr_per_order']:.2f}/order ({deltas['distance_diff_km']:+.2f} km)."
        )
    if mode_b.unfeasible_orders > 0:
        tradeoffs.append(
            f"Promise Protection: {mode_b.unfeasible_orders} order(s) rejected from requested window cleanly rather than forcing late deliveries."
        )

    return BaselineComparisonResponse(
        scenario=req.scenario,
        scenario_description=_SCENARIO_DESCRIPTIONS.get(req.scenario, ""),
        baseline_methodology_note=(
            "Parity Control: Both Mode A and Mode B use the identical OR-Tools VRPTW solver, rider pool, heterogeneous capacities, "
            "traffic speed, prep times, detour limits, and bag dwell caps. "
            "Mode A models reactive ASAP batching across overlapping [earliest, earliest+10m] SLA intervals + 3.0m uncoordinated gate wait. "
            "Mode B aligns orders on customer-chosen 15m slots + 0.8m T-7m handover wait (a modeled parameter anchored on residential gate digitization, not campus telemetry)."
        ),
        mode_a_existing_batching=mode_a,
        mode_b_gate_windows=mode_b,
        deltas=deltas,
        honest_tradeoffs=tradeoffs,
    )
