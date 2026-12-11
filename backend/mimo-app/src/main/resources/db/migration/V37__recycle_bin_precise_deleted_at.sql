-- v2.22.41 补：删除时间要精确到微秒，不能只到秒
--
-- 为什么：回收站恢复项目时，靠「同一个删除时间戳 + 同一个操作人」区分
-- "那次删除一起带走的卡"和"用户早先单独删掉的卡"。
-- 但 `deleted_at` 原本是 DATETIME（0 位小数）—— 探针里"删卡 → 删项目"是同一秒内的两个动作，
-- 两条记录的 `deleted_at` 完全一样，于是恢复项目时把用户单独删掉的那张卡也一起复活了
-- （实测 restoredIssues=2，应该是 1）。
--
-- 改成 DATETIME(6)：MySQL 保留微秒，两个不同的动作不可能撞在同一个微秒上。

ALTER TABLE `issues` MODIFY COLUMN `deleted_at` DATETIME(6) NULL DEFAULT NULL;
ALTER TABLE `projects` MODIFY COLUMN `deleted_at` DATETIME(6) NULL DEFAULT NULL;
ALTER TABLE `sprints` MODIFY COLUMN `deleted_at` DATETIME(6) NULL DEFAULT NULL;
