"""
Proof that the cutoff pool optimiser really optimises, on the seeded KL University restaurants.

For random windows it checks that OR-Tools never needs more rider runs than the greedy packer,
never breaks the bag size or food-age limit, puts every order on exactly one run, and saves trips
against one delivery per order. It also pins the 100-person demo window (40/30/20/10).
"""
from __future__ import annotations

import random

import pytest

from app.models import PoolAssignmentRequest
from app.routing import pool_assigner as pa

GATE = {"id": "GATE-KL-MAIN", "name": "Main Archway", "latitude": 16.4419, "longitude": 80.6226}
RESTAURANTS = {
    "REST-A": ("Royal Spice Biryani", 16.4565, 80.6140, 14),
    "REST-B": ("Crust & Fire Pizza", 16.4518, 80.6175, 16),
    "REST-C": ("Wok Express Noodles", 16.4475, 80.6202, 18),
    "REST-D": ("Burger Barn", 16.4220, 80.6590, 15),
    "REST-E": ("Tadepalli Tiffins & Bowls", 16.4540, 80.6162, 12),
    "REST-F": ("Campus Chai & Rolls", 16.4460, 80.6212, 10),
}
RIDERS = [
    ("RDR-101", 16.4580, 80.6130), ("RDR-102", 16.4260, 80.6520), ("RDR-103", 16.4430, 80.6240),
    ("RDR-104", 16.4320, 80.6185), ("RDR-105", 16.4550, 80.6155), ("RDR-106", 16.4405, 80.6250),
]
BAG = 12
FOOD_AGE = 20


def _request(counts: dict[str, int]) -> PoolAssignmentRequest:
    orders, n = [], 0
    for rid, count in counts.items():
        name, lat, lng, prep = RESTAURANTS[rid]
        for _ in range(count):
            n += 1
            orders.append(dict(order_id=f"O{n}", member_id=f"M{n}", member_name=f"Member {n}",
                               restaurant_id=rid, restaurant_name=name, restaurant_lat=lat,
                               restaurant_lng=lng, prep_time_minutes=prep))
    return PoolAssignmentRequest(
        window_id="W", window_label="9:00 PM-9:15 PM", window_start_minute=60, window_end_minute=75,
        cutoff_minute=27, gate=GATE, orders=orders,
        riders=[dict(rider_id=r, name=r, start_lat=a, start_lng=b, capacity=BAG) for r, a, b in RIDERS],
        min_pool_size=1, max_orders_per_run=BAG, max_food_age_minutes=FOOD_AGE, max_detour_km=4.0,
    )


def _greedy(req: PoolAssignmentRequest, monkeypatch):
    with monkeypatch.context() as m:
        m.setattr(pa, "_group_with_ortools", lambda *a, **k: None)
        return pa.assign_cutoff_pools(req)


def _scenarios():
    rng = random.Random(7)
    out = []
    for _ in range(12):
        picks = rng.sample(sorted(RESTAURANTS), rng.randint(2, 5))
        out.append({r: rng.randint(1, 14) for r in picks})
    return out


@pytest.mark.parametrize("counts", _scenarios())
def test_ortools_never_needs_more_runs_than_greedy_and_keeps_limits(counts, monkeypatch):
    req = _request(counts)
    res = pa.assign_cutoff_pools(req)
    greedy = _greedy(req, monkeypatch)

    assert res.solver == "OR_TOOLS"
    assert greedy.solver == "GREEDY_FALLBACK"
    assert res.trips_after <= greedy.trips_after

    total = sum(counts.values())
    assert res.trips_before == total  # one delivery per member per restaurant without pooling
    assert res.trips_after < total
    assert res.trips_after >= -(-total // BAG)  # cannot beat the bag size

    seen = [oid for run in res.runs for oid in run.order_ids]
    assert sorted(seen) == sorted(o.order_id for o in req.orders)  # each order on exactly one run
    for run in res.runs:
        assert len(run.order_ids) <= BAG
        assert run.max_food_age_minutes <= FOOD_AGE
    assert res.total_distance_km < res.total_baseline_distance_km


def test_ortools_beats_greedy_on_at_least_one_window(monkeypatch):
    wins = 0
    for counts in _scenarios():
        req = _request(counts)
        if pa.assign_cutoff_pools(req).trips_after < _greedy(req, monkeypatch).trips_after:
            wins += 1
    assert wins >= 1


def test_hundred_person_demo_window():
    res = pa.assign_cutoff_pools(_request({"REST-A": 40, "REST-B": 30, "REST-C": 20, "REST-D": 10}))
    pickups = sum(len(run.cook_schedules) for run in res.runs)
    assert res.solver == "OR_TOOLS"
    assert res.trips_before == 100
    assert res.trips_after == 9  # ceil(100 / 12)
    assert pickups == 10  # 4 + 3 + 2 + 1 bags, no restaurant split across runs needlessly
    assert all(len(run.order_ids) <= BAG for run in res.runs)
    assert res.total_distance_km < res.total_baseline_distance_km / 3
