USE carbontrack;

-- 1. Ensure user 100 exists
INSERT IGNORE INTO users (id, username, email, password_hash, role, full_name, status)
VALUES (100, 'user_100', 'user_100@carbontrack.test', 'dummy_hash_for_testing', 'USER', 'Benchmark User 100', 'ACTIVE');

SELECT COUNT(*) AS total_users FROM users;

-- 2. Insert 200,000 activity logs
INSERT INTO activity_logs (user_id, category, activity_type, quantity, unit, co2e_kg, log_date, verification_status)
WITH digits AS (
    SELECT 0 AS d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
    UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9
),
numbers AS (
    SELECT d1.d + d2.d*10 + d3.d*100 + d4.d*1000 + d5.d*10000 + d6.d*100000 AS n
    FROM digits d1
    CROSS JOIN digits d2
    CROSS JOIN digits d3
    CROSS JOIN digits d4
    CROSS JOIN digits d5
    CROSS JOIN digits d6
    WHERE d1.d + d2.d*10 + d3.d*100 + d4.d*1000 + d5.d*10000 + d6.d*100000 < 200000
)
SELECT 
    1 + (n % 100) AS user_id,
    ELT(1 + (n % 4), 'transport', 'electricity', 'food', 'shopping') AS category,
    'car_petrol' AS activity_type,
    ROUND(10 + (RAND() * 50), 2) AS quantity,
    'km' AS unit,
    ROUND(2 + (RAND() * 20), 2) AS co2e_kg,
    DATE_SUB('2026-11-20', INTERVAL (n % 730) DAY) AS log_date,
    'APPROVED' AS verification_status
FROM numbers;

SELECT COUNT(*) AS total_activity_logs FROM activity_logs;
