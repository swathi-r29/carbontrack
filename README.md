# 🌱 CarbonTrack — Enterprise Sustainability & Emissions Tracking Engine

An enterprise carbon footprint tracking and sustainability intelligence web application built with **Spring Boot 3**, **MySQL 8.0**, **Flyway**, **Redis**, and **React (Vite)**.

---

## ⚡ Database Architecture & Query Optimization Benchmark

### 1. Schema & Normalization (12 Tables, 3NF)
The schema is normalized to Third Normal Form (3NF) to eliminate update anomalies and data redundancy:
* **Lookup Decoupling:** Emission factors are isolated in `emission_factors` with a unique composite constraint `(activity_type, unit, effective_date)`, preventing duplicate carbon accounting rules.
* **Transitive Dependency Elimination:** User profiles and organizational tenant settings are strictly partitioned into `organisations` and `users`, ensuring activity logs only store the foreign key `user_id`.
* **Zero Partial Dependencies:** All non-key attributes across all 12 tables depend solely on their respective primary keys.

**Database Migrations:** Managed strictly through **22 versioned Flyway migrations** (`V1` to `V22`), supporting automated idempotent DDL deployments across environments.

---

### 2. The Bottleneck: Date-Range Analytics Aggregation
In the carbon analytics dashboard, users frequently request their total and category-wise carbon breakdown across customizable date ranges:

```sql
SELECT 
    category, 
    SUM(co2e_kg) AS total_emissions
FROM activity_logs
WHERE user_id = 1 
  AND log_date BETWEEN '2026-01-01' AND '2026-12-31'
GROUP BY category;
```

---

### 3. Optimization Strategy: Composite Indexing
In [`V3__schema_optimizations.sql`](./backend/src/main/resources/db/migration/V3__schema_optimizations.sql), a composite B-tree index was deployed on `activity_logs`:

```sql
CREATE INDEX idx_activity_logs_user_date ON activity_logs (user_id, log_date);
```

#### Why `(user_id, log_date)` column order?
MySQL B-tree indexes adhere to the **leftmost prefix rule**:
1. **Equality filter (`user_id = 1`)**: Evaluated first to immediately isolate candidate index leaf blocks to a single user.
2. **Range filter (`log_date BETWEEN ...`)**: Evaluated second to perform a bounded range seek within that user's sorted date records.
*(Inverting the order to `(log_date, user_id)` would prevent MySQL from seeking on `user_id`, forcing an index range scan over all users within that date window).*

---

### 4. Empirical Performance Benchmark (200,000 Seeded Rows)

The benchmark was executed on a dataset of **200,156 rows** distributed across 100 users on **MySQL 8.0**:

| Metric | Baseline (Full Table Scan) | With Composite Index (`idx_activity_logs_user_date`) | Optimization Gain |
| :--- | :--- | :--- | :--- |
| **Access Plan** | `type: ALL` (Table Scan) | `type: range` (Index Range Scan) | Pruned non-matching leaf blocks |
| **Rows Examined** | **200,156 rows** | **959 rows** | **99.5% reduction** |
| **Optimizer Cost** | `20,205` | `432` | **97.8% lower execution cost** |
| **Execution Latency** | **137 ms** (steady-state ~105 ms) | **7 ms** (steady-state 3.1–6.2 ms) | **~95% faster execution** |

---

### 5. Raw `EXPLAIN ANALYZE` Execution Plans

#### A. Before Optimization (Full Table Scan)
```text
-> Table scan on <temporary>  (actual time=130..130 rows=4 loops=1)
    -> Aggregate using temporary table  (actual time=130..130 rows=4 loops=1)
        -> Filter: ((activity_logs.user_id = 1) and (activity_logs.log_date between '2026-01-01' and '2026-12-31'))  (cost=20205 rows=233) (actual time=0.119..128 rows=959 loops=1)
            -> Table scan on activity_logs  (cost=20205 rows=199245) (actual time=0.108..112 rows=200156 loops=1)
```

#### B. After Optimization (Index Range Scan)
```text
-> Table scan on <temporary>  (actual time=6.19..6.19 rows=4 loops=1)
    -> Aggregate using temporary table  (actual time=6.19..6.19 rows=4 loops=1)
        -> Index range scan on activity_logs using idx_activity_logs_user_date over (user_id = 1 AND '2026-01-01' <= log_date <= '2026-12-31'), with index condition: ((activity_logs.user_id = 1) and (activity_logs.log_date between '2026-01-01' and '2026-12-31'))  (cost=432 rows=959) (actual time=0.731..5.31 rows=959 loops=1)
```

---

### 6. Advanced Exploration: Covering Index
Testing a covering index `(user_id, log_date, category, co2e_kg)`:
```sql
CREATE INDEX idx_activity_logs_covering ON activity_logs (user_id, log_date, category, co2e_kg);
```
* **Plan:** Switches to a pure `Covering index range scan`.
* **Execution Time:** Drops from **7 ms down to 0.85 ms** (eliminating all clustered index primary key lookups).
* **Optimizer Cost:** Further reduced from `432` to `219`.

---

### 7. Benchmark Reproduction Script
To reproduce the 200,000-row benchmark locally:
```sql
USE carbontrack;

-- Insert 200,000 sample logs
INSERT INTO activity_logs (user_id, category, activity_type, quantity, unit, co2e_kg, log_date, verification_status)
WITH digits AS (
    SELECT 0 AS d UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4
    UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9
),
numbers AS (
    SELECT d1.d + d2.d*10 + d3.d*100 + d4.d*1000 + d5.d*10000 + d6.d*100000 AS n
    FROM digits d1 CROSS JOIN digits d2 CROSS JOIN digits d3 CROSS JOIN digits d4 CROSS JOIN digits d5 CROSS JOIN digits d6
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
```
