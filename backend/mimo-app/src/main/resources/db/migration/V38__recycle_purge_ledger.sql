-- v2.22.42：保留期策略 + 自动清理的台账
--
-- 为什么要有这张表：v2.22.41 的回收站只在界面上写"还剩 N 天"，**到期不清理**（也没法清理）。
-- 要做"到期自动清理"，最先要能回答的不是"删没删"，而是这三件事：
--   ① 删之前**通知过**谁（没有通知过的删除，用户会觉得东西凭空没了）；
--   ② 每一条是什么时候、以什么理由（保留期到期 / 管理员手动）、删掉了多少行；
--   ③ 同一条**只清一次**（唯一键 uk_target 就是干这个的，防止并发/重跑清两遍）。
--
-- 所以这张表既是台账也是幂等锁：`noticed_at` 用来去重"提醒"，`purged_at` 用来去重"清理"。

CREATE TABLE IF NOT EXISTS `recycle_purge_ledger` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `target_type` VARCHAR(16) NOT NULL COMMENT 'PROJECT / SPRINT / ISSUE',
  `target_id` BIGINT NOT NULL,
  `target_name` VARCHAR(255) NULL,
  `deleted_at` DATETIME(6) NULL COMMENT '墓碑时间（保留期从这一刻算）',
  -- 提醒（到期前 N 天发一次，只发一次）
  `noticed_at` DATETIME NULL,
  `notice_reason` VARCHAR(64) NULL,
  -- 清理（真删了才写）
  `purged_at` DATETIME NULL,
  `trigger_type` VARCHAR(8) NULL COMMENT 'AUTO（定时任务）/ MANUAL（人点的）',
  `removed_issues` INT NOT NULL DEFAULT 0,
  `removed_sprints` INT NOT NULL DEFAULT 0,
  `removed_columns` INT NOT NULL DEFAULT 0,
  `removed_members` INT NOT NULL DEFAULT 0,
  `removed_related` INT NOT NULL DEFAULT 0,
  `operator_id` BIGINT NULL COMMENT '手动清理时是谁；自动清理为空（= 系统）',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_target` (`target_type`, `target_id`),
  KEY `idx_purged_at` (`purged_at`),
  KEY `idx_noticed_at` (`noticed_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='回收站的保留期提醒与清理台账（v2.22.42）';
