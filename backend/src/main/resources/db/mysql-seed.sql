-- Gate Windows MySQL 8.0 Seed Data (KL University Demonstration)
USE gate_windows;

INSERT IGNORE INTO campuses (id, name, city, state, latitude, longitude, hostel_student_count, data_source)
VALUES ('CAMPUS-KLU', 'KL University (Vaddeswaram)', 'Guntur / Vijayawada', 'Andhra Pradesh', 16.4419, 80.6226, 10000, 'SIMULATED_DEMO');

INSERT IGNORE INTO campus_gates (id, campus_id, name, code, latitude, longitude, pickup_instructions, active) VALUES
('GATE-KL-MAIN', 'CAMPUS-KLU', 'KL University Main Gate', 'MAIN', 16.4419, 80.6226, 'Collect at Security Bay #2 near Main Archway', TRUE),
('GATE-KL-NORTH', 'CAMPUS-KLU', 'Hostel North Gate', 'NORTH', 16.4442, 80.6208, 'Boys Hostel Block C Turnstile Bay', TRUE),
('GATE-KL-GIRLS', 'CAMPUS-KLU', 'Girls Hostel Gate', 'GIRLS', 16.4404, 80.6254, 'Himalaya Hostel Security Desk', TRUE),
('GATE-KL-SOUTH', 'CAMPUS-KLU', 'South Academic Gate', 'SOUTH', 16.4392, 80.6215, 'R&D Block Gate Dropoff Zone', TRUE);

INSERT IGNORE INTO campus_delivery_restrictions (id, campus_id, gate_id, restriction_type, curfew_start_time, curfew_end_time, description) VALUES
('RESTR-1', 'CAMPUS-KLU', NULL, 'NO_VEHICLE_ENTRY', '00:00', '23:59', 'External delivery two-wheelers are restricted to designated campus gates only.'),
('RESTR-2', 'CAMPUS-KLU', 'GATE-KL-GIRLS', 'HOSTEL_CURFEW', '21:30', '06:00', 'Girls hostel collection ends at 9:30 PM; Gate Windows prevents late arrival misses.');
