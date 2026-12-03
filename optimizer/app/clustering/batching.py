from __future__ import annotations

from typing import List, Tuple

from app.models import GateInput, OptimizationConfig, OrderInput, SplitExplanation
from app.routing.geo import road_distance_km, travel_minutes
from app.scheduling.windows import minute_to_time_str, order_ready_minute


def solo_distance_to_gate_km(order: OrderInput, gate: GateInput, config: OptimizationConfig) -> float:
    return road_distance_km(
        order.restaurant_lat,
        order.restaurant_lng,
        gate.latitude,
        gate.longitude,
        config.road_circuity_factor,
    )


def _chain_distance_km(chain: List[OrderInput], gate: GateInput, config: OptimizationConfig) -> float:
    if not chain:
        return 0.0
    total = 0.0
    for i in range(len(chain) - 1):
        total += road_distance_km(
            chain[i].restaurant_lat,
            chain[i].restaurant_lng,
            chain[i + 1].restaurant_lat,
            chain[i + 1].restaurant_lng,
            config.road_circuity_factor,
        )
    total += solo_distance_to_gate_km(chain[-1], gate, config)
    return round(total, 3)


def _corridor_insertion_detour_km(
    cluster: List[OrderInput],
    candidate: OrderInput,
    gate: GateInput,
    config: OptimizationConfig,
) -> float:
    """
    Compute minimum extra route distance (km) over max(cluster_route, candidate_solo)
    when inserting `candidate` into the gate-bound corridor chain of `cluster`.
    """
    ordered = sorted(cluster, key=lambda o: -solo_distance_to_gate_km(o, gate, config))
    base_dist = _chain_distance_km(ordered, gate, config)
    cand_solo = solo_distance_to_gate_km(candidate, gate, config)

    best_new_dist = float("inf")
    for pos in range(len(ordered) + 1):
        trial = ordered[:pos] + [candidate] + ordered[pos:]
        d = _chain_distance_km(trial, gate, config)
        if d < best_new_dist:
            best_new_dist = d

    return round(best_new_dist - max(base_dist, cand_solo), 3)


def evaluate_solo_feasibility(
    orders: List[OrderInput],
    gate: GateInput,
    config: OptimizationConfig,
) -> Tuple[List[OrderInput], List[SplitExplanation]]:
    """
    Separate orders that are individually feasible for their requested gate & window
    from orders whose prep time + travel time makes the requested window impossible.
    """
    feasible: List[OrderInput] = []
    unfeasible: List[SplitExplanation] = []

    for order in orders:
        dist_km = solo_distance_to_gate_km(order, gate, config)
        t_min = travel_minutes(dist_km, config.average_speed_kmph)
        ready = order_ready_minute(order)
        earliest_arrival = ready + config.pickup_service_minutes + t_min
        if earliest_arrival > order.window_end_minute:
            unfeasible.append(
                SplitExplanation(
                    order_id=order.order_id,
                    student_name=order.student_name,
                    restaurant_name=order.restaurant_name,
                    reason_code="IMPOSSIBLE_WINDOW",
                    explanation=(
                        f"Earliest possible gate arrival is {minute_to_time_str(earliest_arrival)} "
                        f"(prep {order.prep_time_minutes}m + {config.pickup_service_minutes}m pickup + {t_min}m travel), "
                        f"which misses window {order.window_label}."
                    ),
                )
            )
        else:
            feasible.append(order)

    return feasible, unfeasible


def group_by_compatible_windows(orders: List[OrderInput]) -> List[List[OrderInput]]:
    """
    Partition orders sharing the same gate into compatible overlapping time-window buckets.
    Orders with non-overlapping windows are never merged.
    """
    if not orders:
        return []

    sorted_orders = sorted(orders, key=lambda o: (o.window_start_minute, o.window_end_minute, o.order_id))
    buckets: List[List[OrderInput]] = []

    for order in sorted_orders:
        placed = False
        for bucket in buckets:
            inter_start = max([o.window_start_minute for o in bucket] + [order.window_start_minute])
            inter_end = min([o.window_end_minute for o in bucket] + [order.window_end_minute])
            if inter_start < inter_end:
                bucket.append(order)
                placed = True
                break
        if not placed:
            buckets.append([order])

    return buckets


def cluster_compatible_orders(
    orders: List[OrderInput],
    gate: GateInput,
    config: OptimizationConfig,
) -> Tuple[List[List[OrderInput]], List[SplitExplanation]]:
    """
    Partition a compatible-window bucket into spatially & temporally compatible sub-clusters.
    Ensures incompatible restaurants (excessive detour or incompatible prep spread)
    are cleanly separated rather than forced into one batch.
    """
    if len(orders) <= 1:
        return ([orders] if orders else []), []

    remaining = sorted(
        orders,
        key=lambda o: (-solo_distance_to_gate_km(o, gate, config), order_ready_minute(o), o.order_id),
    )

    clusters: List[List[OrderInput]] = []
    split_notes: List[SplitExplanation] = []

    for order in remaining:
        best_cluster = None
        best_extra_detour = float("inf")
        o_ready = order_ready_minute(order)

        for cluster in clusters:
            cluster_readies = [order_ready_minute(c) for c in cluster] + [o_ready]
            if max(cluster_readies) - min(cluster_readies) > config.max_prep_spread_minutes:
                continue

            detour_km = _corridor_insertion_detour_km(cluster, order, gate, config)
            base_max_solo = max([solo_distance_to_gate_km(c, gate, config) for c in cluster] + [solo_distance_to_gate_km(order, gate, config)])

            if detour_km <= config.max_detour_km and (base_max_solo + detour_km) <= base_max_solo * config.max_detour_ratio + 0.25:
                if detour_km < best_extra_detour:
                    best_extra_detour = detour_km
                    best_cluster = cluster

        if best_cluster is not None:
            best_cluster.append(order)
        else:
            clusters.append([order])

    if len(clusters) > 1:
        primary = max(clusters, key=len)
        primary_names = ", ".join(o.restaurant_name for o in primary)
        for cluster in clusters:
            if cluster is primary:
                continue
            for o in cluster:
                o_ready = order_ready_minute(o)
                detour_km = _corridor_insertion_detour_km(primary, o, gate, config)
                max_prep_diff = max(abs(o_ready - order_ready_minute(a)) for a in primary)

                if detour_km > config.max_detour_km:
                    reason_code = "EXCESSIVE_DETOUR"
                    explanation = (
                        f"{o.restaurant_name} ({o.student_name}'s order) adds +{detour_km:.2f} km corridor detour "
                        f"to the [{primary_names}] route, exceeding the {config.max_detour_km:.1f} km max detour limit. "
                        f"Routed independently to protect window feasibility."
                    )
                elif max_prep_diff > config.max_prep_spread_minutes:
                    reason_code = "PREP_TIME_INCOMPATIBLE"
                    explanation = (
                        f"{o.restaurant_name} ready time differs by {max_prep_diff} min from [{primary_names}], "
                        f"exceeding the {config.max_prep_spread_minutes} min max prep spread."
                    )
                else:
                    reason_code = "CORRIDOR_SPLIT"
                    explanation = (
                        f"{o.restaurant_name} exceeds detour ratio limit relative to [{primary_names}]; "
                        f"routed in a separate batch to guarantee on-time gate arrival."
                    )
                split_notes.append(
                    SplitExplanation(
                        order_id=o.order_id,
                        student_name=o.student_name,
                        restaurant_name=o.restaurant_name,
                        reason_code=reason_code,
                        explanation=explanation,
                    )
                )

    return clusters, split_notes
