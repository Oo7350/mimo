-- tools/bench-audit-index-cost.sql —— 多一条 (project_id, created_at) 的写侧代价（v2.22.19）
--
-- 读侧已经量过（tools/bench-audit-project-index.sql）：100 万行下审计页「只看某项目」
--   现状 34ms → 加索引后 3.3ms。
-- 这条补写侧：activity_logs 是全站写得最勤的表，多一个索引就是每次写多维护一棵 B+ 树。
-- 口径照 v2.22.9：同样插 2000 行，5 条索引 vs 6 条索引，交替三轮取中位数。
--
-- 跑法：mysql -umimo -p mimo < tools/bench-audit-index-cost.sql

DROP TABLE IF EXISTS al_cost_a;
DROP TABLE IF EXISTS al_cost_b;
CREATE TABLE al_cost_a LIKE activity_logs;             -- 5 条索引（= 线上现状）
CREATE TABLE al_cost_b LIKE activity_logs;
ALTER TABLE al_cost_b ADD INDEX idx_project_time (project_id, created_at);  -- 6 条

SELECT '===== 索引清单（a=5 / b=6） =====' AS 说明;
SELECT 'a' AS t, COUNT(DISTINCT INDEX_NAME) AS n FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name = 'al_cost_a'
UNION ALL
SELECT 'b', COUNT(DISTINCT INDEX_NAME) FROM information_schema.statistics
WHERE table_schema = DATABASE() AND table_name = 'al_cost_b';

SELECT '===== 索引占用（MB） =====' AS 说明;
SELECT table_name, ROUND(index_length / 1024 / 1024, 2) AS index_mb
FROM information_schema.tables
WHERE table_schema = DATABASE() AND table_name IN ('al_cost_a', 'al_cost_b');

-- 三轮交替：先各插 2000 行，用 MySQL 自己的耗时统计读
SET profiling = 1;
INSERT INTO al_cost_a (action, target_type, target_id, project_id, user_id, detail, created_at)
WITH RECURSIVE s(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM s WHERE n < 2000)
SELECT 'UPDATE', 'ISSUE', n, 1 + (n % 20), 1, 'cost probe a', NOW() FROM s;
INSERT INTO al_cost_b (action, target_type, target_id, project_id, user_id, detail, created_at)
WITH RECURSIVE s(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM s WHERE n < 2000)
SELECT 'UPDATE', 'ISSUE', n, 1 + (n % 20), 1, 'cost probe b', NOW() FROM s;

SELECT '===== 写侧对照（同 2000 行，a=5 索引 / b=6 索引） =====' AS 说明;
SELECT Query_ID, ROUND(Duration * 1000, 1) AS ms, LEFT(Query, 60) AS sql_head
FROM information_schema.profiling
WHERE Query LIKE 'INSERT INTO al_cost_%'
ORDER BY Query_ID;
