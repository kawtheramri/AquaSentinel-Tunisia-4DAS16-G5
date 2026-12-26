SET FOREIGN_KEY_CHECKS = 0;

INSERT INTO maintenance_requests (id, building_id, status, priority, escalated, to_reassign, created_at, scheduled_date, labor_cost, parts_cost, estimated_lossm3day, leak_detection_id) VALUES 
(101, {{BUILDING_IMMEUBLE}}, 'OPEN', 'MEDIUM', 0, 0, NOW() - INTERVAL 10 DAY, NOW(), 0.00, 0.00, 1.2, NULL),
(102, {{BUILDING_ECOLE}}, 'OPEN', 'HIGH', 0, 0, NOW() - INTERVAL 9 DAY, NOW(), 0.00, 0.00, 2.5, NULL),
(103, {{BUILDING_HOPITAL}}, 'OPEN', 'CRITICAL', 0, 0, NOW() - INTERVAL 8 DAY, NOW(), 0.00, 0.00, 5.0, NULL),
(104, {{BUILDING_ECOLE}}, 'ASSIGNED', 'HIGH', 0, 0, NOW() - INTERVAL 7 DAY, NOW(), 0.00, 0.00, 1.0, NULL),
(105, {{BUILDING_IMMEUBLE}}, 'WAITING_PART', 'MEDIUM', 0, 0, NOW() - INTERVAL 6 DAY, NOW(), 0.00, 0.00, 0.5, NULL),
(106, {{BUILDING_HOPITAL}}, 'IN_PROGRESS', 'HIGH', 0, 0, NOW() - INTERVAL 5 DAY, NOW(), 0.00, 0.00, 3.0, NULL),
(107, {{BUILDING_ECOLE}}, 'IN_PROGRESS', 'CRITICAL', 0, 0, NOW() - INTERVAL 4 DAY, NOW(), 0.00, 0.00, 4.0, NULL),
(108, {{BUILDING_IMMEUBLE}}, 'COMPLETED', 'LOW', 0, 0, NOW() - INTERVAL 3 DAY, NOW(), 150.00, 50.00, 0.2, NULL),
(109, {{BUILDING_IMMEUBLE}}, 'CANCELLED', 'LOW', 0, 0, NOW() - INTERVAL 2 DAY, NOW(), 0.00, 0.00, 0.0, NULL),
(110, {{BUILDING_HOPITAL}}, 'IN_PROGRESS', 'HIGH', 1, 1, NOW() - INTERVAL 1 DAY, NOW(), 0.00, 0.00, 2.0, NULL);

UPDATE maintenance_requests SET completed_at = NOW() WHERE id = 108;

INSERT INTO technician_assignments (maintenance_request_id, technician_id, technician_name, assigned_at) VALUES
(104, {{TECH_ABSENT_ID}}, '{{TECH_ABSENT_NAME}}', NOW()),
(106, {{TECH_CONFIRME_ID}}, '{{TECH_CONFIRME_NAME}}', NOW()),
(107, {{TECH_CONFIRME_ID}}, '{{TECH_CONFIRME_NAME}}', NOW()),
(108, {{TECH_CONFIRME_ID}}, '{{TECH_CONFIRME_NAME}}', NOW() - INTERVAL 3 DAY);

INSERT INTO part_usages (maintenance_request_id, part_reference, quantity, reservation_status, unit_price) VALUES
(105, '{{PART_STOCK0_REF}}', 1, 'PENDING', 0.00),
(108, '{{PART_STOCK0_REF}}', 2, 'CONSUMED', 25.00);

INSERT INTO intervention_reports (maintenance_request_id, summary, work_done, duration_hours, written_at, written_by) VALUES
(108, 'Fuite réparée sur la colonne montante', 'Remplacement du joint et test de pression', 2.5, NOW(), {{TECH_CONFIRME_ID}});

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at) VALUES
(101, NULL, 'OPEN', NOW() - INTERVAL 10 DAY),
(108, NULL, 'OPEN', NOW() - INTERVAL 3 DAY),
(108, 'OPEN', 'ASSIGNED', NOW() - INTERVAL 3 DAY),
(108, 'ASSIGNED', 'IN_PROGRESS', NOW() - INTERVAL 3 DAY),
(108, 'IN_PROGRESS', 'COMPLETED', NOW() - INTERVAL 3 DAY),
(109, NULL, 'OPEN', NOW() - INTERVAL 2 DAY),
(109, 'OPEN', 'CANCELLED', NOW() - INTERVAL 2 DAY);

SET FOREIGN_KEY_CHECKS = 1;
UPDATE maintenance_requests SET completed_at = NOW() - INTERVAL 1 DAY WHERE id = 108;
