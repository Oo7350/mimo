# Mimo v2.22.46 ｜ 业务流程与逻辑审查

**审查日期** 2026-12-27　　**来源** [Oo7350/mimo · master · 08aebd5](https://github.com/Oo7350/mimo/tree/08aebd57c9d2104529d3c9129ba05d3401aa8e43)　　**提交时间** 2026-12-14 18:43:36 +08:00

**结论**　标准账号可以从建团队走到验收和报告入口。新部署、不同入口操作同一张卡、两人同时验收、恢复已失去原归属的卡，这四类场景仍然会出错。本次实际复现 **11 项**，建议先处理数据库选错、注册半成功、验收结果冲突，再调整迭代、恢复和报告。

本机检出 `c51955d`，是远端提交的祖先。两者相差 155 次提交、378 个文件。远端历史中按提交时间（北京时间）统计，12 月有 113 次提交，包含合并提交。所有源码链接固定到审查版本，行号不适用于本地 11 月的旧文件。未合并代码，未改应用源码或现有开发库。

## 1. 系统怎么组织

| 层次 | 入口与职责 | 查问题时看哪里 |
|---|---|---|
| Web 应用 | Vue 3、Vite、Pinia、Element Plus。30 个 views 目录下的 Vue 文件，故事地图等页面还在组件目录中 | [路由与守卫](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/frontend/src/router/index.ts)、[请求封装](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/frontend/src/api/request.ts)、[主布局](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/frontend/src/components/layout/MainLayout.vue) |
| 公共模块 | mimo-common 负责统一返回值、业务异常、通用 DTO。mimo-system 负责角色、权限和作用域 | [Maven 聚合工程](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/pom.xml)、[角色服务](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-system/src/main/java/com/mimo/service/RoleService.java) |
| 业务模块 | mimo-app 是 Spring Boot 入口。两个 Java 业务模块合计 36 个 Controller 文件。Controller 接收请求，Service 编排规则和事务，Mapper 读写 MySQL | [启动入口](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/MimoApplication.java)、[项目访问规则](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/ProjectAccessService.java#L41-L51)、[权限判断](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/AccessControlService.java) |
| 数据与实时协作 | 默认库实测执行 39 个迁移脚本，得到 41 张表。看板、通知、团队聊天经 WebSocket/STOMP 推送。在线状态和消息分发可选 Redis 或进程内实现 | [迁移入口](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/config/MigrationRunner.java#L49-L91)、[消息推送](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/WebSocketService.java)、[实时配置](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/resources/application.yml) |

**数据关系**　用户通过 `team_members` 加入团队，通过 `project_members` 加入项目。项目下有看板列、迭代和工作项。工作项用 `column_id` 表示在看板的位置，用 `sprint_id` 表示迭代归属，用 `parent_id` 关联上级故事。验收、需求变更、版本、工时、评论和附件各有独立记录。看板是否终态、任务状态、验收结论、迭代是否活跃是不同字段，后面的多项问题都能追到这些字段的写入或读取口径。

**外围功能**　团队页承载成员、聊天和在线状态。工作台聚合个人任务、待验收、变更审批与工时。项目内还有故事地图、甘特图、燃尽图、交付分析、Wiki 和知识问答。管理端包含角色、用户停用与交接、等级、审计、回收站、Webhook 与邮件日志。AI 对话、拆分、估点和迭代建议依赖 AI 服务或降级逻辑。此处列出代码范围，实测范围见第 4 节。

## 2. 从注册到交付，业务实际怎么走

| 阶段 | 用户操作与结果 | 关键实现 |
|---|---|---|
| ① 身份与入口 | 注册写账号和等级，登录取得令牌。前端守卫决定能否进入管理页。项目访问按系统管理员、项目负责人、团队管理员或项目成员判断。只在团队内不能保证始终能进每个项目 | [UserService](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/UserService.java#L97-L131) · [ProjectAccessService](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/ProjectAccessService.java#L41-L51) |
| ② 团队与项目 | 建团队、邀请成员、建项目。新项目初始化看板列并加入当时的团队成员。普通成员的项目创建或删除申请由管理员审批，通过后执行；申请人从「我的申请」跟踪结果 | [ProjectService](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/ProjectService.java#L60-L110) · [审批执行](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/ApprovalExecutionService.java#L48-L87) |
| ③ 计划与分派 | 在项目的迭代页建规划中迭代，从 Backlog 选择工作项，确认计划后启动。看板可建故事、任务、缺陷。未指派卡由项目管理者直接认领，普通成员申请认领，通过后指派并推进到进行中 | [计划应用](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/SprintPlanningService.java#L191-L230) · [认领](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/IssueClaimService.java#L47-L89) |
| ④ 执行与需求变更 | 看板拖卡检查工作流，更新列、状态和计时。详情页可讨论、上传附件、记工时。进入迭代且未完成的工作项修改受管字段要走变更申请，审批时对比基线版本。被驳回后可基于原申请重提 | [拖卡](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/BoardService.java#L218-L275) · [变更审批](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/IssueChangeRequestService.java#L276-L304) · [重提](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/IssueChangeRequestService.java#L384-L446) |
| ⑤ 验收 | 负责人或有资格的代办人提交完成说明或证据。除提交人外，具备项目访问资格的报告人、项目负责人、团队管理员或系统管理员可处理。打回要写原因并退回进行中。通过后还要标记完成 | [验收服务](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/IssueReviewService.java#L56-L154) · [验收人判断](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/IssueReviewService.java#L236-L252) |
| ⑥ 迭代收尾与报告 | 结项预览按终态列区分完成和未完成。未完成卡可退回 Backlog、迁到其他迭代或保留。报告页选日期生成日报或周报、查看、提交、导出。提交接口只改变报告状态，列表按作者查询 | [迭代完成](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/SprintService.java#L131-L238) · [报告](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/ReportService.java#L28-L151) |
| ⑦ 删除与恢复 | 工作项软删除后保留历史，回收站恢复时重新显示。项目恢复按删除批次带回下属数据。彻底删除另行清理从属记录和文件 | [回收站](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/RecycleBinService.java#L148-L245) · [清理逻辑](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/RecycleBinService.java#L287-L387) |

两个容易误读的规则值得单列。**未发起过验收**的任务，拖卡逻辑允许直接完成，这是代码明确保留的兼容行为。**已经发起验收**的任务，最后一轮必须通过才应进入终态。下文只把违反后一条的情形计为缺陷。项目审批、需求变更、任务验收也分别存储，审批通过项目申请不能代替验收任务。

## 3. 已复现的问题与修复验收标准

优先级按数据影响、是否阻断主流程以及能否由用户自行恢复评定。编号仅用于本次审查。

### 01　高 ｜ 指定新库后，迁移和应用连接仍可能访问旧库

在同一个隔离 MySQL 实例中先建好 `mimo`，再将连接地址指向新建的 `mimo_ci`。应用报告 39 个脚本全部完成，但目标库只有 **39 张表**，少了 `calendar_events`、`work_logs`。目标库用户数为 0，引导日志却显示管理员已存在。MySQL 连接列表中 9 条连接使用新库，1 条使用旧库。

[迁移 V5](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/resources/db/migration/V5__team_admin_approval_user_level.sql#L4) 和 [V6](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/resources/db/migration/V6__calendar_events.sql#L4) 写死了切库语句，[迁移执行器](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/config/MigrationRunner.java#L52-L74) 从连接池取连接执行。若账号同时能访问两个库，连接归还后可能继续使用切换后的库。该现象只在隔离实例上验证，未碰本机业务库。

**建议**　去掉硬编码切库语句，执行前后校验当前库名。先核查此前自定义库名环境的表和数据归属。回归时在同一实例保留两个库，断言新库初始化完整、原库内容不变、连接池内所有业务连接均指向配置库。

### 02　高 ｜ 干净部署注册提示失败，账号却已创建

只启用管理员引导，不导入演示账号。新用户占用 ID 2、3 时均出现等级表唯一键冲突。第一个注册请求返回 **500**，随后相同账号可以登录，重新注册返回 **409 用户名已存在**。导入演示账号后新用户从 ID 4 开始，这也是标准 CI 场景没发现问题的原因。

[V5 固定写入三个等级](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/resources/db/migration/V5__team_admin_approval_user_level.sql#L46-L52) · [注册分两次写入](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/UserService.java#L97-L131) · [引导账号已有防重复处理](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/config/AdminBootstrap.java#L105-L118) · [CI 导入演示数据](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/.github/workflows/e2e.yml#L161-L171)

**建议**　把演示等级随演示账号初始化。对既有库只处理确认无对应用户的预置等级。注册事务同时写账号和等级，并明确处理已有等级。仅加事务仍会让最初的注册报错。回归须覆盖无演示数据的首次注册及第二次注册。

### 03　高 ｜ 同一张卡拖动被拒，点「标记完成」却成功

在进行中任务上提交验收，保持最新一轮为 `PENDING`。移动接口返回 **409**，提示最新验收未通过。随后在真实浏览器悬停同一张卡，点击快捷完成，普通更新接口返回 **200**。回读任务为 `DONE` 且已经进入终态列，验收依旧是 `PENDING`。

[卡片按钮](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/frontend/src/components/issue/IssueCard.vue#L58-L62) · [快捷完成](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/frontend/src/views/ProjectBoard.vue#L1068-L1087) · [拖动校验](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/BoardService.java#L328-L337) · [普通更新](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/IssueService.java#L208-L248)

**建议**　拖拽、快捷完成和详情页改状态共用后端状态流转逻辑，统一执行工作流、验收、计时及事件处理。对待验收、打回、通过和无验收历史分别从三个入口验证结果。

### 04　高 ｜ 同一轮验收能同时通过和打回

让负责人提交，项目负责人和团队管理员分别同时选择通过、打回。隔离库连续 **4 轮**两边均返回 200，四轮最终均显示打回。每张卡都有通过和打回两条操作记录，提交人收到 **4 条通过、4 条打回**通知。最终谁覆盖谁取决于执行顺序。

[通过与打回](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/IssueReviewService.java#L116-L154) 都先[读取待处理状态](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/IssueReviewService.java#L197-L204)，再按主键更新。两次读可以在第一次提交前都得到待处理状态。

**建议**　将“仍是待处理”放进更新条件，只有影响 1 行的操作才能写活动、变更任务和发通知。另一个请求提示已处理并刷新。回归应断言仅一次成功、一条结论、一份通知。

### 05　高 ｜ 终态列改名后，已完成任务被迭代退回 Backlog

将「已完成」改为「已上线」，保留终态标记。迭代中只有一张待办卡。点击快捷完成后，任务状态为 `DONE`，列仍是待办列 25，真实终态列是 27。结项预览显示完成 0、未完成 1。按默认方式结项后，这张已完成卡被移回 Backlog。

[快捷按钮按列名查找](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/frontend/src/views/ProjectBoard.vue#L1074-L1084) · [详情页也按名称和位置选列](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/frontend/src/components/issue/IssueDetailDialog.vue#L852-L871) · [结项按终态标记统计](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/mapper/IssueMapper.java#L134-L151)

**建议**　按终态标记和可用转换确定目标。多个合法终态让用户选，没有合法终态就说明原因。任务状态由最终目标列推导。用改名、换序、多终态、无终态做回归，并核对报告和结项预览。

### 06　中 ｜ 启动第二个迭代后，两个迭代都显示进行中

同项目依次启动 A、B，两个请求均成功。列表返回 A 为 `ACTIVE / false`，B 为 `ACTIVE / true`。完成 B 后 A 仍是 `ACTIVE / false`。迭代页看状态文本，仪表盘只看活跃标记，工作台满足任一条件就算活跃。

[普通启动](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/SprintService.java#L92-L105) · [快速启动](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/SprintService.java#L374-L384) · [迭代页](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/frontend/src/views/SprintView.vue#L59-L96) · [仪表盘](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/DashboardService.java#L60-L64) · [工作台](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/WorkbenchService.java#L852-L855)

**建议**　明确同项目能否并行迭代。如果只允许一个，启动新迭代前引导用户先处理旧迭代的未完成工作。若支持并行，应把“当前选中”和“进行中”分开显示。两种启动方式需遵循同一规则。

### 07　高 ｜ 回收站显示恢复成功，看板上却找不到卡

新建列并放入一张卡，先删卡再删空列，然后恢复卡。恢复成功，详情接口也能读到，但它仍关联已删除的列 28。当前看板只有列 25、26、27，所有列的卡片中都没有它。**这是归属失效，数据仍在。**

[删除列](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/BoardService.java#L154-L165) · [恢复工作项](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/RecycleBinService.java#L220-L244) · [恢复 SQL](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/mapper/RecycleBinMapper.java#L252-L253) · [看板分组](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/BoardService.java#L69-L100)

**建议**　恢复前校验列是否存在且属于当前项目。原列失效时提示选择落点，并同步任务状态。成功标准应包括刷新看板后可见且仅出现一次。

### 08　高 ｜ 恢复的卡仍被已删除迭代锁住

在规划中迭代建卡，删卡、删迭代，再单独恢复卡。回读卡片仍带原迭代 ID 12，读取该迭代返回 **404**，直接改标题返回 **409**，要求先提交变更。规划候选又只收迭代 ID 为空的任务。

[删除迭代](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/SprintService.java#L301-L328) · [恢复工作项](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/RecycleBinService.java#L220-L244) · [变更判断](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/IssueService.java#L425-L438) · [规划候选](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/SprintPlanningService.java#L75-L83)

**建议**　恢复时检查原迭代的可用性。原迭代已删除时提供恢复迭代或退回 Backlog 的选择。覆盖两种恢复顺序，并验证可编辑、可重排期。

### 09　中 ｜ 清空指派人和截止日期，保存成功但值没变

在浏览器清空任务的指派人和截止日期后保存，返回 **200**。请求里指派人字段缺失，日期为 null。重新读取仍是用户 3 和 2027-01-01。另用普通更新接口确认，传空值也不能解除上级故事。

[表单控件](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/frontend/src/components/issue/task/TaskDialog.vue#L4-L32) · [保存载荷](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/frontend/src/components/issue/IssueDetailDialog.vue#L930-L952) · [服务端仅处理非空值](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/IssueService.java#L227-L267) · [内部清空字段不参与普通请求反序列化](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/dto/IssueDTO.java#L93-L94)

**建议**　区分“未编辑”和“明确清空”。仅允许清空指定字段，受变更审批约束的字段仍要校验。以刷新、重新打开详情和重新认领均正确为验收标准。

### 10　高 ｜ 历史日报会写入报告日之后才创建的任务

12 月 27 日建卡并完成，再生成 12 月 1 日日报。正文列出 **2 张 27 日才创建的已完成卡**，还列出 4 张后来创建的待办卡。日期选择器确实传递了 12 月 1 日。

[生成逻辑](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/ReportService.java#L28-L56) 只检查最后更新时间不早于周期开始，缺少周期结束边界。进行中和待办使用当前状态。仅补结束时间仍会把完成后改过描述的任务归错日期。

**建议**　完成量按进入终态的事件时间统计，区间采用开始日零点至结束日次日零点的左闭右开范围。在途任务用期末快照或历史版本还原。若只提供当前概况，需明确标注统计时点。测试覆盖跨日、跨周、完成后编辑和重新打开。

### 11　中 ｜ 报告草稿只有保存按钮，提交后接口仍能改正文

真实浏览器打开含两项已完成任务的草稿。正文区域仅见两个禁用复选框，无文本编辑控件。点「保存」返回 200，发出的正文与原内容完全相同。提交后界面隐藏保存按钮，但报告作者再调用更新接口仍成功，回读为新正文，状态保持 `SUBMITTED`。

[报告详情弹窗](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/frontend/src/views/ReportList.vue#L84-L94) · [保存处理](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/frontend/src/views/ReportList.vue#L170-L187) · [服务端更新与提交](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/backend/mimo-app/src/main/java/com/mimo/service/ReportService.java#L129-L142)

**建议**　草稿提供 Markdown 编辑区和预览，重新打开可读到修改后的正文。若提交即定稿，服务端拒绝继续覆盖。若允许修订，保留版本及再次提交记录。

## 4. 验证范围与结果

**构建。** 使用 Git 归档隔离检出的远端快照，Java 21 和 Maven 离线构建，后端 **464 项通过，失败、错误、跳过均为 0**。前端复用本地依赖，两个版本的 package 文件无差异。vue-tsc 通过。默认构建在 Windows 上遇到 esbuild 删除临时文件被拒，最终通过临时目录不可写时的回退机制让 esbuild 用内存传递大文件后单独执行 Vite 生产构建成功，仍有大于 500 kB 的分块警告。

**运行。** 原生 MySQL 8.0.33 临时实例、回环地址独立端口、实时服务 memory 模式、Chrome 无头浏览器。第一组仅引导管理员再预热项目，第二组另建全新实例，按仓库 CI 导入演示账号后预热。未在日常开发库跑测试。下表合计 **326 个通过的检查点**，分批完成。这个数字不包含首次注册失败或额外的异常场景，不代表全量回归无问题。

| 测试 | 通过 | 实际边界 |
|---|---:|---|
| [main-chain](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/e2e/main-chain.mjs) | 11/11 | 演示账号环境通过。无演示账号首次注册失败，后续 ID 不冲突时也通过。最后一步只检查报告入口 |
| [review-matrix](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/e2e/review-matrix.mjs) | 13/13 | 导入演示账号后验证不同角色的顺序验收。没有演示账号时缺少固定测试用户，无法启动该套件 |
| [core-flows](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/e2e/core-flows.mjs) | 6/6 | 建卡、拖拽计时、评论、附件、提交验收、创建迭代 |
| [member-flow](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/e2e/member-flow.mjs) | 22/22 | 普通成员工作台、看板、任务操作、团队和管理入口 |
| [workflow-guard](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/e2e/workflow-guard.mjs) | 21/21 | 工作流提示与拖动限制。快捷完成由本次另行验证 |
| [sprint-close](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/e2e/sprint-close.mjs) | 54/54 | 结项预览、迁移去向、保留、重复结项、交互 |
| [delete-restore-history](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/e2e/delete-restore-history.mjs) | 55/55 | 删除、历史恢复、彻底删除。另测原列和原迭代被删除的情况 |
| [change-request-loop](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/e2e/change-request-loop.mjs) | 51/51 | 变更申请处理、通知和收尾 |
| [change-request-resubmit](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/e2e/change-request-resubmit.mjs) | 42/42 | 驳回后重提、字段差异 |
| [my-requests-paging](https://github.com/Oo7350/mimo/blob/08aebd57c9d2104529d3c9129ba05d3401aa8e43/e2e/my-requests-paging.mjs) | 51/51 | 申请分页、状态统计、两个页面的展示 |

**范围限制。** 没有跑完全部 e2e 脚本，也未对真实邮件投递、外部 AI、Webhook、Redis 多实例、生产部署与 PDF 导出进行端到端验证。本次侧重业务正确性和功能可达性。

## 5. 建议的处理顺序

1. **先保护已有数据。** 解决 01、02。在不导入演示数据的空库上注册，并在同一测试实例的两个不同库名间做部署验证。
2. **统一任务流转与验收。** 解决 03、04、05。对同一张卡分别用拖拽、快捷完成、详情页推进，断言状态、列、通知、活动记录和结项统计一致。
3. **补齐生命周期测试。** 解决 06、07、08、09。覆盖双迭代切换、先删卡后删容器、清空后重新打开。历史卡片先只读盘点，确认落点后再修正。
4. **把报告测到最终结果。** 解决 10、11。把主链路的终点延长到生成、编辑、保存、提交、重新读取，并用固定日期核对正文。
