-- ============================================================================
-- Water Bill Management System - MySQL Database Schema & Seed Data
-- Run this script directly in MySQL Workbench.
-- ============================================================================

CREATE DATABASE IF NOT EXISTS water_bill_db
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE water_bill_db;

-- Drop tables in reverse dependency order for clean re-runs
DROP TABLE IF EXISTS payments;
DROP TABLE IF EXISTS bills;
DROP TABLE IF EXISTS readings;
DROP TABLE IF EXISTS connections;

-- 1. Water Service Connections
CREATE TABLE connections (
    connection_id   INT AUTO_INCREMENT PRIMARY KEY,
    consumer_name   VARCHAR(120) NOT NULL,
    address         VARCHAR(255) NOT NULL,
    connection_type ENUM('DOMESTIC', 'COMMERCIAL') NOT NULL,
    status          ENUM('ACTIVE', 'INACTIVE') NOT NULL DEFAULT 'ACTIVE',
    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- 2. Meter Readings
CREATE TABLE readings (
    reading_id       INT AUTO_INCREMENT PRIMARY KEY,
    connection_id    INT NOT NULL,
    previous_reading INT NOT NULL,
    current_reading  INT NOT NULL,
    units_consumed   INT NOT NULL,
    reading_date     DATE NOT NULL,
    created_at       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_readings_connection
        FOREIGN KEY (connection_id) REFERENCES connections(connection_id)
        ON DELETE CASCADE,
    CONSTRAINT chk_readings_non_negative CHECK (previous_reading >= 0),
    CONSTRAINT chk_readings_order CHECK (current_reading >= previous_reading),
    CONSTRAINT chk_units_non_negative CHECK (units_consumed >= 0)
) ENGINE=InnoDB;

-- 3. Generated Bills
CREATE TABLE bills (
    bill_id       INT AUTO_INCREMENT PRIMARY KEY,
    connection_id INT NOT NULL,
    reading_id    INT NOT NULL UNIQUE,
    amount        DECIMAL(10, 2) NOT NULL,
    due_date      DATE NOT NULL,
    status        ENUM('Paid', 'Unpaid') NOT NULL DEFAULT 'Unpaid',
    created_at    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_bills_connection
        FOREIGN KEY (connection_id) REFERENCES connections(connection_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_bills_reading
        FOREIGN KEY (reading_id) REFERENCES readings(reading_id)
        ON DELETE CASCADE,
    CONSTRAINT chk_bill_amount CHECK (amount >= 0)
) ENGINE=InnoDB;

-- 4. Payment Transactions
CREATE TABLE payments (
    payment_id   INT AUTO_INCREMENT PRIMARY KEY,
    bill_id      INT NOT NULL UNIQUE,
    amount_paid  DECIMAL(10, 2) NOT NULL,
    payment_date DATE NOT NULL,
    payment_mode ENUM('Cash', 'UPI', 'Card') NOT NULL,
    created_at   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_payments_bill
        FOREIGN KEY (bill_id) REFERENCES bills(bill_id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_payment_amount CHECK (amount_paid > 0)
) ENGINE=InnoDB;

-- Useful indexes for lookup performance
CREATE INDEX idx_readings_connection_date ON readings(connection_id, reading_date DESC, reading_id DESC);
CREATE INDEX idx_bills_status ON bills(status);
CREATE INDEX idx_bills_connection ON bills(connection_id);
CREATE INDEX idx_payments_date ON payments(payment_date DESC);

-- ============================================================================
-- Sample Seed Data
-- ============================================================================
-- Tariff Reference (matches DomesticConnection & CommercialConnection classes):
--   DOMESTIC:   Fixed = 50.00 | 0-15: 4.00 | 16-30: 7.50 | 31-50: 12.00 | >50: 18.00
--   COMMERCIAL: Fixed = 200.00 | 0-25: 10.00 | 26-60: 16.00 | 61-100: 24.00 | >100: 32.00
-- ============================================================================

INSERT INTO connections (connection_id, consumer_name, address, connection_type, status) VALUES
(101, 'Aarav Sharma',        '14 Lotus Enclave, Sector 4',       'DOMESTIC',   'ACTIVE'),
(102, 'Priya Nair',          '22B Palm Grove Apartments',        'DOMESTIC',   'ACTIVE'),
(103, 'GreenLeaf Cafe',      '88 MG Road, Ground Floor',         'COMMERCIAL', 'ACTIVE'),
(104, 'Vikram Deshmukh',     '7 Sunrise Villas, Phase 2',        'DOMESTIC',   'ACTIVE'),
(105, 'Apex Diagnostics',    '410 Tech Park Avenue',             'COMMERCIAL', 'ACTIVE'),
(106, 'Meera Krishnan',      '19 Cedar Lane, Indiranagar',       'DOMESTIC',   'ACTIVE'),
(107, 'BlueWave Car Wash',   '5 Industrial Estate, Ring Road',   'COMMERCIAL', 'ACTIVE'),
(108, 'Rohan Verma',         '302 Maple Heights (Vacant)',       'DOMESTIC',   'INACTIVE');

INSERT INTO readings (reading_id, connection_id, previous_reading, current_reading, units_consumed, reading_date) VALUES
(1, 101, 1200, 1228, 28,  '2026-10-01'),
(2, 101, 1228, 1270, 42,  '2026-11-01'),
(3, 102, 540,  552,  12,  '2026-11-02'),
(4, 103, 3100, 3145, 45,  '2026-11-03'),
(5, 104, 890,  955,  65,  '2026-11-04'),
(6, 105, 4200, 4285, 85,  '2026-11-05'),
(7, 106, 150,  178,  28,  '2026-11-06'),
(8, 107, 6000, 6120, 120, '2026-11-07');

INSERT INTO bills (bill_id, connection_id, reading_id, amount, due_date, status) VALUES
(1001, 101, 1, 207.50,  '2026-10-16', 'Paid'),
(1002, 101, 2, 366.50,  '2026-11-16', 'Unpaid'),
(1003, 102, 3, 98.00,   '2026-11-17', 'Paid'),
(1004, 103, 4, 770.00,  '2026-11-18', 'Paid'),
(1005, 104, 5, 732.50,  '2026-11-19', 'Unpaid'),
(1006, 105, 6, 1610.00, '2026-11-20', 'Unpaid'),
(1007, 106, 7, 207.50,  '2026-11-21', 'Paid'),
(1008, 107, 8, 2610.00, '2026-11-22', 'Unpaid');

INSERT INTO payments (payment_id, bill_id, amount_paid, payment_date, payment_mode) VALUES
(5001, 1001, 207.50, '2026-10-10', 'UPI'),
(5002, 1003, 98.00,  '2026-11-10', 'Card'),
(5003, 1004, 770.00, '2026-11-12', 'Cash'),
(5004, 1007, 207.50, '2026-11-15', 'UPI');

-- Align AUTO_INCREMENT counters above seeded IDs
ALTER TABLE connections AUTO_INCREMENT = 109;
ALTER TABLE readings AUTO_INCREMENT = 9;
ALTER TABLE bills AUTO_INCREMENT = 1009;
ALTER TABLE payments AUTO_INCREMENT = 5005;
