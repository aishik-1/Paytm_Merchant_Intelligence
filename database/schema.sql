CREATE DATABASE IF NOT EXISTS merchant_intelligence;
USE merchant_intelligence;
CREATE TABLE IF NOT EXISTS transactions (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 reference_id VARCHAR(255) NOT NULL UNIQUE,
 customer_label VARCHAR(255) NOT NULL,
 payment_method VARCHAR(255) NOT NULL,
 amount DECIMAL(12,2) NOT NULL,
 status VARCHAR(255) NOT NULL,
 transaction_time DATETIME NOT NULL
);
