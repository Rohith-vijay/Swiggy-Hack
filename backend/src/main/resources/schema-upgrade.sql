-- Hibernate's "update" does not add these to a local H2 database created by an earlier build,
-- so add them here. Every statement is a no-op on an up-to-date database.
ALTER TABLE IF EXISTS huddle_pools ADD COLUMN IF NOT EXISTS planned_arrival_minute INTEGER;
ALTER TABLE IF EXISTS huddle_pools ADD COLUMN IF NOT EXISTS arrived_minute INTEGER;
ALTER TABLE IF EXISTS huddle_pools ADD COLUMN IF NOT EXISTS solver VARCHAR(255);
ALTER TABLE IF EXISTS huddle_pools ADD COLUMN IF NOT EXISTS route_approximate BOOLEAN;
ALTER TABLE IF EXISTS huddle_pools ADD COLUMN IF NOT EXISTS status_trail VARCHAR(300);
ALTER TABLE IF EXISTS huddle_pools ADD COLUMN IF NOT EXISTS quote_v2 VARCHAR(16000);
ALTER TABLE IF EXISTS huddle_payments ADD COLUMN IF NOT EXISTS platform_fee_inr DOUBLE PRECISION;
ALTER TABLE IF EXISTS huddle_pools ADD COLUMN IF NOT EXISTS cook_schedules_v2 VARCHAR(8000);
ALTER TABLE IF EXISTS huddle_pools ADD COLUMN IF NOT EXISTS route_stops_v2 VARCHAR(16000);
ALTER TABLE IF EXISTS huddle_order_lines ADD COLUMN IF NOT EXISTS simulated BOOLEAN;
ALTER TABLE IF EXISTS huddle_order_lines ADD COLUMN IF NOT EXISTS restaurant_lat DOUBLE PRECISION;
ALTER TABLE IF EXISTS huddle_order_lines ADD COLUMN IF NOT EXISTS restaurant_lng DOUBLE PRECISION;
ALTER TABLE IF EXISTS huddle_order_lines ADD COLUMN IF NOT EXISTS prep_minutes INTEGER;
ALTER TABLE IF EXISTS orders ADD COLUMN IF NOT EXISTS gate_window_id VARCHAR(255);
ALTER TABLE IF EXISTS huddle_pools ADD COLUMN IF NOT EXISTS clock_minute INTEGER;
ALTER TABLE IF EXISTS huddle_pools ADD COLUMN IF NOT EXISTS restaurant_state_v1 VARCHAR(8000);
ALTER TABLE IF EXISTS huddle_pools ADD COLUMN IF NOT EXISTS pickup_count INTEGER;
ALTER TABLE IF EXISTS huddle_order_lines ADD COLUMN IF NOT EXISTS unavailable BOOLEAN;
ALTER TABLE IF EXISTS huddle_gate_handovers ADD COLUMN IF NOT EXISTS bag_location VARCHAR(255);
ALTER TABLE IF EXISTS huddle_pools ADD COLUMN IF NOT EXISTS arrived_at TIMESTAMP(6);
ALTER TABLE IF EXISTS huddle_pools ADD COLUMN IF NOT EXISTS sim_clock_offset_minutes INTEGER;
