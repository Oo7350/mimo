# CLAUDE.md

> **当前状态（v2.22.35 · 功能闭环：「项目成员」补齐一条链）** — 后端 **356 项（44 个测试类）**单测全绿；e2e **18 套 219 检查点 + 12 探针**全绿（触屏探针 **25** 条；另有 `two-instance` 单独 job，**也验写路径**）；空库启动自动建 **40 张表**、跑 **32 个迁移脚本**；Bug 账 **225 条全修**（Critical 6 / High 68 / Medium 89 / Low 62），**KNOWN 0**。
>
> **v2.22.35 在干什么**：用户把方向摆正了 —— 「先搞功能广度和深度，把功能逻辑闭环」。
> 判据从"有没有这个功能"换成"**一件事能不能从开始做到收场**"：44 个 Controller / 约 190 个接口，
> 逐个问六句「建得出来 → 看得见 → 改得了 → 收得住场 → 通知到人 → 有据可查」。
> 第一个断在**项目成员**：`project_members` 有数据、加人也写得进去，但**列表没有、移除没有**，
> `role` 字段**全库没人读**（"设成项目管理员"等于没设），加人不通知、不留痕，界面里这块**根本不存在**。
> 现在补齐四个端点 + 「成员」页签（名单 / 角色 / 未完成工作项数 / 添加 / 移除 / 改角色），
> 权限统一到 `isProjectAdmin`（最后一项"项目管理员"就是让那个字段开始工作），
> 移除有活的人 409 + 说清几个、`force` 才连带改派并回报条数，三种动作各一条通知 + 一条审计。
> 另一半没动：**指派现在只认项目成员**（否则"移除"不可能有效果），但**访问控制仍按团队** ——
> 历史项目里有"团队成员但不在成员表"的人，直接切会把人挡在门外（BUG-227 写了为什么）。见 BUG-226~227，
> 尺子 `e2e/project-members.mjs`(34) / `ProjectMemberServiceTest`(6)。
>
> **v2.22.34 在干什么**（上一轮）：这轮挑的是挂着最久的那条 —— 业务异常的 HTTP 状态**恒为 200**
> （前端按 body 的 `code` 判，看着能用；但脚本 / 网关 / 浏览器下载只看状态码，全被骗）。
> 顺着它往下量，撞出更大的事：**「导出」从有 UI 起就没成功过一次** —— 点导出会真的发请求、
> 真的收到 200，但 `download` 事件从不触发，用户只看到
> `导出失败：Failed to execute 'createObjectURL' on 'URL'`（`dataPort.ts` 把整个 `AxiosResponse`
> 当 `Blob` 交给了 `URL.createObjectURL`，`as unknown as Blob` 把编译器嘴堵上了）。
> 修好之后立刻撞出第二个：**JSON 导出是半截文件**（自己 `new ObjectMapper()` 没 `JavaTimeModule`，
> 编到 `createdAt` 就抛；而响应头已经 200 提交，用户拿到 1 001 字节、`Content-Length` 却写着 1001 的
> "成功文件"）。现在：401 认证没过 / 403 没权限 / 404 不存在 / 409 冲突 / 400 参数不成立，
> **body 契约一个字没改**；导出三种格式都真落地（xlsx 4 412 B / csv 811 B / json 3 830 B）；
> 会话过期只弹一条提示、真的回到登录页并说明原因。还顺手量出第四条：**中文名附件下载成 `file`**
> （响应头塞中文是非法值 → 容器把整个 `Content-Disposition` 抹掉 → 前端退回 `|| "file"`，文件没有扩展名）。
> 见 BUG-220~224，尺子 `e2e/error-contract.mjs`(14) / `export-flow.mjs`(6) / `session-401.mjs`(7) /
> `attachment-name.mjs`(5)。再往下还有第五条（BUG-225）：删任务只删了附件**行**，
> 文件留在 uploads/ 里（165 个孤儿文件，表里一行都没有）。
>
> **上一轮（v2.22.33）在干什么**：给"对外边界"补尺子。以前**分页没有上限** —— 实测
> `POST /api/issues/query {"size":100000}` 一次拉回整表 **522 行 / 231 620 字节**；`{"size":-1}` 被
> MyBatis-Plus 当成"不分页"（同样全表）；`{"size":null}` 直接**拆箱 NPE → 500「服务器内部错误」**；
> `GET /api/audit-logs?size=-1` 更狠：**9784 行 / 2.2 MB / 785ms**（手写的 `Math.min(size,100)` 挡不住负数）。
> 现在越界/负数/显式 null 全部在进库前变成 **400 + 一句人话**，边界内的（20 / 200 / 审计 100）照旧；
> 兜底还有 `PaginationInnerInterceptor.maxLimit=200`。另外导出的 CSV 会给**以 `= + - @` 开头的标题**
> 前置一个单引号（以前 `=1+1` 原样落进文件，Excel 打开会算成 2 —— CSV 注入）。见 BUG-218 / BUG-219，
> 尺子 `e2e/bounds-guard.mjs`（20 条）。
>
> **上一轮（v2.22.29）在干什么**：把 v2.22.24 那句「缺陷泳道那一组没单独量过」量掉。加探针时先红在
> 「长按缺陷卡拖不动」，追下去**前两层都是尺子的错**（落点算到列表外面；`:put` 签名看着像错的，
> 用五种写法的变体矩阵逐个真拖——全都能拖，所以不改行为），**真缺陷在几何上**：空列 / 空泳道的
> 「暂无任务」占位在列表外面，那片不是投放区，卡拖过去**静默弹回**（BUG-204）。
> 修法：占位绝对定位 + `pointer-events: none`、列表 `min-height` → 120；A/B 实测（注入旧 CSS 复现旧几何）
> 45px→落点 430 弹回 vs 120px→落点 437 成功。触屏探针 16 → **25** 条。
> 顺手清掉本机演示库 12 张遗留测试卡 + 1 个遗留列；给 `core-flows` 补了收尾删卡，结果 CI #107 打回
> 一条「用例靠别人留垃圾」（BUG-205，用例侧）：`tour.mjs` 一直靠别的用例留下的卡当锚点，
> 库干净了就红在「4.卡片可点=false」——改成自己建一张、收尾自己删（12 条断言）。
> 同一批还红着三套（AI 降级 / 看板列设置 / 链路口径），都缺同一件东西：**看板上得有卡**。
> 修法两层：基线卡归 `seed-fresh-db.mjs`（空库补两张 `基线任务-1/2`，幂等），
> 其余用例需要就自己造、收尾自己删；`board-column-order` 的起点列改成「非终态列里的任务卡」。
> 还有一条独立的（BUG-206）：`chain-links` 的「@提及通知」在开发机上一直红——它挑的卡指派人正好是
> 被 @ 的人，而后端**有意**只发「新评论」不发「提到了你」（避免同一件事打扰两次）；改成挑空指派卡。
>
> **补记（v2.22.20 ~ v2.22.28）**：这 9 轮只写进了 `bug-log.md` 与 `项目功能完善计划.md`，本文件的逐轮段漏了；
> 一行摘要见 `AGENTS.md` 的「v2.22.20 ~ v2.22.28 — 补记」，完整经过在 `bug-log.md` 对应版本段。
>
> **这一轮（v2.22.19「清账夜」）在干什么**：不追新功能，逐条收口计划书里的欠账，每条都
> 「先造尺子 → 让数字决定改什么 → 改完再量 → 写文档」。已收口：① 看板卡片先看得见「这一步缺什么」
> （hover 路牌 → `✓ 可以推到「X」` / `✗ 推不到「Y」：缺什么`，与拖拽失败同源；顺手修掉面板第一帧
> 撒谎说「没有配下一步」）；② AI 每日额度原子化（BUG-190：12 并发上限 3，旧写法过去 12 次、
> 新写法恰好 3 次；`addOne` 删除，只留 `reserveOne`/`releaseOne`）；⑥ 成员用户四列投影
> （BUG-189：库→应用 -9.9%，口令哈希不再出库）；⑦ 主题字面量清到 0 处（暗色覆盖整段删除，
> 对比度浅 4.33 / 暗 5.99 仍达标）；③ 迁移收尾那句不再在语句失败时说「全部迁移完成」
> （BUG-154：V2 去 MariaDB 方言 + 语句级失败进 summary，故意塞坏语句实测变成「迁移结束但有 1 条语句失败」）；
> ④ 列顺序给了键盘可达的「← / →」按钮（边界 disabled，e2e 8 → 10）；⑤ 审计页那条
> `(project_id, created_at)` **量完决定不建**——`/api/audit-logs` 根本没有 projectId 参数，
> 38.7ms 是"应用不跑的形状 + 冷缓冲池"，百万行重测两个真实形状 1.02ms / 0.089ms 且建不建一个样；
> ⑧ 逻辑删除语义定成「删了就没了」（V32 加 `issues.deleted_at`，`tools/purge-soft-deleted.sql`
> 先看后删、默认 30 天；实跑 184 条全在 7 天内 → 可清理 0 条）；⑨ **CI run #86 红在「控件探针」**——
> 新加的列头按钮 22px / 间距 6px 碰了两条红线（≥8px 间距、≥28px 高度），改两行样式后四项全 0；
> 根因是本机漏跑清单里的 `node e2e/probe-ui.mjs --gate`。**CI 落点：#85 绿，#86 红在控件探针，
#87（`7e6bab2`）绿 17m29s，#88（只改 md）又红在同一条（探针固定 sleep，BUG-191），
#89（`05b7ce3`）绿 17m01s；**#90（只改 md）又红在 `验收矩阵 K`**——后端已通过、界面那一行还在，
查出 `Dashboard.vue` 的 loader 没有"只认最新响应"的保护（BUG-192），修完 **#91（`28f3853`）绿 13m01s、#92（只改文档）绿 13m19s，连绿两次收口**。**细节与实测表都在 `bug-log.md` 的 v2.22.19 段。
>
> **这一轮（v2.22.18）在干什么**：计划书 §八 剩下的那条「前提条件还差两种按需的：仅当逾期、仅当有附件」。动手前先量现状（写个探针把某条连线的 `prerequisites` 塞成 `["NOT_A_REAL_ONE"]`）——`POST /api/workflow` 回 `200` 存下来了，卡片照样推过去（`200 移动成功`），而设计器照挂锁图标、规则表原样打印这个 key：**对照组先炸了，这是「配了不生效」（BUG-186，High），不是「缺两条」**。所以先堵洞再加条件：① `KNOWN_PREREQUISITES`（5 条）/ `KNOWN_CONDITIONS`（3 条）白名单在 `validateConfig`（保存路径）校验，报错带"哪条线 + 可选值"；**判定路径保持容错**（库里已存的未知规则仍放行、只记日志，老数据不该在新版本里锁死人，有单测盯着）。② 新增 `DUE_DATE_REACHED`（已到截止日期）与 `HAS_ATTACHMENT`（至少一个附件），`WorkflowService` 多注一个 `AttachmentMapper`。③ **一处故意的口径不一致**：验收标准 / 子工作项在"一条都没有"时放行（没有可检查的东西 = 条件天然成立），而"已到截止日期"在没填日期时**拦**——否则留了一条"清空截止日期就能绕过"的路；拦住不是死路，原因里写了「先设一个日期」。这段差异写进了方法注释、设计器提示文案和 bug-log。④ 顺手把设计器那句「评论与逾期是硬条件」改成真话（当时根本没有"逾期"这条前提，下拉里只有 3 条）。⑤ **尺子**：`workflow-guard` 13 → 19（未知前提被拒 / 没日期拦 / 未来拦 / 过了放行 / 没附件拦 / 传了放行），`workflow-canvas` 10 → 11（下拉里真有 5 个选项——第一次跑读到空数组，是 popper 还没可见就去读了）。⑥ **CI #79 把一条用例侧的洞打出来了（BUG-187，Low）**：`ai-degrade` 三条断言全红、注解只剩超时 + `url=/login`，真因是登录没验（填完点一下、睡 2.2 秒就走）；改成点 3 次 + `waitForURL` 等真的离开登录页，失败时同时报「页面提示」和「直接调 `/api/auth/login` 的结果」——**产品代码没动**。
⑦ **BUG-188（Medium，用例侧，run #81 又红打出来的）**：`workflow-guard` 18/19 红在「设计器责任人下拉」——**与 run #76 同一句超时、同一个检查点**。更要紧的是 v2.22.17 为 #76 加的「现场」取证**一次也没生效**：它在错误消息第 156 字，外层 `record(..., oneLine(e))` 只取前 160 字。修法＝现场放最前面 + 上限 160 → 600 + 第一次没出来时重载再等一次（重载后出来了也要打 `⚠ WARN` 留痕）。**设计器偶尔 20 秒不出来的根因仍未确认**。
>
<details>
<summary>v2.22.17 的「当前状态」与「这一轮」两段（原样保留，不删）</summary>

> **当前状态（v2.22.17 · BUG-183~185 已收口）** — 后端 **297 项（39 个测试类）**单测全绿；e2e **17 套 180 检查点 + 3 探针**全绿（另有 `two-instance` 单独 job，**也验写路径**）；空库启动自动建 **40 张表**、跑 **31 个迁移脚本**；Bug 账 **185 条全修**（Critical 6 / High 56 / Medium 73 / Low 50），**KNOWN 0**。
>
> **这一轮（v2.22.17）在干什么**：上一轮收尾写的「仍然没做」——看板上拖整列换顺序（`PUT /api/board/column/sort` 同样只有后端）。做法是把列容器交给 `vuedraggable`、把手只认列头（`handle=".board__column-header--draggable"`，卡片那层是另一个 draggable，靠 handle 分开手势），松手调接口、以库为准重画；新套件 8 条断言盯着「顺序真的落库 + 卡片还能拖」。顺手撞出两个 bug：**BUG-183（Low）** 接口文档把排序请求体写成裸数组（照文档写必 400）；**BUG-184（High）** 排序列只校验第一个列 id 的项目，夹带别人项目的列也能改（实测一个只管项目 1 的账号把项目 296 的列顺序改了）——授权不变式已挪到看得见每列 `projectId` 的服务层。还有 **BUG-185（Medium）**：收尾跑全量时「主链路」和「新手引导」同时红在同一条断言（进度 `1 / 4`，本该 6 步）——把 `/api/board/1` 延迟 3 秒即确定性复现，引导的就绪门槛只看容器不看数据，锚在卡片上的两步被静默跳过；门槛改成等任务列的第一帧数据，并加了一条「延迟 2.5 秒仍讲满 6 步」的回归断言。
>
</details>
>
<details>
<summary>v2.22.16 的「当前状态」与「这一轮」两段（原样保留，不删）</summary>

> **当前状态（v2.22.16 · BUG-182 已收口）** — 后端 **294 项（39 个测试类）**单测全绿（这一轮没动后端）；e2e **16 套 170 检查点 + 3 探针**全绿（另有 `two-instance` 单独 job，也验写路径）；空库启动自动建 **40 张表**、跑 **31 个迁移脚本**；Bug 账 **182 条全修**（Critical 6 / High 55 / Medium 72 / Low 49）、KNOWN **0**。**看板的列，现在看板上就能管**：列头 28×28 齿轮 → 列设置弹窗（改列名 / 切终态列）、列尾「+ 新建列」、弹窗里删列（列里还有卡时按钮**点不动**，并写明「先把它们挪走」）；后端 `POST/PUT/DELETE /api/board/column` 早就在、也都带成员校验，缺的一直是前端入口——**「后端有能力、前端没入口」同样是功能缺失**。跨实例写、并发写、量级与查询的结论维持前两轮水平（两台一起写 13/13、单实例 40 并发 13/13、我的工作台 19 / 全员任务流 18、`activity_logs` 5 个索引、`probe-ui --gate` 四项全 0，浮层覆盖 11 → **12**）。**BUG-182（Low）**：`ProjectBoard.vue` 4 行中文注释是编码事故的残骸（`// 鐪嬫澘搴曢儴缁熻…`、3 行夹私用区字符），按上下文重写 + 全仓扫描确认 0 处。前端 `vue-tsc --noEmit` 通过。**CI**：run #72（`0b4ee75`）红在「静态体检」（本地漏跑 `check-unstyled`，少一条样式），修完 **#73（`fa5701a`）两个 job 全绿**（`e2e` 10m36s / `two-instance` 1m51s）；记落点的 **#74（`66f603e`，只改文档）也全绿**。
>
> **这一轮（v2.22.16）在干什么**：计划书 §八 一直挂着「看板自己的列设置入口（`POST/PUT /board/column` 前端从没调过）」——终态最直接的使用者就是看板（拖进去算不算完成），用户却只能去工作流设计器里勾。① **先立尺子**：`e2e/board-column-settings.mjs` 17 条断言，判据一律「以库为准」（弹窗照抄库里的值 / 刷新后仍在 / 库回查 `is_terminal` / 库里删没删）。它第一次跑红在**用例自己**：数「看板还剩几列」时把缺陷那 6 列也算进去了（`board__column--bug` 被 `v-show` 藏着但仍在 DOM 里，库里剩 3 列、页面数出 9）→ **改尺子不改产品**，17/17。② **做入口**：列头 28×28 齿轮（28px 是控件探针的点击目标下限，别为好看压到 24）+ 列设置弹窗 + 列尾「+ 新建列」+ 「删除这一列」。新建默认**普通列**（不按列名猜终态，那是旧口径）；删除在列里还有卡时 `disabled`。文案必须写「**改名不会改变这个标记**」——BUG-171 摊开的正是「按列名猜终态」，改名会把整列口径一起改掉，这个事实要让改名字的人**在按保存之前**看见。③ **新界面必须被尺子量到**：`probe-ui.mjs` 浮层 **11 → 12**（多了「列设置弹窗」），四项全 0。④ **BUG-182（Low）**：4 行中文注释是「UTF-8 被当 GBK 读了一遍再存回去」的残骸，3 行夹私用区字符；注释不影响运行，但它是**给下一个人看的事实**，坏掉和撒谎一个性质——按上下文重写、全仓扫 0 处；**没接进 CI**：判据抓不到已被替换成问号的那类（这 4 行里就有 1 行），接成红线会给人「已经防住了」的错觉。⑤ **顺手加固一条会白等的路**：全量跑时「在线状态」被 360 秒看门狗杀了一次，尾部输出只到「基线」那行（说明挂在起浏览器那段）——单跑两次 4/4 全过、复现不了，所以**不改产品**，只给 `chromium.launch` 加 60 秒上限 + 两句进度日志。⑥ **仍然没做**：看板上拖整列换顺序（`PUT /api/board/column/sort` 同样只有后端）。
>

</details>


<details>
<summary>v2.22.15 的「当前状态」与「这一轮」两段（原样保留，不删）</summary>

> **当前状态（v2.22.15 · BUG-181 已收口）** — 后端 **294 项（39 个测试类）**单测全绿；e2e **15 套 153 检查点 + 3 探针**全绿（另有 `two-instance` 单独 job，**现在也验写路径**）；空库启动自动建 **40 张表**、跑 **31 个迁移脚本**；Bug 账 **181 条全修**（Critical 6 / High 55 / Medium 72 / Low 48）、KNOWN **0**。**跨实例写这轮才第一次量**（新探针 `e2e/perf-multi-instance.mjs`，A/B 各一半请求、共用一个 MySQL、五个场景 13 条断言）：建卡 40/40 编号唯一且连号、拖拽（不同位置 / 同一位置）全成功且列内排序位不重号、抢同一张卡 12/12 无 500、MOVE 日志 +20 没放大、死锁 +0 —— 写路径在两个进程上**站得住**。唯一红的是 **BUG-181（Medium）**：AI 每日额度记在 `AiService` 的 `ConcurrentHashMap` 里，两个实例各算一份（用户能用 2 倍额度、`/api/ai/usage` 的数随问到哪台而变、重启清零）；迁移 **V31** 建 `ai_usage_daily`（一人一天一行、唯一键）+ `INSERT ... ON DUPLICATE KEY UPDATE used = used + 1`，修后两台实例都报 `used=3 / remaining=97`。顺手把一条老"没做"量成了"不会发生"：「并发钉同一位会留下并列排序位」——单实例 40 并发 × 2 轮、跨实例 40 并发 × 2 轮并列**始终 0**（腾地方那句区间 UPDATE 的 next-key 锁本来就把同列插入串行化了），为此加过的列锁**已撤掉**，改由探针断言钉住。查询条数、写路径、前端尺子维持上一轮水平（我的工作台 19、全员任务流 18、`activity_logs` 5 个索引、一次写 1 条日志、`probe-ui --gate` 四项全 0）。CI：**run #70（`3e53193`）两个 job 全绿**（`e2e` 10m23s / `two-instance` 2m01s），新增的「跨实例写探针」第一次在真实 runner 上通过。
>
> **这一轮（v2.22.15）在干什么**：上一轮收尾写的下一步是「① 跨实例并发：两个进程同时写同一个项目」。单实例的并发能靠进程里的东西（请求级行缓存、代理、重试）兜住一半，跨进程只剩数据库自己（唯一键、行锁、`LAST_INSERT_ID` 的会话归属），而"接口 500 但单机复现不出来"多半待在这条缝里。做法照旧：**先造尺子，再让数字决定改什么**。① 新探针 `e2e/perf-multi-instance.mjs`：一半请求打 :8080、一半打 :8081，五个场景（抢编号 / 抢排序位（不同位置 + 同一个位置）/ 抢同一张卡 / 快照与日志 / AI 额度），判据一律**以库为准**、每个请求一条新连接（`Connection: close`，沿用 BUG-180 的教训）。② **接进 CI**：`two-instance` job 以前只验"读"（跨实例在线、跨实例广播），现在补「装 mysql-client → 灌量级数据 → 跑跨实例写探针（**当门槛**）→ 清理」，失败把 `FAIL` 行打成注解（`if: failure() || cancelled()`）。③ **BUG-181**：限额这类计数记在进程里就等于没有——两个实例各算一份，界面上的「剩余次数」还随负载均衡变。落库（V31）+ 原子 +1 之后两台报同一个数。④ **一条"没做"被量成了"不会发生"**：并列排序位真去量是 0，多出来的列锁只会白付延迟，撤掉、改成探针断言。**教训**：上一轮是"没复现就不算修好"，这一轮补另一半——**没复现就别急着修**。⑤ **仍然没做到**：`checkQuota` 是"先读再写"，两台机器同一瞬间各自读到 99 会双双放行，极端并发下可能多用一两次（比"各算一份"收窄两个数量级）；要硬上限得把"占额度"做成一次原子操作，记在 bug-log 里。
>

</details>

> **写这一段的规矩**：「当前状态」只放当轮的数字与结论，条目化、别超过 10 行；完整经过写进 `bug-log.md` 版本段，原文塞进下面的 `<details>` 折叠起来——**不删**。这样新加一段不用重写上面全部内容。

<details>
<summary>v2.22.14 的「当前状态」段（原样保留，不删）</summary>

> **当前状态（v2.22.14 · BUG-173~180 已收口）** — 后端 **292 项（39 个测试类）**单测全绿；e2e **15 套 153 检查点 + 3 探针**全绿（另有 `two-instance` 单独 job）；空库启动自动建 **39 张表**、跑 **29 个迁移脚本**；Bug 账 **180 条全修**（Critical 6 / High 55 / Medium 71 / Low 48）、KNOWN **0**；**并发写这轮才第一次量**（新探针 `e2e/perf-concurrent.mjs`，20 并发 × 2 轮）：修前同一项目同时建卡 **7/20、13 个 500**，修后 **40/40**；同批移动 18/20 → **20/20**；40 并发 × 3 轮 **12/12 断言全绿**（建卡 p95 909ms / 移动 1221ms）。三处根因各一句：编号从「MAX+1」换成**序列表原子自增**（迁移 **V29**，`issue_key_sequences`）；统计快照挪到**事务提交之后**（派生数据不许否掉用户的写）；`sortOrder` 现在会**给别人腾位**（`shiftSortOrdersFrom`，拖到列顶真的排第一）。死锁在 **Controller 层重试 3 次**（事务外），三次都用尽才如实报 409「并发冲突…请重试」。查询条数、写路径、前端尺子维持上一轮水平（我的工作台 19、全员任务流 18、`activity_logs` 5 个索引、一次写 1 条日志、`probe-ui --gate` 四项全 0）；CI：**#58 / #59 / #60 / #61 连续全绿**（12m20s / 12m08s / 9m51s / 10m16s）。
>
> **这一轮（v2.22.14）在干什么**：上一轮收尾的"还没做"里有一条一直搁着——写路径的**并发**压力。串行的 `perf-write` 只证明"一次写多快"，证明不了抢号、抢排序位、抢同一份快照行、死锁这些只在同时发生时才出现的事。所以先造尺子：`e2e/perf-concurrent.mjs` 四个并发场景 + 一条串行语义检查，一跑就红，四个 BUG 全是它指出来的。① **BUG-173（High）**：`MAX+1` 让同一瞬间的请求算出同一个号，一起往 `uk_issue_key` 上插 → 间隙锁互等成死锁，而分配器只 catch 了撞键 → **13/20 是 500**；换取号方式（不是加大重试——死锁是事务级回滚，重试救不了）。② **BUG-174**：一次拖动曾在同一事务里重算整份交付快照（先删后插 8 行），并发时抢锁牺牲掉的是用户的移动；挪到 `afterCommit`。③ **BUG-175**：`sortOrder` 原样写库不挪别人 → "拖到最上面"显示在最下面（界面撒谎）；加了一句 UPDATE。④ **BUG-176**：挪位让锁顺序更易绕成环 → Controller 层事务外重试。单测 276 → **292**，迁移 28 → **30**，表 38 → 39。收尾时又挖出 **BUG-178（High）**：把库清干净重灌量级数据后 S1 只剩 **9/20**——`issue_key_sequences` 里**行不存在**时，20 条 upsert 全压在一个还不存在的唯一键上，间隙锁互等成死锁；修法是「行必须早于并发存在」（迁移 `V30` 补齐所有项目 + 建项目时 `initIssueSeq` + SQL 种子末尾回填）+ `ConcurrentWriteRetry` 兜底，修后 12/12、40/40。最后还有 **BUG-179（Medium，尺子侧）**：只改文档的 run #66 卡在「跑全部 e2e」、静默 40 分钟被取消且零现场 → `run-all.mjs` 加单套看门狗（默认 6 分钟、SIGKILL、说清"卡住了不是断言失败"），注解与产物改成 `failure() || cancelled()`。再往后 **BUG-180（Medium，尺子侧）**：run #67 的并发探针红在`TypeError: terminated` 与"编号有空洞"，而库里 40 行都在 —— 修法是 `Connection: close` + S1 **以库为准**。**run #68（`0e95d44`）两个 job 全绿**（`e2e` 9m35s 含并发探针 / `two-instance` 2m06s）。推送后 CI run #63 红了一次（**BUG-177**，用例侧）：`验收矩阵` 的 K 用固定 `sleep(3000)` 等「待我处理」那一行，runner 慢一点就是"行=0"，而且失败详情缩进在 `FAIL` 下一行、注解只捞 `FAIL` 开头的行 → 现场丢了；改成等行出现/消失 + 一行带现场，本机连跑 2 次 13/13，**没在 runner 上复现，不声称确认根因**。
>

</details>


<details>
<summary>v2.22.13 的「当前状态」段（原样保留，不删）</summary>

> **当前状态（v2.22.13）** — 后端 **276 项**单测全绿；e2e **15 套 153 检查点 + 3 探针**全绿（另有 `two-instance` 单独 job）；空库启动自动建 **38 张表**、跑 **28 个迁移脚本**；Bug 账 **172 条全修**（Critical 6 / High 53 / Medium 67 / Low 46）、KNOWN **0**；**终态从"列名里有没有完成"改成列上的数据**（`board_columns.is_terminal`，迁移 **V28** 回填，升级当天口径不变）：改列名不再改完成率，多终态（「已完成」与「已上线」并列）成立；**工作流前提条件 1 → 3**（验收标准 / 至少一条评论 / 子工作项都完成）；查询条数、写路径、前端尺子维持上一轮水平（迭代概览 6、燃尽图 6、工作项详情 7、速率图 6、累积流图 5、我的工作台 19；一次写 1 条日志、`activity_logs` 5 个索引；`probe-ui --gate` 四项全 0）；CI：**#58 / #59 / #60 / #61 连续全绿**（12m20s / 12m08s / 9m51s / 10m16s）；另一侧的证据：本轮全量跑先红了 `AI 降级`，真因是这套用例杀引导杀早了（BUG-172，看板引导在数据回来后自己长出来），改成写 `mimo_tour_state` + 先等看板再杀引导。
>
> **这一轮（v2.22.13）在干什么**：上一轮留的下一步是"工作流的两个缺口"。① **终态是猜出来的**——只有一处依据是列名匹配 `完成/done/关闭/closed`，于是把「已完成」改名成「已发布」，那一列立刻不算完成（BUG-171）。v2.22.0 当时的修法是把设计器那个勾选框**收掉**（不撒谎优先），根因留着；这轮补上数据来源：`is_terminal` 上列 + V28 按老规则回填 + 判定收口 `BoardColumnRules.isTerminal` + 设计器勾选写回列（`syncTerminalFlags`）+ 读出按列回填节点（`overlayTerminalFlags`）。② **前提条件**从 1 条变 3 条，`HAS_COMMENT` / `CHILDREN_DONE` 各有"一条都没有"的处理口径（不拦 / 拦）。单测 262 → 276，e2e 148 → 153。
>

</details>

<details>
<summary>v2.22.12 的「当前状态」段（原样保留，不删）</summary>

> **当前状态（v2.22.12 · BUG-169~170 已收口）** — 后端 **262 项**单测全绿；e2e **15 套 148 检查点 + 3 探针**全绿（另有 `two-instance` 单独 job）；空库启动自动建 **38 张表**、跑 **27 个迁移脚本**；Bug 账 **170 条全修**（Critical 6 / High 53 / Medium 66 / Low 45）、KNOWN **0**；**查询条数**（`e2e/query-probe.mjs`，26 个接口）本轮又降一档：迭代概览 **8 → 6**、燃尽图 **7 → 6**、工作项详情 **8 → 7**、速率图 **7 → 6**、累积流图 **6 → 5**、我的工作台 **20 → 19**，量过的接口里**同一行重复取全部归零**；全员任务流仍是 **19**（没有重复取行，是 13 次批量查询 + 5 次权限判定）；写路径仍是「一次写落 1 条日志 + `activity_logs` 5 个索引」；前端尺子 `probe-ui --gate` 四项全 0；CI：**#58 / #59 / #60 连续全绿**（12m20s / 12m08s / **9m51s，本轮 `df4a828`**），#57 那次红已定性为 BUG-168（Vite 按路由按需编译撞上用例 20 秒预算，已加逐路由预热 + 失败现场）；另一侧的证据：本轮全量跑时 `工作流守卫` 在本机也红过一次，真因是 `/teams/invite` 悄悄失败（BUG-170，用例没看返回码），已让它第 1 秒就说清原因。
>
> **这一轮（v2.22.12）在干什么**：上一轮留的下一步是"先让诊断脚本带上参数"。照做之后**推翻了一半假设**——`/workbench/my` 里那两对 `issues WHERE id=?`、`users WHERE id=?` 是**不同的行**（工作项 vs 指派人），只有项目那一对是真重复；真正普遍的形状是**Controller 鉴权取一次、Service 组装再取一次**。新增 `com.mimo.support.RowCaches`（`RequestScopedCache` 的 `row` 命名空间：按 id 取项目/迭代/工作项，请求级、无上下文不缓存、null 也记住），把 6 个接口的"鉴权端 + 组装端"都改成走它；写到这三张表就必须 `invalidateAll()`，在 8 个服务类 30 处写语句后各加一行。少打 7 条查询，重复组归零。

</details>

<details>
<summary>v2.22.11 的「当前状态」段（原样保留，不删）</summary>

> **当前状态（v2.22.11 · BUG-166~168 已收口）** — 后端 **255 项**单测全绿；e2e **15 套 148 检查点 + 3 探针**全绿（另有 `two-instance` 单独 job）；空库启动自动建 **38 张表**、跑 **27 个迁移脚本**；Bug 账 **168 条全修**（Critical 6 / High 53 / Medium 66 / Low 43）、KNOWN **0**；**查询条数**（`e2e/query-probe.mjs`，26 个接口）：权限判定改成请求级缓存后 全员任务流 **22 → 19**、我的工作台 **21 → 20**，累积流图 6、项目列表 5/5、其余不变；写路径仍是「一次写落 1 条日志 + `activity_logs` 5 个索引（含 2 条覆盖索引）」，「历史动态」100 万行 0.058ms；**归档量出来不需要**；前端尺子 `probe-ui --gate` 四项全 0；CI：**#53（`5d985c9`）12m01s、#55（`4a21e67`）11m29s、#56（`bd2b78f`）12m20s 全绿**；#50 / #54 两次红灯同内容随后全绿（判为 runner 抖动，已给失败详情加"压成一行带现场"）。
>
> **这一轮（v2.22.11）在干什么**：把"权限判定"从"每次现查"改成"一次请求只问一次"。真做起来分成两半：**一半是合并重复问句**（`usersWithPermission` 里固定追加的"谁是 SUPER_ADMIN"与权限码无关，问两个码就查两遍；`usersWithPermissionInScope` 每个团队又重跑一遍批量判定 = N 个团队 2N 条重复，BUG-166），**另一半才是缓存**（新增 `com.mimo.support.RequestScopedCache`：挂在请求 attributes、结束即失效、**没有请求上下文就不缓存**、null 也记住、键带输入全貌，BUG-167）。接进去 7 个入口 + 6 处写入失效点，权限相关查询 `/workbench/team` **8 → 5**、整体 **22 → 19**。守住它靠 8 条新用例：同请求只查一次 / 换人不能串 / 无请求不缓存 / null 也缓存 / 改完失效。另有 **BUG-168**（用例侧）：CI 只预热入口模块、Vite 按路由按需编译（本机首编登录+入口 9.7s、看板首访 1.85s），撞上用例 20 秒预算就会时红时绿（run #57）；已加 `e2e/warm-frontend.mjs` 逐路由预热 + `workflow-guard` 的 `oneLine`/`ctxNote`/`waitBoard`，**没复现不宣称修好**；补完后 **run #58（`0d21df4`）12m20s 全绿**。
>

</details>

<details>
<summary>v2.22.10 的「当前状态」段（原样保留，不删）</summary>

> **当前状态（v2.22.10 · BUG-163~165 已收口）** — 后端 **247 项 / 35 套**测试全绿；e2e **15 套 148 检查点 + 3 探针**全绿（另有 `two-instance` 单独 job）；空库启动自动建 **38 张表**、跑 **27 个迁移脚本**；Bug 账 **165 条全修**（Critical 6 / High 53 / Medium 65 / Low 41）、KNOWN **0**；**查询条数**（新探针 `e2e/query-probe.mjs`，26 个接口）：修掉三处 N+1 后 我的工作台 **33 → 21**、全员任务流 **28 → 22**、累积流图 **17 → 6**、项目列表 **17/13 → 5/5**；写路径仍是「一次写落 1 条日志 + `activity_logs` 5 个索引（V26 删 `idx_project`、V27 换 2 条覆盖索引）」，「历史动态」100 万行 0.058ms；**归档量出来不需要**（阈值 > 500 万行 / 归档扫描 > 500ms，脚本已备好）；前端尺子 `probe-ui --gate` 四项全 0；CI 真实 runner **#45~#49 连续全绿**（#47 `a086985` 12m42s、#49 `79e03ce` 12m49s），**#51（`c5f8c6b`）11m12s 全绿**、**#52（`390af0f`）11m56s**、**#53（`5d985c9`，本轮）12m01s** 也全绿；#50 与 #54（`a75e523`，只改文档）都红过一次、同内容随后全绿（判为 runner 抖动；#54 红在 `AI 降级` 的 `.issue-card-wrapper` 等 20 秒，本地连跑 3 次全过，已把这条用例的失败详情压成一行带现场；改完 **#55（`4a21e67`）11m29s 全绿**，见 `bug-log.md`）。
>
> **这一轮（v2.22.10）在干什么**：把「一个请求到底查了几次库」量成数字。上一轮留的下一步是"继续扫循环里查库"，但这轮没照 grep 结果逐个怀疑，而是先写 `e2e/query-probe.mjs`（`SHOW GLOBAL STATUS` 的 `Com_select/insert/update/delete` 前后差值，26 个接口按条数倒序）——**一量发现最贵的三处里有两处不在循环里**：`ProjectService.toVO` 每个项目各查一次用户和团队（BUG-163，`/projects/my` 17 → 5）、`buildTrend` 里逐项目查看板列（BUG-164，`/workbench/team` 28 → 22）、`getCfd` **每次读都 DELETE + 4 条 INSERT 重算今天那张快照**（BUG-165，17 → 6，读接口在写库）。顺手抓到自己的错：探针第一版把"鉴权 + 主查询"的 5 条也喊成 N+1，按量出来的分布重新定档（≤5 / 6~9 / ≥10）。还没做：`filterTeamAdmins` 固定 `4 + 2×团队` 条，占 `/workbench/team` 剩下 22 条里 8 条，要压下去得做**请求级缓存**。
>

</details>

<details>
<summary>v2.22.9 的「当前状态」段（原样保留，不删）</summary>

> **当前状态（v2.22.9 · BUG-150~162 已收口）** — 后端 **244 项 / 35 套**测试全绿；e2e **15 套 148 检查点 + 3 探针**全绿（其中一轮带着 100 人压测数据跑，另有 `two-instance` 单独 job）；空库启动自动建 **38 张表**、跑 **27 个迁移脚本**；Bug 账 **162 条全修**（Critical 6 / High 53 / Medium 63 / Low 40）、KNOWN **0**；写路径：`activity_logs` 索引 **6 → 5**（V26 删 `idx_project`）+ **2 个换成覆盖索引**（V27），「历史动态」100 万行 **248ms → 0.058ms**、「按操作人筛审计」**211ms → 0.025ms**，**一次写落的日志 2 → 1**；**归档量出来不需要**（触发条件 > 500 万行 / 归档扫描 > 500ms，脚本 `tools/archive-activity-logs.sql` 已备好并实跑验证）；前端尺子 `probe-ui --gate` 四项全 0；CI 真实 runner **run #42 全绿**（`d3d4c2e`，墙钟 13m49s：`e2e` 646 秒 / `two-instance` 101 秒；比 #40 多的 109 秒里 77 秒是 `安装 Playwright` 没命中缓存，逐 step 对比过）；收尾的 **run #44（`f28b5db`，只改文档）也全绿** 12m8s。
>
> **这一轮（v2.22.9）在干什么**：量写路径，然后按数字决定索引怎么收敛。第一轮发现一次写落**两行**日志（切面一条 + 服务层一条，且切面的 `target_id` 填的是父对象 id、`request_id` 每行随机）→ 新增 `service/ActivityLogService` 当**唯一写入口**，5 个重复注解去掉，`V26` 删掉纯交税的 `idx_project`。第二轮把量尺升到 20 万 / 100 万行才发现真正的问题不是"表太长"而是**索引最后一列不是排序键**：`idx_target`/`idx_user` 定位完还要全量回表 + filesort（历史动态 100 万行 248ms、冷缓冲池 1171ms；按操作人筛 211ms）→ `V27` 换成覆盖索引（索引仍 5 个），读侧掉到 0.1ms 量级、写侧交替三轮 A/B 无退化。归档用同一把尺子量完：六条真实查询都被索引压平，只有"按时间切老数据"线性涨（55→181ms）→ **现在不归档**，只留触发阈值 + 分批脚本。顺手三个「尺子」问题：写放大按 action 汇总把评论算成 0 条（评论其实是 `CREATE+COMMENT`）、e2e「筛空闲」检查点假设全队不到一页（100 人时 34 vs 30 直接红）、以及上一轮的引导遮罩竞态。
>
> **更早的版本**：往下每条一段，不删。
>

</details>

<details>
<summary>v2.22.9 原始记录（当时一口气写下来的那段，保留不删）</summary>

> **最新版本**：v2.22.9（2026-12-01）— 写路径：一条写记了两条日志，一个索引纯交税（BUG-150~156）。新探针 `e2e/perf-write.mjs`（6 个写接口 p50/p95 + 写放大，库里没有「压测团队」就退出 2）一跑就露馅：一次新建在 `activity_logs` 里是两行——`request_id=9518edb2… target_id=151`（项目 id）和 `request_id=NULL target_id=2631`（工作项 id）。**BUG-150**：切面 `@AuditLog` 记一条、服务层 `insert` 再记一条（工作项新建/更新/删除、项目更新/删除共 5 条路径）。**BUG-151**：切面 `targetId` 填的是父对象 id——ISSUE 填 `projectId`、PROJECT 填 `teamId`、COMMENT 填 `issueId`、APPROVAL 填 `teamId`；SpEL 解出「别人的 id」是静默的，看着有值其实按对象查永远查不到。新增 `service/ActivityLogService` 当唯一写入口（业务字段调用方给、审计字段统补、写失败只 warn），5 个重复注解去掉，其余注解改 `#result.data.id`，`TeamController.create` 原来不填的补上。**BUG-152**：`request_id` 每行 `UUID.randomUUID()`，审计页「串联同请求」只查得到自己，MOVE 干脆没填 → 同请求共享（请求属性缓存 + `X-Request-Id` 优先）。**BUG-153**：`tools/bench-activity-index.sql` 四张 `CREATE TABLE … LIKE` 影子表各插 2 万行（6 索引 1267.6 / 5 索引 1126.3 / 4 索引 1010.5 / 1 索引 711.9 ms），`tools/bench-activity-read.sql` 逐条对照六条真实读查询（全部走复合索引前缀或 `idx_created_at`，最差差 0.05 ms 量级）→ `V26` 删 `idx_project`；`idx_request_id` 再省 116 ms 但删了按它查从 0.007 ms 退化到全表扫 6.17 ms，留着。**尺子自己撒谎三连**：BUG-154 迁移收尾说「全部迁移完成」而 `V2__issue_type_specialization.sql` 每次启动 `failed=2`（MariaDB 方言 `ADD COLUMN IF NOT EXISTS`，MySQL 8 不认，它要的列 `V0` 早就建好）；BUG-155 写探针时间窗用 `toISOString()`（UTC），+8 区等于把窗口前挪 8 小时，「本轮 629 条」真实是 80 条；BUG-156 写探针的删除是逻辑删除，三轮后 `issues` 619→689 行，读探针 85→140→155ms，差一点误判「删索引把读搞慢了」→ 补 `tools/perf-cleanup-write.sql` 按前缀物理清。结果：写 p50 31/26/30/18/17/29 → 33/27/38/25/18/26 ms（**噪声范围内，不宣称变快**），确定的是每次写落日志 2 → 1、索引 6 → 5；审计语义同一脚本验过（改一次缺陷状态按对象查历史 3 条 vs 改前 5 条、两条日志共用一个 requestId、按新项目/评论/团队 id 查各命中 1 条 vs 改前 0 条）。后端 244 项测试（新增 `ActivityLogServiceTest` 7 条）、e2e 15/15 148/148 3/3、`probe-ui --gate` 四项全 0。没做：`summary()` 仍看不见语句级失败；没做重压（并发写 / 百万行日志）；本地 `npm run build` 跑不通（非 ASCII 路径），产物只在 CI 上验。

</details>

<details>
<summary>v2.22.8 原始记录（当时一口气写下来的那段，保留不删）</summary>

> **最新版本**：v2.22.8（2026-11-29）— 把静态尺子伸到「动态类名」上，自测抓到尺子自己瞎（BUG-147~149）。用户要求「把 `check-unstyled` 扩到 `components/`」，先量才发现 `frontend/src` 一直递归扫、`components/` 早就在里面，真正漏的是**动态类名**。BUG-147：`team-flow__stat--${tone}` 拼成半截名字被旧代码跳过，现在提 12 个前缀反查变体样式 + 收脚本里 6 个类名字面量，查不到即 exit 1。BUG-148（自测抓到的）：判据把 `a__b` 退成 `a`，`.board__preset-btn` 只要 `.board` 有样式就算过，**正好是 BUG-139 那一类**；改成只退 `--modifier`，并把 SCSS 嵌套从近似换成按花括号真解析 `&`，误报归零。BUG-149（Low）：收紧后报 7 条，4 条**一条规则都没有**——`wiki__page-actions`、`wiki__attachment-actions`、`worklog__actions`、`ai-chat-panel__avatar`（AI 欢迎卡片那个「AI」是裸 div 里两个字母）；补 flex + `--space-*` + 主题色。另 3 条进 `KNOWN_OK` 并写理由（共 8 条）。顺手给尺子加 `--selftest`（5 项断言，CI 先自测再判红）——**尺子坏了会安静地说「干净」**。结果：0 缺失 + 8 已核实 + 12 前缀全找到变体；e2e 15/15、148/148、3/3 探针；`vue-tsc` 通过；`probe-ui --gate` 四项仍全 0。没做：`&--#{$tone}` 只能判「有变体」、判不出值对不对；脚本只收「像类名」的字面量；仍只扫 `frontend/src`。

</details>

<details>
<summary>v2.22.7 原始记录（当时一口气写下来的那段，保留不删）</summary>

> **最新版本**：v2.22.7（2026-11-28）— 把尺子接进 CI（BUG-145~146）。`probe-ui --gate` 四项任一 > 0 即 exit 1、浮层没打开也算失败；`check-unstyled` 有缺失即 exit 1；两步进主 job 且排在灌量级数据之前（5000 条活动日志会把页面撑成另一种形状）；runner 上 `apt-get install fonts-noto-cjk`，否则中文渲染成方框、量宽度失真。同时给探针加了"第二层浮层"（teleport 到 body 的下拉与日期面板，浮层 9 → 11 个），一量就报 6 处过矮 + 3 处 0 间距：只有 4 个 `.el-picker-panel__icon-btn` 16px 是真缺陷（全站最矮，覆盖到 24px）；`.el-date-picker__header-label` 是文字型 `role="button"`（20px = 行高，正常），0 间距是日期 grid + 「上一年/上一月」连体导航。判据新增"纯图标钮 24px""文字型 role=button 20px"两档并写明理由。结果：浮层段 过矮 **10 → 0**、间距 **4 → 0**，静态页段维持全 0，两个尺子从此是 CI 红线。没做：`check-unstyled` 仍只扫 `frontend/src`；探针在 runner 上的稳定性只验了一轮；截图不进 CI（产物下载要鉴权）。

</details>

<details>
<summary>v2.22.6 原始记录（当时一口气写下来的那段，保留不删）</summary>

> **最新版本**：v2.22.6（2026-11-28）— 把尺子伸进"要交互才出现"的界面（BUG-143~144）。v2.22.5 只量了 12 个静态路由，而命令面板（Ctrl+K）/ 通知下拉 / AI 面板 / 新建工作项下拉 / 工作项弹窗 / 任务详情抽屉 / 迭代规划抽屉 / 日历新建事件 / 角色编辑弹窗这些"位置最挤"的地方一条都没量过。给 `e2e/probe-ui.mjs` 加 B 段（每层 `{label, open, scope}`，`scope` 决定只量浮层内部），两个坑写进注释：①「新建工作项」页面里有好几个隐藏的 `.el-dropdown-menu`（高度 0），按 attached 等会量到隐藏层 → 等 `:visible`；②「任务详情抽屉」的 `.flow-task` 只在「全员」模式下存在 → 先切 `.admin-scope` 再点卡片。量出 4 处：AI 面板两个裸 `<button>` 24px 高、间距 4px → 包成胶囊分段（28px + 组内 2px）；任务抽屉关闭按钮 26px → 28px。**BUG-144**：`check-unstyled` 加"主干剥离"（`a__b--c` → `a__b` → `a`），假阳性从 194（其中 150 假）收到 6，剩 5 个逐个核实（`.role-tabs`/`.role-table`/`.td-chat-emoji-btn` 是 Element 组件语义标记，`.review-panel`/`.governance-panel` 是容器类）后进 `KNOWN_OK` 并打印理由。结果：覆盖 12 页 + 9 浮层，浮层段间距 **1→0**、过矮 **3→0**，静态页段维持全 0，`check-unstyled` 报 **0 缺失 + 8 已核实 + 12 个动态前缀全找到变体**（`--selftest` 5 项断言进 CI）。没做：`el-select`/`el-date-picker` 的选项浮层（teleport 到 body）仍未量；"好看"只能人看截图；两个探针都还没进 CI。

</details>

<details>
<summary>v2.22.5 原始记录（当时一口气写下来的那段，保留不删）</summary>

> **最新版本**：v2.22.5（2026-11-28）— 前端观感：把「丑」量成数字（BUG-139~142）。用户给的是四句观感——字体超出按钮 / 按钮间隙过小 / 管理员标签渲染错误 / 按钮 ui 过于丑陋——先翻译成判据：新写 `e2e/probe-ui.mjs`（12 页、1440×900，量内容溢出、相邻点击目标间距 < 8px、点击目标高 < 28px、徽标截断折行压字太扁）。第一版探针报了 16 处"徽标被截 77px"全是假的：`AdminBadge` 的入场微光 `::after` 终点 `translateX(120%)` 把 `scrollWidth` 从 65px 撑到 142.68px。补齐判据（排除装饰伪元素、排除绝对定位角标、连体分段控件单列）后真实基线：间距 **14**、过矮 **95**、徽标异常 **12**。① **BUG-141（High）**：项目里**没有一层管控件尺度的东西**——只有颜色/阴影/圆角 token，高度间距全靠组件手写。补 `--space-1..8`（4/8/12/16/20/24/32）、`--control-h-xs/sm/default/lg`（24/28/32/40）、`--radius-*`（6/8/10/12/16/999）+ 统一 `--focus-ring`；`.el-button` 32、`--small` 28、`is-link|is-text` 24、`.el-button + .el-button` 固定 8px、输入框同档 32px、`--primary:hover` 从 `opacity:.85` 换成底色加深 + 柔光。② **BUG-139（Medium）**：`.board__filters/.board__presets/.board__preset-btn/.board__type-filters/.board__type-btn/.board__kanban-tabs/.board__tab/.board__toolbar-actions` **全仓库一条样式都没有**（`git grep` 只有模板那几行），一直是浏览器原生按钮；补 chip 样式（28px 高、8px 间距、选中淡品牌底、类型筛选保留类型色），并写 `tools/check-unstyled.mjs`（第一版 194 个里 150 个假阳性：把 JS 表达式当类名、把 SCSS `&__x` 当没写；修好判据 23 个 → 补完看板 20 个）。③ **BUG-140（Medium）**：管理员徽标 `--small` 只有 16px 高、`line-height: 12px` 比字号小，中文上下沿被切；改三档 22/25/28px、颜色走 `--badge-admin-*`（浅色 `#7c2d12` 压暗底只有 2.6:1，暗色另给一套）、`flex: 0 0 auto`、去掉微光动画。④ **BUG-142（Low）**：`probe-text` 把团队详情「关联项目」的故意省略号算成"真裁切"（那张卡改动前后量出来完全一样：216px 固定栅格、名字框 90px、内容 120px），现在 ellipsis 截断单列"省略号档"不算失败，只有盒子 < 60px 才算。**结果**：间距 < 8px **14→0**、过矮 **95→0**（文字链 11 处 24px 另计，属 xs 档且过 WCAG 2.2 的 24px 下限）、徽标异常 **12→0**、内容溢出 0→0。**没做的事**：没引第三方主题包（Element Plus 主题是 CSS 变量驱动，第三方皮肤会和 `variables.css` 的 `--el-color-*` 覆写打架，换完一屏两套圆角、暗色失效；改 token 是同一件事的可回滚版本）；本地 `npm run build` 在这台机器上跑不通（路径含非 ASCII 字符，rollup 把 `index.html` 相对化成 `../../../Users/<用户名>/...`），验证组合是 `vue-tsc --noEmit` + 3 探针 + 15 套 e2e，生产构建交给 CI 的 Linux runner。

</details>

<details>
<summary>v2.22.4 原始记录（当时一口气写下来的那段，保留不删）</summary>

> **最新版本**：v2.22.4（2026-11-27）— 量级验证：把「性能」从推理变成数字（BUG-126~138）。开发库常年 3 用户 / 20 工作项，所以"分页了、批量查了"全是读代码推的。这轮先造量（`tools/seed-load.sql`：100 用户 / 5 项目 / 500 工作项 / 1000 评论 / 5000 活动日志，挂在独立「压测团队」，`tools/cleanup-load.sql` 一键清）→ 用 `e2e/perf-probe.mjs` 量 18 个核心接口 p50/p95 → 用 `Com_select` 差值数 SQL 条数、`jcmd Thread.print` 采样热点 → 改 → 复测。**结果**：① **BUG-126** 全员任务流逐成员判管理员（每人 6 条 SELECT，101 人 = 606 条 / 433ms）→ 批量 `filterTeamAdmins`（条数与人数无关，另加"批量必须等于逐人"的等价性用例），**606→28 条、p95 540→125ms**；② **BUG-127** 项目统计按成员 `selectById`、按迭代 `selectCount×2`（40 条 SELECT 画 2KB 的图，此前零测试）→ 各一次批量，**40→8 条**，补 `ReportServiceTest` 4 条；③ **BUG-128** 近 7 天趋势把明细整批搬进 JVM（线程栈 6 次采样 4 次停在那条查询）→ 下沉成 `GROUP BY DATE(created_at)`（最多 7 行），终态判定仍只在 `BoardColumnRules`，等价性用真实数据验过（逐日逐字段一致）；④ **BUG-129** 在线状态逐人问 Redis → 先取在线集合再求交集。顺带：计划书路线图快照 v2.19.5 → 当前；新增 `tools/cleanup-soft-deleted.sql` 物理清理逻辑删除的项目（**先自测**，实际清掉 3 个项目 / 31 工作项）；双实例写进 CI（新 job `two-instance`：mysql + redis + 两个后端共用 Redis），`two-instance-presence.mjs` 写死的 Windows 路径改成按脚本位置解析；**新 job 第一次跑就红（BUG-130）**——步骤顺序写成"先灌种子再起后端"，空库里还没表（建表是后端启动时干的），照主 job 的"启动 → 种子"重排后绿；紧接着又撞出 **BUG-131**：主 job 的建表自检只数到 25 张表，而"启动后端"是绿的——Spring Boot 先开 HTTP 端口再跑 `ApplicationRunner`，迁移中途登录就能过，所以"探活通过"≠"库建完"（前三次绿灯是迁移够快凑出来的运气），现已改成 `grep "Started MimoApplication"` 且登录能过才算就绪；同轮把 `perf-probe` 从"永远退出 0"改成"慢不报错、跑挂必报错"。**再补索引这一层（BUG-132/133）**：条数从 606 降到 28 后还剩 125ms，`Com_select` 看不见这层，`EXPLAIN ANALYZE` 才看得见——`activity_logs` 三个索引全是单列，吃不住 `project_id IN + action + created_at`，退回全表扫 4 万行；`V25__hot_query_indexes.sql` 建 `(project_id, action, created_at)`、删掉与 `idx_created_at` 完全重复的 `idx_created`，实测新建趋势 31.4→16.4ms、移动趋势 63.7→47.2ms、接口 p95 **387→141ms**（首次 759→177 因缓冲池冷，作废）；同时**量掉了**两个"看着该建"的索引（`issues (project_id, deleted)` 17% 选择性下加了更慢 → 不建；`(sprint_id, status)` 0.9% 选择性下 6.47→0.33ms → 建），并发现压测数据文案不真实导致「移动到终态列」查询空转（BUG-133）。**最终 [run #14](https://github.com/Oo7350/mimo/actions/runs/45942184401) 双绿**：`e2e` 8 分 45 秒（含造量级数据 / 性能探针 / 清数据）、`two-instance` 2 分 1 秒（跨实例在线 + 广播首次在真实 runner 通过）。**再往后 run #16 又多一次红（BUG-135）**：主 job 绿，`two-instance` 红在「启动两个实例」——`8081 180 秒内未就绪`，本地同 jar 同空库并发起两遍都没复现，属竞态 → 改成串行启动（先 8080 就绪再起 8081）；查这红还揪出 **BUG-134**：`Started MimoApplication` 比 `[MigrationRunner] 全部迁移完成` **早 7.6 秒**，也就是说 BUG-131 换掉的还是个假信号，之前全绿靠下一步自检的 60 秒轮询兜着——现在 `MigrationRunner` 收尾打 `[MigrationRunner] 全部迁移完成: N 个脚本`，两个 job 都等这一行；**修完的 run #17 两个 job 全绿**（`e2e` 9 分 34 秒，「启动后端」13 秒、「建表自检」0 秒；`two-instance` 1 分 44 秒，串行没变慢）。**run #18（只改文档）又红在 e2e 步骤却查不到原因**（注解只有 exit code、产物没存 e2e 输出、日志要鉴权）→ **BUG-136**：两步都 `set -o pipefail` + `tee` 落盘并纳入产物，失败行用 `::error::` 打成注解（匿名可读），`ai-degrade.mjs` 失败时补打"停在哪个 URL、页面上有什么字"；修完 run #20 双绿（`e2e` 8 分 08 秒、`two-instance` 1 分 49 秒）。run #21 又红一次，注解直接指出 `workflow-guard.mjs` 6/7（**BUG-137**：拖完写死 `waitForTimeout(2200)` 再读提示条，慢机读不到 → 改成等条件 + 明确重试留痕）；修完 run #22 双绿（整体 10 分 53 秒）。**BUG-138**：MySQL 没起来那一次，25 个脚本全失败、462 行 `Communications link failure`，收尾照样打"全部迁移完成"——改成两种措辞（全成功 / `迁移结束但有 F 个脚本失败（共 N 个）`），`summary(total, failed)` 抽出来加 3 条单测（后端 237 项）。后端 **237 项**测试；账目 BUG **138 条全修**、KNOWN **0 条未关闭**。

</details>
> **上一版本**：v2.22.3（2026-11-27）— 关闭 KNOWN-024：CI 在真实 runner 上第一次全绿，并且不是偶然——手动 dispatch 的 [run #8](https://github.com/Oo7350/mimo/actions/runs/45926155601)（commit `5747663`）**8 分 36 秒**、push 触发的 [run #9](https://github.com/Oo7350/mimo/actions/runs/45928085911)（commit `e9a1219`）**8 分 57 秒**，两次都是 35 个 step 全 success（唯一 skipped 是「失败时留存日志」，它本来就只在 failure 时跑）：后端单测 31 秒、空库自建表 + 自检通过、灌种子/预热项目各 ≤1 秒、`npm ci`+`vue-tsc`+`build` 56 秒、`playwright@1.65.1 --with-deps chromium` 19 秒、**「跑全部 e2e」5 分 41 秒 / 5 分 43 秒通过**（15 套 148 条 + 3 探针）。顺带纠正一句记录：KNOWN-024 一直写"从没在真实 runner 上跑过"，查历史发现 v2.22.0 那次（[#4](https://github.com/Oo7350/mimo/actions/runs/45775384583)）**跑过并红在「启动后端」**（180 秒等不到登录，正是 BUG-123/125 的症状），后面 4 个 step 全 skipped——**闸门早就装了，只是没人读结果**；把"验证失败"写成"未验证"，就会带着同一个错再推一遍。账目：BUG **125 条全修**、KNOWN **0 条未关闭**。
> **上一版本**：v2.22.2（2026-11-26）— 全新环境从零到绿（把 KNOWN-024 压到只剩"Linux 环境差异"）：原计划是改 CI 的 YAML，改成**先在本机把 CI 的步骤原样演一遍**（独立空 MySQL 实例、空库、同一条命令），结果第一个 30 秒就红了——而且不是 YAML 的问题，是**仓库建不出数据库**：① **BUG-123**：基础建表脚本 `db/init.sql`（18 张表）**从没被任何程序执行过**（`MigrationRunner` 只扫 `db/migration/V*.sql`，它唯一出现在一条路径还写错的手工命令里），空库启动后只有 23 张表、`users/teams/projects/issues` 全缺，任何接口都失败。修法：搬到 `db/migration/V0__init.sql`（排序最前、只有 DDL、`IF NOT EXISTS`），测试账号与演示团队拆成 `db/seed-demo.sql` 需显式执行，`application.yml` 的 `url` 改成 `${MIMO_DB_URL:…}`（以前写死，CI 里那行环境变量形同虚设）。② **BUG-124**：建表与空库引导都是 `ApplicationRunner` 且**没写顺序**，空库上引导抢前面查表 → 启动崩；现在 `@Order(HIGHEST/LOWEST)` 写死并加单测断言。③ **BUG-125**：空库无账号而 CI 第一步就要登录 → 新增显式开启的 `mimo.bootstrap.admin-username/password`（默认关，只配用户名不配密码也拒绝），建号时同时写旧字段与 RBAC `SUPER_ADMIN GLOBAL`，先查后插避免撞 `user_levels` 唯一键。**结果**：零起点环境自动建 38 张表 → 灌种子 → 建项目 → e2e **15 套 148 条 + 3 探针全绿**；workflow 改用 `vite` dev server（`preview` 不配代理，页面 `/api` 全 404）+ `docker exec` 灌种子 + 建表自检 + 预热前端编译 + pin `playwright@1.65.1`。顺手修两条"用例假设本机脏数据"：`admin-flow` 需要 zhangsan 是旧字段团队管理员（种子补 `ROLE_ADMIN` + 纠正 UPDATE）、`presence` 判总人数连跑必飘（改成判自己的 id 在不在名单里）。后端 **225 项**。
> **上一版本**：v2.22.1（2026-11-26）— 迭代规划的空态说清原因（BUG-122）+ 计划书两条过时备注改成实话。① AI 规划面板里候选为空只有一句写死的「Backlog 暂无可规划工作项」，而候选为空有**三种**原因、下一步完全不同（项目没工作项 → 去建；未完成的都排进迭代了 → 去干活；全做完了 → 建下一批）——后端本来就算出了 summary/risks，是前端空态把它们盖掉了。现在 SprintPlanVO 增 emptyReason（NO_ISSUES/ALL_DONE/ALL_SCHEDULED/NOTHING_PLANNABLE），summary 按原因写具体数字，界面显示原因 +「下一步」+「去项目看板建工作项」按钮；有候选时不下发（NON_NULL）。② 计划书里「仍未做：Wiki 历史版本/差异」其实 v2.13.7/2.13.8 已完成，「仍未做：字号体系收敛（100+ 处 10–11px）」实测 **0 处**（BUG-116 那轮全抬到 12px）——两条就地改成"已做 + 版本号"。③ 顺手给 workflow-guard 的登录页导航加重试（连跑时 Vite 重编译首屏偶发 >20s，会让整套 0 条检查点就红掉）。后端 217 项、e2e 15 套 148 条 + 3 探针。
> **上一版本**：v2.22.0（2026-11-26）— 工作流从「拖列进网格」变成真流程：① 节点有了独立身份 `nodeKey`（+ 画布坐标 `x/y`），`columnId` 变可空——以前节点主键就是列 id，等于"流程里的一步必须先是一列"，加「上线」得先建列；现在**节点是流程状态、看板列由它投影**（保存时 `normalizeConfig` → `projectFreeNodes` 补列并回填 → `validateConfig`，读出时 `fillNodeIdentity` 兼容历史配置；`createdColumns` 把新建列名带回界面弹提示，不静默建列）。② 设计器换成画布：拖节点摆位（把手在卡片左上，卡片里全是输入控件）、从右侧圆点拖到另一节点建一条规则、点连线加条件。③ **两类条件分开**：`conditions`（谁可以做，任一命中）与 `prerequisites`（什么情况下，全部满足）；首个前提 `ACCEPTANCE_DONE`，未勾完报「验收标准还有 2 项没勾完（共 2 项）」，而没写验收标准的工作项不受限制。④ **BUG-121**：设计器的「终态」复选框勾了不生效（看板判终态用 `BoardColumnRules.isTerminalName`），改成只读徽标 + 说明。后端 214 项、e2e 14 套 142 条 + 3 探针。
> **上一版本**：v2.21.0（2026-11-26）— 关闭 KNOWN-002：Redis 真的用起来了。原记录说"仅用于单设备登录"，实际 `MimoApplication` 排除了 `RedisAutoConfiguration`，`StringRedisTemplate` 从未存在、那段校验从未运行。现在：① 在线状态抽 `PresenceStore`（`InMemoryPresenceStore` / `RedisPresenceStore`，键 `mimo:presence:sess|user|online`，TTL 90 秒 + 30 秒心跳续期，心跳会重新登记已过期会话）；② 下行消息抽 `RealtimeBridge`（`RedisRealtimeBridge` 本地投一次 + 发 `mimo:bus:realtime`，各实例按 `origin` 丢自己那份，保证每个浏览器只收一次）；③ `mimo.realtime.store=auto` 启动探 Redis，连不上就用进程内（开发机不用装），降级时接口 `presenceShared=false` + 界面写「N 人在线（仅本实例）」；④ 单设备登录改由 `mimo.security.single-device-login` 控制（默认关，否则同账号多端互踢会打断开发与 e2e）；⑤ 修 BUG-119（`mvn clean package` 只出瘦 jar，补 `repackage` 执行绑定）与 BUG-120（`spring-boot:repackage` 在聚合工程里把 `mimo-common` 打成空壳）。真机双实例验证（:8080 / :8081 共用 Redis）+ `--local` 反向对照。后端 207 项、e2e 13 套 132 条 + 3 探针。
> **上一版本**：v2.20.1（2026-11-25）— 关闭 KNOWN-025：全员任务流支持**服务端分页**（`memberPage` / `pageSize` / 每人 `taskLimit`）、**服务端筛选与排序**（`keyword` / `only` / `sort`）、**近 7 天趋势**（取自 `activity_logs` 的 CREATE / MOVE 事件，不拿 `updated_at` 近似）。做分页时发现原来的前端筛选分母是"当前页"，"有逾期 3"其实只数了 8 个人——一并搬到后端。计数（`openCount` / `overdueTaskCount` / `loadLevel`）永远按全部任务算，不受截断影响。新增 `util/BoardColumnRules` 收敛"终态列"判定。后端 192 项、e2e 12 套 126 条 + 3 探针。
> **上一版本**：v2.20.0（2026-11-25）— 三件事：① **BUG-115** 管理员点进成员任务后操作被按成员逻辑拦住（读门槛放行、写门槛各写一遍只认 `team_members`），写门槛收敛到 `ProjectAccessService`，`submit()` 允许"负责人或管理员"提交，但管理员不能验收自己代提交的轮次。② **BUG-117** 把剩下 11 处"自己实现的写门槛"全收敛到 `canAccessProject / canAccessTeam / canManageProject`（系统管理员进别人团队 403、团队管理员看不到待验收、知识库注释与代码矛盾、工时删除不含系统管理员），真库双向验证 200/403；团队聊天与建删项目故意不放宽。③ **BUG-116** 剩余 106 处 <12px 小字抬到 12px + 裁切探针复核。另：`e2e/run-all.mjs` 一条命令跑 **12 套 120 条 + 3 探针**（此前文档误称 7 套），修 BUG-118（连跑时 admin-flow 挑"最后一个成员列"超时）。后端 187 项。
> **上一版本**：v2.19.8（2026-11-24）— 管理员视角：身份徽标（`AdminBadge`：顶栏 / Hero / 成员列，头像金色描边）+ `GET /api/workbench/team` 全员任务流（系统管理员看全部团队、团队管理员只看自己管理的，每人一条 `MemberStreamVO` 带负载等级与依据，含未指派栏）+ 工作台「我的 / 全员」滑动切换 + 任务详情抽屉（`TaskDetailDrawer`，Esc 关闭不跳页）+ 看板「全员泳道」开关。修 BUG-110/111/112，并修掉用户当场抓到的 BUG-113（前端自己算管理员，漏掉旧字段兜底的团队管理员 → 判定收敛到后端 `adminScope`），登记 KNOWN-025。后端 174 项、e2e（当时文档误记为 7 套 64 条，实为 12 套）。
> **上一版本**：v2.19.7（2026-11-24）— 暗色配色系统性修正（Element 品牌色被 `html.dark` 重置、文字色当底色用、标题写死深色、头像对比度）+ 团队在线人数落实（`/teams/{id}/presence` + WS 心跳）+ 5 条 Low 收口，并新增 `e2e/theme-audit.mjs` 与 `tools/integrity-check.sql` 两把尺子。
>
> **上一版本**：v2.19.6（2026-11-24）— 工作流节点责任人（`ownerUserId`）+ `GET /workflow/transitions` 返回 `allowed/reason`，界面被挡住时点名"这一步由「张三」负责"。**版本号与条目以 `AGENTS.md` 和 `bug-log.md` 为准**（本文件原先按 v2.18.x 自增，与主干对不齐，现已同步）。
>
> 历史：v2.18.1（2026-11-23）— 工作流按看板列自动生成 + 认领/审批自动推进（并入 v2.18.0 的 KNOWN 收口）。详见末尾"版本变更记录"。

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Mimo is a lightweight Trello-like project management platform for small teams. It supports team collaboration, kanban task tracking, and progress visualization.

- **Version**: v2.22.4 — 量级验证：把「性能」从推理变成数字（BUG-126~138）(2026-11-27)
- **Previous**: v2.22.3 — 关闭 KNOWN-024：CI 在真实 runner 上第一次全绿 (2026-11-27)
- **GitHub**: https://github.com/Oo7350/mimo
- **API docs**: `接口文档.md` (70+ endpoints, Chinese)
- **User manual**: `操作手册.md` (Chinese)

## 收尾必须写文档（Definition of Done）

> 用户要求：「每次任务的最后，一定是写文档」。**代码跑通但文档没写 = 任务没做完。**

收尾逐项确认（细则见 `AGENTS.md` 同名章节）：

| 发生了什么 | 必须写到哪 |
|---|---|
| 任何 bug | `bug-log.md` 新版本段 + `### BUG-NNN: 标题 [High]`（现象/根因/修复/教训），并跑 `python tools/buglog_stats.py --check` |
| KNOWN 收口或不修 | 该条目标题加「— 已解决（vX.Y.Z）」+ 一行「收口（…）」说明验证方式；不修写清原因 |
| 新功能 / 行为变化 | `操作手册.md`（怎么用、边界）+ `接口文档.md`（字段口径与限制） |
| 界面 / 配色 | `操作手册.md` FAQ：现在的判据 + 复查命令 |
| 架构取舍 | `AGENTS.md` Decision Log |
| 版本推进 | `AGENTS.md` + `CLAUDE.md` 头部与 Version History + `bug-log.md` 版本段表 + `项目功能完善计划.md` 快照（数字要实测） |
| 新脚本 / 用例 | `e2e/README.md` 或脚本头注释：怎么跑、判据、当前基线 |
| 环境坑 | `AGENTS.md` Commands：给现成命令 |

## Decision Log（为什么不这么做，摘要）

| 决定 | 为什么 | 边界 |
|---|---|---|
| 不建数据库外键，引用由应用层保证 | 逻辑删除与外键约束冲突 | 用 `tools/integrity-check.sql` 体检 |
| 消息出口只有一个类 | 所有下行消息走 `WebSocketService` → `RealtimeBridge` | 绕过它就等于只发本实例 |
| Redis 是可选能力（`mimo.realtime.store=auto`） | 开发机没装 Redis 也要能起；连不上就用进程内表 | 降级时接口 `presenceShared=false`，界面写「仅本实例」 |
| 在线状态用 TTL + 心跳（90s / 30s） | 进程被杀收不到 DISCONNECT，只靠删会只涨不跌 | 断线判离线最长差一个 TTL 周期 |
| 单设备登录默认关（`mimo.security.single-device-login`） | 接上 Redis 后它会突然生效，同账号多端互踢会打断开发与 e2e | 要用就显式打开，并让每套 e2e 用独立账号 |
| 在线人数按 userId 去重 | 多标签页算多人是骗人 | 只代表"连着"，不代表活跃度 |
| CSS 变量按用途分层（文字色不当底色） | 暗色翻车都来自变量复用 | 实心块用 `--color-primary-solid`；数据色用 `readableInk()` |
| 覆盖 Element 变量要双写 `[data-theme="dark"]` 与 `html.dark` | Element dark css-vars 会重置 primary | 漏一个品牌色就漂移 |
| `deploy.ps1` 需人工确认 | 会覆盖生产并重启 | CI 需 `-Force` |
| 前端只读后端给的 `adminScope` | 前端看不到旧字段兜底，自己算必然对不上后端（BUG-113） | 新增权限来源时只改 `resolveAdminScope` 一处 |
| 管理员视角是"范围"不是"特权" | 系统管理员看全部团队、团队管理员看自己管理的，这是工作要求 | 团队管理员看不到别的团队；口径须与 `AccessControlService` 一致 |
| 非管理员拿 403 而不是空列表 | 空列表会被读成"大家都没任务"，界面先撒谎 | 本项目业务错误 = 响应体 `code` + HTTP 200，e2e 判 `body.code` |
| 负载标签必须带 `loadReason` | 只给红黄绿灯等于让人猜 | 阈值是经验值，团队规模变了要重看 |
| 活动日志只有 `ActivityLogService` 一个写入口 | 切面和服务层各写一条 → 一次写落两行、`target_id` 一个填父对象一个填自己、`request_id` 一个随机一个空（BUG-150/151/152） | 新写日志的地方必须调它；注解只留给"服务层没记"的接口 |
| 删索引和建索引一样要读数 | 写侧看影子表插入耗时，读侧逐条 `EXPLAIN ANALYZE` | 只看写侧会漏掉读退化；`idx_project` 删了、`idx_request_id` 留着 |
| 索引最后一列不对，等于没有索引 | "按 A 过滤 + 按时间倒序取前 N 条"必须写成 `(A, created_at)`，判据是 `EXPLAIN ANALYZE` 里出现 `Covering index lookup … (reverse)` | `idx_target`/`idx_user` 少一列 `created_at`：100 万行 248ms / 211ms，回表 + filesort；补上后 0.058 / 0.025ms（BUG-159） |
| 量级决定结论 | 至少 20 万 + 100 万两档，冷热都给数 | 20 万行看"读侧零损失"，100 万行才露出回表代价（BUG-153 的结论被 BUG-159 修正） |
| 归档是最后手段，先看索引形状 | 只有"按时间切老数据"这类扫描随行数线性涨，其余靠索引就能压平 | 量完结论是现在不归档：阈值 > 500 万行 / 扫描 > 500ms，脚本 `tools/archive-activity-logs.sql` |
| 终态是列上的数据，不是列名里的字 | `board_columns.is_terminal`（`1`/`0`/`NULL`）+ `BoardColumnRules.isTerminal`；设计器勾选写回列，读出按列回填节点 | 列名是自由文本，被当规则用 → 改名就改完成率（BUG-171）；多终态靠名字根本表达不出来 |
| 多终态按"进入任意终态列"统计 | 完成数 = MOVE 进任意终态列的事件，哪一列完成看列名/列 id | 「已上线」不该被迫改名成「已完成」才能进统计；细分口径要先给列加语义维度（这轮没做） |
| 编号用序列行原子自增，不用「最大值 + 1」 | `issue_key_sequences` + `INSERT ... ON DUPLICATE KEY UPDATE next_seq = LAST_INSERT_ID(next_seq + 1)`；`MAX+1` 让同一瞬间的请求算出同一个号，一起往唯一键上插 → 死锁，20 并发实测 13/20 是 500（BUG-173） | 取号必须留在调用方事务里（`LAST_INSERT_ID()` 是会话级）；`next_seq` 是"已用掉的最后一个号"，迁移按 `MAX(序号)` 回填才不会跳号 |
| 派生数据不许否掉用户的写 | 统计/快照这类可重算的东西挪到事务边界之外：交付快照用 `afterCommit` 刷新，失败只记 warn | 必须"提交之后"，独立事务在提交前跑会看不见本次改动；超时要设（3s），否则并发时占死连接池（BUG-174） |
| 写路径的死锁在事务外重试 | `BoardController.moveWithRetry`（3 次 + 抖 10~30ms）；`@Transactional` 的 Service 里不重试 | 死锁是事务级回滚，就地重试只会撞"事务已回滚"；三次用尽才如实报 409「并发冲突…请重试」（BUG-176） |
| 序列行必须早于并发存在 | 取号表的行由四道保证：迁移 `V30` 给所有项目补齐、建项目时 `initIssueSeq`、SQL 种子末尾按 `MAX(后缀)` 回填、兜底是 `ConcurrentWriteRetry` 在事务外重试 | 行不存在时 20 条 upsert 全压在一个还不存在的唯一键上，间隙锁互等成死锁，实测只有 9/20 成功（BUG-178）；验证并发前要先把库清干净重灌，否则量的是「行早就在」的幸运 |
| 并发重试只写一份 | `com.mimo.support.ConcurrentWriteRetry.call/run`（3 次 + 抖 10~30ms，只吃 `ConcurrencyFailureException`），移动与建卡都用它 | 调用点必须跨事务边界；普通业务异常绝不重试 |
| 拖到第 N 位要给别人腾地方 | `shiftSortOrdersFrom` 先把目标列 `sort_order >= N` 的 +1，再写自己 | 不挪别人会和目标卡共用排序位，而列内排序是稳定的 → 界面显示"没拖上去"（BUG-175）；并发钉同一位仍可能并列，已记进 bug-log |
| 不认识的配置拒在写入侧，判定侧保持容错 | `KNOWN_PREREQUISITES`（5）/ `KNOWN_CONDITIONS`（3）白名单在 `validateConfig` 校验；`checkPrerequisites` 的 `default: log.warn` 保留 | 判定时"不认识就跳过"是对的（老数据别锁人），**保存时也不认识就存进来**就错了：界面挂锁图标、规则表写着"有前提"，实际什么都没拦（BUG-186） |
| "没有可检查的东西"要分清是"天然成立"还是"无法成立" | 验收标准 / 子工作项在"一条都没有"时放行；`DUE_DATE_REACHED` 在"没设截止日期"时拦，原因里写「先设一个日期」 | 前两条没东西可查 ⇒ 条件天然成立，拦了会把所有老任务锁死；后者没日期 ⇒ 条件无法成立，放过去等于"清空截止日期就能绕过" |

完整表（含"颜色变量怎么选"）见 `AGENTS.md` 同名章节。

## Tech Stack

- **Frontend**: Vue 3 + Vite + Element Plus + Pinia + Vue Router + ECharts + vuedraggable + driver.js + marked + SockJS + STOMP.js + html2pdf.js + DeepSeek API + Inter font
- **Backend**: Spring Boot 2.7.18 (Java 17+) + MyBatis-Plus 3.5.3.1 + MySQL 8.0 + Redis + Spring Security + JWT (jjwt 0.11.5) + Spring WebSocket + STOMP + **DeepSeek API (AI Copilot)**
- **Deployment**: Docker Compose (Nginx + Spring Boot + MySQL + Redis)
- **Build**: Maven (backend), npm (frontend)

## Local Environment

> 仓库里只写「需要什么」，具体装在哪、什么口令**不进仓库**——放在仓库外的 `LOCAL-ENV.md`
> （同目录还有一份给本机用的环境变量脚本）。换机器、换人时这份文件不跟着走，也不会被误读。

| 需要 | 版本 / 说明 |
|------|------------|
| JDK | 17+（CI 用 17；本机若装 21 也能跑，`mvn` 认 `JAVA_HOME`） |
| Maven | 3.6+（仓库自带 wrapper 时优先用它） |
| MySQL | 8.0+（迁移链用到 `8.0` 的语法；本机 root 口令自己定，别写进仓库） |
| Redis | 可选，`localhost:6379`；连不上自动退回进程内实现 |
| Node | 20+（e2e 与前端都用它，本机实测 v22 可用） |
| Python | 3.10+（`tools/*.py` 两个小工具） |
| Docker | 本机没有，用原生 MySQL/Redis |

**Important**: Docker is not installed on this machine. Always use the local MySQL and Redis services. Set `JAVA_HOME=D:\Java\jdk-21` before running Maven (the system default is Java 8).

**GitHub push**: `github.com` 的 HTTPS/SSH 都被网络阻断，需走本机 Clash Verge 代理（mixed port `7897`，系统代理 `127.0.0.1:7897`）：

```bash
git -c http.proxy=http://127.0.0.1:7897 -c https.proxy=http://127.0.0.1:7897 push origin master
```

若 7897 未监听，先启动 `C:\Program Files\Clash Verge\clash-verge.exe` 再推送。本机 `~/.ssh/id_rsa` 未在 GitHub 注册，暂不能用 SSH 推送；`~/.ssh/config` 里的 `github.com → ssh.github.com:443` 映射保留待用。

## Commands

### Backend (from `backend/`)

```bash
# Build (must set JAVA_HOME first)
set JAVA_HOME=D:\Java\jdk-21
mvn clean compile
mvn clean package -DskipTests

# Run (dev)
mvn spring-boot:run

# Run (jar)
java -jar target/mimo-backend-1.0.0-SNAPSHOT.jar
```

**启动前必须有** `JWT_SECRET`（缺了 `WeakKeyException`）和 `MIMO_DB_PASSWORD`（缺了 Access denied），
`application.yml` 没有硬编码兜底。本机现成一份环境变量脚本（不进仓库，路径见仓库外的 `LOCAL-ENV.md`）。

### Frontend (from `frontend/`)

```bash
npm install
npm run dev          # Vite dev server on :5173, proxies /api → :8080
npm run build        # Type-check (vue-tsc) + production build to dist/
```

### 端到端用例（E2E）

仓库 `e2e/` 下是核心链路的真实浏览器用例（Playwright，装在仓库外，不污染 package.json）：

```bash
PLAYWRIGHT_BROWSERS_PATH=<浏览器目录> \
PLAYWRIGHT_MODULE=<playwright 包目录> \
node e2e/core-flows.mjs http://localhost:5173
```

四套用例：

| 脚本 | 覆盖 | 最近结果 |
|---|---|---|
| `e2e/core-flows.mjs` | 创建任务 / 拖拽进进行中（含自动计时）/ 评论 / 附件 / 验收 / 新建 Sprint | 6/6 PASS |
| `e2e/ai-degrade.mjs` | AI 未配置提示条 / 对话友好说明 / 润色失败不改写正文 | 3/3 PASS |
| `e2e/authz.mjs` | 外人打 23 个读接口全部 403 / 成员访问正常 / 缺参数 400 | 25/25 PASS |
| `e2e/tour.mjs` | 引导自动触发 / 跳过清理 / 入口常驻与重播 / 错页面提示 | 9/9 PASS |

跑法与三个必踩的坑（driver.js 的 `driver-active` 会锁死全站点击、Element Plus 页签要 `dispatchEvent`、
vuedraggable 不吃 `locator.dragTo`）见 `e2e/README.md`。

### Database

**空库不用手工建表**：后端启动时 `MigrationRunner` 按序执行 `db/migration/V*.sql`，
第一环 `V0__init.sql` 就是基础 18 张表（`IF NOT EXISTS`，老库跑一遍是空操作）。
v2.22.2 之前这个文件叫 `db/init.sql` 且**从没被程序执行过**（BUG-123）。

```bash
# 起后端即可（空库自建 40 张表）
java -jar backend/mimo-app/target/mimo-app-1.0.0-SNAPSHOT.jar

# 只有要演示账号/团队时才灌种子（含默认口令，生产别跑）
mysql -u mimo -p mimo < backend/mimo-app/src/main/resources/db/seed-demo.sql
```

演示账号 `admin` / `zhangsan` / `lisi`，密码均 `123456`。**zhangsan 是"旧字段兜底的团队管理员"**
（`users.role=ROLE_MEMBER`、RBAC 无角色，但 `team_members.role=ROLE_ADMIN`），`admin-flow` 用例盯这个落差。
空库想直接有管理员：配 `MIMO_BOOTSTRAP_ADMIN_USERNAME` + `MIMO_BOOTSTRAP_ADMIN_PASSWORD` 启动一次。

## Architecture

Single backend + RBAC with two roles: `ROLE_ADMIN` (team/project admin) and `ROLE_MEMBER`.

### Backend Package Layout (`com.mimo`)

| Package | Purpose |
|---------|---------|
| `common/` | `Result<T>` response wrapper, `ResultCode` enum, `BusinessException`, `GlobalExceptionHandler` |
| `ai/` | **`AiProvider`** (interface), **`AiService`** (orchestration + quota), **`DeepSeekProvider`** (SSE streaming impl), `dto/` (`AiChatRequest`, `AiChatResponse`) |
| `config/` | `SecurityConfig`, `JwtAuthenticationFilter`, `CorsConfig`, `MyBatisPlusConfig`, `WebSocketConfig`, `WebSocketAuthInterceptor` |
| `controller/` | 16 REST controllers under `/api/*` (including **`AiController`**, ApprovalController, UserLevelController) |
| `service/` | 15 service classes including `WebSocketService`, `ChatService`, **`ApprovalService`**, **`UserLevelService`** |
| `mapper/` | MyBatis-Plus `BaseMapper` interfaces (no XML, all queries via `LambdaQueryWrapper`) |
| `entity/` | 21 entity classes mapped to database tables (including ApprovalRequest, UserLevel, **WikiPage/WikiVersion/WikiAttachment**) |
| `dto/` | Request/response DTOs per domain |

### Frontend Layout

| Directory | Purpose |
|-----------|---------|
| `api/` | `request.ts` (Axios instance + interceptors) + per-domain API modules + **`ai.ts`** (DeepSeek API: chatStream/polish/priority/parse-issue/suggest-tasks/estimate-story-points) |
| `store/` | Pinia stores — `user.ts` (auth/role), `app.ts` (sidebar, current project, **dark mode**) |
| `router/` | Vue Router with navigation guard for auth + redirect |
| `views/` | 12 page components (Dashboard, ProjectOverview, ProjectBoard, ReportList, **LevelManage**, **Wiki**, etc.) |
| `components/layout/` | `MainLayout.vue`, `AuthLayout.vue` (split login/register), `BreadcrumbNav.vue` |
| `components/issue/` | `IssueDetailDialog.vue`, `IssueCard.vue` (hover quick actions), type-specific cards/dialogs, **`AiIssueCreator.vue`** (AI对话式创建), **`AiTaskSplitter.vue`** (Story拆分) |
| `components/common/` | `StatCard.vue`, `SkeletonLoader.vue`, `PageHeader.vue`, **`CommandPalette.vue`**, `AssigneeAvatar.vue`, **`UserBadge.vue`**, **`AiChatPanel.vue`** (全局AI助手悬浮窗) |
| `composables/` | `useTour.ts`, `useNotifications.ts`, `useWebSocket.ts`, **`useCommandPalette.ts`** (Ctrl+K) |
| `types/` | TypeScript interfaces for all domain objects |
| `utils/` | `constants.ts`, `markdown.ts`, **`color.ts`** (avatar gradient hash) |
| `styles/` | `variables.css` (light/dark CSS tokens), `global.css` |
| `assets/icons/` | **自有 SVG 图标集**（26 张，24×24 / 2px / 只用 `currentColor`）+ `README.md` 规格与接入方式；自检 `python tools/check-icons.py`、`node tools/icon-bbox.mjs`。**已接进侧边栏**（全局 13 项 + 项目内 9 项，经 `components/common/MimoIcon.vue`），顶栏与页面内按钮仍是 Element 图标 |

### API Pattern

- All responses wrapped in `Result<T>`: `{ code: 200, message: "success", data: ... }`
- Public endpoints: `/api/auth/login`, `/api/auth/register`, `/api/ws/**` (WebSocket), Swagger UI paths
- All other endpoints require `Authorization: Bearer <token>` header
- WebSocket: STOMP over SockJS at `/api/ws`, JWT auth via CONNECT frame header
- Axios request interceptor auto-attaches token from localStorage; response interceptor handles 401 (redirect to login), 403 (toast), 500 (toast)
- Knife4j/Swagger UI at `/swagger-ui.html` and `/doc.html`

### Database

21 MySQL tables (InnoDB, utf8mb4): `users`, `teams`, `team_members`, `projects`, `project_members`, `board_columns`, `issues`, `issue_labels`, `attachments`, `sprints`, `burndown_snapshots`, `reports`, `activity_logs`, `comments`, `notifications`, `chat_messages`, **`approval_requests`**, **`user_levels`**, **`wiki_pages`**, **`wiki_versions`**, **`wiki_attachments`**.

- Schema at `backend/mimo-app/src/main/resources/db/migration/V0__init.sql`（迁移链第一环，启动时自动执行）
- Seed data: 3 users (admin/zhangsan/lisi, password `123456`), 1 team, 3 team members
- Soft delete via MyBatis-Plus `@TableLogic` on `deleted` column (users, teams, projects, issues)

## Key Features

- **Kanban Board**: 3 fixed columns (TODO/IN_PROGRESS/DONE) with drag-and-drop, **swimlanes** (by assignee/epic), **filter presets**, card **hover quick actions** (complete/edit), search and filter (assignee/priority/type)
- **Command Palette**: **Ctrl+K** global search — cross-project issue query, page navigation, quick actions; header search trigger in `MainLayout`
- **UI/UX (v2.1)**: Split-screen auth (`AuthLayout`), dashboard hero + 4 stat cards, dark mode (`data-theme` + `appStore.darkMode`), consistent card grids (teams/projects), polished project overview charts
- **Real-time Collaboration**: WebSocket-powered board sync — drag-and-drop broadcasts to all users on the same board; instant notification push (no polling)
- **Notifications**: Click ISSUE notification → fetch issue by id → navigate to `/projects/{projectId}/board?issue={id}` (requires `projectId` on `IssueVO`, v2.1+)
- **Project Overview**: Status pie chart, member workload bar chart with completion rates, upcoming due tasks, sprint burndown chart (ideal vs actual), recent activity timeline
- **Task Comments**: Markdown-enabled discussion thread per issue, Ctrl+Enter to send; commenter notification to assignee
- **Reports**: Daily/weekly report generation with auto-draft content; data dashboard with 3 ECharts charts; one-click PDF export
- **Sprint**: Quick-start 2-week iteration with auto task assignment; burndown chart with snapshots; member statistics (completion rate, overdue rate, avg time in column); complete-with-migration for undone tasks
- **AI Assistant (v2.8.0)**: **DeepSeek-powered AI Copilot** — SSE流式对话(`POST /api/ai/chat/stream`，body 传 message/systemPrompt)、智能任务创建(自然语言→结构化任务)、Story拆分子任务、润色描述、优先级推荐、故事点估算；全局悬浮窗(AiChatPanel)集成于MainLayout；API Key由后端管理(DEEPSEEK_API_KEY环境变量)
- **Onboarding Tour (v2.17.0)**: driver.js 三主题引导——`welcome`（快速上手）/ `board`（看板实操）/ `collab`（协作与治理），账号菜单常驻入口可重播；每步锚点自解析、找不到就跳过，退出统一清理 `driver-active` 等遮罩状态；状态按主题记在 `mimo_tour_state`（跳过 ≠ 完成）
- **Chat Recall**: Messages can be recalled within 2 minutes; recalled messages show gray italic text; WS broadcast syncs recall state
- **Single-Session Login**: Redis-backed token validation — same account login kicks previous session (401 "账号已在其他设备登录")
- **@Mention**: Type `@` in chat input to trigger member picker; selected username inserted as `@username`; rendered as green highlight in message bubbles
- **Team Admin Permission (v2.7)**: Two-level permission system — system admin (ROLE_ADMIN) has global control, team admins can invite/remove members and approve requests; non-admins need approval for project operations
- **Approval Workflow (v2.7, v2.7.1 hardened)**: Non-admins creating/deleting projects auto-generate approval requests; **backend enforces 403 for direct API calls** (not just frontend UI guard); team admins can approve/reject via API or team chat; approved actions execute automatically; admin global approval list via `GET /api/approvals/pending`
- **User Level System (v2.7)**: L1-L4 levels managed by system admin only; dynamic badge UI in profile page with progressive visual effects (L4 has rotating glow animation)
- **403 Fix**: JwtAuthenticationFilter now returns 401 JSON directly for invalid/expired tokens instead of passing through to Spring Security (which caused misleading 403)
- **Approval Notification (v2.7.2)**: Backend auto-sends notification to requester on approve/reject (`APPROVAL_APPROVED` / `APPROVAL_REJECTED` types); frontend shows ElNotification popup on login + bell icon unread badge
- **Auto-Degrade Fallback (v2.7.2)**: Frontend catches 403/500 from backend project API calls and auto-degrades to approval request; non-admins never see raw 500 error for project operations
- **Full User Level Display (v2.7.2)**: `UserLevelService.listAll()` now queries all registered users from `users` table, defaulting to L1 for those without level records — admin sees complete user list

### Frontend deep links

| URL query | Behavior |
|-----------|----------|
| `?issue={id}` | Open issue detail dialog on board (used by notifications, dashboard todos, command palette) |
| `?create=1` | Open create-issue dialog on board (used by command palette) |

## Known Issues

### `@PreAuthorize` role prefix bug

`TeamController` uses `@PreAuthorize("hasRole('ROLE_ADMIN')")`. Spring Security's `hasRole()` automatically prepends `ROLE_`, so this checks for `ROLE_ROLE_ADMIN` — which will never match. **Fix**: use `hasAuthority('ROLE_ADMIN')` instead.

### Redis unused

~~`spring-boot-starter-data-redis` is declared and Redis is in Docker Compose, but no service code uses Redis.~~
**已解决（v2.21.0）**：`PresenceStore` / `RealtimeBridge` 两个抽象各有一个 Redis 实现，多实例下在线状态
与实时消息都通；`mimo.realtime.store=auto` 启动探一次 Redis，连不上就用进程内并在界面上写明
「N 人在线（仅本实例）」。注意 `RedisAutoConfiguration` **仍然被排除**，连接工厂由
`RealtimeRedisConfig` 按 `mimo.realtime.*` 自己建（原因见 `MimoApplication` 的 javadoc）。

### Upload directory

`AttachmentService` reads upload path from `mimo.upload.dir` property (default `./uploads`), but this property is **not** set in `application.yml`.

### `.claude/settings.local.json`

This file defines allowed Bash commands for Claude Code in this repo — if you add new toolchains or scripts, update it so Claude Code can execute them.

### AI Features (v2.15)

All v2.15 AI roadmap items are implemented; see `项目功能完善计划.md` §2.2–2.3.

**N5 AI Sprint Planning**:
- `POST /api/ai/suggest-sprint-plan` — recommend a Sprint task set using Backlog priority, story points, dependencies and historical capacity.
- `POST /api/sprints/{id}/apply-plan` — apply only the tasks the user explicitly selected.
- AI output is advisory only and never writes Sprint data automatically; rule-based fallback is used when AI is unavailable.

**D02 AI RAG Project Knowledge Search**:
- Index project Wiki pages, issue descriptions and comments into `rag_documents` (V22).
- Answers must cite sources (`[n]` + clickable `sourceUrl`) and must refuse when retrieval finds no evidence.
- Evaluation: Recall@K, citation correctness and unsupported-answer rate.

## WebSocket Architecture

- **Endpoint**: `/api/ws` (SockJS, with HTTP fallback)
- **Auth**: JWT Bearer token in STOMP CONNECT frame's `Authorization` header, validated by `WebSocketAuthInterceptor`
- **Broker**: Simple in-memory broker (`/topic` for broadcast, `/queue` for user-specific)
- **Topics**:
  - `/topic/notifications/{userId}` — personal notification push
  - `/topic/board/{projectId}` — board sync events (ISSUE_MOVED/CREATED/DELETED)
  - `/topic/team-chat/{teamId}` — team group chat messages (CHAT_MESSAGE event)
- **Board Sync Flow**: Drag → `PUT /api/board/issue/move` → backend updates issue + logs + WebSocket broadcast → all board subscribers receive event → optimistic UI update

## Version History（前端图标集 v1，2026-12-09）

- 新增 `frontend/src/assets/icons/`：26 张自有 SVG（`nav-*` 21 / `state-*` 2 / `action-*` 2），
  统一 24×24 网格、`stroke-width: 2`、圆端点、**只用 `currentColor`**（亮暗主题不用两套图）。
- 已接进侧边栏（`components/common/MimoIcon.vue` + `import.meta.glob(?raw)`，零新增依赖）：
  全局导航 13/13、项目内 9/9 都是自有 SVG，渲染 18×18，描边色 == 文字色，控制台 0 error；
  折叠态图标从「左右留白 20/2」修到「7/7」居中。
- 两条自检脚本，均可非 0 退出：`tools/check-icons.py`（结构/颜色/命名）、
  `tools/icon-bbox.mjs`（真浏览器 `getBBox()` 量墨迹，判出界与视觉尺寸）。
- **没接进任何页面、没做人眼复核**；规格与三条接入路线写在 `frontend/src/assets/icons/README.md`。
- 教训：算图形包围盒不要用正则解析 `d`（相对坐标会误报），要用渲染器量。

## Version History

### v2.22.31 — 普通成员这条路从来没人走过：他删得掉别人的卡（BUG-217）(2026-12-09)

- 新套件 `e2e/member-flow.mjs`（**22 条**）：自己注册普通成员、管理员造两张卡（一张给他、一张给自己），
  以普通成员身份走主流程（工作台 / 项目 / 看板 / 新建任务 / 评论 / 提交验收 / 收件箱 / 日历 / 团队页）
  + 四条"不该能做"的接口，收尾自己删干净。
- **BUG-217（High）**：`DELETE /api/issues/{id}` 只验"能进这个项目"，团队里任何人（含刚进团队的新人）
  都能删掉别人的工作项 —— 实测 200 删除成功、随后 admin 再删得 1301。外人删仍是 403（门只到项目这一层）。
- 审批页承诺的「删任务会先走审批」并不存在（审批 `targetType` 只有 PROJECT_*）→ 文案改成只说真的。
- 修法：`requireCanDeleteIssue`（负责人 / 创建人 / 系统管理员 / 项目负责人 / 团队管理员）；
  详情弹窗「删除」按钮改 `v-if="canDelete"`。
- 数字：后端单测 **328**（40 类）/ e2e **18 套 219** + 6 探针 / BUG **217**、KNOWN 0。
- CI **#120（`05e7798`）两个 job 全绿**（新套件在空库上跑通）。

### v2.22.30 — 双账号走查：写接口不查归属的七个洞（BUG-207~214）(2026-12-09)

**任务**：整理这几天 + 找潜在 bug + 以管理员/普通账号分别跑流程。

- 新尺子 `e2e/cross-team-guard.mjs`（17 条）：`authz.mjs` 26 条全是读接口，写路径没人量过。
  修之前 **5/14**：上传附件 / 写评论 / 删工作流 / 读别人项目报告 / 改别人报告 / 跨项目列 / 跨项目迭代 /
  审批混淆代理（**在自己团队提一条审批就能删掉别人团队的项目**）。修完 **14/14**。
- 同轮实测三条：BUG-212 删项目同 Key 重建 500 → 409；BUG-213 故事互设父级 → 任务列表永久 500；
  BUG-214 新邀成员首页"你还没有项目"（`project_members` 没同步）。
- 前端：审批管理按 `adminScope` 取数 + 独立报错（团队管理员以前整页是空的，而他有 100 条申请）；
  **这一页对所有人开放**，「待审批」标签用 `v-if="isManager"` 藏起来（CI #112 教训：门槛会把
  点通知来看自己进度的申请人弹回工作台）；`/admin/levels` 补守卫；三条管理路由守卫码与菜单对齐；
  侧边栏「审批管理」对团队管理员可见；
  `Permissions-Policy: unload=(self)`（vite + nginx）消掉每页的控制台违规。
- 数字：后端 **328** 单测（40 类）/ e2e 18 套 **218** + **6 探针** / BUG **217**、KNOWN 0。
- CI：#117（`c6c35c8`）**30 个步骤全 success** —— 后端单测 → e2e → 控件探针 → 并发 20 → 备份演练 → 双实例。
  #112~#116 连红五次的真因都不是业务代码坏了，而是"尺子的假设在空库/慢 runner 上不成立"，逐条记在 bug-log。

### v2.22.18 — 前提条件 3 → 5 条，并且「配了不生效」的配置现在存不进去（BUG-186）(2026-12-09)

计划书 §八 剩下的那条「前提条件还差两种按需的：仅当逾期、仅当有附件」。

1. **先量现状**：临时探针把某条连线的 `prerequisites` 塞成 `["NOT_A_REAL_ONE"]` → `POST /api/workflow`
   回 `200` 存下来了，卡片照样推过去（`200 移动成功`）；设计器照挂锁图标、规则表原样打印这个 key。
   **对照组比实验组先炸**：这是「配了不生效」（BUG-186），比"缺两条"严重得多。
2. **修 BUG-186（High）在保存侧**：`WorkflowService` 加 `KNOWN_PREREQUISITES`（5 条）/
   `KNOWN_CONDITIONS`（3 条）白名单，`validateConfig` 逐条校验，报错带「哪条线 + 可选值」。
   **判定侧不动**：`checkPrerequisites` / `matchesAnyCondition` 的 `default: log.warn` 保留——库里
   已存的未知规则仍然放行，老数据不该在新版本里把人锁死（有单测盯着这条）。
3. **加两条前提**：`DUE_DATE_REACHED`（已到截止日期）、`HAS_ATTACHMENT`（至少一个附件），
   各返回一句人话原因（例：「还没到截止日期（2026-12-10），这一步要等到了才能走」）。
4. **一处故意的口径不一致**：验收标准 / 子工作项在"一条都没有"时放行（没有可检查的东西 = 条件天然成立）；
   「已到截止日期」在"没设截止日期"时**拦**——否则留了一条"清空截止日期就能绕过"的路，
   而拦住不是死路（原因里写「先设一个日期」）。注释、设计器文案、bug-log 三处都写明，防"顺手统一"。
5. **顺手把一句提示改成真话**：设计器原来写「评论与逾期是硬条件」，可当时根本没有"逾期"这条前提
   （下拉里只有 3 条）。
6. **尺子**：`workflow-guard` 13 → 19（未知前提被拒 / 没日期拦 / 未来拦 / 过了放行 / 没附件拦 / 传了放行）；
   `workflow-canvas` 10 → 11（下拉里真有 5 个选项——第一次跑读到空数组，是 popper 还没可见就去读了）。
7. **数字**：单测 **297 → 306**；e2e **17 套 180 → 17 套 187**；迁移 31、表 40 不变；
   Bug **188**（Critical 6 / High 57 / Medium 74 / Low 51）。
8. **CI 落点**：**#79（`3537abb`）红**在「跑全部 e2e」——只有 `AI 降级` 0/3，三条失败都停在 `/login`，真因是登录没验（BUG-187，**用例侧**），产品代码没动；修完 **#80（`146eb5f`）两个 job 全绿**（`e2e` 10m22s / `two-instance` 2m10s）。 **#81（只改文档）又红**在同一个老地方（`workflow-guard` 的「设计器责任人下拉」，与 #76 同一句超时），红出 BUG-188；修完 **#82（`3cb79e6`）两个 job 全绿**（`e2e` 11m36s / `two-instance` 1m53s）。 随后 **#83（只改文档）也全绿**（13m00s）。
9. **一个坑**：`mvn -pl mimo-app -Dtest=… test` 会 `NoClassDefFoundError: com/mimo/support/RequestScopedCache`
   （那个类在 `mimo-system`），看着像代码坏了，其实是单模块 reactor 的类路径问题——`backend/` 下跑全量才准。

### v2.22.17 — 列可以拖了：顺序落库、卡片手势不被抢、顺手堵掉一条越权排序（BUG-183~184）(2026-12-08)

上一轮收尾的「仍然没做」：看板上拖整列换顺序（`PUT /api/board/column/sort` 也只有后端）。

1. **先造尺子**：`e2e/board-column-order.mjs` 8 条断言——把手数量 / `cursor=grab` / 界面顺序 /
   库里 `sort_order` / `0..n-1` 连续 / 刷新仍在 / 拖回原位 / **非终态列里卡片仍能拖**
   （判据是「库里那张卡的 `column_id` 换没换」，不是「拖拽动作有没有发生」）。
2. **做法**：列容器交给 `vuedraggable`，把手只认列头（`handle`），`#footer` 留给「+ 新建列」；
   卡片那层是另一个 draggable（`group=tasks`），靠 `handle` 分开手势。松手调排序接口后重拉看板，
   顺序没变不发请求，失败明确提示并回滚重画。
3. **BUG-183（Low）**：`接口文档.md` §6.5 的请求体写成裸数组 `[1,3,2]`，DTO 只有 `columnIds` →
   照文档写第一次调用就 400（实测 `400 请求体格式不正确` / `{"columnIds":[…]}` → `200`）。
4. **BUG-184（High）**：控制器只对 `columnIds.get(0)` 判项目成员，服务层对每个 id 直接 `updateById`。
   实测一个只管项目 1 的账号把项目 296 的列顺序改了（列 836 `sort 2 → 1`）。修法：把「必须同项目」
   的不变式挪到服务层（缺 id 报错不再静默跳过、重复 id 也拒），三处都断言 `updateById` 一次没被调。
5. **尺子红过两次都怪尺子**：① 卡片往**终态列**拖，后端照验收门禁拒（`code:409`），看着像手势被抢；
   ② 断言写成 `cardMoved !== null`（恒真），等于没验。
6. **BUG-185（Medium）**：收尾跑全量时「主链路」和「新手引导」同时红在「1.进看板自动出现引导」，
   进度 `1 / 4`（本该 6 步）。把 `/api/board/1` 延迟 3 秒确定性复现：引导 925ms 起、卡片 3623ms 到，
   而 6 步里 2 步锚在卡片上（锚点不在就跳过）。门槛改成等**任务列里的第一帧数据**；
   第一版修法加了「有卡或有空态」——被缺陷列（`.bug-column`）的静态空态骗过，仍是 4 步，**修完又量了一次**才发现。
   `tour.mjs` 新增一条「延迟 2.5 秒仍讲满 6 步」的回归断言（9 → 10 条）。
7. **数字**：单测 **294 → 297**；e2e **16 套 170 → 17 套 180**；迁移 31、表 40 不变；
   Bug **185**（Critical 6 / High 56 / Medium 73 / Low 50）。
8. **CI 落点**：run **#76（`393066d`）红**在 `workflow-guard`「设计器责任人下拉」的 20 秒超时
   （页面壳子渲染了、设计器没出来）；本机连跑 3 次 13/13、同日两次全量也 13/13，按 runner 侧处理，
   推同内容复跑一次看是否复发——**#77（`518af5a`）两个 job 全绿**（`e2e` 9m52s / `two-instance` 2m19s，
   `workflow-guard` 13/13），确认不复现；也没到该改那条 20 秒的时候（改了等于把真问题藏起来）。

### v2.22.16 — 看板自己管列：改名、终态、新建、删除（BUG-182）(2026-12-07)

计划书 §八 挂着一条：「看板自己的列设置入口（`POST/PUT /board/column` 前端从没调过）」。
终态最直接的使用者就是看板（拖进去算不算完成），用户却只能去工作流设计器里勾。

1. **先立尺子**：`e2e/board-column-settings.mjs` 17 条断言，判据一律「以库为准」。第一次跑红在
   **用例自己**：数「看板还剩几列」时把缺陷那 6 列也算进去（`v-show` 藏着但在 DOM 里）→ 改尺子不改产品。
2. **做入口**：列头 28×28 齿轮（控件探针的点击目标下限）+ 列设置弹窗（改名 / 终态开关）+
   列尾「+ 新建列」+ 「删除这一列」（列里还有卡时 `disabled` 并写明原因，后端也会拒）。
   新建默认普通列，不按列名猜终态（那是旧口径）；文案明写「改名不会改变这个标记」，因为
   BUG-171 正是按列名猜终态、改名把整列口径改掉。
3. **新界面进尺子**：`probe-ui.mjs` 浮层 11 → 12，四项全 0。
4. **BUG-182（Low）**：4 行中文注释是「UTF-8 被当 GBK 读再存回」的残骸（3 行夹私用区字符）。
   注释不影响运行，但它是给下一个人看的事实——按上下文重写，全仓扫 0 处；没接进 CI（判据抓不到
   已被替换成问号的那类，接成红线会给人「已经防住了」的错觉）。
5. **顺手加固**：全量跑时「在线状态」被 360 秒看门狗杀了一次（输出只到「基线」那行 → 挂在起浏览器），
   单跑两次 4/4 复现不了 → 不改产品，给 `chromium.launch` 加 60 秒上限 + 两句进度日志。
6. **数字**：单测 294 不变；e2e 15 套 153 → **16 套 170** 检查点；迁移 31、表 40 不变；Bug 181 → **182**。
   仍然没做：看板上拖整列换顺序（`PUT /api/board/column/sort` 也只有后端）。

### v2.22.15 — 两台机器同时写：跨实例探针 + AI 额度只有一份账（BUG-181）(2026-12-04)

**做法（可复现）**：
1. **先造尺子**：`e2e/perf-multi-instance.mjs` —— 一半请求打 A（`MIMO_API_A`，默认 `:8080`）、
   一半打 B（`MIMO_API_B`，默认 `:8081`），共用一个 MySQL；五个场景 13 条断言：
   S1 抢编号（跨实例建卡，按库回查唯一且连号）、S2 抢排序位（不同位置）、S2b 抢同一个位置
   （都拖到第 0 位，断言不留并列排序位）、S3 抢同一张卡（12 个请求）、S4 快照与日志（MOVE +N、死锁 +0）、
   S5 AI 额度（两台实例必须报同一个数）。跑法见 `e2e/README.md`。
2. **接进 CI**：`.github/workflows/e2e.yml` 的 `two-instance` job 里，在「双实例验证」之后
   加「装 mysql-client → 灌 `tools/seed-load.sql` → 跑跨实例写探针（门槛）→ 清理」，
   失败注解覆盖 `two-instance-run.log` 与 `probe-multi.log`，产物也带上探针日志，
   两步都用 `if: failure() || cancelled()`。
3. **BUG-181 修法**：迁移 `V31__ai_usage_daily.sql` 建 `ai_usage_daily (user_id, usage_date, used)`，
   唯一键 `uk_ai_usage_user_date`；`AiUsageMapper.addOne` = `INSERT ... ON DUPLICATE KEY UPDATE used = used + 1`，
   `usedToday` 读当天那行；`AiService` 删掉 `ConcurrentHashMap`，`checkQuota`/`getRemainingQuota`/`recordUsage` 全部读库。
4. **撤掉列锁**：曾经为"并列排序位"加过 `board_columns ... FOR UPDATE`，摘掉再量（单实例 40 并发 × 2 轮、
   跨实例 40 并发 × 2 轮）并列始终 0 → 锁是白付的延迟，删掉；不变式改由探针断言
   `并发拖到列顶不留并列排序位` 钉住。
5. **数字**：单测 292 → **294**（+2 AI 额度）；迁移 30 → **31**；表 39 → **40**；e2e 153 检查点不变；
   单独跑的探针 5 → **6** 支（`probe-ui` / `perf-probe` / `perf-write` / `query-probe` / `perf-concurrent` / `perf-multi-instance`）。

### v2.22.14 — 二十个人同时点：并发下的 500、慢半拍的排序位、被统计否掉的写（BUG-173~176）(2026-12-03)

**做法（可复现）**：
1. **先造尺子**：`e2e/perf-concurrent.mjs`——四个并发场景（S1 抢编号、S2 抢排序位、S3 抢同一张卡、
   S4 抢快照行）+ 一条串行语义检查（S2b 拖到列顶是不是真的第一）。判据与其它探针一致：
   "慢/多"只打印，"本该成立的事"不成立就 exit 1。它是这轮四个 BUG 的唯一发现者。
2. **BUG-173（High）换取号方式**：`MAX(序号)+1` 让同一瞬间的所有请求算出同一个候选号，
   20 个事务一起往 `uk_issue_key` 上插 → 重复键检查互等成**间隙锁死锁**，而分配器只
   catch `DataIntegrityViolationException`（撞键），`DeadlockLoserDataAccessException` 漏成 500
   （实测 7/20 成功、13 个 500）。新增迁移 `V29__issue_key_sequence.sql`：
   `issue_key_sequences(project_id, prefix, next_seq)`，按现有 `issue_key` 反算 `MAX(序号)` 回填
   （`next_seq` = 已用掉的最后一个号）；`IssueMapper.bumpIssueSeq` 一条语句原子自增
   （`INSERT ... ON DUPLICATE KEY UPDATE next_seq = LAST_INSERT_ID(next_seq + 1)`）+
   `SELECT LAST_INSERT_ID()`（MySQL 8 的 INSERT 没有 RETURNING，会话级函数要留在同一事务里）。
3. **BUG-174 把派生数据挪出事务**：一次拖动曾在同一事务里重算整份交付快照（先删后插 8 行），
   并发时 20 组 DELETE/INSERT 抢同一段间隙锁，牺牲的是用户那次移动（18/20）。改成
   `TransactionSynchronization#afterCommit` 刷新（必须"提交之后"而不是"独立事务"——后者看不见本次改动），
   失败只记 warn，`@Transactional(timeout = 3)` 兜住连接池。
4. **BUG-175 给别人腾位**：`IssueMapper.shiftSortOrdersFrom(columnId, fromIndex, excludeId)`——
   目标列 `sort_order >= N` 的全部 +1（排除自己），再写自己。以前 `sortOrder` 原样写库，
   和新位置那张卡共用排序位，而列内排序是稳定的 → 拖到最上面显示在下面。
5. **BUG-176 事务外重试**：`BoardController.moveWithRetry` 最多 3 次 + 抖 10~30ms，
   三次都用尽才抛给 `GlobalExceptionHandler` 变 409。死锁是**事务级**回滚，
   在 `@Transactional` 方法里就地重试等于撞"事务已回滚"——重试必须在事务外面。
6. **安全网**：`GlobalExceptionHandler` 新增 `ConcurrencyFailureException` → **409**
   「并发冲突：同一时刻有别人在改这条数据，请重试」（以前这种错会伪装成 500 服务器内部错误）。
7. **挂进 CI**：主 job 造完量级数据后跑 `--concurrency 20`，**当门槛**（先装 `mysql-client`，
   因为探针要读 `Innodb_row_lock_%` 与落库结果）；失败时把 `probe-concurrent.log` 的头几行打成注解。
8. **BUG-177（用例侧，Low）**：推送后 CI run #63 红在 `验收矩阵 12/13`，注解只有一行 `FAIL K. …`。
   用例用固定 `sleep(3000)` 等「待我处理」那一行，而详情缩进在 `FAIL` 下一行、注解只捞该行 → 现场丢失。
   改成等行出现/消失 + 失败一行带原因；本机连跑 2 次 13/13，**没复现，不声称确认根因**。
9. **BUG-178（High）**：清库重灌量级数据后 S1 只剩 **9/20**。根因是 `issue_key_sequences` 里**行不存在**时，
   20 条 `INSERT ... ON DUPLICATE KEY UPDATE` 全压在一个还不存在的唯一键上，间隙锁互等成死锁。
   修法：迁移 `V30` 给所有项目补齐序列行 + 建项目时 `initIssueSeq` + `tools/seed-load.sql` 末尾回填 +
   新增 `com.mimo.support.ConcurrentWriteRetry`（事务外重试的唯一实现，移动与建卡共用）。
   **教训**：验证并发前要先把库恢复成「第一次」的样子，否则量的是「行早就在」的幸运。

**数字**：单测 276 → **292**（+6 编号分配 / +2 异常映射 / +2 挪位 / +4 拖动重试 / +4 并发重试 / +1 建项目建序列行）；迁移 28 → **30**；库表 38 → **39**；
20 并发建卡 7/20（13 个 500）→ **40/40**；20 并发移动 18/20 → **20/20**；40 并发 × 3 轮 **12/12** 断言全绿
（建卡 p95 **909ms**、移动 p95 **1221ms**，InnoDB 死锁 **+0**）。

### v2.22.13 — 工作流的两个缺口：终态写进数据、前提条件多两条（BUG-171~172）(2026-12-03)

**做法（可复现）**：
1. **先定"终态到底是什么"**：以前只有一处依据——列名匹配 `完成/done/关闭/closed`（`isTerminalName`）。
   把 `board_columns` 加一列 `is_terminal TINYINT NULL`（`1`=终态、`0`=不是、`NULL`=老数据兜底），
   迁移 `V28__board_column_terminal.sql` 按老规则一次性回填（升级当天口径不变）。
2. **判定收口**：`BoardColumnRules.isTerminal(column)`——有标记看标记，`NULL` 才退回列名。
   `BoardService.columnToStatus/columnToBugStatus/isTerminalColumn`、`WorkbenchService` 的趋势图全改走它。
3. **界面能改**：设计器节点卡片加「终态（拖进来就算完成）」勾选，保存时 `syncTerminalFlags` 写回列；
   读工作流时 `overlayTerminalFlags` 按列回填节点（一次 `selectBatchIds`）；看板列头给终态列显示小标。
4. **前提条件 1 → 3**：`ACCEPTANCE_DONE` / `HAS_COMMENT` / `CHILDREN_DONE`。
   「一条都没有」时前两个**不拦**（老任务不该被锁死），评论**拦**；未知条件只记日志。
5. **守住它**：`BoardColumnRulesTest` 5 条（显式标记压过列名 / 显式否定也压过列名 / 没标记才看名字 / null 列不是终态 / 兜底规则本身没变）；
   `WorkflowServiceTest` +9 条（两条新前提条件各自的拦/放/无数据不拦/未知不拦、勾了终态要写回列、节点没表态别动列）。
   e2e `工作流守卫` +6 条（列自己标终态、拖进去就算完成、列改名不改口径、缺评论被拦、写完评论能过）。
6. **BUG-172（用例侧）**：`AI 降级` 是唯一不写 `mimo_tour_state`、只靠 `killTour()` 的套件，而看板引导是
   数据回来后才启动的（`maybeAutoStart` 等 400ms）——杀早了，遮罩随后长出来盖住卡片。改成
   `addInitScript` 写状态（与其余 15 套对齐）+ `goto → waitBoardReady → killTour` 的顺序。

**数字**：单测 262 → **276**；e2e 148 → **153** 检查点；迁移 27 → **28**；库表仍 38 张。

### v2.22.9 — 写路径：一条写记了两条日志，一个索引纯交税（BUG-150~162）(2026-12-01)

**做法（可复现）**：
1. `e2e/perf-write.mjs`：**8 个**写接口（新建/更新/移动/评论/工时/删除 + 提交验收/通过验收）各 20 轮取
   p50/p95/max，另量"每条写落几条活动日志"（按 `(action, targetType)` 分项，才看得出哪一步记了两条）。
   验收要用两个身份（提交人不能批自己），探针里 `load001` 提交、admin 通过。
   库里没有「压测团队」直接 `exit 2`（不往演示库写脏数据）。
2. 索引成本：`tools/bench-activity-index.sql` 四张 `CREATE TABLE … LIKE activity_logs` 影子表
   各插 2 万行比插入耗时；`tools/bench-activity-read.sql` 同一批读查询在两种索引下逐条 `EXPLAIN ANALYZE`；
   第二轮再加 `tools/bench-activity-scale.sql`（20 万 / 100 万行两档）与
   `tools/bench-activity-write-ab.sql`（换索引前后交替三轮插 2000 行）。
3. 清场：`tools/perf-cleanup-write.sql` 按 `PERF-W-` 前缀**物理**删（接口删除只是逻辑删除）。
4. 归档：`tools/archive-activity-logs.sql`（`@dry_run` 试运行，分批 5000 行搬进 `activity_logs_archive`）。

**结果**：
- 一次写落的日志 **2 → 1**（`service/ActivityLogService` 成为唯一写入口，5 个重复注解去掉）；
- `activity_logs` 索引 **6 → 5**（`V26` 删 `idx_project`；写侧 -11%），其中 **2 个换成覆盖索引**（`V27`：
  `idx_target → (target_type,target_id,created_at)`、`idx_user → (user_id,created_at)`）——
  100 万行上「历史动态」248ms → **0.058ms**、「按操作人筛审计」211ms → **0.025ms**，写侧 A/B 无退化；
- 审计字段不再说假话：`target_id` 指向对象本身、同请求共用一个 `request_id`、MOVE 也有 request_id；
- 写 p50 31/26/30/18/17/29 → 33/27/38/25/18/26 ms —— **噪声范围内，不宣称变快**；
- 归档：**量出来不需要**（六条真实读查询在 100 万行下都被索引压平，只有归档扫描自己线性涨 55→181ms）。

**收尾（搬家时揪出来的两条，BUG-161/162）**：
- Desktop\MIMO 根目录是**工具链根**（	ools\jdk、	ools\mvn、ucrt64\、usr\…），仓库在 mimo\ 子目录。
  根目录原来有两个 0 字节空壳（AGENTS.md、IssueChangeRequestService.java，某次路径写错的残骸，
  空 AGENTS.md 还会被当成工作区指令加载），已删；正本都在仓库里。
- 仓库换了目录（同一块盘 rename；junction 重做，工具链与数据目录原地不动），搬完 e2e 15/15 148/148、后端 244 项全绿；
- **BUG-161**：搬完第一次跑全量 e2e 红在「新建 Sprint」——Vite 冷启动首次编译该路由时日期控件还没挂上，
  `fill()` 被静默丢弃 → 一个请求都不发，报出来却是 `POST /sprints=null 校验提示=无`。
  改成"填完回读 `inputValue()` + 空了只重试一次 + 失败时打出输入框里的值"；预热 2 次 + 清缓存冷启动 2 次都 6/6
  （**只有 1 个失败样本，不算复现闭环**，继续观察）；
- **BUG-162**：清理脚本从来不管 `sprints`——演示项目积了 **56 个迭代、52 个是 e2e 造的**（`core-flows` 每跑一次建一个）。
  `cleanup-residue.sql` 补 §9（先删快照再删迭代）并把结果表挪到文件末尾（原来夹在 §7/§8 之间，
  后面删的行不计入，第一次跑就打印"清了 52 还剩 52"）。清完 56 → 4，`integrity-check` 16 项全 0。

**没做的**：`MigrationRunner.summary()` 仍看不见语句级失败（先得修 `V2` 的 MariaDB 方言）；
没做并发重压（多进程同时写）、也没量千万行；`(project_id, created_at)` 那条索引没建（百万行 38.7ms，先记着）。

**CI**：run #36（`b9416cf`）两个 job 全绿（12m16s）；run #37 只改文档却**红在 e2e**，查出引导遮罩竞态 = BUG-157；修好后 **run #38（`a7d5479`）全绿**（11m36s）；run #40（`05357d3`）也全绿（11m00s，`e2e` 537 秒）。

### v2.22.4 — 量级验证：把「性能」从推理变成数字（BUG-126~135）(2026-11-27)

**做法（可复现）**：
1. `tools/seed-load.sql` 造 100 用户 / 5 项目 / 500 工作项 / 1000 评论 / 5000 活动日志，
   挂在独立「压测团队」下（幂等，751ms）；`tools/cleanup-load.sql` 一键清干净。
2. `e2e/perf-probe.mjs` 对 18 个核心读接口打 N 轮 → p50 / p95 / max。
3. SQL 条数：`SHOW GLOBAL STATUS LIKE 'Com_select'` 请求前后差值（`mimo` 账号无 SUPER，`general_log` 开不了）。
4. 热点：压测中 `jcmd <pid> Thread.print` 采样线程栈。

**结果**：`/workbench/team`（100 成员）**540→125ms、606→28 条 SELECT**；
`/reports/stats` **108→<30ms、40→8 条**；其余 16 个核心接口均 < 60ms。

- **BUG-126**：`WorkbenchService` 逐成员调 `isTeamAdmin`（每人 6 条 SELECT）→ 新增
  `AccessControlService#filterTeamAdmins(userIds, teamIds)`，口径不变（旧字段 ∪ RBAC），
  加"批量版必须等于逐人版"等价性用例 `batchShouldAgreeWithSingleUserCheck`。
- **BUG-127**：`ReportService#getProjectStats` 成员分布逐人 `selectById`、迭代速度每轮 2 条 `selectCount`
  → 各改成一次批量；该接口此前**零测试**，新增 `ReportServiceTest`（4 条，守数字也守条数）。
- **BUG-128**：`buildTrend` 把近 7 天明细整批查进 JVM → `ActivityLogMapper#countCreatedByDay` /
  `countMovedToTerminalByDay`（`GROUP BY DATE(created_at)`，终态列名仍由 `BoardColumnRules` 算好传入，
  并要求该项目当前确实存在该列）；等价性用真实数据验过，逐日逐字段一致。
- **BUG-129**：`PresenceService#filterOnline` 逐人 `isOnline`（Redis 每人 2 次往返）→ 先取
  `store.onlineUserIds()` 再求交集。

**顺带收口**：计划书路线图快照 v2.19.5 → 当前版本；`tools/cleanup-soft-deleted.sql` 物理清理
逻辑删除的项目（先自测，实际清掉 3 个项目 / 31 个工作项）；CI 新增 `two-instance` job
（mysql + redis service，两个后端共用一个 Redis，跑 `e2e/two-instance-presence.mjs`）；
主 job 末尾加"造量级数据 → 性能探针 → 清数据"三步（**只记录不设门槛**）。
`two-instance-presence.mjs` 的 `C:/…` 硬编码路径改成按脚本位置解析。

**BUG-130**：新 job 第一次在真实 runner 上跑就红了——「灌演示账号」1 秒内 `Table 'mimo.users' doesn't exist`，
因为我把它排在启动后端之前（空库的建表是后端启动时才做的）；照主 job 的顺序
（启动 → 等就绪 → 灌种子 → 验证）重排后绿。

**BUG-131**：重排后主 job 反而红了——「建表结果自检」只数到 **25 张表**（应 38），
而「启动后端」是绿的：Spring Boot **先开 HTTP 端口、再跑 `ApplicationRunner`**，
迁移跑到一半 `users` 表已存在、登录能过，于是"能登录"被当成了"建完了"（前三次是运气）。
修法：就绪 = `grep -q "\[MigrationRunner\] 全部迁移完成"` **且** 登录能过；
自检改成"最多等 60 秒、最后一次不达标才红"，失败时打印迁移日志 + 现有表清单。
（**注意**：BUG-131 当时写的是 `grep "Started MimoApplication"`，理由是"这句在 Runner 之后才打"——
 这句理由是错的，见下面 BUG-134。）

同时把 `perf-probe.mjs` 从"永远退出 0"改成"慢不报错、跑挂必报错"——永远退 0 的步骤就是
KNOWN-024 那个老毛病的翻版。

**索引这一层（BUG-132/133）**：606 条 SELECT 压到 28 条之后还剩 125ms，这层 `Com_select`
数不出来，得看 `EXPLAIN ANALYZE`。`activity_logs` 上三个索引全是单列，吃不住
`project_id IN (...) AND action = ? AND created_at >= ?` 三条件，优化器退回全表扫 4 万行 →
新增 `V25__hot_query_indexes.sql` 建 `(project_id, action, created_at)`，并删掉与 `idx_created_at`
完全重复的 `idx_created`。4 万行实测：新建趋势 31.4→16.4ms、移动趋势 63.7→47.2ms；
接口层 A/B（关掉/装回、缓存已热、12 轮）p95 **387→141ms**
（第一次量到的 759→177 因缓冲池冷，没敢用）。同一轮**量掉了**两个"看着该建"的索引：
`issues (project_id, deleted)` 在 17% 选择性下扫表 6.45ms vs 走索引 7.65ms → 不建；
`(sprint_id, status)` 在 0.9% 选择性下 6.47→0.33ms → 建。**BUG-133**：压测日志的 `detail`
写成 `压测活动 LOAD1-1 #123`，「移动到终态列」在压测数据上一行都统计不到，量到的"几毫秒"是空转；
改成真实文案，并堵掉 `cleanup-load.sql` 里"按文案删"的 `OR`（放宽会误删演示与 e2e 日志）。

**BUG-134/135（查 run #16 那一红时揪出来的）**：#16 主 job 绿，`two-instance` 红在
「启动两个实例」——`实例 8081 180 秒内未就绪`，本地同 jar 同空库并发起两遍都成功（各 21 秒），
属竞态不是必现 → 改成**串行启动**（先 8080 就绪再起 8081）。
排查时量出了推翻 BUG-131 的事实：`Started MimoApplication`（14:25:07.737）比最后一条迁移
`[MigrationRunner] 全部迁移完成`（14:25:15.345）**早 7.6 秒**，CI 一直在用一个提早出现的信号判就绪，
#14/#15 的绿是下一步自检的 60 秒轮询兜住的。现在 `MigrationRunner` 收尾打
`[MigrationRunner] 全部迁移完成: N 个脚本`，CI 两个 job 都等这一行 + 登录能过。
修完的 run #17 两个 job 全绿（`e2e` 9 分 34 秒，「启动后端」13 秒、「建表自检」0 秒；`two-instance` 1 分 44 秒）。

后端 **237 项**测试；账本 **138 条 BUG 全修 + 0 条 KNOWN 未关闭**。

### v2.22.3 — 关闭 KNOWN-024：CI 在真实 runner 上第一次全绿 (2026-11-27)

没有新 Bug，只有"把最后一步走完"和"把一句写错的记录改对"。

**结果**：`workflow_dispatch`（commit `5747663`）→
[run #8](https://github.com/Oo7350/mimo/actions/runs/45926155601)，job **8 分 36 秒**，
**35 个 step 全 success**（唯一 skipped 是「失败时留存日志」，它本来就只在 failure 时跑）。
随后 push 触发的 [run #9](https://github.com/Oo7350/mimo/actions/runs/45928085911)（commit `e9a1219`）
**再次全绿**（8 分 57 秒，e2e 步骤 5 分 43 秒），两种触发方式都验过。
后端单测 31 秒 / 空库自建表 + 自检通过 / 灌种子与预热项目各 ≤1 秒 /
`npm ci`+`vue-tsc`+`vite build` 56 秒 / `playwright@1.65.1 --with-deps chromium` 19 秒 /
**「跑全部 e2e」5 分 41 秒通过**（15 套 148 条 + 3 探针）。

**顺手纠正一句记录**：KNOWN-024 一直写着"**从没**在真实 runner 上跑过"。翻 Actions 历史才发现
v2.22.0 那次（[#4](https://github.com/Oo7350/mimo/actions/runs/45775384583)）**跑过，并且红了**——
红在「启动后端」：180 秒等不到登录（正是 BUG-123/125 的症状），后面 4 个 step 全 skipped。
真相不是"没机会验证"，而是"**验证失败但没人读结果**"。这两句话差别很大：
"未验证"只是没证据，"验证失败"是有反证据；写成前者，下一个人会带着同一个错再推一遍。

**账目**：BUG **125 条全修**，KNOWN **0 条未关闭**。

### v2.22.2 — 全新环境从零到绿（BUG-123~125）(2026-11-26)

起点是想收口 KNOWN-024（"CI 没在真实 runner 上跑过"）。原本打算改 YAML，改成**先在本机把
CI 的步骤原样执行一遍**：起一个独立的空 MySQL 实例、空库、按 workflow 里的命令一步步走。
第一个 30 秒就红了。

**BUG-123（High）**：空库启动后只有 23 张表，`users / teams / projects / issues` 一个都没有。
根因：基础建表脚本 `resources/db/init.sql` **从来没被任何程序执行过**——`MigrationRunner`
只扫 `db/migration/V*.sql`，它唯一的引用是 `AGENTS.md` 里一条路径还写错的手工命令。
本机库是几个月前手工灌的，所以谁都没再验过"从零建库"。
修：`init.sql` → `db/migration/V0__init.sql`（排序最前、只有 DDL、`CREATE TABLE IF NOT EXISTS`）；
测试账号与演示团队拆成 `db/seed-demo.sql`（显式执行——建表该自动，"默认口令账号"不该）；
`application.yml` 的 `url` 改成 `${MIMO_DB_URL:…}`（此前写死，CI 里那行环境变量是句废话）。

**BUG-124（High）**：修完建表，空库启动直接崩 `Table 'mimo.users' doesn't exist`。
建表与空库引导都实现 `ApplicationRunner` 且**没标 `@Order`**，顺序取决于扫描顺序，
实际是引导先跑。修：`@Order(HIGHEST_PRECEDENCE)` / `@Order(LOWEST_PRECEDENCE)`，
并加单测直接断言两个值——老库上这个错误永远看不见。

**BUG-125（High）**：表建好了，`admin/123456` 仍然 401——库里没有账号。修：新增
`mimo.bootstrap.admin-username/password`（`AdminBootstrap`，默认留空=不动手，只配用户名
不配密码也拒绝），建号时同时写旧字段 `users.role=ROLE_ADMIN` 与 RBAC
`user_roles(SUPER_ADMIN, GLOBAL)`（只写一半会得到"能进后台、某些按钮一点就 403"的半截管理员）；
先查后插，避免撞 `user_levels` 唯一键（V5 迁移给 1/2/3 号用户预埋了铭牌，引导出来正好是 1 号）。

**顺带**：workflow 改用 `vite` dev server（`vite preview` 不配代理，页面里 `/api` 请求全 404）；
`MIMO_REALTIME_STORE=memory` 写死（CI 没 Redis，别指望 auto 探测可复现）；加"建表结果自检"
（表数 < 30 就红）与"预热前端编译"（别把冷启动算进用例超时）；playwright 装在仓库外并 pin 版本。
两条"用例假设本机脏数据"也修了：`admin-flow` 依赖 zhangsan 历史上被手工加过的 DEVELOPER
全局角色（种子补 `team_members.role=ROLE_ADMIN` + 纠正 UPDATE）；`presence` 判总人数在连跑时
必然飘（前面套件的会话正在心跳超时下线），改成判"自己的 id 在不在 `onlineUserIds` 里"。

**验证**：零起点环境（空库）→ 自动 38 张表 → 灌种子 → 建项目 → e2e **15 套 148 条 + 3 探针全绿**；
`seed-demo.sql` 连跑两遍幂等；后端 **225 项**（新增 `AdminBootstrapTest` 8 条）。
KNOWN-024 仍挂着，但只剩"Linux/runner 环境差异"这一层。

**跨平台体检（同一轮，跑不了 CI 就先查静态差异）**：e2e 里没有写死盘符 / `process.platform` /
`cmd.exe`（唯一一处把默认模块路径写成本机绝对路径的地方已改成退回包名 `playwright`），没有仓库内相对
`require`（大小写敏感文件系统上会炸），子进程一律 `spawn(process.execPath, …)`；`git ls-files --eol`
显示索引里 575 个文件**全 LF**，并新增 `.gitattributes` 把 `*.sql/*.mjs/*.ts/*.vue/*.yml/*.sh`
钉成 `eol=lf`（`core.autocrlf` 是每台机器的设置，靠自觉总会有人提交 CRLF，`\r` 混进断言就是假红）；
workflow 里 `docker exec` 取表数后 `tr -dc '0-9'` + `${tables:-0}`（多一行 warning 会让
`[ "" -lt 30 ]` 报 `integer expression expected`），后台进程改 `nohup`（否则 step 结束时被 SIGHUP 带走）。

### v2.22.1 — 迭代规划的空态说清原因（BUG-122）+ 计划书两条过时备注改成实话 (2026-11-26)

起点是查"计划书还剩什么没做"，结果三条里两条早就做完了——文档在误导人。

**BUG-122（Low）**：AI 规划面板候选为空时只有一句写死的「Backlog 暂无可规划工作项」，
而候选为空有三种原因、下一步完全不同（项目没工作项 → 去建；未完成的都排进迭代了 → 去干活；
全做完了 → 建下一批）。后端本来就算出了 `summary` / `risks`，是前端空态把它们盖回去了。

- `SprintPlanVO` 增 `emptyReason`：`NO_ISSUES` / `ALL_DONE` / `ALL_SCHEDULED` / `NOTHING_PLANNABLE`。
- `summary` 与 `risks` 按原因写具体数字，例如「未完成的 2 项工作项都已经排进迭代了，Backlog 里没有剩下的。」
- 前端空态：主文案用后端 `summary`，下面「下一步：…」+「去项目看板建工作项」按钮（真的能点）。
- 有候选时 `emptyReason` 为 null 且不下发（Jackson `NON_NULL`），正常路径无变化。

**文档诚实化**：计划书里「仍未做：Wiki 历史版本/差异」实际 v2.13.7/2.13.8 已完成；
「仍未做：字号体系收敛（100+ 处 10–11px）」实测 **0 处**（BUG-116 那轮全抬到 12px）。
两条就地改成"已做 + 版本号"，保留在文档里作为记录。

**验证**：后端 **217 项**（`SprintPlanningServiceTest` 9 → 12）；新 e2e `sprint-plan-empty.mjs` 6 条；
全量 `run-all.mjs --probes` → **15 套 148 条 + 3 探针**。

### v2.22.0 — 工作流：自由节点 + 画布连线 + 「验收标准勾完才能完成」(2026-11-26)

计划书里挂了很久的「脱离看板列的自由节点」。以前 `WorkflowNode` 的主键就是 `columnId`，
等于"流程里的一步必须先是一列"——想加个「上线」步骤得先去建列，顺序是反的。

**后端**
- `WorkflowNode` 增 `nodeKey`（稳定身份）/ `x` / `y`（画布坐标），`columnId` 变**可空**。
- `saveWorkflow` 三步：`normalizeConfig`（补身份/坐标、把连线两端的 nodeKey 与 columnId 互相补齐）
  → `projectFreeNodes`（**缺列的节点建一列并回填**、收集新建列名）→ `validateConfig`。
  顺序不能反：不先投影就校验，自由节点永远是"没有列"的非法状态。
- 读出侧 `fillNodeIdentity`：历史配置（只有 columnId）自动补身份与坐标，**不动表结构**（config 是 JSON）。
- `WorkflowVO.createdColumns` 带回新建的列名 —— 建列不静默，界面要说出来。
- 校验新增：节点名不能为空、一个看板列只能对应一个节点（重复绑定 400）、连线指向不存在的节点 400。
- `WorkflowTransition.prerequisites`（**全部满足**）与 `conditions`（**任一命中**）分开：
  首个取值 `ACCEPTANCE_DONE`，`checkPrerequisites` 解析 `acceptanceCriteria`；
  **没写验收标准的工作项不受限制**（否则老任务永远推不动）。
- `GET /api/workflow/transitions` 增可选 `issueId`：给了才提前算得出"还差几项"。
- 单测 `WorkflowServiceTest` 25 → **32 项**，后端合计 **214 项**。

**前端**
- `WorkflowDesigner.vue` 重写为画布：节点绝对定位可拖（**把手在卡片左上**，卡片里全是输入控件，
  整卡 mousedown 会被它们吞掉）、SVG 贝塞尔连线 + 箭头、从右侧圆点拖到另一个节点建规则
  （也可点圆点再点目标）。点连线 → 面板两栏：「谁可以做（任一）」「什么情况下才能做（全部）」。
- 修一个自己写出来的坑：原先 `mouseup` 就清"连线中"状态，而"按下在 A、松开在 B"时浏览器
  把 `click` 派发到共同祖先（画布），于是画布先清、目标 click 再执行已经晚了 → 拖不出线。
  改成 `mouseup` 只结束拖动、点空白才放弃连线。
- **BUG-121**：删掉「终态」复选框（勾了不生效——看板判终态用 `BoardColumnRules.isTerminalName`），
  改成只读徽标 + 说明；保存时按同一口径回填 `isTerminal`。
- 看板拖拽被拦时调用 `/workflow/transitions` 会带上 `issueId`，于是提示能说清"还差几项"。

**验证**
- 新 e2e `e2e/workflow-canvas.mjs` 10 条；`workflow-guard` 8 条回归（选择器改到 `[data-workflow-canvas]`）；
  全量 `run-all.mjs --probes` → **14 套 142 条 + 3 探针全绿**。

### v2.19.8 — 管理员视角：身份徽标 + 全员任务流 + 任务详情抽屉 (2026-11-24)

用户要求："管理员账号要和普通账号突出区别，他的任务列表和看板可以看到所有成员的任务流，
点击可以看细致的具体任务。"之前管理员和普通账号界面**完全一样**，没人知道自己权限不同。

**后端**
- `GET /api/workbench/team`（`WorkbenchController`）→ `WorkbenchService#getTeamWorkbench`：
  系统管理员看全部团队（`scope=SYSTEM`）、团队管理员只看自己管理的团队（`scope=TEAM`）、
  其他成员抛 `BusinessException(FORBIDDEN, "只有管理员能查看全员任务流（…）")`——**不返回空列表**。
- DTO 内嵌在 `WorkbenchDTO`：`TeamWorkbenchVO` / `TeamWorkbenchSummaryVO` / `MemberStreamVO` /
  `UnassignedTaskVO`。`MemberStreamVO` 带 `loadLevel` + 中文 `loadReason`（阈值写在 `applyLoad` 一处）。
- 批量查询：项目 / 工作项 / 迭代 / 前置依赖 / 在线状态各一次，不按成员逐个查。
- 单测 `WorkbenchServiceTest` 新增 4 条（分组与逾期标记、保留空闲成员、非管理员被拒、团队管理员范围），
  合计 **171 项**。

**前端**
- `components/common/AdminBadge.vue`、`components/workbench/TeamFlowBoard.vue`、
  `components/issue/TaskDetailDrawer.vue` 三个新组件。
- `views/Dashboard.vue`：管理员专属「我的 / 全员」滑动切换（`adminScope`），全员视角面板占满整行；
  详情抽屉 `v-model:visible` + `issue-id`，从任务流点进来不跳页。
- `components/layout/MainLayout.vue`：用户名旁徽标 + 管理员头像金色描边。
- `views/ProjectBoard.vue`：管理员「全员泳道」开关（`swimlaneMode='assignee'` 的显式入口）。

**缺陷**
- BUG-113（High，用户当场发现）：前端自己用 `role === 'ROLE_ADMIN' || has('role.manage') || has('team.manage')`
  判管理员，漏掉 `team_members.role = ROLE_ADMIN` 旧字段兜底 —— 开发库里 zhangsan 后端放行（scope=TEAM）、
  界面把徽标与入口整个藏了。修复：`AccessControlService#resolveAdminScope` 返回 `SYSTEM / TEAM / NONE`，
  经 `/api/user/profile` 与登录响应的 `adminScope` 给前端，`store/user.ts` 暴露 `isManager / managerLabel`，
  三处入口只读结论。
- **KNOWN-025 收口（v2.20.1）**：全员任务流加分页（后端切页）+ 服务端筛选排序 + 近 7 天趋势
  （`activity_logs` 的 CREATE / MOVE 事件，不用 `updated_at` 近似）。做分页时发现前端筛选的
  分母是"当前页"，"有逾期 3"只数了 8 个人，一并搬到后端。计数永远按全部任务算。
  新增 `util/BoardColumnRules` 收敛"终态列"判定。- **BUG-118（Low，测试）**：`admin-flow` 挑 `.member-stream` 最后一个当"有任务的成员列"，
  而各套件注册的空闲账号排在最后 → 单独跑绿、连跑必红。改为挑带 `.flow-task` 的列；
  新增 `e2e/run-all.mjs`（12 套 120 条 + 3 探针，失败退出码 1）与 CI 配置（未在真实 runner 验证）。- **BUG-117（High）**：11 处"自己实现的写门槛"口径不一致（系统管理员进别人团队 403、团队管理员看不到待验收、
  知识库注释与代码矛盾、工时删除不含系统管理员）。收敛到 `ProjectAccessService.canAccessProject /
  canAccessTeam / canManageProject`；测试 3→9 条并改用真实实现；真库双向验证 200/403。- **BUG-116（Low）**：106 处 9–11.5px 小字一次性抬到 12px（26 个文件）；逐页裁切/溢出探针确认 13 个真实路由小字 0、横向溢出 0。顺带修掉团队详情里 opacity:0 仍占 60px 宽度的删除按钮（项目名 46px → 83px）。
- **BUG-115（High，用户当场发现）**：管理员点进成员任务的详情面板里写着「只有任务负责人（lisi）可以提交验收」。
  读门槛在 `ProjectAccessService`（管理员可），写门槛在两个 Service 里各写一遍、只认 `team_members` 行；
  同一服务里"验收"给管理员逃生口、"提交验收"没给。修复：写门槛委托 `ProjectAccessService`；
  `submit()` 负责人**或管理员**都能提交；前端 `isAdmin` 补 `userStore.isManager`。- **BUG-114（Medium）**：全站字号 12px 起（小字 54→32），抬字号后浮出 4 条历史低对比 tag（info/danger/warning/sprint 徽标）逐条压深达标；新组件可点控件补 :focus-visible 键盘焦点环。
- BUG-110：Element 抽屉 `close-on-press-escape` 依赖焦点，鼠标点开后 Esc 无效 → `window` 捕获监听。
- BUG-111：统计卡标签 `--text-muted` 压 `--color-primary-lighter`，亮色 2.95:1 → 改 `--text-secondary`。
- BUG-112：在线人数一次请求问两遍 `PresenceService`，单测里恒为 0 → 只调一次。
- KNOWN-025 新登记：无分页、无历史趋势。

**验证**：`mvn test` 187 项、e2e 12 套（当时误记为 7 套 64 条；新增 `e2e/admin-flow.mjs` 17 条，含旧字段团队管理员、
普通成员两种身份，以及亮/暗主题下新界面的对比度与横向溢出现场测量）、`vue-tsc`、`npm run build`、
`probe-layout` 15 页 0 溢出。

### v2.18.1 — 工作流自动生成 + 认领/审批自动推进 (2026-11-23)

用户反馈"工作流不能自动生成吗？自己生成什么工作流啊"——原来的设计器要求手工拖节点、手工配转换规则。

**工作流自动生成（不再手画）**
- `WorkflowService.ensureDefaultWorkflows(projectId, userId)`：按项目看板列生成 STORY/TASK/BUG 三套默认工作流
  （Scrum 模板，前进+回退都允许，所以不改变原有拖拽行为；`is_default=1`，名称"默认工作流（自动生成）"），幂等。
- 触发点：`ProjectService.create` 建完默认列后立即生成；`GET /api/workflow/project/{id}` 对存量项目懒补齐
  （打开设计器即生成）。
- 设计器：自动生成的显示「自动生成」标签 + 顶部说明；空态改为"该项目还没有看板列"；
  管理员仍可改节点/转换/执行条件，或切换 Scrum/Kanban/Bug 模板收紧。
- 无列归属的历史任务在认领时先落到第一列，工作流才有起点。

**认领 → 审批 → 自动推进**
- 新增 `POST /api/issues/{id}/claim`（`IssueClaimService`）：
  - 管理员 / 项目负责人 / 团队管理员：直接指派本人 + 自动移到「进行中」+ 计时开始
    （复用 `BoardService.moveIssue`，工作流校验、活动日志、WebSocket 广播一次到位）。
  - 普通成员：生成 `ISSUE_CLAIM` 审批请求（`dataJson={issueId,userId,toColumnId}`）并通知项目负责人/团队管理员；
    审批通过后由 `ApprovalExecutionService`（v2.18.0 拆出的独立事务执行器）回调
    `IssueClaimService.applyClaim` 自动指派并推进。
  - 已被他人认领 → `409` 并提示认领人；重复申请复用已有待处理请求。
- 前端：任务详情底部「认领任务」按钮（仅未指派时显示）；审批列表类型显示「认领任务」。
- 测试：合并后后端全量测试全绿（含工作流自动生成 3 项 + `IssueClaimService` 4 项）；前端 `vue-tsc` 通过。

**已知差距（未做）**：看板仍是固定 3 列，工作流节点无法独立于列存在，所以还没有
「开发→测试→验收→上线」这种多人多步交接；下一步需要可自定义列/节点 + 每节点责任人（角色或成员）+ 交接审批。
### v2.18.0 — KNOWN 遗留四连修：编号冲突 / 团队孤儿 / 审批补偿 / 更新端点 (2026-11-23)

按 bug-log「已知未修复」清单里 Medium/High 的条目批量收口，后端测试 83 → 103 全绿。

- **KNOWN-004 任务编号并发冲突**：新增 `IssueKeyAllocator`，把「取号 + 插入」收成一个可重试单元，
  撞 `uk_issue_key` 就重新取号（最多 5 次），超限返回 `409 任务编号分配冲突`，
  不再把 `DuplicateKeyException` 抛成 500。`IssueService.create()` 改为调用它。
- **KNOWN-005 删团队留孤儿项目**：`TeamService.deleteTeam()` 先遍历团队下的项目逐个
  `projectService.deleteProject()`（复用既有级联：看板列/任务/项目成员/报告/Sprint），再删成员与团队。
  此前项目失去团队后谁都看不见也删不掉（`listByUser` 按团队过滤）。
- **KNOWN-006 审批执行无补偿**：审批结果与执行结果拆成两个状态，`approval_requests` 新增
  `exec_status` / `exec_error` / `exec_attempts` / `last_exec_at`（`V24`）。
  执行挪进 `ApprovalExecutionService` 并用 `REQUIRES_NEW` 独立事务——失败只回滚执行自己，
  不再出现「项目建了一半」；失败原因落库、日志走 SLF4J，新增补偿入口
  `POST /api/approvals/{id}/retry-execution`（管理员，仅「已通过且未成功」可重试）。
- **KNOWN-009 缺更新端点**：补 `PUT /api/teams/{id}`（管理员）、`PUT /api/projects/{projectId}`（管理员）、
  `PUT /api/sprints/{id}`（成员，日期不可倒挂、已结束不可改）、`PUT /api/comments/{id}`（仅作者）。
  项目 **Key 刻意不可改**（任务编号前缀就是它），评论不做管理员代改。前端编辑 UI 尚未接入。
- **测试**：新增 `IssueKeyAllocatorTest`(3) / `TeamServiceTest`(4) / `ApprovalServiceTest`(6) /
  `CommentServiceTest`(3) / `SprintServiceTest`(4)，共 20 条；统计口径上「已知未修复 KNOWN」19 → 15。

### v2.17.0 — 新手引导重做：分主题 + 锚点自解析 + 干净退出 (2026-11-20)

用户反馈"引导太简陋而且有逻辑问题"。用真实浏览器把引导的完整生命周期跑了一遍，
确认并修掉 4 个逻辑问题（BUG-078~081），另登记 2 个文档/工具链问题（BUG-082~083）。

- **分主题**：`welcome`（快速上手 5 步）/ `board`（看板实操 6 步）/ `collab`（协作与治理 6 步），
  覆盖顶栏、Ctrl+K、侧边栏、项目切换、AI 助手、看板列/卡片/筛选/计时、Sprint 健康度、交付分析、知识库、验收与变更流程。
  旧版只有 3 步，且第 3 步锚点在「创建任务」按钮上却讲 Sprint（BUG-078）。
- **锚点自解析**：每步用选择器或按文案定位真实元素，找不到就跳过该步；整场都没有锚点时提示"当前页面没有可引导的内容"。
  不再让 driver.js 退化到屏幕中央的 dummy 元素上讲错位置（BUG-081）。
- **页面守卫**：`board` 要求路径含 `/board`、`collab` 要求 `/projects/`，不满足只提示、不启动、也不记为已完成。
- **干净退出**：完成 / 跳过 / Esc / 关闭 / 路由切走统一走 `safeDestroy()`，
  清掉 `driver-active`/`driver-fade`、残留遮罩与 `pointer-events`（BUG-079：以前残留会让整站点不动）。
- **状态按主题记录**：`mimo_tour_state = { topic: { status: 'done'|'skipped', v, at } }`，
  跳过不等于完成，入口常驻（账号菜单三个主题都可重播）；旧的 `mimo_tour_completed` 自动迁移（BUG-080）。
- **自动触发更克制**：按路由选主题、等锚点渲染、同一会话只自动弹一次，路由来回切换不再反复骚扰。
- **用例**：新增 `e2e/tour.mjs` 9 条断言，覆盖自动触发 / 跳过 / 页面恢复可点 / 入口常驻 / 重播 /
  Esc 收尾 / 错页面提示 / 走完记 done，当前 9/9 PASS。

### v2.16.2 — Wiki 目录越权修复 + 请求参数校验 (2026-11-20)

KNOWN-017 的"越权场景未验证"补齐后首次运行即发现跨租户泄漏。

- **BUG-076 [High]**：`GET /api/wiki/tree?projectId=` 只校验"项目存在"，不校验项目成员，
  任何登录用户换个 projectId 就能列出别人项目的知识库目录（标题/作者/时间）。
  改为 `getTree(projectId, userId)` + `requireMember()`，Controller 传入当前用户。
- **BUG-077 [Medium]**：`GlobalExceptionHandler` 只接管了少数异常，缺参数、参数类型不对、
  请求体不是合法 JSON、`@Valid` 失败全部落到兜底分支返回 500「服务器内部错误」。
  现在分别返回 400 + 具体原因（`缺少必需参数: q` / `参数类型不正确: id`）。
- **新增用例**：`e2e/authz.mjs`（接口级，25 条断言）——注册一个不在团队里的外人账号，
  打 23 个项目/团队/Sprint/任务/管理端读接口，全部 403；同时断言成员自己访问仍为 200、
  缺参数返回 400。另加 `WikiServiceTest` 2 项、`GlobalExceptionHandlerTest` 3 项，
  后端测试 78 → 83 全绿。

### v2.16.1 — AI 降级链路修复（无 Key 场景）+ 前端解包修正 (2026-11-20)

KNOWN-018「未配置 AI Key 时的用户提示未验证」实测后发现降级路径不是降级，而是把错误当成结果。

- **后端契约修正**：新增 `AiUnavailableException`（message 面向用户，细节只进日志）、
  `AiProvider.isConfigured()`、`AiChatResponse.error` 标记。provider 未配置/调用失败一律抛异常
  （流式则推送同一句说明后结束），不再把错误说明当内容返回。
- **润色不再写坏正文**：`POST /api/ai/polish` 出现 `hasError()` 时返回 `503`；
  此前它返回 `200` + 错误文案，前端点「应用」会把任务描述整段替换成错误提示（BUG-072）。
- **解析类接口不再泄漏内部信息**：`parse-issue` / `suggest-tasks` 的 500 消息改为通用中文文案，
  上游原文只进日志；`chatJson` 复用静态 `ObjectMapper`；新增 `ResultCode.SERVICE_UNAVAILABLE(503)`。
- **用量只在成功时计数**：`chatWithQuota` / `chatStreamWithQuota` 先判 `isConfigured()`，
  未配置或失败不扣当日配额（此前失败也 +1）。
- **前端 `api/ai.ts` 解包修正**：axios 拦截器已返回 `Result` 本体，6 处 `res.data?.data`
  多解一层导致 AI 面板 Provider 永远 `Unknown`、润色返回空串、优先级永远落回 MEDIUM（BUG-074）。
- **AI 面板提示条**：`/api/ai/usage` 新增 `configured`，面板顶部直接提示"后端未配置模型 Key"，
  不让用户点一次失败一次。
- **补回死代码入口**：`IssueDetailDialog` 的「AI 润色描述」按钮此前从未渲染（BUG-075），
  现在放在基本信息页签，带结果预览卡（取消 / 应用到描述），三种工作项类型统一生效。
- 测试：新增 `AiServiceTest` 7 项（未配置标记、失败不扣配额、流式推送说明、chatJson 不泄漏原文），
  后端 71 → 78 全绿；新增 `e2e/ai-degrade.mjs` 3 条浏览器断言，3/3 PASS。

### v2.16.0 — 看板「进行中」自动计时 (2026-11-20)

需求："看板只要在进行中就计时。"实现上没有引入定时任务、也没有往 work_logs 写流水，而是**状态驱动**：

- **V23 迁移**（`V23__issue_progress_timer.sql`）：`issues` 新增
  `in_progress_started_at`（本轮开始时间，NULL=未计时）与 `in_progress_seconds`（已累计秒数），
  并给存量"进行中但没开始时间"的任务用 `updated_at` 兜底。
- **计时规则**（`com.mimo.util.IssueTimerUtil`）：
  进入 `IN_PROGRESS` 写 startedAt；离开（完成/回退/关闭）把 `now - startedAt` 累加进 seconds 并清空 startedAt；
  状态没变化（如同列排序）不动。`BoardService.moveIssue` 与 `IssueService.updateInternal` 都接了同一个入口。
- **不需要后端 tick**：数据库只存"开始时间 + 已累计"，前端用 1s 的全局单例 ticker
  （`composables/useIssueTimer.ts`）算 `已累计 + 本轮已跑`，刷新页面/换设备/多人同看都不丢时间。
- **看板展示**：`IssueCard.vue` 右下角计时胶囊——进行中为蓝色并闪烁，离开进行中后显示灰色累计时长，
  hover 显示"进行中，本轮已计时 mm:ss"。
- **接口字段**：`IssueVO` 新增 `inProgressStartedAt` / `inProgressSeconds`（注意 `spring.jackson.default-property-inclusion: non_null`，未计时时 startedAt 字段会整个不出现，前端一律用可选读取）。
- 单测：`IssueTimerUtilTest` 5 项（开始/累加并清空/再次进入保留累计/状态不变不动/总时长含本轮）。
  后端测试 66 → 71 全绿。

### v2.15.8 — 信息架构重构：三层导航 + 项目内导航 (2026-11-20)

真实浏览器审计（25 个页面 + 7 条核心流程，脚本见工作区 `toolchain/e2e/`）后修复的问题：

- **断链修复**：`ProjectOverview` 里 `request.get('/api/reports/stats/:id')` 与 axios `baseURL: '/api'`
  叠加成 `/api/api/reports/stats/:id` → 404，项目概览右上角直接弹「Not Found」；改为 `/reports/stats/:id`。
- **断链修复**：`Webhooks.vue` 用 `GET /projects` 拉项目下拉，后端无此接口（405），
  「生效范围=项目」下拉永远为空；改为 `/projects/my`。
- **导航重构**：左侧菜单从 13 项平铺改为四组 —— 我的工作（工作台/日历/公告/收件箱/邮箱绑定）、
  项目（项目列表）、团队（团队管理）、设置（等级/角色/审批/审计/Webhook/邮件日志，仅管理员）。
  个人设置移到右上角头像菜单。
- **项目内导航**：进入项目后左侧切换为 概览/看板/迭代/时间线/报表/知识库/交付分析/工作流/故事地图，
  带「全部项目」返回与当前项目名；`activeMenu` 按最长前缀匹配，燃尽图等深层路由也能高亮。
- **入口修正**：项目列表卡片点击改为进入项目概览（原来直接跳看板，概览页没有入口）；
  项目概览 hero 只保留动作按钮（新建工作项/日程/导入/导出），跳转类收进侧边栏。
- **引导修正**：driver.js 首次引导新增「跳过引导」，之前遮罩拦截点击且无跳过入口，用户会以为页面卡死。

验证：`npm run build` 通过；Playwright 冒烟 25 页全 PASS、0 控制台告警；
断言全局侧边栏 4 组、项目内导航 9 项、跳过引导后遮罩数为 0、项目概览无错误提示。

### v2.15.7 — 前端产物体积优化：Element Plus / ECharts 按需引入 + html2pdf 懒加载 (2026-11-20)

§七 技术债务表「前端部分 chunk 过大」的既定方案落地。`npm run build` 通过，Playwright 冒烟 25 个页面全 PASS、0 控制台告警。

**一、Element Plus 与图标按需引入**
- `vite.config.ts` 接入 `unplugin-vue-components` + `ElementPlusResolver({ importStyle: false })`，模板里的 `el-*` 与 `v-loading` 指令在使用处才 import；样式仍由 `main.ts` 统一引入 `element-plus/dist/index.css`（避免逐组件 style 重复）。
- `main.ts` 移除 `app.use(ElementPlus)`；中文语言包改由 `App.vue` 的 `<el-config-provider :locale="zhCn">` 提供。
- 保留图标全量全局注册：`LevelManage` / `Profile` 把图标名当字符串用 `<component :is="'Bell'" />` 渲染，依赖运行时按名解析。
- 插件生成的 `src/components.d.ts` 一并提交，IDE 与 `vue-tsc` 才能识别按需组件。

**二、ECharts 按需注册**
- 新增 `src/utils/echarts.ts`：`echarts/core` + 仅注册实际用到的 Line/Bar/Pie/Custom/Graph 图表与 Grid/Tooltip/Legend/Title/MarkLine/AxisPointer/VisualMap 组件、Canvas 渲染器，`export * from "echarts/core"` 保证 `echarts.init/graphic/ECharts` 用法不变。
- 6 个图表消费方（ReportList / ProjectOverview / Cfd / Burndown / Velocity / Gantt）统一改从 `@/utils/echarts` 导入。**新增图表类型必须在 `utils/echarts.ts` 注册**，否则运行时报 `Series xxx is not exists`。

**三、html2pdf 动态加载**
- `ReportList.vue` 的导出 PDF 改为 `await import("html2pdf.js")`，约 960 kB 只在首次导出时下载。

**实测（生产构建，单位 kB）**
| 产物 | 优化前 | 优化后 | 变化 |
|---|---|---|---|
| 入口 chunk | 1227.8 | 414.9 | −66% |
| ECharts 共享 chunk | 1011.3 | 617.0 | −39% |
| ReportList 路由 | 971.3 | 11.0 | −99%（html2pdf 拆为 960 kB 懒加载块） |
| JS 总量 | 3842 | 3171 | −17% |
| CSS 总量 | 519 | 519 | 不变 |

**四、顺带修复（原先前置问题）**
- `BoardService.getBoard`：`column_id` 为 null 的任务（导入数据或直接调 API 创建）会让 `Collectors.groupingBy` 抛 `NullPointerException: element cannot be mapped to a null key`，整个看板接口 500。改为空列任务归入首列，并对 `sortOrder` 为 null 做空值排序保护；新增 2 个回归测试（后端 64 → 66 项）。
- `MainLayout.vue` 用了不存在的图标 `<Inbox />`（Element Plus 图标库无此图标），导致每次渲染都报 `Failed to resolve component: Inbox`；改用 `Postcard`。
- 多处 `el-tag` 传空字符串 `type=""`（Element Plus 校验只接受 primary/success/info/warning/danger），统一改为 `primary` 并给映射函数补上精确返回类型；`components.d.ts` 生效后 `vue-tsc` 暴露的 12 处模板类型不匹配一并修掉（el-checkbox / el-radio-group / el-tree 事件签名）。

### v2.15.6 — 访问控制加固 + 核心 Service 单元测试 (2026-11-13)

- 项目访问控制统一到 `ProjectAccessService`：Project / Board / Issue / Comment / Attachment / Gantt / WorkLog / Report 的读取入口校验团队成员或系统管理员。
- Sprint 查询接口、Team 详情与成员列表补齐成员/管理员校验；审计日志、邮件发送日志、Webhook 配置与投递日志要求系统管理员。
- 数据导入导出改为校验项目团队成员；Issue 跨项目查询按当前用户可访问项目集合过滤。
- 变更审批支持清空可空字段（显式处理 MyBatis-Plus null 更新策略）。
- 后端单元测试 22 → 64 项，`mvn test` 全绿；核心 Service 行覆盖率：Rag 97.3%、SprintHealth 94.4%、DeliveryAnalytics 93.5%、SprintPlanning 91.1%、IssueImpact 89.6%、Board 89.2%、Workflow 81.1%、Workbench 74.2%、ProjectAccess 73.7%。
- JaCoCo 报告：`backend/mimo-app/target/site/jacoco/index.html`。

### v2.15.0–v2.15.5 — 影响分析 / 工作台 / Sprint 健康度 / Velocity+CFD / AI 规划 / RAG (2026-11-12)

- **N1** `GET /api/issue-change-requests/{id}/impact`：只读影响分析，收集子任务与下游依赖，计算 Sprint、故事点、日期变化与 LOW/MEDIUM/HIGH 风险原因。
- **N2** `GET /api/workbench/my`：跨项目个人任务、今日/逾期、待审批/待验收、被驳回事项、本周工时、当前 Sprint 投入。
- **N3** `GET /api/sprints/{id}/health` + `POST /health/ai-summary`：时间/工作进度、剩余点、预计延期、阻塞、健康分与规则建议，AI 解读失败自动回退。
- **N4** `GET /api/analytics/project/{id}/velocity|cfd` + V21 `delivery_daily_snapshots`：承诺/完成故事点、每日状态快照、项目/Sprint/日期筛选的累积流图。
- **N5** `POST /api/ai/suggest-sprint-plan` + `POST /api/sprints/{id}/apply-plan`：基于优先级、截止日期、依赖与历史 Velocity 的可解释推荐，AI 不可用时规则回退，仅应用用户显式勾选的 issueIds。
- **D02** `POST /api/ai/rag/index/{projectId}` + `/rag/ask` + `/rag/evaluate` + V22 `rag_documents`：Wiki/Issue/评论索引、中文友好 BM25 检索、引用约束回答、无证据拒答、Recall@K 评测。

### v2.14.0 — Issue 版本治理 + 变更审批 + 任务验收 (2026-11-08)

Phase 2.1 P0 落地：工作项从创建到完成具备版本、变更和验收闭环。

**Backend**:
- V20 迁移新增 `issue_versions` / `issue_change_requests` / `issue_reviews`。
- Issue 创建自动生成 v1；直接编辑自动递增版本。
- 已进入 Sprint 的 Issue 禁止直接修改需求字段，必须提交变更申请。
- 变更申请支持字段 Diff、`baseVersion` 乐观锁、通过/驳回/撤回、禁止自审、通知与审计。
- 任务验收支持多轮提交、证据链接、通过/打回、禁止自验收；打回后自动回到进行中列。
- 完成列增加验收门禁：存在未通过的验收轮次时禁止移入完成/关闭列。
- `WorkflowService` 真正执行 `ASSIGNEE` / `REPORTER` / `ROLE_ADMIN` 转换条件。
- 修复 Issue Key 生成未包含软删除记录导致的唯一键冲突。

**Frontend**:
- `IssueDetailDialog` 新增「版本与变更」「验收」页签。
- 支持版本历史、任意版本 Diff、变更申请、审批/驳回/撤回。
- 支持提交验收、查看证据和多轮验收记录。

### v2.10.0 — Configurable Workflow Engine + Security Hardening + ESLint/Prettier (2026-06-24)

Phase 2 start: configurable workflow engine replacing hardcoded 3-state kanban. Security hardening for sensitive config. Frontend tooling added.

**Backend — Workflow Engine**:
1. **Entity**: `Workflow.java` — `workflows` table (projectId, issueType, name, config JSON, isActive, isDefault)
2. **DTO**: `WorkflowDTO.java` — `WorkflowNode` (columnId/name/color/isTerminal), `WorkflowTransition` (fromColumnId/toColumnId/conditions), `WorkflowConfig` (nodes+transitions), `SaveWorkflowRequest`, `WorkflowVO`, `AvailableTransitionVO`
3. **Mapper**: `WorkflowMapper.java` — MyBatis-Plus BaseMapper
4. **Service**: `WorkflowService.java` — CRUD + state machine validation:
   - `saveWorkflow()` — create/update with config JSON serialization + node validation
   - `validateTransition(projectId, issueType, fromColumnId, toColumnId)` — checks if transition is allowed by workflow rules
   - `getAvailableTransitions(projectId, issueType, currentColumnId)` — returns valid target columns
   - `applyTemplate(projectId, issueType, templateName)` — 3 presets: Scrum (bidirectional), Kanban (forward-only), Bug (forward-only)
   - Backward compatible: no workflow defined → all transitions allowed
5. **Controller**: `WorkflowController.java` — 6 endpoints:
   - `GET /api/workflow/project/{projectId}` — list all workflows
   - `GET /api/workflow/project/{projectId}/type/{issueType}` — get active workflow for type
   - `POST /api/workflow` — create or update workflow
   - `DELETE /api/workflow/{workflowId}` — delete workflow
   - `POST /api/workflow/template` — apply preset template
   - `GET /api/workflow/transitions` — get available transitions for current state
6. **BoardService integration**: `moveIssue()` now calls `workflowService.validateTransition()` before updating issue column — invalid transitions throw `BusinessException` with descriptive message
7. **DB migration**: `V10__workflows.sql` — creates `workflows` table with unique constraint on (project_id, issue_type)
8. **MigrationRunner**: Updated to include V10 script

**Backend — Security Hardening**:
- `application.yml`: `datasource.password` changed from hardcoded `mimo123` → `${MIMO_DB_PASSWORD:}`
- `application.yml`: `datasource.username` changed from hardcoded `mimo` → `${MIMO_DB_USERNAME:mimo}`
- `application.yml`: `jwt.secret` default value removed — now `${JWT_SECRET:}` (no hardcoded fallback)
- All sensitive config now reads from environment variables, same pattern as DeepSeek API Key

**Frontend — Workflow Designer**:
1. `api/workflow.ts` — 6 API functions + TypeScript interfaces
2. `views/WorkflowDesigner.vue` — Visual workflow designer:
   - Issue type selector (STORY/TASK/BUG)
   - Template selector (Scrum/Kanban/Bug tracking)
   - Drag-and-drop board columns into workflow nodes
   - Transition rule editor (from → to + conditions: ROLE_ADMIN/ASSIGNEE/REPORTER)
   - Terminal node marker
   - Save/delete/apply template actions
3. Router: `projects/:id/workflow` route added
4. `ProjectOverview.vue`: "工作流" button added to hero actions

**Frontend — Tooling**:
1. ESLint 8 + Prettier 3 installed and configured
   - `.eslintrc.cjs` — Vue 3 + TypeScript recommended rules, Prettier integration
   - `.prettierrc` — 100 char width, single quotes, no semicolons, trailing commas
   - `.prettierignore` — dist, node_modules, assets
2. `package.json` scripts: `npm run lint` (eslint --fix), `npm run format` (prettier --write)
3. Fixed 2 ESLint errors: `no-constant-condition` in `ai.ts`, unused `index` var in `ProjectBoard.vue`

**Files created (7)**:
- Backend: `Workflow.java`, `WorkflowMapper.java`, `WorkflowDTO.java`, `WorkflowService.java`, `WorkflowController.java`, `V10__workflows.sql`
- Frontend: `workflow.ts`, `WorkflowDesigner.vue`, `.eslintrc.cjs`, `.prettierrc`, `.prettierignore`

**Files modified (6)**:
- Backend: `application.yml`, `MigrationRunner.java`, `BoardService.java`
- Frontend: `package.json`, `router/index.ts`, `ProjectOverview.vue`

### v2.11.0 — Fine-grained RBAC: User-Role-Permission Model + Button-level Access Control (2026-08-20)

Phase 2 §4.2: Replace single-string `User.role` with a three-layer RBAC model (User → Role → Permission) supporting GLOBAL/TEAM/PROJECT scoped role assignments and button-level permission codes.

**Backend — RBAC Core**:
1. **Entities**: `Permission.java`, `Role.java`, `RolePermission.java`, `UserRole.java`
2. **Mappers**: `PermissionMapper` (custom SQL joins user_roles + role_permissions to find user permissions at scope), `RoleMapper`, `RolePermissionMapper`, `UserRoleMapper`
3. **Service**: `RoleService.java` —
   - Role CRUD (system roles protected from deletion)
   - `replaceRolePermissions()` — atomic permission reassignment
   - `hasPermission(userId, code, scopeType, scopeId)` — SUPER_ADMIN bypasses all checks
   - `assignRole()` / `revokeRole()` — idempotent scoped assignment
4. **Annotation**: `@RequirePermission(value, scopeType, scopeId)` — supports SpEL for scope resolution
5. **AOP**: `PermissionAspect.java` — intercepts `@RequirePermission` annotations, SpEL evaluates scope, falls back to `RoleService.hasPermission()`
6. **Controller**: `RoleController.java` — 8 endpoints:
   - `GET /api/role` — list all roles
   - `GET /api/role/{id}` — get role detail
   - `GET /api/role/permissions` — list all 45 permission points
   - `POST /api/role` — create/update role (with `@RequirePermission("role.manage")`)
   - `DELETE /api/role/{id}` — delete non-system role
   - `POST /api/role/assign` — assign role to user with scope
   - `DELETE /api/role/assign` — revoke role
   - `GET /api/role/user/{userId}` — user's role list
   - `GET /api/role/me/permissions` — current user's permission codes (for frontend button control)
7. **DB migrations**: `V11__rbac.sql` + `V12__fix_user_role_migration.sql`
   - 4 tables: `permissions`, `roles`, `role_permissions`, `user_roles` (scoped)
   - 45 preset permission points across 8 modules (project/issue/sprint/board/report/team/system/wiki)
   - 7 preset roles: SUPER_ADMIN / PROJECT_MANAGER / PRODUCT_OWNER / DEVELOPER / TESTER / VIEWER / REPORTER
   - Role-permission mappings for all system roles
   - V12 fixes V11's migration condition (User.role stored as `ROLE_ADMIN` with prefix, not `ADMIN`)
8. **Dependency**: `spring-boot-starter-aop` added to `pom.xml`

**Frontend — RBAC Integration**:
1. `api/role.ts` — 8 typed API functions + TypeScript interfaces
2. `store/permission.ts` — Pinia store managing current user's permission codes:
   - `fetch()` pulls `GET /role/me/permissions`
   - `has(code)` / `hasAny(codes[])` — SUPER_ADMIN auto-bypasses (codes.length >= 45)
   - `reset()` on logout
3. `directives/permission.ts` — `v-permission` directive removes element if user lacks permission
4. `composables/usePermission.ts` — reactive `has()` / `hasAny()` / `isSuperAdmin`
5. `main.ts` — registers `v-permission` directive globally
6. `store/user.ts` — login triggers `permissionStore.fetch()`, logout calls `reset()`
7. `router/index.ts` — route guard supports `meta.requiresPermission`, blocks access and redirects to Dashboard
8. `views/RoleManage.vue` — two-tab page:
   - Roles tab: searchable list with avatar/description/permission count; create/edit dialog with grouped permission checkbox selector (select-all per module); delete (non-system only); permission viewer drawer
   - Permissions tab: all 45 permissions grouped by module in card grid
9. `components/layout/MainLayout.vue` — adds "角色权限" menu item under admin section

**Verification**:
- Backend compiles clean (`mvn clean compile` exit 0)
- V11 + V12 migrations executed successfully on startup
- API test: `admin` user → 45 permissions (SUPER_ADMIN), `zhangsan` user → 14 permissions (DEVELOPER)
- Frontend `vue-tsc --noEmit` exit 0, `vite build` success (RoleManage chunk 8.34 kB)

**Files created (13)**:
- Backend: `Permission.java`, `Role.java`, `RolePermission.java`, `UserRole.java`, `PermissionMapper.java`, `RoleMapper.java`, `RolePermissionMapper.java`, `UserRoleMapper.java`, `RoleService.java`, `RoleController.java`, `RequirePermission.java`, `PermissionAspect.java`, `V11__rbac.sql`, `V12__fix_user_role_migration.sql`
- Frontend: `role.ts`, `permission.ts`, `directives/permission.ts`, `usePermission.ts`, `RoleManage.vue`

**Files modified (6)**:
- Backend: `pom.xml`, `MigrationRunner.java`
- Frontend: `main.ts`, `store/user.ts`, `router/index.ts`, `MainLayout.vue`

### v2.11.1 — Multi-scope Stacked Permission: PROJECT 校验自动叠加 TEAM (2026-08-20)

补充 v2.11.0 的 scope 叠加能力，落地用户场景："测试组 a/b 在不同项目，既有组级测试权限，又有各自项目权限"。

**问题**：v2.11.0 的 `findByUserAndScope(userId, scopeId)` 在 PROJECT 校验时只匹配 `scope_id=projectId` 的 PROJECT 行，查不到 TEAM 行（TEAM 行 scope_id 是 team_id，不等于 projectId），导致测试组通用权限在项目内无法生效。

**设计确认**（与用户对齐）：
- 测试组 = Team 实体（teams 表一行），team_id 实存
- a 在项目 B 未分配 PROJECT 角色时拒绝访问
- TEAM scope 角色权限**仅对该组所属项目生效**（不会跨组）

**改造 — 三层叠加 SQL**：
- `PermissionMapper.findByUserForProject(userId, projectId)` 新方法 — LEFT JOIN projects 取 `team_id`，叠加查询：
  - GLOBAL scope 角色权限
  - TEAM scope 且 `scope_id = project.team_id`（仅本组项目生效）
  - PROJECT scope 且 `scope_id = projectId`
- `RoleService.hasPermission()` 分支：
  - `PROJECT` scope → 调用 `findByUserForProject`（三层叠加）
  - `TEAM` scope → 调用 `findByUserAndScope`（GLOBAL + TEAM）
  - `GLOBAL` scope → 调用 `findByUserAndScope(scopeId=0L)`（仅 GLOBAL）

**用户角色分配 — 后端**：
- 新增 DTO：`RoleDTO.UserRoleAssignmentVO` — 含 role 信息 + scope 信息（userRoleId/userId/scopeType/scopeId/assignedAt）
- 新增 Service：`RoleService.listUserAssignments(userId)` — 返回带 scope 的全量分配记录
- 新增端点：`GET /api/role/user/{userId}/assignments`

**前端 — RoleManage 新增"用户角色分配"Tab**：
1. 用户搜索（el-select 远程搜索，复用 `searchUsers`）
2. 已分配角色列表：展示 role + scope + scopeId（用 teamOptions/projectOptions 把 id 翻译成名称）
3. 分配新角色表单：选 role + scopeType（GLOBAL/TEAM/PROJECT 单选按钮）+ scopeId 下拉（按 scopeType 切换 teamOptions/projectOptions，GLOBAL 时隐藏）
4. 撤销按钮：调用 `revokeRole(userId, roleId, scopeType, scopeId)`，精准定位单条分配

**验证**：
- 后端 `mvn clean compile` exit 0
- 前端 `vue-tsc --noEmit` exit 0、`vite build` 成功（RoleManage chunk 增至约 12 kB）

**Files modified (4)**:
- Backend: `PermissionMapper.java`, `RoleService.java`, `RoleController.java`, `RoleDTO.java`
- Frontend: `api/role.ts`（新增 `UserRoleAssignmentVO` + `listUserAssignments`）、`views/RoleManage.vue`（新增 Tab + 函数）

### v2.13.8 — Wiki 增强：目录拖拽排序 + 版本 Diff 对比 + 图片粘贴上传 (2026-08-24)

v2.13.7 Wiki 首版的体验补强，落地完善计划 §4.3 标注的三项差距。

**一、目录拖拽排序**（[WikiService.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/WikiService.java) `movePage`，[WikiController.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/controller/WikiController.java) `PUT /api/wiki/pages/{id}/move`）：
- 参数：`targetId` + `position`（`before`/`after`/`inner`），inner 时为目标节点的子节点追加到末尾，before/after 参照兄弟节点
- 逻辑：加载新父级全部兄弟 → 从列表移除自身 → 按位置插入 → 压实 `sort_order` 0..n-1 全量落库
- **坑**：MyBatis-Plus `updateById` 默认忽略 null 字段，`parentId=null`（移回根级）不生效 → 改用 `LambdaUpdateWrapper.set()` 显式更新
- 前端：[Wiki.vue](file:///e:/桌面/Mimo/frontend/src/views/Wiki.vue) el-tree 加 `draggable` + `allow-drop` + `@node-drop`，拖拽后调用 move API 重载树

**二、版本 Diff 对比**（[utils/diff.ts](file:///e:/桌面/Mimo/frontend/src/utils/diff.ts)）：
- LCS 行级 diff 算法（自底向上 DP + 回溯），零依赖
- 版本历史抽屉新增「版本对比」弹窗：A（可选"当前内容"）→ B 两个下拉选版本，实时渲染 diff（+ 绿 / - 红 / 空行），无差异时提示

**三、图片粘贴上传**：
- 后端：`GET /api/wiki/attachments/{id}/download` 新增可选 `?token=` query 认证（`<img>` 无法携带 Authorization header），SecurityConfig 放行该路径，controller 内 `resolveUserId` 优先 header、其次解析 query token；无效 token 返回 code=401
- 前端：编辑区 textarea `@paste` 监听剪贴板图片 → 自动上传为附件 → 在光标处插入 `![文件名](/api/wiki/attachments/{id}/download?token=...)`
- 说明：token 进 URL 会被服务器日志记录，仅适合内部部署场景（团队工具可接受）

**四、验证结果**：
- move 7 项场景全 PASS（before/after/inner/移回根级/子级↔根级往返/移动到自身拒绝）
- token 下载：好 token 200 文件内容 / 无 token、假 token 均返回 `{"code":401}`（业务 code，HTTP 200 为 Result 惯例）
- 原 16 项回归全 PASS；前端 vue-tsc + vite build 通过

**Files created (1)**: `utils/diff.ts`
**Files modified (6)**: `WikiService.java`, `WikiController.java`, `SecurityConfig.java`, `api/wiki.ts`, `views/Wiki.vue`, `CLAUDE.md`

### v2.13.7 — Wiki 文档系统（项目级知识库）(2026-08-24)

项目级知识沉淀模块，对标 v3.0 路线图 §6「Wiki 知识库」的 MVP：三级层次中的两级（页面 + 子页面树形目录）+ Markdown 编辑 + 版本历史 + 全文检索 + 附件。

**一、V19 数据库迁移**（[V19__wiki_pages.sql](file:///e:/桌面/Mimo/backend/mimo-app/src/main/resources/db/migration/V19__wiki_pages.sql)）：
- `wiki_pages`：页面主表（project_id / parent_id / title / slug 保留 / content LONGTEXT / content_html 缓存位 / author_id / editor_id / version / sort_order / is_pinned / view_count），索引覆盖 project+parent 树查询与 author/updated 检索
- `wiki_versions`：版本快照表（page_id / version / title+content 快照 / editor_id / change_summary），每次编辑前将旧内容入历史
- `wiki_attachments`：附件元数据表（page_id / file_name / file_path / file_size / mime_type / uploader_id）

**二、后端**（[WikiService.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/WikiService.java)，[WikiController.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/controller/WikiController.java)，[WikiDTO.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/dto/WikiDTO.java)）：
- 树形目录 `GET /api/wiki/tree`：Mapper 原生 SQL 排除 LONGTEXT 字段轻量拉取，批量补作者名，两遍组树
- 页面 CRUD：创建自动排 sort_order；更新前保存当前版本快照 → version+1；删除递归清子页面 + 版本 + 附件
- 版本历史：列表 / 单版本详情 / 回滚（回滚本身也算一次编辑，先快照再恢复目标版本）
- 全文检索 `GET /api/wiki/search`：title + content LIKE（兼容 MySQL 5.x，后续可换 FULLTEXT）
- 附件：multipart 上传（UUID 重命名防覆盖）/ 列表 / 流式下载 / 删除（连物理文件）
- 权限：项目所属团队成员可读写删（`TeamService.isTeamMember`），系统管理员直通；未认证/非成员 401/403
- 附件存储绝对路径解析（`Paths.get(uploadDir).toAbsolutePath()`），避免 Tomcat CWD 漂移导致 FileNotFoundException

**三、前端**（[Wiki.vue](file:///e:/桌面/Mimo/frontend/src/views/Wiki.vue)，[api/wiki.ts](file:///e:/桌面/Mimo/frontend/src/api/wiki.ts)）：
- 双栏布局：左侧目录树（el-tree 全展开 + 节点 hover 新建子页/删除 + 搜索切换）+ 右侧内容区
- 查看模式：marked 渲染（复用 markdown.ts XSS 过滤）+ 元信息（版本/作者/浏览量）+ 附件列表
- 编辑模式：标题 + Markdown 正文 + 变更摘要，保存后刷新树与版本
- 版本历史 drawer：版本列表 → 预览 → 一键回滚（二次确认）
- 路由 `/projects/:id/wiki` + ProjectOverview hero「知识库」按钮（Notebook 图标）

**四、验证结果**：
- V19 三张表迁移成功；后端 `mvn compile` BUILD SUCCESS
- 16 项 API 回归全 PASS：创建/子页面/树(轻量)/详情(浏览量+1)/更新(version+1)/快照/版本详情/回滚(version=3)/搜索/未认证拒绝/级联删除/附件上传列表下载删除
- 前端 `vue-tsc --noEmit` + `vite build` 通过

**Files created (6)**: `WikiDTO.java`, `WikiService.java`, `WikiController.java`, `api/wiki.ts`, `views/Wiki.vue`
**Files modified (3)**: `router/index.ts`, `ProjectOverview.vue`, `CLAUDE.md`

### v2.13.6 — 邮件通知收尾（发送日志 + 模板化）(2026-08-21)

接 v2.13.5 Webhook 集成后，补齐邮件通知链路的可观测性和正文模板化，便于排查送达失败和统一品牌样式。

**一、V18 邮件发送日志表**（[V18__email_send_logs.sql](file:///e:/桌面/Mimo/backend/mimo-app/src/main/resources/db/migration/V18__email_send_logs.sql)）：
- `email_send_logs` 表 11 列：`user_id` / `to_email` / `account_id` / `from_email` / `subject` / `notify_type` / `related_id` / `success` / `error` / `duration_ms` / `created_at`
- 三个索引：`idx_user` / `idx_created` / `idx_success`，便于按用户、时间、结果筛选

**二、MailSenderService 结构化结果**（[MailSenderService.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/MailSenderService.java)）：
- 新增 `SendResult` 静态类（`success` / `error` / `durationMs`）
- 新增 `sendWithLog(account, toEmail, subject, htmlBody)` 返回 SendResult，原 `send` 方法保留兼容
- 失败时记录异常类型 + 消息到 `error` 字段，方便日志检索

**三、EmailTemplateService HTML 模板**（[EmailTemplateService.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/EmailTemplateService.java)）：
- `render(Notification, type, actionUrl)` 输出品牌色邮件正文
- 包含：Mimo 品牌头 / 标题 / 类型徽章（任务指派 / @提及 / 审批通知 / 评论回复 / 任务状态变更）/ 时间戳 / 内容卡片 / 查看详情按钮 / 页脚
- 不引入 Thymeleaf 等额外依赖，纯 String.format + escape，避免依赖膨胀
- 转义所有用户输入，防止邮件正文注入

**四、EmailNotificationService 落库日志**（[EmailNotificationService.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/EmailNotificationService.java)）：
- 改用 `sendWithLog` 拿到 SendResult 后调用 `writeLog` 落库
- `writeLog` 字段映射：`userId` / `toEmail` / `accountId` / `fromEmail` / `subject` / `notifyType` / `relatedId` / `success` / `error` / `durationMs`
- `buildActionUrl` 按事件类型生成跳转链接：approval → `/admin/approvals?id=`，其余 → `/issues/`
- 日志落库失败降级 warn 不抛异常，不阻塞主流程

**五、EmailSendLogController 查询端点**（[EmailSendLogController.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/controller/EmailSendLogController.java)）：
- `GET /api/email-send-logs`：分页查询，支持 userId / notifyType / success / startTime / endTime 筛选
- `GET /api/email-send-logs/stats`：统计总数 / 成功数 / 失败数 / 送达率（百分比）
- 与 AuditLogController 风格保持一致，便于运维侧排查

**六、前端 EmailSendLogs 页面**（[EmailSendLogs.vue](file:///e:/桌面/Mimo/frontend/src/views/EmailSendLogs.vue)，[router/index.ts](file:///e:/桌面/Mimo/frontend/src/router/index.ts)，[MainLayout.vue](file:///e:/桌面/Mimo/frontend/src/components/layout/MainLayout.vue)）：
- 统计卡片（总数 / 成功 / 失败 / 送达率）+ 筛选表单（用户ID / 类型 / 结果 / 时间范围）
- 表格展示收件人 / 发件人 / 主题 / 类型 / 结果 / 耗时 / 错误 / 时间
- 路由 `/admin/email-send-logs`，菜单「邮件发送日志」放在 ROLE_ADMIN 分组

**验证结果**：
- V18 迁移 ok=1 表已创建
- `GET /api/email-send-logs` 返回空列表（当前无发送记录，符合预期）
- `GET /api/email-send-logs/stats` 返回 `deliveryRate=0.0 total=0 success=0 failed=0`
- 前端 build 通过

### v2.13.5 — 第三方 Webhook 集成 (2026-08-21)

新增"事件触发外部系统回调"通道，支持钉钉/飞书/Jenkins 等 IM 机器人和 CI/CD 触发器接入。

**一、V17 Webhook 表迁移**（[V17__webhook_integrations.sql](file:///e:/桌面/Mimo/backend/mimo-app/src/main/resources/db/migration/V17__webhook_integrations.sql)）：
- `webhook_configs` 表：项目/团队级配置 + 名称 + URL + 签名密钥 + 订阅事件 + 启用开关
- `webhook_delivery_logs` 表：投递日志含 webhook_id / event_type / payload / status_code / response_body / success / duration_ms / error
- 三重索引覆盖项目/团队/启用维度查询

**二、MigrationRunner 修复注释剥离**（[MigrationRunner.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/config/MigrationRunner.java)）：
- **问题**：V17 SQL 文件以 `-- v2.13.5：...` 注释开头，原 splitStatements 后 trim 整条语句首字符是 `-`，被 `startsWith("--")` 判定为注释跳过，导致 ok=0 skipped=0 failed=0
- **修复**：用正则 `^(\\s*--[^\\n]*[\\r\\n]*)+` 剥离语句开头的所有行注释，再 trim 判空
- **验证**：重启后 V17 ok=2 skipped=0 failed=0，两张表正常创建

**三、WebhookDispatcherService 异步派发**（[WebhookDispatcherService.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/WebhookDispatcherService.java)）：
- `dispatch(eventType, projectId, teamId, payload)` 按订阅事件过滤后异步投递
- `deliverTest(hook, payload)` 测试投递入口，绕过 events 过滤直接发送
- `deliver` 方法：序列化 body → 加 X-Mimo-Signature/X-Mimo-Event Header → POST → 落库日志
- `sign` 方法用 HmacSHA256 计算签名，hex 输出供对方校验来源
- `findMatching` 过滤：enabled=1 + 项目/团队范围 + events 列表包含 eventType
- ObjectMapper 配置 JavaTimeModule + 禁用 WRITE_DATES_AS_TIMESTAMPS，支持 LocalDateTime 序列化

**四、AsyncConfig 专用线程池**（[AsyncConfig.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/config/AsyncConfig.java)）：
- `webhookTaskExecutor` Bean：core=4 / max=16 / queue=200，前缀 `webhook-`
- RejectedExecutionHandler 用 CallerRunsPolicy，避免任务丢失
- WaitForTasksToCompleteOnShutdown + 30s 等待，确保投递不丢

**五、WebhookConfigController CRUD + 测试**（[WebhookConfigController.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/controller/WebhookConfigController.java)）：
- `GET /api/webhooks` 分页列表，支持 projectId / teamId / includeDisabled 筛选
- `GET /{id}` / `POST` / `PUT /{id}` / `DELETE /{id}` 标准 CRUD
- `POST /{id}/test` 测试投递，调用 `deliverTest` 直接发到该 Webhook，绕过 events 过滤
- `GET /{id}/deliveries` 查询投递日志
- 全部用 @AuditLog 注解记录操作审计

**六、IssueController 事件触发**（[IssueController.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/controller/IssueController.java)）：
- create / update / delete 方法注入 WebhookDispatcherService
- 任务创建发 ISSUE_CREATED、更新发 ISSUE_UPDATED、删除发 ISSUE_DELETED
- projectId / teamId 从 Project 表关联查询

**七、前端 Webhooks 配置页面**（[Webhooks.vue](file:///e:/桌面/Mimo/frontend/src/views/Webhooks.vue)，[api/webhook.ts](file:///e:/桌面/Mimo/frontend/src/api/webhook.ts)，[router/index.ts](file:///e:/桌面/Mimo/frontend/src/router/index.ts)，[MainLayout.vue](file:///e:/桌面/Mimo/frontend/src/components/layout/MainLayout.vue)）：
- 列表页：名称 / URL / 范围标签 / 事件订阅标签 / 启用状态 / 操作
- 创建/编辑弹窗：名称 / URL / 签名密钥 / 订阅事件多选 / 生效范围（全局/项目）/ 项目选择 / 启用开关
- 投递日志弹窗：事件类型 / 结果标签 / HTTP / 耗时 / 错误 / 时间，点查看详情看 payload + 响应体
- 测试投递按钮 + loading 状态 + 结果 toast 提示
- 路由 `/admin/webhooks`，菜单「Webhook 集成」放在 ROLE_ADMIN 分组

**验证结果**：
- mock HTTP server 跑在 9999 端口接收测试投递，返回 `{"ok":true}`
- `POST /api/webhooks/1/test` 返回 `success=1 statusCode=200 responseBody={"ok":true}`
- 创建任务触发 ISSUE_CREATED 事件，mock server 收到完整 Issue 数据 JSON
- 错误场景：连不上 9999 时记录 `I/O error on POST... Connection refused`，success=0 落库

### v2.13.4 — 操作审计日志 + 数据导入导出 (2026-08-21)

补齐运维侧可观测性和数据迁移通道：操作审计日志 AOP 切面 + 任务数据 Excel/CSV/JSON 导入导出。

**一、V16 审计日志扩展字段**（[V16__audit_log_extension.sql](file:///e:/桌面/Mimo/backend/mimo-app/src/main/resources/db/migration/V16__audit_log_extension.sql)）：
- `activity_logs` 表新增 ip_address / user_agent / diff_json / request_id 四列
- `target_id` 字段改为 NULL（部分操作无明确对象 ID）

**二、AuditLog 注解 + AOP 切面**（[AuditLog.java](file:///e:/桌面/Mimo/backend/mimo-common/src/main/java/com/mimo/common/AuditLog.java)，[AuditLogAspect.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/config/AuditLogAspect.java)）：
- `@AuditLog(targetType=, targetId=, action=, detail=)` 注解方法自动记录
- AOP 切面 SpEL 解析表达式取参数值，自动落库到 activity_logs
- RequestContextHolder 取 IP / User-Agent，RequestId 关联同一请求的操作链

**三、AuditLogController 查询端点**（[AuditLogController.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/controller/AuditLogController.java)）：
- `GET /api/audit-logs` 分页 + 多条件筛选（userId / targetType / action / targetId / requestId / 时间范围）
- `GET /api/audit-logs/target?targetType=&targetId=` 按对象查历史动态

**四、DataPortController 数据导入导出**（[DataPortController.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/controller/DataPortController.java)）：
- `GET /api/data-port/export/issues?projectId=&format=excel|csv|json` 导出任务数据
- `POST /api/data-port/import/issues` Excel/CSV 批量导入任务，自动校验字段、跳过错误行
- `GET /api/data-port/template` 下载导入模板
- CSV 处理：UTF-8 BOM 检测并移除，避免表头识别失败

**五、前端 AuditLogs.vue + ProjectOverview 导入导出**（[AuditLogs.vue](file:///e:/桌面/Mimo/frontend/src/views/AuditLogs.vue)，[ProjectOverview.vue](file:///e:/桌面/Mimo/frontend/src/views/ProjectOverview.vue)）：
- 审计日志查看页：筛选表单 + 表格 + CSV 导出按钮
- ProjectOverview 顶部新增"导入"和"导出"按钮，弹出操作弹窗
- 三种格式下拉选择，导出直接触发文件下载

### v2.13.3 — 邮件通知通道 + MigrationRunner 连接泄漏修复 (2026-08-21)

接 v2.13.2 邮箱收件箱稳定后，新增"事件触发邮件通知"通道，并修复 MigrationRunner 的 HikariPool 连接泄漏问题。

**一、MigrationRunner 自动扫描 + 连接泄漏修复**（[MigrationRunner.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/config/MigrationRunner.java)）：
- **现象**：新增 V15 迁移后启动，`/api/email/accounts` 报 500，login 也报 500，HikariPool-1 Connection 超时 30s
- **根因**：MigrationRunner 原实现用 `dataSource.getConnection()` 但没用 try-with-resources，每个迁移脚本拿一个连接后没归还，连续 13 个迁移把池子占满（默认 maximum-pool-size=10），导致后续业务请求超时
- **修复一**：硬编码列表改为 `PathMatchingResourcePatternResolver` 自动扫描 `classpath:db/migration/V*.sql`，按字典序执行，避免以后再追加
- **修复二**：try-with-resources 包裹 `Connection conn`，每个脚本用完立即归还连接池
- **兼容性**：IF NOT EXISTS / Duplicate 类的重跑错误继续被识别为"已执行过"跳过

**二、V15 数据库迁移**（[V15__email_notification.sql](file:///e:/桌面/Mimo/backend/mimo-app/src/main/resources/db/migration/V15__email_notification.sql)）：
- `user_email_accounts` 表新增 4 列：
  - `smtp_host VARCHAR(200)`：SMTP 服务器主机，NULL 时按 imap_host 推断（imap.x → smtp.x）
  - `smtp_port INT`：SMTP 端口，NULL 时默认 465（SSL）
  - `notify_types VARCHAR(200) DEFAULT 'assignment,mention,approval'`：触发邮件通知的事件类型（逗号分隔）
  - `notify_enabled TINYINT(1) DEFAULT 0`：是否启用邮件通知，0 关闭 1 启用

**三、MailSenderService SMTP 发送**（[MailSenderService.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/MailSenderService.java)）：
- `send(UserEmailAccount, toEmail, subject, htmlBody)` 用用户绑定的邮箱账户发送邮件
- SMTP 配置：使用 `smtps` 协议，SSL 启用，host/port 从账户取或按 IMAP 推断
- 密码复用 `EmailCryptoUtil.decrypt(imapPasswordEnc)` 解密，IMAP/SMTP 共用授权码
- 发件人显示名 "Mimo 项目协作"，正文格式 `text/html; charset=UTF-8`
- 失败降级返回 false，不抛异常，由上层通知派发处理

**四、EmailNotificationService 异步派发**（[EmailNotificationService.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/EmailNotificationService.java)）：
- `@Async dispatch(recipientUserId, type, Notification)` 异步派发邮件通知
- 流程：取收件人 `User.email` → 取该用户所有"启用了该 type"的邮箱账户 → 依次发送
- 用户偏好过滤：`EmailAccountService.listNotifyEnabled(userId, type)` 按 `notify_types` 字段匹配
- 失败降级：单封失败不影响其他账户；整体异常不影响站内通知（NotificationService 包了 try-catch Throwable）

**五、NotificationService 触发点接入**（[NotificationService.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/NotificationService.java)）：
- `create(Notification)` 方法落库后异步派发邮件通知
- `mapEmailType(Notification)` 映射通知到邮件偏好类型：
  - `relatedType=APPROVAL_REQUEST` → `approval`
  - `type=ASSIGNED` → `assignment`
  - `type=STATUS_CHANGED` + content 含"评论" → `comment`
  - `type=STATUS_CHANGED` + 其他 → `issue_status`
  - 其余返回 null（不触发邮件）

**六、EmailController 新增端点**（[EmailController.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/controller/EmailController.java)）：
- `PUT /api/email/accounts/{id}/notification-settings`：更新通知偏好（enabled/types/smtpHost/smtpPort，字段都可选）
- `POST /api/email/accounts/{id}/test-notification`：用该账户 SMTP 给本人发测试邮件，不依赖偏好开关

**七、@EnableAsync 启用异步**（[MimoApplication.java](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/MimoApplication.java)）：
- 添加 `@EnableAsync` 注解，启用 Spring 异步任务支持，让 `@Async` 注解生效

**八、前端 EmailAccounts 通知偏好弹窗**（[EmailAccounts.vue](file:///e:/桌面/Mimo/frontend/src/views/EmailAccounts.vue)，[email.ts](file:///e:/桌面/Mimo/frontend/src/api/email.ts)）：
- 表格新增"邮件通知"列，显示已开启/关闭状态标签
- 操作列新增"通知偏好"按钮，打开偏好设置弹窗
- 弹窗包含：启用开关、5 个触发事件 checkbox、SMTP 主机/端口输入、发送测试邮件按钮
- `updateNotifySettings` / `sendTestNotification` 两个 API 方法，单独设置 30s 超时

**九、验证结果**：
- 后端编译通过，V15 迁移成功执行
- `/api/email/accounts` 接口返回新字段：notifyEnabled、notifyTypes、smtpHost、smtpPort
- `PUT /notification-settings` 更新偏好返回 200，新字段正确回填
- `POST /test-notification` 测试邮件发送返回 200（admin 用户的 email 字段是测试假邮箱，实际收不到但说明 SMTP 链路通）

### v2.13.2 — 收件箱拉取链路三大 Bug 修复 (2026-08-21)

紧接 v2.13.1 之后，用户反馈"报错啊打不开啊"与"拉取收件箱失败"两个问题，深度排查后修复三个独立 Bug。

**一、JavaMail API 误用导致 NegativeArraySizeException（错误码 -120/-150/-154）**（[MailReceiverService.java#L55-L84](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/MailReceiverService.java#L55-L84)）：
- **现象**：所有 listInbox 调用都抛 `java.lang.NegativeArraySizeException`，错误消息就是 `-120`/`-150`/`-154` 这种负数（与 limit 取值有关，limit=20 → -120，limit=11 → -150，limit=3 → -154）
- **根因**：`Folder.getMessages(int start, int end)` 的第二个参数是**结束序号（含）**，不是数量。之前传了数量 `count`，导致数组大小 `count - start + 1` 变负数
- **修复**：改为 `inbox.getMessages(start, total)`，传结束序号
- **教训**：不要被错误消息中的"邮箱连接失败：-120"误导，看起来像 QQ 邮箱的协议错误码，其实是 Java 负数组大小异常的消息字符串
- **调试过程**：开启 JavaMail 协议调试（`session.setDebug(true)` + `setDebugOut(System.err)`）后看到 SELECT/CAPABILITY/ID 全部成功，问题必在客户端代码，最终定位到 getMessages 参数

**二、收件箱列表超时（18s 超过前端 15s 超时）**（[MailReceiverService.java#L68-L73](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/MailReceiverService.java#L68-L73)，[#L278](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/MailReceiverService.java#L278)）：
- **现象**：limit=5 仅 1s，limit=20 耗时 18.45s，超过前端 15s 超时
- **根因**：`toSummary` 调用 `extractSnippet(m, 200)` 给每封邮件拉取 text/plain 正文做预览，20 封邮件 = 20 次 FETCH BODY 请求，每次都有网络往返
- **修复**：
  - listInbox 用 `FetchProfile` 批量预取 ENVELOPE + FLAGS + SIZE，一次 FETCH 拉所有元数据
  - `toSummary` 不再调 `extractSnippet`，snippet 字段留空字符串
  - 注释明确：如需正文预览，调用 `getMailDetail` 拿单封详情（按需懒加载）
- **效果**：limit=20 耗时从 18.45s → 1.25s，提升约 15 倍
- **前端配套**：[email.ts#L75-L78](file:///e:/桌面/Mimo/frontend/src/api/email.ts#L75-L78) `getInbox` 单独设置 30s 超时做兜底

**三、预设自动填充下拉无数据 + 浏览器侧 403**（[EmailAccounts.vue#L149-L157](file:///e:/桌面/Mimo/frontend/src/views/EmailAccounts.vue#L149-L157)，[#L173-L184](file:///e:/桌面/Mimo/frontend/src/views/EmailAccounts.vue#L173-L184)）：
- **现象 A**：邮箱账户页"绑定新邮箱"弹窗的"选择预设自动填充"下拉框无数据
- **根因 A**：`loadPresets` 用 `catch {}` 静默吞错，且只在 `onMounted` 调一次。若当时后端未启动或 token 未就绪，presets 一直空，后续打开弹窗也不会重拉
- **修复 A**：catch 改为 `console.warn` 暴露错误；`openBind` 里检测 presets 为空时自动补拉一次
- **现象 B**：前端请求返回 403，但 PowerShell 直连同 token 返回 200
- **根因 B**：浏览器 localStorage 里存的旧 token 与后端新 JWT_SECRET 不匹配（后端重启过换过密钥），jwt filter 解析失败返回 403
- **修复 B**：用户清掉 localStorage 的 token 重新登录即可（非代码问题）

**四、IMAP ID 命令（RFC 2971）支持**（[MailReceiverService.java#L146-L171](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/MailReceiverService.java#L146-L171)）：
- QQ/163 等邮箱要求客户端登录后立即发送 IMAP ID 命令报告身份
- 不发 ID 命令可能触发"Unsafe Login"限制，导致后续 FETCH/EXAMINE 被拒
- 新增 `sendImapId(store)` 私有方法，connect 后立即调用 `IMAPStore.id(Map)`
- 客户端身份字段：name=Mimo, version=1.0.0, vendor=MimoProject, support-email=noreply@mimo.local
- 服务器不支持 ID 命令或非 IMAPStore 时静默跳过，不影响主流程
- `EmailController.deepDebug` 端点也同步加上 ID 命令发送逻辑

**五、调试日志增强**（[MailReceiverService.java#L150-L153](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/MailReceiverService.java#L150-L153)）：
- `runImap` 的 catch 块把异常类名也打印出来：`type={} err={}`，方便区分协议错误、API 误用、网络异常
- listInbox 的 toSummary 失败不再拖垮整个收件箱：单封解析失败用占位 summary 替代，其他邮件继续返回

**六、涉及文件**：
- 后端修改：`MailReceiverService.java`、`EmailController.java`
- 前端修改：`EmailAccounts.vue`、`api/email.ts`

### v2.13.1 — 邮箱错误友好化 + 测试连接 + 诊断端点 (2026-08-21)

针对 QQ 邮箱返回 `-120` 错误码（用户已开 IMAP 仍失败）的排障需求，对邮箱模块做体验升级。

**一、底层异常 → 可操作中文提示**（[MailReceiverService.java#L118-L191](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service/MailReceiverService.java#L118-L191)）：
- 原 catch 块把 `e.getMessage()` 直接透传，QQ 服务器返回的 `-120`（只 3 个字符）让用户一脸懵
- 新增 `buildFriendlyError(acc, e)` 方法，按**异常类型 + 关键字 + 错误码**三重识别：
  - `AuthenticationFailedException` 类型 → 判定为认证失败
  - 错误码 `-120` 直接作为 QQ 邮箱登录失败强信号
  - 按 `host`/`email` 区分 QQ/163/126/Gmail/Outlook，给出针对性操作指引 + 官方帮助链接
  - 网络类（Unknown host / Connection refused / connect timed out）→ 提示检查主机端口和网络
  - SSL 类 → 提示端口 993 + SSL
- 兜底仍返回原始 msg，避免漏判

**二、测试连接端点**（[EmailController.java#L46-L84](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/controller/EmailController.java#L46-L84)）：
- 新增 `POST /api/email/accounts/test`
- 绑定前先验证 IMAP 凭据是否有效，不保存到数据库
- 重构 `MailReceiverService.runImap`：原来内部 `emailCryptoUtil.decrypt` 解密，现改为接收外部传入明文密码，测试连接直接用明文，绕开加解密
- 新增 `testConnection(account, plainPassword)` 方法：只打开 INBOX 读 count，不拉邮件
- 前端 [EmailAccounts.vue](file:///e:/桌面/Mimo/frontend/src/views/EmailAccounts.vue) 绑定弹窗底部新增「测试连接」按钮（与「绑定」并列）

**三、诊断端点**（[EmailController.java#L36-L50](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/controller/EmailController.java#L36-L50)）：
- 新增 `GET /api/email/accounts/{id}/debug`
- 返回解密后的密码长度 + 前 2 位 + 末 2 位（脱敏）
- 用于排查"测试通过但拉取失败"这类加解密链路问题
- `EmailAccountService` 新增 `decryptPassword(acc)` public 方法供 controller 调用
- 前端表格「操作」列新增「诊断」按钮（黄色文字按钮）

**四、典型 -120 排障路径**（QQ 邮箱登录失败）：
1. IMAP 用户名必须是**完整邮箱地址**（`xxx@qq.com`），不是 QQ 号
2. 密码必须是 **16 位授权码**，不是 QQ 登录密码
3. 授权码失效 → 重新生成新的
4. 频率限制 → 短时间内多次 IMAP 登录会触发 -120，等 10-15 分钟自动解除
5. 账户异常 → 去 QQ 邮箱网页版做安全验证
6. 用「测试连接」按钮预先验证凭据；用「诊断」按钮验证加解密链路

**五、涉及文件**：
- 后端修改：`MailReceiverService.java`、`EmailAccountService.java`、`EmailController.java`
- 前端修改：`EmailAccounts.vue`、`api/email.ts`

### v2.13.0 — 公告模块 + 真实邮箱绑定与收件箱 (2026-08-21)

新增「公告」和「邮箱」两大功能域，左侧导航新增对应入口。

**一、公告模块（Announcements）**：
- 数据库：V13 `announcements` 表（id / title / content Markdown / pinned / created_by / 时间戳 / 逻辑删除）
- 后端：
  - `entity/Announcement.java` + `mapper/AnnouncementMapper.java`（MyBatis-Plus BaseMapper）
  - `dto/AnnouncementDTO.java`：CreateRequest / UpdateRequest / VO
  - `service/AnnouncementService.java`：发布/编辑/删除/分页列表/详情，创建时自动填充 createdBy
  - `controller/AnnouncementController.java`：5 个端点
    - `GET  /api/announcements?page=&size=` 分页列表（按 pinned DESC + createdAt DESC）
    - `GET  /api/announcements/{id}` 详情
    - `POST /api/announcements` 新建（仅 ROLE_ADMIN）
    - `PUT  /api/announcements/{id}` 编辑（仅 ROLE_ADMIN）
    - `DELETE /api/announcements/{id}` 删除（仅 ROLE_ADMIN）
  - 管理员权限校验：从 `Authentication.getAuthorities()` 提取 ROLE_ADMIN
- 前端：
  - `api/announcement.ts`：5 个接口 + AnnouncementVO 类型
  - `views/Announcements.vue`：公告列表（卡片样式）+ 发布/编辑弹窗 + Markdown 详情弹窗
  - 简易 Markdown 渲染：标题 / 列表 / 引用 / 粗体 / 行内 code
  - 管理员可见「发布/编辑/删除」按钮，普通用户只读

**二、邮箱绑定 + 收件箱（Email Bind & Inbox via IMAP）**：
- 数据库：V14 `user_email_accounts` 表（user_id / email_address / imap_host / imap_port / imap_username / **imap_password_enc 加密存储** / is_default / last_synced_at）
- 后端：
  - `entity/UserEmailAccount.java` + `mapper/UserEmailAccountMapper.java`
  - `util/EmailCryptoUtil.java`：**AES-GCM 加解密**，IV 12 字节 + TAG 128 bit，密文格式 base64(iv || ciphertext+tag)，密钥取自 `${email.encryption-key}` 配置项（默认开发密钥，生产环境必须覆盖）
  - `dto/EmailAccountDTO.java`：BindRequest / AccountVO / PresetVO
  - `dto/MailDTO.java`：MailSummaryVO / MailDetailVO / InboxVO
  - `service/EmailAccountService.java`：绑定（唯一性校验 + 加密存储 + 首个账户自动默认）/ 解绑 / 列表 / 取默认账户 / 5 个内置 IMAP 预设（QQ/163/Gmail/Outlook/126）
  - `service/MailReceiverService.java`：基于 `com.sun.mail:jakarta.mail` 的 IMAP 收件箱拉取
    - `listInbox(account, limit)`：INBOX 最后 N 封按时间倒序
    - `fetchDetail(account, seq)`：单封详情，提取 text/plain + text/html 双体
    - 递归 walkParts 解析 Multipart
    - 连接超时 10s，读取超时 15s，SSL trust 全部
  - `controller/EmailController.java`：6 个端点
    - `GET    /api/email/presets` 常见邮箱 IMAP 预设
    - `GET    /api/email/accounts` 已绑定账户列表
    - `POST   /api/email/accounts` 绑定新邮箱
    - `DELETE /api/email/accounts/{id}` 解绑
    - `GET    /api/email/inbox?accountId=&limit=` 收件箱（accountId 省略走默认账户）
    - `GET    /api/email/accounts/{accountId}/messages/{seq}` 邮件详情
- 前端：
  - `api/email.ts`：6 个接口 + 全部 TS 类型
  - `views/EmailAccounts.vue`：邮箱绑定页
    - 已绑定账户表（邮箱/IMAP/默认/最近同步/操作）
    - 预设表（5 个常见邮箱 IMAP 配置参考）
    - 绑定弹窗：快速选择预设自动填 IMAP 主机/端口
  - `views/EmailInbox.vue`：收件箱双栏布局
    - 左侧邮件列表（未读高亮 + 主题/发件人/时间/摘要）
    - 右侧邮件详情（textBody 优先，否则渲染 htmlBody，含简易 XSS 过滤：去 script/iframe/object/embed/on* 事件）
    - 多账户切换 / 数量限制 / 一键刷新
  - 路由：`/announcements`、`/email/inbox`、`/email/accounts`

**三、MainLayout 左侧导航新增**：
- 「公告」入口（BellFilled 图标）→ /announcements
- 「邮箱」子菜单（Message 图标）展开为：
  - 「收件箱」（Inbox 图标）→ /email/inbox
  - 「邮箱绑定」（Connection 图标）→ /email/accounts

**四、构建链调整**：
- `mimo-app/pom.xml` 新增 `spring-boot-starter-mail` 依赖
- `config/MigrationRunner.java` 列表新增 V13 / V14 两个迁移脚本

**五、安全考量**：
- IMAP 密码**绝不明文存储**，AES-GCM 加密 + base64 入库，加密密钥取自配置项（生产环境必须覆盖）
- 解密只在 `MailReceiverService` 内部进行，返回给前端的接口不暴露密码
- 公告发布/编辑/删除仅 ROLE_ADMIN 可调用，普通用户只读
- 邮箱账户的操作（解绑/拉收件箱/看详情）严格校验 `userId` 归属，跨用户操作直接 403
- 前端 HTML 邮件正文做了基础 XSS 过滤（script/iframe/object/embed/事件属性全部移除）

**六、涉及文件**：
- 后端新增 12 个文件 + 修改 2 个（MigrationRunner / mimo-app pom.xml）+ 2 个 SQL 迁移
- 前端新增 5 个文件（announcement.ts / email.ts / Announcements.vue / EmailAccounts.vue / EmailInbox.vue）+ 修改 2 个（MainLayout.vue / router/index.ts）

### v2.12.1 — 阶段 4 (mimo-project) 调研结论与决策 (2026-08-21)

阶段 4 调研抽取 `mimo-project` 子模块（Project/Issue/Board/Sprint/Approval/Attachment/Comment/WorkLog/Workflow/Gantt/ActivityLog 等共 33 个文件）。

**结论**：暂缓阶段 4，保持当前 mimo-common + mimo-system + mimo-app 三模块架构。

**关键阻塞 — 循环依赖**（Grep [mimo-app/src/main/java/com/mimo/service](file:///e:/桌面/Mimo/backend/mimo-app/src/main/java/com/mimo/service) 发现）：
- `ApprovalService` → `NotificationService` (mimo-app)
- `BoardService` → `NotificationService`, `WebSocketService` (mimo-app)
- `IssueService` → `NotificationService`, `WebSocketService` (mimo-app)
- `CommentService` → `NotificationService`, `WebSocketService` (mimo-app)
- `WorkLogService` → `TeamService` (mimo-app)

直接抽 mimo-project 会形成 mimo-project ↔ mimo-app 循环依赖，Maven 不允许。

**三个候选方案**：
- 方案 A：同时抽 mimo-infra（Notification/WebSocket/Email）模块，链路 mimo-common ← mimo-system ← mimo-infra ← mimo-project ← mimo-app。彻底解耦，工作量翻倍。
- 方案 B：Spring 事件机制，IssueService 发 `IssueCreatedEvent`，mimo-app 监听后调 NotificationService。无需新模块，但要改造 4 个 service。
- **方案 C（采纳）**：暂缓阶段 4。前三阶段是纯下沉边界清晰；project 域与 Notification/WebSocket 在业务上强耦合，强行拆开偏离"代码组织清晰化"初衷。当前三模块架构已足够支撑后续扩展。未来如需拆分（例如 project 单独发版），再做方案 A 或 B。

### v2.12.0 — Maven Multi-Module Refactor Phase 1-3 (2026-08-20)

将单模块 `mimo-backend` 拆分为多 Maven 模块，先沉淀**基础层 + RBAC 子系统**两块独立 jar，业务模块（mimo-project 等）下次继续抽取。

**模块拓扑**：
```
mimo-backend (parent pom)
  ├── mimo-common   ← 基础类库（异常/Result/注解/分页 DTO），零业务依赖
  ├── mimo-system   ← RBAC 子系统，依赖 mimo-common
  └── mimo-app      ← 启动器 + 业务实现（暂含 Project/Issue/Board/Sprint/Chat/Calendar/Notification/Approval/Dashboard/Report 等），依赖 mimo-common + mimo-system
```

**阶段 1 — 父 pom + mimo-app 子模块**：
- `backend/pom.xml` 改为 `<packaging>pom</packaging>`，`<modules>` 声明子模块
- `properties` 提升到父 pom：`jjwt.version=0.11.5`、`mybatis-plus.version=3.5.3.1`、`knife4j.version=4.1.0`、`java.version=17`
- `pluginManagement` 集中管理 `maven-compiler-plugin`（source/target=17）
- 创建 `backend/mimo-app/pom.xml`：继承父 pom，打包 jar，`spring-boot-maven-plugin` 指定 `mainClass=com.mimo.MimoApplication`
- 原 `backend/src` 整体迁移至 `backend/mimo-app/src`（零代码改动）

**阶段 2 — mimo-common 抽取（6 个基础类）**：
- `common/BusinessException.java`、`common/Result.java`、`common/ResultCode.java`、`common/RequirePermission.java`
- `dto/common/IdRequest.java`、`dto/common/PageRequest.java`
- 依赖：`lombok` + `spring-boot-starter-validation`（IdRequest 用 `@NotNull`）
- 不含 Spring Web / Security / AOP（保持轻量基础库特性）
- 父 pom `dependencyManagement` 声明 `mimo-common` 版本，`mimo-app` 直接引用

**阶段 3 — mimo-system 抽取（RBAC 子系统，12 个文件）**：
- `entity/`: `Permission`、`Role`、`RolePermission`、`UserRole`
- `mapper/`: `PermissionMapper`、`RoleMapper`、`RolePermissionMapper`、`UserRoleMapper`
- `service/RoleService`、`controller/RoleController`、`dto/RoleDTO`
- `config/PermissionAspect`（@Aspect，依赖 `mimo-common` 的 `RequirePermission` + `BusinessException`）
- 依赖：`mimo-common` + `spring-boot-starter-web` + `spring-boot-starter-security` + `spring-boot-starter-aop` + `mybatis-plus-boot-starter` + `lombok`
- 故意未搬 User/Team/UserLevel/ApprovalRequest：避免与 Project 业务域形成循环依赖（ApprovalService 依赖 ProjectService），待 mimo-project 阶段统一处理

**GlobalExceptionHandler 处理**：
- 留在 `mimo-app`（`@RestControllerAdvice(basePackages = "com.mimo.controller")` + 含 SSE 端点特殊逻辑），与 `com.mimo.controller` 包结构耦合
- 若 mimo-system 也需要全局异常处理，后续单独抽 `mimo-system` 模块的 `@RestControllerAdvice`

**Maven 构建链**：
- `cd backend && mvn clean install -q` → 三模块全部编译 + 安装本地仓库 exit 0
- `mimo-common` 先 install → `mimo-system` 解析依赖 → `mimo-app` 解析依赖 → `mimo-app` 打包
- IDEA 打开 backend/pom.xml 可识别多模块结构，自动按模块组织 Project 视图

**Files created/modified**：
- Created: `backend/mimo-app/pom.xml`、`backend/mimo-common/pom.xml`、`backend/mimo-system/pom.xml`
- Modified: `backend/pom.xml`（packaging=pom + modules + dependencyManagement）
- File moves: 6 个 common 类 → `mimo-common/`；12 个 RBAC 类 → `mimo-system/`；其余业务代码 → `mimo-app/src`

### v2.8.0 — AI Copilot Integration: DeepSeek Streaming Chat + Smart Issue Creator + Task Splitter (2026-06-16)

Major AI feature upgrade from 2 thin endpoints to a full AI Copilot system.

**Backend — New AI Module (`com.mimo.ai`)**:
1. **AiProvider** (interface) — Abstracts LLM provider, defines `chatJson()` and `chatStream(callback)` contracts
2. **DeepSeekProvider** — SSE streaming implementation using Java 11 `HttpClient`, calls `https://api.deepseek.com/chat/completions`
3. **AiService** — Orchestration layer with usage quota tracking; `chatStreamWithQuota()` wraps provider call
4. **AiController** — 7 endpoints:
   - `POST /api/ai/chat/stream` (SSE) — 流式对话，body 传 `message` / `systemPrompt`（POST 是为了避开 URL 长度限制）
   - `POST /api/ai/polish` — 润色描述文本
   - `POST /api/ai/priority` — 推荐任务优先级
   - `POST /api/ai/parse-issue` — 自然语言解析为结构化任务
   - `POST /api/ai/suggest-tasks` — Story拆分子任务建议
   - `POST /api/ai/estimate-story-points` — AI估算故事点
   - `GET /api/ai/usage` — 查询AI使用量配额

**Frontend — New Components**:
5. **AiChatPanel.vue** — 全局AI助手悬浮窗（右下角），SSE流式输出，Markdown渲染，支持DeepSeek模型选择
6. **AiIssueCreator.vue** — 看板页AI对话式创建任务入口，自然语言→结构化Issue
7. **AiTaskSplitter.vue** — 任务详情页Story拆分面板，AI建议子任务列表

**Frontend — API & Config**:
8. **ai.ts** — 完整重写：移除双重`/api`前缀(修复404)，新增6个接口函数+fetch SSE实现
9. **vite.config.ts** — 添加SSE代理配置：禁用压缩、超时60秒、noBuffering
10. **MainLayout.vue** — 集成AiChatPanel全局悬浮窗入口

**ProjectBoard.vue 全面修复 (40+处)**:
11. 中文乱码修复：注释、标签文本、状态标签等全部恢复为正确中文
12. SCSS样式修复：括号不匹配、选择器嵌套错误、孤立CSS代码块整合
13. 语法修复：模板标签未闭合、函数名拼写错误(`han]leBoardSync`→`handleBoardSync`)
14. IssueCard.vue从git commit恢复（模板和脚本完全丢失）

**Other Fixes**:
15. application.yml添加`deepseek.api-key`配置项
16. TeamController移除`@PreAuthorize("hasRole('ROLE_ADMIN')")`的ROLE_重复前缀bug

**Environment Variables Required**:
```bash
DEEPSEEK_API_KEY=sk-xxxxx  # DeepSeek API密钥
```

**Files changed (17 files, +2170/-181)**:
- Backend: `ai/` package (5 new files), AiController.java, TeamController.java, application.yml
- Frontend: ai.ts, AiChatPanel.vue, AiIssueCreator.vue, AiTaskSplitter.vue, MainLayout.vue, ProjectBoard.vue, IssueCard.vue, vite.config.ts, IssueDetailDialog.vue

### v2.7.3 — Code Quality Hardening: N+1 Fix, Type Safety, Configurable Params + XSS Protection (2026-06-15)

Comprehensive code quality audit and fix across 16 Controllers, 15 Services, all frontend views/APIs, and database schema.

**P0 — Critical Fixes (5/5)**:
1. **Exception Swallowing**: 15+ locations in IssueService(9), ApprovalService(2), BoardService(1), CommentService(1), AttachmentService(1), AiController(1) where exceptions were silently caught — added `log.error` at minimum; critical paths now throw or notify frontend
2. **N+1 Query Storm**: `IssueService.toVO()` made 6 independent DB queries per issue (column/user/labels/parent/children); `TeamService.listMembers()` queried user names one-by-one; same pattern in ApprovalService/ReportService. Fixed with `BatchContext` utility class + `selectBatchIds()` batch preloading — 30 cards = ~180 queries → ~6 queries
3. **AiController parseSimpleJson() Fragile**: Hand-written JSON parser failed on commas/colons/nesting. Replaced with Jackson `ObjectMapper.readValue()`
4. **Unsafe (Long) auth.getPrincipal() Cast**: 6 controllers used unsafe cast that would throw ClassCastException if principal type changed. Unified to `getLongPrincipal()` helper with `instanceof Number` check across DashboardController, ProjectController, TeamController(10 places), UserController(3 places)
5. **init.sql Missing 3 Tables**: `chat_messages`, `approval_requests`, `user_levels` only existed in migration scripts — new deployments running init.sql directly got 500 errors. Synced migrations into init.sql

**P1 — Important Fixes (7/7)**:
6. **Missing Frontend API Functions**: Added `dashboard.ts` (GET /api/dashboard); sprint.ts gained snapshot/complete-migration/addToSprint; user-level.ts gained getById
7. **Frontend API Dead Code Audit**: Reviewed 15 "unused" functions — all kept as valid backend endpoints awaiting UI integration
8. **NotificationService SQL Injection Risk**: `.last("LIMIT " + limit)` replaced with MyBatis-Plus `Page<Notification>` pagination
9. **Hardcoded Sprint Params**: Default days(14) and quick-create tasks(5) → `@Value("${sprint.default-days:14}")` / `${sprint.quickCreate-tasks:5}`
10. **Hardcoded Approval Expiry**: 7-day timeout → `@Value("${approval.expire-days:7}")`
11. **Hardcoded Chat Recall Window**: 2-minute limit → `@Value("${chat.recall-minutes:2}")`
12. **Comment Deletion No UI Entry**: Added `deleteComment()` API + delete button in CommentSection.vue with confirmation dialog

**P2 — Experience Optimizations (6/6)**:
13. Online count label corrected ("X 位成员" instead of "X 人在线" — real online tracking needs WS connection counting)
14. `window.location.href` → `router.push('/teams')` for team leave action
15. Dashboard quick actions fixed duplicate routes → `/projects/board`, `/projects/sprint`, `/reports`
16. Kanban column names hardcoded Chinese → `@Value("${board.default-columns:...}")` configurable
17. XSS protection strengthened: `renderMention()` now escapes HTML before @highlighting; `sanitize()` adds embed/javascript:/data: protocol filtering
18. Chat recall window already covered by P1-11 config

**New Configurable Parameters** (in `application.yml`):
```yaml
sprint:
  default-days: 14
  quick-create-tasks: 5
approval:
  expire-days: 7
chat:
  recall-minutes: 2
board:
  default-columns: "待办|#909399,进行中|#409EFF,已完成|#67C23A"
```

**Files modified (25+)**:
- Backend: AiController, IssueService, TeamService, ApprovalService, NotificationService, SprintService, ApprovalController, ChatService, ProjectService, init.sql, BatchContext.java (new)
- Frontend: api/dashboard.ts (new), api/sprint.ts, api/user-level.ts, api/comment.ts, TeamDetail.vue, Dashboard.vue, CommentSection.vue, markdown.ts
- Docs: All four docs synchronized

### v2.7.2 — Approval Notification Feedback + Auto-Degrade Fallback + Full User Level Display (2026-06-14)

Three bug fixes and one new feature to improve approval workflow UX.

**Fix 1 — Team Detail Project 500 Error (Auto-Degrade)**:
- Root cause: `TeamDetail.vue` `handleCreateProject()` / `handleDeleteProject()` had no error handling for backend 403/500 responses — non-admins saw raw "服务器错误"
- Fix: Three-layer defense:
  - Layer 1: Non-admins directly call `createApproval()` (skip backend API)
  - Layer 2: Admins call API, but if backend returns **403 or 500**, auto-degrade to approval request
  - Layer 3: Approval request failure shows friendly message instead of generic 500 toast
- Same fix applied to `ProjectList.vue` handleDelete()

**Fix 2 — Approval Result Notification**:
- Backend: `ApprovalService.approve()` / `reject()` now calls `sendApprovalNotification()` to write notification to DB
- New notification types: `APPROVAL_APPROVED` (green), `APPROVAL_REJECTED` (orange with reason)
- Frontend: `MainLayout.vue` `checkApprovalNotifications()` on mount → fetches notifications → shows ElNotification popup for unread approval notifs
- Bell icon badge already works via existing `useNotifications.ts` composable

**Fix 3 — User Level List Missing Users**:
- Root cause: `UserLevelService.listAll()` only queried `user_levels` table — users without level records were invisible
- Fix: Now queries all users from `users` table first, then left joins `user_levels`; no-level users default to L1

**Fix 4 — ApprovalController Principal Type Safety**:
- Root cause: `(Long) auth.getPrincipal()` could fail if principal type changed
- Fix: Changed to `instanceof Number` check with step-by-step validation (principal → userId → user → role)
- Split into three distinct exceptions: UNAUTHORIZED(401), USER_NOT_FOUND(1003), FORBIDDEN(403)
- Same fix applied to `cleanupExpired()` method

**Fix 5 — UserBadge UI Size**:
- Adjusted badge sizing: medium=12px (was 11px), small=11px (was 10px), large=14px (was 13px)
- Added `line-height: 1.6` for better vertical alignment

**Files modified (8)**:
- Backend: `ApprovalService.java` (notification send), `ApprovalController.java` (type safety), `UserLevelService.java` (full user list)
- Frontend: `TeamDetail.vue` (auto-degrade), `ProjectList.vue` (auto-degrade), `MainLayout.vue` (approval notification popup), `UserBadge.vue` (size fix)
- Docs: All three docs synchronized

### v2.7.1 — Approval Permission Enforcement + Global Approval List (2026-06-13)

Critical bug fixes to harden the approval system — previously non-admins could bypass approval by calling backend APIs directly.

**Bug 1 — Frontend API Path Errors (reject/withdraw/cleanup)**:
- `approval.ts`: Fixed 3 API endpoints that had duplicate `/api` prefix (`/api/api/approvals/...` → `/api/approvals/...`)
- Affected: `rejectRequest`, `withdrawApproval`, `cleanupExpiredApprovals`

**Bug 2 — Admin Approval List Empty**:
- Root cause: `ApprovalList.vue` was calling `getPendingApprovals(0)` with teamId=0, which never returns results
- Fix: New backend endpoint `GET /api/approvals/pending` (admin-only, returns all pending approvals across all teams)
- Frontend: Changed to call `getAllPendingApprovals()` instead
- Backend: Added `ApprovalService.listAllPending()` + `ApprovalController.listAllPending()`

**Bug 3 — Delete Project Bypassed Approval**:
- `ProjectController.create()` and `deleteProject()` had no permission check — anyone could create/delete directly
- Fix: Both endpoints now check `teamService.isTeamAdmin(teamId, userId)` before proceeding
- Non-admins get 403 Forbidden with message "只有管理员可以创建/删除项目，请通过审批申请"

**Bug 4 — Compilation Error in ApprovalService.java:214**:
- `projectService.create(createReq)` missing second parameter `requesterId`
- Type mismatch: return type is `ProjectVO`, not `Project`
- Fixed both issues

**Files modified (6)**:
- Backend: `ProjectController.java` (permission checks), `ApprovalService.java` (listAllPending + fix), `ApprovalController.java` (global pending endpoint)
- Frontend: `approval.ts` (path fix + getAllPendingApprovals), `ApprovalList.vue` (use global API)
- Docs: All three docs synchronized (接口文档.md, 操作手册.md, CLAUDE.md)

### v2.7.0 — Team Admin Permission + Approval System + User Level L1-L4 (2026-06-12)

Major feature release with three new subsystems: team-based permission control, approval workflow, and user level management.

**Feature 1 — Team Project Visibility Fix**:
- `ProjectService.listByUser()`: Changed from querying user-associated projects (via project_members) to querying all projects from teams the user belongs to
- Project list now shows all team projects regardless of creator
- Auto-adds team members as project members when creating new projects

**Feature 2 — Approval System**:
- New entity: `ApprovalRequest` — tracks approval requests with status (PENDING/APPROVED/REJECTED)
- New service: `ApprovalService` — handles request creation, approval, rejection logic
- New controller: `ApprovalController` — REST endpoints for approval workflow
- New table: `approval_requests` (migration V5)
- API endpoints: POST /api/approvals, GET /api/approvals/team/{id}/pending, PUT /api/approvals/{id}/approve, PUT /api/approvals/{id}/reject
- Target types: PROJECT_CREATE, PROJECT_UPDATE, PROJECT_DELETE, PROJECT_MEMBER_ADD

**Feature 3 — User Level System**:
- New entity: `UserLevel` — stores user level (1-4), badge color, icon
- New service: `UserLevelService` — CRUD operations for user levels
- New controller: `UserLevelController` — admin-only endpoints for level management
- New table: `user_levels` (migration V5) with initial data (admin=L4, others=L1)
- API endpoints: GET /api/user-levels/my, GET /api/user-levels/list, PUT /api/user-levels/{userId}/level

**Frontend changes**:
- `LevelManage.vue` — new page at `/admin/levels` for admin to manage user levels
- `UserBadge.vue` — reusable component showing level badge with progressive styling
- `Profile.vue` — integrated user badge display in profile hero area
- `api/approval.ts` — new API module for approval and level operations
- Router updated with `/admin/levels` route (admin-only)

**Database migration**: `V5__team_admin_approval_user_level.sql`
- Creates `approval_requests` table (11 columns)
- Creates `user_levels` table (7 columns)
- Initializes default user levels for existing users

### v2.6.0 — Kanban Tab Switch, Delete/Move Fix (2026-06-12)

Two critical bug fixes and one UI enhancement for kanban board.

**Bug 1 — Issue Delete 500 Error**:
- Root cause: `IssueService.delete()` didn't clean up related notifications (notifications table has related_id referencing issue)
- Fix: Added cleanup of notifications (`relatedType='ISSUE'`) and child tasks (set parentId to null) before deleting the issue
- Full cascade delete order: comments → attachments → labels → notifications → child task parent reset → issue itself
- All operations in single `@Transactional` — any failure rolls back entire deletion

**Bug 2 — Issue Move 500 Error for BUG type**:
- Root cause: `BoardService.moveIssue()` directly set bugStatus without validating state transition rules
- Fix: Added `isValidBugTransition()` method with full transition matrix validation
- If transition is invalid: only update position (columnId + sortOrder), skip status update — no error thrown
- Extracted `logMoveActivity()` and `broadcastMove()` helper methods for cleaner code

**Feature — Kanban Tab Switch**:
- `ProjectBoard.vue`: Added tab bar above kanban columns to switch between "工作项" (Tasks) and "缺陷" (Bugs)
- Tasks tab: Shows STORY + TASK in classic 3-column layout (TODO/IN_PROGRESS/DONE)
- Bugs tab: Shows BUG items in 6 dedicated status columns (NEW/CONFIRMED/IN_PROGRESS/RESOLVED/VERIFIED/CLOSED), full-width layout
- Tab switch auto-syncs with type filter buttons
- Each tab shows count badge of its item type

**Files modified (3)**:
- Backend: `IssueService.java` (delete cascade), `BoardService.java` (move validation)
- Frontend: `ProjectBoard.vue` (tab switching UI)

### v2.5.0 — Chat Recall, Single-Session Login, @Mention (2026-06-11)

Four bug fixes and feature enhancements discovered through team chat usage.

**Bug 1 — Message Recall**:
- `ChatMessage` entity: added `recalled` Boolean field (DB migration V4)
- `ChatService.recallMessage(messageId, userId)`: validates sender ownership + 2-minute time limit + WS broadcast recall event
- `ChatController`: `PUT /api/chat/recall/{messageId}` endpoint
- `TeamDetail.vue`: hover shows "撤回" button on own messages; recalled messages rendered as gray italic "消息已撤回"

**Bug 2 — Single-Session Login (Kick Previous Session)**:
- `UserService.login()`: writes new token to Redis key `mimo:token:{userId}` (24h TTL)
- `JwtAuthenticationFilter`: on each request, compares request token with Redis-stored token; mismatch → 401 JSON "账号已在其他设备登录"
- Frontend `request.ts` 401 interceptor: clears user localStorage on 401

**Bug 3 — Fix Misleading 403**:
- Root cause: invalid/expired JWT was passed through to Spring Security's authorization phase, which returned 403 instead of 401
- Fix: `JwtAuthenticationFilter` now returns `Result.fail(401, ...)` directly via response writer for invalid/expired tokens

**Bug 4 — @Mention in Team Chat**:
- `TeamDetail.vue` chat input: typing `@` triggers member popover (fuzzy search, max 8 results)
- Clicking member inserts `@username ` at cursor position
- Message rendering: `renderMention()` regex replaces `@xxx` with green highlighted `<span>`

## Future Roadmap — v3.0 (参考伏羲管理系统对标)

对标对象：[伏羲管理系统](https://fuxi.xiaomalezhi.com) — MIT 开源企业级一体化平台 (Spring Boot + Vue 3 + Flowable + 多租户)。模块化拆分：`fuxi-module-system/infra/mall/crm/erp/oa`。核心特性：统一身份认证、多租户隔离、动态菜单+按钮级权限、Flowable 工作流（动态表单/在线设计器/会签或签）、钉钉/企微/公众号集成、代码生成器、MinIO/阿里云/腾讯云/七牛云文件存储、Redis+Redisson 缓存与分布式协作、RabbitMQ/Kafka/RocketMQ 消息队列、Spring WebSocket 集群。

### 借鉴点与改造方向

**1. 工作流引擎升级 — 从状态机到 BPMN 流程引擎**
- 现状：Phase 2 已实现看板状态机（节点+转换规则），仅支持状态流转校验
- 伏羲：使用 [Flowable](https://www.flowable.com/open-source)（BPMN 2.0），支持动态表单、在线流程设计器、会签/或签、服务任务、流程图可视化、历史归档
- 改造方向：保留现有看板状态机（用于 Issue 状态流转），**新增独立 BPM 模块**用 Flowable 处理审批类业务（请假、报销、采购、合同、需求评审、Bug 修复确认）
- 复杂度：中（引入 Flowable Starter + BPMN 设计器 + 待办/我的申请/流程监控页面）

**2. 多租户隔离 — 从单团队到 SaaS 多租户**
- 现状：Team + Project 两层组织，无租户概念，单组织部署
- 伏羲：租户隔离在平台层，所有业务模块共用，权限按租户配置
- 改造方向：引入 `tenant_id` 字段贯穿所有业务表 + MyBatis-Plus 多租户拦截器自动注入 + 租户成为最高隔离单元
- 复杂度：中（数据库改动较大，需补数据迁移脚本）

**3. RBAC 细粒度权限 — 从角色到按钮级权限**
- 现状：`Role{ADMIN,MEMBER}` + Team 成员两层，前端 `v-if` 按角色控制可见性
- 伏羲：用户-角色-菜单-部门-岗位-字典，动态菜单+按钮级权限码
- 改造方向：补 `menu` + `permission` 表（权限码如 `project:issue:delete`），前端用 `v-permission` 指令，后端 `@PreAuthorize` 注解
- 复杂度：低（纯加法，不破坏现有逻辑）

**4. 钉钉/企微集成 — 从零集成到公司内可替代钉钉**
- 现状：用户名密码 + JWT，无第三方登录
- 伏羲：外部登录（公众号/小程序/企业微信/钉钉）、支付（支付宝/微信）、文件存储多云端
- 改造方向：
  - P0：钉钉扫码登录 + 免登（企业内部应用）
  - P0：钉钉机器人推送（任务到期/评论提及/Sprint 开始/工作流审批通知）
  - P1：钉钉工作通知 API（替代站内消息）
- 复杂度：低（钉钉开放平台文档完善，SDK 稳定）

**5. 模块化拆分 — 从单模块到多模块 Maven**
- 现状：所有代码在一个 Maven module
- 伏羲：`fuxi-module-system` / `fuxi-module-infra` / `fuxi-module-crm` / `fuxi-module-erp` / `fuxi-module-mall` / `fuxi-module-oa` 独立模块
- 改造方向：拆分为
  - `mimo-common`（实体基类、工具、异常、Result）
  - `mimo-system`（用户/角色/权限/租户/部门）
  - `mimo-project`（项目/任务/看板/Sprint/Gantt）
  - `mimo-bpm`（Flowable 工作流）
  - `mimo-wiki`（知识库）
  - `mimo-app`（启动器，聚合所有模块）
- 复杂度：中（纯结构重构，无业务逻辑变更，但影响面大）

**6. Wiki 知识库 — 新增模块**
- 现状：**v2.13.7 已落地 MVP**（项目级两级目录 + Markdown 编辑 + 版本历史回滚 + 全文检索 + 附件）
- 伏羲：知识库支持多级权限（库级/文件夹级/文档级），可管理/可编辑/可查看/仅可查看
- 改造方向：三级层次（知识库 → 文件夹 → 文档）+ Markdown 编辑器 + 三级权限 + 全文搜索
- 复杂度：中（参考钉钉知识库 API 设计）

**7. 绩效考核 — 完全新增**
- 现状：无 KPI 模块
- 伏羲：通过钉钉 Agoal 关联，OKR + KPI 双轨、360 度评估、校准会议、雷达图
- 改造方向：MVP 从三个数据源做最小可用版本
  - Issue 工时统计（work_logs 表已有数据）
  - Sprint 完成率（Sprint 已有数据）
  - 360 度评审表（新增表 + 问卷分发回收）
- 复杂度：高（业务设计比技术实现更难）

### 执行优先级

| 优先级 | 模块 | 复杂度 | 收益 | 说明 |
|--------|------|--------|------|------|
| P0 | 模块化拆分 + RBAC 按钮权限 | 低-中 | 高 | 企业级基础，后续所有模块的前置条件 |
| P0 | 多租户隔离 | 中 | 高 | SaaS 化基础，越早做改动越小 |
| P1 | Flowable 审批流 | 中 | 高 | 对齐伏羲核心卖点，从 Issue 工作流扩展到审批工作流 |
| P1 | Wiki 知识库 | 中 | 高 | 缩小与伏羲差距，Phase 2 已规划 |
| P2 | 钉钉登录 + 机器人推送 | 低 | 中 | 公司内可用门槛，免费集成 |
| P2 | 绩效考核 MVP | 高 | 中 | 差异化能力，但依赖前面模块先成型 |

### 不借鉴的部分

- **CRM / ERP / 商城**：Mimo 定位项目管理 + 团队协作，不做经营业务
- **代码生成器**：投入产出比低，Mimo 规模不需要
- **AI Copilot 留作记录**：当前 Phase 已搁置，未来在 Wiki 和 BPM 模块成型后再考虑（智能审批建议、文档总结、知识库问答）


**Files modified (10)**:
- Backend: `ChatMessage.java`, `ChatService.java`, `ChatController.java`, `UserService.java`, `JwtAuthenticationFilter.java`
- Frontend: `TeamDetail.vue`, `request.ts`
- DB: `V4__chat_recall.sql`

### v2.4.0 — Emoji, Enhanced Reports, Audit Log (2026-06-10)

Feature enhancements: emoji picker in team chat, richer report content, and operation audit logging for delete actions.

**Frontend changes**:
- `TeamDetail.vue` — added emoji picker (4 categories: 表情/手势/物品/符号, 200+ emojis) with popover, cursor position preservation
- Report generation now includes: task counts in headers, assignee info, todo preview (top 10), bug summary, project overview stats

**Backend changes**:
- `ReportService.generateDraft()` — enhanced with todo list, bug statistics, project overview section; uses stream filter instead of DB query for completed issues
- `TeamService.deleteTeam()` — adds audit log record before deletion (targetType=TEAM, action=DELETE)
- `ProjectService.deleteProject(projectId, operatorId)` — adds audit log record; updated signature to accept operatorId
- `ProjectController.deleteProject()` — passes userId to service for audit trail

**Audit log fields**: userId, username, projectId, targetType (TEAM/PROJECT), targetId, action (DELETE), detail

### v2.3.1 — Kanban Drag & Status Fix (2026-06-10)

Fixed three critical kanban board issues: status button not moving columns, drag always failing, and Linux deployment drag incompatibility.

**Root causes & fixes**:
- **quickComplete not moving to done column**: `updateIssue` only sent `status='DONE'` without `columnId` → now finds done column by name and sends both `status` + `columnId` (+ `bugStatus='CLOSED'` for BUG type)
- **Drag always showing "移动失败" toast**: Filtered items used `display: none` which broke sortablejs index calculation → changed to `visibility: hidden; height: 0; overflow: hidden` to keep items in document flow
- **Linux drag not working**: Removed `force-fallback: true` (HTML5 DnD fallback mode) → using native HTML5 Drag and Drop API for better cross-platform compatibility

**Files modified**:
- `ProjectBoard.vue` — fixed quickComplete, handleDragChange, draggable config, is-hidden CSS

### v2.3.0 — Delete Operations (2026-06-10)

Added delete functionality for teams and projects across all relevant UI locations.

**Backend changes**:
- `TeamService.java` — added `deleteTeam(teamId, operatorId)` (owner-only, cascades team members)
- `TeamController.java` — added `DELETE /api/teams/{teamId}`
- `ProjectService.java` — added `deleteProject(projectId)` (cascades board columns, issues, members, reports, sprints)
- `ProjectController.java` — added `DELETE /api/projects/{projectId}`

**Frontend changes**:
- `TeamList.vue` — added delete button on each team card (with confirmation dialog)
- `ProjectList.vue` — added delete button on each project card (with confirmation dialog)
- `TeamDetail.vue` — added delete button on each project card in team's project list
- `api/team.ts` — added `deleteTeam(teamId)`
- `api/project.ts` — added `deleteProject(projectId)`

### v2.2.0 — Team Chat & UI Differentiation (2026-06-10)

Team collaboration enhancement with real-time group chat, report-kanban integration, and visual differentiation between team and project pages.

**Backend new files**:
- `entity/ChatMessage.java` — chat message entity (teamId, senderId, content, createdAt)
- `mapper/ChatMessageMapper.java` — mapper with `findRecentByTeamId()` (last 100 messages)
- `dto/ChatMessageDTO.java` — SendRequest / ChatMessageVO / ChatEvent (WS broadcast DTO)
- `service/ChatService.java` — send message (persist + WS broadcast) + load history
- `controller/ChatController.java` — `POST /api/chat/send`, `GET /api/chat/history/{teamId}`
- `db/migration/V3__chat_messages.sql` — `chat_messages` table

**Backend modified**:
- `WebSocketService` — added `sendTeamChat(teamId, event)` for `/topic/team-chat/{teamId}` broadcast

**Frontend — team UI redesign**:
- `TeamList.vue` — complete redesign: **green theme** hero with decorative orbs, horizontal card layout with left accent bar, avatar ring, hover glow effects
- `TeamDetail.vue` — **dual-column layout**: left = members + projects; right = sticky **group chat panel**; green-gradient hero header
- Team pages now visually distinct from project pages (green vs indigo palette)

**Frontend — kanban-report integration**:
- `ProjectBoard.vue` toolbar: "报告" button with **recent 7-day report count badge**; "新建工作项" → dropdown menu (新建/生成日报/生成周报)
- `ProjectBoard.vue` bottom: **project overview stats bar** showing total/todo/in-progress/done/bug counts with color coding + "查看报告与数据看板" link

**Frontend — group chat panel** (`TeamDetail.vue`):
- Real-time message list via WebSocket subscription to `/topic/team-chat/{teamId}`
- Message bubbles: self-sent (green gradient, right-aligned) vs others (gray, left-aligned)
- Date divider lines between different days; sender name + timestamp per message
- Unread badge on Hero "群聊" button; auto-clear on scroll-to-bottom
- Enter to send; textarea autosize up to 4 lines; loading states
- Responsive: chat panel moves below on narrow screens (<900px)

**Database**: New `chat_messages` table (InnoDB, indexed on team_id+created_at)

### v2.1.0 — UI Enhancement & Command Palette (2026-06-10)

Full-stack UI polish and productivity features.

**Backend**:
- `IssueVO.projectId` — returned on create/get/query; enables notification deep-link and global search navigation

**Frontend — visual**:
- `AuthLayout.vue` — split-screen login/register with product preview
- Dashboard hero banner, 4 stat cards (incl. completion rate), sprint banner, activity timeline
- `PageHeader.vue`, list-card grids for TeamList / ProjectList / TeamDetail
- Profile hero + settings cards; dark mode via `[data-theme="dark"]` and `appStore.toggleDarkMode()`
- ProjectOverview stat pills + chart card headers; ReportList table card wrapper
- Design tokens in `variables.css` (Indigo palette, gradients); Inter font; custom favicon

**Frontend — interaction**:
- `CommandPalette.vue` + `useCommandPalette.ts` — Ctrl+K global search (issues via `POST /api/issues/query`)
- Board swimlanes (assignee / epic), filter presets (全部/缺陷/故事/我的)
- `IssueCard` hover actions: quick complete + edit
- Notification click → `/projects/{projectId}/board?issue={id}`
- Board deeplink `?create=1` for command palette "新建工作项"

### v2.0.0 — Issue Type Specialization (2026-06-08)

Full-stack differentiation of STORY/TASK/BUG with per-type data models, workflows, and UI.

**Database**: Added 13 columns to `issues` table:
- STORY: `user_role`, `user_goal`, `business_value`, `acceptance_criteria` (JSON), `epic`, `parent_id`
- BUG: `environment`, `expected_result`, `actual_result`, `found_version`, `fixed_version`, `bug_status`
- Migration: `backend/src/main/resources/db/migration/V2__issue_type_specialization.sql`

**Backend new endpoints**:
- `POST /api/issues/{id}/acceptance-criteria` — add AC to STORY
- `PUT /api/issues/{id}/acceptance-criteria/{criteriaId}` — update/toggle AC
- `DELETE /api/issues/{id}/acceptance-criteria/{criteriaId}` — remove AC
- `PUT /api/issues/{id}/bug-status` — BUG status transition (with validation matrix)

**Frontend new components**:
- `StoryCard` / `TaskCard` / `BugCard` — color-coded type-specific cards
- `StoryDialog` / `TaskDialog` / `BugDialog` — per-type form dialogs
- `AcceptanceCriteria` — checkable criteria list for STORY
- `BugTableView` — table view for bug tracking
- `StoryMap` — epic-grouped story map view
- `CommentSection` — reusable comment component

**View modes** (ProjectBoard): Kanban / Bug Table / Story Map, with type quick-filter buttons

**st2 test suite**: 38 API test cases + 11 UI test cases covering all three types

**Bug fixes included**:
- Unified priority selector (removed duplicates from sub-dialogs)
- Fixed BUG environment field not loading back on edit
- Enabled acceptance criteria in create mode (was disabled)
- Cleaned garbage `board_columns` rows from database
- Unified "新建工作项" button naming across pages

### v1.x (e810514 and earlier)
Core platform: auth, team/project management, basic kanban board, comments, notifications, reports, sprint/burndown, attachment upload, WebSocket real-time sync, AI polish/priority analysis.
