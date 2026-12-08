from __future__ import annotations

from typing import Dict, List, Optional, Tuple

from ortools.constraint_solver import pywrapcp, routing_enums_pb2

from app.clustering.batching import (
    cluster_compatible_orders,
    evaluate_solo_feasibility,
    group_by_compatible_windows,
    solo_distance_to_gate_km,
)
from app.models import (
    BatchOutput,
    GateInput,
    OptimizationConfig,
    OptimizationMetrics,
    OptimizationRequest,
    OptimizationResponse,
    OrderInput,
    RiderInput,
    RouteStopOutput,
    SplitExplanation,
)
from app.routing.geo import build_distance_time_matrices, road_distance_km, travel_minutes
from app.scheduling.windows import common_window, minute_to_time_str, order_ready_minute


def _pick_best_rider(
    cluster: List[OrderInput],
    available_riders: List[RiderInput],
    config: OptimizationConfig,
) -> RiderInput:
    """Select the closest available rider with enough capacity (or highest capacity fallback)."""
    total_load = sum(o.unit_load for o in cluster)
    eligible = [r for r in available_riders if r.capacity >= total_load]
    pool = eligible if eligible else available_riders

    centroid_lat = sum(o.restaurant_lat for o in cluster) / len(cluster)
    centroid_lng = sum(o.restaurant_lng for o in cluster) / len(cluster)

    return min(
        pool,
        key=lambda r: (
            road_distance_km(r.start_lat, r.start_lng, centroid_lat, centroid_lng, config.road_circuity_factor),
            r.available_from_minute,
            r.rider_id,
        ),
    )


def _solve_cluster_ortools(
    cluster: List[OrderInput],
    gate: GateInput,
    rider: RiderInput,
    config: OptimizationConfig,
) -> Optional[Tuple[List[OrderInput], float]]:
    """
    Solve single-vehicle pickup sequence + time windows using Google OR-Tools VRPTW.
    Nodes:
      0 = rider start
      1..N = restaurant pickup orders
      N+1 = campus gate dropoff
    Returns ordered list of orders and objective score, or None if infeasible.
    """
    n_orders = len(cluster)
    if n_orders == 1:
        return list(cluster), 1.0

    points: List[Tuple[str, float, float]] = [(rider.rider_id, rider.start_lat, rider.start_lng)]
    for o in cluster:
        points.append((o.order_id, o.restaurant_lat, o.restaurant_lng))
    points.append((gate.id, gate.latitude, gate.longitude))

    dist_m, time_min = build_distance_time_matrices(
        points,
        circuity_factor=config.road_circuity_factor,
        speed_kmph=config.average_speed_kmph,
    )

    gate_idx = n_orders + 1
    manager = pywrapcp.RoutingIndexManager(len(points), 1, [0], [gate_idx])
    routing = pywrapcp.RoutingModel(manager)

    # Composite arc cost balancing distance, travel time, and pickup efficiency
    def arc_cost_cb(from_index: int, to_index: int) -> int:
        from_node = manager.IndexToNode(from_index)
        to_node = manager.IndexToNode(to_index)
        d_m = dist_m[from_node][to_node]
        t_m = time_min[from_node][to_node]
        # Weight: 12 per 100m + 10 per minute
        return int(round(d_m * 0.12)) + t_m * 10

    cost_eval_idx = routing.RegisterTransitCallback(arc_cost_cb)
    routing.SetArcCostEvaluatorOfAllVehicles(cost_eval_idx)

    # Time dimension (travel time + pickup service time)
    def time_cb(from_index: int, to_index: int) -> int:
        from_node = manager.IndexToNode(from_index)
        to_node = manager.IndexToNode(to_index)
        service = 0
        if 1 <= from_node <= n_orders:
            # Skip extra dwell if consecutive stops share exact same restaurant
            if 1 <= to_node <= n_orders and cluster[from_node - 1].restaurant_id == cluster[to_node - 1].restaurant_id:
                service = 0
            else:
                service = config.pickup_service_minutes
        return service + time_min[from_node][to_node]

    time_eval_idx = routing.RegisterTransitCallback(time_cb)
    win_start, win_end = common_window(cluster)
    horizon = max(win_end + 60, 180)

    routing.AddDimension(
        time_eval_idx,
        config.max_rider_wait_minutes + 30,  # allow waiting up to cap
        horizon,
        False,
        "Time",
    )
    time_dim = routing.GetDimensionOrDie("Time")

    # Start time lower bound (use routing.Start(0) for start depot)
    start_index = routing.Start(0)
    end_index = routing.End(0)
    start_low = min(rider.available_from_minute, win_end)
    time_dim.CumulVar(start_index).SetRange(start_low, win_end)

    # Each restaurant node cannot depart before food is ready
    for i, order in enumerate(cluster, start=1):
        idx = manager.NodeToIndex(i)
        ready = min(order_ready_minute(order), win_end)
        time_dim.CumulVar(idx).SetRange(ready, win_end)
        # Soft preference for minimizing waiting / late finish
        time_dim.SetCumulVarSoftUpperBound(idx, max(ready, win_end - 2), 5)

    # Campus gate arrival window (use routing.End(0) — NodeToIndex(gate_idx) is invalid for end depots)
    gate_var = time_dim.CumulVar(end_index)
    gate_var.SetRange(0, win_end)
    # Prefer arriving within [win_start, win_end] near midpoint
    target_mid = (win_start + win_end) // 2
    time_dim.SetCumulVarSoftLowerBound(end_index, win_start, 4)
    time_dim.SetCumulVarSoftUpperBound(end_index, target_mid, 2)

    # Capacity dimension
    demands = [0] + [o.unit_load for o in cluster] + [0]

    def demand_cb(from_index: int) -> int:
        return demands[manager.IndexToNode(from_index)]

    demand_idx = routing.RegisterUnaryTransitCallback(demand_cb)
    routing.AddDimensionWithVehicleCapacity(demand_idx, 0, [rider.capacity], True, "Capacity")

    search_params = pywrapcp.DefaultRoutingSearchParameters()
    search_params.first_solution_strategy = routing_enums_pb2.FirstSolutionStrategy.PATH_CHEAPEST_ARC
    search_params.local_search_metaheuristic = routing_enums_pb2.LocalSearchMetaheuristic.GUIDED_LOCAL_SEARCH
    search_params.time_limit.FromMilliseconds(400)

    solution = routing.SolveWithParameters(search_params)
    if solution is None:
        return None

    ordered: List[OrderInput] = []
    index = routing.Start(0)
    while not routing.IsEnd(index):
        node = manager.IndexToNode(index)
        if 1 <= node <= n_orders:
            ordered.append(cluster[node - 1])
        index = solution.Value(routing.NextVar(index))

    if len(ordered) != n_orders:
        return None
    return ordered, float(solution.ObjectiveValue())


def _solve_cluster_fallback(
    cluster: List[OrderInput],
    gate: GateInput,
    rider: RiderInput,
    config: OptimizationConfig,
) -> Tuple[List[OrderInput], float]:
    """
    Deterministic Nearest-Insertion + Earliest-Ready heuristic fallback when OR-Tools is unavailable or bypassed.
    """
    if len(cluster) <= 1:
        return list(cluster), 1.0

    remaining = list(cluster)
    ordered: List[OrderInput] = []
    cur_lat, cur_lng = rider.start_lat, rider.start_lng
    cur_time = rider.available_from_minute
    total_score = 0.0

    while remaining:
        # Score candidates by (wait + travel_to_pickup + remaining_dist_to_gate)
        def score_fn(o: OrderInput) -> Tuple[float, int, str]:
            d_pick = road_distance_km(cur_lat, cur_lng, o.restaurant_lat, o.restaurant_lng, config.road_circuity_factor)
            t_pick = travel_minutes(d_pick, config.average_speed_kmph)
            arr = cur_time + t_pick
            wait = max(0, order_ready_minute(o) - arr)
            d_gate = solo_distance_to_gate_km(o, gate, config)
            # Prefer farthest-from-gate early if close to rider, else nearest feasible pickup
            return (t_pick * 10 + wait * 6 + d_pick * 12 - d_gate * 1.5, order_ready_minute(o), o.order_id)

        nxt = min(remaining, key=score_fn)
        d_pick = road_distance_km(cur_lat, cur_lng, nxt.restaurant_lat, nxt.restaurant_lng, config.road_circuity_factor)
        t_pick = travel_minutes(d_pick, config.average_speed_kmph)
        arr = cur_time + t_pick
        ready = order_ready_minute(nxt)
        wait = max(0, ready - arr)
        cur_time = max(arr, ready) + config.pickup_service_minutes
        cur_lat, cur_lng = nxt.restaurant_lat, nxt.restaurant_lng
        total_score += d_pick * 120 + t_pick * 10 + wait * 6
        ordered.append(nxt)
        remaining.remove(nxt)

    d_last = road_distance_km(cur_lat, cur_lng, gate.latitude, gate.longitude, config.road_circuity_factor)
    total_score += d_last * 120 + travel_minutes(d_last, config.average_speed_kmph) * 10
    return ordered, round(total_score, 2)


def _simulate_route(
    ordered_orders: List[OrderInput],
    gate: GateInput,
    rider: RiderInput,
    config: OptimizationConfig,
) -> Tuple[List[RouteStopOutput], float, int, int, int]:
    """
    Simulate exact timeline along a sequenced list of pickups ending at campus gate.
    Smart dispatch: rider leaves at optimal dispatch time to minimize waiting at the first restaurant
    while still arriving in window.
    """
    first = ordered_orders[0]
    d_start_to_first = road_distance_km(
        rider.start_lat,
        rider.start_lng,
        first.restaurant_lat,
        first.restaurant_lng,
        config.road_circuity_factor,
    )
    t_start_to_first = travel_minutes(d_start_to_first, config.average_speed_kmph)
    # Dispatch just in time so rider arrives when first order is ready (subject to rider availability)
    ideal_dispatch = max(rider.available_from_minute, order_ready_minute(first) - t_start_to_first)

    stops: List[RouteStopOutput] = []
    cum_dist = 0.0
    total_wait = 0
    total_travel = 0

    stops.append(
        RouteStopOutput(
            sequence=1,
            stop_type="RIDER_START",
            location_id=rider.rider_id,
            location_name=f"Rider {rider.name} Dispatch",
            latitude=rider.start_lat,
            longitude=rider.start_lng,
            order_ids=[],
            student_names=[],
            arrival_minute=ideal_dispatch,
            ready_minute=ideal_dispatch,
            wait_minutes=0,
            departure_minute=ideal_dispatch,
            leg_distance_km=0.0,
            cumulative_distance_km=0.0,
            arrival_time_str=minute_to_time_str(ideal_dispatch),
            departure_time_str=minute_to_time_str(ideal_dispatch),
        )
    )

    cur_lat, cur_lng = rider.start_lat, rider.start_lng
    cur_min = ideal_dispatch
    prev_restaurant_id: Optional[str] = None

    for idx, order in enumerate(ordered_orders):
        d_leg = road_distance_km(cur_lat, cur_lng, order.restaurant_lat, order.restaurant_lng, config.road_circuity_factor)
        t_leg = travel_minutes(d_leg, config.average_speed_kmph)
        arrival = cur_min + t_leg
        ready = order_ready_minute(order)
        wait = max(0, ready - arrival)
        service = 0 if prev_restaurant_id == order.restaurant_id else config.pickup_service_minutes
        departure = max(arrival, ready) + service

        cum_dist = round(cum_dist + d_leg, 3)
        total_travel += t_leg
        total_wait += wait

        stops.append(
            RouteStopOutput(
                sequence=len(stops) + 1,
                stop_type="RESTAURANT_PICKUP",
                location_id=order.restaurant_id,
                location_name=order.restaurant_name,
                latitude=order.restaurant_lat,
                longitude=order.restaurant_lng,
                order_ids=[order.order_id],
                student_names=[order.student_name],
                arrival_minute=arrival,
                ready_minute=ready,
                wait_minutes=wait,
                departure_minute=departure,
                leg_distance_km=d_leg,
                cumulative_distance_km=cum_dist,
                arrival_time_str=minute_to_time_str(arrival),
                departure_time_str=minute_to_time_str(departure),
            )
        )

        cur_lat, cur_lng = order.restaurant_lat, order.restaurant_lng
        cur_min = departure
        prev_restaurant_id = order.restaurant_id

    # Final leg to campus gate
    d_gate = road_distance_km(cur_lat, cur_lng, gate.latitude, gate.longitude, config.road_circuity_factor)
    t_gate = travel_minutes(d_gate, config.average_speed_kmph)
    gate_arrival = cur_min + t_gate
    win_start, win_end = common_window(ordered_orders)
    gate_wait = max(0, win_start - gate_arrival)
    cum_dist = round(cum_dist + d_gate, 3)
    total_travel += t_gate

    stops.append(
        RouteStopOutput(
            sequence=len(stops) + 1,
            stop_type="CAMPUS_GATE",
            location_id=gate.id,
            location_name=gate.name,
            latitude=gate.latitude,
            longitude=gate.longitude,
            order_ids=[o.order_id for o in ordered_orders],
            student_names=[o.student_name for o in ordered_orders],
            arrival_minute=gate_arrival,
            ready_minute=win_start,
            wait_minutes=gate_wait,
            departure_minute=max(gate_arrival, win_start) + gate.dropoff_dwell_minutes,
            leg_distance_km=d_gate,
            cumulative_distance_km=cum_dist,
            arrival_time_str=minute_to_time_str(gate_arrival),
            departure_time_str=minute_to_time_str(max(gate_arrival, win_start) + gate.dropoff_dwell_minutes),
        )
    )

    return stops, cum_dist, total_travel, total_wait, gate_arrival


def _split_by_capacity_and_feasibility(
    cluster: List[OrderInput],
    gate: GateInput,
    riders: List[RiderInput],
    config: OptimizationConfig,
) -> Tuple[List[Tuple[List[OrderInput], RiderInput, str, float]], List[SplitExplanation]]:
    """
    Ensure every sub-batch satisfies rider capacity, max wait, and window end.
    Uses OR-Tools VRPTW (or deterministic fallback) and splits cleanly if needed.
    """
    results: List[Tuple[List[OrderInput], RiderInput, str, float]] = []
    extra_splits: List[SplitExplanation] = []
    pool = list(riders)

    # First split by effective capacity of the available pool (bounded by min if heterogeneous)
    total_cluster_load = sum(o.unit_load for o in cluster)
    eligible_caps = [r.capacity for r in pool if r.capacity >= total_cluster_load]
    max_cap = max(eligible_caps) if eligible_caps else max((r.capacity for r in pool), default=3)
    capacity_chunks: List[List[OrderInput]] = []
    current_chunk: List[OrderInput] = []
    current_load = 0

    for o in sorted(cluster, key=lambda x: (order_ready_minute(x), x.order_id)):
        if current_load + o.unit_load > max_cap and current_chunk:
            capacity_chunks.append(current_chunk)
            extra_splits.append(
                SplitExplanation(
                    order_id=o.order_id,
                    student_name=o.student_name,
                    restaurant_name=o.restaurant_name,
                    reason_code="CAPACITY_LIMIT",
                    explanation=(
                        f"Rider carrying capacity limit ({max_cap} orders) reached; "
                        f"{o.student_name}'s order ({o.restaurant_name}) assigned to next rider batch."
                    ),
                )
            )
            current_chunk = [o]
            current_load = o.unit_load
        else:
            current_chunk.append(o)
            current_load += o.unit_load

    if current_chunk:
        capacity_chunks.append(current_chunk)

    for chunk in capacity_chunks:
        if not pool:
            pool = list(riders)
        rider = _pick_best_rider(chunk, pool, config)
        if rider in pool and len(pool) > 1:
            pool.remove(rider)

        # Enforce actual assigned rider capacity if heterogeneous pool assigned smaller rider
        chunk_load = sum(o.unit_load for o in chunk)
        if chunk_load > rider.capacity and len(chunk) > 1:
            trimmed: List[OrderInput] = []
            overflow: List[OrderInput] = []
            acc_load = 0
            for co in chunk:
                if acc_load + co.unit_load <= rider.capacity or not trimmed:
                    trimmed.append(co)
                    acc_load += co.unit_load
                else:
                    overflow.append(co)
            chunk = trimmed
            for ov in overflow:
                r_ov = _pick_best_rider([ov], pool if pool else riders, config)
                extra_splits.append(
                    SplitExplanation(
                        order_id=ov.order_id,
                        student_name=ov.student_name,
                        restaurant_name=ov.restaurant_name,
                        reason_code="CAPACITY_LIMIT",
                        explanation=(
                            f"Assigned rider {rider.name} capacity ({rider.capacity}) reached; "
                            f"{ov.student_name}'s order routed with {r_ov.name}."
                        ),
                    )
                )
                results.append(([ov], r_ov, "FALLBACK_HEURISTIC" if config.solver_mode == "fallback" else "OR_TOOLS_VRPTW", 1.0))

        ordered: Optional[List[OrderInput]] = None
        solver_used = "FALLBACK_HEURISTIC"
        obj_score = 0.0

        if config.solver_mode in ("auto", "ortools"):
            solved = _solve_cluster_ortools(chunk, gate, rider, config)
            if solved is not None:
                ordered, obj_score = solved
                solver_used = "OR_TOOLS_VRPTW"

        if ordered is None:
            ordered, obj_score = _solve_cluster_fallback(chunk, gate, rider, config)
            solver_used = "FALLBACK_HEURISTIC"

        # Verify simulated feasibility (window_end, max_rider_wait, & max_bag_dwell)
        stops, _, _, total_wait, gate_arrival = _simulate_route(ordered, gate, rider, config)
        _, win_end = common_window(ordered)
        bag_dwell = (gate_arrival - stops[1].departure_minute) if len(stops) >= 3 else 0

        if len(ordered) > 1 and (
            gate_arrival > win_end
            or total_wait > config.max_rider_wait_minutes
            or bag_dwell > config.max_bag_dwell_minutes
        ):
            # Split off the last or offending order to preserve feasibility of the rest
            if rider not in pool:
                pool.append(rider)
            for split_idx in range(len(ordered) - 1, 0, -1):
                head = ordered[:split_idx]
                tail = ordered[split_idx:]
                head_rider = _pick_best_rider(head, pool if pool else riders, config)
                h_stops, _, _, hw, ha = _simulate_route(head, gate, head_rider, config)
                _, h_end = common_window(head)
                h_dwell = (ha - h_stops[1].departure_minute) if len(h_stops) >= 3 else 0
                if ha <= h_end and hw <= config.max_rider_wait_minutes and h_dwell <= config.max_bag_dwell_minutes:
                    if head_rider in pool and len(pool) > 1:
                        pool.remove(head_rider)
                    results.append((head, head_rider, solver_used, obj_score))
                    for t_order in tail:
                        r2 = _pick_best_rider([t_order], pool if pool else riders, config)
                        if r2 in pool and len(pool) > 1:
                            pool.remove(r2)
                        is_dwell = bag_dwell > config.max_bag_dwell_minutes and gate_arrival <= win_end
                        extra_splits.append(
                            SplitExplanation(
                                order_id=t_order.order_id,
                                student_name=t_order.student_name,
                                restaurant_name=t_order.restaurant_name,
                                reason_code="THERMAL_DWELL_LIMIT" if is_dwell else "TIME_WINDOW_PROTECTION",
                                explanation=(
                                    f"Including {t_order.restaurant_name} caused {bag_dwell}m food bag dwell (exceeds {config.max_bag_dwell_minutes}m thermal limit); split to keep food fresh."
                                    if is_dwell
                                    else f"Including {t_order.restaurant_name} pushed gate arrival to {minute_to_time_str(gate_arrival)} (past {minute_to_time_str(win_end)}) or exceeded rider wait limit; split into separate batch."
                                ),
                            )
                        )
                        results.append(([t_order], r2, solver_used, 1.0))
                    break
            else:
                for t_order in ordered:
                    r2 = _pick_best_rider([t_order], pool if pool else riders, config)
                    results.append(([t_order], r2, solver_used, 1.0))
        else:
            results.append((ordered, rider, solver_used, obj_score))

    return results, extra_splits


def optimize_gate_windows(request: OptimizationRequest) -> OptimizationResponse:
    """
    Main optimization entrypoint:
    1. Filter solo-unfeasible orders (impossible window).
    2. Partition by overlapping delivery windows.
    3. Cluster by spatial corridor & prep-time compatibility.
    4. Sequence & validate each batch using Google OR-Tools VRPTW (with deterministic fallback).
    5. Compute transparent distance, travel time, and illustrative unit-economics savings.
    """
    config = request.config
    gate = request.gate

    if not request.orders or not request.riders:
        unfeas = [
            SplitExplanation(
                order_id=o.order_id,
                student_name=o.student_name,
                restaurant_name=o.restaurant_name,
                reason_code="NO_RIDERS_AVAILABLE",
                explanation="No delivery partners available in pool for requested window.",
            )
            for o in (request.orders if not request.riders else [])
        ]
        return OptimizationResponse(
            solver_engine="OR_TOOLS_VRPTW" if config.solver_mode != "fallback" else "FALLBACK_HEURISTIC",
            batches=[],
            split_explanations=[],
            unfeasible_orders=unfeas,
            metrics=OptimizationMetrics(
                total_orders=len(request.orders),
                coordinated_orders=0,
                solo_orders=0,
                unfeasible_orders=len(unfeas),
                total_batches=0,
                multi_order_batches=0,
                average_batch_size=0.0,
                total_optimized_distance_km=0.0,
                total_baseline_distance_km=0.0,
                distance_saved_km=0.0,
                total_baseline_cost_inr=0.0,
                total_optimized_cost_inr=0.0,
                total_savings_inr=0.0,
            ),
        )

    gate_matched_orders: List[OrderInput] = []
    gate_mismatch_unfeasible: List[SplitExplanation] = []
    for o in request.orders:
        if o.gate_id and o.gate_id != gate.id:
            gate_mismatch_unfeasible.append(
                SplitExplanation(
                    order_id=o.order_id,
                    student_name=o.student_name,
                    restaurant_name=o.restaurant_name,
                    reason_code="GATE_MISMATCH",
                    explanation=f"Order destination {o.gate_id} does not match target hub {gate.id}.",
                )
            )
        else:
            gate_matched_orders.append(o)

    feasible_orders, unfeasible_orders = evaluate_solo_feasibility(gate_matched_orders, gate, config)
    unfeasible_orders = gate_mismatch_unfeasible + unfeasible_orders
    window_buckets = group_by_compatible_windows(feasible_orders)

    all_batches: List[BatchOutput] = []
    all_splits: List[SplitExplanation] = []
    # Clone riders so multi-trip availability times & positions update cleanly without mutating request
    available_riders: List[RiderInput] = [r.model_copy() for r in request.riders]

    batch_counter = 1
    used_solvers = set()

    if len(window_buckets) > 1:
        for b_idx, bucket in enumerate(window_buckets[1:], start=2):
            for o in bucket:
                all_splits.append(
                    SplitExplanation(
                        order_id=o.order_id,
                        student_name=o.student_name,
                        restaurant_name=o.restaurant_name,
                        reason_code="NON_OVERLAPPING_WINDOW",
                        explanation=(
                            f"{o.student_name}'s window ({o.window_label}) does not overlap with earlier "
                            f"window bucket ({window_buckets[0][0].window_label}); scheduled separately."
                        ),
                    )
                )

    for bucket in window_buckets:
        clusters, cluster_splits = cluster_compatible_orders(bucket, gate, config)
        all_splits.extend(cluster_splits)

        # Put larger coordinated clusters first so BATCH 1 is the primary coordinated batch
        clusters.sort(key=lambda c: (-len(c), c[0].order_id))

        for cluster in clusters:
            solved_batches, cap_splits = _split_by_capacity_and_feasibility(
                cluster, gate, available_riders, config
            )
            all_splits.extend(cap_splits)

            for ordered_orders, rider, solver_used, obj_score in solved_batches:
                used_solvers.add(solver_used)

                stops, total_dist, total_travel, total_wait, gate_arrival = _simulate_route(
                    ordered_orders, gate, rider, config
                )
                # Update rider availability after completing this batch so multi-trip never overlaps
                for r_state in available_riders:
                    if r_state.rider_id == rider.rider_id:
                        r_state.available_from_minute = gate_arrival + gate.dropoff_dwell_minutes
                        r_state.start_lat = gate.latitude
                        r_state.start_lng = gate.longitude
                        break
                dispatch_min = stops[0].departure_minute if stops else 0
                bag_dwell = (gate_arrival - stops[1].departure_minute) if len(stops) >= 3 else 0
                win_start, win_end = common_window(ordered_orders)
                lateness = max(0, gate_arrival - win_end)
                feasible = gate_arrival <= win_end

                baseline_solo_dist = round(
                    sum(solo_distance_to_gate_km(o, gate, config) for o in ordered_orders),
                    3,
                )
                dist_saved = round(max(0.0, baseline_solo_dist - total_dist), 3)

                n = len(ordered_orders)
                baseline_cost = round(n * config.baseline_fulfilment_cost_inr, 2)
                if n > 1:
                    per_order_saving = round(
                        config.baseline_fulfilment_cost_inr * config.coordinated_cost_reduction_pct,
                        2,
                    )
                    total_saving = round(n * per_order_saving, 2)
                    optimized_cost = round(baseline_cost - total_saving, 2)
                    student_discounts = round(n * config.student_discount_inr, 2)
                    rider_incentive = round(n * config.rider_incentive_inr, 2)
                    swiggy_retained = round(total_saving - student_discounts - rider_incentive, 2)
                    rationale = (
                        f"{n} independent orders share {gate.name} and overlapping window "
                        f"({minute_to_time_str(win_start)}–{minute_to_time_str(win_end)}). "
                        f"Restaurants lie along a compact {total_dist:.2f} km route "
                        f"(vs {baseline_solo_dist:.2f} km solo), prep times align with {total_wait} min rider wait, "
                        f"and arrival at {minute_to_time_str(gate_arrival)} meets the window."
                    )
                else:
                    total_saving = 0.0
                    optimized_cost = baseline_cost
                    student_discounts = 0.0
                    rider_incentive = 0.0
                    swiggy_retained = 0.0
                    rationale = (
                        f"Independent solo dispatch for {ordered_orders[0].student_name} from "
                        f"{ordered_orders[0].restaurant_name} ({total_dist:.2f} km direct to {gate.name}); "
                        f"kept separate to avoid excessive detour or infeasible window."
                    )

                pickup_seq = [o.restaurant_name for o in ordered_orders] + [gate.name]
                batch_code = f"BATCH-{batch_counter}"
                batch_counter += 1

                all_batches.append(
                    BatchOutput(
                        batch_code=batch_code,
                        gate_id=gate.id,
                        gate_name=gate.name,
                        window_id=ordered_orders[0].window_id,
                        window_label=f"{minute_to_time_str(win_start)}–{minute_to_time_str(win_end)}",
                        rider_id=rider.rider_id,
                        rider_name=rider.name,
                        rider_capacity=rider.capacity,
                        order_ids=[o.order_id for o in ordered_orders],
                        student_names=[o.student_name for o in ordered_orders],
                        restaurant_names=[o.restaurant_name for o in ordered_orders],
                        pickup_sequence=pickup_seq,
                        route_stops=stops,
                        total_distance_km=total_dist,
                        baseline_solo_distance_km=baseline_solo_dist,
                        distance_saved_km=dist_saved,
                        total_travel_minutes=total_travel,
                        total_wait_minutes=total_wait,
                        bag_dwell_minutes=bag_dwell,
                        dispatch_minute=dispatch_min,
                        expected_gate_arrival_minute=gate_arrival,
                        expected_gate_arrival_str=minute_to_time_str(gate_arrival),
                        window_feasible=feasible,
                        lateness_minutes=lateness,
                        baseline_fulfilment_cost_inr=baseline_cost,
                        optimized_fulfilment_cost_inr=optimized_cost,
                        estimated_savings_inr=total_saving,
                        student_discounts_inr=student_discounts,
                        rider_incentive_inr=rider_incentive,
                        swiggy_retained_savings_inr=swiggy_retained,
                        solver_used=solver_used,
                        objective_score=obj_score,
                        grouping_rationale=rationale,
                    )
                )

    coordinated_orders = sum(len(b.order_ids) for b in all_batches if len(b.order_ids) > 1)
    solo_orders = sum(len(b.order_ids) for b in all_batches if len(b.order_ids) == 1)
    multi_batches = sum(1 for b in all_batches if len(b.order_ids) > 1)
    total_routed = coordinated_orders + solo_orders

    total_opt_dist = round(sum(b.total_distance_km for b in all_batches), 3)
    total_base_dist = round(sum(b.baseline_solo_distance_km for b in all_batches), 3)
    total_base_cost = round(sum(b.baseline_fulfilment_cost_inr for b in all_batches), 2)
    total_opt_cost = round(sum(b.optimized_fulfilment_cost_inr for b in all_batches), 2)
    total_sav = round(sum(b.estimated_savings_inr for b in all_batches), 2)

    if used_solvers == {"OR_TOOLS_VRPTW"}:
        engine_label = "OR_TOOLS_VRPTW"
    elif used_solvers == {"FALLBACK_HEURISTIC"}:
        engine_label = "FALLBACK_HEURISTIC"
    elif used_solvers:
        engine_label = "HYBRID_ORTOOLS_FALLBACK"
    else:
        engine_label = "OR_TOOLS_VRPTW"

    return OptimizationResponse(
        solver_engine=engine_label,
        batches=all_batches,
        split_explanations=all_splits,
        unfeasible_orders=unfeasible_orders,
        metrics=OptimizationMetrics(
            total_orders=len(request.orders),
            coordinated_orders=coordinated_orders,
            solo_orders=solo_orders,
            unfeasible_orders=len(unfeasible_orders),
            total_batches=len(all_batches),
            multi_order_batches=multi_batches,
            average_batch_size=round(total_routed / len(all_batches), 2) if all_batches else 0.0,
            total_optimized_distance_km=total_opt_dist,
            total_baseline_distance_km=total_base_dist,
            distance_saved_km=round(max(0.0, total_base_dist - total_opt_dist), 3),
            total_baseline_cost_inr=total_base_cost,
            total_optimized_cost_inr=total_opt_cost,
            total_savings_inr=total_sav,
        ),
    )
