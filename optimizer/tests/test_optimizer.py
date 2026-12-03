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

