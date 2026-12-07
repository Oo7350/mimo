-- tools/bench-audit-project-index.sql —— (project_id, created_at) 到底该不该建（v2.22.19）
--
-- 计划书里挂了很久的一条：V27 之后六条读查询都被索引压平，只剩"按项目筛审计"还在 38.7ms，
-- 当时没建索引，理由是"要再量一次"。这就是那一次量——而且量出来的第一件事是：
-- **那个 38.7ms 的形状不是审计页真正跑的那条 SQL。**
--   `GET /api/audit-logs` 只按 created_at 排序，**没有 projectId 参数**（AuditLogController 里就是没有）；
--   真正会同时用到 project_id + created_at 的是工作台"最近动态"：
--   `WHERE project_id IN (…) ORDER BY created_at DESC LIMIT 10`（DashboardService）。
-- 所以下面两个形状都量：
--   A) 审计页真实形状：无过滤 + ORDER BY created_at DESC LIMIT 20
--   B) 工作台最近动态：project_id IN (5 个) + ORDER BY created_at DESC LIMIT 10
--
-- 前提：先跑 tools/bench-activity-scale.sql 造出 al_scale_1m（100 万行）。
-- ⚠ 第一版量尺出过错：`bench-activity-scale.sql` 造出来的 100 万行**全挂在同一个 project_id 上**
--   （实测 1002000/1002000），"按项目过滤"于是等于不过滤。这里先摊成 20 个项目再量。
--
-- 跑法：mysql -umimo -p mimo < tools/bench-audit-project-index.sql

SELECT '===== 0. 摊成 20 个项目 =====' AS 说明;
UPDATE al_scale_1m SET project_id = 1 + (id % 20);
SELECT project_id, COUNT(*) AS c FROM al_scale_1m GROUP BY project_id ORDER BY project_id LIMIT 5;

SELECT '===== 1. 回到线上那 5 条索引（去掉候选索引） =====' AS 说明;
ALTER TABLE al_scale_1m DROP INDEX idx_project_time;

SELECT '===== 2A. 前测：审计页真实形状（无 project 过滤） =====' AS 说明;
EXPLAIN ANALYZE
SELECT id, action, target_type, target_id, user_id, created_at
FROM al_scale_1m ORDER BY created_at DESC LIMIT 20;

SELECT '===== 2B. 前测：工作台最近动态（project_id IN 5 个） =====' AS 说明;
EXPLAIN ANALYZE
SELECT id, action, target_type, target_id, user_id, created_at
FROM al_scale_1m WHERE project_id IN (1,2,3,4,5) ORDER BY created_at DESC LIMIT 10;

SELECT '===== 2C. 前测：单项目筛（也就是计划书里那个 38.7ms） =====' AS 说明;
EXPLAIN ANALYZE
SELECT id, action, target_type, target_id, user_id, created_at
FROM al_scale_1m WHERE project_id = 7 ORDER BY created_at DESC LIMIT 20;

SELECT '===== 3. 加 (project_id, created_at) =====' AS 说明;
ALTER TABLE al_scale_1m ADD INDEX idx_project_time (project_id, created_at);

SELECT '===== 4A. 后测：审计页真实形状 =====' AS 说明;
EXPLAIN ANALYZE
SELECT id, action, target_type, target_id, user_id, created_at
FROM al_scale_1m ORDER BY created_at DESC LIMIT 20;

SELECT '===== 4B. 后测：工作台最近动态 =====' AS 说明;
EXPLAIN ANALYZE
SELECT id, action, target_type, target_id, user_id, created_at
FROM al_scale_1m WHERE project_id IN (1,2,3,4,5) ORDER BY created_at DESC LIMIT 10;

SELECT '===== 4C. 后测：单项目筛 =====' AS 说明;
EXPLAIN ANALYZE
SELECT id, action, target_type, target_id, user_id, created_at
FROM al_scale_1m WHERE project_id = 7 ORDER BY created_at DESC LIMIT 20;
