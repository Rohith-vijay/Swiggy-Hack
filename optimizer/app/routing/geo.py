from __future__ import annotations

import math
from typing import Dict, List, Tuple
import networkx as nx


EARTH_RADIUS_KM = 6371.0088


def haversine_km(lat1: float, lng1: float, lat2: float, lng2: float) -> float:
    """Compute great-circle distance in kilometres between two lat/lng coordinates."""
    phi1 = math.radians(lat1)
    phi2 = math.radians(lat2)
    d_phi = math.radians(lat2 - lat1)
    d_lam = math.radians(lng2 - lng1)
    a = math.sin(d_phi / 2.0) ** 2 + math.cos(phi1) * math.cos(phi2) * math.sin(d_lam / 2.0) ** 2
    c = 2.0 * math.atan2(math.sqrt(a), math.sqrt(1.0 - a))
    return EARTH_RADIUS_KM * c


def road_distance_km(lat1: float, lng1: float, lat2: float, lng2: float, circuity_factor: float = 1.28) -> float:
    """Estimate road distance from Haversine distance using an urban/semi-urban circuity multiplier."""
    return round(haversine_km(lat1, lng1, lat2, lng2) * circuity_factor, 3)


def travel_minutes(distance_km: float, speed_kmph: float = 24.0) -> int:
    """Convert road distance to integer travel minutes (minimum 1 min for non-zero trips)."""
    if distance_km <= 0.02:
        return 0
    mins = (distance_km / max(speed_kmph, 5.0)) * 60.0
    return max(1, int(round(mins)))


def build_distance_time_matrices(
    points: List[Tuple[str, float, float]],
    circuity_factor: float = 1.28,
    speed_kmph: float = 24.0,
) -> Tuple[List[List[int]], List[List[int]]]:
    """
    Build integer distance matrix (in meters) and time matrix (in minutes) for OR-Tools.
    """
    n = len(points)
    dist_m: List[List[int]] = [[0] * n for _ in range(n)]
    time_min: List[List[int]] = [[0] * n for _ in range(n)]
    for i in range(n):
        for j in range(n):
            if i == j:
                continue
            d_km = road_distance_km(points[i][1], points[i][2], points[j][1], points[j][2], circuity_factor)
            dist_m[i][j] = int(round(d_km * 1000))
            time_min[i][j] = travel_minutes(d_km, speed_kmph)
    return dist_m, time_min


def build_network_graph(
    points: List[Dict[str, object]],
    circuity_factor: float = 1.28,
    speed_kmph: float = 24.0,
) -> Dict[str, object]:
    """Build a NetworkX weighted graph of restaurants and campus gate for inspection/visualization."""
    g = nx.Graph()
    for p in points:
        g.add_node(
            str(p["id"]),
            name=p["name"],
            kind=p["kind"],
            lat=p["lat"],
            lng=p["lng"],
        )
    for i in range(len(points)):
        for j in range(i + 1, len(points)):
            a, b = points[i], points[j]
            d_km = road_distance_km(float(a["lat"]), float(a["lng"]), float(b["lat"]), float(b["lng"]), circuity_factor)
            t_min = travel_minutes(d_km, speed_kmph)
            g.add_edge(str(a["id"]), str(b["id"]), distance_km=d_km, travel_minutes=t_min)
    return {
        "node_count": g.number_of_nodes(),
        "edge_count": g.number_of_edges(),
        "edges": [
            {"source": u, "target": v, **data}
            for u, v, data in g.edges(data=True)
        ],
    }
