-- V30__issue_key_sequence_backfill_all_projects.sql
--
-- 为什么要有这个脚本（v2.22.14，BUG-178）：
--   V29 建了 issue_key_sequences，但只给「已经有工作项的项目」回了填
--   （回填值 = 该项目已用掉的最后一个号）。当时够用：没工作项的项目第一次取号时
--   靠 `INSERT ... ON DUPLICATE KEY UPDATE` 顺手把行建出来。
--
--   并发压测把这个「顺手」打回了原形（探针 e2e/perf-concurrent.mjs）：
--   20 个请求同时在一个**还没有序列行**的项目里建卡，20 条 INSERT 挤在同一个「还不存在的
--   唯一键」上，InnoDB 的间隙锁互等成死锁/锁等待，实测只有 9/20 成功，其余全是 409。
--   （行建出来之后就没事了：那时是纯行级 UPDATE，天然串行。）
--
--   所以策略变成「**行必须在并发开始之前就存在**」，由三处保证：
--     1. 这个迁移：升级时把所有已存在的项目都补齐（含没有工作项的）；
--     2. 建项目时：ProjectService 调 issueMapper.initIssueSeq（应用路径，新项目一出生就有行；
--        e2e 的 seed-fresh-db.mjs 也是走接口建项目，所以同样覆盖）；
--     3. SQL 直接灌数据的场景（tools/seed-load.sql 的压测数据）自己补一行——它绕过了应用。
--   兜底还有一层：IssueController 的建卡用 ConcurrentWriteRetry 在事务外重试，
--   万一还是撞上（例如有人用 SQL 新插了项目又立刻并发建卡），第二轮通常就过。
--
--   next_seq 的语义是「已经用掉的最后一个号」（0 = 一个都没用），
--   所以这里对已有工作项的项目取 MAX(序号)、对空项目取 0，和 V29 的口径完全一致。
--
--   写法故意不用 `ON DUPLICATE KEY UPDATE … VALUES(next_seq)`：那个写法在 MySQL 8.0.20 起
--   已标为废弃（每次启动都刷一条 deprecation 警告），而新的行别名写法 MariaDB 又不支持。
--   这里拆成「先插入缺的、再把已有的往大里推」两条语句，两边都能跑，重复执行也不倒退。
--
--   第一条语句顺手把 prefix 的排序规则对齐成 utf8mb4_unicode_ci：V29 建表时没写 COLLATE，
--   于是它跟着库默认成了 utf8mb4_0900_ai_ci，而 projects.key / issues.issue_key 是
--   utf8mb4_unicode_ci（V0 建的）。第一版 V30 就是在这里红的：
--     Illegal mix of collations (utf8mb4_unicode_ci,IMPLICIT) and (utf8mb4_0900_ai_ci,IMPLICIT)
--   两个字符串列做等值比较/拼接时排序规则必须一致，否则连迁移都跑不过去。

ALTER TABLE `issue_key_sequences`
    MODIFY COLUMN `prefix` VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci
    NOT NULL COMMENT '编号前缀（项目 key + 连字符）';

INSERT IGNORE INTO issue_key_sequences (project_id, prefix, next_seq)
SELECT p.id,
       CONCAT(p.`key`, '-'),
       COALESCE((
         SELECT MAX(CAST(SUBSTRING(i.issue_key, CHAR_LENGTH(CONCAT(p.`key`, '-')) + 1) AS UNSIGNED))
         FROM issues i
         WHERE i.project_id = p.id
           AND i.issue_key LIKE CONCAT(p.`key`, '-%')
       ), 0)
FROM projects p
WHERE p.deleted = 0;

UPDATE issue_key_sequences s
JOIN (
  SELECT p.id AS project_id,
         CONCAT(p.`key`, '-') AS prefix,
         COALESCE((
           SELECT MAX(CAST(SUBSTRING(i.issue_key, CHAR_LENGTH(CONCAT(p.`key`, '-')) + 1) AS UNSIGNED))
           FROM issues i
           WHERE i.project_id = p.id
             AND i.issue_key LIKE CONCAT(p.`key`, '-%')
         ), 0) AS mx
  FROM projects p
  WHERE p.deleted = 0
) x ON x.project_id = s.project_id AND x.prefix = s.prefix
SET s.next_seq = GREATEST(s.next_seq, x.mx)
WHERE s.next_seq < x.mx;
