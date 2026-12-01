-- tools/bench-activity-write-ab.sql —— 换覆盖索引的写侧代价（A/B 交替三轮，v2.22.9）
--
-- 为什么要交替：单次测量量到的是"缓冲池冷热 + 后台刷盘"，不是索引的代价
-- （BUG-132 第一次就是这么量错的）。两张表同结构、同数据量，交替插入、各跑三轮，
-- 三轮里的相对关系才说明问题。
--
-- 前置：先跑过 tools/bench-activity-scale.sql（它建了 al_digits）。
--   mysql -umimo -pmimo123 mimo < tools/bench-activity-write-ab.sql

DROP TABLE IF EXISTS al_w_narrow;
DROP TABLE IF EXISTS al_w_cover;
CREATE TABLE al_w_narrow LIKE activity_logs;
CREATE TABLE al_w_cover  LIKE activity_logs;
ALTER TABLE al_w_cover DROP INDEX idx_target, ADD INDEX idx_target (target_type, target_id, created_at);
ALTER TABLE al_w_cover DROP INDEX idx_user,   ADD INDEX idx_user   (user_id, created_at);

-- 先各灌 5 万行底噪，让两张表的索引都有一定高度（空表量写入没意义）
INSERT INTO al_w_narrow
  (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, request_id, created_at)
SELECT 1 + FLOOR(RAND() * 100), 'bench', 171, 'ISSUE', 3000 + FLOOR(RAND() * 500),
       ELT(1 + FLOOR(RAND() * 5), 'CREATE', 'UPDATE', 'MOVE', 'DELETE', 'REVIEW_SUBMIT'),
       '底噪', '127.0.0.1', 'bench', UUID(), NOW() - INTERVAL FLOOR(RAND() * 730 * 24 * 60) MINUTE
FROM al_digits a, al_digits b, al_digits c, al_digits d, al_digits e
LIMIT 50000;
INSERT INTO al_w_cover
  (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, request_id, created_at)
SELECT user_id, username, project_id, target_type, target_id, action, '底噪', ip_address, user_agent, UUID(), created_at
FROM al_w_narrow;

SELECT '表' AS 表, COUNT(*) AS 行数 FROM al_w_narrow UNION ALL SELECT 'al_w_cover', COUNT(*) FROM al_w_cover;

-- 三轮交替
SET @t0 = NOW(6);
INSERT INTO al_w_narrow (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, request_id, created_at)
SELECT 1, 'bench', 171, 'ISSUE', 9999, 'UPDATE', 'AB-1', '127.0.0.1', 'bench', UUID(), NOW()
FROM al_digits a, al_digits b, al_digits c, al_digits d LIMIT 2000;
SELECT '第1轮 窄索引(ms)' AS 指标, TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 AS 数值;

SET @t0 = NOW(6);
INSERT INTO al_w_cover (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, request_id, created_at)
SELECT 1, 'bench', 171, 'ISSUE', 9999, 'UPDATE', 'AB-1', '127.0.0.1', 'bench', UUID(), NOW()
FROM al_digits a, al_digits b, al_digits c, al_digits d LIMIT 2000;
SELECT '第1轮 覆盖索引(ms)' AS 指标, TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 AS 数值;

SET @t0 = NOW(6);
INSERT INTO al_w_narrow (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, request_id, created_at)
SELECT 1, 'bench', 171, 'ISSUE', 9999, 'UPDATE', 'AB-2', '127.0.0.1', 'bench', UUID(), NOW()
FROM al_digits a, al_digits b, al_digits c, al_digits d LIMIT 2000;
SELECT '第2轮 窄索引(ms)' AS 指标, TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 AS 数值;

SET @t0 = NOW(6);
INSERT INTO al_w_cover (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, request_id, created_at)
SELECT 1, 'bench', 171, 'ISSUE', 9999, 'UPDATE', 'AB-2', '127.0.0.1', 'bench', UUID(), NOW()
FROM al_digits a, al_digits b, al_digits c, al_digits d LIMIT 2000;
SELECT '第2轮 覆盖索引(ms)' AS 指标, TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 AS 数值;

SET @t0 = NOW(6);
INSERT INTO al_w_narrow (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, request_id, created_at)
SELECT 1, 'bench', 171, 'ISSUE', 9999, 'UPDATE', 'AB-3', '127.0.0.1', 'bench', UUID(), NOW()
FROM al_digits a, al_digits b, al_digits c, al_digits d LIMIT 2000;
SELECT '第3轮 窄索引(ms)' AS 指标, TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 AS 数值;

SET @t0 = NOW(6);
INSERT INTO al_w_cover (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, request_id, created_at)
SELECT 1, 'bench', 171, 'ISSUE', 9999, 'UPDATE', 'AB-3', '127.0.0.1', 'bench', UUID(), NOW()
FROM al_digits a, al_digits b, al_digits c, al_digits d LIMIT 2000;
SELECT '第3轮 覆盖索引(ms)' AS 指标, TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 AS 数值;

-- 读侧（同样两张表、同样数据）：覆盖索引应该把"按对象查历史"和"按操作人筛选"压到 0.1ms 量级
SELECT '=== 读侧对照 ===' AS 说明;
EXPLAIN ANALYZE SELECT id FROM al_w_narrow WHERE target_type = 'ISSUE' AND target_id = 3123 ORDER BY created_at DESC LIMIT 50;
EXPLAIN ANALYZE SELECT id FROM al_w_cover  WHERE target_type = 'ISSUE' AND target_id = 3123 ORDER BY created_at DESC LIMIT 50;
EXPLAIN ANALYZE SELECT id FROM al_w_narrow WHERE user_id = 7 ORDER BY created_at DESC LIMIT 20;
EXPLAIN ANALYZE SELECT id FROM al_w_cover  WHERE user_id = 7 ORDER BY created_at DESC LIMIT 20;
