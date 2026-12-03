from __future__ import annotations

from typing import List, Literal, Optional
from pydantic import BaseModel, Field


class GateInput(BaseModel):
    id: str
    name: str
    campus_name: str = "KL University"
    latitude: float
    longitude: float
    dropoff_dwell_minutes: int = 2


class OrderInput(BaseModel):
    order_id: str
    student_id: str
    student_name: str
    restaurant_id: str
    restaurant_name: str
    dish_summary: str
    restaurant_lat: float
    restaurant_lng: float
    prep_time_minutes: int = Field(ge=1, le=120)
    placed_at_minute: int = Field(
        default=0,
        description="Minutes since reference epoch (e.g. 20:00 = 0, so 20:30 = 30)",
    )
    gate_id: str
    window_id: str
    window_label: str
    window_start_minute: int
    window_end_minute: int
    unit_load: int = Field(default=1, ge=1)
    order_value_inr: float = 250.0


class RiderInput(BaseModel):
    rider_id: str
    name: str
    start_lat: float
    start_lng: float
    capacity: int = Field(default=3, ge=1, le=10)
    available_from_minute: int = 0


class OptimizationConfig(BaseModel):
    average_speed_kmph: float = 24.0
    road_circuity_factor: float = 1.28
    pickup_service_minutes: int = 3
    max_detour_km: float = 2.5
    max_detour_ratio: float = 1.45
    max_rider_wait_minutes: int = 12
    max_prep_spread_minutes: int = 15
    max_bag_dwell_minutes: int = 20
    baseline_fulfilment_cost_inr: float = 45.0
    coordinated_cost_reduction_pct: float = 0.20
    student_discount_inr: float = 4.0
    rider_incentive_inr: float = 2.0
    solver_mode: Literal["auto", "ortools", "fallback"] = "auto"


class OptimizationRequest(BaseModel):
    gate: GateInput
    orders: List[OrderInput]
    riders: List[RiderInput]
    config: OptimizationConfig = Field(default_factory=OptimizationConfig)


class RouteStopOutput(BaseModel):
    sequence: int
    stop_type: Literal["RIDER_START", "RESTAURANT_PICKUP", "CAMPUS_GATE"]
    location_id: str
    location_name: str
    latitude: float
    longitude: float
    order_ids: List[str] = Field(default_factory=list)
    student_names: List[str] = Field(default_factory=list)
    arrival_minute: int
    ready_minute: int
    wait_minutes: int
    departure_minute: int
    leg_distance_km: float
    cumulative_distance_km: float
    arrival_time_str: str
    departure_time_str: str


class BatchOutput(BaseModel):
    batch_code: str
    gate_id: str
    gate_name: str
    window_id: str
    window_label: str
    rider_id: str
    rider_name: str
    rider_capacity: int
    order_ids: List[str]
    student_names: List[str]
    restaurant_names: List[str]
    pickup_sequence: List[str]
    route_stops: List[RouteStopOutput]
    total_distance_km: float
    baseline_solo_distance_km: float
    distance_saved_km: float
    total_travel_minutes: int
    total_wait_minutes: int
    bag_dwell_minutes: int = 0
    dispatch_minute: int = 0
    expected_gate_arrival_minute: int
    expected_gate_arrival_str: str
    window_feasible: bool
    lateness_minutes: int
    baseline_fulfilment_cost_inr: float
    optimized_fulfilment_cost_inr: float
    estimated_savings_inr: float
    student_discounts_inr: float
    rider_incentive_inr: float
    swiggy_retained_savings_inr: float
    solver_used: str
    objective_score: float
    grouping_rationale: str


class SplitExplanation(BaseModel):
    order_id: str
    student_name: str
    restaurant_name: str
    reason_code: str
    explanation: str


class OptimizationMetrics(BaseModel):
    total_orders: int
    coordinated_orders: int
    solo_orders: int
    unfeasible_orders: int
    total_batches: int
    multi_order_batches: int
    average_batch_size: float
    total_optimized_distance_km: float
    total_baseline_distance_km: float
    distance_saved_km: float
    total_baseline_cost_inr: float
    total_optimized_cost_inr: float
    total_savings_inr: float


class OptimizationResponse(BaseModel):
    solver_engine: str
    batches: List[BatchOutput]
    split_explanations: List[SplitExplanation]
    unfeasible_orders: List[SplitExplanation]
    metrics: OptimizationMetrics
