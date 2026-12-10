-- ============================================================
-- V33: 「项目成员」成为访问控制的唯一口径（v2.22.37）
--
-- 背景：这套系统里"能不能进这个项目"一直看的是 `team_members`，而
-- `project_members` 只有首页统计、仪表盘在用 —— 两套口径并存。
-- v2.22.35 补上「移除项目成员」之后问题就露出来了：
-- **移除这个动作不产生任何实际效果**，被移除的人照样能进项目、照样能被指派。
--
-- 这一轮把口径收到 `project_members`（加上"系统管理员 / 项目负责人 / 团队管理员"
-- 这三个必须能管的人）。切换口径前必须先把数据补齐，否则历史项目里
-- "在团队、但不在成员表"的人会被挡在门外 —— 那不是修 bug，那是制造事故。
--
-- 回填方向：**团队里的每个人都进项目**（和 `projects.create` / `teams.invite`
-- 一直以来的行为一致，是"补齐"而不是"新规则"）。
-- 两条语句都幂等：`INSERT IGNORE` 靠 `uk_project_user` 唯一键去重，
-- UPDATE 只在角色不是管理员时才写。
-- ============================================================

INSERT IGNORE INTO project_members (project_id, user_id, role, joined_at)
SELECT p.id, tm.user_id, 'ROLE_MEMBER', NOW()
FROM projects p
JOIN team_members tm ON tm.team_id = p.team_id;

-- 项目负责人在成员表里一律是项目管理员（否则"负责人管不了自己的成员"这种情况会出现）
UPDATE project_members pm
JOIN projects p ON p.id = pm.project_id
SET pm.role = 'ROLE_ADMIN'
WHERE p.owner_id = pm.user_id
  AND pm.role <> 'ROLE_ADMIN';
