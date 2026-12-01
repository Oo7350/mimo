-- tools/bench-activity-index.sql —— activity_logs 索引维护成本 A/B 台（v2.22.9）
--
-- 要回答的问题：这张表挂着 6 个非主键索引（idx_user / idx_project / idx_target /
-- idx_request_id / idx_created_at / idx_activity_project_action_time），
-- 每插一行就要维护 6 棵 B+ 树。**哪个索引是真需要的、哪个只是在给写路径交税**，
-- 不量一遍只能靠猜——而 "看着像该建就建" 正是 V25 那条 migration 里已经吃过一次的亏。
--
-- 做法：在同一台库上并排建 4 张结构相同的临时表，只改索引数量，
-- 各自灌 2 万行并用 NOW(6) 前后差值计时（同一 session，误差在毫秒级）。
-- 这样"索引维护成本"就被单独拎出来了，不掺服务端/HTTP 的噪音。
--
-- 跑法：
--   mysql -umimo -pmimo123 mimo < tools/bench-activity-index.sql
-- 跑完自己清理：DROP TABLE tmp_al_bench_*;
--
-- 注意：这是**测量脚本**，不碰真表。真表只读不写。

SET SESSION cte_max_recursion_depth = 30000;

DROP TEMPORARY TABLE IF EXISTS bench_seq;
CREATE TEMPORARY TABLE bench_seq (n INT PRIMARY KEY);
INSERT INTO bench_seq (n)
WITH RECURSIVE s(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM s WHERE n < 20000) SELECT n FROM s;

-- ---------- A：全部 6 个索引（现状） ----------
DROP TABLE IF EXISTS tmp_al_bench_a;
CREATE TABLE tmp_al_bench_a LIKE activity_logs;
SET @t0 = NOW(6);
INSERT INTO tmp_al_bench_a
  (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, created_at)
SELECT (n % 100) + 1, CONCAT('bench', n % 100), (n % 5) + 1, 'ISSUE', n, 'UPDATE',
       CONCAT('bench row ', n), '127.0.0.1', 'bench', NOW() - INTERVAL (n % 30) DAY
FROM bench_seq;
SELECT 'A 全部 6 个索引' AS variant, ROUND(TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000, 1) AS ms_20000_rows;

-- ---------- B：去掉 idx_project（它是复合索引的最左前缀，理论上冗余） ----------
DROP TABLE IF EXISTS tmp_al_bench_b;
CREATE TABLE tmp_al_bench_b LIKE activity_logs;
ALTER TABLE tmp_al_bench_b DROP INDEX idx_project;
SET @t0 = NOW(6);
INSERT INTO tmp_al_bench_b
  (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, created_at)
SELECT (n % 100) + 1, CONCAT('bench', n % 100), (n % 5) + 1, 'ISSUE', n, 'UPDATE',
       CONCAT('bench row ', n), '127.0.0.1', 'bench', NOW() - INTERVAL (n % 30) DAY
FROM bench_seq;
SELECT 'B 去掉 idx_project（5 个）' AS variant, ROUND(TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000, 1) AS ms_20000_rows;

-- ---------- C：再去掉 idx_request_id（只为"串联同请求"那个筛选服务） ----------
DROP TABLE IF EXISTS tmp_al_bench_c;
CREATE TABLE tmp_al_bench_c LIKE activity_logs;
ALTER TABLE tmp_al_bench_c DROP INDEX idx_project, DROP INDEX idx_request_id;
SET @t0 = NOW(6);
INSERT INTO tmp_al_bench_c
  (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, created_at)
SELECT (n % 100) + 1, CONCAT('bench', n % 100), (n % 5) + 1, 'ISSUE', n, 'UPDATE',
       CONCAT('bench row ', n), '127.0.0.1', 'bench', NOW() - INTERVAL (n % 30) DAY
FROM bench_seq;
SELECT 'C 再去掉 idx_request_id（4 个）' AS variant, ROUND(TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000, 1) AS ms_20000_rows;

-- ---------- D：只留主键 + 一个复合索引（下界，用来说明"索引交了多少税"） ----------
DROP TABLE IF EXISTS tmp_al_bench_d;
CREATE TABLE tmp_al_bench_d LIKE activity_logs;
ALTER TABLE tmp_al_bench_d
  DROP INDEX idx_user, DROP INDEX idx_project, DROP INDEX idx_target,
  DROP INDEX idx_request_id, DROP INDEX idx_created_at;
SET @t0 = NOW(6);
INSERT INTO tmp_al_bench_d
  (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, created_at)
SELECT (n % 100) + 1, CONCAT('bench', n % 100), (n % 5) + 1, 'ISSUE', n, 'UPDATE',
       CONCAT('bench row ', n), '127.0.0.1', 'bench', NOW() - INTERVAL (n % 30) DAY
FROM bench_seq;
SELECT 'D 只留复合索引（1 个）' AS variant, ROUND(TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000, 1) AS ms_20000_rows;

-- ---------- 读侧对照：删索引会不会把读打慢 ----------
-- 审计页：ORDER BY created_at DESC + 可选过滤
EXPLAIN ANALYZE SELECT * FROM tmp_al_bench_a ORDER BY created_at DESC LIMIT 20;
EXPLAIN ANALYZE SELECT * FROM tmp_al_bench_b ORDER BY created_at DESC LIMIT 20;
-- 任务详情「历史动态」：target_type + target_id
EXPLAIN ANALYZE SELECT id FROM tmp_al_bench_a WHERE target_type = 'ISSUE' AND target_id = 42 ORDER BY created_at DESC LIMIT 50;
EXPLAIN ANALYZE SELECT id FROM tmp_al_bench_b WHERE target_type = 'ISSUE' AND target_id = 42 ORDER BY created_at DESC LIMIT 50;
-- 工作台趋势：project_id IN (...) AND action = ? AND created_at >= ?
EXPLAIN ANALYZE SELECT DATE(created_at) d, COUNT(*) c FROM tmp_al_bench_a
  WHERE action = 'CREATE' AND created_at >= NOW() - INTERVAL 7 DAY AND project_id IN (1,2,3)
  GROUP BY DATE(created_at);
EXPLAIN ANALYZE SELECT DATE(created_at) d, COUNT(*) c FROM tmp_al_bench_b
  WHERE action = 'CREATE' AND created_at >= NOW() - INTERVAL 7 DAY AND project_id IN (1,2,3)
  GROUP BY DATE(created_at);

-- 清场（临时表，也可以留着下次再跑；这里不删，方便接着 EXPLAIN）
-- DROP TABLE tmp_al_bench_a, tmp_al_bench_b, tmp_al_bench_c, tmp_al_bench_d;
