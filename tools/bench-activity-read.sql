-- tools/bench-activity-read.sql —— 删索引之后的读侧对照（v2.22.9）
--
-- 为什么单独一个：写侧的差距是"省多少毫秒"，读侧的差距是"会不会把某个页面打慢"。
-- 后者更贵——V25 那条 migration 里就吃过一次"看着该建就建"的亏，这次反过来也不能拍脑袋删。
--
-- 跑法：先跑 tools/bench-activity-index.sql（它建好 tmp_al_bench_a/b/c），再跑这个。
--   mysql -umimo -pmimo123 mimo < tools/bench-activity-read.sql

SELECT 'A=6 索引 / B=无 idx_project / C=B 再去 idx_request_id' AS 说明;

-- 1) 审计页默认视图：ORDER BY created_at DESC LIMIT 20
SELECT '--- 1. 审计页默认（按时间倒序翻第一页）' AS q;
EXPLAIN ANALYZE SELECT id FROM tmp_al_bench_a ORDER BY created_at DESC LIMIT 20;
EXPLAIN ANALYZE SELECT id FROM tmp_al_bench_b ORDER BY created_at DESC LIMIT 20;

-- 2) 只按项目过滤（idx_project 唯一可能独有的场景）
SELECT '--- 2. 只按项目过滤' AS q;
EXPLAIN ANALYZE SELECT COUNT(*) FROM tmp_al_bench_a WHERE project_id = 1;
EXPLAIN ANALYZE SELECT COUNT(*) FROM tmp_al_bench_b WHERE project_id = 1;
EXPLAIN ANALYZE SELECT id FROM tmp_al_bench_a WHERE project_id = 1 ORDER BY created_at DESC LIMIT 20;
EXPLAIN ANALYZE SELECT id FROM tmp_al_bench_b WHERE project_id = 1 ORDER BY created_at DESC LIMIT 20;

-- 3) 工作台趋势（复合索引的正主）
SELECT '--- 3. 趋势聚合（project_id + action + 时间窗）' AS q;
EXPLAIN ANALYZE SELECT DATE(created_at) d, COUNT(*) c FROM tmp_al_bench_a
  WHERE action = 'UPDATE' AND created_at >= NOW() - INTERVAL 7 DAY AND project_id IN (1,2,3) GROUP BY DATE(created_at);
EXPLAIN ANALYZE SELECT DATE(created_at) d, COUNT(*) c FROM tmp_al_bench_b
  WHERE action = 'UPDATE' AND created_at >= NOW() - INTERVAL 7 DAY AND project_id IN (1,2,3) GROUP BY DATE(created_at);

-- 4) 任务详情「历史动态」：target_type + target_id
SELECT '--- 4. 按对象查历史动态' AS q;
EXPLAIN ANALYZE SELECT id FROM tmp_al_bench_a WHERE target_type = 'ISSUE' AND target_id = 42 ORDER BY created_at DESC LIMIT 50;
EXPLAIN ANALYZE SELECT id FROM tmp_al_bench_b WHERE target_type = 'ISSUE' AND target_id = 42 ORDER BY created_at DESC LIMIT 50;

-- 5) 审计页按操作人过滤
SELECT '--- 5. 审计页按操作人过滤' AS q;
EXPLAIN ANALYZE SELECT id FROM tmp_al_bench_a WHERE user_id = 7 ORDER BY created_at DESC LIMIT 20;
EXPLAIN ANALYZE SELECT id FROM tmp_al_bench_b WHERE user_id = 7 ORDER BY created_at DESC LIMIT 20;

-- 6) 「串联同请求」筛选（idx_request_id 的唯一服务对象）
SELECT '--- 6. 串联同请求（idx_request_id）' AS q;
EXPLAIN ANALYZE SELECT id FROM tmp_al_bench_a WHERE request_id = 'req-12345';
EXPLAIN ANALYZE SELECT id FROM tmp_al_bench_c WHERE request_id = 'req-12345';
