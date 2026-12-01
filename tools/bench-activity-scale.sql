-- tools/bench-activity-scale.sql —— 活动日志表"长大了要不要归档"的量尺（v2.22.9）
--
-- 目的：`activity_logs` 的索引已经在 v2.22.9 收敛过一次（6 → 5，删掉纯交税的 idx_project）。
-- 但"索引够不够"和"表要不要归档"是两个问题：索引让查询保持 OK，归档让**表本身**别无限长
-- （备份、DDL、页分裂、磁盘都跟着表走）。要不要归档，得看在真实查询形状下，
-- 20 万行和 100 万行的差距到底有多大——拍脑袋定一个"超过 N 行就归档"是没依据的。
--
-- 跑法（只动影子表，不碰 activity_logs）：
--   mysql -umimo -pmimo123 mimo < tools/bench-activity-scale.sql
-- 跑完清理：
--   mysql -umimo -pmimo123 mimo -e "DROP TABLE IF EXISTS al_scale_200k, al_scale_1m, al_digits"
--
-- 数据结构照抄 activity_logs（CREATE TABLE … LIKE，索引一模一样），
-- 数据分布刻意做成"两年、100 个操作人、500 个工作项"——按时间均匀铺开，
-- 这样 `created_at` 上的范围查询才不会因为数据全挤在同一天而量出假数字。

-- ---------- 准备 ----------
DROP TABLE IF EXISTS al_digits;
CREATE TABLE al_digits (d TINYINT PRIMARY KEY);
INSERT INTO al_digits (d) VALUES (0),(1),(2),(3),(4),(5),(6),(7),(8),(9);

SET SESSION cte_max_recursion_depth = 10000;

-- ---------- 20 万行 ----------
DROP TABLE IF EXISTS al_scale_200k;
CREATE TABLE al_scale_200k LIKE activity_logs;

SET @t0 = NOW(6);
INSERT INTO al_scale_200k
  (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, request_id, created_at)
SELECT
  1 + FLOOR(RAND() * 100),
  CONCAT('load', LPAD(1 + FLOOR(RAND() * 100), 3, '0')),
  171,
  'ISSUE',
  3000 + FLOOR(RAND() * 500),
  ELT(1 + FLOOR(RAND() * 5), 'CREATE', 'UPDATE', 'MOVE', 'DELETE', 'REVIEW_SUBMIT'),
  CONCAT('压测日志 #', a.d, b.d, c.d, d.d, e.d),
  '127.0.0.1',
  'bench',
  UUID(),
  NOW() - INTERVAL FLOOR(RAND() * 730 * 24 * 60) MINUTE
FROM al_digits a, al_digits b, al_digits c, al_digits d, al_digits e, al_digits f
LIMIT 200000;
SELECT '20 万行灌入耗时(ms)' AS 指标, TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 AS 数值;

-- ---------- 100 万行 ----------
DROP TABLE IF EXISTS al_scale_1m;
CREATE TABLE al_scale_1m LIKE activity_logs;

SET @t0 = NOW(6);
INSERT INTO al_scale_1m
  (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, request_id, created_at)
SELECT
  1 + FLOOR(RAND() * 100),
  CONCAT('load', LPAD(1 + FLOOR(RAND() * 100), 3, '0')),
  171,
  'ISSUE',
  3000 + FLOOR(RAND() * 500),
  ELT(1 + FLOOR(RAND() * 5), 'CREATE', 'UPDATE', 'MOVE', 'DELETE', 'REVIEW_SUBMIT'),
  CONCAT('压测日志 #', a.d, b.d, c.d, d.d, e.d),
  '127.0.0.1',
  'bench',
  UUID(),
  NOW() - INTERVAL FLOOR(RAND() * 730 * 24 * 60) MINUTE
FROM al_digits a, al_digits b, al_digits c, al_digits d, al_digits e, al_digits f
LIMIT 1000000;
SELECT '100 万行灌入耗时(ms)' AS 指标, TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 AS 数值;

SELECT '=== 行数确认 ===' AS 说明;
SELECT 'al_scale_200k' AS 表名, COUNT(*) AS 行数 FROM al_scale_200k
UNION ALL SELECT 'al_scale_1m', COUNT(*) FROM al_scale_1m;

-- ---------- 读侧：同一批真实查询在两个量级下对比 ----------
-- 每条先打 20 万行、再打 100 万行；看的是"实际耗时(actual time)"那一行。

SELECT '--- 1. 审计页默认视图（ORDER BY created_at DESC LIMIT 20）' AS q;
EXPLAIN ANALYZE SELECT id FROM al_scale_200k ORDER BY created_at DESC LIMIT 20;
EXPLAIN ANALYZE SELECT id FROM al_scale_1m   ORDER BY created_at DESC LIMIT 20;

SELECT '--- 2. 审计页「只看某个项目」' AS q;
EXPLAIN ANALYZE SELECT id FROM al_scale_200k WHERE project_id = 171 ORDER BY created_at DESC LIMIT 20;
EXPLAIN ANALYZE SELECT id FROM al_scale_1m   WHERE project_id = 171 ORDER BY created_at DESC LIMIT 20;

SELECT '--- 3. 工作台趋势（project_id + action + 7 天窗）' AS q;
EXPLAIN ANALYZE SELECT DATE(created_at) d, COUNT(*) c FROM al_scale_200k
  WHERE action = 'UPDATE' AND created_at >= NOW() - INTERVAL 7 DAY AND project_id IN (171) GROUP BY DATE(created_at);
EXPLAIN ANALYZE SELECT DATE(created_at) d, COUNT(*) c FROM al_scale_1m
  WHERE action = 'UPDATE' AND created_at >= NOW() - INTERVAL 7 DAY AND project_id IN (171) GROUP BY DATE(created_at);

SELECT '--- 4. 任务详情「历史动态」（target_type + target_id）' AS q;
EXPLAIN ANALYZE SELECT id FROM al_scale_200k WHERE target_type = 'ISSUE' AND target_id = 3123 ORDER BY created_at DESC LIMIT 50;
EXPLAIN ANALYZE SELECT id FROM al_scale_1m   WHERE target_type = 'ISSUE' AND target_id = 3123 ORDER BY created_at DESC LIMIT 50;

SELECT '--- 5. 审计页按操作人筛选' AS q;
EXPLAIN ANALYZE SELECT id FROM al_scale_200k WHERE user_id = 7 ORDER BY created_at DESC LIMIT 20;
EXPLAIN ANALYZE SELECT id FROM al_scale_1m   WHERE user_id = 7 ORDER BY created_at DESC LIMIT 20;

SELECT '--- 6. 「串联同请求」（idx_request_id）' AS q;
EXPLAIN ANALYZE SELECT id FROM al_scale_200k WHERE request_id = 'nope-0000';
EXPLAIN ANALYZE SELECT id FROM al_scale_1m   WHERE request_id = 'nope-0000';

SELECT '--- 7. 归档本身要用的扫描：按时间切老数据（DELETE … WHERE created_at < 边界）' AS q;
EXPLAIN ANALYZE SELECT COUNT(*) FROM al_scale_200k WHERE created_at < NOW() - INTERVAL 365 DAY;
EXPLAIN ANALYZE SELECT COUNT(*) FROM al_scale_1m   WHERE created_at < NOW() - INTERVAL 365 DAY;

-- ---------- 写侧：在 20 万 / 100 万行上各插 2000 行，看每条索引的维护代价 ----------
SET @t0 = NOW(6);
INSERT INTO al_scale_200k
  (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, request_id, created_at)
SELECT 1, 'bench', 171, 'ISSUE', 9999, 'UPDATE', '写侧计时', '127.0.0.1', 'bench', UUID(), NOW()
FROM al_digits a, al_digits b, al_digits c, al_digits d
LIMIT 2000;
SELECT '20 万行表插 2000 行耗时(ms)' AS 指标, TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 AS 数值;

SET @t0 = NOW(6);
INSERT INTO al_scale_1m
  (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, request_id, created_at)
SELECT 1, 'bench', 171, 'ISSUE', 9999, 'UPDATE', '写侧计时', '127.0.0.1', 'bench', UUID(), NOW()
FROM al_digits a, al_digits b, al_digits c, al_digits d
LIMIT 2000;
SELECT '100 万行表插 2000 行耗时(ms)' AS 指标, TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 AS 数值;

SELECT '=== 结论怎么读 ===' AS 说明;
SELECT '① 六条读查询里，只有"按时间扫老数据"会随行数线性涨（归档的目的就是让这条永远别涨）' AS ①
UNION ALL SELECT '② 其余五条都走索引，行数涨 5 倍、耗时不涨 5 倍 → 索引还没到拐点，先不必归档'
UNION ALL SELECT '③ 一旦最慢的那条（审计页默认翻页）p95 超过 100ms，再按 created_at < 12 个月前 归档'
UNION ALL SELECT '④ 归档脚本：tools/archive-activity-logs.sql（按月份分批删，带行数报告）';
