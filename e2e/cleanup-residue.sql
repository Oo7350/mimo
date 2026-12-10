-- e2e 残留清理（开发库专用，可重复执行）
--
-- 背景：e2e 用例会自己造数据。issue 级的用例大多删得干净，但注册出来的账号、
-- 它们建的团队/项目删不掉——删项目要走审批流程，脚本没有合适的"我来删自己刚建的东西"通道。
-- 跑多了开发库就会累积一堆 `probe-*` / `wiki-probe-*` / `chain*` 账号和「链路团队/项目」。
--
-- 用法（本地）：
--   mysql -umimo -pmimo123 mimo < e2e/cleanup-residue.sql
--
-- 只删带上面这些前缀/名字的用例数据，不碰 admin/zhangsan/lisi 和真实项目。
-- §10 会删 e2e/手工探针传的附件行（uploads/ 下的文件 SQL 删不掉，见那一节的说明）。
-- 生产库不要执行。

SET FOREIGN_KEY_CHECKS = 0;

-- ---------- 1. 定位要删的账号 ----------
DROP TABLE IF EXISTS tmp_users;
CREATE TABLE tmp_users (id BIGINT PRIMARY KEY);
INSERT INTO tmp_users
SELECT id FROM users
WHERE username LIKE 'probe-%'
   OR username LIKE 'wiki-probe-%'
   OR username LIKE 'chain%'
   -- v2.22.30：cross-team-guard.mjs 注册的「外人」统一 zz 前缀（zzguard…/zzplain…/zzdash…），
   -- 它没有删用户的接口，只能靠这里清（这就是计划书里「没有删除用户 API」那条欠账的现场）
   OR username LIKE 'zz%'
   OR username LIKE 'e2e-%';

-- ---------- 2. 它们建的项目 + 名字带「链路项目」的 ----------
DROP TABLE IF EXISTS tmp_projects;
CREATE TABLE tmp_projects (id BIGINT PRIMARY KEY);
INSERT INTO tmp_projects
SELECT id FROM projects
WHERE owner_id IN (SELECT id FROM tmp_users)
   OR name LIKE '链路项目%'
   OR name LIKE 'e2e项目%'
   -- v2.22.30：探针被塞进别处的靶子项目 / 外人自建项目
   OR name LIKE 'zz%'
   -- v2.22.1：各套用例自建的项目统一带 e2e 前缀（e2e空态项目… 等），
   -- 逻辑删除的行也要物理清掉，否则表里越积越多、看起来像"没残留"
   OR name LIKE 'e2e%';

-- ---------- 3. 要删的 issue ----------
DROP TABLE IF EXISTS tmp_issues;
CREATE TABLE tmp_issues (id BIGINT PRIMARY KEY);
INSERT INTO tmp_issues
SELECT id FROM issues
WHERE project_id IN (SELECT id FROM tmp_projects)
   OR reporter_id IN (SELECT id FROM tmp_users)
   OR assignee_id IN (SELECT id FROM tmp_users)
   OR title LIKE 'E2E任务%'
   OR title LIKE 'zz%'
   OR title LIKE '工作流用例%'
   OR title LIKE '全员流锚点%'   -- v2.22.30：admin-flow 在空库里自造的锚点卡（收尾会删，这里兜底）
   OR title LIKE '探针锚点%'     -- v2.22.30：probe-ui 打开详情抽屉前自造的锚点卡（同上）
   OR title LIKE '代提交验证%'   -- v2.22.30：同上，管理员代提交那条路自造的候选卡
   -- v2.22.31：新加的「普通成员主流程」自己造的两张卡（一张指派给自己、一张指派给 admin），
   -- 以及侦察"外人能不能删别人的卡"时造的那张靶子卡
   OR title LIKE '走查任务%'
   OR title LIKE '走查自建%'
   OR title LIKE '越权靶子%';

DELETE FROM comments WHERE issue_id IN (SELECT id FROM tmp_issues);
DELETE FROM work_logs WHERE issue_id IN (SELECT id FROM tmp_issues);
DELETE FROM issue_reviews WHERE issue_id IN (SELECT id FROM tmp_issues);
DELETE FROM issue_versions WHERE issue_id IN (SELECT id FROM tmp_issues);
DELETE FROM issue_labels WHERE issue_id IN (SELECT id FROM tmp_issues);
DELETE FROM issue_change_requests WHERE issue_id IN (SELECT id FROM tmp_issues);
DELETE FROM attachments WHERE issue_id IN (SELECT id FROM tmp_issues);
DELETE FROM issues WHERE id IN (SELECT id FROM tmp_issues);

-- ---------- 4. 项目级数据 ----------
DELETE FROM activity_logs WHERE project_id IN (SELECT id FROM tmp_projects);
DELETE FROM board_columns WHERE project_id IN (SELECT id FROM tmp_projects);
-- 燃尽快照按 sprint 挂，sprint 一删就成了孤儿（v2.19.5 补：先删快照再删 sprint）
DELETE FROM burndown_snapshots WHERE sprint_id IN (SELECT id FROM sprints WHERE project_id IN (SELECT id FROM tmp_projects));
DELETE FROM sprints WHERE project_id IN (SELECT id FROM tmp_projects);
DELETE FROM reports WHERE project_id IN (SELECT id FROM tmp_projects);
DELETE FROM project_members WHERE project_id IN (SELECT id FROM tmp_projects);
DELETE FROM wiki_pages WHERE project_id IN (SELECT id FROM tmp_projects);
DELETE FROM workflows WHERE project_id IN (SELECT id FROM tmp_projects);
DELETE FROM delivery_daily_snapshots WHERE project_id IN (SELECT id FROM tmp_projects);
DELETE FROM rag_documents WHERE project_id IN (SELECT id FROM tmp_projects);
DELETE FROM calendar_events WHERE project_id IN (SELECT id FROM tmp_projects);
DELETE FROM webhook_configs WHERE project_id IN (SELECT id FROM tmp_projects);
DELETE FROM approval_requests WHERE project_id IN (SELECT id FROM tmp_projects);
DELETE FROM projects WHERE id IN (SELECT id FROM tmp_projects);

-- ---------- 5. 它们建的团队 ----------
DROP TABLE IF EXISTS tmp_teams;
CREATE TABLE tmp_teams (id BIGINT PRIMARY KEY);
INSERT INTO tmp_teams
SELECT id FROM teams
WHERE owner_id IN (SELECT id FROM tmp_users)
   OR name LIKE '链路团队%'
   -- v2.22.30：跨团队写越权探针自建的「zz越权团队…/zz外人团队…/zz外人迭代团队…」
   OR name LIKE 'zz%'
   OR name LIKE 'e2e团队%';

DELETE FROM chat_messages WHERE team_id IN (SELECT id FROM tmp_teams);
DELETE FROM calendar_events WHERE team_id IN (SELECT id FROM tmp_teams);
DELETE FROM team_members WHERE team_id IN (SELECT id FROM tmp_teams);
DELETE FROM webhook_configs WHERE team_id IN (SELECT id FROM tmp_teams);
DELETE FROM approval_requests WHERE team_id IN (SELECT id FROM tmp_teams);
DELETE FROM teams WHERE id IN (SELECT id FROM tmp_teams);

-- ---------- 6. 账号自身 ----------
DELETE FROM project_members WHERE user_id IN (SELECT id FROM tmp_users);
DELETE FROM team_members WHERE user_id IN (SELECT id FROM tmp_users);
DELETE FROM comments WHERE user_id IN (SELECT id FROM tmp_users);
DELETE FROM chat_messages WHERE sender_id IN (SELECT id FROM tmp_users);
DELETE FROM work_logs WHERE user_id IN (SELECT id FROM tmp_users);
DELETE FROM activity_logs WHERE user_id IN (SELECT id FROM tmp_users);
DELETE FROM notifications WHERE user_id IN (SELECT id FROM tmp_users);
DELETE FROM reports WHERE user_id IN (SELECT id FROM tmp_users);
DELETE FROM calendar_events WHERE user_id IN (SELECT id FROM tmp_users);
DELETE FROM user_roles WHERE user_id IN (SELECT id FROM tmp_users);
DELETE FROM user_levels WHERE user_id IN (SELECT id FROM tmp_users);
DELETE FROM users WHERE id IN (SELECT id FROM tmp_users);

-- ---------- 7. 全局孤儿收尾（可反复执行） ----------
-- 以前这里只按 id 删，不看别人对它们的引用，于是留下三种孤儿：
--   ① notifications 指向已经被硬删的工作项（开发库里积了几十条）
--   ② burndown_snapshots 指向已经删掉的 sprint
--   ③ delivery_daily_snapshots 指向已经删掉的项目
-- 它们不会让页面崩，但会让"通知中心"和统计出现对不上的数字。
DELETE FROM notifications
WHERE related_type = 'ISSUE'
  AND related_id IS NOT NULL
  AND related_id NOT IN (SELECT id FROM issues);

DELETE FROM burndown_snapshots
WHERE sprint_id IS NOT NULL
  AND sprint_id NOT IN (SELECT id FROM sprints);

-- v2.22.35：项目成员相关的通知挂的是 related_type='PROJECT'。
-- 探针（project-members.mjs）会自己删掉临时项目，但它发给临时账号的那几条「你被加进项目」
-- 通知没有东西去删 —— 项目一没，它们就成了指向不存在项目的孤儿。
DELETE FROM notifications
WHERE related_type = 'PROJECT'
  AND related_id IS NOT NULL
  AND related_id NOT IN (SELECT id FROM projects);

DELETE FROM delivery_daily_snapshots
WHERE project_id IS NOT NULL
  AND project_id NOT IN (SELECT id FROM projects);

SET FOREIGN_KEY_CHECKS = 1;

-- 结果表在文件末尾（§8/§9 之后）——放中间的话，它们删掉的行不会体现在数字里，
-- 打印出来就是"清了 52 个却说还剩 52 个"的假报告。
-- ═══════════════════════════════════════════════════════════════════
-- §8 通用孤儿清理（v2.19.7）
-- 起因：跑完 e2e 后用 tools/integrity-check.sql 体检，发现 6 行 project_members
-- 挂在不存在的项目上——早期删除路径（演示数据清除 / 手工 SQL）只逻辑删了项目本体，
-- 成员行留在原地。这里补一遍兜底，让"跑完 e2e 的库"和"干净的库"是一个状态。
-- ═══════════════════════════════════════════════════════════════════
DELETE pm FROM project_members pm
WHERE NOT EXISTS (SELECT 1 FROM projects p WHERE p.id = pm.project_id AND p.deleted = 0);

DELETE tm FROM team_members tm
WHERE NOT EXISTS (SELECT 1 FROM users u WHERE u.id = tm.user_id AND u.deleted = 0)
   OR NOT EXISTS (SELECT 1 FROM teams t WHERE t.id = tm.team_id AND t.deleted = 0);

-- ═══════════════════════════════════════════════════════════════════
-- §9 迭代残骸清理（v2.22.9 / BUG-162）
-- 起因：`core-flows` 的第 6 步每跑一次就新建一个 `E2E迭代<随机>`，
-- 而这个脚本从头到尾没碰过 sprints —— 本机连跑几十次之后，演示项目里堆了 56 个迭代，
-- 其中 54 个是 e2e 造的。后果不是"难看"：
--   ① 迭代页首屏把它们全画出来，读探针的"迭代列表"数字里混进了测试数据；
--   ② 概览/燃尽这类用例取 `sprints[0]`，取到哪个取决于 id 顺序，随时可能换成空的测试迭代；
--   ③ 它们各有 burndown_snapshots，跟着一起长。
-- 判据用真实迭代名以外的 e2e 前缀（`E2E迭代%`），配合上面的孤儿清理把快照带走。
-- ═══════════════════════════════════════════════════════════════════
DELETE FROM burndown_snapshots
WHERE sprint_id IN (SELECT id FROM (
  SELECT id FROM sprints WHERE name LIKE 'E2E迭代%' OR name LIKE 'E2E-%'
) t);

DELETE FROM sprints WHERE name LIKE 'E2E迭代%' OR name LIKE 'E2E-%';

-- ═══════════════════════════════════════════════════════════════════
-- §10 附件残骸清理（v2.22.34）
-- 起因：`core-flows` 的第 4 步每跑一次就往演示项目里挂一个 `e2e-attachment-*.txt`，
-- 而它只断言"名字出现在弹窗里"，附件本身从来没人删。手工形态探针（附件文件名那类）
-- 上传的 `需求文档-中文名.txt` 中途崩掉时也会留下。
--
-- ⚠ 注意：SQL 删不掉 uploads/ 下的文件，只能删行。要连带清文件，二选一：
--   ① 用接口删（会同时删文件和行）：DELETE /api/attachments/{id}
--   ② 开发库直接把整个 uploads 目录清空（那里只放附件，没有别的东西）。
--    上传目录由 MIMO_UPLOAD_DIR 决定，默认是后端进程 cwd 下的 uploads/。
-- ═══════════════════════════════════════════════════════════════════
DELETE FROM attachments
WHERE file_name LIKE 'e2e-attachment-%'
   OR file_name LIKE '需求文档-%'
   OR file_name LIKE 'ascii-probe%'
   OR file_name LIKE '知识库-%';

-- ---------- 结果（放在最后，§8/§9/§10 删完再数） ----------
SELECT (SELECT COUNT(*) FROM users)    AS users,
       (SELECT COUNT(*) FROM teams)    AS teams,
       (SELECT COUNT(*) FROM projects) AS projects,
       (SELECT COUNT(*) FROM issues WHERE deleted = 0) AS issues_live,
       (SELECT COUNT(*) FROM issues WHERE title LIKE 'E2E任务%') AS leftover_e2e,
       -- v2.22.31：普通成员走查造的那几张（按名字兜底；正常收尾时它们自己就删了）
       (SELECT COUNT(*) FROM issues WHERE title LIKE '走查%' OR title LIKE '越权靶子%') AS leftover_walk,
       -- v2.22.1：项目这一层也要有数。e2e 删项目走的是逻辑删除（deleted=1），
       -- 行还留在表里；只数 issue 会得到"0 残留"的假干净。
       (SELECT COUNT(*) FROM projects WHERE name LIKE 'e2e%') AS leftover_e2e_projects,
       -- v2.22.9：迭代这一层同样要有数（原来只数 issue / project，sprint 一直裸奔）
       (SELECT COUNT(*) FROM sprints WHERE name LIKE 'E2E迭代%' OR name LIKE 'E2E-%') AS leftover_e2e_sprints,
       (SELECT COUNT(*) FROM notifications WHERE related_type = 'ISSUE'
          AND related_id NOT IN (SELECT id FROM issues)) AS orphan_notifications,
       (SELECT COUNT(*) FROM burndown_snapshots
          WHERE sprint_id NOT IN (SELECT id FROM sprints)) AS orphan_burndown,
       -- v2.22.35：项目成员通知的孤儿（related_type='PROJECT'）
       (SELECT COUNT(*) FROM notifications WHERE related_type = 'PROJECT'
          AND related_id NOT IN (SELECT id FROM projects)) AS orphan_project_notifications,
       -- v2.22.34：附件也要有数（以前整张表没人看，跑久了攒一堆测试附件）
       (SELECT COUNT(*) FROM attachments
          WHERE file_name LIKE 'e2e-attachment-%' OR file_name LIKE '需求文档-%'
             OR file_name LIKE 'ascii-probe%' OR file_name LIKE '知识库-%') AS leftover_e2e_attach;

