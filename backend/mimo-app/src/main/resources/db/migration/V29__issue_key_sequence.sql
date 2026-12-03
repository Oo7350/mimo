-- V29: 任务编号改成「序列表取号」，不再 MAX+1（v2.22.14，BUG-173/174）
--
-- 背景（v2.22.14 的并发探针实测，20 并发同一项目建卡）：
--   20 个请求里只有 7 个成功，13 个是 500「服务器内部错误」；
--   后端日志里同时有两种根因：
--     - Duplicate entry 'LOAD1-105' for key 'issues.uk_issue_key'（撞号）
--     - Deadlock found when trying to get lock（MySQLTransactionRollbackException）
--   死锁为什么会发生在"插一行"上：MAX+1 让**同一瞬间的所有请求算出同一个候选号**，
--   同时往 uk_issue_key 这一个唯一键上插，重复键检查要拿同一段间隙锁，互相等成环，
--   InnoDB 挑一个牺牲 → DeadlockLoserDataAccessException。
--   而分配器只 catch 了 DataIntegrityViolationException（重复键），
--   死锁属于 ConcurrencyFailureException，漏到全局异常处理器 → 500。
--
-- 做法：把"取号"从「读最大值」换成「对一行做原子自增」，每个请求拿到的一定是不同的号，
-- 也就不再有一群人往同一个唯一键上插：
--   INSERT ... VALUES (..., LAST_INSERT_ID(1))
--     ON DUPLICATE KEY UPDATE next_seq = LAST_INSERT_ID(next_seq + 1)
--   然后 SELECT LAST_INSERT_ID() 取本次的号。
--   行锁是"对同一行的串行"，没有间隙锁互等，也不依赖重试。
--
-- next_seq 的语义：**已经用掉的最后一个号**（0 表示一个都还没用）。
-- 所以迁移里回填 MAX(序号)，下一次取号拿到的就是 MAX+1 —— 与升级前的编号完全接上，
-- 老项目不会跳号、不会重号。软删除的行也要算进去，因为 uk_issue_key 仍然占着那些键。
--
-- 前缀按「项目 key + -」存（和 IssueKeyAllocator 的 prefix 一致）：
-- 项目改 key 之后是一段新前缀，新前缀从 1 开始，行为和升级前一致。
CREATE TABLE IF NOT EXISTS `issue_key_sequences` (
    `project_id` BIGINT       NOT NULL COMMENT '项目 id',
    `prefix`     VARCHAR(64)  NOT NULL COMMENT '编号前缀（项目 key + 连字符）',
    `next_seq`   INT          NOT NULL DEFAULT 0 COMMENT '已经用掉的最后一个序号（0=还没用过）',
    `updated_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`project_id`, `prefix`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT '任务编号序列：并发取号不再靠 MAX+1';

-- 回填：每个 (项目, 前缀) 取现存的最后一个序号。
-- 用 INSERT IGNORE：重复执行时行已存在就跳过，等于"保留已有的（更大的）值"，语义和原来的
-- `ON DUPLICATE KEY UPDATE next_seq = GREATEST(...)` 一致；但避开了 `VALUES(next_seq)` 这个
-- MySQL 8.0.20 起已废弃的写法（迁移每次启动都跑，留着它每次都会刷一条 deprecation 警告）。
INSERT IGNORE INTO `issue_key_sequences` (`project_id`, `prefix`, `next_seq`)
SELECT project_id,
       CONCAT(SUBSTRING_INDEX(issue_key, '-', 1), '-')                      AS prefix,
       MAX(CAST(SUBSTRING_INDEX(issue_key, '-', -1) AS UNSIGNED))           AS last_seq
FROM `issues`
WHERE issue_key IS NOT NULL
  AND issue_key LIKE '%-%'
GROUP BY project_id, CONCAT(SUBSTRING_INDEX(issue_key, '-', 1), '-');
