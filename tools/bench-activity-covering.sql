-- 假设验证：把两个单列/窄复合索引换成"带 created_at 的覆盖索引"，看那两条最慢的查询掉多少。
-- 只动影子表 al_scale_200k / al_scale_1m（tools/bench-activity-scale.sql 建的）。

SELECT '=== 改前 ===' AS 说明;
EXPLAIN ANALYZE SELECT id FROM al_scale_200k WHERE target_type = 'ISSUE' AND target_id = 3123 ORDER BY created_at DESC LIMIT 50;
EXPLAIN ANALYZE SELECT id FROM al_scale_200k WHERE user_id = 7 ORDER BY created_at DESC LIMIT 20;
EXPLAIN ANALYZE SELECT id FROM al_scale_1m   WHERE target_type = 'ISSUE' AND target_id = 3123 ORDER BY created_at DESC LIMIT 50;
EXPLAIN ANALYZE SELECT id FROM al_scale_1m   WHERE user_id = 7 ORDER BY created_at DESC LIMIT 20;

-- 两条索引都换成"最后一列是 created_at"的形式：
--   idx_target (target_type, target_id)        → (target_type, target_id, created_at)
--   idx_user   (user_id)                       → (user_id, created_at)
-- 这样 ORDER BY created_at DESC 能直接顺着索引走，不用回表、不用 filesort。
ALTER TABLE al_scale_200k DROP INDEX idx_target, ADD INDEX idx_target (target_type, target_id, created_at);
ALTER TABLE al_scale_200k DROP INDEX idx_user,   ADD INDEX idx_user   (user_id, created_at);
ALTER TABLE al_scale_1m   DROP INDEX idx_target, ADD INDEX idx_target (target_type, target_id, created_at);
ALTER TABLE al_scale_1m   DROP INDEX idx_user,   ADD INDEX idx_user   (user_id, created_at);

SELECT '=== 改后 ===' AS 说明;
EXPLAIN ANALYZE SELECT id FROM al_scale_200k WHERE target_type = 'ISSUE' AND target_id = 3123 ORDER BY created_at DESC LIMIT 50;
EXPLAIN ANALYZE SELECT id FROM al_scale_200k WHERE user_id = 7 ORDER BY created_at DESC LIMIT 20;
EXPLAIN ANALYZE SELECT id FROM al_scale_1m   WHERE target_type = 'ISSUE' AND target_id = 3123 ORDER BY created_at DESC LIMIT 50;
EXPLAIN ANALYZE SELECT id FROM al_scale_1m   WHERE user_id = 7 ORDER BY created_at DESC LIMIT 20;

-- 顺带确认：只按 user_id 过滤（老 idx_user 的服务对象）仍然走索引
SELECT '=== 只按 user_id 计数 ===' AS 说明;
EXPLAIN ANALYZE SELECT COUNT(*) FROM al_scale_1m WHERE user_id = 7;

-- 写侧代价：索引变宽了，插 2000 行的耗时有没有明显变化
SET @t0 = NOW(6);
INSERT INTO al_scale_200k
  (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, request_id, created_at)
SELECT 1, 'bench', 171, 'ISSUE', 9999, 'UPDATE', '写侧计时(改后)', '127.0.0.1', 'bench', UUID(), NOW()
FROM al_digits a, al_digits b, al_digits c, al_digits d
LIMIT 2000;
SELECT '改后 20 万行表插 2000 行耗时(ms)' AS 指标, TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 AS 数值;

SET @t0 = NOW(6);
INSERT INTO al_scale_1m
  (user_id, username, project_id, target_type, target_id, action, detail, ip_address, user_agent, request_id, created_at)
SELECT 1, 'bench', 171, 'ISSUE', 9999, 'UPDATE', '写侧计时(改后)', '127.0.0.1', 'bench', UUID(), NOW()
FROM al_digits a, al_digits b, al_digits c, al_digits d
LIMIT 2000;
SELECT '改后 100 万行表插 2000 行耗时(ms)' AS 指标, TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6)) / 1000 AS 数值;
