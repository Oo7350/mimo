-- 清掉 e2e/perf-write.mjs 写进去的压测数据（v2.22.9）
--
-- 为什么需要它：写探针里的「删除工作项」走的是 DELETE /issues/{id}，而那是**逻辑删除**
-- （issues.deleted = 1，行还在）。所以跑完一轮，表里会多出 20 行"看不见但还在"的工作项，
-- 下一次跑读探针时「全员任务流」这类全表统计就慢一截——v2.22.9 第一次对比读数时正是被这个
-- 骗了：以为少了一个索引把读打慢了，其实是自己留下的 70 行残骸（BUG-156）。
--
-- 口径：只删标题/描述里带 PERF-W- 前缀的东西，连带的评论、工时、标签、评审、变更申请、
-- 附件、活动日志一起按 issue_id 清掉。演示团队、演示项目、e2e 残留一律不碰。
--
-- 用法：mysql -u mimo -p mimo < tools/perf-cleanup-write.sql

CREATE TEMPORARY TABLE perf_issue_ids (id BIGINT PRIMARY KEY);
INSERT INTO perf_issue_ids (id)
SELECT id FROM issues WHERE title LIKE 'PERF-W-%';

-- 1. 挂在这些工作项上的子表
DELETE FROM comments WHERE issue_id IN (SELECT id FROM perf_issue_ids);
DELETE FROM work_logs WHERE issue_id IN (SELECT id FROM perf_issue_ids);
DELETE FROM issue_labels WHERE issue_id IN (SELECT id FROM perf_issue_ids);
DELETE FROM issue_reviews WHERE issue_id IN (SELECT id FROM perf_issue_ids);
DELETE FROM issue_change_requests WHERE issue_id IN (SELECT id FROM perf_issue_ids);
DELETE FROM attachments WHERE issue_id IN (SELECT id FROM perf_issue_ids);

-- 2. 活动日志：detail 里带前缀的那些（含被软删的工作项的日志）
DELETE FROM activity_logs WHERE detail LIKE '%PERF-W-%';

-- 3. 工作项本体（逻辑删除过的也要物理清掉，否则它继续参与全表统计）
DELETE FROM issues WHERE id IN (SELECT id FROM perf_issue_ids);

-- 4. 顺手报告一下"清了多少、还剩什么"，别让人靠猜
SELECT '清理后' AS scope,
       (SELECT COUNT(*) FROM issues WHERE title LIKE 'PERF-W-%') AS left_perf_issues,
       (SELECT COUNT(*) FROM issues WHERE deleted = 1) AS left_soft_deleted,
       (SELECT COUNT(*) FROM activity_logs WHERE detail LIKE '%PERF-W-%') AS left_perf_logs,
       (SELECT COUNT(*) FROM comments WHERE content LIKE 'PERF-W-%') AS left_perf_comments,
       (SELECT COUNT(*) FROM issues WHERE issue_key LIKE 'LOAD%') AS load_issues_kept,
       (SELECT COUNT(*) FROM issues WHERE deleted = 0) AS issues_visible;

DROP TEMPORARY TABLE perf_issue_ids;
