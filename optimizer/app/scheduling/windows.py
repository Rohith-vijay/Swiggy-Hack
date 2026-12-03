from __future__ import annotations

from typing import List, Tuple
from app.models import OrderInput


BASE_HOUR = 20  # Minute 0 = 20:00 (8:00 PM)


def minute_to_time_str(minute_offset: int, base_hour: int = BASE_HOUR) -> str:
    """Format an integer minute offset relative to 20:00 into 12-hour clock string (e.g. 30 -> '8:30 PM')."""
    total_minutes = (base_hour * 60 + minute_offset) % (24 * 60)
    hour24 = total_minutes // 60
    minute = total_minutes % 60
    period = "AM" if hour24 < 12 else "PM"
    hour12 = hour24 % 12
    if hour12 == 0:
        hour12 = 12
    return f"{hour12}:{minute:02d} {period}"


def windows_overlap(a_start: int, a_end: int, b_start: int, b_end: int) -> bool:
    """Return True if two delivery time windows overlap."""
    return max(a_start, b_start) < min(a_end, b_end)


def common_window(orders: List[OrderInput]) -> Tuple[int, int]:
    """Compute intersection [start, end] across a list of orders."""
    start = max(o.window_start_minute for o in orders)
    end = min(o.window_end_minute for o in orders)
    return start, end


def order_ready_minute(order: OrderInput) -> int:
    """Return the minute offset when food is ready for pickup at the restaurant."""
    return order.placed_at_minute + order.prep_time_minutes
