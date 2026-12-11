-- v2.22.41：让"删除"变成可撤销的（回收站）
--
-- 实测出来的现状（删一个项目之后数库）：
--   projects.deleted = 1（软删） 但 board_columns = 0、sprints = 0、project_members = 0（**硬删了**）
--   issues.deleted = 1（软删）
-- 也就是说：就算今天补一个"恢复项目"的接口，恢复出来的是**一个没有列、没有迭代、没有成员的空项目**，
-- 卡还指着已经被物理删掉的列和迭代 —— 数据已经残缺，"恢复"只是把残骸复原。
--
-- 所以：
--   1) 项目/迭代/工作项三样改成**成套软删**，删的时候不再砍子表（看板列、成员、报告都留着）；
--   2) 记下**谁在什么时候**删的 —— 没有这两个字段，回收站连"这条是谁删的、还剩几天"都说不出来；
--   3) 迭代以前**根本没有墓碑**（硬删），这次补上。

ALTER TABLE `projects` ADD COLUMN `deleted_at` DATETIME NULL DEFAULT NULL;
ALTER TABLE `projects` ADD COLUMN `deleted_by` BIGINT NULL DEFAULT NULL;

-- issues 已有 deleted_at（V34 之前就有），这里补操作人
ALTER TABLE `issues` ADD COLUMN `deleted_by` BIGINT NULL DEFAULT NULL;

ALTER TABLE `sprints` ADD COLUMN `deleted` TINYINT NOT NULL DEFAULT 0;
ALTER TABLE `sprints` ADD COLUMN `deleted_at` DATETIME NULL DEFAULT NULL;
ALTER TABLE `sprints` ADD COLUMN `deleted_by` BIGINT NULL DEFAULT NULL;

-- 回收站按"删除时间倒序"翻页，三张表都建索引（模糊查询在应用层做，这里只服务排序+范围过滤）
CREATE INDEX `idx_projects_deleted_at` ON `projects` (`deleted`, `deleted_at`);
CREATE INDEX `idx_issues_deleted_at` ON `issues` (`deleted`, `deleted_at`);
CREATE INDEX `idx_sprints_deleted_at` ON `sprints` (`deleted`, `deleted_at`);
