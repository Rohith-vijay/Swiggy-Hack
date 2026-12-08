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
    capacity: int = Field(default=3, ge=1, le=20)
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


class ModeBenchmarkMetrics(BaseModel):
    mode_name: str
    total_orders: int
    coordinated_orders: int
    solo_orders: int
    unfeasible_orders: int
    total_batches: int
    avg_batch_size: float
    total_distance_km: float
    avg_cost_per_order_inr: float
    on_time_fulfilment_pct: float
    window_fulfilment_pct: float
    rider_idle_and_gate_wait_minutes: int
    restaurant_wait_minutes: int
    avg_customer_wait_from_order_minutes: float
    avg_bag_dwell_minutes: float
    delivery_failures_or_splits: int


class BaselineComparisonRequest(BaseModel):
    scenario: Literal[
        "LOW_DEMAND",
        "NORMAL",
        "PEAK_SURGE",
        "SUDDEN_SPIKE",
        "RESTAURANT_DELAY",
        "RIDER_SHORTAGE",
        "TRAFFIC_DISRUPTION",
    ] = "NORMAL"
    rider_capacity: int = Field(default=3, ge=1, le=10)
    max_detour_km: float = Field(default=2.5, ge=0.5, le=10.0)
    max_bag_dwell_minutes: int = Field(default=20, ge=5, le=45)
    window_duration_minutes: int = Field(default=15, ge=10, le=30)


class BaselineComparisonResponse(BaseModel):
    scenario: str
    scenario_description: str
    baseline_methodology_note: str
    mode_a_existing_batching: ModeBenchmarkMetrics
    mode_b_gate_windows: ModeBenchmarkMetrics
    deltas: dict
    honest_tradeoffs: List[str]


class HuddleOrderInput(BaseModel):
    order_id: str
    member_id: str
    member_name: str
    restaurant_id: str
    restaurant_name: str
    restaurant_lat: float
    restaurant_lng: float
    prep_time_minutes: int = Field(default=15, ge=1, le=120)
    unit_load: int = Field(default=1, ge=1)
    item_count: int = Field(default=1, ge=1)


class PoolAssignmentRequest(BaseModel):
    window_id: str
    window_label: str
    window_start_minute: int
    window_end_minute: int
    cutoff_minute: int = 20
    gate: GateInput
    orders: List[HuddleOrderInput]
    riders: List[RiderInput]
    min_pool_size: int = Field(default=3, ge=1, le=20)
    max_orders_per_run: int = Field(default=6, ge=1, le=20)
    max_food_age_minutes: int = Field(default=20, ge=5, le=60)
    max_detour_km: float = Field(default=3.0, ge=0.5, le=15.0)
    average_speed_kmph: float = 24.0
    road_circuity_factor: float = 1.28
    pickup_service_minutes: int = 3
    rider_pickup_pay_inr: float = 20.0
    rider_drop_pay_inr: float = 15.0
    rider_item_bonus_inr: float = 4.0


class CookScheduleOutput(BaseModel):
    restaurant_id: str
    restaurant_name: str
    prep_time_minutes: int
    start_cooking_minute: int
    start_cooking_str: str
    pickup_arrival_minute: int
    pickup_arrival_str: str
    pickup_departure_minute: int
    pickup_departure_str: str
    order_count: int
    member_names: List[str]


class PickupRunOutput(BaseModel):
    run_code: str
    rider_id: str
    rider_name: str
    window_id: str
    window_label: str
    gate_id: str
    gate_name: str
    order_ids: List[str]
    member_names: List[str]
    restaurant_names: List[str]
    cook_schedules: List[CookScheduleOutput]
    route_stops: List[RouteStopOutput]
    total_distance_km: float
    baseline_solo_distance_km: float
    distance_saved_km: float
    max_food_age_minutes: int
    gate_arrival_minute: int
    gate_arrival_str: str
    rider_payout_inr: float
    payout_breakdown: str


class PoolAssignmentResponse(BaseModel):
    window_id: str
    status: Literal["OPTIMISED", "FALLBACK", "NO_RIDERS"]
    member_count: int
    min_pool_size: int
    trips_before: int
    trips_after: int
    trips_saved: int
    total_distance_km: float
    total_baseline_distance_km: float
    total_rider_payout_inr: float
    fallback_reason: Optional[str] = None
    solver: str = "NONE"
    pricing_note: str = (
        "Illustrative rider pay: per pickup + per drop + per item. A pooled run pays more than one "
        "solo trip, but total delivery payout across riders is lower."
    )
    runs: List[PickupRunOutput] = Field(default_factory=list)
