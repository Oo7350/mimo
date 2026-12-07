-- ============================================================
-- V2: Issue Type Specialization
-- 为 STORY/TASK/BUG 三种类型增加专属字段
--
-- ⚠ MySQL 8 不支持 `ALTER TABLE ... ADD COLUMN`（那是 MariaDB 的方言），
-- 所以这两条语句在 MySQL 上**每次启动都失败**，而 MigrationRunner 只把"duplicate"当跳过、
-- 其余算失败 —— 日志里长期挂着 `V2 语句统计: ok=0 skipped=0 failed=2`，
-- 收尾却照样说"全部迁移完成"（BUG-154）。
-- 现在去掉 IF NOT EXISTS：列/索引已存在时 MySQL 抛 Duplicate column / Duplicate key name，
-- 正好落进 runner 的"跳过"分支，幂等性由 runner 统一兜（它本来就是为这件事写的）。
-- ============================================================

ALTER TABLE issues
  ADD COLUMN user_role VARCHAR(50) DEFAULT NULL COMMENT 'STORY专属: 用户角色(作为...)',
  ADD COLUMN user_goal VARCHAR(500) DEFAULT NULL COMMENT 'STORY专属: 目标功能(我希望...)',
  ADD COLUMN business_value VARCHAR(500) DEFAULT NULL COMMENT 'STORY专属: 业务价值(以便...)',
  ADD COLUMN acceptance_criteria JSON DEFAULT NULL COMMENT 'STORY专属: 验收标准列表',
  ADD COLUMN environment VARCHAR(500) DEFAULT NULL COMMENT 'BUG专属: 环境信息',
  ADD COLUMN expected_result TEXT DEFAULT NULL COMMENT 'BUG专属: 期望结果',
  ADD COLUMN actual_result TEXT DEFAULT NULL COMMENT 'BUG专属: 实际结果',
  ADD COLUMN found_version VARCHAR(50) DEFAULT NULL COMMENT 'BUG专属: 发现版本',
  ADD COLUMN fixed_version VARCHAR(50) DEFAULT NULL COMMENT 'BUG专属: 修复版本',
  ADD COLUMN parent_id BIGINT DEFAULT NULL COMMENT 'STORY对TASK的父子关系',
  ADD COLUMN epic VARCHAR(100) DEFAULT NULL COMMENT 'STORY专属: 所属史诗',
  ADD COLUMN bug_status VARCHAR(20) DEFAULT NULL COMMENT 'BUG专属状态: NEW/CONFIRMED/IN_PROGRESS/RESOLVED/VERIFIED/CLOSED/REOPENED';

ALTER TABLE issues
  ADD INDEX idx_parent (parent_id),
  ADD INDEX idx_epic (epic),
  ADD INDEX idx_bug_status (bug_status);
