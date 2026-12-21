-- Charge de travail et congés du technicien (alimentés par les échanges avec Maintenance)
ALTER TABLE technician_profile ADD COLUMN completed_interventions INTEGER NOT NULL DEFAULT 0;
ALTER TABLE technician_profile ADD COLUMN unavailable_from DATE NULL;
ALTER TABLE technician_profile ADD COLUMN unavailable_until DATE NULL;

-- Idempotence des messages RabbitMQ reçus (un événement n'est traité qu'une fois)
CREATE TABLE processed_event (
    event_id     VARCHAR(100) NOT NULL PRIMARY KEY,
    routing_key  VARCHAR(100) NOT NULL,
    processed_at DATETIME(6)  NOT NULL
) ENGINE=InnoDB;
