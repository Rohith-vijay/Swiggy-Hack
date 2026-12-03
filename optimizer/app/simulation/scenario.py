from __future__ import annotations

from app.models import GateInput, OptimizationConfig, OptimizationRequest, OrderInput, RiderInput


def kl_university_demo_request() -> OptimizationRequest:
    """
    Canonical KL University 4-student hackathon demonstration scenario:
    - Rohith -> Restaurant A (Biryani)
    - Mobina -> Restaurant B (Pizza)
    - Sneha  -> Restaurant C (Noodles)
    - Meghana -> Restaurant D (Burger) - farther away, triggers clean batch split!
    All select KL University Main Gate & 8:30 PM - 8:45 PM window.
    """
    gate = GateInput(
        id="GATE-KL-MAIN",
        name="KL University Main Gate",
        campus_name="KL University (Vaddeswaram)",
        latitude=16.4419,
        longitude=80.6226,
        dropoff_dwell_minutes=2,
    )

    orders = [
        OrderInput(
            order_id="ORD-KL-101",
            student_id="STU-ROHITH",
            student_name="Rohith",
            restaurant_id="REST-A",
            restaurant_name="Restaurant A — Royal Spice Biryani",
            dish_summary="Hyderabadi Chicken Dum Biryani",
            restaurant_lat=16.4565,
            restaurant_lng=80.6140,
            prep_time_minutes=14,
            placed_at_minute=0,  # 8:00 PM
            gate_id=gate.id,
            window_id="WIN-2030-2045",
            window_label="8:30 PM–8:45 PM",
            window_start_minute=30,
            window_end_minute=45,
            unit_load=1,
            order_value_inr=260.0,
        ),
        OrderInput(
            order_id="ORD-KL-102",
            student_id="STU-MOBINA",
            student_name="Mobina",
            restaurant_id="REST-B",
            restaurant_name="Restaurant B — Crust & Fire Pizza",
            dish_summary="Farmhouse Wood-Fired Pizza",
            restaurant_lat=16.4518,
            restaurant_lng=80.6175,
            prep_time_minutes=16,
            placed_at_minute=0,
            gate_id=gate.id,
            window_id="WIN-2030-2045",
            window_label="8:30 PM–8:45 PM",
            window_start_minute=30,
            window_end_minute=45,
            unit_load=1,
            order_value_inr=290.0,
        ),
        OrderInput(
            order_id="ORD-KL-103",
            student_id="STU-SNEHA",
            student_name="Sneha",
            restaurant_id="REST-C",
            restaurant_name="Restaurant C — Wok Express Noodles",
            dish_summary="Schezwan Hakka Noodles",
            restaurant_lat=16.4475,
            restaurant_lng=80.6202,
            prep_time_minutes=18,
            placed_at_minute=0,
            gate_id=gate.id,
            window_id="WIN-2030-2045",
            window_label="8:30 PM–8:45 PM",
            window_start_minute=30,
            window_end_minute=45,
            unit_load=1,
            order_value_inr=210.0,
        ),
        OrderInput(
            order_id="ORD-KL-104",
            student_id="STU-MEGHANA",
            student_name="Meghana",
            restaurant_id="REST-D",
            restaurant_name="Restaurant D — Burger Barn",
            dish_summary="Crispy Smash Burger Combo",
            restaurant_lat=16.4220,
            restaurant_lng=80.6590,
            prep_time_minutes=15,
            placed_at_minute=0,
            gate_id=gate.id,
            window_id="WIN-2030-2045",
            window_label="8:30 PM–8:45 PM",
            window_start_minute=30,
            window_end_minute=45,
            unit_load=1,
            order_value_inr=230.0,
        ),
    ]

    riders = [
        RiderInput(
            rider_id="RDR-101",
            name="Arjun K. (Simulated)",
            start_lat=16.4580,
            start_lng=80.6130,
            capacity=3,
            available_from_minute=0,
        ),
        RiderInput(
            rider_id="RDR-102",
            name="Karthik M. (Simulated)",
            start_lat=16.4260,
            start_lng=80.6520,
            capacity=3,
            available_from_minute=0,
        ),
        RiderInput(
            rider_id="RDR-103",
            name="Suresh P. (Simulated)",
            start_lat=16.4430,
            start_lng=80.6240,
            capacity=3,
            available_from_minute=0,
        ),
    ]

    return OptimizationRequest(
        gate=gate,
        orders=orders,
        riders=riders,
        config=OptimizationConfig(),
    )
