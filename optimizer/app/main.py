from __future__ import annotations

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from app.models import (
    BaselineComparisonRequest,
    BaselineComparisonResponse,
    OptimizationRequest,
    OptimizationResponse,
    PoolAssignmentRequest,
    PoolAssignmentResponse,
)
from app.routing.geo import build_network_graph
from app.routing.pool_assigner import assign_cutoff_pools
from app.routing.vrptw_solver import optimize_gate_windows
from app.simulation.baseline_comparator import run_baseline_comparison
from app.simulation.scenario import kl_university_demo_request

app = FastAPI(
    title="Gate Windows VRPTW Optimization Service",
    description="OR-Tools VRPTW + Deterministic Fallback coordination engine for campus gate delivery windows.",
    version="1.0.0",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.get("/health")
def health() -> dict:
    return {"status": "ok", "service": "gate-windows-optimizer", "engine": "OR_TOOLS_VRPTW"}


@app.post("/optimize", response_model=OptimizationResponse)
def optimize(request: OptimizationRequest) -> OptimizationResponse:
    return optimize_gate_windows(request)


@app.get("/simulate/kl-demo", response_model=OptimizationResponse)
def simulate_kl_demo() -> OptimizationResponse:
    return optimize_gate_windows(kl_university_demo_request())


@app.post("/compare-baseline", response_model=BaselineComparisonResponse)
def compare_baseline(request: BaselineComparisonRequest) -> BaselineComparisonResponse:
    return run_baseline_comparison(request)


@app.post("/assign-pools", response_model=PoolAssignmentResponse)
def assign_pools(request: PoolAssignmentRequest) -> PoolAssignmentResponse:
    return assign_cutoff_pools(request)


@app.post("/network-graph")
def network_graph(request: OptimizationRequest) -> dict:
    points = [
        {
            "id": request.gate.id,
            "name": request.gate.name,
            "kind": "CAMPUS_GATE",
            "lat": request.gate.latitude,
            "lng": request.gate.longitude,
        }
    ]
    seen = {request.gate.id}
    for o in request.orders:
        if o.restaurant_id not in seen:
            seen.add(o.restaurant_id)
            points.append(
                {
                    "id": o.restaurant_id,
                    "name": o.restaurant_name,
                    "kind": "RESTAURANT",
                    "lat": o.restaurant_lat,
                    "lng": o.restaurant_lng,
                }
            )
    return build_network_graph(
        points,
        circuity_factor=request.config.road_circuity_factor,
        speed_kmph=request.config.average_speed_kmph,
    )
