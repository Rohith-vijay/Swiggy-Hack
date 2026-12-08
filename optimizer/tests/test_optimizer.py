from __future__ import annotations

from app.models import OptimizationConfig, OptimizationRequest, OrderInput, RiderInput
from app.routing.vrptw_solver import optimize_gate_windows
from app.simulation.scenario import kl_university_demo_request


def test_kl_university_canonical_scenario_ortools():
    req = kl_university_demo_request()
    res = optimize_gate_windows(req)

    assert res.solver_engine == "OR_TOOLS_VRPTW"
    assert res.metrics.total_orders == 4
    assert res.metrics.coordinated_orders == 3
    assert res.metrics.solo_orders == 1
    assert res.metrics.unfeasible_orders == 0
    assert len(res.batches) == 2

    batch1 = res.batches[0]
    batch2 = res.batches[1]

    assert set(batch1.student_names) == {"Rohith", "Mobina", "Sneha"}
    assert batch1.pickup_sequence == [
        "Restaurant A — Royal Spice Biryani",
        "Restaurant B — Crust & Fire Pizza",
        "Restaurant C — Wok Express Noodles",
        "KL University Main Gate",
    ]
    assert batch1.window_feasible is True
    assert batch1.distance_saved_km > 0
    assert batch1.estimated_savings_inr == 27.0  # 3 * 9 INR

    assert batch2.student_names == ["Meghana"]
    assert batch2.window_feasible is True
    assert any(s.order_id == "ORD-KL-104" and s.reason_code == "EXCESSIVE_DETOUR" for s in res.split_explanations)


def test_deterministic_fallback_produces_feasible_split():
    req = kl_university_demo_request()
    req.config.solver_mode = "fallback"
    res = optimize_gate_windows(req)

    assert res.solver_engine == "FALLBACK_HEURISTIC"
    assert len(res.batches) == 2
    assert set(res.batches[0].student_names) == {"Rohith", "Mobina", "Sneha"}
    assert res.batches[1].student_names == ["Meghana"]
    assert all(b.window_feasible for b in res.batches)


def test_non_overlapping_windows_never_merge():
    req = kl_university_demo_request()
    # Move Sneha to 9:00-9:15 PM (minutes 60-75)
    req.orders[2].window_id = "WIN-2100-2115"
    req.orders[2].window_label = "9:00 PM–9:15 PM"
    req.orders[2].window_start_minute = 60
    req.orders[2].window_end_minute = 75

    res = optimize_gate_windows(req)
    assert len(res.batches) == 3
    assert any(s.order_id == "ORD-KL-103" and s.reason_code == "NON_OVERLAPPING_WINDOW" for s in res.split_explanations)


def test_incompatible_prep_times_split():
    req = kl_university_demo_request()
    # Restaurant C experiences 28 min delay (ready at 28 vs A at 14 -> spread 14 -> make it 35 min so spread > 15)
    req.orders[2].prep_time_minutes = 35
    res = optimize_gate_windows(req)

    batch1_students = set(res.batches[0].student_names)
    assert "Sneha" not in batch1_students
    assert any(s.order_id == "ORD-KL-103" for s in res.split_explanations)


def test_rider_capacity_restriction_splits_batch():
    req = kl_university_demo_request()
    for r in req.riders:
        r.capacity = 2

    res = optimize_gate_windows(req)
    assert all(len(b.order_ids) <= 2 for b in res.batches)
    assert len(res.batches) >= 3
    assert any(s.reason_code == "CAPACITY_LIMIT" for s in res.split_explanations)


def test_impossible_delivery_window_flagged():
    req = kl_university_demo_request()
    # Order needs 50 mins prep for an 8:30-8:45 PM window (ends at 45)
    req.orders[0].prep_time_minutes = 50
    res = optimize_gate_windows(req)

    assert res.metrics.unfeasible_orders == 1
    assert res.unfeasible_orders[0].order_id == "ORD-KL-101"
    assert res.unfeasible_orders[0].reason_code == "IMPOSSIBLE_WINDOW"


def test_empty_orders_handled_cleanly():
    req = kl_university_demo_request()
    req.orders = []
    res = optimize_gate_windows(req)

    assert res.metrics.total_orders == 0
    assert res.batches == []
    assert res.metrics.average_batch_size == 0.0


def test_placed_at_minute_and_thermal_dwell_guardrail():
    req = kl_university_demo_request()
    # Place orders at 8:05 PM (minute 5) and tighten max bag dwell to 10 min so 3-stop dwell splits cleanly
    for o in req.orders:
        o.placed_at_minute = 5
    req.config.max_bag_dwell_minutes = 10
    res = optimize_gate_windows(req)

    assert all(b.bag_dwell_minutes <= 10 for b in res.batches if len(b.order_ids) > 1)
    assert any(s.reason_code == "THERMAL_DWELL_LIMIT" for s in res.split_explanations)


def test_empty_riders_and_gate_mismatch_handled_safely():
    req = kl_university_demo_request()
    req.riders = []
    res = optimize_gate_windows(req)
    assert len(res.batches) == 0
    assert res.metrics.unfeasible_orders == 4
    assert all(u.reason_code == "NO_RIDERS_AVAILABLE" for u in res.unfeasible_orders)

    req2 = kl_university_demo_request()
    req2.orders[3].gate_id = "GATE-OTHER"
    res2 = optimize_gate_windows(req2)
    assert any(u.order_id == "ORD-KL-104" and u.reason_code == "GATE_MISMATCH" for u in res2.unfeasible_orders)


def test_multi_trip_single_rider_advances_dispatch_without_overlap():
    req = kl_university_demo_request()
    # Keep only 1 rider across two non-overlapping windows (30..45 and 60..75)
    req.riders = [req.riders[0]]
    req.orders[2].window_id = "WIN-2100-2115"
    req.orders[2].window_label = "9:00 PM–9:15 PM"
    req.orders[2].window_start_minute = 60
    req.orders[2].window_end_minute = 75
    res = optimize_gate_windows(req)
    assert len(res.batches) >= 2
    # Subsequent batches reusing the single rider start at or after previous gate completion
    for i in range(1, len(res.batches)):
        assert res.batches[i].dispatch_minute >= res.batches[0].expected_gate_arrival_minute


def test_baseline_comparison_modes_and_fastapi_endpoints():
    from fastapi.testclient import TestClient
    from app.main import app

    client = TestClient(app)
    r_opt = client.post("/optimize", json=kl_university_demo_request().model_dump())
    assert r_opt.status_code == 200
    assert r_opt.json()["metrics"]["coordinated_orders"] == 3

    for scen in ["LOW_DEMAND", "NORMAL", "PEAK_SURGE", "RESTAURANT_DELAY", "RIDER_SHORTAGE", "TRAFFIC_DISRUPTION"]:
        r_cmp = client.post("/compare-baseline", json={"scenario": scen})
        assert r_cmp.status_code == 200
        data = r_cmp.json()
        assert data["scenario"] == scen
        assert data["mode_a_existing_batching"]["total_orders"] == data["mode_b_gate_windows"]["total_orders"]
        assert len(data["honest_tradeoffs"]) >= 1


def test_huddle_pool_assignment_minimum_fallback_and_back_scheduling():
    from fastapi.testclient import TestClient
    from app.main import app
    from app.models import GateInput, HuddleOrderInput, PoolAssignmentRequest, RiderInput

    client = TestClient(app)
    gate = GateInput(id="GATE-2", name="Hostel Gate 2", latitude=16.4419, longitude=80.6226)
    riders = [
        RiderInput(rider_id="R-1", name="Arjun", start_lat=16.4580, start_lng=80.6130, capacity=4),
        RiderInput(rider_id="R-2", name="Karthik", start_lat=16.4510, start_lng=80.6180, capacity=4),
    ]

    # 1. Below minimum pool (2 members < 3) => FALLBACK to solo delivery
    low_req = PoolAssignmentRequest(
        window_id="HUD-FALLBACK",
        window_label="9:00 PM–9:15 PM",
        window_start_minute=60,
        window_end_minute=75,
        cutoff_minute=20,
        min_pool_size=3,
        gate=gate,
        riders=riders,
        orders=[
            HuddleOrderInput(
                order_id="O1", member_id="M1", member_name="Asha",
                restaurant_id="REST-A", restaurant_name="Royal Spice",
                restaurant_lat=16.4565, restaurant_lng=80.6140, prep_time_minutes=15
            ),
            HuddleOrderInput(
                order_id="O2", member_id="M2", member_name="Bala",
                restaurant_id="REST-A", restaurant_name="Royal Spice",
                restaurant_lat=16.4565, restaurant_lng=80.6140, prep_time_minutes=15
            ),
        ],
    )
    res_low = client.post("/assign-pools", json=low_req.model_dump())
    assert res_low.status_code == 200
    assert res_low.json()["status"] == "FALLBACK"
    assert res_low.json()["runs"] == []

    # 2. Multi-member + two restaurants (DoubleDash style) with capacity & food age limit
    orders = [
        HuddleOrderInput(order_id="O1", member_id="M1", member_name="Rohith", restaurant_id="REST-A", restaurant_name="Royal Spice", restaurant_lat=16.4565, restaurant_lng=80.6140, prep_time_minutes=14, item_count=1),
        HuddleOrderInput(order_id="O2", member_id="M2", member_name="Mobina", restaurant_id="REST-A", restaurant_name="Royal Spice", restaurant_lat=16.4565, restaurant_lng=80.6140, prep_time_minutes=14, item_count=1),
        HuddleOrderInput(order_id="O3", member_id="M3", member_name="Sneha", restaurant_id="REST-A", restaurant_name="Royal Spice", restaurant_lat=16.4565, restaurant_lng=80.6140, prep_time_minutes=14, item_count=1),
        HuddleOrderInput(order_id="O4", member_id="M4", member_name="Meghana", restaurant_id="REST-B", restaurant_name="Crust & Fire", restaurant_lat=16.4518, restaurant_lng=80.6175, prep_time_minutes=16, item_count=2),
    ]
    full_req = PoolAssignmentRequest(
        window_id="HUD-2100",
        window_label="9:00 PM–9:15 PM",
        window_start_minute=60,
        window_end_minute=75,
        cutoff_minute=20,
        min_pool_size=3,
        max_orders_per_run=4,
        max_food_age_minutes=20,
        gate=gate,
        riders=riders,
        orders=orders,
    )
    r_ok = client.post("/assign-pools", json=full_req.model_dump())
    assert r_ok.status_code == 200
    body = r_ok.json()
    assert body["status"] == "OPTIMISED"
    assert body["trips_saved"] >= 2
    assert body["total_rider_payout_inr"] > 0
    for run in body["runs"]:
        assert run["max_food_age_minutes"] <= 20
        assert 60 <= run["gate_arrival_minute"] <= 75
        for cs in run["cook_schedules"]:
            assert cs["start_cooking_minute"] < cs["pickup_arrival_minute"]

    # 3. Capacity split when max_orders_per_run=2 forces 2 runs across 4 orders
    cap_req = full_req.model_copy(update={"max_orders_per_run": 2})
    r_cap = client.post("/assign-pools", json=cap_req.model_dump())
    assert r_cap.status_code == 200
    assert len(r_cap.json()["runs"]) >= 2


def test_huddle_grouping_uses_ortools_and_counts_solo_trips_per_member():
    from app.models import GateInput, HuddleOrderInput, PoolAssignmentRequest, RiderInput
    from app.routing.pool_assigner import assign_cutoff_pools

    def order(i, member, rest, lat, lng, load=1):
        return HuddleOrderInput(
            order_id=f"O{i}", member_id=member, member_name=member, restaurant_id=rest,
            restaurant_name=rest, restaurant_lat=lat, restaurant_lng=lng,
            prep_time_minutes=14, unit_load=load, item_count=load,
        )

    # 8 students at 2 nearby restaurants; one student orders two dishes from the same kitchen.
    orders = [order(i, f"M{i}", "REST-A", 16.4565, 80.6140) for i in range(5)]
    orders += [order(i, f"M{i}", "REST-B", 16.4518, 80.6175) for i in range(5, 8)]
    orders.append(order(8, "M0", "REST-A", 16.4565, 80.6140))
    req = PoolAssignmentRequest(
        window_id="HUD-8", window_label="9:00 PM", window_start_minute=60, window_end_minute=75,
        cutoff_minute=20, gate=GateInput(id="G2", name="Gate 2", latitude=16.4419, longitude=80.6226),
        orders=orders,
        riders=[RiderInput(rider_id="R1", name="Ravi", start_lat=16.45, start_lng=80.62, capacity=10)],
        max_orders_per_run=10,
    )
    res = assign_cutoff_pools(req)

    assert res.solver == "OR_TOOLS"
    assert res.trips_before == 8
    assert res.trips_after == 1
    assert res.total_rider_payout_inr == 2 * 20 + 15 + 9 * 4
    assert res.runs[0].max_food_age_minutes <= 20
    assert sorted(res.runs[0].order_ids) == sorted(o.order_id for o in orders)

