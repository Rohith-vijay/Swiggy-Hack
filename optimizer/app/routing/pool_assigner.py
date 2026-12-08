from __future__ import annotations

from collections import defaultdict
from typing import Dict, List, Optional, Tuple

from app.models import (
    CookScheduleOutput,
    HuddleOrderInput,
    PickupRunOutput,
    PoolAssignmentRequest,
    PoolAssignmentResponse,
    RiderInput,
    RouteStopOutput,
)
from app.routing.geo import road_distance_km, travel_minutes
from app.scheduling.windows import minute_to_time_str


def _restaurant_solo_dist_km(
    lat: float, lng: float, req: PoolAssignmentRequest
) -> float:
    return road_distance_km(
        lat,
        lng,
        req.gate.latitude,
        req.gate.longitude,
        req.road_circuity_factor,
    )


def _sequence_restaurants(
    rest_groups: List[List[HuddleOrderInput]],
    req: PoolAssignmentRequest,
    rider: RiderInput,
) -> List[List[HuddleOrderInput]]:
    """Order distinct restaurant pickup stops along a compact gate-bound corridor."""
    if len(rest_groups) <= 1:
        return list(rest_groups)

    # Sort farthest from gate first, breaking ties by closest to previous point
    remaining = list(rest_groups)
    ordered: List[List[HuddleOrderInput]] = []
    cur_lat, cur_lng = rider.start_lat, rider.start_lng

    # Pick furthest from gate if detour favors corridor sweep toward drop point
    remaining.sort(
        key=lambda grp: (
            -_restaurant_solo_dist_km(
                grp[0].restaurant_lat, grp[0].restaurant_lng, req
            ),
            grp[0].restaurant_id,
        )
    )
    first = remaining.pop(0)
    ordered.append(first)
    cur_lat, cur_lng = first[0].restaurant_lat, first[0].restaurant_lng

    while remaining:
        nxt_idx = min(
            range(len(remaining)),
            key=lambda i: road_distance_km(
                cur_lat,
                cur_lng,
                remaining[i][0].restaurant_lat,
                remaining[i][0].restaurant_lng,
                req.road_circuity_factor,
            ),
        )
        nxt = remaining.pop(nxt_idx)
        ordered.append(nxt)
        cur_lat, cur_lng = nxt[0].restaurant_lat, nxt[0].restaurant_lng

    return ordered


def _evaluate_run_schedule(
    rest_groups: List[List[HuddleOrderInput]],
    req: PoolAssignmentRequest,
    rider: RiderInput,
    presequenced: bool = False,
) -> Tuple[
    List[CookScheduleOutput],
    List[RouteStopOutput],
    float,
    int,
    int,
]:
    """
    Back-schedule restaurant start-cooking and rider pickup legs from the window arrival target.
    Returns (cook_schedules, route_stops, total_distance_km, max_food_age_minutes, gate_arrival_minute).
    """
    ordered = list(rest_groups) if presequenced else _sequence_restaurants(rest_groups, req, rider)
    target_gate_arrival = req.window_start_minute + max(
        2, (req.window_end_minute - req.window_start_minute) // 2
    )
    target_gate_arrival = min(req.window_end_minute - 2, target_gate_arrival)

    # Walk backwards from gate arrival to compute exact pickup departure & arrival per stop
    n = len(ordered)
    arrivals = [0] * n
    departures = [0] * n
    leg_dists = [0.0] * (n + 1)  # leg 0: rider->r0, leg i: r_{i-1}->r_i, leg n: r_{n-1}->gate
    leg_times = [0] * (n + 1)

    last_r = ordered[-1][0]
    d_last_gate = road_distance_km(
        last_r.restaurant_lat,
        last_r.restaurant_lng,
        req.gate.latitude,
        req.gate.longitude,
        req.road_circuity_factor,
    )
    t_last_gate = travel_minutes(d_last_gate, req.average_speed_kmph)
    leg_dists[n] = round(d_last_gate, 3)
    leg_times[n] = t_last_gate

    departures[n - 1] = target_gate_arrival - t_last_gate
    arrivals[n - 1] = departures[n - 1] - req.pickup_service_minutes

    for i in range(n - 2, -1, -1):
        r_cur = ordered[i][0]
        r_nxt = ordered[i + 1][0]
        d_leg = road_distance_km(
            r_cur.restaurant_lat,
            r_cur.restaurant_lng,
            r_nxt.restaurant_lat,
            r_nxt.restaurant_lng,
            req.road_circuity_factor,
        )
        t_leg = travel_minutes(d_leg, req.average_speed_kmph)
        leg_dists[i + 1] = round(d_leg, 3)
        leg_times[i + 1] = t_leg
        departures[i] = arrivals[i + 1] - t_leg
        arrivals[i] = departures[i] - req.pickup_service_minutes

    first_r = ordered[0][0]
    d_rider_first = road_distance_km(
        rider.start_lat,
        rider.start_lng,
        first_r.restaurant_lat,
        first_r.restaurant_lng,
        req.road_circuity_factor,
    )
    t_rider_first = travel_minutes(d_rider_first, req.average_speed_kmph)
    leg_dists[0] = round(d_rider_first, 3)
    leg_times[0] = t_rider_first
    rider_dispatch = max(req.cutoff_minute, arrivals[0] - t_rider_first)

    # Shift forward only if earliest rider dispatch beats cutoff
    actual_first_arr = rider_dispatch + t_rider_first
    if actual_first_arr > arrivals[0]:
        shift = actual_first_arr - arrivals[0]
        arrivals = [a + shift for a in arrivals]
        departures = [d + shift for d in departures]
        target_gate_arrival += shift

    cook_schedules: List[CookScheduleOutput] = []
    route_stops: List[RouteStopOutput] = [
        RouteStopOutput(
            sequence=1,
            stop_type="RIDER_START",
            location_id=rider.rider_id,
            location_name=f"Rider {rider.name} Dispatch",
            latitude=rider.start_lat,
            longitude=rider.start_lng,
            order_ids=[],
            student_names=[],
            arrival_minute=rider_dispatch,
            ready_minute=rider_dispatch,
            wait_minutes=0,
            departure_minute=rider_dispatch,
            leg_distance_km=0.0,
            cumulative_distance_km=0.0,
            arrival_time_str=minute_to_time_str(rider_dispatch),
            departure_time_str=minute_to_time_str(rider_dispatch),
        )
    ]

    cum_dist = 0.0
    for i, grp in enumerate(ordered):
        rep = grp[0]
        max_prep = max(o.prep_time_minutes for o in grp)
        start_cook = max(0, arrivals[i] - max_prep)
        cum_dist = round(cum_dist + leg_dists[i], 3)

        cook_schedules.append(
            CookScheduleOutput(
                restaurant_id=rep.restaurant_id,
                restaurant_name=rep.restaurant_name,
                prep_time_minutes=max_prep,
                start_cooking_minute=start_cook,
                start_cooking_str=minute_to_time_str(start_cook),
                pickup_arrival_minute=arrivals[i],
                pickup_arrival_str=minute_to_time_str(arrivals[i]),
                pickup_departure_minute=departures[i],
                pickup_departure_str=minute_to_time_str(departures[i]),
                order_count=len(grp),
                member_names=sorted({o.member_name for o in grp}),
            )
        )

        route_stops.append(
            RouteStopOutput(
                sequence=len(route_stops) + 1,
                stop_type="RESTAURANT_PICKUP",
                location_id=rep.restaurant_id,
                location_name=rep.restaurant_name,
                latitude=rep.restaurant_lat,
                longitude=rep.restaurant_lng,
                order_ids=[o.order_id for o in grp],
                student_names=[o.member_name for o in grp],
                arrival_minute=arrivals[i],
                ready_minute=arrivals[i],
                wait_minutes=0,
                departure_minute=departures[i],
                leg_distance_km=leg_dists[i],
                cumulative_distance_km=cum_dist,
                arrival_time_str=minute_to_time_str(arrivals[i]),
                departure_time_str=minute_to_time_str(departures[i]),
            )
        )

    cum_dist = round(cum_dist + leg_dists[n], 3)
    flat_orders = [o for g in ordered for o in g]
    route_stops.append(
        RouteStopOutput(
            sequence=len(route_stops) + 1,
            stop_type="CAMPUS_GATE",
            location_id=req.gate.id,
            location_name=req.gate.name,
            latitude=req.gate.latitude,
            longitude=req.gate.longitude,
            order_ids=[o.order_id for o in flat_orders],
            student_names=[o.member_name for o in flat_orders],
            arrival_minute=target_gate_arrival,
            ready_minute=req.window_start_minute,
            wait_minutes=max(0, req.window_start_minute - target_gate_arrival),
            departure_minute=target_gate_arrival + req.gate.dropoff_dwell_minutes,
            leg_distance_km=leg_dists[n],
            cumulative_distance_km=cum_dist,
            arrival_time_str=minute_to_time_str(target_gate_arrival),
            departure_time_str=minute_to_time_str(
                target_gate_arrival + req.gate.dropoff_dwell_minutes
            ),
        )
    )

    max_food_age = max(0, target_gate_arrival - departures[0])
    return cook_schedules, route_stops, cum_dist, max_food_age, target_gate_arrival


def _group_greedily(
    rest_chunks: List[List[HuddleOrderInput]],
    req: PoolAssignmentRequest,
    available_riders: List[RiderInput],
) -> List[List[List[HuddleOrderInput]]]:
    # Pack restaurant chunks into feasible runs respecting capacity, food age, and detour
    runs_groups: List[List[List[HuddleOrderInput]]] = []

    for chunk in rest_chunks:
        chunk_load = sum(o.unit_load for o in chunk)
        placed = False

        for r_idx, existing in enumerate(runs_groups):
            existing_load = sum(o.unit_load for g in existing for o in g)
            trial_groups = existing + [chunk]
            rider_ref = available_riders[r_idx % len(available_riders)]
            cap = min(req.max_orders_per_run, rider_ref.capacity)
            if existing_load + chunk_load > cap:
                continue

            # Check detour and food-age limit across combined stops
            _, _, trial_dist, trial_age, _ = _evaluate_run_schedule(
                trial_groups, req, rider_ref
            )
            solo_sum = sum(
                _restaurant_solo_dist_km(g[0].restaurant_lat, g[0].restaurant_lng, req)
                for g in trial_groups
            )
            max_solo = max(
                _restaurant_solo_dist_km(g[0].restaurant_lat, g[0].restaurant_lng, req)
                for g in trial_groups
            )
            extra_detour = max(0.0, trial_dist - max(solo_sum, max_solo))
            if trial_age <= req.max_food_age_minutes and (
                len(trial_groups) == 1 or extra_detour <= req.max_detour_km
            ):
                existing.append(chunk)
                placed = True
                break

        if not placed:
            runs_groups.append([chunk])

    return runs_groups


def _group_with_ortools(
    chunks: List[List[HuddleOrderInput]],
    req: PoolAssignmentRequest,
    capacity: int,
) -> Optional[List[List[List[HuddleOrderInput]]]]:
    """
    Capacitated open routing over restaurant chunks: fewest runs first, then least distance.
    Node 0 is the gate; routes start free at their first pickup. Food age is the ride time from
    the first pickup to the gate. Returns None if OR-Tools is unavailable or finds no solution.
    """
    try:
        from ortools.constraint_solver import pywrapcp, routing_enums_pb2
    except ImportError:
        return None

    points = [(req.gate.latitude, req.gate.longitude)] + [
        (c[0].restaurant_lat, c[0].restaurant_lng) for c in chunks
    ]
    n = len(points)
    km = [
        [road_distance_km(*a, *b, req.road_circuity_factor) for b in points]
        for a in points
    ]

    def arc_metres(i: int, j: int) -> int:
        return 0 if i == 0 else int(round(km[i][j] * 1000))

    def age_minutes(i: int, j: int) -> int:
        if i == 0:
            return 0
        drive = travel_minutes(km[i][j], req.average_speed_kmph)
        if j == 0:
            # A lone pickup that is already too far cannot be split further.
            return min(drive, req.max_food_age_minutes)
        return drive + req.pickup_service_minutes

    manager = pywrapcp.RoutingIndexManager(n, len(chunks), 0)
    routing = pywrapcp.RoutingModel(manager)

    cost = routing.RegisterTransitCallback(
        lambda a, b: arc_metres(manager.IndexToNode(a), manager.IndexToNode(b))
    )
    routing.SetArcCostEvaluatorOfAllVehicles(cost)
    routing.SetFixedCostOfAllVehicles(1_000_000)

    loads = [0] + [sum(o.unit_load for o in c) for c in chunks]
    demand = routing.RegisterUnaryTransitCallback(lambda a: loads[manager.IndexToNode(a)])
    routing.AddDimension(demand, 0, capacity, True, "Load")

    age = routing.RegisterTransitCallback(
        lambda a, b: age_minutes(manager.IndexToNode(a), manager.IndexToNode(b))
    )
    routing.AddDimension(age, 0, req.max_food_age_minutes, True, "FoodAge")

    # No direct hop between two pickups that are further apart than the detour limit.
    for i in range(1, n):
        for j in range(1, n):
            if i != j and km[i][j] > req.max_detour_km:
                routing.NextVar(manager.NodeToIndex(i)).RemoveValue(manager.NodeToIndex(j))

    params = pywrapcp.DefaultRoutingSearchParameters()
    params.first_solution_strategy = (
        routing_enums_pb2.FirstSolutionStrategy.PARALLEL_CHEAPEST_INSERTION
    )
    params.time_limit.FromSeconds(2)
    solution = routing.SolveWithParameters(params)
    if solution is None:
        return None

    runs: List[List[List[HuddleOrderInput]]] = []
    for vehicle in range(len(chunks)):
        index = solution.Value(routing.NextVar(routing.Start(vehicle)))
        stops: List[List[HuddleOrderInput]] = []
        while not routing.IsEnd(index):
            stops.append(chunks[manager.IndexToNode(index) - 1])
            index = solution.Value(routing.NextVar(index))
        if stops:
            runs.append(stops)
    return runs


def assign_cutoff_pools(req: PoolAssignmentRequest) -> PoolAssignmentResponse:
    """
    Assign pooled orders at window cutoff into capacity- and freshness-compliant pickup runs,
    back-scheduling kitchen start times and computing trips saved + fair rider payouts.
    """
    # Deliveries needed without pooling: one per member per restaurant.
    solo_trips = len({(o.member_id, o.restaurant_id) for o in req.orders})
    distinct_members = {o.member_id for o in req.orders}
    member_count = len(distinct_members) if distinct_members else len(req.orders)

    if member_count < req.min_pool_size:
        return PoolAssignmentResponse(
            window_id=req.window_id,
            status="FALLBACK",
            member_count=member_count,
            min_pool_size=req.min_pool_size,
            trips_before=solo_trips,
            trips_after=solo_trips,
            trips_saved=0,
            total_distance_km=0.0,
            total_baseline_distance_km=0.0,
            total_rider_payout_inr=0.0,
            fallback_reason=(
                f"Only {member_count} member(s) joined before cutoff (minimum {req.min_pool_size} required). "
                "Converted to normal solo delivery."
            ),
            runs=[],
        )

    if not req.riders:
        return PoolAssignmentResponse(
            window_id=req.window_id,
            status="NO_RIDERS",
            member_count=member_count,
            min_pool_size=req.min_pool_size,
            trips_before=solo_trips,
            trips_after=0,
            trips_saved=0,
            total_distance_km=0.0,
            total_baseline_distance_km=0.0,
            total_rider_payout_inr=0.0,
            fallback_reason="No available riders in pool.",
            runs=[],
        )

    # Group orders by restaurant first so multiple students at the same restaurant share 1 stop
    by_restaurant: Dict[str, List[HuddleOrderInput]] = defaultdict(list)
    for o in req.orders:
        by_restaurant[o.restaurant_id].append(o)

    # Split oversized restaurant groups that exceed max_orders_per_run / max rider capacity
    max_cap_limit = min(req.max_orders_per_run, max(r.capacity for r in req.riders))
    rest_chunks: List[List[HuddleOrderInput]] = []
    for rid in sorted(by_restaurant.keys()):
        group = sorted(by_restaurant[rid], key=lambda x: x.order_id)
        cur: List[HuddleOrderInput] = []
        cur_load = 0
        for o in group:
            if cur and cur_load + o.unit_load > max_cap_limit:
                rest_chunks.append(cur)
                cur = [o]
                cur_load = o.unit_load
            else:
                cur.append(o)
                cur_load += o.unit_load
        if cur:
            rest_chunks.append(cur)

    available_riders = [r.model_copy() for r in req.riders]
    runs_groups = _group_with_ortools(rest_chunks, req, max_cap_limit)
    solver = "OR_TOOLS"
    if runs_groups is None:
        solver = "GREEDY_FALLBACK"
        runs_groups = _group_greedily(rest_chunks, req, available_riders)

    outputs: List[PickupRunOutput] = []
    total_dist = 0.0
    total_base_dist = 0.0
    total_payout = 0.0

    for idx, groups in enumerate(runs_groups, start=1):
        flat = [o for g in groups for o in g]
        need_load = sum(o.unit_load for o in flat)
        eligible = [r for r in available_riders if r.capacity >= need_load]
        rider = min(
            eligible if eligible else available_riders,
            key=lambda r: (
                road_distance_km(
                    r.start_lat,
                    r.start_lng,
                    groups[0][0].restaurant_lat,
                    groups[0][0].restaurant_lng,
                    req.road_circuity_factor,
                ),
                r.rider_id,
            ),
        )
        if rider in available_riders and len(available_riders) > 1:
            available_riders.remove(rider)

        cook_scheds, stops, run_dist, food_age, gate_arr = _evaluate_run_schedule(
            groups, req, rider, presequenced=solver == "OR_TOOLS"
        )
        # Baseline solo distance: if every order had its own dedicated solo rider trip
        base_solo_dist = round(
            sum(
                _restaurant_solo_dist_km(o.restaurant_lat, o.restaurant_lng, req)
                for o in flat
            ),
            3,
        )
        dist_saved = round(max(0.0, base_solo_dist - run_dist), 3)
        distinct_pickups = len({o.restaurant_id for o in flat})
        total_items = sum(o.item_count for o in flat)

        rider_payout = round(
            distinct_pickups * req.rider_pickup_pay_inr
            + req.rider_drop_pay_inr
            + total_items * req.rider_item_bonus_inr,
            2,
        )
        payout_breakdown = (
            f"{distinct_pickups} pickup(s) x ₹{req.rider_pickup_pay_inr:.0f} + "
            f"1 gate drop x ₹{req.rider_drop_pay_inr:.0f} + "
            f"{total_items} item(s) x ₹{req.rider_item_bonus_inr:.0f}"
        )

        total_dist += run_dist
        total_base_dist += base_solo_dist
        total_payout += rider_payout

        outputs.append(
            PickupRunOutput(
                run_code=f"RUN-{idx}",
                rider_id=rider.rider_id,
                rider_name=rider.name,
                window_id=req.window_id,
                window_label=req.window_label,
                gate_id=req.gate.id,
                gate_name=req.gate.name,
                order_ids=[o.order_id for o in flat],
                member_names=sorted({o.member_name for o in flat}),
                restaurant_names=[cs.restaurant_name for cs in cook_scheds],
                cook_schedules=cook_scheds,
                route_stops=stops,
                total_distance_km=round(run_dist, 2),
                baseline_solo_distance_km=round(base_solo_dist, 2),
                distance_saved_km=round(dist_saved, 2),
                max_food_age_minutes=food_age,
                gate_arrival_minute=gate_arr,
                gate_arrival_str=minute_to_time_str(gate_arr),
                rider_payout_inr=rider_payout,
                payout_breakdown=payout_breakdown,
            )
        )

    trips_before = solo_trips
    trips_after = len(outputs)
    return PoolAssignmentResponse(
        window_id=req.window_id,
        status="OPTIMISED",
        member_count=member_count,
        min_pool_size=req.min_pool_size,
        trips_before=trips_before,
        trips_after=trips_after,
        trips_saved=max(0, trips_before - trips_after),
        total_distance_km=round(total_dist, 2),
        total_baseline_distance_km=round(total_base_dist, 2),
        total_rider_payout_inr=round(total_payout, 2),
        solver=solver,
        runs=outputs,
    )
