-- tools/purge-soft-deleted.sql —— 逻辑删除的工作项什么时候可以物理清掉（v2.22.19）
--
-- 背景（要先说清语义，否则这个脚本就是在"悄悄删数据"）：
--   `DELETE /api/issues/{id}` 是**逻辑删除**：父行 `issues.deleted=1` 留着，
--   而评论 / 附件 / 标签 / 版本 / 变更申请 / 验收轮次 / 通知**当场就物理删了**，
--   子任务的 parent_id 也被置空。也就是说——**内容已经没了，留着的那张行只是墓碑**：
--   界面上没有任何"恢复"入口，恢复回来也只剩一个空壳。
--
--   所以这里的口径是「删了就没了」：墓碑不留永久，过了保留期就物理清掉。
--   保留期的意义只有一个：出问题时还有 30 天时间用 SQL 捞回**主行信息**（编号/标题/描述）。
--
-- 跑法（两段，先看后删；默认 30 天）：
--   -- 1) 先看：会删哪些、多少条
--   mysql -umimo -p mimo < tools/purge-soft-deleted.sql
--   -- 2) 真要删：把文件末尾那段注释打开再跑（或直接在 -e 里执行那两条 DELETE）
--
-- 为什么按 `deleted_at` 而不是 `updated_at`：MyBatis-Plus 的逻辑删除不碰 `updated_at`，
-- 拿它当删除时间会把"很久没改过、昨天才删"的卡算成"很久以前删的"（迁移 V32 加的列就是为这件事）。

-- ---------- 1. 现状：墓碑的年龄分布 ----------
SELECT '--- 墓碑的年龄分布（deleted=1）' AS 说明;
SELECT
  CASE
    WHEN deleted_at IS NULL THEN '不知道什么时候删的（V32 之前删的）'
    WHEN deleted_at >= NOW() - INTERVAL 7 DAY  THEN '7 天内'
    WHEN deleted_at >= NOW() - INTERVAL 30 DAY THEN '8~30 天'
    WHEN deleted_at >= NOW() - INTERVAL 90 DAY THEN '31~90 天'
    ELSE '90 天以上'
  END AS 年龄,
  COUNT(*) AS 条数
FROM issues
WHERE deleted=1
GROUP BY 年龄
ORDER BY 条数 DESC;

-- ---------- 2. 受影响的子表（按理说都应该是 0：删除时就物理清了） ----------
SELECT '--- 墓碑还挂着多少子数据（正常应全是 0）' AS 说明;
SELECT 'comments' AS 表, COUNT(*) AS 行数 FROM comments c JOIN issues i ON i.id=c.issue_id WHERE i.deleted=1
UNION ALL SELECT 'attachments', COUNT(*) FROM attachments a JOIN issues i ON i.id=a.issue_id WHERE i.deleted=1
UNION ALL SELECT 'work_logs',   COUNT(*) FROM work_logs w   JOIN issues i ON i.id=w.issue_id WHERE i.deleted=1
UNION ALL SELECT 'issue_labels',COUNT(*) FROM issue_labels l JOIN issues i ON i.id=l.issue_id WHERE i.deleted=1;

-- ---------- 3. 保留期到了的那批（先看清单） ----------
SELECT '--- 超过 30 天、可以物理清掉的墓碑（预览，最多 50 条）' AS 说明;
SELECT id, issue_key, title, deleted_at
FROM issues
WHERE deleted=1 AND deleted_at IS NOT NULL AND deleted_at < NOW() - INTERVAL 30 DAY
ORDER BY deleted_at
LIMIT 50;

SELECT '--- 上面这批一共多少条' AS 说明;
SELECT COUNT(*) AS 可以清理
FROM issues
WHERE deleted=1 AND deleted_at IS NOT NULL AND deleted_at < NOW() - INTERVAL 30 DAY;

SELECT '--- 不知道删除时间的老墓碑（V32 之前删的）' AS 说明;
SELECT COUNT(*) AS 无时间戳 FROM issues WHERE deleted=1 AND deleted_at IS NULL;

-- ---------- 4. 真要删的时候（默认注释掉，避免"跑一下文档顺手清了数据"） ----------
-- 先确认第 3 段的两行数字，再执行：
--
-- DELETE FROM issues
--  WHERE deleted=1 AND deleted_at IS NOT NULL AND deleted_at < NOW() - INTERVAL 30 DAY;
--
-- 无时间戳的老墓碑单独处理（人工核对过再删）：
-- DELETE FROM issues WHERE deleted=1 AND deleted_at IS NULL;
