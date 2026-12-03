-- Gate Windows MySQL 8.0 Schema
-- Distinguishes clearly between real Swiggy MCP sourced fields and simulated prototype coordination tables.

CREATE DATABASE IF NOT EXISTS gate_windows;
USE gate_windows;

CREATE TABLE IF NOT EXISTS campuses (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    city VARCHAR(100) NOT NULL,
    state VARCHAR(100) NOT NULL,
    latitude DOUBLE NOT NULL,
    longitude DOUBLE NOT NULL,
    hostel_student_count INT NOT NULL,
    data_source VARCHAR(32) NOT NULL DEFAULT 'SIMULATED_DEMO'
);

CREATE TABLE IF NOT EXISTS campus_gates (
    id VARCHAR(64) PRIMARY KEY,
    campus_id VARCHAR(64) NOT NULL,
    name VARCHAR(150) NOT NULL,
    code VARCHAR(32) NOT NULL,
    latitude DOUBLE NOT NULL,
    longitude DOUBLE NOT NULL,
    pickup_instructions VARCHAR(500),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    FOREIGN KEY (campus_id) REFERENCES campuses(id)
);

CREATE TABLE IF NOT EXISTS campus_delivery_restrictions (
    id VARCHAR(64) PRIMARY KEY,
    campus_id VARCHAR(64) NOT NULL,
    gate_id VARCHAR(64),
    restriction_type VARCHAR(64) NOT NULL,
    curfew_start_time VARCHAR(16),
    curfew_end_time VARCHAR(16),
    description VARCHAR(500) NOT NULL,
    FOREIGN KEY (campus_id) REFERENCES campuses(id)
);

CREATE TABLE IF NOT EXISTS students (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    hostel_block VARCHAR(100),
    phone_masked VARCHAR(32),
    default_gate_id VARCHAR(64),
    campus_id VARCHAR(64) NOT NULL,
    data_source VARCHAR(32) NOT NULL DEFAULT 'SIMULATED_DEMO',
    FOREIGN KEY (campus_id) REFERENCES campuses(id)
);

CREATE TABLE IF NOT EXISTS restaurants (
    id VARCHAR(64) PRIMARY KEY,
    swiggy_restaurant_id VARCHAR(64),
    name VARCHAR(180) NOT NULL,
    cuisine_summary VARCHAR(255) NOT NULL,
    area_name VARCHAR(150),
    latitude DOUBLE NOT NULL,
    longitude DOUBLE NOT NULL,
    avg_prep_minutes INT NOT NULL,
    rating DOUBLE NOT NULL,
    cost_for_two_inr INT NOT NULL,
    is_veg_only BOOLEAN NOT NULL DEFAULT FALSE,
    availability_status VARCHAR(32) NOT NULL DEFAULT 'OPEN',
    corridor_tag VARCHAR(64),
    data_source VARCHAR(32) NOT NULL DEFAULT 'SIMULATED_DEMO'
);

CREATE TABLE IF NOT EXISTS menu_items (
    id VARCHAR(64) PRIMARY KEY,
    restaurant_id VARCHAR(64) NOT NULL,
    swiggy_menu_item_id VARCHAR(64),
    name VARCHAR(180) NOT NULL,
    category VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    price_inr DOUBLE NOT NULL,
    is_veg BOOLEAN NOT NULL DEFAULT TRUE,
    is_bestseller BOOLEAN NOT NULL DEFAULT FALSE,
    in_stock BOOLEAN NOT NULL DEFAULT TRUE,
    data_source VARCHAR(32) NOT NULL DEFAULT 'SIMULATED_DEMO',
    FOREIGN KEY (restaurant_id) REFERENCES restaurants(id)
);

CREATE TABLE IF NOT EXISTS delivery_windows (
    id VARCHAR(64) PRIMARY KEY,
    campus_id VARCHAR(64) NOT NULL,
    label VARCHAR(64) NOT NULL,
    start_minute_offset INT NOT NULL,
    end_minute_offset INT NOT NULL,
    cutoff_minute_offset INT NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    FOREIGN KEY (campus_id) REFERENCES campuses(id)
);

CREATE TABLE IF NOT EXISTS window_capacity (
    id VARCHAR(64) PRIMARY KEY,
    gate_id VARCHAR(64) NOT NULL,
    window_id VARCHAR(64) NOT NULL,
    max_orders INT NOT NULL,
    max_riders INT NOT NULL,
    booked_orders INT NOT NULL DEFAULT 0,
    FOREIGN KEY (gate_id) REFERENCES campus_gates(id),
    FOREIGN KEY (window_id) REFERENCES delivery_windows(id)
);

CREATE TABLE IF NOT EXISTS simulated_delivery_partners (
    id VARCHAR(64) PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    vehicle_type VARCHAR(32) NOT NULL DEFAULT 'TWO_WHEELER',
    carrying_capacity INT NOT NULL DEFAULT 3,
    current_lat DOUBLE NOT NULL,
    current_lng DOUBLE NOT NULL,
    available_from_minute INT NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'AVAILABLE',
    is_simulated BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS batches (
    id VARCHAR(64) PRIMARY KEY,
    batch_code VARCHAR(32) NOT NULL,
    gate_id VARCHAR(64) NOT NULL,
    window_id VARCHAR(64) NOT NULL,
    window_label VARCHAR(64) NOT NULL,
    rider_id VARCHAR(64),
    rider_name VARCHAR(120),
    status VARCHAR(32) NOT NULL DEFAULT 'PLANNED',
    total_distance_km DOUBLE NOT NULL,
    baseline_solo_distance_km DOUBLE NOT NULL,
    distance_saved_km DOUBLE NOT NULL,
    total_travel_minutes INT NOT NULL,
    total_wait_minutes INT NOT NULL,
    expected_gate_arrival_str VARCHAR(32) NOT NULL,
    window_feasible BOOLEAN NOT NULL DEFAULT TRUE,
    solver_used VARCHAR(64) NOT NULL,
    grouping_rationale VARCHAR(1000) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS orders (
    id VARCHAR(64) PRIMARY KEY,
    client_request_id VARCHAR(100) UNIQUE,
    student_id VARCHAR(64) NOT NULL,
    student_name VARCHAR(120) NOT NULL,
    restaurant_id VARCHAR(64) NOT NULL,
    restaurant_name VARCHAR(180) NOT NULL,
    delivery_mode VARCHAR(32) NOT NULL,
    gate_id VARCHAR(64),
    gate_name VARCHAR(150),
    window_id VARCHAR(64),
    window_label VARCHAR(64),
    window_start_minute INT,
    window_end_minute INT,
    prep_time_minutes INT NOT NULL,
    item_total_inr DOUBLE NOT NULL,
    delivery_fee_inr DOUBLE NOT NULL,
    student_discount_inr DOUBLE NOT NULL DEFAULT 0.0,
    taxes_inr DOUBLE NOT NULL DEFAULT 0.0,
    total_payable_inr DOUBLE NOT NULL,
    payment_method VARCHAR(32) NOT NULL DEFAULT 'Cash',
    status VARCHAR(32) NOT NULL,
    batch_id VARCHAR(64),
    split_reason VARCHAR(500),
    data_source VARCHAR(32) NOT NULL DEFAULT 'SIMULATED_DEMO',
    swiggy_mcp_order_id VARCHAR(64),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS order_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id VARCHAR(64) NOT NULL,
    menu_item_id VARCHAR(64) NOT NULL,
    item_name VARCHAR(180) NOT NULL,
    quantity INT NOT NULL,
    unit_price_inr DOUBLE NOT NULL,
    line_total_inr DOUBLE NOT NULL,
    FOREIGN KEY (order_id) REFERENCES orders(id)
);

CREATE TABLE IF NOT EXISTS batch_orders (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    batch_id VARCHAR(64) NOT NULL,
    order_id VARCHAR(64) NOT NULL,
    pickup_sequence_index INT NOT NULL,
    FOREIGN KEY (batch_id) REFERENCES batches(id),
    FOREIGN KEY (order_id) REFERENCES orders(id)
);

CREATE TABLE IF NOT EXISTS batch_restaurants (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    batch_id VARCHAR(64) NOT NULL,
    restaurant_id VARCHAR(64) NOT NULL,
    restaurant_name VARCHAR(180) NOT NULL,
    stop_sequence INT NOT NULL,
    FOREIGN KEY (batch_id) REFERENCES batches(id)
);

CREATE TABLE IF NOT EXISTS rider_assignments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    batch_id VARCHAR(64) NOT NULL,
    rider_id VARCHAR(64) NOT NULL,
    assigned_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    status VARCHAR(32) NOT NULL DEFAULT 'PROPOSED',
    incentive_inr DOUBLE NOT NULL DEFAULT 0.0,
    is_simulated BOOLEAN NOT NULL DEFAULT TRUE,
    FOREIGN KEY (batch_id) REFERENCES batches(id)
);

CREATE TABLE IF NOT EXISTS route_stops (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    batch_id VARCHAR(64) NOT NULL,
    sequence_num INT NOT NULL,
    stop_type VARCHAR(32) NOT NULL,
    location_id VARCHAR(64) NOT NULL,
    location_name VARCHAR(180) NOT NULL,
    latitude DOUBLE NOT NULL,
    longitude DOUBLE NOT NULL,
    arrival_time_str VARCHAR(32) NOT NULL,
    departure_time_str VARCHAR(32) NOT NULL,
    wait_minutes INT NOT NULL,
    leg_distance_km DOUBLE NOT NULL,
    cumulative_distance_km DOUBLE NOT NULL,
    order_ids_csv VARCHAR(500),
    FOREIGN KEY (batch_id) REFERENCES batches(id)
);

CREATE TABLE IF NOT EXISTS delivery_status_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    message VARCHAR(500) NOT NULL,
    source VARCHAR(32) NOT NULL DEFAULT 'SIMULATED_DISPATCH',
    logged_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS fee_calculations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id VARCHAR(64) NOT NULL,
    baseline_fulfilment_cost_inr DOUBLE NOT NULL,
    coordinated_fulfilment_cost_inr DOUBLE NOT NULL,
    estimated_saving_inr DOUBLE NOT NULL,
    student_discount_inr DOUBLE NOT NULL,
    rider_incentive_inr DOUBLE NOT NULL,
    swiggy_retained_inr DOUBLE NOT NULL,
    is_illustrative_assumption BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE IF NOT EXISTS business_metrics (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    scenario_name VARCHAR(64) NOT NULL,
    hostel_students INT NOT NULL,
    monthly_orders INT NOT NULL,
    avg_order_value_inr DOUBLE NOT NULL,
    adoption_rate_pct DOUBLE NOT NULL,
    incremental_order_growth_pct DOUBLE NOT NULL,
    baseline_fulfilment_cost_inr DOUBLE NOT NULL,
    cost_reduction_pct DOUBLE NOT NULL,
    student_discount_inr DOUBLE NOT NULL,
    rider_incentive_inr DOUBLE NOT NULL,
    swiggy_retained_inr DOUBLE NOT NULL,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
