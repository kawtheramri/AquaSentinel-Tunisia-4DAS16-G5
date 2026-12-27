
SET FOREIGN_KEY_CHECKS = 0;

-- =========================================
-- 1. MAINTENANCE REQUESTS
-- =========================================

INSERT INTO maintenance_requests (id, building_id, status, priority, escalated, to_reassign, created_at, scheduled_date, completed_at, labor_cost, parts_cost, estimated_lossm3day, leak_detection_id)
VALUES (101, {{B_IMMEUBLE}}, 'OPEN', 'MEDIUM', 0, 0, NOW() - INTERVAL 10 DAY, CURDATE() + INTERVAL 2 DAY, NULL, 0.00, 0.00, 1.2, NULL);

INSERT INTO maintenance_requests (id, building_id, status, priority, escalated, to_reassign, created_at, scheduled_date, completed_at, labor_cost, parts_cost, estimated_lossm3day, leak_detection_id)
VALUES (102, {{B_ECOLE}}, 'OPEN', 'HIGH', 0, 0, NOW() - INTERVAL 9 DAY, CURDATE() + INTERVAL 1 DAY, NULL, 0.00, 0.00, 2.5, NULL);

INSERT INTO maintenance_requests (id, building_id, status, priority, escalated, to_reassign, created_at, scheduled_date, completed_at, labor_cost, parts_cost, estimated_lossm3day, leak_detection_id)
VALUES (103, {{B_HOPITAL}}, 'OPEN', 'CRITICAL', 0, 0, NOW() - INTERVAL 8 DAY, CURDATE(), NULL, 0.00, 0.00, 5.0, NULL);

INSERT INTO maintenance_requests (id, building_id, status, priority, escalated, to_reassign, created_at, scheduled_date, completed_at, labor_cost, parts_cost, estimated_lossm3day, leak_detection_id)
VALUES (104, {{B_ECOLE}}, 'ASSIGNED', 'HIGH', 0, 0, NOW() - INTERVAL 7 DAY, CURDATE() + INTERVAL 1 DAY, NULL, 0.00, 0.00, 1.0, NULL);

INSERT INTO maintenance_requests (id, building_id, status, priority, escalated, to_reassign, created_at, scheduled_date, completed_at, labor_cost, parts_cost, estimated_lossm3day, leak_detection_id)
VALUES (105, {{B_IMMEUBLE}}, 'WAITING_PART', 'MEDIUM', 0, 0, NOW() - INTERVAL 6 DAY, CURDATE() + INTERVAL 3 DAY, NULL, 0.00, 0.00, 0.5, NULL);

INSERT INTO maintenance_requests (id, building_id, status, priority, escalated, to_reassign, created_at, scheduled_date, completed_at, labor_cost, parts_cost, estimated_lossm3day, leak_detection_id)
VALUES (106, {{B_HOPITAL}}, 'IN_PROGRESS', 'HIGH', 0, 0, NOW() - INTERVAL 5 DAY, CURDATE(), NULL, 0.00, 0.00, 3.0, NULL);

INSERT INTO maintenance_requests (id, building_id, status, priority, escalated, to_reassign, created_at, scheduled_date, completed_at, labor_cost, parts_cost, estimated_lossm3day, leak_detection_id)
VALUES (107, {{B_ECOLE}}, 'IN_PROGRESS', 'CRITICAL', 0, 0, NOW() - INTERVAL 4 DAY, CURDATE(), NULL, 0.00, 0.00, 4.0, NULL);

INSERT INTO maintenance_requests (id, building_id, status, priority, escalated, to_reassign, created_at, scheduled_date, completed_at, labor_cost, parts_cost, estimated_lossm3day, leak_detection_id)
VALUES (108, {{B_IMMEUBLE}}, 'COMPLETED', 'LOW', 0, 0, NOW() - INTERVAL 4 DAY, CURDATE() - INTERVAL 3 DAY, NOW() - INTERVAL 1 DAY, 150.00, (2 * {{PART_GOOD_PRICE}}), 0.2, NULL);

INSERT INTO maintenance_requests (id, building_id, status, priority, escalated, to_reassign, created_at, scheduled_date, completed_at, labor_cost, parts_cost, estimated_lossm3day, leak_detection_id)
VALUES (109, {{B_IMMEUBLE}}, 'CANCELLED', 'LOW', 0, 0, NOW() - INTERVAL 2 DAY, CURDATE() + INTERVAL 5 DAY, NULL, 0.00, 0.00, 0.0, NULL);

INSERT INTO maintenance_requests (id, building_id, status, priority, escalated, to_reassign, created_at, scheduled_date, completed_at, labor_cost, parts_cost, estimated_lossm3day, leak_detection_id)
VALUES (110, {{B_HOPITAL}}, 'IN_PROGRESS', 'HIGH', 1, 1, NOW() - INTERVAL 3 DAY, CURDATE(), NULL, 0.00, 0.00, 2.0, NULL);


-- =========================================
-- 2. TECHNICIAN ASSIGNMENTS
-- =========================================

INSERT INTO technician_assignments (maintenance_request_id, technician_id, technician_name, assigned_at, unassigned_at, reason)
VALUES (104, {{T_B_ID}}, '{{T_B_NAME}}', NOW() - INTERVAL 6 DAY, NULL, NULL);

INSERT INTO technician_assignments (maintenance_request_id, technician_id, technician_name, assigned_at, unassigned_at, reason)
VALUES (106, {{T_A_ID}}, '{{T_A_NAME}}', NOW() - INTERVAL 4 DAY, NULL, NULL);

INSERT INTO technician_assignments (maintenance_request_id, technician_id, technician_name, assigned_at, unassigned_at, reason)
VALUES (107, {{T_A_ID}}, '{{T_A_NAME}}', NOW() - INTERVAL 3 DAY, NULL, NULL);

INSERT INTO technician_assignments (maintenance_request_id, technician_id, technician_name, assigned_at, unassigned_at, reason)
VALUES (108, {{T_A_ID}}, '{{T_A_NAME}}', NOW() - INTERVAL 4 DAY, NOW() - INTERVAL 1 DAY, 'Intervention terminee');

INSERT INTO technician_assignments (maintenance_request_id, technician_id, technician_name, assigned_at, unassigned_at, reason)
VALUES (110, {{T_B_ID}}, '{{T_B_NAME}}', NOW() - INTERVAL 2 DAY, NULL, NULL);


-- =========================================
-- 3. PART USAGES
-- =========================================

INSERT INTO part_usages (maintenance_request_id, part_reference, quantity, reservation_id, reservation_status, unit_price)
VALUES (105, '{{PART_ZERO_REF}}', 3, NULL, 'PENDING', {{PART_ZERO_PRICE}});

INSERT INTO part_usages (maintenance_request_id, part_reference, quantity, reservation_id, reservation_status, unit_price)
VALUES (108, '{{PART_GOOD_REF}}', 2, NULL, 'CONSUMED', {{PART_GOOD_PRICE}});


-- =========================================
-- 4. INTERVENTION REPORTS
-- =========================================

INSERT INTO intervention_reports (maintenance_request_id, summary, work_done, duration_hours, written_at, written_by)
VALUES (108, 'Fuite reparee sur la colonne montante', 'Remplacement du joint et test de pression', 2.5, NOW() - INTERVAL 1 DAY, {{T_A_ID}});


-- =========================================
-- 5. STATUS HISTORY
-- =========================================

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (101, NULL, 'OPEN', NOW() - INTERVAL 10 DAY, NULL, 'Demande creee');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (102, NULL, 'OPEN', NOW() - INTERVAL 9 DAY, NULL, 'Demande creee');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (103, NULL, 'OPEN', NOW() - INTERVAL 8 DAY, NULL, 'Demande creee');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (104, NULL, 'OPEN', NOW() - INTERVAL 7 DAY, NULL, 'Demande creee');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (104, 'OPEN', 'ASSIGNED', NOW() - INTERVAL 6 DAY, NULL, 'Technicien affecte');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (105, NULL, 'OPEN', NOW() - INTERVAL 6 DAY, NULL, 'Demande creee');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (105, 'OPEN', 'WAITING_PART', NOW() - INTERVAL 5 DAY, NULL, 'Piece en rupture de stock');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (106, NULL, 'OPEN', NOW() - INTERVAL 5 DAY, NULL, 'Demande creee');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (106, 'OPEN', 'ASSIGNED', NOW() - INTERVAL 4 DAY, NULL, 'Technicien affecte');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (106, 'ASSIGNED', 'IN_PROGRESS', NOW() - INTERVAL 3 DAY, NULL, 'Intervention demarree');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (107, NULL, 'OPEN', NOW() - INTERVAL 4 DAY, NULL, 'Demande creee');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (107, 'OPEN', 'ASSIGNED', NOW() - INTERVAL 3 DAY, NULL, 'Technicien affecte');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (107, 'ASSIGNED', 'IN_PROGRESS', NOW() - INTERVAL 2 DAY, NULL, 'Intervention demarree');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (108, NULL, 'OPEN', NOW() - INTERVAL 4 DAY, NULL, 'Demande creee');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (108, 'OPEN', 'ASSIGNED', NOW() - INTERVAL 4 DAY, NULL, 'Technicien affecte');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (108, 'ASSIGNED', 'IN_PROGRESS', NOW() - INTERVAL 3 DAY, NULL, 'Intervention demarree');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (108, 'IN_PROGRESS', 'COMPLETED', NOW() - INTERVAL 1 DAY, NULL, 'Cloture: SUCCESS');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (109, NULL, 'OPEN', NOW() - INTERVAL 2 DAY, NULL, 'Demande creee');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (109, 'OPEN', 'CANCELLED', NOW() - INTERVAL 1 DAY, NULL, 'Demande annulee');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (110, NULL, 'OPEN', NOW() - INTERVAL 3 DAY, NULL, 'Demande creee');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (110, 'OPEN', 'ASSIGNED', NOW() - INTERVAL 2 DAY, NULL, 'Technicien affecte');

INSERT INTO status_history (maintenance_request_id, old_status, new_status, changed_at, changed_by, description)
VALUES (110, 'ASSIGNED', 'IN_PROGRESS', NOW() - INTERVAL 1 DAY, NULL, 'Intervention demarree');


SET FOREIGN_KEY_CHECKS = 1;
