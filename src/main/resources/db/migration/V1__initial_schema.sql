CREATE TABLE customers (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    name         VARCHAR(100) NOT NULL,
    email        VARCHAR(150) NOT NULL,
    phone_number VARCHAR(30),
    CONSTRAINT uk_customer_email UNIQUE (email)
);

CREATE TABLE offices (
    id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    name     VARCHAR(100) NOT NULL,
    location VARCHAR(200) NOT NULL
);

CREATE TABLE managers (
    id        BIGINT AUTO_INCREMENT PRIMARY KEY,
    name      VARCHAR(100) NOT NULL,
    email     VARCHAR(150) NOT NULL,
    office_id BIGINT       NOT NULL,
    CONSTRAINT uk_manager_email UNIQUE (email),
    CONSTRAINT fk_manager_office FOREIGN KEY (office_id) REFERENCES offices (id)
);

CREATE TABLE shipments (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    tracking_number  VARCHAR(20)  NOT NULL,
    description      VARCHAR(255) NOT NULL,
    destination      VARCHAR(255) NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    customer_id      BIGINT       NOT NULL,
    origin_office_id BIGINT,
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    CONSTRAINT uk_shipment_tracking UNIQUE (tracking_number),
    CONSTRAINT fk_shipment_customer FOREIGN KEY (customer_id) REFERENCES customers (id),
    CONSTRAINT fk_shipment_office FOREIGN KEY (origin_office_id) REFERENCES offices (id)
);
CREATE INDEX idx_shipment_status_created ON shipments (status, created_at);
CREATE INDEX idx_shipment_customer ON shipments (customer_id);

CREATE TABLE deliveries (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    shipment_id BIGINT      NOT NULL,
    status      VARCHAR(20) NOT NULL,
    note        VARCHAR(255),
    occurred_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_delivery_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id)
);
CREATE INDEX idx_delivery_shipment_time ON deliveries (shipment_id, occurred_at);

CREATE TABLE payments (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    shipment_id BIGINT        NOT NULL,
    amount      DECIMAL(12,2) NOT NULL,
    status      VARCHAR(20)   NOT NULL,
    created_at  DATETIME(6)   NOT NULL,
    CONSTRAINT fk_payment_shipment FOREIGN KEY (shipment_id) REFERENCES shipments (id)
);
CREATE INDEX idx_payment_shipment ON payments (shipment_id);
