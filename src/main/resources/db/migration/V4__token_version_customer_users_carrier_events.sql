ALTER TABLE users ADD COLUMN token_version INT NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN customer_id BIGINT;
ALTER TABLE users ADD CONSTRAINT fk_user_customer FOREIGN KEY (customer_id) REFERENCES customers (id);

CREATE TABLE carrier_events (
    event_id    VARCHAR(100) PRIMARY KEY,
    shipment_id BIGINT      NOT NULL,
    received_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_carrier_event_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id)
);
