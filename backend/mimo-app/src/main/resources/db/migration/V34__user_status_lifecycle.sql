-- ============================================================
-- V34: 账号生命周期（v2.22.38）
--
-- 背景：`users` 只有 `deleted` 这一列，而且是 MyBatis-Plus 的逻辑删除 ——
-- 全库**没有任何接口**能把它置成 1。也就是说这套系统里"人"是没有下线的：
-- 离职了只能把他移出团队，账号还在、还能登录、还能出现在邀请成员的搜索结果里。
-- `e2e/cleanup-residue.sql` 开头那句"没有删除用户 API"就是这条欠账的现场。
--
-- 这一版补齐"停用 / 恢复 / 删除"三件事所需的数据：
--   status            停用是**可逆**的（请假、临时冻结），所以它和 deleted 必须分开；
--   disabled_at       什么时候停的（审计要能答"停了多久"）；
--   disabled_reason   为什么停（给当事人看的，不是内部备注）；
--   deleted_at        逻辑删除的时间（和 issues.deleted_at 一样，保留期从这一刻算）。
--
-- 语句故意不加 IF NOT EXISTS（MySQL 8 不认），已存在时由 MigrationRunner 当"跳过"。
-- 不加索引：`status` 只有两个值，区分度极低，加索引不如不加。
-- ============================================================

ALTER TABLE users
  ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
  COMMENT '账号状态：ACTIVE 正常 / DISABLED 已停用（可恢复）';

ALTER TABLE users
  ADD COLUMN disabled_at DATETIME DEFAULT NULL COMMENT '被停用的时间';

ALTER TABLE users
  ADD COLUMN disabled_reason VARCHAR(200) DEFAULT NULL COMMENT '停用原因（给当事人看的）';

ALTER TABLE users
  ADD COLUMN deleted_at DATETIME DEFAULT NULL COMMENT '逻辑删除时间：保留期从这一刻算';

-- 老数据都是"能登录的"：status 的 DEFAULT 已经覆盖，这条只是把 NULL 兜住（幂等）。
UPDATE users SET status = 'ACTIVE' WHERE status IS NULL OR status = '';
