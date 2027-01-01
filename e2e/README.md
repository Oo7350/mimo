# Mimo 端到端用例（核心链路）

`run-all.mjs` 的后端地址按 `--api`、`MIMO_API`、默认 `http://localhost:8080/api` 的顺序选择，并传给子脚本。地址需要带 `/api`。前端代理应指向同一后端。要验证任务抽屉空列表刷新，可在独立演示库设置 `PROBE_FORCE_ANCHOR=1` 后执行 `probe-ui.mjs --gate`。

## 群主交接真实回归

仅在一次性演示库设置 `MIMO_ISOLATED_TEAM=1` 和 `MIMO_TEST_BASE`（前端地址，代理须指向测试库），执行 `node e2e/team-owner-live.mjs`。使用支持 `routeWebSocket` 的 Playwright，可通过 `PLAYWRIGHT_MODULE` 指定模块。需要演示管理员和开放注册。

脚本创建三个普通账号和一个团队。系统管理员从账号目录代办交接，两个成员分别在桌面和手机宽度查看身份。检查通知归属、管理范围、退出入口、过期确认、断线重连、转回、停用后并发交接，以及现任群主的移除和角色保护。结束后删除临时团队和账号，测试库保留审计及逻辑删除记录。

## 看板批量操作回归

设置 MIMO_TEST_BASE、MIMO_STORY_PATH（如 /projects/24/board?issue=111）及 PLAYWRIGHT_MODULE，运行 `node e2e/board-batch.mjs`。演示项目需有成员、可选迭代和至少两列。脚本模拟三条任务和写请求，验证四种操作、跳过、局部失败及重试。SHOTS 可指定截图目录。

迭代空态检查直接建卡弹窗。迭代删除检查先建卡再以 KEEP 结项。账号说明和看板筛选需展开后检查。

### 批量操作真实写入

仅在独立演示库运行。需有演示管理员、团队 1、默认看板模板，并确保前端代理指向该库。设置 `PLAYWRIGHT_MODULE` 和 `MIMO_ISOLATED_BATCH=1` 后执行 `node e2e/board-batch-live.mjs http://127.0.0.1:5173`。

脚本创建临时项目和两张任务卡，经浏览器提交指派、优先级、移动和排期，逐项从接口回读。弹窗打开后用另一次请求给已完成卡先排期，确认批量操作保留先写入的迭代。解除冲突后检查只重试失败卡。结束时彻底清理本次创建的测试项目。

## 审批决策回归

仅在独立 seed-demo 测试库设置 MIMO_ISOLATED_APPROVAL=1、MIMO_API（含 /api）及 PLAYWRIGHT_MODULE。执行 `node e2e/approval-decisions.mjs <独立前端地址>`，前端代理必须指向同一测试库。测试创建临时团队与项目，使用演示账号并发认领和审批，触发重复编号，核对历史权限、排除待处理项、刷新后查询、重试次数、手机布局和真实审批删除。直接删除异常用浏览器模拟。结束后清理临时项目和团队，测试库保留审计与回收站记录。

## 项目创建与交付衔接

配置 MIMO_TEST_BASE、MIMO_STORY_PATH（如 /projects/24/board?issue=111）和 Playwright，运行 `node e2e/project-handoff.mjs`。选用有可规划迭代、成员且当前账号可直接建项目的演示团队。项目、建卡与附件写入由浏览器模拟，验证重试不重复建卡、连续创建及普通入口重置。另检查未保存状态与报告确认，不生成真实报告。配套执行 `node e2e/delivery-shortcuts.mjs` 覆盖迭代、验收和变更。

## 交付风险提醒回归

设置 MIMO_TEST_BASE 和 MIMO_STORY_PATH（如 /projects/24/board?issue=111），运行 `node e2e/delivery-reminders.mjs`。沿用交付风险回归的 Playwright、账号和截图配置。真实清单只读，提醒写请求全部由浏览器拦截。原消息、邮箱回归仍使用 `node e2e/inbox-notifications.mjs`。

### 交付风险真实回执

在一次性演示库设置 `MIMO_ISOLATED_RISK=1` 和 `MIMO_TEST_BASE`，前端代理指向该库的服务。使用 seed-demo.sql 中的 admin、zhangsan、lisi 和团队 1，运行 `node e2e/delivery-ack-live.mjs`。可用 `PLAYWRIGHT_MODULE` 指定 Playwright。

脚本创建独立项目，实际发送站内提醒。覆盖从消息直达、只读、取消、手机确认、负责人实时收到回执、重复与越权提交、解除记录、验收并发确认和打回重提后的旧消息。结束时清理临时项目。运行链路测试时不要同时执行会创建并删除临时卡的控件检查。

## 迭代交付预测回归

在一次性演示库设置 `MIMO_TEST_BASE` 为前端地址，确保前端的 `/api` 代理指向该库对应的服务。运行 `node e2e/sprint-forecast.mjs --demo`。沿用 `MIMO_SEED_ADMIN_USERNAME`、`MIMO_SEED_ADMIN_PASSWORD` 和 `PLAYWRIGHT_MODULE`，可选 `SHOTS` 输出截图。测试机与服务端应处于同一自然日。

脚本会创建独立团队、项目、迭代和工作项，收尾时调用删除接口清理临时项目和团队。验证无完成项时的项目概览和迭代提示、移动完成卡后无需刷新即显示 25% 完成和预计延期 5 天、重复的跨迭代依赖、负载与截止日分组、1280 和 390 像素布局，以及打开前置工作项。项目概览兼容性另跑下方用例。

### 迭代调整真实回归

同一环境使用 `node e2e/sprint-forecast.mjs --demo --adjust`，需要一次性演示库的 admin、zhangsan 和 lisi。除基础预测外，真实提交移期申请、跨账号审批、改派、模拟同时编辑、结项回退和旧申请审批。核对取消无写入、延期 5 天在审批后变成 2 天、改派 1 成功 1 冲突、原指派人与接手人通知、版本记录和结项后旧申请返回 409。可用 `SHOTS` 保留 390 像素宽预演截图。

## 项目交付风险回归

设置 MIMO_TEST_BASE 为演示前端地址，MIMO_STORY_PATH 为 /projects/24/board?issue=111，运行 `node e2e/delivery-risks.mjs`。沿用全局搜索的账号、Playwright 和 SHOTS 配置。只读访问真实概览，有待验收记录时打开验收页签。模拟看板与迭代响应验证各项指标、前置链接、390 像素窄屏、加载失败重试与空数据。

## 全局搜索回归

设置 MIMO_TEST_BASE 为演示前端地址，MIMO_STORY_PATH 为 /projects/24/board?issue=111，运行 `node e2e/command-palette.mjs`。需有 zhangsan、移动端改版项目与 DEMO4-11。沿用 Playwright 路径、管理员及 SHOTS 变量。脚本只打开创建表单，不提交。个人文档和延迟响应采用模拟数据，项目文档匹配依赖演示目录。

## 消息中心与跨会话同步

沿用下方三账号测试的隔离前后端地址和 Playwright 配置，运行 `node e2e/notification-center.mjs`。脚本注册两个普通账号并保留测试项目，在桌面和手机尺寸分别登录同一开发人员，另开负责人的会话。使用真实接口验证建卡指派、评论、聚合搜索、已读与全部已读同步、逾期跳转、待验收变化。测试另创建一条仅发给当前测试账号的审批通知，对照两个浏览器的免打扰设置。

`node e2e/inbox-notifications.mjs` 继续覆盖模拟请求失败、批量重试、邮箱切换及通知路由。

## 三账号交付回归

在独立空库启动后端，确保 http://localhost:5197 的前端将 /api 代理到 http://127.0.0.1:8097。仅使用本地测试实例，脚本会保留三个新账号、团队、项目、迭代和两份报告。需安装 Playwright 和 Chromium，支持 PLAYWRIGHT_MODULE、PLAYWRIGHT_BROWSERS_PATH 和截图目录 SHOTS。

```powershell
$env:MIMO_TEST_BASE='http://localhost:5197'
$env:MIMO_API='http://127.0.0.1:8097/api'
node e2e/three-role-delivery.mjs
```

报告人建卡并指派，开发人员发起变更，项目负责人审批。三个独立浏览器会话执行变更审批、两轮验收和标记完成，不点击刷新按钮。确保开发代理支持 WebSocket 升级。脚本在开发人员填写标题后主动断开该会话，负责人审批，验证重连恢复订阅、补读审批结果和草稿保留。其余会话在线验证标题、两轮验收和完成状态。账号、建卡、变更申请、越权拒绝、迭代结项与日报周报定稿由真实接口验证。校验每份报告只包含一条该任务证据，且通过轮次为 2，标题、负责人、迭代匹配，定稿前后证据一致。此脚本不调用模型。

## 创建、审批与验收快捷操作

用 `MIMO_TEST_BASE` 指定本地前端地址，`MIMO_STORY_PATH` 指向有版本记录且管理员可提交验收的未完成故事（如 `/projects/24/board?issue=111`）。项目需有规划中或进行中的迭代。运行 `node e2e/delivery-shortcuts.mjs`，浏览器环境和管理员变量同下方回归脚本。

脚本读取本地演示项目，模拟建卡、验收、变更写请求，核对两个入口的迭代编号、说明去重、未保存标题、移动端按钮位置和变更提交字段。

## 团队、概览、报表与知识库回归

运行 `node e2e/overview-reading.mjs` 前设置 `MIMO_TEST_BASE` 为本地前端地址，`MIMO_STORY_PATH` 为演示工作项路径（如 `/projects/24/board?issue=111`）。使用有报表的演示项目和管理员为群主、含 zhangsan 的团队，`MIMO_TEAM_ID` 默认 1。管理员账号可通过 `MIMO_SEED_ADMIN_USERNAME` 和 `MIMO_SEED_ADMIN_PASSWORD` 设置。可指定 `PLAYWRIGHT_MODULE`、`PLAYWRIGHT_BROWSERS_PATH` 和截图目录 `SHOTS`。

脚本拦截团队写请求，检查转让取消与确认次数，并覆盖截止筛选、统计失败重试、空数据及图表缩放。另运行 `node e2e/workspace-writing.mjs` 检查知识库章节跳转和阅读位置。

使用演示管理员运行 `node e2e/team-shortcuts.mjs` 和 `node e2e/review-navigation.mjs`。配置 MIMO_TEST_BASE、MIMO_STORY_PATH（例如 /projects/24/board?issue=111），选择可提交验收的未完成工作项及有多轮迭代且包含规划中迭代的项目。前者模拟项目创建冲突、权限变化与迭代创建，后者模拟同名审批和验收读取异常，验证重试、取消操作及改变窗口宽度后选中迭代仍可见。支持 PLAYWRIGHT_MODULE、PLAYWRIGHT_BROWSERS_PATH 与 SHOTS。

运行 `node e2e/directory-navigation.mjs` 前指定 MIMO_TEST_BASE 和 MIMO_BOARD_PATH（如 /projects/24/board）。使用有工作台推荐、至少三列看板和账号管理权限的演示管理员。支持 PLAYWRIGHT_MODULE、PLAYWRIGHT_BROWSERS_PATH 和 SHOTS。账号访问异常、空数据和交接候选使用模拟响应，交接停在取消确认，团队及列只打开创建弹窗。

## 工作项恢复回归（v2.22.50）

在一次性演示库上先加载 seed-demo.sql 并设置 MIMO_API，再运行 `node e2e/seed-fresh-db.mjs` 预置团队 1、项目 1 和看板示例卡。启动前后端，执行 `node e2e/run-all.mjs --probes --only issue-recovery`。非默认端口请设置 `MIMO_API` 为带 `/api` 的接口地址，另用 `--base` 指定网页地址。

脚本创建临时项目，删除卡片、列及迭代，检查候选范围、终态限制、退回后改标题和排期。分别让恢复和删列、删迭代并发执行，每组只能有一次成功。最后在浏览器里同时选列和恢复迭代，刷新看板检查卡片只出现一次。脚本会彻底删除本次创建的测试项目。

运行 `node e2e/knowledge-hub.mjs` 需要单独的演示后端和数据库，含 seed-demo.sql 的三个账号与团队 1。MIMO_ISOLATED_API 需为 http://127.0.0.1:18092/api 这类测试地址，MIMO_TEST_BASE 指向本地前端。脚本实际创建项目、笔记、订阅和通知，执行软删除与恢复，不可连接日常业务库。支持 PLAYWRIGHT_MODULE 和 SHOTS。

工作区脚本 `node e2e/workspace-writing.mjs` 增加富文本回归，覆盖表格增行增列、中英文加粗、Markdown 切换、预览、新建图片内嵌及已有页面粘贴附件。文档和附件写入均使用模拟接口。

使用 workspace-writing.mjs 相同环境变量运行 `node e2e/wiki-files.mjs`。本地登录后模拟知识库接口，在浏览器验证五种下载、ZIP 内容、DOCX 往返和批量重试。不会向真实项目导入测试文档。

工作区回归 `node e2e/workspace-writing.mjs` 还覆盖知识库目录拖动及双击复位、双文档阅读位置、草稿恢复、放弃确认、版本变化保护、中键关闭与手机标签管理。

## 建卡附件、时间线与知识库

运行 `node e2e/workspace-writing.mjs`，使用 dashboard-shortcuts.mjs 相同的演示账号、MIMO_TEST_BASE 和 MIMO_STORY_PATH。真实登录并读取项目与看板详情，浏览器拦截建卡、上传、时间线及知识库接口。覆盖部分失败重试、依赖、模板、图片下载及手机布局。设置 SHOTS 可保存截图。

## 通知与收件箱

使用 dashboard-shortcuts.mjs 相同的演示账号、环境变量和可访问的故事工作项，运行 `node e2e/inbox-notifications.mjs`。脚本在 Chromium 中拦截通知与邮件请求，验证分类批量标记、部分失败重试、全部已读确认与取消、工作项页签定位、邮件搜索、慢响应、空列表及手机阅读。登录和工作项详情依赖本地服务。

## 工作台审阅与审批管理

以 dashboard-shortcuts.mjs 的演示管理员及相同环境变量运行 `node e2e/pending-decisions.mjs`。脚本为工作台注入同号变更和验收记录，模拟影响分析失败、无权限、版本冲突及审批成功。在浏览器内拦截写入，核对请求类型、次数、打回理由和处理后刷新。另用 `node e2e/dashboard-shortcuts.mjs` 只读查看本地首条待处理事项及其完整详情。

## 工作项详情

使用与 dashboard-shortcuts.mjs 相同的环境变量和演示故事运行 `node e2e/issue-detail.mjs`。示例看板需同时有任务和已设置状态的缺陷。浏览器对详情、评论和附件的首次读取分别模拟失败，重试访问本地接口。检查首次打开基本信息时没有额外请求评论和附件，切换页签后草稿保留，手机上可直接进入验收。仅编辑本地表单，不点击保存。

## 看板交互

使用与 dashboard-shortcuts.mjs 相同的本地环境变量、演示管理员和示例项目运行 `node e2e/board-interactions.mjs`。项目首列需要有可打开详情的卡片，另需第二列和至少一张缺陷。浏览器拦截移动请求，先模拟冲突再模拟成功，检查目标高亮、单次提示、回滚、重新分组及手机宽度。可设置 SHOTS 输出截图。

## 建项目、邀请和迭代快捷操作

沿用 dashboard-shortcuts.mjs 的 MIMO_TEST_BASE、MIMO_STORY_PATH、演示管理员和可选 SHOTS，执行 `node e2e/team-shortcuts.mjs`。管理员需已加入首个团队且可按用户名搜索到自己，目标项目需有至少两期迭代。团队列表模拟零、一、多团队，项目创建冲突、权限变化、审批失败和 Sprint 创建使用浏览器拦截。迭代选中检查复用已有 ID 读取详情。邀请只搜索，不发送。

## 空库注册回归（v2.22.48）

仅用一次性 MySQL 8.0.16+ 实例，在本机建立空库 `mimo` 和 `mimo_registration_test`。测试账号需能查看前者、建表和修改后者。设置 `MIMO_DB_USERNAME`、`MIMO_DB_PASSWORD` 和该实例的 `MIMO_TEST_MYSQL_PORT` 后，在仓库根目录执行 `mvn -B -f backend/pom.xml test`。未设置端口时跳过这两项测试。

`FreshRegistrationTest` 会启动应用、注册用户，并临时添加等级约束验证回滚。默认库必须始终为空。每次复测使用全新实例，完成后再为浏览器测试加载演示数据。

对应 `bug-log.md` **KNOWN-017**：「核心业务链路缺少端到端验证」。
这里用真实浏览器把主链路点一遍，并对接口结果做断言——不是"页面能打开"，而是"操作真的生效"。

## 一条命令跑全部（`run-all.mjs`）

```bash
node e2e/run-all.mjs                    # 18 套套件，约 12 分钟
node e2e/run-all.mjs --probes           # 连 25 个探针（工作项恢复 / 验收与完成 / 版面 / 布局 / 配色 / 触屏拖列 / 跨团队写越权 / 控制台噪声 / 分页边界 / 错误契约 / 导出下载 / 会话过期 / 附件文件名 / 项目成员闭环 / 迭代删除+我的申请 / 删卡恢复历史 / 我的申请分页）一起（控件探针 probe-ui 单独跑，见文末）
node e2e/run-all.mjs --only admin-flow,review-matrix   # 只跑挑中的（改哪儿跑哪儿）
node e2e/run-all.mjs --base http://localhost:5173 --api http://localhost:8080/api
```

- 全部通过 → 退出码 **0**；有任何一套失败 → 退出码 **1**，并打印该套输出的尾部（不用再去翻日志）。
- 前提：后端 `:8080`、前端 `:5173` 已启动；`PLAYWRIGHT_MODULE` / `PLAYWRIGHT_BROWSERS_PATH` 指向装好的 playwright。
- **起前端要显式绑 IPv4，而且要从"真实路径"起**（不是软链 / junction 路径）：`cd frontend; npx vite --host=127.0.0.1`。
  - 不写 `--host` 时 Vite 在 Windows 上可能只绑 `::1`，`http://127.0.0.1:5173` 直接"连接被拒绝"；
  - **别从软链路径起**（`cd` 到软链 / junction 目录再启 Vite）：
    从软链目录启动时 Vite 把模块 id 解析成真实路径、却按软链根去找文件，
    日志里是 `Pre-transform error: Failed to load url /src/main.ts … Does the file exist?`，
    浏览器拿到的是**未转译的原始 TS**（`Failed to resolve module specifier "vue"`），页面白屏——
    e2e 里看到的是十几套 `waiting for locator … Timeout 30000ms`，跟"产品坏了"长得一模一样。
  - **`npm run build` 也要从真实路径跑**（v2.22.30 实测）：从 junction / 软链路径构建会红在
    `[vite:build-html] The "fileName" or "name" properties of emitted chunks and assets must be strings
    that are neither absolute nor relative paths, received "../../../Users/<中文用户名>/…/index.html"`。
    同一份代码从真实路径 `npm run build` 22 秒成功——**这不是代码问题，是路径问题**。
  - 注意 `npm run dev -- --host 127.0.0.1` **不行**：npm 会把 `--host` 吃掉，vite 把 `127.0.0.1` 当成根目录，
    于是 `/login` 变成 404。要么 `npx vite --host=127.0.0.1`，要么 `npm run dev -- --host=127.0.0.1`（等号）。
- **Redis 不是前提**：后端不带 Redis 也能跑（在线状态退回进程内实现），
  `presence-source-label.mjs` 用拦截接口的方式覆盖两种口径，不依赖真实 Redis。
- 跑完执行 `e2e/cleanup-residue.sql` 清临时账号（`run-all` 结束会提醒）。


### 预热：`warm-frontend.mjs`（v2.22.11 新增，BUG-168）

用例开跑前把 10 个路由各访问一遍，让 Vite 的**按路由按需编译**提前发生：

```bash
node e2e/warm-frontend.mjs http://localhost:5173 1   # 第二个参数是项目 id（默认 1）
```

- **为什么要它**：CI 原来只 `curl /src/main.ts`（只编译入口）。本机清掉 `node_modules/.vite` 后量到
  登录页+入口首编 **9.7s**、`/projects/1/board` 首访 **1.85s**、10 个路由合计 **7.4s**；
  runner 是 2 核共享机，慢 4～10 倍时就会撞上用例里 `waitFor` 的 **20 秒**固定预算，
  于是同一份代码时红时绿（run #50、#57 都是这个形状）。
- **它不判红**：任何一步失败只打印，脚本自己 `exit 0`。CI 里也用 `continue-on-error: true`——
  预热失败不该让整轮变红，该红的事由用例去红。
- 它顺手会打印每个路由的首帧毫秒；看板忽然从 1.8s 变成 18s，说明该查前端依赖或磁盘了。

当前清单（**18 套 219 检查点 + 25 探针**，另有 probe-ui.mjs / perf-probe.mjs / perf-write.mjs / query-probe.mjs / perf-multi-instance.mjs / perf-concurrent.mjs 六支单独跑的探针）：

| 套件 | 条数 | 覆盖 |
|---|---|---|
| `main-chain.mjs` | 11 | 主链路闭环（**收尾真会兜底**，v2.22.29：注释写着「删不掉再让 admin 兜底」，代码里以前没有那一步，于是每次跑留一个「e2e项目验收…」项目，攒了 12 个才被发现） |
| `core-flows.mjs` | 6 | 建任务/拖拽/评论/附件/验收/建 Sprint；**收尾会删掉自己建的那张卡**（v2.22.29，以前不删，每跑一次演示库多一张「E2E任务…」） |
| `review-matrix.mjs` | 13 | 验收权限矩阵（谁能通过/打回/提交） |
| `next-step.mjs` | 6 | 详情页「下一步」建议 |
| `chain-links.mjs` | 5 | 链路口径一致性（**没有工作项时自己造一张、收尾删**，v2.22.29 / BUG-205；「@提及通知」必须挑**指派人不是自己**的卡——被 @ 的人如果刚收到「新评论」，后端按设计不再发「提到了你」，挑错卡这条就永远红，BUG-206） |
| `workflow-guard.mjs` | 21 | 工作流转换守卫（含节点责任人 / 多终态 / 前提条件：评论·截止日期·附件 / 未知配置被拒 / 卡片上的「这一步缺什么」预览，v2.22.19） |
| `workflow-canvas.mjs` | 11 | 工作流画布：自由节点投影成列 + 拖连线 + 前提条件（下拉里真有 5 条） |
| `board-column-settings.mjs` | 21 | 看板列设置：改名不改语义 / 终态开关 / 新建列 / 有卡的列删不掉（v2.22.16；**没有带卡的列时自己造一张、收尾删**，v2.22.29 / BUG-205） |
| `board-column-order.mjs` | 10 | 看板列顺序：拖列换顺序落库、刷新仍在、**卡片拖拽没被抢走**（v2.22.17；起点列只挑**非终态列里的任务卡**，v2.22.29——终态列里的卡拖出来会被验收门禁拒绝，看着像「把手抢了手势」） |
| `sprint-plan-empty.mjs` | 6 | 迭代规划的空态说清三种原因并给出路（v2.22.1，BUG-122） |
| `admin-flow.mjs` | 26 | 管理员视角（徽标/全员流/分页/筛选/趋势/抽屉/主题/权限/代提交）；**空库里自己造锚点卡、收尾删**（v2.22.30 / BUG-215） |
| `member-flow.mjs` | 22 | **普通成员主流程**（v2.22.31 / BUG-217）：自己注册 `zzmember…` + 管理员拉进团队，然后以他的身份走 登录 / 工作台 / 侧边栏（6 个管理入口都不该有）/ 项目列表 / 看板 / 界面新建任务 / 详情里评论 + 提交验收 / 收件箱 / 日历 / 团队页；再用接口验四条"不该能做"（全员视角 403 / 邀请成员 1103 / **删别人的卡 403** / 手打 `/admin/roles` 被弹回），最后**自己的卡删得掉**（200）、别人那张卡的详情里**数不到「删除」按钮** + 收尾删干净 |
| `presence.mjs` | 4 | 在线人数按会话算 |
| `presence-source-label.mjs` | 6 | 在线人数的口径写在界面上（「仅本实例」/ 共享两种口径，v2.21.0） |
| `tour.mjs` | 12 | 新手引导（跳过/重播/Esc/**看板数据晚到也讲满 6 步**，BUG-185；**卡片在时少讲两步要红**，BUG-202）；**开场自己建一张卡、收尾自己删**（v2.22.29，BUG-205——以前靠别的用例留下的卡，库里干净了引导那两步就无从谈起） |
| `ai-degrade.mjs` | 3 | 未配 Key 的降级表现 |
| `xss-markdown.mjs` | 10 | Markdown 渲染 XSS（跑仓库真实源码） |
| `authz.mjs` | 26 | 接口级越权（外人打各读接口必须 4xx） |

**跟着 `run-all --probes` 一起跑的十三支探针**（只出结论/数字；`--gate` 的控件探针单独跑，见文末）：

| 探针 | 断言 | 覆盖 |
|---|---|---|
| `probe-text.mjs` | 12 页小字无真裁切 | 字号/行高在真实数据下的断行 |
| `probe-layout.mjs` | 15 页 0 溢出 0 裁切 | 版面越界 |
| `theme-audit.mjs` | 配色对比度 | 浅色/深色两套主题的文本对比 |
| `cross-team-guard.mjs` | 17 | **跨团队的写接口**（v2.22.30）：注册一个不属于目标团队的外人，逐条打写接口要求全部被拒；同时用管理员打同样的接口要求全部成功（防止把门焊死）。`authz.mjs` 只打读接口，写路径以前一条用例都没有 |
| `bounds-guard.mjs` | 20 | **分页边界与导出**（v2.22.33 / BUG-218、219）：`authz` 管"能不能看"、`cross-team-guard` 管"能不能写"，没人管**"一次能要多少、发出去的文件是什么"**。8 条坏参数（`size=100000/2147483647/-1/0/null`、`page=null/0/-5`）要求**被拒且有话说**（不接受 5xx）；4 条"边界内的值照旧能用"（20 / 200 上限本身 / 审计 100 / 通知 20）；6 条其它分页接口（审计 `-1`、`101`、`100`；通知 `100000`、`20`；公告、Webhook）；2 条 CSV（4 个公式标题导出后必须全部转义 + 自己建的 4 张卡删干净） |
| `error-contract.mjs` | 14 | 业务失败的状态码对不对（401/403/404/409/400）、body 是否仍是 `{code,message,data}`、成功路径有没有被焊死 |
| `export-flow.mjs` | 6 | 真点「导出」三个格式 → 真收到 `download` → 真读文件头（xlsx 的 PK、csv 的 BOM+`ID,Key`、json 能 parse）；服务端报错时不落文件 |
| `session-401.mjs` | 7 | 密码错 vs 会话过期说的是不是人话、提示只弹一条、真的回到 `/login` 且说明原因 |
| `attachment-name.mjs` | 5 | 附件下载的文件名：两种名字的响应头、`filename*` 能否还原中文、浏览器最后存成什么名字、探针附件自己删干净 |
| `project-members.mjs` | 34 | 项目成员闭环（v2.22.35）：列表数字是真的 / 有活时移除被拒且不动数据 / 强制移除真改派 / 移除后不能再指派 / 加回来又能指派 / 负责人不能移除或降级 / 三种通知 / 审计含改派条数 / 成员页签在界面上真的存在 |
| `sprint-delete-my-requests.mjs` | 43 | 迭代删除 + 「我的申请」（v2.22.36）：进行中的迭代拒删 / 有活时 409 带真实数量且一行没动 / force 真退回 Backlog / 连带清快照 / 普通成员 403；`/issue-change-requests/my` 只出自己的、带项目名与理由、撤回后变 WITHDRAWN；界面上侧边栏入口对普通成员可见且点得进去 |（**v2.22.46**：`/my` 变成分页对象后，这条按 `data.records` 读 —— 见下面「改返回形状」那节）
| `project-visibility.mjs` | 34 | 项目级可见性（v2.22.37）：团队成员**但不在**项目成员表 → 项目详情/工作项/看板/迭代**全部 403**、项目列表里消失、首页统计归零，**但团队页仍然 200**（请出项目 ≠ 踢出团队）；加回来恢复 200；系统管理员不受影响；设成**团队管理员**后即使不在成员表也能进（管得着），取消后又进不去；界面上项目列表页真的找不到它 |
| `account-lifecycle.mjs` | 62 | **账号生命周期**（v2.22.38 / BUG-231~232）：停用后旧 token **下一次请求就 403/1007**（不用等 24h 过期）、登录回 1007 而不是「密码错误」、重复停用/恢复都是 409、不能停自己、当事人收到通知；删除的三条前置各被拦一次且**账号没被半截删掉**（群主 1010 / 项目负责人 1011 / 手上有活 1012 带真实条数），`force` 后工作项变「未指派」+ 返回 `keptHistory`；删除后旧 token 401/1008、已删账号登录说「账号已被删除」、**用户名不能再用且说明原因**、再删一次 1008、列表里不再出现；**转交是唯一的出路而且真的能走通**（团队转交 → 项目转交 → 删掉）；团队管理员只看得到自己团队的人、停范围外的人 403、**停系统管理员 403**（权限不倒挂）；自助注销密码错 401 且什么都没删、密码对则 200 且 token 立刻失效；界面上「账号管理」打得开、写明停用与删除的区别、已删除的人不出现 |
| `recycle-retention.mjs` | 55 | **保留期策略**（v2.22.42 / BUG-238~240）：默认**没开**自动清理且不给"下次执行时间"；关着时界面写"未开启 · 数据不会自己消失"；计划里能看见"哪一条、过期几天、还剩几天、提醒过没有"；**预览一条都没删**；普通成员看不到策略、点不动"现在清理一次"（403 并说清为什么只给系统管理员）；`?size=0` 真的 400；真跑之后墓碑没了、恢复 404；**台账能追回这一条**（何时删/手动还是自动/谁点的/连带删了几个工作项与看板列/没提前通知会如实写"未提前通知"）；审计留 `PURGE_RUN`；再跑一次计划里没有它了 |
| `change-request-loop.mjs` | 51 | **变更申请闭环**（v2.22.43 / BUG-241~242）：提交后**真的有人知道**（负责人收到「等你审」且正文写清改了哪个字段，申请人自己不会收到）；同一张卡待审期间再提 → 409 且说清是谁挡着；**三类身份三个按钮**（申请人只有「撤回」、负责人「通过/作废」、旁观成员一个都没有）由 `canApprove/canWithdraw/canVoid` 决定；`reviewerHint` 点名「会收到通知的审批人」；**作废**这条中性路（必须写原因 400、自己不能作废 400 指路「撤回」、旁观者 403、负责人 200 且状态是 `VOIDED` 不是驳回）、申请人收到「可以重新提交」、审计留 `CHANGE_VOIDED`；**作废之后那张卡真的能重提**（不再 409）；**人走了**（停用）他名下 PENDING 自动作废 + 审计写条数 + 别人能接手；「我的申请」按状态筛（全部 / VOIDED / PENDING 各只给自己的）；**浏览器里比按钮**：负责人打开那张卡看得到「通过·作废」看不到「撤回」，申请人反过来。
| `change-request-resubmit.mjs` | 40 | **基于这条重提**（v2.22.44 / BUG-243~244）：被驳回的申请能拿到草稿（原字段 + 现在该基于的版本 + 上次驳回说明）；拿草稿直接重提 → 200 且真生效；要改的字段已经生效 → `canResubmit=false` + 「不用重提」；期间被人改过 → `DRIFTED` 且写出现在值；又有一条待审时不给按钮；待审/已通过直接 400；工作项被删 → 404 并如实说「跟着一起删掉了」；被请出项目 403；**浏览器里**：卡片有「基于这条重提」、「我的申请」点重提会跳回那张卡（URL 里 `issue=` 与 `resubmit=` 都在）、自动弹窗、写着「之后被人改过」与**现在**的值、标题框预填原申请的值。
| `my-requests-paging.mjs` | 50 | **我的申请分页**（v2.22.46 / BUG-250）：接口**声明了** `page`/`size` 却从没读过 —— `?page=1&size=2` 修前吐 25 条 / 13094 字节，`?page=2&size=2` 还是那 25 条；`?page=0&size=0` 是 200。现在：一页 10 条、三页 10/10/5 **无交集且并集 25**、翻过头空页但 `total` 照给、`size=0`/`size=101`/`page=0` 都是 400 带中文说明、`/my/counts` 给出全部/待处理/已通过/已驳回/已撤回/已作废、撤回一条后 `pending 24 / withdrawn 1`；审批申请同样分页（相对基线断言）；浏览器里页签角标 25、「待处理 24」、分页器「共 25 条」、第 2 页只剩 5 行且不重复、筛「已撤回」时「共 1 条」、审批管理页那个入口也有分页器 |
| `issue-recovery.mjs` | 20 | 工作项恢复。验证丢失原列、迭代、过期选项、并发删除和恢复后回读。 |
| `completion-gate.mjs` | 34 | 验收与完成。加载演示账号后执行 `node e2e/run-all.mjs --probes --only completion-gate`，核对四轮并发验收、三种完成入口、终态选择、当日日报和结项回读。 |
| `delete-restore-history.mjs` | 55 | **删卡恢复历史**（v2.22.45 / BUG-245~249）：删一张有全套历史的卡，**评论/附件/版本/变更申请/验收一行不少**（以前 `IssueService#delete` 把它们物理删了）；墓碑期间接口全 404 但**文件还在**；恢复后附件能下载出**原正文**、变更申请仍是**驳回状态**、子任务 `parentId` 没被偷偷解开；**彻底删除**才真删行 + 删磁盘文件 + 清真通知，并回报 `removedFiles`；清理台账里有这一行且写着「手动」；界面上删卡确认框说的是实话、恢复提示说「连同从属记录 2 条一起回来」、台账抽屉能看到「文件 N」、`/issues/{id}` 落地页 404 指路回收站 |
| `recycle-bin.mjs` | 74 | **回收站**（v2.22.41 / BUG-236~237）：删掉的项目在回收站里能看见且**说清谁删的、什么时候、还剩几天**；**恢复回来是完整的**（看板列数与之前一致、迭代回来、两张卡回来、成员关系还在 —— 这条就是"删除没砍数据"的证据）；恢复只还原"同一次删除带走的"（**同一秒内删两次也一样**，那是 BUG-237）；单独删的卡能恢复、删掉的迭代能恢复且燃尽数据还在；类型写错 → 400 并列出可选值；墓碑不在 → 404「可能已被彻底删除」；普通成员恢复别人的 → 403 且他自己的回收站里**看不到别人的**（0 条）而管理员看得见；彻底删除逐项回报删了多少行、删完连回收站都查不到、审计留一条 `PURGE`；界面上「回收站」三页签带真实计数、列表里看得见墓碑、页面写明"到期不会自动清理 / 彻底删除不可恢复" |
| `sprint-close.mjs` | 54 | **迭代收场**（v2.22.40 / BUG-234~235）：预检给出真实数字（未完成 2 / 已完成 1 / 有下个迭代）；默认退回 Backlog 且 `movedIssueCount=2`、**已完成的那张卡留在本迭代**、**看板列不动**；选 NEXT 真进下个迭代；选 NEXT 但后面没有迭代 → 409 **且一张卡都不许动**；选 KEEP → `keptIssueCount=1` 且卡留下；移到别的项目的迭代 → 被拒且卡没被搬走；非法去向 → 400 并列出可选值；已完成再完成 → 409；完成时拍快照 + 审计 `SPRINT/COMPLETE` 带条数；老接口 `complete-migration` 同口径且**不再搬列**；界面上点「完成」弹的是真选择框（三选一 + 真实数字 + "不会动看板列"），**不再出现那句假话**，点完迭代真的 `COMPLETED` |
| `handover.mjs` | 39 | **离职交接**（v2.22.39 / BUG-233）：停用的账号**新建 / 改派都拒绝**且文案指路「账号管理 → 交接」；默认搜索查不到他、`includeDisabled=true` 查得到且带 `DISABLED`；交接三条护栏（交给自己 400 / 交给已停用的人 409）；交接回报 `movedIssueCount=2` 与项目名；交接后**他名下 0 个、接手人名下 2 个**；看板上那两张卡的指派人换成接手人且 `assigneeStatus=ACTIVE`；接手人真能打开看板并推进卡片；双方各一条通知 + 审计 `HANDOVER` 带条数；**接手人不在项目里**时：先摘掉他（403）→ 交接后 `addedProjectCount=1` 且他能打开了（200）；界面上「交接」按钮与弹窗文案 |
| `console-clean.mjs` | 2 | 控制台噪声（v2.22.30）：5 个页面 0 条违规。以前**每个页面**都在报 unload 权限策略违规，多到没人看 |
| `probe-touch-drag.mjs` | 25 | **触屏手势四件事**（v2.22.21/22/24/29）：CDP 真触摸事件 touchStart/Move/End。① 桌面视口：长按拖列 → 顺序变、库里 `sort_order` 跟着变、收尾写回；② 移动视口（820×1000 + hasTouch）：横划列头 = 滚动而不是换列、长按 300ms 仍能换列（BUG-195）；③ 卡片段：轻扫卡片**不许**被拖走（BUG-197）、长按 300ms 拖卡能换列（以库为准），自建的卡收尾必删；④ **缺陷泳道段（v2.22.29）**：先关掉引导遮罩（否则点击/触摸都被吃掉）→ 切到「缺陷」Tab → 6 条泳道都渲染出来 → 轻扫缺陷卡 180px **不许**改状态 → 长按 300ms 拖到相邻泳道，库里 `bugStatus` 跟着变（相邻才合法：缺陷状态是单向门禁）；同时断言**投放区覆盖整条泳道**（列表 ≥100px，防 BUG-204 回退）。落点一律取**列表本体**（`.board__column-body` / `.bug-column-body`），不是整列的 box——拿整列算会落到列表外面，量出来就是「拖不动」的假缺陷 |

> v2.22.50 起，任务和缺陷的短列表按实际高度取中点，避免在列表下边界外松手。长列表仍用原有偏移，回读列编号或缺陷状态判定结果。

> `probe-touch-drag` 的三个坑：① 必须先关新手引导（`driver-overlay` 会把触摸全吃掉，
> 第一版探针因此 2/4，差一点写成"触屏拖不动列"）；② 移动视口**别开 `isMobile`**
> （本页没有 viewport meta，会被按 980 缩放；390 宽时看板只剩 120px，列头中心落在视口外，
> 触摸事件直接丢光）——用 `820×1000 + hasTouch`；③ 它自己会改列顺序，**收尾一定写回**。

**不进 `run-all` 的验证（需要两台后端）**

```bash
node e2e/two-instance-presence.mjs            # A:8080 / B:8081 共用一个 Redis

# 跨实例「写」探针（v2.22.15）：两个进程共用一个 MySQL，一半请求打 A、一半打 B
# 前置：两台后端都起着（:8080 / :8081）+ 灌过 tools/seed-load.sql（脚本会自己找「压测团队」）
MYSQL_BIN=/path/to/mysql MIMO_DB_PASSWORD=*** node e2e/perf-multi-instance.mjs --concurrency 20
node e2e/perf-multi-instance.mjs --concurrency 30 --rounds 2   # 更狠一档
node e2e/perf-multi-instance.mjs --keep                        # 留着造出来的卡，方便手动看
node e2e/two-instance-presence.mjs --local    # 反向对照：探针实例用 MIMO_REALTIME_STORE=memory
```

`two-instance-presence.mjs` 用 STOMP 客户端连 B 实例，然后问 A 实例的
`/teams/{id}/presence`、通过 A 发团队聊天，验证"跨实例在线"与"跨实例广播"；
`--local` 模式把 A 换成进程内实现，同样的两项**应当不成立**——用来证明测的是真共享。

#### `perf-multi-instance.mjs` 断言什么（v2.22.15）

跨实例**写**路径：一半请求打 A、一半打 B，两个进程共用一个 MySQL。五个场景 13 条断言：

| 场景 | 断言 | 为什么不是"看着像"就行 |
|---|---|---|
| S1 抢编号 | 库里行数对得上、编号唯一、编号连号 | 判据**以库为准**（按标题回查 `issues`），不信响应——上一轮 BUG-180 就是响应丢了、库里其实全在 |
| S2 抢排序位（不同位置） | 全部落到目标列、列内排序位不重复 | 位置对不上是并发挪动的必然结果，只作观察行打印，不当断言 |
| S2b 抢同一个位置 | 全部成功且**不留并列排序位** | 两个进程同时钉第 0 位，是"同列插入被串行化"这件事的最小复现 |
| S3 抢同一张卡 | 不 500、连接不断、最终列与状态自洽、计时没被写坏 | 同一行被两台机器抢着改，最终状态必须能自圆其说 |
| S4 混合移动 | 全部成功、死锁 +0、一次移动仍只落**一条**活动日志 | 日志放大是写路径最容易被忽略的退化 |
| S5 AI 额度 | 两台实例报的「已用次数」都等于库里那次 | 限额记在进程里时两台各报各的（BUG-181） |

跑之前要有：两台后端（`MIMO_API_A` / `MIMO_API_B`，默认 `http://localhost:8080/api` 与 `:8081/api`）、
一个 MySQL 客户端（`MYSQL_BIN`）、库里的「压测团队」（`tools/seed-load.sql`）。没有「压测团队」时脚本
**直接 exit 2**，不会去动真实项目。跑完会删掉自己造的卡（`--keep` 可保留）。

> **套件不是彼此独立的**：它们共用同一个开发库。曾经出现过"单独跑绿、连起来红"——
> `admin-flow` 挑了"最后一个成员列"，而别的套件注册的空闲账号正好排在最后（BUG-118）。
> 所以：① 选择器别假设"最后一个是什么"；② 用例崩了之后再跑，先清残留；
> ③ 新套件尽量自造数据、自己收尾。

### 全新环境预热（`seed-fresh-db.mjs`，v2.22.2）

> **v2.22.29 加了一步：基线卡。** 项目里一张工作项都没有时，它补两张 `基线任务-1/2`（放进第一个非终态列，
> 幂等——有卡就不动）。为什么：好几套用例要拿一张真卡当锚点（引导讲 6 步、点卡片开详情、有卡的列删不掉、
> 拖卡换列、AI 润色失败不改正文），而空库默认是"三列、零卡"。以前它们能过，是因为前面的套件**留下的卡**
> 正好当了锚点；一旦有人给那些套件补了收尾删卡，整套立刻红一片（CI #107，见 bug-log BUG-205）。
> 结论：**基线数据该由预热脚本负责，用例自己造的数据自己删**——别靠"别人留的垃圾"。

e2e 全家都假定「团队 1 + 项目 1 + 三列看板（待办/进行中/已完成）」。本机库是几个月长出来的，
空库上直接跑会从第一步就红——所以 CI 与任何新环境先跑这个：

```bash
# 前提：后端已启动（空库会自动建表），且已灌过演示账号
mysql -u mimo -p mimo < backend/mimo-app/src/main/resources/db/seed-demo.sql
node e2e/seed-fresh-db.mjs          # MIMO_API=http://127.0.0.1:8080/api 可改地址
```

它全程走真实 HTTP 接口、不碰 SQL，幂等：管理员能登录（由后端 `MIMO_BOOTSTRAP_ADMIN_*`
在启动时创建）→ 团队取第一个或建一个 → 项目取第一个或建一个 → 踩出看板列与 STORY 工作流，
最后打印 `teamId` / `projectId` 供和用例里的硬编码对账。

> 团队 id 不是 1 时它会**明确警告**：那种库不是"干净库"，用例里的 `teamId=1` 会对不上，
> 要用干净库或者改用例——别默默改数字。

### 把 CI 的步骤在本机演一遍（v2.22.2 的做法，建议照抄）

`.github/workflows/e2e.yml` 长期"写了但没跑过"。演练方式不是读 YAML，而是**按它的命令在本机执行**：

1. 起一个独立的空 MySQL 实例（别用开发库）：`mysqld --initialize-insecure --datadir=<新目录>`，
   起了之后按 docker-entrypoint 的方式建库建号（`mimo` / `mimo123`）；
2. 用 `MIMO_DB_URL` 指过去、`MIMO_REALTIME_STORE=memory`、`MIMO_BOOTSTRAP_ADMIN_*` 打开空库引导，起后端；
3. 确认它**自己**建出 38 张表（少一半就是迁移链断了）、`admin/123456` 能登录；
4. 灌 `seed-demo.sql` → `node e2e/seed-fresh-db.mjs` → `node e2e/run-all.mjs --probes`。

这一轮演练第一天就撞出三个必崩的坑（建表脚本从没执行 / 启动期 Runner 顺序未定 / 空库没账号，
BUG-123~125）。所以：**改 CI 配置时，先把里面的命令在本机跑一遍**，
"看起来对的 YAML"和"能跑的 YAML"是两件事。

### 跨平台：Windows 开发机 ↔ Ubuntu runner（v2.22.2 体检，v2.22.3 真机确认）

跑不了 CI 的时候，至少把**静态能查的差异**查干净。这套用例现在的规矩：

| 规矩 | 为什么 |
|---|---|
| 不写死盘符/绝对路径 | 模块位置一律 `PLAYWRIGHT_MODULE`，没有就退回包名 `playwright`；写死 `C:/…` 的结果是 CI 上报 `MODULE_NOT_FOUND`，看不出真因 |
| 不 require 仓库内的相对文件 | 大小写敏感的文件系统上，`../Views/x.vue` 在本机能过、Linux 上 import 失败 |
| 子进程用 `process.execPath` | 不依赖 `node` 在 PATH 里、不依赖 `shell: true` 的引号规则 |
| 行尾 LF 由 `.gitattributes` 钉住 | `core.autocrlf` 是每台机器的设置，靠自觉就会有人提交 CRLF；`\r` 混进 `textContent` 断言里就是永远不等的假红 |
| 少用固定毫秒等待 | 等待条件（元素可见 / id 出现）比 `waitForTimeout` 稳，慢机器不会假红 |

`.github/workflows/e2e.yml` 那边同步加了两处：`docker exec` 取表数后 `tr -dc '0-9'`
（多一行 warning 会让 `[ "" -lt 30 ]` 报 `integer expression expected`），
后台进程用 `nohup`（否则 step 结束时被 SIGHUP 带走，表现成"上一步成功、下一步连不上"）。

### CI 实跑记录（v2.22.3，这一格不再是空的）

| 项 | 实测 |
|---|---|
| Run | [#8](https://github.com/Oo7350/mimo/actions/runs/45926155601)（`workflow_dispatch`，`5747663`）+ [#9](https://github.com/Oo7350/mimo/actions/runs/45928085911)（`push`，`e9a1219`） |
| 结论 | **两次都 success**，35 个 step 全绿（skipped 的只有「失败时留存日志」，它只在 failure 时跑） |
| 总耗时 | **8 分 36 秒** / **8 分 57 秒** |
| 空库建表 | 自检通过（门槛 ≥30，本地实测 38） |
| 后端单测 | 31 秒（225 项） |
| 前端依赖+类型检查+构建 | 56 秒 |
| Playwright 安装 | 19 秒（`1.65.1` + `--with-deps chromium`） |
| **全量 e2e** | **5 分 41 秒 / 5 分 43 秒通过**（当时 15 套 153 条 + 3 探针；v2.22.16 变成 16 套 170 条）） |

> 怎么自己查（不需要 token，仓库是公开的）：
> `https://api.github.com/repos/Oo7350/mimo/actions/runs` 看列表，
> `…/actions/runs/<id>/jobs` 看每个 step 的 `conclusion`。
> 本机用 curl 走代理会被挡（403），用 web_fetch 或浏览器直接打开就行。

CI：`.github/workflows/e2e.yml`，**已在真实 runner 上跑通**（v2.22.3 起三次全绿，
见上表与 bug-log）。v2.22.4 起是两个 job：

| job | 干什么 | 说明 |
|---|---|---|
| `e2e`（19 step） | 原链路 + 末尾「造量级数据 → 性能探针 → 清量级数据」 | 探针只出数字、**不设门槛**（机器规格会变，设成红线只会随机红） |

> **v2.22.15 实测（run #70，`3e53193`）**：`e2e` **10m23s** 全绿（含「并发探针」当门槛），
> `two-instance` **2m01s** 全绿——新加的「装 mysql-client → 灌量级数据 → 跨实例写探针 → 清理」
> 四步第一次在真实 runner 上跑过，探针是**门槛**（不通过即红）。
| `two-instance`（13 step，`needs: e2e`） | mysql + redis 两个 service，jar 从主 job 的 artifact 取回，起 8080/8081 两个后端共用一个 Redis，先跑 `two-instance-presence.mjs`（跨实例**读**：在线 + 广播），再跑 `perf-multi-instance.mjs --concurrency 20`（跨实例**写**，v2.22.15 起**当门槛**） | 单独一个 job：主回归跑的是 `store=memory`，两种语义混在一个进程里会互相干扰。写探针需要 `mysql-client` 与量级数据，所以那两步先装客户端、灌 `tools/seed-load.sql`，跑完用 `tools/cleanup-load.sql` 收尾（`if: always()`） |

**v2.22.4 的第一次真实跑（run #12）**：主 job 8 分 35 秒全绿（含量级数据 + 探针三步），
`two-instance` **红在第 7 步「灌演示账号」**——我把顺序写成了"先灌种子再起后端"，
而空库的建表是后端启动时 `MigrationRunner` 干的活，于是 1 秒内
`Table 'mimo.users' doesn't exist`，后三步 skipped（BUG-130）。

**第二次（run #13）**：重排顺序后主 job 反而红了——「建表结果自检」只数到 **25 张表**（应 38），
而「启动后端」那步是绿的：Spring Boot **先开 HTTP 端口、再跑 `ApplicationRunner`**，
迁移跑到一半 `users` 表就存在了，`AdminBootstrap` 与登录都正常，
于是"能登录"被当成了"库建完"（前三次全绿只是迁移够快凑出来的时序运气，BUG-131）。
现在两处就绪判定都改成：`grep -q "\[MigrationRunner\] 全部迁移完成"`（这是迁移循环之后打的最后一行）
**且** 登录接口能过；自检改成"最多等 60 秒、最后一次不达标才红"，失败时打印
`MigrationRunner` 日志与现有表清单（它不写迁移记录表，只打日志）。

> 中间走过一段弯路，记在这里免得再走一遍：第一次修（BUG-131）改成了
> `grep -q "Started MimoApplication"`，理由是"这句在 Runner 之后才打"——**这个理由是错的**。
> 本地空库实测：`Started MimoApplication` 在 `14:25:07.737`，最后一条迁移
> `[MigrationRunner] 全部迁移完成` 在 `14:25:15.345`，**早了 7.6 秒**（BUG-134）。
> 那几轮 CI 还能绿，是因为下一步自检自带 60 秒轮询在兜底。

> 两条结论：① **步骤顺序在 workflow 里就是依赖关系**（建表 → 种子 → 用例），不是排版，
> 照旁边已经绿的 job 抄顺序比自己再想一遍快得多；② **"服务能响应"不等于"服务准备好了"**，
> 就绪信号要选"依赖全部完成之后才出现"的那一个，而不是"最早能用的那一个"。

**第三次（run #14，commit `76b2a11`）两个 job 都绿**：

| job | 耗时 | 结果 |
|---|---|---|
| `e2e`（19 step） | 8 分 45 秒（04:49:43 → 04:58:28 UTC） | success，含「造量级数据 → 性能探针 → 清量级数据」三步 |
| `two-instance`（9 step） | 2 分 1 秒（04:58:30 → 05:00:31 UTC） | success，跨实例在线 + 跨实例广播在真实 runner 上首次通过 |

> 探针那一步现在**会红**：只要有接口没跑通就非 0（`--only` 没匹配也非 0），
> 所以它绿就等于"18 个接口都真跑到了"。慢不报错这条仍然保留。

**第四次（run #16，commit `c495897`）主 job 绿、`two-instance` 红**：

| job | 耗时 | 结果 |
|---|---|---|
| `e2e`（20 step） | 8 分 16 秒 | success（建表自检 38 张表 + 造量级数据 + 探针 + 清数据） |
| `two-instance`（11 step） | 4 分 33 秒 | **failure**：`实例 8081 180 秒内未就绪` |

两个实例是**同时**起的，都在对空库跑同一条迁移链——撞上就按"已存在"跳过，谁也不能保证
自己那份完整（BUG-135）。本地用同一个 jar、同一个空库、同样的并发顺序起了两遍，两个实例
各 21 秒就绪，**没复现**，所以这条只能写成"竞态、不是必现"。修法：**串行启动**——
先起 8080、等它 `[MigrationRunner] 全部迁移完成` 且能登录，再起 8081。

排查这一红还推翻了上一轮的结论（BUG-134）：CI 原来等的 `Started MimoApplication`
比迁移跑完**早 7.6 秒**，之前几轮全绿是下一步自检的 60 秒轮询在兜底。现在两个 job 都等
`[MigrationRunner] 全部迁移完成: N 个脚本` 这一行——它是 `MigrationRunner` 循环之后打的最后一句，
而且自带"跑了几个"，比"出现过某句"更结实。

**第五次（run #17，commit `65d9c92`）修完就都绿了**：

| job | 耗时 | 结果 |
|---|---|---|
| `e2e`（20 step） | 9 分 34 秒 | success（「启动后端」13 秒、「建表结果自检」0 秒——真信号等到就是建完了） |
| `two-instance`（11 step） | 1 分 44 秒 | success（串行启动后一次通过，比 #14 的 2m01s 还快） |

接着 run #18（只改文档）又在 e2e 步骤红了一次，且**读不到原因**（BUG-136）——
于是 e2e/双实例两步都加 `tee` 落盘 + `::error::` 注解（红了直接把失败套件那几行写进注解，
匿名也能看），`ai-degrade.mjs` 失败时还会打印"停在哪个 URL、页面上有什么字"。

**run #21（`1889010`，还是只改文档）又红**，但这次注解直接给出了答案：
`▶ 工作流守卫（workflow-guard.mjs）... 失败 6/7（40s）`——平时是 13 条，条数变少说明某段中途抛了
（**BUG-137**：`dragCard()` 拖完写死 `waitForTimeout(2200)` 再读 `.el-message`，共享 runner 上读不到提示）。
修法：新增 `dragAndWaitForTip()` 改**等条件**（最多 5 秒），越界拖拽与「允许的移动」各加一次
**明确的重试**并在 detail 里写「拖了两次」；注解的 grep 也补上 `FAIL ` 行。本地改动前后各连跑 5 次/3 次，全 8/8；**run #22（`f60d871`）两个 job 全绿**（整体 10 分 53 秒）。

**第六次（run #20，commit `25cf904`）双绿**：`e2e` **8 分 08 秒**（启动后端 9 秒、自检 1 秒、
e2e 本体 5 分 39 秒），`two-instance` **1 分 49 秒**（串行启动 24 秒完成两个实例就绪）。

### 量级验证：先造量，再量（v2.22.4）

开发库常年 3 个用户 / 20 个工作项，所以"性能没问题"这句话以前**没有任何数字支撑**。
现在这套是配套的两个文件加一个探针：

```bash
mysql -u mimo -p mimo < tools/seed-load.sql      # 100 用户 / 5 项目 / 500 工作项 / 5000 活动日志
node e2e/perf-probe.mjs --iters 10               # 21 个读接口的 p50 / p95 / max（含审计页 2 条 + 按对象查历史）
mysql -u mimo -p mimo < tools/cleanup-load.sql   # 清干净（跑全量 e2e 前必须清）
```

- 压测数据全挂在独立「压测团队」下，**不掺演示数据**；`cleanup-load.sql` 按团队/项目整块删。
- 探针自己找数据：有「压测团队」就用它，没有就退回演示项目——这时会明确打印
  "本次只代表空库基线，别拿它下结论"。
- 退出码：**慢不报错**（`--budget` 才拦），但登录失败 / 有接口没跑通 / `--only` 没匹配一律非 0。
  第一版写成"永远退出 0"，登录失败也是一片绿——那是 KNOWN-024 老毛病的翻版，已改。
- 数 SQL 条数用 `SHOW GLOBAL STATUS LIKE 'Com_select'` 前后差值（`mimo` 账号没有 SUPER，
  `general_log` 开不了）；找热点用 `jcmd <pid> Thread.print` 在压测中采样线程栈。
- 实测结论（同一份数据、10 轮）：`/workbench/team` 100 成员 **606→28 条 SELECT、540→125ms**；
  `/reports/stats` **40→8 条**；其余 16 个接口均 < 60ms。

> 一条踩过的认知：**"分页了"不等于"没白干"**。全员任务流早分了页（每页 8 人），
> 但它仍然把所有成员 × 所有工作项算了一遍——分页只省带宽，不省查询。

### 写路径：`perf-write.mjs`（v2.22.9 新增）

读探针可以随便乱打（幂等、不改库），写探针不行——它**真的改库**，所以单独一个文件：

```bash
mysql -u mimo -p mimo < tools/seed-load.sql              # 前置：要有「压测团队」+ load* 账号
node e2e/perf-write.mjs --iters 20                       # 8 个写接口 + 按 (action,targetType) 分项的写放大
node e2e/perf-write.mjs --iters 5 --keep                 # 保留造出来的工作项（默认删掉）
mysql -u mimo -p mimo < tools/perf-cleanup-write.sql     # 物理清（接口删除只是逻辑删除）
mysql -u mimo -p mimo < tools/cleanup-load.sql           # 再清量级数据
```

- **第一纪律**：库里没有「压测团队」就 `exit 2`，绝不往演示库写脏数据。
- 量 **8 个**接口：新建 / 更新 / 移动 / 评论 / 记工时 / 删除 + **提交验收 / 通过验收**，各取 p50 / p95 / max。
  验收那两条要用**两个身份**（`IssueReviewService` 拦住"不能验收自己提交的结果"）：
  探针登 `load001` 提交、再用 admin 通过，所以压测账号必须存在。
- 写放大按 **`(action, targetType)` 分项**，每行对着代码里一个写入口。为什么不按 action 汇总：
  第一版只查 `action=COMMENT` 得到 **0 条**，差点写下"评论不写活动日志"——评论其实是
  `CommentController` 注解记的 `CREATE + targetType=COMMENT`，跟"新建"撞在同一个 action 上（BUG-158）。
  现在每步都是 **1.00**、记工时 **0.00**；任何一行 **> 1** 就是"同一件事被记了两遍"。
- **删除 ≠ 清场**：`DELETE /issues/{id}` 是逻辑删除（`deleted = 1`，行还在）。跑完必须用
  `tools/perf-cleanup-write.sql` 物理清——v2.22.9 第一次就栽在这上面：三轮之后 issues 619→689 行，
  下一轮读探针 85→140→155ms，差一点误判成"删索引把读搞慢了"（BUG-156）。
- **时间窗不能用 UTC**：库里 `created_at` 是本地时间，探针若用 `toISOString()`，
  在中国机器上等于把窗口往前挪 8 小时，"本轮 629 条"其实是"最近 8 小时 629 条"（BUG-155）。

### 查询次数：`query-probe.mjs`（v2.22.10 新增）

`perf-probe` 量毫秒，`query-probe` 量**条数**——「一个请求到底查了几次库」。
接口可以很快但每次打 60 条 SQL（数据再长一点就塌），也可以很慢但只查 2 条（那是索引或计算的问题）。

```bash
mysql -u mimo -p mimo < tools/seed-load.sql       # 前置：有「压测团队」数字才代表量级
node e2e/query-probe.mjs                          # 26 个接口，按查询条数倒序
node e2e/query-probe.mjs --only workbench         # 只量名字/路径匹配的
node e2e/query-probe.mjs --budget 5               # 任一接口 > 5 条就 exit 1（默认不设门槛）
mysql -u mimo -p mimo < tools/cleanup-load.sql
```

- **怎么算的**：`SHOW GLOBAL STATUS` 里 `Com_select / Com_insert / Com_update / Com_delete`
  在一次请求前后的差值。前提是**单请求串行**（探针自己就是一个客户端），跑的时候别开别的写入。
- **为什么要连 mysql 客户端**：它得自己读全局计数器，所以认 `MYSQL_BIN`（本机路径见仓库外的
  `LOCAL-ENV.md`）、`MIMO_DB_USERNAME` / `MIMO_DB_PASSWORD`（密码走 `MYSQL_PWD`，不落命令行）。
  连不上或半路有接口 4xx/5xx 都 `exit 2`——尺子自己坏了要先修，别把数字当真。
- **判据是量出来的**：≤5 正常（鉴权 + 主查询 + 几个计数）、6~9 偏多、≥10 要解释。
  一行「≥10」有两种含义：N+1（列表里每条又查一次），或者权限判定被反复调用——看差值随数据量变不变就能分辨。
- **v2.22.10 靠它挖到的**（压测数据、7 个项目）：`/projects/my` 17 条（每个项目各查一次用户+团队）、
  `/workbench/team` 28 条（其中 7 条是逐项目查看板列）、`/analytics/{id}/cfd` 17 条（**读接口在写库**：
  每次请求 DELETE + 4 条 INSERT 重算今天快照）。修完分别是 **5 / 22 / 6**。
- **它不进 CI**：CI 的 runner 上没有 mysql 客户端、也没有灌好的量级数据；本地量、把数字写进文档比较划算。
- **v2.22.11 又量了一次**（权限判定改成"一次请求只问一次"）：`/workbench/team` **22 → 19**、
  `/workbench/my` **21 → 20**。单看总量降得不多，因为这两个接口本来就不是 N+1——省下来的是
  "同一件事被问 3 遍"（同一个 `isSystemAdmin` 在一个请求里被问两次、批量判定算了两遍）。
  条数探针只回答"几条"，**回答不了"哪几句是同一件事"**：
  这一轮另写了临时脚本（读后端日志的 `==> Preparing:` 行，按语句形状分组）才看清
  `user_roles … WHERE r.code=?` 出现了 3 次。它依赖本机日志路径，属于机器专属，留在仓库外。
- **v2.22.12：按形状分组不够，得带参数**。第一版只看形状，于是把 `/workbench/my` 里
  `issues WHERE id=?` 出现 2 次判成"同一行取两次"——带上参数才发现是**工作项与被指派人两行**。
  第二版（`sql-trace2.mjs`，同样在仓库外）把 `==> Preparing:` 与紧随的 `==> Parameters:` 配对，
  按「形状 + 参数」分组，还支持 `--dup`（只看重复）和 `--table issues`（只看某张表）。
  靠它才找到真正的形状：**Controller 鉴权取一次、Service 组装再取一次**（项目/迭代/工作项各有）。
  修完之后（`RowCaches`）这些接口的重复组全部归零：迭代概览 8 → 6、燃尽图 7 → 6、
  工作项详情 8 → 7、速率图 7 → 6、累积流图 6 → 5、我的工作台 20 → 19。
  **教训写在这里**：判断"是不是重复劳动"，只看形状会误判，必须看参数。

### 并发写：`perf-concurrent.mjs`（v2.22.14 新增）

前面几支探针都**一次只发一个请求**。它们能回答"一次写多快""一次查几条"，
回答不了"**同时发生会怎样**"——抢编号、抢排序位、抢同一份快照行、死锁，这些只在并发时才出现。

```bash
mysql -u mimo -p mimo < tools/seed-load.sql        # 前置：要有「压测团队」（没有就 exit 2）
node e2e/perf-concurrent.mjs                       # 20 并发 × 2 轮，默认
node e2e/perf-concurrent.mjs --concurrency 40 --rounds 3
node e2e/perf-concurrent.mjs --keep                # 保留造出来的工作项（默认删掉）
mysql -u mimo -p mimo < tools/cleanup-load.sql
```

| 场景 | 问的问题 | 判据 |
|---|---|---|
| **S1 抢编号** | 同一项目同时建 N 张卡 | 全部成功、编号不重复、**连号**（不因重试跳号） |
| **S2 抢排序位** | N 张卡同时拖进同一列（都插第 0 位） | 都落到目标列、没有失败；并列排序位只作为**观察项**打印 |
| **S2b 串行拖到列顶** | 拖到最上面之后，它是不是第一张 | 列内第一张就是它（这条是串行的，测的是语义不是并发） |
| **S3 抢同一张卡** | N 个请求同时拖同一张 | 不 500、不死锁、最终 `column_id`/`status` 自洽、计时不跳成小时级 |
| **S4 抢快照行** | 一批移动同时进同一项目 | 全部成功、**一次移动仍只落一条 MOVE 日志**、p95 < 1500ms |

- **判据与其它探针一致**：慢、并列、锁等待多——只打印不判红；**"本该成立的事"不成立就 exit 1**。
- **要连 mysql 客户端**（`MYSQL_BIN` + `MIMO_DB_PASSWORD`）：它读 `Innodb_row_lock_waits` /
  `Innodb_deadlocks` 的差值，并直接查库确认"卡到底落在哪一列、日志落了几条"。
- **v2.22.14 靠它挖到的四个 BUG**（都在 `bug-log.md` 同名版本段）：同一项目 20 并发建卡
  **只有 7 个成功、13 个 500**（编号 `MAX+1` 撞唯一键 → 间隙锁死锁 → 漏成 500，BUG-173）；
  同批移动 18/20（交付快照在同一事务里重算，抢锁牺牲用户那次写，BUG-174）；
  "拖到最上面"其实和新位置那张卡并列、界面显示在下面（BUG-175）；挪位之后偶发死锁没有重试（BUG-176）。
  修完后 20 并发 40/40、40 并发 × 3 轮 12/12 全绿。
- **以库为准，不看守不看得见的那一面**（v2.22.14，BUG-180）：S1 的唯一性与"连号"都是按
  `title LIKE 'PERF-C-<本批标记>%'` 回查 `issues` 判的，响应只用来数"产品回了几次 200"；
  `api()` 显式 `Connection: close`，免得 Node 的 keep-alive 复用被服务端关掉时抛的
  `TypeError: terminated` 被算成"并发写失败"（真事：run #67 就因为这个红了，而库里 40 行都在）。
- **它进 CI 当门槛**：主 job 造完量级数据后跑 `--concurrency 20`（先 `apt-get install mysql-client`）。
  和 `query-probe` 不同，它断言的都是"一定要成立"的事，红了就是真问题。
- **BUG-178 是它第二次打红**：同一个脚本，前一天 40/40，第二天把库清干净重新灌量级数据后
  S1 只剩 **9/20**（其余 409）。差别只在于 `issue_key_sequences` 里**有没有那一行**——
  行不存在时，20 条 `INSERT ... ON DUPLICATE KEY UPDATE` 全压在一个还不存在的唯一键上，
  间隙锁互等成死锁。所以**验证并发必须先把库恢复成"第一次"的样子**
  （`cleanup-load.sql` → `seed-load.sql` → 探针），否则量的是"行早就在了"的幸运。
  修法：迁移 `V30` 给所有项目补齐序列行 + 建项目时 `initIssueSeq` + 种子脚本末尾回填，
  另外 `com.mimo.support.ConcurrentWriteRetry` 在事务外重试兜底；重跑 12/12、40/40。
- **单套有看门狗**（v2.22.14，BUG-179）：每套默认 6 分钟上限（`--suite-timeout-ms` 或
  `MIMO_E2E_SUITE_TIMEOUT_MS`，下限 30 秒），到点 `SIGKILL` 并打印「⏱ 超时 N 秒被杀——这套卡住了
  （不是断言失败）」，然后继续跑剩下的套件。以前没有这层，一套卡住会让整套静默挂到 CI 的 45 分钟上限，
  而且那时被"取消"的 run 连注解和产物都没有（`if: failure()` 不覆盖取消）。
- **红了要能看见原因**：CI 的 Actions 日志下载需要鉴权，匿名只有注解可读，所以
  `并发探针失败原因写进注解` 那一步会把 `probe-concurrent.log` 的头几行 + 失败行打成注解
  （run #64 就只拿到一个 `exit 1`，什么都没看出来）。补上之后 **run #65 在 runner 上通过**，与本地 12/12 一致；
  **run #68 起再连绿一次**（`e2e` 9m35s 含并发探针 / `two-instance` 2m06s）。

### 索引这一层：条数降下来之后，要改看执行计划（v2.22.4）

`Com_select` 只会告诉你"几条"，不会告诉你"每条扫了多少行"。606 条压到 28 条之后接口还剩
125ms，剩下的时间全在少数几条"扫得很凶"的查询上，只有 `EXPLAIN ANALYZE` 看得见：

```sql
EXPLAIN ANALYZE
SELECT DATE(al.created_at) d, COUNT(*) c
FROM activity_logs al
WHERE al.action = 'CREATE' AND al.created_at >= DATE_SUB(CURDATE(), INTERVAL 6 DAY)
  AND al.project_id IN (…)
GROUP BY DATE(al.created_at);
```

量级数据不够大时看不出差别，这一轮把活动日志临时放大到 4 万行（近 7 天窗口 3.6 万行）再量：

| 量什么 | 改前 | 改后（`V25__hot_query_indexes.sql`） |
|---|---|---|
| 新建趋势 | 31.4ms，`type=ALL` 扫 40104 行 | **16.4ms**，覆盖索引定位 |
| 移动趋势 | 63.7ms，每项目先捞 7774 行 | **47.2ms**，索引条件下推，每项目 4008 行 |
| `/workbench/team`（关掉/装回索引做 A/B，缓存已热、12 轮） | p95 **387ms** | p95 **141ms** |

- **A/B 必须两个方向都做**：第一次量出 759→177ms（4.3 倍）时缓冲池还是冷的，
  慢里混着"从磁盘读"；反向再量一遍（先撤索引、再装回）才拿到稳的 387→141。
- **同一轮量掉了两个"看着该建"的索引**：`issues (project_id, deleted)` 在 17% 选择性下
  扫表 6.45ms、走索引 7.65ms（更慢）→ 不建；`issues (sprint_id, status)` 在 0.9% 选择性下
  6.47→0.33ms → 建。理由与数字都写在 `V25` 的注释里，省得下次再来一轮。
- **压测数据要长得像真数据**：第一版活动日志的 `detail` 写成 `压测活动 LOAD1-1 #123`，
  于是「移动到终态列」那条趋势查询在压测数据上一行都统计不到，量到的"几毫秒"是**空转**。
  现在 seed 写真实文案（`将 X 移动到 已完成`），末尾还多打一列 `move_to_done` 自证路径有数据。

#### v2.22.9 补的一条：20 万行不算大，100 万行才看得见回表

上一轮"读侧零损失"的结论量的是 20 万行影子表。把同一批查询顶到 100 万行（`tools/bench-activity-scale.sql`，
约 90 秒跑完，两档一起打）才发现问题不是"缺索引"而是**索引最后一列不是排序键**：

| 查询 | 20 万行 | 100 万行 | 换覆盖索引后 |
|---|---|---|---|
| 「历史动态」`WHERE target_type=? AND target_id=? ORDER BY created_at DESC LIMIT 50` | 10.4ms | **248ms**（冷缓冲池 1171ms） | **0.058ms** |
| 审计页「按操作人筛」`WHERE user_id=? ORDER BY created_at DESC LIMIT 20` | 153ms | **211ms** | **0.025ms** |
| 审计页默认翻页 | 0.03ms | 0.04ms | 不变（本来就盖住 `created_at`） |
| 按时间切老数据（归档要用） | 55ms | **181ms** | 不变（唯一随行数线性涨的） |

判据只有一条：`EXPLAIN ANALYZE` 里出现 `Covering index lookup … (reverse)` 才算对；
出现 `Sort: … DESC` + `Index lookup` 就说明它在回表排序。写侧用
`tools/bench-activity-write-ab.sql` 交替三轮验（窄 72.4ms vs 覆盖 63.9ms / 2000 行，**不退化**）。
`V27` 就是这次改动的落地（索引条数没变，两条各加一列）。

## 覆盖范围（`main-chain.mjs`）

| # | 用例 | 断言 |
|---|---|---|
| 1 | 创建任务 | `POST /api/issues` = 200，看板上出现新卡片 |
| 2 | 拖拽到「进行中」 | `PUT /api/board/issue/move` = 200，接口回读列名=进行中、status=IN_PROGRESS、计时已启动 |
| 3 | 发表评论 | `POST /api/comments` = 200，评论内容出现在面板里 |
| 4 | 上传附件 | `POST /api/attachments` = 200，文件名出现在附件列表 |
| 5 | 提交验收 | 验收接口 = 200 |
| 6 | 新建 Sprint | `POST /api/sprints` = 200 |

全流程任何 4xx/5xx 都会让对应用例失败。

## AI 降级用例（`ai-degrade.mjs`）

对应 `bug-log.md` **KNOWN-018**（无 Key 时的提示未验证）。后端没配 `DEEPSEEK_API_KEY` 时：

| # | 用例 | 断言 |
|---|---|---|
| 1 | AI 未配置提示条 | 打开面板即提示，不让用户点一次失败一次 |
| 2 | 对话返回友好说明 | 气泡里是中文说明，不含异常堆栈 / 上游原文 |
| 3 | 润色失败不改写正文 | 只弹错误提示，描述框内容不变、无预览卡 |

第 3 条是回归 `BUG-072`：曾经润色把「服务未配置」当成结果返回，用户点「应用」直接把描述覆盖掉。

**登录是前置条件，必须自己验（v2.22.18，BUG-187）**：CI run #79 上这一套 0/3，三条失败都停在
`url=/login`——「填 → 点登录 → `waitForTimeout(2200)`」这种写法在慢一点的 runner 上会一路走下去，
而"根本没登进去"被伪装成三条业务断言超时。现在 `login()` 最多点 3 次、每次 `waitForURL` 等它真的
离开 `/login`；三次都没走就报 `FAIL 0.登录（前置条件）`，并把「页面上提示了什么」与
「直接调 `POST /api/auth/login` 的结果」一起打出来。故意用错密码跑一遍能自证：
`登录没成功：点了 3 次仍停在登录页（页面提示=「无」；直接调 /api/auth/login → HTTP 200 code=1004 msg=密码错误）`。

## 越权用例（`authz.mjs`）

接口级、不需要浏览器。注册一个**不属于任何团队**的临时账号（`probe-*`），
拿它去打 23 个项目 / 团队 / Sprint / 任务 / 管理端读接口：

| 断言 | 期望 |
|---|---|
| 每个越权目标 | 401 或 403（返回 200 + code=200 即视为泄漏） |
| 成员自己读 Wiki 目录 | 200（防止"一刀切"式修复） |
| 缺少必需参数 | 400 + 具体原因（不能是 500） |

只读，不改任何业务数据（会注册临时账号）。对应 `bug-log.md` KNOWN-017 的越权项与 **BUG-076**。

## 引导用例（`tour.mjs`）

对应 `bug-log.md` 的 **BUG-078~081**。用真实浏览器把引导的完整生命周期走一遍：

| # | 用例 | 断言 |
|---|---|---|
| 1 | 进看板自动出现引导 | 有 popover、有「跳过引导」、进度是 `1 / 6` 这种多步（不是旧的 3 步） |
| 2 | 跳过后无残留遮罩 | popover/overlay 为 0，body 上没有 `driver-active` |
| 1b | 有卡片时引导是完整 6 步 | 页面上有卡片（`.issue-card-wrapper` > 0）时总步数必须 ≥ 6；看板真空时自动通过。**只看步数会骗人**：产品少讲两步和看板本来就空，现象一样（BUG-202） |
| 3 | 跳过不算完成 | `mimo_tour_state.board.status === 'skipped'` |
| 4 | 跳过后页面仍可点击 | 看板卡片能点开（以前这里会整站点不动） |
| 5 | 引导入口常驻 | 账号菜单里始终有「新手引导 · …」三项 |
| 6 | 能重播 | 从菜单启动看板引导，popover 正常出现 |
| 7 | Esc 退出后清理干净 | 无 popover、body 无 `driver-active` |
| 8 | 错页面启动只给提示 | 在首页点「看板实操」→ 不启动、提示"需要在项目看板页启动" |
| 9 | 走完记为完成 | 点完最后一步后 `status === 'done'` |

## Markdown / 邮件正文 XSS 用例（`xss-markdown.mjs`）

对应 `bug-log.md` **KNOWN-011**（修复记录见 **BUG-092**）。这条用例**不需要后端、也不需要前端 dev server**，
只起一个空白页的真实 Chromium，因此在这台没有 MySQL/Redis 的机器上也能跑。

做法是"验行为不验字符串"：

1. 读仓库里真实的 `frontend/src/utils/markdown.ts`，用 esbuild 转成 JS 后**原样执行**（改了源码这里跟着变，不是抄副本）；
2. 渲染结果用 `innerHTML` 注入 —— 与 Vue 的 `v-html` 完全一致；
3. 载荷里塞 `window.__xssFired=true`，注入后等 180ms 再读这个**哨兵**，判断脚本是"真的执行了"还是"只是字符串里出现过"；
4. 同一批载荷跑两个版本：`git show HEAD:…markdown.ts`（修复前基线，**只作对照、不计入退出码**）与当前工作区源码（**这才是断言**）。

| # | 载荷 | 修复前（正则黑名单） | 现在（DOMPurify） |
|---|---|---|---|
| 1 | `<img src=x onerror=…>`（不带引号） | 挡住 | 挡住 |
| 2 | `<img src=x onerror = …>`（等号带空格） | 挡住 | 挡住 |
| 3 | `<svg/onload=…>` | 挡住 | 挡住 |
| 4 | `<details open ontoggle=…>` | **真的执行了** | 挡住 |
| 5 | `![a"onerror="…](x)` | 挡住 | 挡住 |
| 6 | `<math><mtext><table><mglyph><style>…`（mXSS） | 留 `<style>` | 挡住 |
| 7 | `[点我](jav&#x61;script:…)` | 留 `javascript:` 链接 | 挡住 |
| 8 | `<scr<script>ipt>…` | 挡住 | 挡住 |
| 9 | `<style>…url("javascript:…")</style>` | 留 `<style>` | 挡住 |
| 10 | 正常 Markdown（粗体/代码/列表/链接） | 格式保留 | 格式保留（回归项） |

结果写 `e2e/xss-report.md`（已 gitignore）：修复前基线 6/10、当前源码 10/10。
`dompurify` 缺失时先 `cd frontend && npm i`。

## 主线自证用例（`main-chain.mjs`）

不是"每个功能各验一次"，而是**一条链必须首尾相接**：注册一个全新账号，然后只走界面，
从建团队一路走到看报告。链路中间任何一环断掉都会红 —— v2.19.0 的 BUG-099 / BUG-100
就是它首跑（5/9）时抓出来的。

| # | 检查点 | 断言 |
|---|--------|------|
| 1 | 新账号建第一个团队 | 团队列表里能看到，`GET /api/teams/my` 有它 |
| 2 | 团队页建项目 | `GET /api/projects/team/{id}` 里有它 |
| 3 | 项目页建迭代 | `GET /api/sprints/project/{id}` 里有它（要点开日期面板选起止） |
| 4 | 看板建任务 | 卡片出现在「待办」列 |
| 5 | 待办 → 进行中 | 接口回读 `status=IN_PROGRESS` |
| 6 | 提交验收 | 产生 `PENDING` 的 review |
| 7 | 单人团队的死锁有说明 | 详情页出现 `.next-step-blocked`（"团队里除你之外没有别人"） |
| 8 | 从界面邀请第二个成员 | 成员数 ≥ 2 |
| 9 | 管理员从工作台验收通过 | 「待我处理」里有这条 → 点进去通过 → `APPROVED` |
| 10 | 一键标记完成 | `status=DONE` |
| 11 | 项目报告页 | 有「生成报告」入口 |

```bash
node e2e/main-chain.mjs http://localhost:5173   # 11 条，要前端 :5173 + 后端 :8080
```

用例自己注册 `chain<时间戳>` 账号、自己清理（先用新账号自己的权限删项目/团队，删不掉会打警告）。
引导遮罩靠预先写入 `localStorage.mimo_tour_state` 关掉（见下面第 4 个坑）。

## 清库（`cleanup-residue.sql`）

用例会自己造数据。issue 级的都删得干净，但**注册出来的账号、它们建的团队/项目删不掉**——
删项目在本系统里要走审批流程，脚本没有"删掉我刚建的东西"的通道。跑多了开发库会累积
`probe-*` / `chain*` 账号和「链路团队/项目」（KNOWN-023）。

```bash
mysql -umimo -pmimo123 mimo < e2e/cleanup-residue.sql
```

只删带这些前缀/名字的用例数据，不碰 `admin`/`zhangsan`/`lisi` 和真实项目；可重复执行。
**生产库不要执行。**

v2.22.34 补了 §10（附件残骸）：`core-flows` 第 4 步每跑一次会挂一个 `e2e-attachment-*.txt`，
以前只断言"名字可见"、附件从不删，越跑越脏（实测开发库攒了 165 个孤儿文件 / 几十行）。
现在用例自己删（`DELETE /api/attachments/{id}`），脚本也按名字兜底清行，结果多一列
`leftover_e2e_attach`。**SQL 删不掉 `uploads/` 下的文件**：要么走接口删，要么清空整个上传目录
（那里只放附件）。

v2.19.5 补了两件事：

- 删 `sprints` **之前**先删 `burndown_snapshots`（sprint 是物理删除，快照回头就成了孤儿）；
- 末尾加一段全局孤儿收尾：`notifications` 指向已不存在的工作项、`burndown_snapshots`
  指向不存在的 sprint、`delivery_daily_snapshots` 指向不存在的项目，一并清掉。
  结果查询也带了 `orphan_notifications` / `orphan_burndown` 两列，跑完应当都是 0。

## 工作流用例（`workflow-guard.mjs`）

证明"工作流不是装饰"，同时盯住"看不懂"的那两处（v2.19.1）：

| # | 检查点 | 断言 |
|---|--------|------|
| 1 | 设计器不点「编辑」就能看懂规则 | 出现只读概览，规则表 ≥1 行，表头含「谁可以这么做」 |
| 2 | 越界拖拽被拦 | 把 STORY 卡从「待办」拖到「已完成」→ 提示含"工作流不允许"，`columnId` 仍是 1 |
| 3 | 被拦时给方向 | 提示里含「当前可以从这里去：」+ 允许的目标列名 |
| 4 | 允许的移动照常成功 | 拖到「进行中」→ `columnId=2`、`status=IN_PROGRESS` |
| 5 | 节点责任人拦得住（v2.19.6） | 把「待办」责任人设为 admin，纯成员拖 → 提示含"负责"、`columnId` 仍是 1 |
| 6 | 提示点名到人 | 提示含「这一步由「admin」负责」，而不是含糊的"权限不足" |
| 7 | 责任人/管理员能推进 | admin 拖同一张卡 → `columnId=2` |
| 8 | 设计器能给节点配责任人 | 编辑态下节点数 = 责任人下拉数，占位文案含「责任人」 |
| 9 | 看板列能自己标成终态（v2.22.13） | 把「进行中」`PUT /board/column {isTerminal:true}` → `GET /board/1` 里该列 `isTerminal=true`（名字里没有「完成」二字） |
| 10 | 拖进终态列就算完成 | 新建卡从「待办」移到刚标成终态的列 → `code=200`、`status=DONE` |
| 11 | 列改名不改口径 | 把已有的终态列改名 → 重新读看板，`isTerminal` 仍是 `true`（BUG-171 的正题） |
| 12 | 「至少一条评论」拦得住 | 给「待办→进行中」配 `HAS_COMMENT` → 移动被拒，提示含「评论」 |
| 13 | 写了评论就能过 | 加一条评论后同一移动 `code=200` |
| 14 | 不认识的前提条件存不进去（v2.22.18，BUG-186） | 连线配 `["NOT_A_REAL_ONE"]` → `POST /workflow` 回 `code=400`，提示含「不认识」并列出可选值 |
| 15 | 「已到截止日期」+ 没设日期 → 拦 | `DUE_DATE_REACHED` 配在「待办→进行中」→ `code≠200`，提示含「设截止日期」 |
| 16 | 截止日期在未来 → 拦 | `PUT /issues {id, dueDate:+3d}` → 移动被拒，提示含「还没到截止日期」 |
| 17 | 截止日期已过 → 放行 | `dueDate:-1d` → 同一移动 `code=200` |
| 18 | 「至少一个附件」+ 没附件 → 拦 | `HAS_ATTACHMENT` → 移动被拒，提示含「附件」 |
| 19 | 传了附件就能过 | `POST /attachments/upload`（FormData）→ `code=200`，同一移动 `code=200` |

```bash
node e2e/workflow-guard.mjs http://localhost:5173
```

前置：项目 id=1 上配了 STORY 工作流（demo 库是 scrum 模板：待办↔进行中↔已完成）。
用例自己建卡、自己改工作流、结束时把配置改回去，不碰 demo 数据。
9–11 会把某一列的终态标记临时翻转再翻回去，12–19 会给连线加前提条件再删掉——**跑完 demo 项目应与跑前一致**
（`SELECT name,is_terminal FROM board_columns WHERE project_id=1` 可核对）。

> 5–7 那条要**现场注册一个纯成员账号**（`e2e-wfowner*`，以 `ROLE_MEMBER` 拉进团队 1）来验证，
> 不能用 zhangsan / lisi：开发库里他们在 `team_members` 里也是 `ROLE_ADMIN`，
> 而"管理员永远能推进"是设计内的放行口，用他们测出来的永远是放行。
> 注册出的账号由 `cleanup-residue.sql` 按 `e2e-%` 前缀回收。

## 工作流画布（`workflow-canvas.mjs`，v2.22.0）

这一版把"节点必须先是一列"拆掉了，顺带把设计器换成真画布，所以单独一套用例盯住三件事：
画布是不是真能画、自由节点会不会真的落成列（并且**说出来**）、连线上加的前提条件是不是真管用。

| # | 检查点 | 断言 |
|---|--------|------|
| 1 | 设计器是画布 | 编辑态出现 `[data-workflow-canvas]`，节点卡片 ≥3、连线 ≥1 |
| 2 | 节点能拖动 | 拖把手后卡片 `boundingBox.y` 变化 > 40px |
| 3 | 新节点可以先不绑列 | 点「新节点」→ 卡片 +1，卡片上出现「保存后自动建列」 |
| 4 | 拖圆点能连线 | 从「已完成」的 `[data-port]` 拖到新节点 → 连线数 +1 |
| 5 | 连线能加前提 | 点连线（`dispatchEvent('click')`，SVG 描边点不准）→ 面板含「什么情况下才能做」 |
| 6 | 前提下拉里真有 5 条（v2.22.18） | 展开后可见选项 = 5，含「已到截止日期」「至少有一个附件」——**界面给不出选项 = 用户配不出来** |
| 7 | 保存时自动建列并提示 | 接口返回 `createdColumns` 含新节点名，toast 写「为「…」自动创建了看板列」 |
| 8 | 前提存下来了 | 该转换的 `prerequisites` 含 `ACCEPTANCE_DONE` |
| 9 | 看板真的多了一列 | `GET /board/{id}` 里出现该列名，且不是跑之前的列 |
| 10 | 没勾完验收标准拖不进「已完成」 | 提示含「验收标准还有 2 项没勾完」，`columnId` 未变 |
| 11 | 勾完之后同样拖拽能过 | 逐条 `PUT /issues/{id}/acceptance-criteria/{acId}` 勾完 → 拖进「已完成」成功 |

```bash
node e2e/workflow-canvas.mjs http://localhost:5173
```

前置：项目 id=1 有 STORY 工作流（scrum 模板，含「进行中 → 已完成」）。用例**结束时**
把工作流恢复成跑之前的样子、删掉自动建的列与本轮建的卡，所以可以连跑。
唯一会留下的痕迹是工作流 `config` 里节点的 `x/y` 坐标（拖动过）与新增的 `nodeKey`——
这两样在读出侧本来就会自动补齐，不影响行为。

> 踩坑记录：连线是 SVG `path`，Playwright 点元素中心可能落在描边之外，用 `dispatchEvent('click')` 更稳；
> 节点拖动必须抓**左上角的把手**（`[data-drag-handle]`），因为卡片里全是 input / select，
> 整卡 `mousedown` 会被它们的 `@mousedown.stop` 吃掉。

## 看板列设置（`board-column-settings.mjs`，v2.22.16）

看板上终于能改列了（改名 / 终态开关 / 新建 / 删除）。这一套盯的是**界面说的和库里存的是一回事**，
尤其是"改名不会改变终态语义"这条——v2.22.13 之前终态是按列名猜的，把「已完成」改成「已发布」
整列就不再算完成（BUG-171）。

| # | 检查点 | 断言 |
|---|--------|------|
| 1 | 每个任务列都有入口 | 齿轮数 == 列数（缺陷那 6 列不算，它们没有齿轮） |
| 2 | 有「新建列」入口 | `[data-test="column-add"]` 恰好 1 个 |
| 3 | 弹窗照抄库里 | 弹窗里的列名与终态开关 == `GET /board/1` 的值 |
| 4 | 文案说清语义 | 弹窗含「改名不会改变这个标记」 |
| 5 | 改名生效 | 列头文字 == 新名字 |
| 6 | **改名不改语义** | 改名后列头「终态」小标仍在 |
| 7 | 刷新后仍在 | reload 后名字与小标都还在（落库，不是只改内存） |
| 8 | 库里也对 | `name` 变了、`is_terminal` 仍是 1 |
| 9 | 空列名被拦 | 前端提示，库里没被写成空 |
| 10 | 有卡的列删不掉 | 删除按钮在、但 `disabled`（这一列还有卡） |
| 11 | 关掉终态 → 小标消失 | 列头小标消失 |
| 12 | 关掉终态 → 库里 0 | `is_terminal == 0` |
| 13 | 普通列能设成终态 | 弹窗初值 `false` → 列头有标 → 库里 `1` |
| 14 | 新建列按勾选存 | 标题是「新建列」，库里新行 `is_terminal == 1` |
| 15 | 新列在最右边 | 列头最后一列名字 == 新名字 |
| 16 | 空列删得掉 | 库里少一行、看板上少一列 |
| 17 | 还原三处一致 | 列名 / 小标 / 库里 `is_terminal` 全部回到跑之前 |

```bash
node e2e/board-column-settings.mjs http://localhost:5173
```

前置：项目 id=1 的看板有 ≥3 列，且**至少有一列是终态列、一列是普通列、一列带卡片**（演示数据满足）。
这套动的是**真实列**，所以 `finally` 里必做两件事：按开始时的值还原列名与终态（走接口，界面挂了也能还原）、
删掉本用例新建的列。中途红了也不会把「已完成」留在改名状态上，后面几套不受影响。

> 踩坑记录（第一次跑就红在这）：数"看板还剩几列"时用了 `.board__column`，而缺陷那 6 列
> （`board__column--bug`）也在 DOM 里（`v-show` 藏着），于是"库里剩 3 列 / 页面数出 9"。
> 数任务列要用 `.board__column-settings`（每个任务列恰好一个齿轮）。**尺子的口径错了先修尺子**，
> 别去改产品。另外 `el-input` 会把 `data-test` 落到内层 `<input>` 上，选择器要写
> `input[data-test="column-name-input"]`，不是 `[data-test=...] input`。

## 迭代规划的空态（`sprint-plan-empty.mjs`，v2.22.1）

对应 `bug-log.md` **BUG-122**：AI 规划面板里候选为空只有一句写死的「Backlog 暂无可规划工作项」，
但"空"有三种原因、下一步完全不同。这套用例证明接口分得清、界面也说得出：

| # | 检查点 | 断言 |
|---|--------|------|
| 1 | 空项目 | `emptyReason=NO_ISSUES`，`summary` 含「还没有任何工作项」，`risks` 指路去建 |
| 2 | 有候选时不误报 | 建 2 项后 `emptyReason` 缺省（Jackson `NON_NULL` 不下发），候选 2 项 |
| 3 | 都排进迭代了 | `apply-plan` 之后 `emptyReason=ALL_SCHEDULED`，出路是「先把手上的迭代做完」 |
| 4 | 全做完了 | 全部标记 `DONE` 后 `emptyReason=ALL_DONE`，出路是「先建下一批工作项」 |
| 5 | 界面说原因 + 下一步 | `[data-plan-empty]` 里同时出现后端算出的原因与「下一步：…」 |
| 6 | 空态有出路按钮 | 「去项目看板建工作项」可见可点 |

```bash
node e2e/sprint-plan-empty.mjs http://localhost:5173
```

用例自己建项目 + 迭代 + 卡（名字带 `e2e空态项目{stamp}` 前缀），跑完删项目。

> 断言里有个坑：`emptyReason` 为 null 时 Jackson 直接不下发（`NON_NULL`），
> 所以"没有原因"的判断要写成 `(emptyReason ?? null) === null`，不能写 `=== null`。

## 验收权限矩阵（`review-matrix.mjs`）

验收这件事的规则是**按角色分**的，主线用例只证明了"一个人能走完一遍"，所以单独有一份矩阵。
用例自己建团队/项目/任务（名字带 `e2e团队…/e2e项目…` 前缀），跑完用 `cleanup-residue.sql` 收掉。

| # | 检查点 | 断言 |
|---|--------|------|
| A | 非负责人不能提交 | `POST /issues/{id}/reviews` = 403「只有任务负责人可以提交验收」 |
| B | 负责人提交 | = 200，`status=PENDING`，`submitterId` = 负责人 |
| C | 提交人不能验收自己 | `PUT /issue-reviews/{id}/approve` = 403「不能验收自己提交的结果」 |
| D | 普通成员不能验收 | = 403「只有项目管理员或报告人可以验收」 |
| I | 界面上提交人看不到按钮 | 「通过」按钮数 = 0，且有"这是你自己提交的…"说明 |
| J | 界面上报告人看得到按钮 | 「通过」「打回」各 ≥1 |
| E1 | 跳步被工作流挡 | 待办 → 已完成 = 400「工作流不允许从「待办」转换到「已完成」」 |
| E2 | 没通过不能收工 | 待验收 → 已完成 = 409「最新验收轮次尚未通过…」 |
| E3 | 通过后能收工 | 验收 = APPROVED，再移动 = 200，`status=DONE` |
| F | 已处理记录不能再动 | 再 approve = 400「该验收记录已处理」 |
| G | 打回必须填原因 | 空原因 = 400；打回后 work item 回 `IN_PROGRESS`，并进提交人「被驳回」 |
| H | 团队管理员能验收 | 授 `PROJECT_MANAGER`（含 `team.manage`）在 TEAM 作用域后，普通成员身份的验收 = 200 |
| K | 工作台能就地通过 | `/dashboard` 的「待我处理」里点「通过」→ 记录变 `APPROVED`，该行从列表消失（v2.19.5） |

```bash
node e2e/review-matrix.mjs http://localhost:5173
```

前置：`admin` / `zhangsan` / `lisi` 三个账号存在（种子数据自带，密码都是 `123456`）。
界面检查用 `.review-card__actions button` 计数，不走 `getByRole`——详情页是弹窗，
a11y 树里这些按钮会被判定为 hidden，`getByRole` 数到 0（踩过）。

## 在线状态用例（`presence.mjs`，v2.19.7）

对应 `bug-log.md` **KNOWN-013**：「在线人数始终显示总成员数」。
这条用例盯的是"界面别编数字"：

| # | 检查点 | 断言 |
|---|--------|------|
| 1 | 浏览器连着 WebSocket 时算在线 | 开页后 `onlineCount` **比基线多 1**（基线 = 开页前的人数） |
| 2 | 不会超过成员总数 | `onlineCount <= totalMembers` |
| 3 | 文案两个数都在 | 页面出现「N 人在线 · M 位成员」 |
| 4 | 关掉页面会掉线 | 关浏览器后最多等 40 秒，`onlineCount` **回到开页前的水位**（正常关闭走 DISCONNECT 帧，实测 0.1 秒；被杀进程只能等心跳，最迟一个 10 秒周期 + 调度延迟） |

第 4 条当初是**红的**：简单 broker 默认不发心跳，服务端要等 Tomcat 会话超时才认为人走了。
给 `enableSimpleBroker` 配了 10 秒心跳 + 调度器之后才通过——所以这条用例同时是心跳配置的回归保护。

> **v2.22.1 / v2.22.2 修掉了这套用例的三个脆点**（都不改产品行为）：
> ① 原先断言「关页后 `onlineCount === 0`」，但开发机上常有人真开着页面，永远等不到 0；
> ② 改成"比基线多 1"也不行——在线人数按**人**去重，默认用 admin 登录时，本机若已有
> 一个 admin 会话，再开一页人数根本不变（v2.22.1 就因此红过一次）；
> ③ v2.22.2 连跑时又红：判**总人数**在连跑场景下必然飘——前面十几套的浏览器会话正在陆续
> 心跳超时下线，"我加一人、别人掉一人"总数不变。
> 现在改用**现场注册的独立账号**（`e2e-presence{stamp}`，`ROLE_MEMBER` 入队 1），
> 并且判的是**自己的 id 在不在 `onlineUserIds` 里**：开页必须出现、关页必须消失。
> 固定 `waitForTimeout(3000)` 也换成"等自己的 id 出现（最多 25 秒）"，慢机器不再假红。
> 账号由 `cleanup-residue.sql` 回收。

## 在线口径文案（`presence-source-label.mjs`，v2.21.0）

只把在线数字做准还不够：多实例部署又没接 Redis 时，后端只知道本实例的连接，
数字**只对一台机器成立**。这条用例盯的是"界面有没有说出来"：

| # | 检查点 | 断言 |
|---|--------|------|
| 1 | 本实例口径写明来源 | 拦截 presence 接口返回 `presenceShared=false` → 文案含「（仅本实例）」 |
| 2 | 数字没被挤掉 | 文案同时含「N 人在线」与「M 位成员」 |
| 3 | 有说明入口 | 出现 `.td-chat-header__hint` 图标（悬停/点开给出原因） |
| 4 | 共享口径不加标注 | `presenceShared=true` → 文案**不含**「仅本实例」 |
| 5 | 共享口径数字照旧 | 仍含两个数字 |
| 6 | 共享口径无图标 | 说明图标数量为 0 |

```bash
node e2e/presence-source-label.mjs http://localhost:5173
```

用 `page.route()` 直接把 presence 接口拦掉，所以**不需要真起两台后端**，也不依赖本机有没有 Redis。
实测文案：`2 人在线（仅本实例） · 4 位成员` / `2 人在线 · 4 位成员`。

> 跨实例的真实链路验证（在线状态共享 + 消息跨实例送达）在 `two-instance-presence.mjs`，
> 那一条需要两台后端共用一个 Redis，所以不并入 `run-all`，见文首说明。

## 版面探针（`probe-text.mjs`）

抬字号、改间距这类"一处改、多处"的改动，除了 `theme-audit` 量对比度，还要量**有没有撑坏**：

```bash
node e2e/probe-text.mjs http://localhost:5173
```

| 指标 | 判法 | 合格线 |
|---|---|---|
| 小字 | `font-size < 12px` 且有文字的元素 | 0 |
| 真裁切 | `overflow: hidden` 且 `scrollHeight/scrollWidth` 超出 2px，**且没有 `text-overflow: ellipsis`** | 0 |
| 省略号截断 | 同上但**有** `text-overflow: ellipsis`（且盒子 ≥ 60px） | 不算失败，只打印 |
| 高度不足 | `overflow: hidden` 且 `line-height > clientHeight + 1.5` | 0 |
| 页面横向溢出 | `documentElement.scrollWidth - clientWidth` | 0 |
| 路由真实性 | 探测后核对 `location.pathname` | 必须与预期一致（不存在的一级路径会被兜底重定向到 `/`，会造成"这页没问题"的假象） |

脚本对"小字 > 0 / 横向溢出 / 路由不符"三种情况**返回非 0**，可以直接进流水线；
"真裁切"只打印不判失败（长名字的省略号是正常设计，需人工确认是哪一个）。

**v2.22.5 改过一次判据（BUG-142）**：以前只要有 `overflow: hidden` + 内容超出就算"真裁切"，
于是团队详情「关联项目」卡片的**故意省略号**每次都报红——那张卡在改动前后量出来**完全一样**
（216px 固定栅格、名字框 90px、内容 120px）。分不清"故意的省略"和"被切掉半截字"，这条线就没有意义。
现在 ellipsis 的截断单列"省略号档"打印，只有盒子窄到 **60px 以下**（省略号已经把信息吃光）才算真裁切。

最近一次结果（v2.22.5，12 个真实路由）：**小字 0 / 真裁切 0（省略号档 1：团队详情「关联项目」卡片的名字）/ 横向溢出 0 / 路由不符 0**，
`theme-audit` 亮暗均 **小于 12px 的文字 0 处**；`probe-layout` 15 页横向溢出 0、文字被裁 0。

## 控件探针（`probe-ui.mjs`，v2.22.5 新增，v2.22.6 扩到浮层）

单独跑控件检查前，在隔离环境的项目 1 创建一个规划中的迭代，确认能看到「AI 规划」。空项目没有这个入口，会导致迭代规划抽屉超时。

版面探针量的是"字有没有被切"，量不到"按钮挤不挤、点得准不准"。用户那四句观感
（字体超出按钮 / 按钮间隙过小 / 管理员标签渲染错误 / 按钮 ui 过于丑陋）需要另一把尺子：

```bash
node e2e/probe-ui.mjs http://localhost:5173              # 只出数字
node e2e/probe-ui.mjs http://localhost:5173 C:\shots     # 顺便每层存一张截图（可省）
```

1440×900、admin 登录后分两段量四类指标：

- **A 段 静态页面**：12 个路由，逐页量。
- **B 段 浮层**（v2.22.6 新增，因为"量过 12 个页面"不等于"量过界面"）：9 个要交互才出现的界面——
  命令面板（Ctrl+K）、通知下拉、AI 面板、新建工作项下拉、工作项弹窗、任务详情抽屉、
  迭代规划抽屉、日历新建事件弹窗、角色编辑弹窗。每个浮层一条 `{label, open, scope}`：
  `open()` 负责打开，`scope` 决定**只量浮层内部**（不然会连背后那页一起量，数字对不上）。

| 指标 | 判法 | 合格线 |
|---|---|---|
| 内容溢出控件 | 按钮/标签里内容比盒子宽（`scrollWidth - clientWidth > 1`） | 0 |
| 相邻间距 < 8px | 同一行相邻的可点元素间距 | 0（连体控件除外，见下） |
| 点击目标 < 28px | 可点元素高度；`is-link`/`is-text` 型按 24px（xs 档）单列 | 0 |
| 徽标异常 | 截断 / 折行 / 图标压字 / 有文字却 < 20px 高 | 0 |

三个判据必须排除，否则报的全是假的（第一版就这么翻车的：16 处"徽标被截 77px"全是 `::after` 微光撑大的
`scrollWidth`）：
① **装饰伪元素**（`::after`/`::before` 且 `position: absolute`）会把 `scrollWidth` 撑大，不算内容溢出；
② **绝对定位的后代**是浮层（按钮右上角计数角标本来就该压在边框外），不算内容溢出；
③ **连体控件**（`admin-scope`、`profile-tabs`、`report-page__tabs`、`ai-chat-panel__mode-switch`、
`el-button-group`、`el-radio-group` 等）0~2px 间距是设计，单列"连体组"计数、不算缺陷。

打开浮层时踩过的两个坑（已经写进代码注释，改的时候别踩回去）：

- **「新建工作项」**：页面上同时存在好几个 `.el-dropdown-menu`（别的下拉的隐藏容器，高度 0），
  按 attached 等会立刻返回、量到的是隐藏层 → 必须 `page.locator(".el-dropdown-menu:visible")`。
- **「任务详情抽屉」**：`.flow-task` 是**全员任务流**的卡片，「我的」模式下根本没有 →
  先点 `.admin-scope__option` 的「全员」，再点卡片。

最近一次结果（v2.22.7，改前 → 改后）：

| 段 | 内容溢出 | 间距 < 8px | 点击目标 < 28px | 徽标异常 |
|---|---|---|---|---|
| 静态页面（12 个） | 0 → 0 | 0 → 0 | 0 → 0 | 0 → 0 |
| **浮层（11 个）** | 0 → 0 | **4 → 0** | **10 → 0** | 0 → 0 |

v2.22.7 又接了**第二层浮层**（teleport 到 body 的下拉与日期面板），从 9 个变 11 个：
「下拉选项」（`.el-select-dropdown`）+「日期选择面板」（`.el-picker-panel`）。一进去就量出
Element 的翻页箭头**只有 16px**——全站最矮的点击目标，已用全局样式覆盖到 24px；
日期格子/双箭头的 0 间距按 grid 布局排除（和分段控件同理）。

**判据里的三个 24px 档**（都不是放水，理由写在代码注释里）：`is-link`/`is-text` 文字按钮、
`role="button"` 的文字标题（日期面板「2026 年」那种，高度天然等于行高）、**纯图标按钮**
（只有 svg/icon，如翻页箭头）。合格线 24px = WCAG 2.2 的目标下限；给到 28px 只会把
日期面板的头部挤成两层。

### 当红线用（`--gate`，v2.22.7 起 CI 已接上）

```bash
node e2e/probe-ui.mjs http://localhost:5173 --gate   # 四项有任何一个 > 0 就 exit 1
node tools/check-unstyled.mjs                        # 有缺失类就 exit 1（CI 里自动带 ::error:: 注解）
```

不加 `--gate` 时永远 exit 0（只出数字，适合边改边看）。**浮层没打开也算失败**：
选择器改了就量不到，而瞎了的探针比红了的探针更危险。

CI 里这两步排在「灌量级数据」之前——5000 条活动日志会把页面撑成另一种形状，
那时量到的已经不是用户平时的界面了。

浮层那 4 处：AI 面板「通用对话 / 项目知识库」两个裸 `<button>` 24px 高、间距 4px（改成胶囊分段控件，
28px 按钮）；任务详情抽屉关闭按钮 26px（改成 `--control-h-sm`）。v2.22.5 那轮静态页的数字是
间距 **14 → 0**、点击目标 **95 → 0**、徽标 **12 → 0**。

配套还有一把**静态**尺子（不用起浏览器）：

```bash
node tools/check-unstyled.mjs          # 扫"模板里用了、样式里从没写过"的交互类
node tools/check-unstyled.mjs --all    # 连非交互类一起看（容器/修饰类）
node tools/check-unstyled.mjs --selftest  # 自测这把尺子（临时夹具，5 项断言）
```

它抓的是本轮 BUG-139 那类问题——`.board__preset-btn` 这些类在模板里 `:class` 拼出来，
全仓库没有一条 CSS 命中，页面上就是浏览器原生按钮（灰色 3D 斜面、UA 默认内边距），
不溢出、不裁字、路由也对，任何运行时探针都测不出来。

判据被收紧过三次，每次都值得记：

1. 第一版报 194 个，其中 **150 个假阳性**（把 `:class` 里的 JS 表达式当类名、把 SCSS 的 `&__x` 当成没写）；
2. 改成"只认字面量 + 认嵌套"后 23 个，补完看板那批 20 个；
3. 还剩 `&__overview-num { &--bug {} }` 这种**两层嵌套**（样式里只有 `&__overview-num` 和 `&--bug`，
   拼出来的 `.board__overview-num--bug` 谁都匹配不到）→ 加"主干剥离"（`a__b--c` 依次退成 `a__b`、`a`，
   任一有样式就算有样式），剩 **6** 个。

剩下 5 个逐个核实后进 `KNOWN_OK` allowlist 并**打印理由**（`.role-tabs`/`.role-table`/`.td-chat-emoji-btn`
是 Element 组件的语义标记、`.review-panel`/`.governance-panel` 是容器类、规则挂在 `__header`/`__body` 上）。
**"已核实不需要样式"和"没查到"必须能区分**，否则这个工具只会变成噪音源。现在报 **0 缺失 + 5 已核实**。


## 管理员视角用例（`admin-flow.mjs`，v2.19.8 起，现 26 条）

对应"管理员账号要和普通账号突出区别、能看到所有成员的任务流、点开能看细致的具体任务"。
它同时是**新 UI 自己的可读性回归网**（对比度那一条当场抓到了 BUG-111、后来又抓到空闲成员那行的 2.76:1，
以及 v2.20.1 里新按钮把 `--color-primary-solid` 当文字色的 2.82:1）。

| # | 检查点 | 断言 |
|---|--------|------|
| 1 | 管理员顶栏有身份徽标 | `.mimo-header__user .admin-badge` 在 10 秒内可见 |
| 2 | 工作台有「我的 / 全员」切换 | `.admin-scope` 存在 |
| 2.5 | Hero 上有「全员任务流」按钮 | `.dash-hero__admin-entry` 可见；后续步骤**就点它**进入全员视角（入口没了用例就红） |
| 3 | 成员列数量与接口一致 | 界面 `.member-stream` 数 == `GET /api/workbench/team` 的 `members.length` |
| 4 | 概览数字与接口一致 | 未完成 / 逾期 / 空闲成员三格分别对得上 `summary` |
| 4.1 | **服务端分页真的切了数据** | `?pageSize=1` 时 `members.length === 1`，但 `memberTotal` / `memberPageCount` 仍是全量口径 |
| 4.2 | **翻页拿到的是不同的人** | 第 2 页首个成员的 `userId` ≠ 第 1 页 |
| 4.3 | **截断但计数不变** | `?taskLimit=2` 时某成员 `tasks.length === 2` 而 `openCount === taskTotal`（拿截断列表算负载会让标签说谎） |
| 4.4 | **筛选在服务端生效** | `?only=idle` 回来的人 `openCount` 全为 0，且 `memberTotal ≤ memberTotalAll` |
| 4.5 | **趋势有 7 根柱子 + 口径** | `.team-flow__trend-col` 数 == 7，脚注含"活动日志" |
| 4.6 | **分页文案写清分母** | 底部文案含「共 N 人」，不是只显示"一页的人" |
| 5 | 点卡片能开抽屉，标题一致 | 抽屉标题 == 被点卡片的标题 |
| 6 | 抽屉不是空壳 | 至少 5 个字段格且有非空值（负责人 / 项目 / 看板列…） |
| 7 | Esc 能关掉抽屉 | 按 Esc 后抽屉不可见（BUG-110 的回归） |
| 8 | 普通成员没有徽标与切换 | 现场注册一个纯成员账号，两处都为 0 |
| 8.5 | **旧字段兜底的团队管理员也有入口** | zhangsan（`users.role=ROLE_MEMBER` + `team_members.role=ROLE_ADMIN`）徽标与切换都在，切全员后成员列 > 0、接口 `scope=TEAM` |
| 8.6 | **全员流里至少有一列带任务卡** | 有任务卡的成员列数 > 0（不静默跳过：没有就判失败并打印列数） |
| 8.8 | **管理员在别人负责的任务上不被按成员门槛拦**（BUG-115） | 按接口状态挑一张"进行中、非缺陷"的卡 → 抽屉「在项目里打开」→ 看板弹窗里「提交验收」可点，且页面上没有「只有任务负责人（X）可以提交验收」。只验不点：点了会写一条待验收记录 |
| 9 | 普通成员调接口被拒 | 响应体 `code === 403` 且说明里含"管理员" |
| 10–15 | 亮/暗两套主题下新界面 | 全员视图与抽屉**无低对比文本**（< 3:1）、页面**无横向溢出** |

三条经验写在用例注释里，别再踩：

- **判 `code` 不判 HTTP 状态**：本项目 `BusinessException` 走 HTTP 200 + 响应体 `code`，
  "越权被挡住"在 Network 面板里不是红色请求。第一版断言 `status === 403` 直接误判成失败。
- **`el-drawer` 关闭后 DOM 还在**（只是隐藏），所以判 `isVisible()`，`count() === 0` 永远不成立。
- **别假设"最后一个是什么"**：挑成员列要挑"真正带任务卡的列"，否则别的套件注册的空闲账号
  排在最后，用例会等一个永远不出现的卡片（BUG-118）。同理，代提交那条要按**工作项状态**挑卡——
  随便点第一张，可能那张本来就不该有「提交验收」按钮，会被误判成权限问题。
- 徽标依赖 userInfo/权限码，登录后立刻数会数到 0 —— 用 `waitFor({ state: 'visible' })`。

跑法：`node e2e/admin-flow.mjs http://localhost:5173`（会现场注册 `e2e-flowmember*`，
用 `cleanup-residue.sql` 清）。

## 配色体检（`theme-audit.mjs`，v2.19.7）

不开断言式用例，而是"量数字"：

```bash
node e2e/theme-audit.mjs http://localhost:5173         # 亮色 + 暗色
node e2e/theme-audit.mjs http://localhost:5173 dark    # 只查暗色
```

- **浅色块残留**（只在暗色判）：元素自己画了近白底、面积 > 800px²、实际底色亮度 > 0.55。
- **低对比**：文字与"实际底色"（往上找第一个不透明背景）对比度 < 3:1。
- 渐变背景与 hero/banner 装饰区跳过——那里底色画在同级图层上，逐元素算必然是假警报。

当前基线：暗色 `浅色块 0 / 低对比 0`，亮色 `0 / 0`（14 个页面）。
退出码：暗色查出浅色块就返回 1，接入 CI 时可以直接当门禁。

## 怎么跑

前置：MySQL :3306、后端 :8080、前端 :5173 都已启动，且库里有项目 id=1（种子数据或自己造）。
前端 dev server 只监听 `localhost`（IPv6），用 `http://localhost:5173`，别用 `127.0.0.1`。

```bash
# 1) 装一次 Playwright —— 建议装在仓库外，避免污染 package.json
mkdir -p ../toolchain/e2e && cd ../toolchain/e2e
npm i playwright && npx playwright install chromium

# 2) 跑用例（回到仓库根目录）
export PLAYWRIGHT_BROWSERS_PATH=<浏览器安装目录>          # Windows: $env:PLAYWRIGHT_BROWSERS_PATH
export PLAYWRIGHT_MODULE=<上一步目录>/node_modules/playwright  # 让脚本从仓库外解析 playwright
node e2e/core-flows.mjs http://localhost:5173   # 核心业务链路 6 条（要前端 :5173）
node e2e/ai-degrade.mjs http://localhost:5173  # AI 未配置场景 3 条（要前端 :5173）
node e2e/authz.mjs http://localhost:8080/api   # 越权拦截 25 条（只要后端 :8080）
node e2e/tour.mjs http://localhost:5173        # 新手引导 11 条（要前端 :5173）
node e2e/xss-markdown.mjs                      # Markdown/邮件 XSS 10 条（只要浏览器，不用起服务）
```

Playwright 装在仓库外时靠 `PLAYWRIGHT_MODULE` 指过去；直接装在仓库里则不用设，脚本自己会找到。
结果打印 `PASS/FAIL` 并写 `e2e/suite-report.md`；失败截图在 `e2e/shots-suite/`（这些产物已 gitignore）。
全绿时退出码 0，任一失败退出码 1，可直接接 CI。

## 两个坑（写在这里省得下次再踩）

0. **"睡一会儿再杀引导"是竞态，不是等待**（v2.22.9，BUG-157）：引导由路由触发的时机不确定，
   `await waitForTimeout(2500)` 之后再杀一次，在开发机上刚好赶上，CI runner 慢半拍就杀空，
   随后引导自己弹出来盖住页面，点击一直等"元素可点"，30 秒后只报一句
   `locator.click: Timeout 30000ms exceeded.`（连是哪个 click 都看不出来）。
   现在的写法是 `killTour()` **循环确认**：看到 `.driver-overlay`/`.driver-popover` 就杀，
   杀完再连续 0.6 秒确认没再出现（最多 8 秒）；点看板卡片前先 `waitBoardReady()`。
   取证靠一句话：`document.elementFromPoint(卡片中心)` 到底命中了谁——
   v2.22.9 那次命中的是遮罩里的 `<path>`，一眼就能看出是引导在挡。
1. **driver.js 引导会锁死全站点击**：它给 `<body>` 加 `driver-active`，CSS 是 `* { pointer-events: none }`。
   只删遮罩 DOM 而不清这个类，后续所有点击/拖拽都会被吞掉（表现为 locator 明明解析到了却点不动）。
   用例里先点「跳过引导」，再兜底 `document.body.classList.remove("driver-active")`。
2. **Element Plus 的页签要 `dispatchEvent('click')`**：`getByRole('tab')` / `.click()` 在弹窗里点不生效，
   用 `.el-tabs__item` 文本定位 + `dispatchEvent("click")` 才切换（见 `clickTab()`）。
3. 拖拽用的是 vuedraggable(SortableJS)，`locator.dragTo()` 不触发，必须手工 `mouse.down/move/up`。
4. **关引导要写对 key**：真状态是 `localStorage.mimo_tour_state`（按主题存 `{status:'done'|'skipped', v:2}`），
   写 `sessionStorage` 的假 key 完全无效。引导一旦自动启动，遮罩会把后续点击全吃掉，
   页面看起来"按钮点不动"。（`main-chain.mjs` 的 `addInitScript` 就是标准写法。）
5. **下拉是 popper：点了之后要等它可见再读选项**（v2.22.18）：`await select.click()` 之后立刻
   `allInnerTexts()` 会读到**空数组**（`.el-select-dropdown__item:visible` 那时还没可见），
   断言就变成"界面上一个选项都没有"。正确写法是先
   `await page.locator(".el-select-dropdown:visible").first().waitFor({ state: "visible" })`，再读。
   同一个坑的另一半：跳过的 `:visible` 会把**之前开过的**那个下拉里的选项也算进来，
   所以要么限定在"当前这一个 popper"里读，要么先确认别的下拉是关的。
6. **失败详情会被截断：证据要放最前面**（v2.22.18，BUG-188）：`oneLine(e)` 的默认上限原来是 **160** 字，
   而 `waitDesigner` 把「现场=」塞在错误消息第 156 字 —— 于是 v2.22.17 为 run #76 加的那堆取证
   （设计器容器 / 加载遮罩 / 空态 / 画布节点）**一次都没出现在注解里**，白加了两轮。
   现在的规矩：**现场放最前面，叙述在后**，`oneLine` 上限 600（CI 注解那侧是 900）。
   写完取证代码要顺手算一下"它在第几个字"，别让它落在刀口后面。
   同一类自证脚本：`probe-oneline.mjs`（仓库外跑，用 CI 原文复算截断位置）。
7. **改工作项不是 `PUT /issues/{id}`，是 `PUT /issues`（id 在 body 里）**（v2.22.18）：
   照 REST 直觉写 `PUT /issues/{id}` 会拿到 `405`，而脚本里不检查返回码的话，
   下一步只会看到"截止日期没生效"这种莫名其妙的提示。改任何字段前先核 `UpdateRequest` 的字段名
   （`dueDate` 是 `yyyy-MM-dd`，更新后要 `GET` 回读确认，别信 PUT 的返回）。

## 还没覆盖的（后续补）

- 变更审批（申请 → 审批 → 自动执行）
- Sprint 启动 / 完成 / 未完成任务迁移
- 导出 PDF / 导入 Excel
- 配置了真实 Key 后的 AI 正常返回路径（RAG 引用质量、AI Sprint 规划）
- 多角色验收矩阵（`main-chain.mjs` 目前只跑"创建者 + 一名管理员"这一种角色组合）

## 看板列顺序（`board-column-order.mjs`，v2.22.17 / v2.22.19）

```bash
node e2e/board-column-order.mjs http://localhost:5173
```

盯着 "看板上换列顺序" 这件事真的生效，而不是"拖拽动画播了"。10 条断言：

| 断言 | 判据 |
|---|---|
| 每个任务列头都有拖动把手 | `.board__column-grip` 数 == 列数 |
| 列头鼠标形状是 `grab` | `getComputedStyle(...).cursor` |
| 拖动第 1 列到最右 → 界面顺序左移一位 | 列名数组比对 |
| 库里 `sort_order` 也变了：列 id 顺序 == 界面顺序 | `GET /board/1`（**以库为准**） |
| 库里的 `sort_order` 是 `0..n-1` 连续递增 | 同上 |
| 刷新页面后新顺序还在 | reload 后重新读列名 |
| 拖回原位：界面与库都回到跑之前的顺序 | 两边同时比对 |
| 点列头「左移」按钮也能换位（v2.22.19，键盘可达） | 界面列名数组 + `GET /board/1`（**以库为准**） |
| 第一列的「左移」/ 最后一列的「右移」是 `disabled` | `isDisabled()` |
| 拖列用的把手没抢走卡片拖拽 | 拖一张卡后，**库里那张卡的 `column_id`** 是否换到目标列 |

收尾两条保险：`finally` 里用 `PUT /board/column/sort` 把列顺序写回跑之前的样子；
第 8 条动过的卡用 `PUT /board/issue/move` 挪回原列（比再拖一次稳）。

### 踩坑记录

1. **落点不能选终态列**。第一版把卡往「已完成」拖，后端照验收门禁拒了：
   `HTTP 200` + `code:409`「最新验收轮次尚未通过，不能将任务移到完成列」。
   看起来像"外层 draggable 抢走了卡片的手势"，其实是落点选错。现在落点按 `isTerminal` 挑**非终态列**，
   没有就跳过并写清原因。
2. **`check(name, ok)` 的 `ok` 必须是真判据**。第一版写成 `cardMoved !== null`（布尔 `!== null` 恒真），
   这条断言等于从来没验过任何东西——尺子先撒谎，后面全是假的。
3. **数"看板还剩几列"要用 `.board__column-settings` 或 `[data-test="columns-sortable"] .board__column`**：
   缺陷那 6 列在 DOM 里（`v-show` 藏着），直接数 `.board__column` 会多数 6 个。
4. **拖拽只认鼠标事件序列**（SortableJS）：`locator.dragTo()` 不触发。要 `mouse.move` → `down` →
   先挪 8px（让它认定"开始拖了"）→ 分多步挪到目标 → `up`。
5. **`data-test` 挂在 `el-input` 上会落到内层 `<input>`**：选择器要写 `input[data-test="…"]`，
   不要写 `[data-test="…"] input`（见 `board-column-settings.mjs` 的踩坑）。

## 写探针时踩过的三个坑（v2.22.44 记）

1. **`.dash-row` 不是「待我处理」专属**：工作台的「我的项目 / 我的任务 / 待我处理」都用 `.dash-row`，
   而三块面板是**异步分批填充**的（DOM 顺序会变）。按 `.dash-row` + 文字找行，会在"我的任务"里
   命中同一张卡 —— 表现是**随机 50% 失败**（点了没跳转）。要写就收窄到面板：
   `page.locator('.dash-panel', { hasText: '待我处理' }).locator('.dash-row', …)`。
   **不要**用"把超时调大"掩盖这种问题。
2. **`.req-page` 出现 ≠ 数据到了**：「我的申请」是先渲染页面骨架、再异步拉列表。
   页面一出现就读 `innerText`，会在"表格还是空的"那一刻拿到标题和提示语 —— 表现是
   「列表里能看到自己提交过的记录」随机失败（而紧接着的「已撤回」又通过，因为那时数据到了）。
   读文本前先 `waitForSelector('.req-page .el-table__row')` 同步一下，**别去改断言**。
3. **Vite dev server 会被 HMR socket 的 `ECONNRESET` 打崩**：探针快速开关浏览器上下文时，
   vite 5 的 ws 服务会抛未捕获的 `read ECONNRESET`，进程直接退出 —— 之后所有探针都变成
   `ERR_CONNECTION_REFUSED`。跑整套前先确认 5173 在听（`Get-NetTCPConnection -LocalPort 5173`），
   崩了就重启 dev server，别去改探针。

## 我的申请分页（`my-requests-paging.mjs`，v2.22.46）

一句话：**参数存在 ≠ 分页生效。**「我的申请」两个页签的接口一直声明 `page`/`size`，
方法体里却一次都没读过 —— 编译过、日志干净、界面也"看着对"（因为一页恰好等于全部）。

| 守的事实 | 怎么验的 |
|---|---|
| 分页真的下推 | `?page=1&size=10` / `page=2` / `page=3` → 10 / 10 / 5，三页 id **无交集**，并集正好 25 |
| 越界页不撒谎 | `page=4&size=10` → `records: []` + `total: 25`（"这一页没有"≠"你没提过"） |
| 参数越界是 400 | `size=0`「size 至少 1」/ `size=101`「一次最多看 100 条」/ `page=0`「page 从 1 开始」 |
| 计数由后端算 | `/my/counts` 全部 25 / 待处理 25；撤回一条 → 待处理 24 / 已撤回 1 / 总数仍 25 |
| 筛选 + 分页共存 | `?status=PENDING&page=1&size=10` → total 24、本页 10；`status=WITHDRAWN` → total 1 |
| 别人看不见你的 | 新注册的旁观者 `counts` 全 0、列表空页 + total 0 |
| 「卡已删就跳过」不会撕裂分页 | 这条过滤在 SQL 里（`JOIN issues … deleted = 0`），count 与 page 同源 |
| 界面不撒谎 | 页签角标 25、状态栏「全部 25 / 待处理 24」、分页器「共 25 条」、第 2 页 5 行且不重复、筛「已撤回」时「共 1 条」；`/admin/approvals` 的「我的申请」也有分页器且总数对得上 API |

**这一套的写法值得照抄的两点**：

1. **造数据的人决定断言能写多硬**。变更申请用**新注册的成员**造 → 数字从 0 起，可以断言绝对值；
   审批申请只能由团队成员身份提，于是用 admin，就**必须**写成相对量（先读基线再比 `+25`）。
   e2e 共用开发库，任何"admin 一共几条"的绝对断言都会随历史数据漂 —— 这不是 flaky，是前提错了。
2. **清理放 `finally`**。第一版把清理写在 `try` 之后，探针在界面段崩掉时 25 张卡、25 条审批全留在库里，
   下一次跑就变成"51 条申请、total 50"的假失败。另外**不许 `.catch(() => {})` 吞掉返回码**：
   被吞掉的团队删除返回值，最后表现为"库里怎么多了三个团队"（团队是软删，200 就算清干净，
   物理残留交给 `cleanup-residue.sql`）。


### 改接口返回形状，要全库搜消费方（v2.22.46 现场）

`/issue-change-requests/my` 从"裸数组"变成"分页对象"（`{records, total, current, size, pages}`）之后：

| 消费方 | 结果 |
|---|---|
| `MyRequests.vue` / `ApprovalList.vue` | 本轮一起改的（`res.data.records` + `el-pagination`） |
| `change-request-loop.mjs` | 它有个 `listOf()` 兼容两种形状，**没坏**（51/51） |
| `sprint-delete-my-requests.mjs` | `mine.body?.data || []` 直接 `.find(...)` → 崩在 `mineRows.find is not a function` |

那条不是"坏了"，是**探针还按旧契约断言**：接口变了，断言就该跟着改（并注明为什么）。
教训是流程上的：**改返回形状时先 `grep -r` 全库**（`e2e/`、`frontend/src`、`tools/`），
别等全套跑完看红。`listOf()` 那种兼容写法值得抄，但别指望每个探针都有。


## 删卡恢复历史（`delete-restore-history.mjs`，v2.22.45）

一句话：**"删除可以从回收站恢复"这句话，以前只对卡片本身成立，对卡片身上的东西不成立。**
`IssueService#delete` 会把这张卡的评论、附件（连磁盘文件）、标签、版本快照、变更申请、验收记录、
通知全物理删掉 —— 恢复回来是一张空壳。这一套守的就是"删卡之后历史还在不在"。

| 守的事实 | 怎么验的 |
|---|---|
| 删卡只打墓碑 | 删卡后用 API 逐项数：评论/附件/版本/变更申请/验收 **各 1 条**（旧实现这里全是 0） |
| 看不见≠删掉了 | 墓碑期间 `GET comments/attachments/versions` 全 **404**（`requireIssue` 挡的），但按 id 下载**文件仍在**（恢复后能下载出原正文） |
| 恢复是原样回来 | `restoredRelated=5`；评论内容对得上、附件正文对得上、版本没少、变更申请**仍是 `REJECTED`**（审批经过没被抹）、验收还在 |
| 子任务没被偷偷解开 | 删父卡后子任务详情仍 200、`parentId === 父卡 id`（旧代码 `updateById` 跳 null，那段是死代码） |
| 彻底删除才真删 | `removedFiles=1`、`removedRelated>=5`（含通知）；再恢复 **404**；附件下载不到原内容 |
| 手动删除也留痕 | `GET /recycle-bin/purge-ledger` 里有这行、`triggerType=MANUAL`、`removedFiles` 有值、`noticeReason` 含「手动」 |
| 界面不撒谎 | 详情弹窗点「删除」→ 确认框里有「回收站」+「恢复」；回收站行里两个按钮都在（恢复会先弹确认）；恢复 toast 是「已恢复「X」，连同从属记录 2 条一起回来」；台账抽屉看得到「文件 N」与「手动」；`/issues/{已删 id}` 说「可能还在「回收站」里」并给「去回收站看看」 |

**写这一套踩到的三个坑**（下次直接照抄结论）：

1. **"墓碑期间下载 404"不等于"文件被删了"** —— 下载接口也走 `requireIssue`，卡在回收站里就 404。
   想证明文件还在，只能**恢复之后再下载**；想证明 purge 真删了文件，就看 `removedFiles` 与"恢复后再也下不到"。
2. **`el-button` 的 `textContent` 带换行缩进**，所以 `hasText: /^恢复$/` **永远匹配不到**（正则不做 trim）。
   用子串 `hasText: "恢复"`。顺带：表格够宽时 Element Plus **不会**生成 `.el-table__fixed-right`
   （`fixed="right"` 的按钮就在主表体那一行里），别照抄"去 fixed-right 里找按钮"。
3. **"操作"列的按钮可能被条件藏起来**：回收站的「清理台账」入口原来只在 `policy.autoPurgeEnabled` 为真时渲染，
   而默认配置下自动清理是关的 —— 探针找不到按钮时，先确认"这按钮该不该出现"，
   别直接把断言改软（这次是真 bug，见 BUG-249）。

## 基于这条重提（`change-request-resubmit.mjs`，v2.22.44）

一句话：**被驳回不是终点，但界面上原来是空的。** 这一套守的是"驳回/撤回/作废之后"这一截。

| 守的事实 | 怎么验的 |
|---|---|
| 草稿把原字段带回来 | `resubmitFields.priority === 'HIGH'`；`previousReviewNote` 里有上次驳回的说明 |
| 给的是"现在该基于的版本" | `baseVersion === originalBaseVersion` 时用它提交 **200**（不会 409）；版本变了就给新的 |
| 要改的已经生效就不给按钮 | 先把同样的改动批掉 → 草稿 `fields[0].status === 'ALREADY_APPLIED'`、`canResubmit=false`、`why` 含「已经是那个值」 |
| 期间被人改过要说清 | `status === 'DRIFTED'`，`atBase` 是当初的基线值、`atNow` 是**现在**的值，`why` 含「改过」 |
| 又有一条在审 | 草稿 `canResubmit=false`、`why` 含「待审批」 |
| 待审 / 已通过不谈重提 | 各自 **400**，消息分别含「还在等审批」「已经通过了」 |
| 工作项被删 | **404**，消息说清「卡被删了，先去「回收站」恢复」—— v2.22.45 起删卡**不再**物理删掉这条申请，恢复之后草稿又能拿到（探针里有这条正向验证） |
| 没权限的人 | 被请出项目后 **403** |
| 界面真的能点 | 卡片上有「基于这条重提」；「我的申请」点「重提」跳回那张卡（URL 里 `issue=` 与 `resubmit=` 都在）、自动弹窗、写着「之后被人改过」和现在的值、标题框预填原申请想改的值 |

> 附带修掉的一个"点了没反应"：`/issues/:id` 落地页以前只拼 `?issue=`，把 `?resubmit=` 静默吞掉。

## 变更申请闭环（`change-request-loop.mjs`，v2.22.43）

一句话：**这条链只做了两头，中间「交接」从来没写过。** 探针守的是中间那一截。

| 守的事实 | 怎么验的 |
|---|---|
| 提交之后真的有人知道 | 提交后查审批人的通知列表：有「等你审」且正文含被改的字段名；再查申请人自己的：**没有**「等你审」 |
| 能做什么由后端算 | 同一条申请分别用申请人 / 负责人 / 旁观成员取 VO，断言 `canApprove/canWithdraw/canVoid` 三组不同 |
| 卡不会无声地被焊死 | 待审期间再提 → 409，且消息里有「待处理」；作废之后同一张卡再提 → 200 |
| 作废是「中性」的 | 状态是 `VOIDED`（不是 `REJECTED` / `WITHDRAWN`）；原因必填；申请人收到「可以重新提交」；审计有 `CHANGE_VOIDED` |
| 权限按后果分 | 申请人自己作废 → 400 且提示用「撤回」；旁观成员作废 → 403 且说清要什么身份 |
| 人走了自动收尾 | 停用后那条 PENDING 变 `VOIDED`、原因含「停用/离职」、`applicantActive=false`；停用审计里写「作废了 N 条」；别人能接手提变更 |
| 界面不撒谎 | 浏览器里打开那张卡：负责人看得到「通过」「作废」、**看不到**「撤回」；申请人看得到「撤回」、看不到「通过」「驳回」；「我的申请」筛「待处理」看得到、筛「已作废」就消失 |

> 这一版定下的规矩写在 `AGENTS.md` 里：**「我现在能做什么」只能由后端算**。
> 以前每个页面各猜一遍（猜申请人？猜负责人？），猜错就是「给了按钮，点下去 403」。

## 保留期策略（`recycle-retention.mjs`，v2.22.42）

55 条。时间不可能真等 30 天，所以手动清理接口支持 `olderThanDays`（**只给系统管理员**），
传 `0` 等于"把保留期按 0 天算"——它走的是同一段代码（同一张台账、同一套跳过规则），只是把判据挪到"现在就到期"。
提醒：`olderThanDays=0` 的字面意思是**全部**，在攒了历史墓碑的库上跑会把它们一起清掉（第一次跑就清了 201 条）。

### 这一轮在探针里踩到的两个坑（都是"探针自己骗自己"）

1. **关引导的写法是假的**：`localStorage.mimo_tour_state = JSON.stringify({ welcome: 'done' })` 看起来像关了，
   但 `hasSeen()` 判的是 `s.v === TOUR_VERSION(2)`，真实形状是 `{ welcome: { status, v: 2, at } }`。
   于是 driver.js 的整屏 SVG 遮罩一直盖在页面上，以前没暴露只是因为探针只读文本、不点按钮；
   这一轮第一个去点按钮的探针当场被挡（`elementFromPoint` 命中 `svg.driver-overlay > path`）。
   现在 29 个探针统一写真实形状（`tour.mjs` 例外，它测的就是引导本身）。
2. **台账是个只增不减的历史账本**：抓"最近 50 条"会在库里攒到几百条之后把自己的行挤出去。
   要按 `keyword`（名字）查自己那一条 —— `purge-ledger` 因此支持 `keyword` / `type` 筛选。

## 回收站（`recycle-bin.mjs`，v2.22.41）

74 条，自己造团队 + SCRUM 项目 + 迭代 + 两张卡，跑完自己彻底删干净。

它守的是"**删了能救回来，而且救回来是完整的**"。三个写探针时踩到的坑：

1. **"分开删"和"一起删"要分得开**：先单独删卡 A，再删整个项目，然后恢复项目 ——
   如果 A 也被复活，说明"同一次删除"的指纹失效了。这条一开始是红的（`restoredIssues=2`），
   根因是 `deleted_at` 只有秒精度，三步在同一秒内完成（BUG-237）。
2. **别拿"看起来会 409"当结论**：本来想测"恢复时 key 撞号"，结果发现**删除根本不释放 key**
   （拿已删项目的 key 建新项目直接 409）。于是那条用例改成量这个事实本身，
   恢复的 key 校验在注释里明确写成"防御性"。
3. **"权限裁剪"要和"没有数据"分开测**：同一条墓碑，管理员列表有 1 条、无关账号列表 0 条 ——
   两条断言都要写，否则"看不见"和"不存在"混在一起，测了等于没测。

## 迭代收场（`sprint-close.mjs`，v2.22.40）

54 条，自己造一个团队 + SCRUM 项目 + 七个迭代，跑完自己删。它守的是"收场那一步不能什么都不做"。

**三个写探针时踩到的坑（记下来省得下次再踩）**：

1. **`undefined == null` 会让断言假绿**。第一版用 `POST /issues/query` 的 `records` 找那张已完成的卡，
   它自己的口径里未必包含终态卡 → `find` 返回 `undefined` → `undefined?.sprintId == null` 成立 →
   "卡还在原迭代"这条**假通过**。改成单张直取 `GET /api/issues/{id}` 才看见真相。
   所以现在每条断言都尽量带"期望值"（`期望=…`），别让"没读到"冒充"读对了"。
2. **"跨项目被拒"别拿同项目的另一个迭代测**。第一版就是那样，等于没测；现在是真造第二个项目 + 它的迭代。
3. **终态卡要按 `status`/列两边都对**。建卡时传 `status: 'DONE'` 服务端会归一成 `TODO` 但列是对的 ——
   于是"哪张算做完"完全取决于列的 `is_terminal`，这正是 BUG-235 那件事，别在探针里再猜一遍。

> 还有一条通用的：**新手引导（driver.js）会盖遮罩挡住所有点击**，光把 `localStorage.mimo_tour_state`
> 标 done 不一定赶得上（`maybeAutoStart` 先等 400ms 再判断）。要显式拆：删遮罩 DOM **并**清掉
> `body` 上的 `driver-active`（那个类给全站加了 `pointer-events: none`，不清的话后面每次点击都被吞）。

## 离职交接（`handover.mjs`，v2.22.39）

这一套量的是"**人走了，活给谁**"，39 条，自己造三个账号（离职的人 / 接手人 / 另一个被停用的人）
加两个"还不在项目里的人"，跑完自己删。它接在 `account-lifecycle.mjs` 后面：

- `account-lifecycle` 证明**门关得上**（停用/删除/立即失效）；
- `handover` 证明**门里的活接得住**（不能派给进不来的人；已有活一次转给具体的人）。

**三个坑（都是写这套时自己踩的，记在这里省得下次再踩）**：

1. 「交给一个已停用的人会被拒」这一步**必须放在停用之后**。第一版写在了停用前面，
   于是它**真的把活转走了**，后面所有"交接了几个"全部量到 0 —— 那不是缺陷，是探针把数据提前搬空了。
2. 「把已有工作项改指派给停用的人」要拿一张**本来不属于他**的卡。用他自己的卡是空操作，
   后端正确地跳过了校验，会量到 200（第一版就是这么红的）。
3. 「接手人不在项目里时自动补进来」这条，**不能靠"他只是团队成员"来构造**：
   v2.22.35 起**邀请成员会回填 `project_members`**，所以新同事其实一进团队就在项目里了
   （第一版量到 `addedProjectCount=0`）。要显式先把他从项目成员里摘掉，并且先断言他现在 403，
   交接后再 200 —— 这三步才证明"200 是交接给的"，而不是本来就有的。

> 另外两个容易写错的地方：更新工作项是 `PUT /api/issues`（**body 带 id**），不是 `PUT /api/issues/{id}`
> （那个会 405）；`?force=true` 移除项目成员会**顺手把他未完成的活改成「未指派」**，
> 所以想构造"他有活、且还在项目里"的场景时，别顺手移除他。

## 账号生命周期（`account-lifecycle.mjs`，v2.22.38）

这一套量的是"**人怎么离开**"，一共 62 条，自己造三个账号（A / B / C）+ 一个不加入团队的 D，
自己建团队和项目，跑完自己删。为什么值得单独一套：这套里最容易骗人的地方全在"**看起来生效了**"：

1. **停用必须"下一次请求"就生效**。只测"停用接口返回 200"是没用的 ——
   真正要验的是**他手上那张已经发出去的 token**还通不通。所以探针是"先用 A 的 token 登录 → 管理员停用 A
   → 再用 **A 原来那张 token** 打接口"，要求 403 / 1007。同理删除后要 401 / 1008。
2. **拒绝的时候必须给数字和名字**。测的是文案里有没有"3 个未完成的工作项"、有没有团队/项目名字，
   而不是只看状态码 —— 状态码对了但只说"不能删"，用户还是不知道该去找谁。
3. **出路必须真的能走通**。三条前置各配一条出路，探针会**真的走一遍**：
   转交团队 → 删（还是被项目挡住）→ 转交项目 → 这时才删得掉。只在文档里写出路、不验它能不能走，等于没写。
4. **权限不能倒挂**。第 4g 条是写这一版时被逼出来的：第一版口径"团队管理员可以管同团队的任何人"
   会让团队管理员**停用系统管理员**；当时探针 4f 回来的是 409（被"最后一个管理员"兜住了），
   不是 403 —— 那个 409 恰好说明判定层放行了。所以这条现在有单测，不是只靠探针。
5. **界面和后端同口径**：打开 `/admin/users` 要能看见「账号管理」、要写明停用与删除的区别、
   **已删除的人不出现**。界面上多一个不该有的按钮、少一句为什么，都算撒谎。

跑法（会自己清理，别手动改库）：

```bash
node e2e/account-lifecycle.mjs http://localhost:5173
```

> 它造的账号都以 `zzacc` 开头；万一中途崩了，`e2e/cleanup-residue.sql` 会把 `zz%` 前缀的用户/项目和
> `zz%` 团队一起清掉（现在也能用后台删除接口一个个删了 —— 这正是这一轮补上的能力）。

## 跨团队写越权（`cross-team-guard.mjs`，v2.22.30）

```bash
node e2e/cross-team-guard.mjs http://localhost:5173
```

**为什么另起一套**：`authz.mjs` 那 26 条**全是读接口**（换个 projectId 能不能看到别人的看板/Wiki/任务），
写路径一条都没有。于是照后端代码逐个看 POST/PUT/DELETE，补了这把尺子。

做法：管理员建一个临时团队 + 项目 + 工作项 + 迭代 + 报告 + 工作流，再注册一个**不属于该团队**的外人，
逐条打写接口 —— **要求全部被拒**；同时用管理员打同样的接口 —— **要求全部成功**（免得把门焊死）。
收尾把临时团队/项目/任务/迭代全删掉，外人建的东西也清掉。

17 条检查点（v2.22.30 修之前是 5/14）：

| 检查点 | 修之前 |
|---|---|
| 外人不能往别人团队的工作项上传附件 | 200「操作成功」|
| 外人不能给别人的工作项写评论 | 200「操作成功」|
| 外人不能删别人项目的工作流 | 200「删除成功」|
| 外人不能生成别人项目的报告草稿（正文含对方全部任务标题） | 200 + 正文里真有对方标题 |
| 外人不能改别人的报告正文 | 200，正文被覆盖 |
| 外人不能用自己项目的迭代去拽别人的任务 | 200，`sprintId` 被改 |
| 不能把任务挪到别的项目的列 | 200 接受，卡从自己看板上消失 |
| 审批单里 `teamId` 与 `dataJson.projectId` 必须对得上 | 200，**别人团队的项目真被删了** |

再加三条对照点（管理员照常做 / 数据没被动过）与一条前提（外人确实不属于临时团队）。

**第 9 条是给自己立的规矩**：探针自己建的团队/项目跑完必须删干净，并把这件事当成一条断言。
第一版清理用的是管理员的 token，而 `deleteTeam` 只允许**团队所有者**（系统管理员也不行），
接口静默拒绝、开发库里留了 6 个 `zz外人团队…`——收尾时在库里数出来的。现在清理用外人自己的 token，
第 9 条会复查「还留着吗」。外人**账号**本身删不掉（仓库没有删除用户 API），
`e2e/cleanup-residue.sql` 已补 `zz%` 前缀（用户/项目/团队/工作项标题）作为兜底。

## 控制台噪声（`console-clean.mjs`，v2.22.30）

```bash
node e2e/console-clean.mjs http://localhost:5173
```

量 5 个页面（登录页 / 工作台 / 看板 / 任务列表 / 审批管理）的控制台：**unload 权限策略违规必须是 0 条**、
**未捕获异常（pageerror）必须是 0 条**。其它 error/warning 不判红，但要打印出来 —— 免得"看不见"当成"没有"。

这条违规的来源不是业务代码：`sockjs-client/lib/utils/event.js` 的 `attachEvent("unload")`
（WebSocket 掉线重连那套）+ `vue-router` 的 `useHistoryListeners` 注册 `pagehide`。
修法是给前端显式 opt-in：dev 在 `frontend/vite.config.ts` 的 `server.headers`，
生产在 `frontend/nginx.conf` 的 `add_header Permissions-Policy "unload=(self)"`（**两边都要**）。
量到的数：加头之前 **5 条**，加头之后 **0 条**。

**v2.22.30 补的一课（BUG-215）**：这套用例要「全员任务流」里有一张卡当锚点，而 CI 空库预热补的
两张基线卡**没有负责人**，全员流按成员分列 → 一列一列都是空的，用例等到 25 秒超时把整套打死。
现在它自己造：优先挑名字带「进行中」的非终态列、`assigneeId` 给**别人**，收尾统一删掉；
真造不出来就记一条 FAIL 并跳过那三条抽屉检查（不再超时打死其余 20 多条）。
本机想练这条路（开发库常年有卡，平时走不到）：`E2E_FORCE_ANCHOR=1 node e2e/admin-flow.mjs`。

### 迭代与卡片恢复回归

仅在已初始化演示管理员和团队 1 的隔离库运行。将 `MIMO_TEST_BASE` 设为指向该库的前端地址，配置 Playwright 运行环境。两项测试均会新建项目并保留数据供复核。可设置 `SHOTS` 指向截图目录。

- `node e2e/sprint-start.mjs` 检查并发启动、快捷启动、结项和已完成迭代保护。
- `node e2e/restore-card.mjs` 删除测试卡的原列与原迭代，验证选列恢复、修改标题、重新排期和刷新看板后的唯一性。
- `node e2e/issue-clear.mjs` 在上述隔离环境用演示管理员（ID 1）测试省略字段、在任务详情清空指派人、日期和所属故事、刷新回读、重新认领以及迭代变更保护。

### 日报与周报

无演示数据时用独立空库启动后端，关闭管理员引导，确认用户和项目均为零。设置 MIMO_TEST_BASE=http://localhost:5197 和 MIMO_API=http://127.0.0.1:8097/api，前端代理指向这个后端，不设置 MIMO_REPORT_MYSQL。运行 `node e2e/report-history.mjs --fresh`。脚本注册两名成员，创建团队、项目和迭代，验证分派、验收、完成列改名、结项、重开、变更审批和报告定稿。每次运行保留新建数据，若要重测首次注册请另建空库。

[复盘对照实验](../experiments/retro/README.md)另行验证来源、覆盖情况和盲评。浏览器使用的替身响应不进入真实模型统计。

需求治理专项回归沿用下文隔离空库和本地模型替身配置，执行 `node e2e/report-history.mjs --fresh --retro-stub --governance`。脚本要求独立测试环境，创建两个项目，删除并恢复本轮创建的第二个项目。验证验收待处理和打回时的拖动、快捷完成、详情目标列，重开与改名冲突、跨项目排期、过期审批、重复提交、四组并发决策，以及项目恢复后的审批历史。

复盘集成回归使用上述无演示数据环境，启动隔离后端前显式设置 `DEEPSEEK_BASE_URL=http://127.0.0.1:8197/chat/completions`、`DEEPSEEK_API_KEY=local-fixture` 和 `AI_MODEL=local-fixture`，不可连接真实模型。运行 `node e2e/report-history.mjs --fresh --retro-stub`。脚本临时监听本机 8197，第一次返回不存在的分组，第二次返回有效议题，检查规则降级、重试、快照来源、窄屏布局及定稿不变。继续确认改进任务、指派项目成员、排入新迭代，验证非作者拒绝、无来源拒绝、已结项迭代拒绝、并发创建只成功一次、抽屉重开及来源完成数变化。

在上述隔离演示环境确认 MIMO_TEST_BASE 与 MIMO_API（含 /api）指向同一套测试服务，再执行 `node e2e/report-history.mjs`。覆盖改名后报告快照不变、统计依据分组、明细展开与看板链接地址。检查重开、排除未来任务、并发提交、定稿保护和浏览器编辑、预览、保存、导出。保留新建项目供核对。跨年边界用例另需设置 `MIMO_REPORT_MYSQL` 为 mysql 客户端路径，限 `MIMO_TEST_BASE=http://localhost:5197` 连接本机 3398 端口的隔离库 sprint_031。脚本会调整新建测试卡及版本的时间。

## 工作台快捷入口

使用本地已排入迭代、没有待审变更的故事。设置 MIMO_TEST_BASE 指向本地前端，MIMO_STORY_PATH 为该故事的相对路径（例如 /projects/24/board?issue=111）。使用配置的演示账号运行 `node e2e/dashboard-shortcuts.mjs`。如有待处理事项，额外验证首条记录的目标页签。还会从项目列表首张卡片打开新建任务，检查标题焦点、可用时指派给我、展开选项和关闭后清除 create 参数。验收重提用模拟列表验证本人复用与他人隔离。测试检查变更标题预填但不提交，普通看板仍应出现首次引导。可选 SHOTS 指定截图目录。
