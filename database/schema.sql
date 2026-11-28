-- Library Management System - MySQL 8 schema and sample data
-- Run once:  mysql -u root -p < schema.sql

CREATE DATABASE IF NOT EXISTS library_management_system
    CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE library_management_system;

CREATE TABLE IF NOT EXISTS admins (
    admin_id   INT PRIMARY KEY AUTO_INCREMENT,
    full_name  VARCHAR(100) NOT NULL,
    username   VARCHAR(50)  NOT NULL UNIQUE,
    email      VARCHAR(100) NOT NULL UNIQUE,
    password   VARCHAR(255) NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS users (
    user_id    INT PRIMARY KEY AUTO_INCREMENT,
    full_name  VARCHAR(100) NOT NULL,
    email      VARCHAR(100) NOT NULL UNIQUE,
    phone      VARCHAR(15),
    password   VARCHAR(255) NOT NULL,
    status     ENUM('ACTIVE', 'BLOCKED') NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS books (
    book_id          INT PRIMARY KEY AUTO_INCREMENT,
    title            VARCHAR(150) NOT NULL,
    author           VARCHAR(100) NOT NULL,
    category         VARCHAR(80),
    isbn             VARCHAR(20) UNIQUE,
    publisher        VARCHAR(100),
    published_year   YEAR,
    total_copies     INT NOT NULL DEFAULT 1,
    available_copies INT NOT NULL DEFAULT 1,
    shelf_location   VARCHAR(50),
    created_at       TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CHECK (total_copies >= 0),
    CHECK (available_copies >= 0),
    CHECK (available_copies <= total_copies)
);

-- Reservation lifecycle:
--   PENDING   waiting in the queue (oldest first)
--   APPROVED  a copy is held for the member until hold_until (3 days)
--   FULFILLED the book was issued to the member
--   CANCELLED cancelled by the member/admin, or the hold expired
-- When a copy is returned, the oldest PENDING reservation becomes APPROVED automatically.

-- OVERDUE is derived from due_date by the application, so only ISSUED/RETURNED
-- are stored. (OVERDUE stays in the ENUM for compatibility with old data.)
CREATE TABLE IF NOT EXISTS book_issues (
    issue_id    INT PRIMARY KEY AUTO_INCREMENT,
    user_id     INT NOT NULL,
    book_id     INT NOT NULL,
    issue_date  DATE NOT NULL,
    due_date    DATE NOT NULL,
    return_date DATE,
    status      ENUM('ISSUED', 'RETURNED', 'OVERDUE') NOT NULL DEFAULT 'ISSUED',
    fine_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    created_at  TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (user_id) REFERENCES users(user_id),
    FOREIGN KEY (book_id) REFERENCES books(book_id),
    CHECK (due_date >= issue_date),
    CHECK (fine_amount >= 0),
    INDEX idx_issue_user (user_id, status),
    INDEX idx_issue_book (book_id, status)
);

CREATE TABLE IF NOT EXISTS reservations (
    reservation_id   INT PRIMARY KEY AUTO_INCREMENT,
    user_id          INT NOT NULL,
    book_id          INT NOT NULL,
    reservation_date TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    status           ENUM('PENDING', 'APPROVED', 'CANCELLED', 'FULFILLED') NOT NULL DEFAULT 'PENDING',
    approved_at      TIMESTAMP NULL DEFAULT NULL,  -- when a copy was set aside for the member
    hold_until       DATE NULL,                    -- the copy is held until this date, then released
    FOREIGN KEY (user_id) REFERENCES users(user_id),
    FOREIGN KEY (book_id) REFERENCES books(book_id),
    INDEX idx_res_user (user_id, status),
    INDEX idx_res_book (book_id, status)
);

-- ---------------------------------------------------------------
-- Sample data. Passwords are plain text here ON PURPOSE: the app
-- converts them to PBKDF2 hashes automatically when Tomcat starts.
-- Change these passwords after the first login (My Profile).
--   admin:  adhi_admin / admin123      library_admin / library123
--   member: adhi.user@gmail.com / user123   kumar.user@gmail.com / kumar123
-- ---------------------------------------------------------------
INSERT INTO books (title, author, category, isbn, publisher, published_year, total_copies, available_copies, shelf_location)
SELECT * FROM (
    SELECT 'Java Programming' AS t, 'Herbert Schildt' AS a, 'Programming' AS c, '9780071808552' AS i, 'McGraw Hill' AS p, 2014 AS y, 5 AS tc, 5 AS ac, 'A-01' AS s
    UNION ALL SELECT 'Clean Code', 'Robert C. Martin', 'Software Development', '9780132350884', 'Prentice Hall', 2008, 3, 3, 'A-02'
    UNION ALL SELECT 'Python Crash Course', 'Eric Matthes', 'Programming', '9781718502703', 'No Starch Press', 2023, 4, 4, 'A-03'
    UNION ALL SELECT 'Database System Concepts', 'Abraham Silberschatz', 'Database', '9780078022159', 'McGraw Hill', 2019, 2, 2, 'B-01'
    UNION ALL SELECT 'Web Technology', 'Uttam K. Roy', 'Web Development', '9780198066227', 'Oxford University Press', 2010, 3, 3, 'B-02'
) seed
WHERE NOT EXISTS (SELECT 1 FROM books);

INSERT INTO admins (full_name, username, email, password)
SELECT * FROM (
    SELECT 'Adhinarayanan S' AS n, 'adhi_admin' AS u, 'adhi.admin@gmail.com' AS e, 'admin123' AS p
    UNION ALL SELECT 'Library Manager', 'library_admin', 'library.admin@gmail.com', 'library123'
) seed
WHERE NOT EXISTS (SELECT 1 FROM admins);

INSERT INTO users (full_name, email, phone, password, status)
SELECT * FROM (
    SELECT 'Adhinarayanan S' AS n, 'adhi.user@gmail.com' AS e, '9876543210' AS ph, 'user123' AS p, 'ACTIVE' AS s
    UNION ALL SELECT 'Kumar Raj', 'kumar.user@gmail.com', '9876501234', 'kumar123', 'ACTIVE'
) seed
WHERE NOT EXISTS (SELECT 1 FROM users);
