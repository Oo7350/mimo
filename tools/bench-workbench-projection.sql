-- ============================================================================
-- bench-workbench-projection.sql —— 工作台三个 loader「整行 vs 投影」的字节尺子
--
-- 背景（v2.22.19 ⑥ 之后留下的一条欠账）：
--   `WorkbenchService.loadProjects / loadSprints / loadIssues` 仍是 `selectBatchIds`（整行）。
--   `issues` 表有 38 列，其中 5 个 TEXT：description / steps_to_repro / expected_result /
--   actual_result / acceptance_criteria(JSON)。而这三处的**消费方只用到极少数几列**：
--     loadIssues  → id / issue_key / title / project_id  （待审批、待验收、被打回的展示）
--     loadProjects→ id / name                            （拼「项目名」）
--     loadSprints → id / name                            （拼「迭代名」）
--   问题不是"慢"，是"没必要把几 KB 的正文读进内存"。
--
-- 尺子怎么用（两步，一起看才有意义）：
--   1) 这张脚本量**每行的字节差**（整行 vs 投影）——在本机用一份"像真的一样宽"的影子表，
--      因为演示库里的工作项描述只有 26 字（`SELECT AVG(CHAR_LENGTH(description))` = 26，
--      最大 49），拿它量出来的差会小到失真。这是一贯的"尺子别撒谎"。
--   2) 再量**一次请求会取多少行**（`loadIssues` 的取数口径是"我名下几条待办审批/验收"，
--      是业务限定的，不是全表）。两个数乘起来才是这处浪费的真实量级。
--
-- 跑法（输出字节由 shell 数，脚本只负责造数据与给出两条形状）：
--   set MYSQL_PWD=*** & mysql -umimo mimo < tools/bench-workbench-projection.sql
--   然后分别：
--     mysql -umimo mimo -e "SELECT * FROM tmp_issue_proj" | wc -c                 # 整行
--     mysql -umimo mimo -e "SELECT id, issue_key, title, project_id FROM tmp_issue_proj" | wc -c
--   （PowerShell 用 ($out -join "`n").Length 数字节。）
--
-- 影子表可重复执行，跑完自己收掉：DROP TABLE tmp_issue_proj;
-- ============================================================================

SET SESSION cte_max_recursion_depth = 5000;

DROP TABLE IF EXISTS tmp_issue_proj;
CREATE TABLE tmp_issue_proj LIKE issues;

-- 2000 行、"宽"得像真工作项：描述 800 字、复现步骤 400、期望/实际 300、角色 25 字（列宽只 50）、
-- 验收标准 3 条 JSON、角色/目标/价值各 120。都刻意取整，方便核对。
INSERT INTO tmp_issue_proj
  (id, project_id, column_id, issue_key, title, description, type, priority, status,
   reporter_id, assignee_id, sort_order, story_points,
   steps_to_repro, user_role, user_goal, business_value, acceptance_criteria,
   environment, expected_result, actual_result,
   created_at, updated_at, deleted)
WITH RECURSIVE seq AS (SELECT 1 AS n UNION ALL SELECT n + 1 FROM seq WHERE n < 2000)
SELECT
  n,
  1 + (n % 20),
  1 + (n % 5),
  CONCAT('BENCH-', n),
  CONCAT('压测工作项 ', n, '：一个标题大约四十个字的长度，用来占位'),
  REPEAT('描述', 400),
  ELT(1 + (n % 4), 'TASK', 'STORY', 'BUG', 'SUBTASK'),
  ELT(1 + (n % 4), 'LOW', 'MEDIUM', 'HIGH', 'HIGHEST'),
  ELT(1 + (n % 3), 'TODO', 'IN_PROGRESS', 'DONE'),
  2, 3, n, 1 + (n % 13),
  REPEAT('复现', 200),
  REPEAT('角', 25), REPEAT('目', 120), REPEAT('值', 120),
  JSON_ARRAY('验收一：能跑通', '验收二：有回归', '验收三：文档写了'),
  'Chrome 120 / Windows 11 / 本地 MySQL 8',
  REPEAT('期望', 150), REPEAT('实际', 150),
  NOW(), NOW(), 0
FROM seq;

SELECT '影子表就绪' AS 状态, COUNT(*) AS 行数,
       ROUND(AVG(CHAR_LENGTH(description))) AS 描述均长,
       ROUND(AVG(CHAR_LENGTH(COALESCE(steps_to_repro,'')))) AS 复现均长
FROM tmp_issue_proj;

-- 形状 A / B 两条查询**不放在本脚本里**：它们会吐出 2000 行正文，把屏幕和日志淹了。
-- 量法是在 shell 里数输出字节（同一台机器、同一个客户端，比较才成立）：
--   A（整行）  SELECT * FROM tmp_issue_proj
--   B（投影）  SELECT id, issue_key, title, project_id FROM tmp_issue_proj
-- 见文件头部的两条 mysql 命令 / PowerShell 的 ( -join "
").Length。

-- ---------------------------------------------------------------------------
-- 第三步（量"一次请求取多少行"）：直接查库，不需要造数据
--   ① loadIssues 的取数上限 = 我名下的待审批 + 待验收 + 被打回（业务限定）
--   ② loadProjects 的取数上限 = 我参与的团队项目数
--   ③ loadSprints 的取数上限 = 上面那批工作项涉及的去重迭代数
-- ---------------------------------------------------------------------------
SELECT '待我处理（loadIssues 的行数上限）' AS 口径,
       (SELECT COUNT(DISTINCT issue_id) FROM issue_change_requests WHERE status = 'PENDING')
     + (SELECT COUNT(DISTINCT issue_id) FROM issue_reviews WHERE status = 'PENDING') AS 行数;
SELECT '项目数 / 迭代数' AS 口径,
       (SELECT COUNT(*) FROM projects WHERE deleted = 0) AS 项目数,
       (SELECT COUNT(DISTINCT sprint_id) FROM issues WHERE sprint_id IS NOT NULL AND deleted = 0) AS 迭代数;
