# Mimo Bug Log

## 2026-12-29 · 总知识库和项目文档恢复

原项目删除会物理清空子树、历史和附件。V42 改为按删除根分组记录，过滤目录、搜索、附件、历史与项目 AI 检索，恢复时保留各页 ID。修复浏览量更新回写整篇旧正文、无改动保存重复创建快照、跨项目移动和循环父节点问题。个人文档使用独立数据表，读权限在列表与详情共同生效，写入按作者、版本和删除状态限制。

独立 MySQL 实例执行全部 42 个脚本，三个演示账号验证各可见范围、非作者写入拒绝、旧版本拒绝、个人恢复、订阅通知、子树恢复与历史保留。浏览器验证个人创建、项目自动纳入、跨项目正文查询和手机界面。后端 WikiServiceTest、RagServiceTest 共 9 项通过。

## 2026-12-29 · 富文本与源码切换

富文本插图期间禁用保存与模式切换，防止图片尚未写入正文就提交。已有文档只保存附件路径，编辑区单独获取已授权图片，离开时释放临时地址。Chromium 使用模拟文档验证会议纪要表格扩展、中英文加粗、源码切换、预览、新建图片回读和已有文档图片上传。草稿和版本变化保护回归通过。

## 2026-12-29 · 知识库文件交换

批量导入逐篇记录成功状态，部分失败后同一弹窗重试跳过成功项。同级重名提示修改。ZIP 保留目录，用页面 ID 区分同名文件，清理文件名中的路径字符。Chromium 模拟接口回归验证五种文件下载、Word 中文回读、HTML 脚本过滤、ZIP 层级和四篇文档中第二篇失败后重试。PDF 仅核对文件头与大小，未逐页校对排版。

## 2026-12-29 · 知识库多文档阅读

原有编辑区会锁住整个目录，跨文档核对需要退出编辑。现按页面 ID 分开保留草稿、版本和阅读位置，关闭未保存文档需确认。切回后检测到版本变化时保留草稿并阻止直接覆盖。首次 Chromium 回归发现中键关闭不稳定，改用中键按下事件后复测通过。通过模拟页面验证拖动与复位、切换、草稿保留、关闭取消、版本变化和长文阅读位置。

## 2026-12-29 · 工作项附件、时间线和知识库

创建后按返回的工作项 ID 上传，失败时保留未传队列，重试不重复创建。时间线日期移到标题下方，修复窄屏末端日期截断，依赖线按前置任务结束和后续任务开始绘制。复测发现协作引导会在开始操作后延迟遮住附件按钮。等待期间如有点击或键盘操作，取消本次自动弹出，保留手动引导。知识库删除附件后按页面 ID 刷新，避免快速切页时旧响应覆盖新内容。粘贴图片不再将登录令牌写入正文，图片走已认证的下载请求。旧版本原文和已有服务器数据未批量改写。

前端类型检查和生产构建通过。Chromium 模拟业务写入，验证选取、拖放、粘贴、移除、第二次上传失败及重试，核对仅一次建卡。项目 1 只读检查显示 4 项排期、1 篇文档，新建弹窗可打开，控制台未见错误。另测同日排期、筛选、依赖、详情跳转、会议纪要预览、图片链接、附件删除和手机弹窗。

## 2026-12-29 · 通知与收件箱

快速切换账号或邮件时，旧响应可能覆盖当前内容。现按请求序号核对结果，区分加载、失败、未绑定和空列表。修复工作台加载遮罩挡住铃铛面板、ISO 时间显示原始字符串和审批页内切换通知未更新定位的问题。

Chromium 回归通过。模拟第二条已读失败后重试仅提交剩余项，验证全部已读的取消和确认、三类页签跳转、邮箱失败重试、慢响应和手机阅读。通知与邮件使用模拟接口，未改写真实邮件。工作台快捷入口脚本也已通过。

## 2026-12-29 · 工作台审阅与团队审批

待处理事项原来只按数字 ID 标记忙碌，变更和验收记录同号时会互相影响。现按类型和 ID 区分，确认中阻止重复提交，完成后刷新列表。影响分析读取失败可重试，记录已不再待处理时可刷新。审批中心合并重复的待审批加载请求，团队列表读取只跳过无权审批的团队，其他错误提供重试。

Chromium 使用同号的变更与验收模拟数据验证无权限、版本冲突、取消、驳回原因、证据和处理后刷新，覆盖 390 像素验收弹窗及团队申请搜索与确认。处理请求由浏览器拦截，未变更真实审批记录。正式版问题统计不变。

## 2026-12-29 · 工作项详情与加载失败重试

原来详情会立即请求附件和评论，评论请求失败会显示为空列表。改为首次访问相应页签时加载，失败可独立重试，忽略已关闭弹窗的迟到响应。主记录加载失败时不展示可保存的空表单。移动端原有横向页签会把验收挤出可视区域，现按宽度排成一行或两行。缺陷状态原先只列下一步选项，导致当前值显示原始代码，现用禁选项展示当前中文状态。

本地 Chromium 打开故事、任务、缺陷详情，检查长表单底部的页签和操作栏，验证跨页签保留草稿、排期摘要、模拟失败后重试、320 与 390 像素宽度的六个页签。未提交业务数据，正式发布版统计不变。

## 2026-12-29 · 看板筛选与拖放

工作项列已排除缺陷，原先再筛选 BUG 会得到空列。改为独立缺陷页签，缺陷列和列表共用顶部搜索、指派人及优先级，移除相互覆盖的局部搜索。修正新建缺陷默认打开任务表单、泳道未显示分组、快捷操作遮住标题和手机页面横向溢出。移动预览跟随目标列，错误时按原列解释工作流并重新加载。缺陷拖到终态后避免重复刷新。

Chromium 检查 1046 × 909 下的筛选、卡片键盘操作、缺陷创建类型、拖动高亮、冲突提示次数与回滚，390 × 844 检查看板页面宽度。移动请求使用浏览器模拟响应，未改真实卡片。最终生产构建通过。模拟移动成功后切换全员泳道，卡片仍在目标列，浏览器复测通过且无控制台错误。未改发布版缺陷统计。

## 2026-12-29 · 项目申请、邀请与迭代排期

项目申请失败原先会被内部捕获，外层仍关闭窗口并清空草稿。现在仅成功时清空。创建项目遇到权限拒绝后由用户决定是否申请，服务器异常不会再触发另一笔申请。团队角色加载完成后再查询待审批项。邀请搜索按请求顺序丢弃迟到结果，拒绝重复选择已有成员，关闭后清除角色选择。

团队与迭代布局改按内容区宽度切换。新建迭代后根据返回 ID 选中卡片，打开迭代操作弹窗时取消延迟引导。Chromium 1046 × 909 检查团队选择、草稿保留、成员搜索、排期、自动选中及两页横向溢出。项目和迭代写入使用模拟响应，没有邀请真实成员。本轮未修改正式版问题统计。

## 2026-12-29 · 减少建任务与重提时的重复操作

新建弹窗关闭后清除 create 参数，避免刷新重复弹出。迭代内仅改变更单支持的字段时，直接带入申请，避免先请求普通保存被拒。切换工作项清空验收草稿，忽略旧工作项迟到的验收列表。未增加缺陷编号或改动发布统计。

前端类型检查与打包通过。Chromium 在 1046 × 909 下验证项目快捷创建、指派给我、展开保留标题、关闭清理链接、变更标题预填和引导行为，390 × 844 下检查故事详情横向布局。用模拟验收列表核对本人复用、填入后隐藏入口和他人隔离。无控制台错误，未实际提交业务表单。

## 2026-12-29 · 工作台快捷入口与看板弹窗

统计卡原先仅展示数字，现可点击或键盘操作。工作台待处理和被打回的事项根据类型定位页签。看板异步引导原先可能在详情已打开后启动，现对直达链接跳过自动引导，导航切换或弹窗打开时取消延迟启动。输入框原来同时命中内层 tabindex 和外层焦点规则，现统一为外层描边。调整优先级与状态布局，避免选中值被挤掉。

本机 Chromium 在 1046×909、390×844 检查工作台和故事详情。四个统计入口、变更审批、验收链接、变更表单、普通看板引导均通过，未记录脚本或控制台错误。未提交业务变更。前端构建通过，保留大包提示。

已修复问题按 BUG 编号归档，待修事项按 KNOWN 编号跟踪。

## 2026-12-29 · 需求治理专项复核

- 原先提交和决策先读后写，重复提交可能同时看到没有待审记录，审批与撤回等也可能覆盖对方结论。现在提交先锁工作项，决策先锁申请，批准前锁工作项再读取版本。离职清理锁定仍待审的记录。
- 详情保存原先只按移动前的状态判断审批要求。已排期的完成卡在同一请求中重开并修改需求字段时，整次操作回滚。仍保留已完成卡单独编辑的既有规则，本轮没有引入验收后版本冻结。
- 普通建卡和更新原先直接写入迭代编号。新增归属和结项检查，不改变历史卡的现有归属。复盘改进任务继续要求人工确认和计划中迭代。
- 后端 479 项通过，跳过 0。隔离回归 IT829873 使用本地模型替身。待审和打回各验证三个完成入口，第二轮验收通过后可完成。四组并发提交各只产生一条待审申请，通过分别与驳回、撤回、作废和重复通过竞争，每组一笔成功、一笔 400，回读结论、标题与版本数一致。旧版本批准返回 409。测试项目恢复四张卡、一个迭代和四条申请结论。报告编辑、复盘建卡、权限、定稿与 PDF 下载通过。未重跑全部演示环境套件。

## 2026-12-29 · 三例真实模型试跑

从基线选择三个合成案例，向 DeepSeek Flash 发出三次请求，共 756 tokens。格式及分组校验均通过，平均响应时间 953 毫秒。模型和规则各覆盖 8/12 张卡。已记录[实验方法及语义风险](experiments/retro/README.md)，未进行真人评分或全量模型实验。离线复核工具 3 项测试通过，本轮未修改应用运行代码。

## 2026-12-29 · 复盘评估基线

[对照实验](experiments/retro/README.md)覆盖 12 个合成案例、27 张卡。32 个分组的来源编号与预期一致，规则实际展示 24 组。空报告不调用模型。未连接外部模型，未采集人工评分。

首次全量运行中环境初始化覆盖了临时库的账号，首次注册测试连接失败。调整测试命令的环境变量顺序后，独立 MySQL 上后端 479 项通过，跳过 0 项。两次离线基线输出一致，评分工具的 2 项测试通过。未修改生产服务和前端。

## 2026-12-28 · 复盘改进任务

- V41 将报告分组与看板任务关联。建卡复用现有业务服务，通过报告行锁和分组唯一键防止双击或并发重复建卡。报告正文及统计依据保持不变。
- 截图发现助手按钮层级高于模态抽屉，盖住来源任务操作。调整后在 390 像素宽度验证抽屉无横向溢出、按钮所在位置由弹层接收点击。
- 后端 478 项通过，跳过 0 项。隔离测试使用本地模型替身，首次从空库执行 41 个迁移脚本，复跑项目 IT122704。验证指派、下一迭代、进行中与已完成状态、重开抽屉、来源任务完成数从 0 到 1、并发确认一次成功一次 409。非作者、缺少来源、空验收标准及已结项迭代均被拒绝。未调用真实模型或重复运行全部演示数据套件。

## 2026-12-28 · 报告复盘议题与来源校验

- 复盘基于保存的统计明细。模型只接收固定分组和数量，服务端负责关联工作项。无快照不调用模型，未配置、超限、模型调用失败或来源校验失败均明确显示规则清单。模型提出的讨论问题仍需人工判断。
- 后端 478 项通过，跳过 0 项。前端构建通过，仍有大包提示。隔离环境从 0 用户、0 项目开始，使用本地模型替身运行 report-history --fresh --retro-stub。验证非作者被拒、空明细不调用模型、无依据议题被拒、重试后来源筛选、正文和快照不变、打开看板及 PDF 下载。复跑检查 390 像素暗色抽屉无横向溢出。
- 本轮未请求第三方模型，尚未评估真实模型的建议质量。未重复运行全部演示环境套件。

## 2026-12-28 · 完成列追溯与无演示数据回归

- 过去完成版本只保存列编号，改名后无法确认完成时的名称。现在在 COMPLETED 版本中记录同项目列名，报告读取事件快照，不回填旧数据。列名不参与需求字段变更。
- 首轮注册测试误用上次已有 4 个账号的库，初始用户数断言失败。另建一次性实例复测，后端 474 项全部通过，跳过 0 项。前端构建成功，仍有大包提示。
- 初次业务测试重开后直接改标题返回 409。脚本补入变更申请和审批，再换空库运行 report-history --fresh（项目 IT731437）。初始用户和项目均为 0。接口验证两人注册、建队、分派、验收、完成、改列名、结项、重开、变更审批、非作者读取明细被拒和并发定稿。浏览器验证编辑、预览、保存、重载、提交、核对原列名、打开对应工作项并核对标题、下载 PDF。未重跑整套演示数据探针。

## 2026-12-28 · 报告统计依据与演示环境回归

- V40 保存新报告的统计明细。隔离环境 report-history 验证重开、工作项改名、并发提交、定稿后快照不变，以及浏览器编辑、重新查看、展开明细、看板链接地址和 PDF 下载。本轮未运行可选的跨年数据库用例。
- 后端 474 项通过，跳过 0 项。演示环境首轮套件 17/18、探针 21/24。管理员脚本重复拼接 API 路径，结项脚本沿用同项目并行启动步骤，触屏脚本落点压在列边界。分别修正后复测通过 26/26、62/62、25/25。
- 配色审计发现暗色导航选中态、团队创建按钮及终态标签问题，复查又发现工作流删除文字对比度不足。调整颜色后配色探针单独通过，明暗主题各 14 页，低对比文本、异常浅色块及小于 12px 的文字均为 0 处。首轮与复测分开记录，尚未在无演示数据环境跑完整业务流程。

## 工作空间分支 · 米递界面与请求反馈

个人设置卡片因 SCSS 括号错位，邮箱与徽章样式被错误嵌套，现已修正，并允许长邮箱和徽章换行。顶栏 99+ 通知角标向铃铛内收。AI 助手入口增加品牌色、呼吸环和图标动效，按钮本体保持固定，以保证点击和拖动稳定。隔离浏览器验证卡片、概览分离，助手可点击打开，页面无脚本错误。

等级管理页的 SCSS 括号也出现错位，且四列等宽卡片在 1046px 窗口压窄标题和权限列表。修正样式作用域并按可用宽度重排卡片。米递 IP 替换助手通用图标，同时进入欢迎区与回复头像。隔离浏览器在 1046 / 768 / 390px 验证无横向溢出、助手可打开、无脚本错误。

后续复核发现 L4 徽章旧旋转伪元素及缩放动画仍溢出，改为徽章内部静态描边。米递图片的浏览器原生拖动会打断按钮位置拖动，现禁用原生图片拖动并统一用指针事件。隔离浏览器实测拖动、松开、刷新保留位置、再次点击打开均通过。

| 场景 | 原因与修复 | 验证 |
|---|---|---|
| 同一请求连续弹错 | HTTP 与业务失败由请求层统一报告，页面只补充未报告的错误。拖卡在显示原因前查可去列，不再关闭其他消息 | Webhook 注入 HTTP 500 和 HTTP 200 业务失败，均为一条提示，可重试 |
| 通知连弹及刷新丢订阅 | 从逐条定时器改成会话内一次汇总。等待用户 ID 后订阅，切换身份时释放，真实未读数从接口获取 | 三条未读合并一次，打开后仍为三条未读，刷新不重播 |
| 日志和 Webhook 错误空态 | 移除多余的数据解包，区分投递失败与响应有状态码。旧筛选响应不覆盖新筛选 | 用带一条记录的分页响应和 77.8% 送达率验证显示 |
| 侧栏和控件 | 修正主题切换、未读徽标高度、暗色选中对比度。快捷操作探针通过按钮名称定位 | 12 个页面、12 个浮层控件检查通过 |

在隔离实例使用演示管理员，设置 PLAYWRIGHT_MODULE 与 PLAYWRIGHT_BROWSERS_PATH 后运行 `node e2e/dispatch-ui.mjs http://localhost:5199`。HTTP 500 在测试中主动注入，正常巡检和故障用例分开统计。外部邮件与第三方 Webhook 实际送达不在验证范围。

## v2.22.48 · 部署与注册（2026-12-27）

| 编号 | 严重度 | 现象 | 验证 |
|---|---|---|---|
| BUG-252 | High | 迁移写入其他数据库 | 指定库 39 → 41 张表，空白对照库 4 → 0 |
| BUG-253 | High | 注册失败后账号仍然存在 | 等级写入失败后同名用户 0 条，重试返回 200 |

### BUG-252: 迁移切回默认数据库 [High]

**现象**　指定新库后，旧版在默认库创建 4 张表，启动时还会找不到 `mimo.users`。

**根因**　V5、V6 执行 `USE mimo`，复用连接的后续语句沿用被切换的库。

**修复**　删除两处切库语句。迁移执行前逐句检查，发现直接切库就拒绝该脚本并记录失败。其余脚本仍按原流程执行。

**验证**　MySQL 8 双空库实测目标库 41 张表，对照库 0 张。另在旧版启动过的实例升级，目标库从 39 补到 41，10 条池连接都指向目标库，原库 4 张表的校验值不变。

**教训**　用另一个库做对照。单看启动成功无法判断迁移写到了哪里。

### BUG-253: 初始等级冲突导致注册只保存账号 [High]

**现象**　旧版只有引导管理员时，第 2、3 号用户注册返回 500，账号却已占用。

**根因**　V5 为未来用户预写了等级，账号和等级分开提交。

**修复**　取消预写。注册在同一事务中新增用户，再按新 ID 初始化 L1，覆盖该 ID 残留的无主等级。

**验证**　无演示数据时连续注册并登录成功。模拟旧库占位后仍能注册。用临时约束拒绝等级写入，HTTP 500 后同名账号为 0，解除约束后重试成功。已有 L3 用户重启后仍为 L3。

**教训**　注册测试要在加载演示数据之前执行，还要在故障后直接检查用户表。

**本轮回归**　后端 467 项通过，含两项真实数据库测试。类型、静态样式及控件检查通过。浏览器首轮 17/18 套、22/23 探针通过，迭代空态登录页超时，导出下载记录连接中断。恢复演示环境后单独复测两项，各 6/6 通过。合计覆盖 219 个套件检查点和 23 个探针。

## v2.22.47 · 个人设置页签与窄屏布局（2026-12-27）

| 编号 | 严重度 | 现象 | 验证 |
|---|---|---|---|
| BUG-251 | Low | 个人设置四个页签没有应用既有样式 | 高度 21px → 40px，5 种宽度下 20 次切换通过 |

### BUG-251: 个人设置页签高度低于检查标准 [Low]

**现象**　控件检查报告基本信息、安全设置、我的动态、通知偏好均高 21px，低于 28px。窄屏下展开的侧栏还会占据大部分内容区域。

**根因**　Profile.vue 的样式段没有声明 SCSS，形如 `&__item` 的嵌套规则无法生成预期类选择器。全局导航默认展开时宽 230px。

**修复**　启用 SCSS，校准选中指示条宽度，按钮增加 aria-pressed。窄屏设置页默认折叠导航，独立于其他路由的折叠偏好。空间不足时页签改成两列。

**教训与复查**　静态检查能找到类名，仍需核对浏览器计算出的尺寸。在 1440、1025、768、390、320px 视口下，逐项点击并检查选中状态、可见面板和页面宽度。每个按钮均高 40px，前 3 档单行、后 2 档双行，均无页面横向溢出。控件检查命令见操作手册第三节。

**本轮验证记录**　后端 464 项通过。前端类型检查、静态样式检查、生产构建通过，构建仍有大分块提示。修复后控件检查四项均为 0，文字、布局、配色三项复跑通过。

全量运行与修复验证分批进行。首次 17/18 套、217/219 检查点、22/23 探针。链路用例取到另一测试随即删除的临时卡，导出检查遇到浏览器网络访问被拒。停止并发改动测试数据、恢复网络访问后，最终串行复跑 chain-links 5/5、export-flow 6/6。上述数字来自多次运行，未在修改后重新从头跑完整套件。

## 2026-12-27 · v2.22.46 复核，工作分支已处理本次审查的 11 项

以下 11 项均已复现。序号对应[流程审查](Mimo-v2.22.46-流程与逻辑审查.md)第三节。修复时保留原 KNOWN 编号，补上修复版本、BUG 编号和回归证据。

| 审查 | 编号 | 等级 | 现象 |
|---|---|---|---|
| 01 | KNOWN-026（已修 BUG-252） | High | 新库缺少两张表，连接池中有连接指向原库 |
| 02 | KNOWN-027（已修 BUG-253） | High | ID 2、3 注册报 500，首个账号仍能登录 |
| 03 | KNOWN-028（分支已修） | High | 拖动返回 409，快捷完成返回 200，验收仍待处理 |
| 04 | KNOWN-029（分支已修） | High | 4 次并发均同时通过和打回，各发 4 条通知 |
| 05 | KNOWN-030（分支已修） | High | 状态 DONE，预览完成 0，结项退回 Backlog |
| 06 | KNOWN-031（分支已修） | Medium | 第一项活跃标记为假，状态却仍为进行中 |
| 07 | KNOWN-032（分支已修） | High | 恢复成功，详情可查，看板找不到 |
| 08 | KNOWN-033（分支已修） | High | 原迭代返回 404，改标题返回 409 |
| 09 | KNOWN-034（分支已修） | Medium | 指派人和日期清空后刷新仍有旧值 |
| 10 | KNOWN-035（分支已修） | High | 12 月 1 日的报告包含 12 月 27 日新建的卡 |
| 11 | KNOWN-036（分支已修） | Medium | 界面只能保存原文，提交后更新接口仍成功 |

## v2.22.46 — 「我的申请」从来不是"我的"：一页永远等于全部（BUG-250）(2026-12-14)

> 上一轮把"删除能不能撤销"钉住了。这一轮回到一个更小、但天天被点的地方：
> 「我的申请」两个页签（变更申请 / 审批申请）。它们的接口**一直收 `page`/`size`**，
> 但两个参数**从来没被用过** —— 每次都是整份吐出来。分页是"有参数、没行为"的摆设，
> 而界面上「变更申请 25」这个角标，其实是"这一页有几条"。

### BUG-250 「我的申请」分页参数收下就丢；页签数字是"本页条数" [Medium]

- **文件**: `service/IssueChangeRequestService.java`（`listMine` → 分页 + `countsMine`）、
  `service/ApprovalService.java`（`listMyRequests` → 分页 + `countsMy`）、
  `mapper/IssueChangeRequestMapper.java`（`pageMine/countMine/countMineByStatus`）、
  `mapper/ApprovalRequestMapper.java`（`countByStatusForRequester`）、`dto/ApprovalCountsVO.java`（新增）、
  `dto/IssueGovernanceDTO.java`（`MyRequestCountsVO`）、`controller/IssueGovernanceController.java` +
  `controller/ApprovalController.java`（`@Validated` + `@Min/@Max` + `/my/counts`）、
  `frontend/src/{api/issue-governance.ts,api/approval.ts,views/MyRequests.vue,views/ApprovalList.vue}`、
  `test/.../service/{IssueChangeRequestLoopTest,ApprovalServiceTest}.java`（+1 改写、+7 新增）、
  `e2e/my-requests-paging.mjs`（新增 50 条）
- **现象（修前实测 `measure-2246.py`，一个人提 25 条变更申请、25 条审批申请）**：
  ```
  GET /issue-change-requests/my?page=1&size=2   → 25 条 / 13094 字节
  GET /issue-change-requests/my?page=2&size=2   → 25 条 / 13094 字节   ← 和第 1 页一模一样
  GET /issue-change-requests/my?page=99&size=2  → 25 条 / 13094 字节
  GET /issue-change-requests/my?page=0&size=0   → 200（没有任何校验）
  GET /approvals/my?page=2&size=2               → 25 条
  GET /issue-change-requests/my/counts          → 404
  GET /approvals/my/counts                      → 404
  ```
  耗时 0.5~1.1s/次。界面上：`<el-table :data="changes">` 直接渲染全量，
  页签角标 `{{ changes.length }}` —— 一页永远是全部，所以这个数字"碰巧"看着对；
  一旦分页（或者只是想想"我到底提过几条"），它就是错的。
  另外 `Vue` 里翻页、页大小、总数一个状态都没有，连"要不要分页"这个问题都没被提出来过。
- **根因**: 两个 `list*` 方法就是 `mapper.selectList(wrapper)` 全量 + 循环转 VO：
  分页从来没有下推到 SQL。控制器也确实声明了 `@RequestParam`（`/my` 系列在早期版本里就带上了），
  但方法体里没有一处读它们 —— 参数"存在"不等于"被使用"，所以既没有报错、也没有人会注意到。
  更隐蔽的是"申请的工作项已删就跳过"这条规则：它在 Java 里用 `continue` 过滤。
  只要分页下了推，`total` 与"这一页几条"就必须用**同一套过滤**，否则第 2 页会莫名少几条、
  而 total 仍是未过滤的数 —— 分页器与列表互相打脸。
- **修法（四件一起）**:
  1. **分页下推到 SQL**：`IssueChangeRequestMapper#pageMine` / `countMine` 用**同一句 JOIN**
     （`JOIN issues i ON i.id = r.issue_id AND i.deleted = 0`）——「卡还活着」这个条件在 SQL 里，
     count 与 page 不可能不一致；`ApprovalService#listMyRequests` 走 `selectPage` + 稳定排序
     （`created_at DESC, id DESC`，同一秒提交的两条不会跨页跳）。
  2. **越界页给空页、但 total 照给**：页码翻过头返回 `records: []` + `total: 25`。
     不能因为"这页没有"就说"你没提过"—— 界面还要能翻回去；空表格与"没有申请"是两件事。
  3. **参数校验真的生效**：两个控制器加 `@Validated`（没有它，`@Min/@Max` 就是死代码 ——
     v2.22.42 在保留期接口上踩过一次），于是 `size=0` / `size=101` / `page=0` 都是 **400**
     带中文说明，不再是"静默忽略、永远 200"。
  4. **计数由后端算**：新增 `GET /issue-change-requests/my/counts`、`GET /approvals/my/counts`
     （各自一句 `GROUP BY status`），返回 全部 / 待处理 / 已通过 / 已驳回 / 已撤回 / 已作废。
     界面上的页签角标、状态栏上的「待处理 N」全部改用它 —— 数字只有一个来源。
  顺带把 N+1 收掉：一页申请原来要一行一次 `selectById(issueId)`，现在 `selectBatchIds` 一次取齐。
- **修后实测（同一套造数，`measure-2246d.py`）**：
  ```
  /issue-change-requests/my                     → 本页 20 / total 25 / pages 2
  ?page=1&size=10 → 10 条   ?page=2&size=10 → 10 条（与第 1 页无交集）   ?page=3&size=10 → 5 条
  ?page=4&size=10 → 0 条，total 仍是 25
  ?page=13&size=2 → 1 条
  ?size=0 → 400「size 至少 1」  ?size=101 → 400「一次最多看 100 条」  ?page=0 → 400「page 从 1 开始」
  /my/counts → {all:25, pending:25, approved:0, rejected:0, withdrawn:0, voided:0}
  撤回一条之后 → {all:25, pending:24, withdrawn:1}（总数不动，两个格子各走一步）
  /approvals/my → 本页 20 / total 25；?page=3&size=10 → 5 条；?size=0 → 400
  一页 10 条：5378 字节 / 204ms（全量 size=100：13233 字节 / 455ms）
  ```
- **验证**: 单元测试 8 条（第 2 页从第 11 条开始 / 越界空页 total 照给 / 0 条时不查列表 /
  各状态一次算清且脏状态只进总数 / 卡已删的从统计里消失）；探针 `my-requests-paging.mjs` 50 条，
  **连跑两次都 50/50**：接口侧逐页对账（10/10/5、无交集、并集 25），界面侧在真实浏览器里翻页
  （第 2 页只剩 5 行、内容与第 1 页不重复、分页器「共 25 条」不跟着页走、筛「已撤回」时「共 1 条」），
  并用 API 给的 total 去对账「审批管理 → 我的申请」那个入口的分页器。
- **连带影响（改返回形状的现场）**: `/issue-change-requests/my` 从裸数组变成分页对象，
  两个 e2e 消费方一个坏一个没坏 —— `change-request-loop.mjs` 有 `listOf()` 兼容两种形状（51/51 照过），
  `sprint-delete-my-requests.mjs` 直接 `mine.body?.data || []` 再 `.find(...)`，崩在
  `mineRows.find is not a function`。已按**新契约**改读 `data.records`（并在注释里写明"接口变了、断言跟着改"）。
  同时 `project-members.mjs` 在全套里挂了一次 `login?expired=1` 抢跳转，单独跑 34/34 复现不了 ——
  记在这里，不当"修好了"。
- **一条顺带的纪律**: 探针的清理改到 `finally` 里，并且**不再 `.catch(() => {})` 吞掉团队删除的返回码**。
  这次就是被吞掉的返回码变成"库里怎么多了三个团队"—— 团队是软删（打墓碑），接口 200 就算清干净，
  物理残留交给 `e2e/cleanup-residue.sql`；但"成功与否"必须真的断言一次。

## v2.22.45 — 删一张卡，把它身上的历史一起删了（BUG-245~249）(2026-12-14)

> 上一轮补的是"被驳回之后能做什么"。这一轮回到更基础的一件事：**删除**。
> 界面上删卡的确认框写着「会先落到「回收站」，在那里可以恢复」，`IssueService#delete` 的上一行
> 也写着「（可在回收站恢复）」—— 但紧接着的那几十行，把这张卡的评论、附件（连磁盘文件一起）、
> 标签、版本快照、变更申请、验收记录、通知**全部物理删掉**了。
> 于是"恢复"只能恢复出一张空壳。这不是文案问题，是"删除能不能撤销"这条承诺本身不成立。
> 顺着这条线还查出四件相关的事：彻底删除不删磁盘文件、不清通知；"把子任务挂靠解除"的代码从来没生效过；
> 附件路径按进程工作目录解析；手动彻底删除不进清理台账。

### BUG-245 删卡把历史一起物理删了：回收站恢复出来是一张空壳 [High]

- **文件**: `service/IssueService.java`（`delete`）、`service/RecycleBinService.java`（`restoreIssue/restoreProject` +
  `restoreRelated`）、`mapper/RecycleBinMapper.java`（`relatedRecordsOfIssue/relatedRecordsOfProject`）、
  `dto/RecycleBinDTO.java`、`frontend/src/{views/RecycleBin.vue,views/IssueRedirect.vue,components/issue/IssueDetailDialog.vue}`、
  `test/.../service/RecycleBinServiceTest.java`（+5）、`e2e/delete-restore-history.mjs`（新增 55 条）
- **现象（修前实测，`measure-2245b.py`，dev 库 project 807 / story 13786 / 子任务 13787）**：
  1. 删卡前：评论 1 / 附件 1 / 版本 1 / 变更申请 1 / 验收 1；
  2. `DELETE /api/issues/{id}` → 200，UI 提示「可先落到回收站，在那里可以恢复」；
  3. 删卡后：**五类全部 0**，附件文件也从磁盘上消失了；
  4. `POST /api/recycle-bin/ISSUE/{id}/restore` → 200，但评论 0 / 附件 0 / 变更申请 0 / 验收 0；
     版本那一栏显示 1 —— 那是恢复时 `ensureInitialSnapshot` 重新生成的 v1，**不是**原来的历史。
- **根因**: 删卡实现里有 6 个 try/catch 块，逐个 `delete(wrapper)` 掉子表，并且调
  `attachmentService.deleteFilesByIssues(...)` 删磁盘文件。写这段时的意图大概是"删干净别留垃圾"，
  但 v2.22.41 引入回收站之后，"删"变成了"打墓碑"，这段代码没人回头改 —— 承诺（可恢复）
  和实现（物理删）朝两个方向跑，两边都写着"正确"。
- **修法**: 删卡**只打墓碑**（与 v2.22.41 删项目同口径）：清空子表删除、清空文件删除，只留
  审计 + `deleted_at/deleted_by` + 缓存失效 + WS 广播。子表数据"看不见"是因为所有读路径都先
  `requireIssue`（墓碑行的 `deleted=1` 让它 404），不是因为它被删了。
  顺带把恢复接口的话说全：恢复时先数一遍"跟着一起回来"的记录条数，回报 `restoredRelated`，
  界面提示从「已恢复「X」」变成「已恢复「X」，连同从属记录 N 条一起回来」。
- **验证**: 同一操作序列复测 —— 删卡后五类**仍是 1/1/1/1/1**、附件文件还在；恢复后五类各 1 条、
  附件能下载出**原来的正文**、变更申请仍是**驳回状态**（审批经过没被抹掉）；`restoredRelated=5`。
  单元测试把"数的是恢复前的现场"钉住（`verify(relatedRecordsOfIssue)`），探针在真实浏览器与真实
  库里跑通 55 条断言。
- **一个必须交代的口径**: 子表不再跟着父卡删，那么"待办/待审/健康度"这些**跨表聚合**会不会把
  墓碑卡的记录算进去？逐个数过：`IssueReviewService.listPendingForUser`、
  `IssueChangeRequestService.listPendingForUser`、`DeliveryAnalyticsService.loadPendingReviewIssueIds`、
  `SprintHealthService.countPendingReviews`、`WorkflowService` 的前置项统计，全部按**活着的 issueId**
  过滤（`.in(liveIssueIds)` / `issue == null → continue`），所以数字不会虚高。这条也写进了
  `AGENTS.md`，以后再加聚合要有同样的过滤。

### BUG-246 彻底删除只删行：附件文件永远留在磁盘上，通知也还指着它 [High]

- **文件**: `service/RecycleBinService.java`（`purgeIssue/purgeProject`）、`service/RecycleBinPurgeService.java`、
  `mapper/RecycleBinMapper.java`（`issueIdsOfProject`）、`db/migration/V39__recycle_purge_ledger_files.sql`、
  `dto/RecycleBinDTO.java`（`PurgeResult/PurgeRunResult/PurgeLedgerVO.removedFiles`）、
  `entity/RecyclePurgeLedger.java`、`frontend/src/{api/recycle-bin.ts,views/RecycleBin.vue}`
- **现象（修前实测）**: 对一张有附件的卡执行 `DELETE /api/recycle-bin/ISSUE/{id}`，
  返回 200、行删干净了，但**磁盘上的文件还在**；指向它的站内通知也一条没清。
  项目那条路更明显：`purgeProject` 只按表删行，项目下所有卡的附件文件全部留在 `uploads/` 里。
- **根因**: 删文件的能力早就有了（`AttachmentService.deleteFilesByIssues`，v2.22.34 为 BUG-225 写的），
  但它**只被 `IssueService.delete` 调用过** —— 也就是"软删"那条路；真正该彻底清的地方（purge）
  反而没人调它。软删在删文件、彻底删不删文件，正好和"删除能不能撤销"完全相反。
- **修法**: 把文件与通知的清理搬到 purge：`purgeIssue` 先 `deleteFilesByIssues(List.of(id))` 再删行；
  `purgeProject` 先 `issueIdsOfProject(id)` 拿到项目下**所有**（含墓碑）卡的 id，再统一清文件、清行；
  两处都把"指向这些卡的站内通知"（`related_type='ISSUE' AND related_id IN (...)`）算进 `removedRelated`，
  项目那条还一并清 `related_type='PROJECT'` 的通知。回报与台账新增 `removedFiles`（V39 给
  `recycle_purge_ledger` 加了 `removed_files`），界面提示与台账列都写出来：**磁盘上到底清没清，看得见**。
- **验证**: 实测删除后 `removedFiles=1 / removedRelated=8`（5 条从属行 + 3 条通知），文件消失、
  通知归零；项目级同样是 `removedFiles=1` 且项目下卡的文件不在了。单元测试把三条路径都钉住
  （按卡清、按项目清、通知计入条数）。

### BUG-247 删父卡时"把子任务挂靠解除"的那段代码从来没生效过 [Low]

- **文件**: `service/IssueService.java`（`delete`，已删掉那段）、`e2e/delete-restore-history.mjs`
- **现象**: 删掉父卡之后 `select id, parent_id from issues` 里，子任务的 `parent_id` **还是父卡 id**。
  注释写着「处理子任务：将子任务的 parentId 设为 null」，实际一行都没改。
- **根因**: `child.setParentId(null); issueMapper.updateById(child)` —— MyBatis-Plus 的
  `updateById` 默认 `FieldStrategy.NOT_NULL`，**null 字段直接跳过**，所以这条 update 是空操作。
  代码看起来对，跑起来什么也没做，而且不会报错。
- **修法**: 删卡改成"只打墓碑"之后，本就不该解除挂靠 —— 恢复后子任务还在原来父卡下才合理。
  所以不是把它改对，而是把它**删掉**，并在注释里写清"它以前是死代码、为什么现在也不需要了"。
  墓碑期间子任务照常在看板上（它自己没删），详情里父任务那一项会显示已删除并指路回收站。
- **验证**: 探针断言"删卡后子任务的 `parentId` 仍指向那张墓碑卡"，并断言子任务自己的详情仍 200。

### BUG-248 附件路径按"进程工作目录"解析：换个目录启动，老附件就找不到了 [Low]

- **文件**: `service/AttachmentService.java`（`resolvePath/uploadRoot`）、`controller/AttachmentController.java`、
  `backend/.../application.yml`（`mimo.upload.dir` 注释）
- **现象**: 库里存的是**相对路径**（`file_path = ./uploads/3cc8….txt`），而下载 / 单删 / 按工作项
  清文件全都是裸的 `Paths.get(filePath)` —— 相对谁取决于当时的进程工作目录。从仓库根启动 jar，
  文件落在 `<repo>/uploads/`；从 `backend/` 启动过一次，文件又落到 `<repo>/backend/uploads/`
  （这台机器上两个目录都在）。换目录启动之后，老附件"下载 404、彻底删除也删不掉"，没人知道该去哪找。
- **根因**: 路径的"根"没有唯一来源。上传时 `Paths.get(uploadDir).resolve(name).toString()` 存的是
  相对形态，读取时直接用，两边都没有把根固定下来。
- **修法**: `AttachmentService.resolvePath(filePath)` 一把尺子：相对路径**只取文件名、按上传根目录还原**，
  绝对路径原样用；根目录第一次使用时定成绝对路径（`mimo.upload.dir`，默认 `./uploads`）。
  下载、单删、按工作项清文件三处统一走它。操作手册写明"生产上把 `mimo.upload.dir` 配成绝对路径"。
- **验证**: 新老数据都能落到同一个根（实测上传后 `resolvePath` 找到文件、删卡后文件仍在、purge 后消失）。

### BUG-249 手动彻底删除不进清理台账（而台账上写着"什么时候真删了都在这儿"）[Medium]

- **文件**: `service/RecycleBinService.java`（`writeManualLedger`）、`frontend/src/views/RecycleBin.vue`
- **现象**: 回收站抽屉上写着「自动清理不是黑箱：什么时候提醒过、什么时候真删了、删掉多少行，都在这儿」，
  "清理"那一列还区分「自动 / 手动」—— 但只有定时清理那条路写台账。用户在回收站里对着一条点
  「彻底删除」，删完在台账里**查不到**；而"清理台账"这个入口本身还被藏在"自动清理已开启"的条件后面，
  这台默认配置的机器上根本点不开。
- **根因**: 台账是 v2.22.42 为**自动清理**做的，v2.22.41 的手动彻底删除走的是另一条代码路径，
  没有人把它们对齐；入口的 `v-if` 也跟着写成了 `policy.autoPurgeEnabled`。
- **修法**: 手动彻底删除成功后补一行台账（`triggerType=MANUAL`，`operatorId=当前用户`，各计数含
  `removedFiles`，`noticeReason` 写「手动彻底删除（没有提前提醒）」—— 有就更新、没有就新建，
  保证一条墓碑只有一行）；入口改成"能管理就能看"，抽屉里"未提醒"的字样本来就说清了没有提前告知。
- **验证**: 实测手动删完，`recycle_purge_ledger` 里出现 `('ISSUE', 13795, 2, 1, ...)`；探针断言台账里
  有这一行、`triggerType=MANUAL`、`removedFiles` 有值、`noticeReason` 含「手动」，并在浏览器里
  打开台账抽屉看到「文件 N」与「手动」。

## v2.22.44 — 被驳回之后，界面上一个操作都没有（BUG-243~244）(2026-12-14)

> 上一轮把变更申请的"中途"补齐了（提交有人知道、卡住能作废、人走有人收）。
> 这一轮补的是它的**出口**：一条申请被驳回 / 撤回 / 作废之后，用户下一步能做什么。
> 答案很糟：原来的卡片上没有**任何**按钮，想再提一次只能自己记住当初要改哪几项，回那张卡手打一遍。

### BUG-243 被驳回 / 作废的申请是条死路：界面空着，"重提"这条动作根本不存在 [Medium]

- **文件**: `service/IssueChangeRequestService.java`（`resubmitDraft`）、
  `controller/IssueGovernanceController.java`（`GET /issue-change-requests/{id}/resubmit-draft`）、
  `dto/IssueGovernanceDTO.java`（`ResubmitDraftVO` + `FieldDrift`）、
  `frontend/src/{types/governance.ts,api/issue-governance.ts,views/MyRequests.vue,components/issue/governance/IssueVersionPanel.vue}`、
  `test/.../service/IssueChangeRequestLoopTest.java`（+7）、`e2e/change-request-resubmit.mjs`（新增 40 条）
- **现象（修前实测，`measure-2244.py`）**：
  1. 提一条变更申请、管理员驳回之后，那条申请的 `canApprove/canWithdraw/canVoid` **全是 false**、
     `reviewerHint` 是 **null** —— 界面上"操作"那一列是空的，连"重提"这个动作都不存在；
  2. 探了三个可能的草稿端点（`/draft`、`/resubmit-draft`、`/copy`）**全 404**；
  3. 真要继续改，用户只能：记住当初要改哪几项 → 回那张卡 → 重新填一遍 → 猜着填 `baseVersion`
     （猜错就是 `409 工作项当前版本为 vN，请刷新后重新提交`）。
  4. 更糟的是这段时间**别人可能已经改过同样的字段** —— 凭记忆重提，就是拿一份过时的心智提交上去，
     要么被 `400 提交内容与当前版本一致` 挡住，要么把别人刚改的值又改回去。
- **根因**: 上一轮补的是"中途"（通知、作废、联动），这一轮之前**没有任何人问过"之后"**。
  状态机里 `REJECTED/WITHDRAWN/VOIDED` 是终态，终态之后没有"再来一次"的入口 —— 而真实工作里
  "驳回"几乎从来不是终点，只是"这次不行"。
- **修法**:
  1. **草稿接口**（`GET /issue-change-requests/{id}/resubmit-draft`）：把原申请要改的字段**原样带回**，
     并给出**现在该基于的版本**（拿它提交不会 409）、上次的驳回/作废说明（得知道自己为什么没过）。
  2. **逐项说清"现在是什么值"**（`fields[]`）：
     `UNCHANGED` 没人动过 / `DRIFTED` 提交之后被人改过（`atBase` → `atNow` 都写出来）/
     `ALREADY_APPLIED` 现在已经就是目标值 / `BASELINE_UNKNOWN` 当初那个版本查不到了
     （**不替用户断言"没人动过"**，而是让他核对一眼）。
  3. **不给点不动的按钮**：`canResubmit=false` 时说清为什么 —— "要改的字段现在已经是那个值了，不用重提"
     / "这张卡又有一条待审批的变更申请，等那条处理完再提"。待审（`PENDING`）与已通过（`APPROVED`）
     的申请直接 400 并说明理由，不假装能重提。
  4. **界面**：卡片上给「基于这条重提」（只对 `REJECTED/WITHDRAWN/VOIDED`），
     「我的申请」每行也给「重提」；点进去自动弹「提交需求变更」，字段已按**现在的值**预填，
     弹窗顶部写明"基于哪条申请重提 / 上次为什么没过 / 其中 N 项之后被人改过"，并列一张
     「字段 / 现在是什么值 / 这条申请想改成 / 情况」的表。
- **验证**: `IssueChangeRequestLoopTest` +7（草稿带回原字段与当前版本 / 已生效就明说不用重提 /
  被人改过逐项标 DRIFTED 且写出现在值 / 基线查不到时不替用户断言 / 又有一条在审就不给按钮 /
  待审与已通过不谈重提 / 工作项删了如实说没了）；探针 `change-request-resubmit.mjs` 40 条，
  其中 8 条在浏览器里：卡片上有「重提」、点「我的申请」的「重提」会跳回那张卡并自动弹窗、
  弹窗里写着"之后被人改过"和**现在**的值、标题框预填的是原申请想要的值。
- **顺手记下的限制（还没修）**：`IssueService#delete` 会把这张卡的变更申请、评论、附件、版本快照
  **一起物理删掉**，所以卡片进了回收站、再恢复回来，这些历史都不会回来。本轮只能把话说清
  （草稿接口对不存在的申请会如实说"跟着一起删掉了"）；要真修，得给这几张表补墓碑 + 恢复时按
  "同一次删除"还原 —— 和 v2.22.41 删项目那条是同一类问题，另起一轮。

### BUG-244 工作项落地页会静默吞掉别的查询参数（这条功能差点因此"点了没反应"）[Low]

- **文件**: `frontend/src/views/IssueRedirect.vue`、`frontend/src/views/MyRequests.vue`
- **现象（本轮自己踩到）**：「我的申请」点「重提」后 URL 变成
  `/projects/{pid}/board?issue={id}` —— `resubmit=` 不见了，弹窗也没出现。
  查下来是 `/issues/:id` 这个中转页 `router.replace` 时只拼了 `issue` 一个参数，
  进来的其它 query（`resubmit`、以及以后任何"带着意图"的深链）**全部被丢掉**。
- **根因**: 中转页把"我要带什么"写死在代码里（`?issue=${id}`），而不是"把我的查询原样带过去，
  只替换/补上 `issue`"。这类页面吞参数最难查：用户看到的是"我点了按钮，什么都没发生"。
- **修法**: `router.replace({ path, query: { ...route.query, issue: String(id) } })`（去掉旧的 `issue` 再加）；
  另外「我的申请 → 重提」在拿到 `projectId` 时直接去看板地址（`?issue=` 是打开详情的既定约定），
  少走一次中转。
- **验证**: 探针断言"点重提之后 URL 里同时有 `issue=` 和 `resubmit=`"、并且弹窗真的出现。
- **顺带修的探针脆弱点（不是放宽超时）**: 跑整套时 `main-chain` 的"管理员验收通过"随机 50% 失败。
  查下来不是产品问题，是探针按 `.dash-row` + 文字找行 —— 而工作台的「我的项目 / 我的任务 / 待我处理」
  **都用 `.dash-row`**，三块面板异步分批填充，DOM 顺序会变，于是随机点到"我的任务"里同一张卡。
  改成收窄到「待我处理」面板后连跑 3 次全绿。还有一处同类问题：`sprint-delete-my-requests` 的
  「列表里能看到自己提交过的记录」在整套里随机失败 —— 「我的申请」是先渲染骨架再异步拉列表，
  探针在"表格还是空的"那一刻就读了 `innerText`；读之前先等 `.el-table__row` 出现，连跑 3 次全绿。另外记一笔：探针快速开关浏览器上下文会把 vite 5 的
  HMR socket 打成未捕获的 `ECONNRESET`、dev server 直接退出（之后所有探针 `ERR_CONNECTION_REFUSED`）
  —— 跑整套前先确认 5173 在听。两条都写进 `e2e/README.md` 的「写探针时踩过的坑」。

## v2.22.43 — 变更申请提完之后，没有任何人知道（BUG-241~242）(2026-12-12)

> 上一轮做完回收站与保留期，这一轮回到"协作闭环"本身：变更申请这一整条链，
> 提交之后**没有通知**、卡住之后**没有出路**、人走了之后**没人收拾**、界面上**对所有人显示所有按钮**。
> 四条问题都先量再修（`measure-2243.py` / `measure-2243b.py`，全部在开发库上复现过）。

### BUG-241 变更申请是一条断链：提交没人知道、卡住没出路、人走了没人收 [High]

- **文件**: `service/IssueChangeRequestService.java`（提交时通知、`can*` 判定、`voidRequest`、`listMine(status)`）、
  `service/ChangeRequestCleanupService.java`（新增：作废 + 离职联动 + "谁能审"名单）、
  `service/UserAdminService.java`（停用/删号时联动作废）、`controller/IssueGovernanceController.java`
  （`PUT /issue-change-requests/{id}/void`、`GET .../my?status=`）、`dto/IssueGovernanceDTO.java`
  （`ChangeRequestVO` 五个新字段 + `VoidRequest`）、
  `frontend/src/{types/governance.ts,api/issue-governance.ts,views/MyRequests.vue,components/issue/governance/IssueVersionPanel.vue}`、
  `test/.../service/{ChangeRequestCleanupServiceTest,IssueChangeRequestLoopTest}.java`（新增 20 条）、
  `e2e/change-request-loop.mjs`（新增 51 条）
- **现象（修前，全部实测）**：
  1. `POST /issues/{id}/change-requests` 返回 200，但**申请人和管理员各收到 0 条通知** ——
     审批人只有主动去翻「审批」页才可能看到，申请人则以为"提交了就有人在管"。
  2. 同一条卡再提一次 → `409 该工作项已有待处理的变更申请`。这张卡从此**焊死**：谁都改不了。
  3. 申请人被停用（离职）之后，那条 PENDING **一直留着**。`withdraw` 只允许申请人本人
     （`403 只能撤回自己提交的变更申请`），而他登不进来了；管理员唯一能做的是"替他批了"
     （等于**在申请人不在场的情况下把变更应用到卡上**）或"替他驳了"（等于**替他做了不该做的判断**）。
     中间那条最中性的路 —— 作废 —— 根本不存在。
  4. 工作项「版本与变更」里那张卡片，对**所有人**都摆着「撤回 / 通过 / 驳回」。
     点下去才知道 403。界面在撒谎：它不是描述"你能做什么"，而是描述"这个功能存在"。
- **根因**: 这条链当初只做到"能提交、能审"这两头，中间**交接**的部分从来没写：
  谁该知道（通知）、谁配做（判定下沉到后端）、做不了怎么办（中性收尾）、人没了怎么办（联动）。
  四个缺口指向同一个设计缺陷：**"能做什么"这件事只有前端在猜**。
- **修法**:
  1. **提交就通知**：`notifyReviewers` 给"现在该管这条申请的人"（项目负责人 + 报告人 + 团队里带
     `team.manage` 的人，去重、排除申请人自己）各发一条 `ISSUE_CHANGE_REQUESTED`，
     正文写清"改了什么字段、从什么改成什么、理由是什么"。
  2. **"能做什么"由后端算**：`ChangeRequestVO` 新增 `canApprove` / `canWithdraw` / `canVoid` /
     `applicantActive` / `reviewerHint`。判定和 `approve` / `withdraw` 用的是同一份代码，
     界面照抄 —— 不再出现"给了按钮再 403"。
  3. **明说谁在管**：`reviewerHint` 写「会收到通知的审批人：A、B」；一个都没有时**明说没有**
     （「报告人和项目负责人都是申请人本人，团队里也没有其他管理员…要么让管理员作废它，
     要么把项目负责人换成别人」）。让人干等是另一种撒谎。
  4. **作废（VOIDED）**：`PUT /api/issue-change-requests/{id}/void`，必须写原因。
     能作废的是管得着这个项目的人（系统管理员 / 项目负责人 / 团队管理员），
     申请人自己不行（那叫撤回，报错会指路）。作废**不通过也不驳回**，只把被它焊住的那张卡解开；
     留审计 `CHANGE_VOIDED`，通知申请人「这条不算通过也不算驳回，那张卡现在可以重新提交」。
  5. **人走了自动收尾**：`UserAdminService.disable` / `doDelete` 调用
     `ChangeRequestCleanupService.voidPendingOfUser`，把他名下所有 PENDING 作废，
     审计里写清"并作废了他名下 N 条待审变更申请"。
  6. **界面**：卡片按钮改成 `v-if="item.canWithdraw / canApprove / canVoid"`，
     一个都没有时写「这条申请由 X 提交，你没有处理它的权限」；补「作废」按钮（要填原因）；
     待审时显示 `reviewerHint`，申请人是停用状态时打「申请人已停用」标签。
- **验证**: `ChangeRequestCleanupServiceTest`(8) + `IssueChangeRequestLoopTest`(12) 全绿（后端 425 → 445）；
  `e2e/change-request-loop.mjs` 51/51，其中 6 条是浏览器里真的点开那张卡比的：
  负责人看得到「通过 / 作废」看不到「撤回」，申请人看得到「撤回」看不到「通过 / 驳回 / 作废」。

### BUG-242 「我的申请」把待审、通过、作废混成一条越用越长的列表 [Low]

- **文件**: `controller/IssueGovernanceController.java`（`my?status=`）、`service/IssueChangeRequestService.java`
  （`listMine(userId, status)`）、`frontend/src/{api/issue-governance.ts,views/MyRequests.vue}`
- **现象（修前）**：页面把所有自己的申请按时间倒序一铺到底，没有状态筛选。
  "我还有几条在等人处理"这个问题只能靠眼睛数，一旦有几十条历史就没法用了。
  作废这一新状态也需要自己的一栏（否则它只能混在"全部"里）。
- **根因**: 列表接口只有"全部"一种视图，页面照抄，没人问过"用户来这里到底想解决什么"。
- **修法**: 后端 `status` 参数（大小写不敏感，空 = 全部），前端加状态筛选条
  （全部 / 待处理 / 已通过 / 已驳回 / 已撤回 / 已作废），「审批人」一列待审时显示
  `reviewerHint` 而不是笼统的"还没人处理"。
- **验证**: 探针里三条断言（带状态返回全部 / VOIDED 只有作废 / PENDING 只有待审）+
  浏览器里筛「待处理」看得到刚提那条、筛「已作废」时它不再出现。

## v2.22.42 — 「还剩 30 天」这句话没有任何东西在管（BUG-238~240）(2026-12-12)

> 上一轮的回收站只在界面上写「还剩 N 天 · 不自动清理」，因为**确实没有清理**。
> 这一轮把那句话兑现：策略、预告、台账、预览、幂等，一样不落。

### BUG-238 保留期只是一句提示，没有任何东西在管它 [High]

- **文件**: `db/migration/V38__recycle_purge_ledger.sql`、`entity/RecyclePurgeLedger.java`（新增）、
  `mapper/RecyclePurgeLedgerMapper.java`（新增）、`mapper/RecycleBinMapper.java`（加"过期"取数）、
  `service/RecycleBinPurgeService.java`（新增）、`job/RecycleBinPurgeJob.java`（新增）、
  `controller/RecycleBinController.java`（三个新端点 + 台账）、`dto/RecycleBinDTO.java`（策略/计划/结果/台账）、
  `service/RecycleBinService.java`（拆出"系统身份清理" `purgeAsSystem`）、`MimoApplication.java`（`@EnableScheduling`）、
  `application.yml`（`mimo.recycle-bin.*` 四项配置）、
  `frontend/src/{api/recycle-bin.ts,views/RecycleBin.vue}`、
  `test/.../service/RecycleBinPurgeServiceTest.java`（新增 14 条）、`e2e/recycle-retention.mjs`（新增 55 条）
- **现象（修前）**：回收站列表里每条都写着 `retentionDays=30 / daysLeft=30`，界面上也写着"还剩 30 天"，
  但**全仓库没有任何代码读这个数去删东西**（`@Scheduled` 一处都没有，`MimoApplication` 也没开
  `@EnableScheduling`）。也就是说这句"还剩 30 天"是**未来式**：它在描述一件永远不会发生的事。
  更糟的是它是"安全的谎"—— 用户会以为"反正到期会被清掉，我不用管"，然后回收站里堆到几万条。
- **根因**: v2.22.41 只做了"读得出来"，没做"管得着"。而"到期自动删数据"这件事，比"删"更难的是
  **删之前要让相关的人知道、删之后要说得清删了什么** —— 这两件事没有，就不该做自动删除，
  当时的选择（关掉并如实写"不自动清理"）是对的，但活只干了一半。
- **修法**（把"自动删数据"该有的东西补齐，再打开开关）:
  1. **策略**（`GET /purge-policy`）：开关、保留几天、提前几天提醒、cron、下次执行时间、
     已经过期几条。**默认关**（`auto-purge-enabled=false`）：升级之后自己开始删数据不是特性。
     关着时 `nextRunAt` 返回 null —— 界面就不会写出"将于 X 点自动清理"这种不存在的承诺。
  2. **预告**（`notice-days`，默认提前 3 天）：到期前给项目负责人发一条通知「快被清掉了，还剩 N 天」，
     **同一行只发一次**（靠台账的 `noticed_at` 去重，不是靠内存）。
  3. **台账**（`recycle_purge_ledger`，一行 = 一条墓碑）：`noticed_at` / `purged_at` /
     `trigger_type`（AUTO/MANUAL）/ 操作人 / 连带删掉多少行。唯一键 `uk_target` 兼做**幂等锁**：
     定时任务重跑、手动"现在清一次"和定时撞上，都不会清第二遍。
  4. **预览**（`GET /purge-plan`、`run-purge?dryRun=true`）：删之前先能看清"会删掉哪几条、过期几天、
     提醒过没有"。这才叫"可解释的自动删除"。
  5. **只清 `deleted_at` 有值的**：老墓碑（没有删除时间）算不出保留期，一律不动 ——
     宁可让它一直留着，也不凭猜把它删了。
  6. **手动"现在清一次"只给系统管理员**：它以系统身份跨团队执行，团队管理员能让它清自己团队的，
     却没法阻止它清别人团队的，所以不给。
- **一条顺手量出来的反直觉事实**：手动清理接口支持 `olderThanDays`（把保留期临时按 N 天算，
  运维/验证用）。第一次拿 `0` 去跑，**把库里 201 条历史墓碑全清了** —— 这不是 bug，是"0 天"的字面意思；
  但它说明这类接口必须写清语义，否则运维会拿它当"清一点点"用。

### BUG-239 参数校验写在注解上，但一条都不会触发 [Medium]

- **文件**: `controller/RecycleBinController.java`
- **现象（修前）**：`GET /api/recycle-bin?size=0` **返回 200**（默默按默认值跑），
  而代码上明明写着 `@Min(1) @Max(100)` 和「回收站一次最多看 100 条」的中文消息。
- **根因**: 方法参数上的 `@Min/@Max` 要靠类上的 `@Validated` 才会被 Spring 校验；
  这个控制器**没加** `@Validated`（仓库里另外 5 个控制器都加了）。于是那几条中文消息是**死代码** ——
  既不拦参数，也永远不显示。探针里加了一条 `?size=0 → 400` 才把它照出来。
- **修法**: 类上补 `@Validated`，越界立刻 400 并给出那句中文消息；探针留一条 `?size=0` 的断言当尺子。

### BUG-240 e2e 里"关掉新手引导"的写法是假的，遮罩一直盖在页面上 [Medium]

- **文件**: `e2e/*.mjs` 里 29 个探针（真实形状见 `frontend/src/composables/useTour.ts`）
- **现象**：探针里普遍写着
  `localStorage.mimo_tour_state = JSON.stringify({ welcome: 'done', board: 'done', collab: 'done' })`。
  这**不会**被 `hasSeen()` 认成"看过" —— 真实的形状是
  `{ welcome: { status: 'done', v: TOUR_VERSION(=2), at } }`，`hasSeen` 判的是 `s.v === 2`。
  于是每次打开页面，`maybeAutoTour` 照样启动引导，driver.js 的整屏 SVG 遮罩留在 DOM 里
  （`body.driver-active`）。以前没暴露，是因为探针只读文本、不点按钮；
  这一轮第一个"去点页面上的按钮"的探针当场被挡住 —— `elementFromPoint` 命中的不是按钮，
  而是那块 `svg.driver-overlay` 的 `<path>`，点了 15 秒点不动。
- **根因**: 探针在**假装**应用状态，而假装用的是应用根本不认的格式。等于没关，
  而且"没报错"让它看起来关了 —— 这正是"探针自己骗自己"的典型。
- **修法**: 29 个探针统一改成真实形状（`Object.fromEntries(['welcome','board','collab']...)`），
  除 `tour.mjs`（它测的就是引导本身，不能替它关）。改完全量探针 19/19 通过。

### 证据

- **单测**：全套 `mvn test` **425 项全绿**（新增 `RecycleBinPurgeServiceTest` 14 条：开关关着绝不动手、
  策略如实（关着不给 nextRunAt）、计划逐条标过期/剩余天数、预览不删不发通知、真跑写台账与审计、
  台账说清过的重跑跳过、父项目先被清导致子行已不在记"跳过"、到期前 3 天提醒一次、
  已经提醒过的不重复打扰、清理完给负责人留通知、"现在清一次"只给系统管理员）。
- **新探针 `e2e/recycle-retention.mjs`（55 条）**：55/55。守的事实 ——
  默认没开自动清理且**不给下次执行时间**；关着的时候界面写"未开启 · 数据不会自己消失"；
  计划里能看见"哪一条、过期几天、还剩几天、提醒过没有"；预览一条都没删；
  普通成员看不到策略、点不动"现在清理一次"（403 并说清为什么只给系统管理员）；
  `?size=0` 真的 400；真跑之后墓碑没了、恢复 404、项目与迭代都查不到；
  **台账一条能追回来**（什么时候删的 / 手动还是自动 / 谁点的 / 连带删了几个工作项与看板列 /
  没提前通知会如实写"未提前通知"）；审计留了一条运行级 `PURGE_RUN`；再跑一次计划里没有它了。
- **全量 `node e2e/run-all.mjs --probes`**：18 套 219 检查点 + **19 探针**全绿。
- `vue-tsc` / `check-unstyled` / `theme_literals` / 乱码扫描 / `buglog_stats --check` 均通过。

### 还没做（明确记下来）

- **按团队分别配保留期**：现在 `retention-days` 是全局一个数。要做就得有"策略表 + 谁能改"，
  而这轮的重点是"删之前有预告、删之后有台账"，不顺手加。
- **清理失败的重试队列**：现在失败只记 `skipped` + 日志。要做得有"重试次数 + 失败台账"，
  否则失败会被静默吞掉；但目前 `purgeAsSystem` 只有"已经不在"这一种失败，记 skipped 是准确的。
- **台账的导出与清理**：台账只增不减。给管理员一个"导出 CSV"和"归档 90 天前"的功能更完整。

## v2.22.41 — 删除之后没有退路，而且"删"这件事本身就是半砍（BUG-236~237）(2026-12-11)

> 这一轮问的是"**删错了怎么办**"。量出来的答案不是"没有恢复入口"，而是更糟：
> **数据已经被砍了一半，补入口也救不回来**。

### BUG-236 删项目 = 软删项目 + 硬删它的看板列/迭代/成员，恢复了也是个空壳 [High]

- **文件**: `backend/.../entity/{Project,Sprint,Issue}.java`（补 `deleted_at` / `deleted_by`；迭代补 `deleted` + `@TableLogic`）、
  `db/migration/V36__recycle_bin.sql`、`db/migration/V37__recycle_bin_precise_deleted_at.sql`、
  `service/RecycleBinService.java`（新增）、`controller/RecycleBinController.java`（新增）、
  `dto/RecycleBinDTO.java`（新增）、`mapper/RecycleBinMapper.java`（新增）、
  `service/{ProjectService,SprintService,IssueService}.java`（删除改成成套软删 + 盖章）、
  `test/.../service/RecycleBinServiceTest.java`（新增 13 条）、
  `frontend/src/{api/recycle-bin.ts,views/RecycleBin.vue,router/index.ts,components/layout/MainLayout.vue,assets/icons/nav-trash.svg}`、
  `e2e/recycle-bin.mjs`（新增 74 条）、`e2e/run-all.mjs`（注册）
- **现象（修前，实测）**：造一个团队 + SCRUM 项目 + 迭代 + 两张卡，`DELETE /api/projects/{id}` 返回 200「项目已删除」。
  然后直接数库：

  | 表 | 修前删完还剩几行 |
  |---|---|
  | `projects` | 1 行，`deleted = 1`（软删） |
  | `board_columns` | **0**（物理删了） |
  | `sprints` | **0**（物理删了） |
  | `project_members` | **0**（物理删了） |
  | `issues` | 2 行，`deleted = 1`（软删） |

  也就是说：**今天补一个"恢复项目"的接口也没用** —— 恢复出来的会是一个没有列、没有迭代、没有成员的空项目，
  而那两张卡还指着已经被物理删掉的列和迭代。而界面上项目列表的删除确认框写的是
  「此操作不可恢复」—— 半真半假：项目行确实还在库里，但"剩下那一半"也回不来了。
  迭代更彻底：`sprints` **根本没有墓碑字段**，删了就是 `DELETE`。
- **根因**: 三条删除路径各自为政，语义互相矛盾 ——
  `deleteProject` 软删项目、软删工作项，却**硬删**了看板列/成员/报告/迭代；
  `deleteSprint` 硬删迭代**连燃尽快照和交付日快照一起砍**；
  `IssueService#delete` 只靠 `@TableLogic` 把 `deleted` 置 1，**不写时间和人**。
  于是"删了什么、能不能救"没有一处说得清。
- **修法**（三层）:
  1. **数据模型**：`projects` / `issues` 补 `deleted_by`（`projects` 另补 `deleted_at`），
     `sprints` 补 `deleted` / `deleted_at` / `deleted_by` 并加 `@TableLogic` —— 迭代终于有墓碑了。
  2. **删除动作改成成套软删**：删项目只打墓碑、**一行子表都不砍**，给名下工作项与迭代盖
     「同一个时间戳 + 同一个操作人」；删迭代只打墓碑，**快照留着**（否则恢复回来是个没有历史的空壳）；
     删工作项补盖「谁、何时」。
  3. **回收站**（`/api/recycle-bin`）：列出来（项目 / 迭代 / 工作项三类，带删除人、删除时间、剩余保留天数）、
     恢复现场、彻底删除。恢复项目时按"同一个时间戳 + 同一个人"精确还原那次删除带走的工作项与迭代 ——
     **不会**把用户早先单独删掉的卡一起复活。
- **两条刻意的边界**（都写进界面了）:
  - **保留期只用来提示，到期不自动清理**（没有定时任务就不在界面上承诺自动清理）；
  - **彻底删除只给系统管理员 / 团队管理员**，项目负责人也不行 —— 恢复是"撤销"，谁管这个项目谁就该能做；
    彻底删除是把数据删没了，不能只凭"他是负责人"。
- **一并改掉的假话**:
  - 项目列表的「此操作不可恢复」→ 「它名下的工作项和迭代会一起进「回收站」，在那里可以整份恢复」；
  - 工作项删除的「删除后不可恢复」→ 「删除后会先落到「回收站」，在那里可以恢复」；
  - 迭代删除后的提示补上「可在「回收站」里恢复」。

### BUG-237 同一秒里删两次，恢复项目时把用户单独删掉的卡也复活了 [High]

- **文件**: `db/migration/V37__recycle_bin_precise_deleted_at.sql`
- **现象（本轮自己写出来、被探针当场抓到的）**：`deleted_at` 原本是 `DATETIME`（0 位小数）。
  探针里"单独删掉卡 A → 删掉整个项目 → 恢复项目"是**同一秒内**的三步，结果
  `restoredIssues = 2`（应该是 1）—— A 和 B 的 `deleted_at` 完全一样，于是"按时间戳精确还原"
  把 A 也一起复活的。**用户会看到自己早就删掉的卡突然又回到看板上。**
- **根因**: 用**秒级**时间戳当"同一次删除"的指纹。数据库列类型决定了精度，Java 侧的 `LocalDateTime`
  有微秒也没用 —— 落库就被截断到秒。
- **修法**: 三张表的 `deleted_at` 改成 `DATETIME(6)`，指纹精确到微秒；探针里那条"同一秒内删两次"
  的用例留着，就是这条的回归尺子。

### 证据

- **单测**：全套 `mvn test` **411 项全绿**（新增 `RecycleBinServiceTest` 13 条；`SprintServiceTest` 三条改成软删口径 ——
  它以前verify的是"删掉快照 + `deleteById`"，现在必须verify"只打墓碑、快照不许删"）。
- **新探针 `e2e/recycle-bin.mjs`（74 条）**：74/74。守的事实 ——
  删掉的项目在回收站里能看见**且说清"谁删的、什么时候、还剩几天"**；
  **恢复回来是完整的**（看板列数一致、迭代回来、两张卡回来、成员关系还在 —— 这条就是"删除没砍数据"的证据）；
  恢复只还原"同一次删除带走的"（同一秒内删两次也一样，见 BUG-237）；
  单独删的卡能恢复，删掉的迭代能恢复且燃尽数据还在；
  类型写错 → 400 并列出可选值；墓碑不在 → 404 并说"可能已被彻底删除"；
  普通成员恢复别人的 → 403 且说清靠什么身份；他自己的回收站里**看不到别人的**（0 条），管理员看得见；
  彻底删除逐项回报删了多少行、删完连回收站都查不到、审计留一条 `PURGE`；
  界面上「回收站」这一页能打开、页签带真实计数、列表里看得见墓碑、页面上写明"到期不会自动清理 / 彻底删除不可恢复"。
- **全量 `node e2e/run-all.mjs --probes`**：见下节实测（探针 17 → 18）。
- `vue-tsc --noEmit` / `check-unstyled` / `theme_literals --check` / 乱码扫描 / `buglog_stats --check` 均通过。

### 实测出来的一个反直觉结论（写在这里，免得下次又猜）

**删除不释放 key**：把项目 `RB1234X` 删掉之后，拿同一个 key 建新项目仍然被唯一键挡住（409）。
所以"恢复一个项目会不会和活着的项目撞号"——不会，撞号这条路在数据层就被堵死了；
`RecycleBinService` 里那道 key 校验是**防御性**的，不能声称自己是唯一防线（探针里也这么写）。

### 没做的事（明确记下来）

- **不做自动清理**：界面写明"保留期只是提示，到期不会自动清理"。要做就得有定时任务 + 谁被清掉的告知，
  这轮不顺手加。
- **看板列 / 成员关系不进回收站**：它们不是独立对象，而是项目的组成部分 —— 恢复项目就回来了，
  单独"恢复一个看板列"没有意义。
- 既有技术债照旧开着：`IssueService#delete` 吞异常、`SprintService` 部分写方法缺 `@Transactional`、
  `IssueVersionService#recordCurrent` 的 +1 竞态、Wiki `viewCount` 丢失更新、
  `run-all` 可报失败但不打 FAIL 行、`presence.mjs` 360s 挂住、「我的申请」缺筛选与分页、
  迭代/交付快照孤儿行缺常驻体检、交接的 `moveMemberships` 分支没有探针覆盖。

## v2.22.40 — 完成迭代 = 什么都没做，以及「已完成」的卡被当成没做完（BUG-234~235）(2026-12-11)

> 这一轮从"迭代怎么收场"开始：一个迭代跑完了，里面没做完的卡去哪？量出来的答案是
> **哪都不去** —— 它们继续挂在一个 `COMPLETED` 的迭代上，而界面上那句确认框写着
> 「完成后未完成的任务将回退到 Backlog」。查这条路的时候又撞出第二个问题：
> **模板建出来的项目，看板列的 `is_terminal` 全是 NULL**，于是所有"按字段判定"的 SQL
> 都把「已完成」列上的卡算成"还没做完"。

### BUG-234 点「完成」只翻状态位：未完成的卡永远留在已结束的迭代上 [High]

- **文件**: `backend/.../service/SprintService.java`（`complete` 重做）、`controller/SprintController.java`、
  `dto/SprintDTO.java`（`CompleteRequest` / `CompleteResult` / `ClosingPreviewVO`）、
  `mapper/IssueMapper.java`（`openIssueIdsOfSprint` / `countDoneIssuesOfSprint`）、
  `test/.../SprintServiceTest.java`（+7）、`frontend/src/api/sprint.ts`、`frontend/src/views/SprintView.vue`、
  `e2e/sprint-close.mjs`（新增 54 条）、`e2e/run-all.mjs`（注册）
- **现象（修前，实测）**：造一个迭代，放 2 张未完成 + 1 张已完成的卡，点「完成」：

  | 期望 | 修前实测 |
  |---|---|
  | 未完成的卡退回 Backlog（界面这么说的） | **`sprint_id` 还是那个迭代**，两张卡既不在 Backlog 也不在下个迭代 |
  | 完成这一步应该告诉我"几个活没做完、去哪了" | 只回一句「Sprint 已完成」，`Result<Void>`，一个数字都没有 |
  | 已结束的迭代不该继续出现在"未完成"口径里 | 迭代页/燃尽图/交付分析继续把它们算在这个迭代上 |
  | 一个迭代只能收一次场 | 再调一次 `complete` 还是 200「Sprint 已完成」（静默成功） |

- **根因**: `completeSprint` 方法体一共三行 —— `is_active=0`、`status=COMPLETED`、`updateById`。
  它**只改了自己的状态，没管里面的人**。更糟的是仓库里本来就有一个"带迁移"的实现
  （`completeSprintWithMigration`，前端 `api/sprint.ts` 也封装了），但**没有任何界面调用它** ——
  属于"写好了没接上"的死代码。而这条死代码自己也有问题：没给目标迭代时它会把每张卡
  **搬回第一列并把 status 改成 TODO**，等于收个迭代捎带手重排了看板，界面上一个字没说。
- **修法**:
  1. `complete(id, request, operatorId)`：先数清"未完成几个 / 已完成几个"（判据同看板终态列），
     再按 `moveTo` 决定去向 —— **BACKLOG**（默认，退回 Backlog）/ **NEXT**（本项目下一个未开始的迭代）/
     **TARGET**（指定迭代，必须同项目、不是自己、没完成）/ **KEEP**（明确选择留在本迭代）。
     回报 `openIssueCount / doneIssueCount / movedIssueCount / keptIssueCount / movedTo / targetSprintName`。
  2. **不搬看板列**：收场只解决"这些活归哪个迭代"，卡在哪个列是看板的事。
  3. **幂等**：已完成的迭代再收一次 → 409「已经完成过了」，不静默成功。
  4. 完成时拍一张交付快照（收场那一刻的数字要能被复算），审计记一条 `SPRINT/COMPLETE`，detail 带真实条数。
  5. 老接口 `complete-migration` 变成同一段代码的委托（`targetSprintId` → `TARGET`，不传 → `BACKLOG`），
     两套语义合并成一套。
  6. 界面：点「完成」先调 `GET /sprints/{id}/closing-preview` 拿**后端给的**数字和"有没有下个迭代"，
     再弹三选一；没有下个迭代时那个选项是**灰的并写明原因**（不给你一个点不动的按钮）。
  7. 顺手修掉 `deleteSprint` 那句不实提示（原文写「完成会把未完成的卡退回 Backlog」——
     在修之前它是假话；现在默认确实如此，但还有别的去向，所以改成如实描述）。

### BUG-235 模板建出来的看板列没有 `is_terminal`，于是"已完成"被算成没做完 [High]

- **文件**: `service/ProjectService.java`、`service/DemoDataService.java`（建列时写字段）、
  `db/migration/V35__board_column_terminal_backfill.sql`（回填）、
  `test/.../util/BoardColumnRulesTest.java`（新增 3 条）
- **现象（修前，实测）**: 新建 SCRUM 项目 → 库里三列 `is_terminal` 全是 `NULL`
  （`SELECT COUNT(*) FROM board_columns WHERE is_terminal IS NULL` = 6，含老项目）。
  看板本身看着一切正常 —— 因为 `BoardColumnRules.isTerminal` 对 NULL 会**按列名兜底**
  （名字含 完成/done/关闭/closed 算终态）。但**任何直接按字段判定的 SQL** 都得到相反结论：
  - 我在 BUG-234 里写的第一版取数（`(c.is_terminal IS NULL OR c.is_terminal = 0)`）当场量出
    `openIssueCount=3 / doneIssueCount=0`（应该是 2 / 1），探针直接红在这一条上；
  - 同一套写法还有四处早已存在（`countOpenByAssigneeGlobal` / `openProjectIdsOfAssignee` /
    `reassignOpenIssuesGlobal` / `clearAssigneeOfOpenIssuesGlobal`）—— 也就是说
    **v2.22.38 的"删账号前提示他还有 N 个未完成"、v2.22.39 的"交接 N 个工作项"
    在模板项目上都会把已做完的活算进去**：交接会把已经完成的卡也转给接手人，
    而"交接了 3 个工作项"这个数字是假的。
- **根因**: V28 迁移给**当时已存在**的列回填过一次 `is_terminal`，但之后新项目的默认列是
  `ProjectService#createDefaultColumns` / `DemoDataService` 插进去的，**这两处从来没写过这个字段**
  （只有手建列 `BoardService#createColumn` 和工作流投影 `WorkflowService` 会写）。
  于是库里不断长出 NULL 列，"列名兜底"从"临时保险"变成了"日常依赖"。
- **修法**: 三层一起补 ——
  1. **写入侧**：建默认列时按同一套规则写 `is_terminal`（`BoardColumnRules.isTerminalName` 判名），
     新数据不再产生 NULL；
  2. **存量侧**：`V35` 迁移把遗留 NULL 按同一套规则回填（与 V28 同规则，升级当天口径不变），
     开发库实测 `still_null` 由 6 → **0**；
  3. **规则侧**：新增 `BoardColumnRulesTest`（3 条）把"显式标记优先 / 为 NULL 时按列名兜底 / 空列算非终态"
     钉住 —— 这条规则只允许有一处，别的语言（SQL）想复述它就会走样，所以它自己必须有尺子。

### 证据

- **单测**：全套 `mvn test` **398 项（47 个测试类）全绿**（`SprintServiceTest` 8 → 15，新增 `BoardColumnRulesTest` 3 条）。
- **新探针 `e2e/sprint-close.mjs`（54 条）**：54/54 通过。守的事实 ——
  预检给出的数字是真的（未完成 2 / 已完成 1 / 有下个迭代）；默认去向退回 Backlog 且
  `movedIssueCount=2`、**已完成的那张卡留在本迭代**、**看板列不动**；
  选 NEXT 且确有下个迭代 → 卡真进了那个迭代；选 NEXT 但后面没有迭代 → **409 且一张卡都不许动**；
  选 KEEP → 回报 `keptIssueCount=1` 且卡留下；移到别的项目的迭代 → 被拒且卡没被搬走；
  非法去向 → 400 并列出可选值；已完成的迭代再完成 → 409；
  完成时拍快照、审计一条 `SPRINT/COMPLETE` 且 detail 带真实条数；
  老接口 `complete-migration` 与新接口同口径（**不再把卡搬回第一列**）；
  界面上点「完成」弹的是真选择框（三选一 + 真实数字 + "不会动看板列"），
  **不再出现那句假话**，点下去之后迭代真的 `COMPLETED`。
- **全量 `node e2e/run-all.mjs --probes`**：见下节实测（探针 16 → 17）。
- `vue-tsc --noEmit` / `check-unstyled` / `theme_literals --check` / 乱码扫描 / `buglog_stats --check` 均通过。

### 做的时候探针自己错了两次（都记下来）

1. 「已完成卡3 仍留在本迭代」这一条第一版**绿得莫名其妙**：我用 `POST /issues/query` 的 `records`
   去找那张卡，而它自己的口径里未必包含终态卡 → `find` 返回 `undefined` → 而
   `undefined?.sprintId === undefined` 又满足 `== null`，断言"通过"了。改成单张直取
   `GET /issues/{id}` 之后才发现是假的（这也是为什么现在每条都写了 `期望值`）。
2. 「移到别的项目的迭代被拒」第一版拿**同项目**的另一个迭代来测，等于没测。
   改成真造第二个项目 + 它自己的迭代，才量出 400 与"不是这个项目里的迭代"。

### 没做的事（明确记下来）

- **没有"自动把未完成项滚进下个迭代"**：滚到哪是人的决定（下个迭代可能已经排满了），
  所以默认退回 Backlog，NEXT 必须显式选。
- **没有改"完成迭代要不要顺带停工计时器"**：卡上的 `in_progress` 计时与迭代无关，这轮没碰。
- 既有技术债照旧开着：`IssueService#delete` 吞异常、`SprintService` 五个写方法缺 `@Transactional`
  （`complete` 这轮已加）、`IssueVersionService#recordCurrent` 的 +1 竞态、Wiki `viewCount` 丢失更新、
  `run-all` 可报失败但不打 FAIL 行、`presence.mjs` 360s 挂住、「我的申请」缺筛选与分页、
  迭代/交付快照孤儿行缺常驻体检、交接的 `moveMemberships` 分支没有探针覆盖。

## v2.22.39 — 停用了还在给他派活 + 人走了活没人接（BUG-233）(2026-12-11)

> 上一轮补的是"人怎么离开"，收尾时我自己在文档里写了一句「**没做停用后自动改派**：
> 停用只是不许登录，不是离职交接；交接由人决定」。这一轮就是去量那句话的后果 ——
> 量出来的结论是：**交接这个动作根本不存在**，而且**停用的人照样能被派活**。
> 也就是说，上一轮关上了门，但门里面的活还在一张一张往一个进不来的人身上堆。

### BUG-233 停用只关了门：进不来的人还在接新活，他手上的活也没人接 [High]

- **文件**: `backend/mimo-app/.../service/IssueService.java`（`validateAssignee`）、
  `service/UserAdminService.java`（新增 `handover`）、`controller/UserAdminController.java`、
  `controller/UserController.java`（`/user/search` 口径）、`mapper/IssueMapper.java`（两条交接语句）、
  `dto/UserAdminDTO.java`（`HandoverRequest` / `HandoverResult`）、`dto/UserDTO.java`（`UserSearchVO.status`）、
  `dto/IssueDTO.java`（`IssueVO.assigneeStatus`）、`service/BoardService.java`、`service/IssueService.java`（填状态）、
  `frontend/src/views/UserManage.vue`（交接入口 + 弹窗）、`api/user-admin.ts`、
  `components/issue/task/TaskCard.vue`、`components/issue/bug/BugCard.vue`、`types/index.ts`、
  `test/java/com/mimo/service/UserAdminServiceTest.java`（+5 条，顺手修掉"必须和别人一起跑才绿"）、
  `e2e/handover.mjs`（新增 39 条）、`e2e/run-all.mjs`（注册）
- **现象（修前，实测）**:

  | 场景 | 期望 | 修前实测 |
  |---|---|---|
  | 把一个已被停用的账号设为新工作项的指派人 | 拒绝，并说清"他被停用了" | **http=200 操作成功** —— 这张卡此后永远没人动，界面上一个字不说 |
  | 打开"选一个人"的下拉（`GET /api/user/search`） | 只列还能进来的人 | 把**已停用的账号也列出来**，而且返回体里**没有 `status` 字段**，界面连"他停用了"都判断不了 |
  | 看板上那张卡的指派人 | 能看出这人已经进不来 | 只显示一个名字，看板看起来一切正常 |
  | 员工离职，把他名下的 8 张卡交给同事 | 一个动作转完 | **没有这个动作**；删除账号只能把卡改成「未指派」，项目负责人得一张一张手动认领 |

- **根因**: 上一轮的"停用"只改了一个字段 + 认证层拦了一次，但它**没有回头管"活"**：
  1. `validateAssignee` 的判据只有"是不是项目成员"，复用的是 v2.22.35 那套名单逻辑 ——
     **账号状态从来没进过这个判断**，所以停用的人和别人没有任何区别；
  2. `/user/search` 的过滤条件里也没有状态。更糟的是它写成了
     `like(用户名).or().like(邮箱)` —— **没加括号**，只要再拼一个条件就会变成 `A AND B OR C`
     （SQL 里 AND 先算），已停用的人照样能从"或"的那一支漏出来。这一轮顺手改成 `and(...)` 分组；
  3. 卡片只带名字不带状态，所以"指派人已经进不来"这件事在界面上**不可见**；
  4. 交接这个动作压根不存在。"删除"给的兜底是"改成未指派"，那是**兜底**不是**交接**：
     前者把卡扔回池子，后者让某个具体的人接手。这两件事不能互相替代。
- **修法**:
  1. **指派侧闭门**（`IssueService.validateAssignee`）：先按 id 取一次账号（`RowCaches` 已有，
     同请求内不重复查），不存在 → `USER_NOT_FOUND` 并说"账号可能已被删除"；
     `status != ACTIVE` → **1007 / 403**，文案带上他的名字并**指路**：
     「请先恢复他的账号，或者把他名下的活通过『账号管理 → 交接』转给别人」。
     **不**因为"他是项目负责人"而跳过 —— 负责人被停用一样接不了活（原来这一行是 early return，
     v2.22.39 把它挪到了状态判断之后）。
  2. **搜索侧同口径**（`GET /api/user/search`）：默认 `status=ACTIVE`；新增 `includeDisabled`
     供排查用；每条都带 `status`。已删除的账号任何参数都拿不到（`@TableLogic` 管着）。
  3. **卡片说出来**：`IssueVO` / 看板卡片新增 `assigneeStatus`，任务卡与缺陷卡在名字后面标「已停用」
     （提示语直接写"去「账号管理 → 交接」把活转给别人"）。
  4. **交接上线**（`POST /api/admin/users/{id}/handover`）：把某人名下**所有项目里**未完成的工作项
     一次性转给接手人，返回**真实条数**与涉及的项目名；接手人**还不在项目里时自动加进
     `project_members`** 并通知他（v2.22.37 起"能不能进项目"看的就是这张表，不加进去他连卡都看不到）；
     可选把项目成员 / 团队身份一起交过去（**群主 / 负责人不跟着走**，那两件必须单独转交）；
     写审计 `USER / HANDOVER`（detail 带条数），给**交接双方各一条通知**。
     三条护栏：交给自己 400；接手人被停用 409；超出管理范围 403。
  5. **界面**：账号管理页操作列加「交接」（名下没有未完成工作项时置灰并写明原因），
     弹窗里选接手人（默认只列还能登录的账号）+「连同成员身份一起交」勾选项，
     并**明说**接手人会被自动加进项目 —— 这是用户最容易被吓到的一点（"我交给他，他看得见吗"）。
- **做的时候探针自己错了三次（都记下来）**:
  1. 第一版把"交给一个已停用的人"那一步写在了停用**之前**，于是它**真的把活转走了**，
     后面量到 `movedIssueCount=0` ---- 那不是缺陷，是我把数据提前搬空了；
  2. 「把已有工作项改指派给停用的人」当时用了一张**本来就属于他的卡** ——
     同一个人是空操作，后端正确地跳过了校验，量到 200；
  3. 「接手人不在项目里」那段我先把**离职的人**移出了项目 —— 移除成员会顺手把他的活改成
     「未指派」，于是没东西可交接。改成先摘掉**接手人**、（他没有活）之后才走到自动补成员这条分支。
  另外发现一条本来就存在的口径：**邀请成员会把团队成员回填进 `project_members`**（v2.22.35 的设计），
  所以"新来的同事"其实一进来就已经在项目里了 —— 这也是第一版量到 `addedProjectCount=0` 的原因。

### 证据

- **单测**：`UserAdminServiceTest` **17 → 22 条**（新增：交接不能交给自己 / 不能交给已停用的人 /
  交接把卡转过去并把接手人补进项目（三条通知都验）/ 接手人已在项目里不重复加 /
  交接范围外 403）。全套 `mvn test` **393 项全绿**。
  顺手修掉一条**尺子自己的毛病**：本类里 `userMapper.update(null, new LambdaUpdateWrapper…)` 要用
  MyBatis-Plus 的 `TableInfo` 静态缓存，以前是全量跑时被别的测试类顺手初始化的，
  于是 `mvn test -Dtest=UserAdminServiceTest` **单独跑这一类会红**（`can not find lambda cache`）——
  一个"必须和别人一起跑才绿"的用例本身就是坏尺子（改代码时你只会跑这一类）。加了 `@BeforeAll` 显式初始化。
- **新探针 `e2e/handover.mjs`（39 条）**：39/39 通过。守的事实 ——
  停用的账号**新建/改派都拒绝**且文案指路；默认搜索里查不到他、`includeDisabled=true` 查得到且带
  `DISABLED`；交接三条护栏（自己 400 / 停用 409 / 范围外留给账号生命周期那套）；交接回报
  `movedIssueCount=2` 与项目名；交接后**他名下 0 个、接手人名下 2 个**；看板上那两张卡的指派人换成接手人
  且 `assigneeStatus=ACTIVE`；接手人真能打开看板并推进卡片；双方各一条通知；审计一条 `HANDOVER` 且 detail
  带条数；**接手人不在项目里时**交接后 `addedProjectCount=1`、他原来是 403 现在 200
  （"摘掉他 → 403 → 交接 → 200"这三步才证明是交接给的权利）；界面上「交接」按钮与弹窗文案。
- **全量 `node e2e/run-all.mjs --probes`**：**18/18 套、219/219 检查点、16/16 探针**，exit 0
  （探针 15 → 16）。
  **如实记一笔**：第一次全量时「迭代删除 + 我的申请」红了一次，单独跑同一套是绿的，
  第二次全量也绿了 —— 也就是它**有次序/残留依赖**，不是这一轮改坏的（这一轮没碰迭代与变更申请）。
  两个都该收：① `run-all` 红的时候只打套件名、不打 FAIL 行（老账，见"没做的事"）；
  ② 这套探针得查清它依赖了什么。已经挂在下一批候选里，不在这轮偷偷抹掉。
- `vue-tsc --noEmit` / `check-unstyled`（自测 + 全量）/ `theme_literals --check` / 乱码扫描 / `buglog_stats --check` 均通过。

### 对产品的净影响

1. **进不来的人不会再接新活**（新建和改派都拦），拒绝时说得清他是谁、该去哪个页面处理。
2. **"选一个人"的下拉只列还能干活的人**，历史账号要用参数显式取 —— 界面不再骗人。
3. **卡片会标「已停用」**，看板不再"看起来都正常"。
4. **交接成了一个动作**：一次转完他名下所有项目里的未完成工作项，接手人自动进项目，
   双方各一条通知，审计里能查到"谁把多少活交给了谁"。
5. 顺手把 `/user/search` 那个**没加括号的 or** 修了（那是"以后再加条件就会漏"的雷）。

### 没做的事（明确记下来）

- **没做"停用后自动交接"**：交接是人的决定（交给谁合适只有人知道），系统替你选人不叫交接。
- **没做恢复已删除账号**（删除仍是终止态）；**没做物理删除 / 保留期清理任务**；
  **没做评审/审批任务的交接**（`issue_change_requests` 的待审单还挂在原审批人名下，
  这一轮只交接工作项与成员身份）—— 这条和"审批人可以离职"是同一个问题，值得单列一轮。
- 既有的几条技术债照旧开着、这轮没碰：`IssueService#delete` 吞异常、`SprintService` 五个写方法
  缺 `@Transactional`、`IssueVersionService#recordCurrent` 的 +1 竞态、Wiki `viewCount` 丢失更新、
  `run-all` 可报失败但不打 FAIL 行、`presence.mjs` 360s 挂住、「我的申请」缺筛选与分页、
  迭代/交付快照孤儿行缺常驻体检。

## v2.22.38 — 账号生命周期：人怎么离开（BUG-231~232）(2026-12-11)

> 用户这一轮的话：「继续，我不是让你搞个大项目吗？为什么一个多小时就搞完了」。
> 上一轮收的是"项目成员能不能进门"，这一轮挑的是**比它更根上的东西**：
> 这个系统里，**一个人怎么离开**。答案是：没有办法。
> `users` 表有 `deleted` 列，但全系统**没有一个接口**能把它置成 1 —— `e2e/cleanup-residue.sql`
> 开头那句"没有删除用户 API，所以只能物理清"一直挂在那里，就是这条欠账的原始记录。

### BUG-231 账号没有下线这条路：停用不存在，删除要手改数据库 [High]

- **文件**: `backend/mimo-common/.../ResultCode.java`、`common/HttpStatusMapper.java`、
  `backend/mimo-app/.../entity/User.java`、`mapper/UserMapper.java`、`mapper/IssueMapper.java`、
  `config/JwtAuthenticationFilter.java`、`service/UserAdminService.java`（新增）、
  `service/UserService.java`、`service/ProjectService.java`、`controller/UserAdminController.java`（新增）、
  `controller/UserController.java`、`controller/ProjectController.java`、`support/RowCaches.java`、
  `resources/db/migration/V34__user_status_lifecycle.sql`（新增）、
  `frontend/src/views/UserManage.vue`（新增）、`api/user-admin.ts`（新增）、`views/Profile.vue`、
  `views/ProjectOverview.vue`、`api/request.ts`、`views/Login.vue`、`router/index.ts`、
  `components/layout/MainLayout.vue`、
  `test/java/com/mimo/service/UserAdminServiceTest.java`（新增 17 条）、`e2e/account-lifecycle.mjs`（新增 62 条）
- **现象（修前）**:

  | 场景 | 期望 | 修前实测 |
  |---|---|---|
  | 员工离职，管理员要把他的账号关掉 | 有一个「停用」动作，停完他就进不来 | **不存在任何接口**，`/api/admin/users` 也没有这个前缀 |
  | 想彻底删掉一个账号 | `DELETE` 掉，历史留着 | **不存在**；只能进数据库 `UPDATE users SET deleted=1` |
  | 停用之后他手上的旧 token 还能用多久 | 立刻不能用 | 无此功能；改 `users.role` 也只是下次登录才生效 |
  | 被删掉的账号再登录 | 说"账号已删除" | 无从谈起（没有删除）；就算手改库，登录会回「用户不存在」 |
  | 用已删除账号的用户名重新注册 | 说清"这个名字不能再用" | 无从谈起；唯一键会把它挡住，报「用户名已存在」——**搜不到这个人却说他存在** |

- **根因**: 这不是漏了一个接口，是**整个"账号生命周期"这一维没有被设计**。
  系统从第一天起假设"人会一直在"。所以：
  1. `users` 只有 `deleted`（逻辑删除位），**语义只有"有没有"**，没有"停用/冻结"这一档 ——
     而现实里绝大多数情况是"先停一下"（请假、临时冻结、交接中），一上来就删除太狠；
  2. 删除从来没被允许过，于是**所有引用它的地方都没想过清理**：`team_members` / `project_members` /
     `user_roles` / `user_levels` / `notifications` / `user_email_accounts`，以及"他手上的工作项"；
  3. 判定"他还是不是这个系统的人"的地方**零**：JWT 过滤器只看签名和过期时间，不看账号状态。
     所以即使手改数据库把 `deleted` 置 1，**他手上那张 24 小时的 token 照样能用到过期**。
- **修法**（四层，缺一层这条路就是半截的）:
  1. **数据层把"停用"和"删除"分成两件事**（`V34__user_status_lifecycle.sql`）：
     `status`（ACTIVE / DISABLED）+ `disabled_at` + `disabled_reason` + `deleted_at`。
     停用**可恢复**，删除不可恢复；`deleted_at` 让保留期能算（和 `issues.deleted_at` 一个口径）。
     老的 5 个账号迁移后一律 `ACTIVE`（不迁移就等于把现存用户全停用，那是事故不是升级）。
  2. **认证层每请求看一次状态**（`JwtAuthenticationFilter`）：token 有效 → 按 id 取一次用户
     （`RowCaches.user` 去重，Controller/Service 再取同一个人不再查库）→
     用户不存在 → **401 / 1008「账号不存在或已被删除，请重新登录」**；
     `status != ACTIVE` → **403 / 1007「账号已被停用：<原因>。请联系管理员恢复后再试」**。
     这一步是整个功能成立的关键：**停用要下一次请求就生效**，不能等 token 过期。
     写 401/403 的 JSON 时对 `disabled_reason` 做了转义 —— 原因是**用户自己填的**，一个引号就能撕开 JSON。
     登录这条路没有 token，过滤器管不到，所以在 `UserService.login` 里单独判一次（同一套文案）。
  3. **服务层把删除的代价摆到明处**（`UserAdminService`）：三条前置，每条都配一条出路 ——

     | 前置 | 拒绝 | 出路（同时提供） |
     |---|---|---|
     | 他是团队群主 | 409 / 1010，说出是哪个团队 | `PUT /api/teams/{id}/transfer-owner`（本来就有） |
     | 他是项目负责人 | 409 / 1011，说出是哪个项目 | **`PUT /api/projects/{id}/transfer-owner`（这一轮才补的）** |
     | 他手上还有未完成工作项 | 409 / 1012，**给出真实数量** | `?force=true`，那些卡变成「未指派」，回报条数 |

     还有两条护栏：**不能删/停自己**（要离开请走「注销我的账号」，那是验密码的另一条路）；
     **最后一个还能用的系统管理员不能停用/删除**（不拦的话，之后**没有任何人**能改回来，只能进库救）。
     删除执行时清 `team_members` / `project_members` / `user_levels` / `user_email_accounts` /
     `notifications` / `user_roles`，**保留** `comments` / `work_logs` / `chat_messages` / `activity_logs`
     与已完成工作项的指派人 —— 删的是"这个人还能不能进来"，不是"他干过的事存不存在"。
     返回值里明确列出 `keptHistory`，让界面能说"他的评论、工时、聊天、审计作为历史保留"，
     否则用户以为删干净了、日后查审计发现评论还在，反而像 bug。
  4. **界面与口径**：新增「设置 → 账号管理」（系统管理员看全部，团队管理员只看自己团队的人）、
     项目成员页给负责人一行加「转交负责人」、个人设置底部加「注销我的账号」（验密码 + 两段式 force）、
     `request.ts` 遇到 **403 / 1007 就直接清登录态回登录页**（他不是"没权限点这个按钮"，
     而是"整个账号进不来了"，留在页面上只会每个请求弹一句），登录页收到 `?disabled=1` 单独说一句原因。
- **做的时候自己先弄错了一次（记下来）**: 第一版 `requireManageable` 的口径是"团队管理员可以管
  他团队里的任何人"。探针第 4f 条（"团队管理员停用系统管理员"）回来的居然不是 403 而是
  **409「最后一个可用的系统管理员」** —— 这个 409 说明权限判定那一层**放行了**，只是被最后一道兜住了。
  也就是说：如果系统里有第二个管理员，团队管理员就能把**比他权限更大的人**停掉。
  这是权限倒挂，补了第 4g 条与一条单测：**系统管理员的账号只归系统管理员管**。
  这条不是"设计时想到的"，是探针逼出来的 —— 所以它进了单测，而不是只留在注释里。

### BUG-232 团队那三个动作硬绑群主：系统管理员也救不了（"先转交团队"原来是个死路） [High]

- **文件**: `backend/mimo-app/.../service/TeamService.java`、`test/java/com/mimo/service/TeamServiceTest.java`
- **现象（修前，探针实测）**:

  | 场景 | 期望 | 修前实测 |
  |---|---|---|
  | 群主离职，系统管理员把群主转给还在的人 | 200 | **403「只有群主可以转让群主身份」** |
  | 系统管理员删掉一个没人管的团队 | 200 | **403「仅团队所有者可删除团队」** |
  | 系统管理员给团队设一个管理员，好交接 | 200 | **403「只有群主可以设置管理员」** |
  | 转交群主之后，两边知道发生了什么 | 各一条通知 + 审计留痕 | **什么都没发生**（悄悄换了人） |

- **根因**: 这三处守卫一律写 `team.getOwnerId().equals(operatorId)` ——
  它们问的是"你是不是群主"，而不是"你有没有权管这个团队"。系统管理员在这套系统里
  本该是兜底角色（项目那边从 v2.22.37 起就是"永远放行"），团队这边却漏了。
  后果不只是"管理员操作不了"：**账号删除**这一轮新增的规则是"他是群主就先转交团队"，
  而转交本身只有群主能做 —— 群主一旦离职/被停用，团队和账号就**一起被钉死**。
  一条规则拒绝你的时候，如果它给的那条出路本身是关着的，这条规则就是刁难。
- **修法**:
  1. 抽一个 `canActAsOwner(teamId, operatorId)` = 系统管理员 ∪ 现任群主，
     用在 `deleteTeam` / `transferOwner` / `setMemberRole` 三处，403 文案改成
     「只有群主或系统管理员可以……」（旧文案「仅团队所有者」改掉，用例跟着改口径）。
  2. 转交群主时：接手人必须存在、**且账号是 ACTIVE**（转给一个已被停用的人等于没转），
     写 `activity_logs`（`TEAM / TRANSFER_OWNER`），并给新旧群主**各发一条通知** ——
     以前转交是"悄悄发生"的，当事人只会在某次请求里突然失去权限。
  3. 单测：`onlyOwnerCanDeleteTeam` 改成 `onlyOwnerOrSystemAdminCanDeleteTeam`，
     新增 `systemAdminCanTakeOverTeamHeDoesNotOwn`（系统管理员能删别人建的团队），
     `TeamServiceTest` 的构造参数补上新增的 `NotificationService`。
- **定级 High**: 与 BUG-231 是同一条链上的两环。它自己也让"管理员救不了团队"，
  但它真正的危害是**让 BUG-231 的修法之一（先转交团队）在现实里走不通**。

### 证据

- **单测**：`UserAdminServiceTest` **17 条**（停用自己 → 400；停用写状态+审计+通知；重复停用 409；
  最后一个管理员不能停；还有别的管理员时可以停；恢复本来正常的账号 409；恢复清掉痕迹；
  群主不能删且说出团队名；项目负责人不能删且说出项目名；有活不带 force 时**一行数据都不动**；
  force 删除把活改派+清关系+打墓碑+留痕；不能删自己但告诉他走哪个入口；自助注销验密码；
  自助注销走同一套前置；团队管理员管不到别的团队；**团队管理员不能停系统管理员**；
  列表对系统管理员返回全部、对普通人是 403）。
  `HttpStatusMapperTest` 的 `EXPECTED` 表补了 1007→403 / 1008→401 / 1009~1012→409
  （那张表**故意**在新增码没归类时变红，这一轮正好被它逼着做功课）。
  `TeamServiceTest` 改 1 条 + 新增 1 条。全套 `mvn test` **388 项全绿**。
- **新探针 `e2e/account-lifecycle.mjs`（62 条）**：62/62 通过。逐段守的事实 ——
  停用后旧 token **下一次请求就 403**、登录回 1007 而不是"密码错误"、重复停用/恢复都是 409、
  不能停自己、当事人收到通知；删除前三条前置各被拦一次且**账号没被半截删掉**、
  force 后工作项变「未指派」+ 返回 `keptHistory`、删除后旧 token 401/1008、
  已删除账号登录说"账号已被删除"、用户名不能再用且说明原因、再删一次是 1008、列表里不再出现；
  群主/负责人两条前置**各给出路**（转交后就能删）、转交接口本身可用；
  团队管理员只看自己团队（不在团队里的人看不到）、停范围外的人 403、**停系统管理员 403**；
  自助注销密码错 401 且什么都没删、密码对则 200 并且 token 立刻失效；
  界面上「账号管理」打得开、写明停用与删除的区别、已删除的人不出现、菜单里有入口。
- **全量 `node e2e/run-all.mjs --probes`**：**18/18 套、219/219 检查点、15/15 探针**，exit 0
 （第一次全量时 `project-members` 的 9e 红了 —— 我把「负责人不能移除」那句说明换成了「转交负责人」按钮，
  等于把一个**说明**丢了。这不是用例写错，是界面真的少了一句"为什么这里没有移除"。
  改成"说明留着 + 按钮加上"之后 34/34。口径动过的地方，用例该红就得红，红了就改界面，不改断言）。
- `vue-tsc --noEmit` / `check-unstyled`（自测 + 全量）/ `theme_literals --check`（0 命中）均通过。

### 对产品的净影响

1. **人终于能离开了**：停用（可恢复，下一次请求生效）/ 恢复 / 删除（不可恢复）/ 自助注销（验密码）。
2. **删除前先把代价摆出来**：群主、项目负责人、手上有活，三种情况各给一条出路，而不是一句"不能删"。
3. **删掉的是"能不能进来"，不是"他干过的事"**：历史保留，并且界面会告诉你保留了哪些。
4. **用户名/邮箱在删除后被永久占用**，注册和登录都会说明白原因（「属于一个已删除的账号」）。
5. **系统管理员在团队层面也能兜底**了（删团队/转交群主/设管理员），"先转交"不再是一条死路。
6. **权限不倒挂**：团队管理员管不到系统管理员。

### 没做的事（明确记下来）

- **没做"恢复已删除账号"**：删除是终止态。做恢复要先想清"历史引用要不要一起回来"，
  那是另一个功能（和"回收站"同类），不在这一轮偷偷塞。
- **没做物理删除/保留期清理任务**：`deleted_at` 已经把口径留好了，什么时候真删是运维策略，
  代码里现在就删会把审计一起删掉。
- **没做"停用后他的工作项怎么办"的自动改派**：停用只是不许登录，不是离职交接；
  交接由人决定（移除项目成员那套已经有 force 改派）。这一轮不替用户做决定。
- 既有的几条技术债照旧开着、这轮没碰：`IssueService#delete` 吞异常、`SprintService` 五个写方法
  缺 `@Transactional`、`IssueVersionService#recordCurrent` 的 +1 竞态、Wiki `viewCount` 丢失更新、
  `run-all` 可报失败但不打 FAIL 行、`presence.mjs` 360s 挂住、「我的申请」缺筛选与分页、
  迭代/交付快照孤儿行缺常驻体检。

## v2.22.37 — 功能闭环第三批：项目级可见性（BUG-230）(2026-12-10)

> 用户这一轮的话：「找一个大任务自己做吧」/「你看着来」。
> 上一轮刚补完「移除项目成员」，我没有直接进下一项 —— 先回头**量了一遍它到底生不生效**：
> 开两个账号走「邀请 → 移除 → 再访问」，移除前后每一次请求都是 200。
> 被移除的那个人**照样进项目、照样看工作项、照样看看板**。
> 也就是说 v2.22.35 那一整套（成员列表 / 移除 / 改角色 / 强制改派 / 34 条探针）
> 在"门"这一层**一条都没生效**，只有"能不能被指派"生效了。
> 于是这一轮的大任务就是它：把两套口径收成一套。

### BUG-230 「移除项目成员」点了跟没点一样：进项目一直看的是团队，不是项目成员 [High]

- **文件**: `backend/mimo-app/.../service/ProjectAccessService.java`、`service/ProjectService.java`、
  `controller/{Board,Sprint,Workflow}Controller.java`、
  `resources/db/migration/V33__project_member_backfill.sql`（新增）、
  `test/java/com/mimo/service/ProjectVisibilityTest.java`（新增 10 条）、
  `e2e/project-visibility.mjs`（新增 34 条）
- **现象（修前）**:

  | 动作 | 期望 | 修前实测 |
  |---|---|---|
  | 管理员把某人移出项目成员 | 他进不去这个项目 | **200**，项目详情照常返回 |
  | 他拉工作项列表 `POST /issues/query` | 403 | **200** |
  | 他打开看板 `GET /board/{id}` | 403 | **200** |
  | 他看迭代列表 `GET /sprints/project/{id}` | 403 | **200** |
  | 他的项目列表里还有这个项目 | 不该有 | **有** |

- **根因**: 这套系统里"能不能进这个项目"的判定，从头到尾看的是 **`team_members`**
  （`ProjectAccessService.requireProject` = 系统管理员 / 团队成员 / 团队管理员），
  而 `project_members` 只在两个地方被当真：**首页统计**（`DashboardService`）和**指派校验**。
  **两套口径并存**，而「移除项目成员」只动其中一套 —— 于是它注定不生效。
  这不是某一行写错了，是**同一个问题有两个答案**，而两个答案之间没有同步这条路。
- **修法**（三条，缺一条这个洞就还在）:
  1. **先回填，再切口径**。`V33__project_member_backfill.sql` 把**团队里的每个人**写进项目成员表
     （`INSERT IGNORE` 靠 `uk_project_user` 幂等），并把项目负责人一律置为 `ROLE_ADMIN`。
     先切后填的话，历史项目里"在团队、但不在成员表"的人会被一起挡在门外 ——
     那不是修 bug，那是制造事故。开发库回填后实测：两个项目各 3 人，与团队人数一致，负责人都是 `ROLE_ADMIN`。
  2. **口径收敛到 `project_members`**：`requireProject` / `canAccessProject` 的第四条从"团队成员"
     换成"项目成员"（新增 `isProjectMember`）。三个必须放行的人不变，而且是靠**身份**放行、不靠成员表：
     系统管理员（要能救火）、项目负责人（`projects.owner_id`，万一成员表里没他也得能进）、
     团队管理员（他要管这个团队的所有项目）。
     这一条为什么重要：`BoardController` / `SprintController` / `WorkflowController` 里那
     **32 处**既有校验本来就是转发到 `canAccessProject` 的，改一处，看板 / 迭代 / 工作流全部跟着走。
  3. **项目列表跟上**（这一半最容易被漏）：`ProjectService.listByUser` 以前返回"我所在团队的**所有**项目"，
     现在按同一个口径过滤（系统管理员 / 负责人 / 团队管理员 / 项目成员）。
     不改的话会出现更难解释的现象：**列表里看得见、点进去 403** —— 界面在撒谎。
     实现上不逐个项目查：一次取 `project_members` 的 `project_id` 集合，在内存里过滤。
- **顺手改掉的名不副实**: 那三个 Controller 的私有方法叫 `assertTeamMemberByProject` /
  `assertTeamMemberByColumn` / `assertTeamMemberBySprint`，但它们查的早就是项目口径（BUG-117 收的口）。
  名字留着会让人以为"团队身份够用"。改名 `assertProjectAccess` / `assertColumnAccess` / `assertSprintAccess`，
  共 **32 处**调用，`grep assertTeamMember` 现在 0 命中（`CalendarEventService` 那个是真·团队级，
  日历事件本来就按团队走，保留原名并写明理由）。
- **403 文案**：从「无权访问该项目」改成「**无权访问该项目：你还不是这个项目的成员，看不到项目里的内容。
  让项目负责人或项目管理员在「项目成员」里把你加进来。**」—— 用户最需要知道的是"我为什么进不去、
  找谁解决"，不是"你无权"。措辞保留「无权访问」四个字（既有断言与既有调用方都在找它）。
- **证据**:
  - 单测：新增 `ProjectVisibilityTest` **10 条**（团队成员但不在成员表 → 403；在成员表 → 200；
    被移出后连单条工作项也读不到；系统管理员 / 负责人 / 团队管理员三个兜底各一条；
    项目不存在仍是 404；项目列表只列我是成员的项目；团队管理员列表放行）。
    同步把 `ProjectAccessServiceTest` / `SprintPlanningServiceTest`（12 处）/ `WikiServiceTest` /
    `AccessControlTest` / `ProjectServiceTest` 的桩从"团队成员"换成"项目成员" —— 这些用例原来就在编码旧口径，
    不换它们就是换了个假绿。全套 `mvn test` **370 项（44 个类）全绿**。
  - 新探针 `e2e/project-visibility.mjs`（**34 条**）：34/34 通过。覆盖移除前能进四类页面、
    移除后**四类页面全部 403** + 项目列表里消失 + **首页统计归零** + **团队页仍然 200**
    （"请出项目"不等于"踢出团队"）、加回来恢复 200、系统管理员不受影响、
    设成团队管理员后即使不在成员表也能进（管得着）、取消后又进不去、
    以及界面上项目列表页真的找不到这个项目。
  - 全量 `node e2e/run-all.mjs --probes`：**18/18 套、219/219 检查点、14/14 探针**，exit 0。
    `authz`(26) / `cross-team-guard`(17) / `member-flow`(22) / `admin-flow`(26) / `project-members`(34)
    这些"最容易被口径改动打坏"的套件全部照旧全绿 —— 口径换了，**没有一个既有用例因此变红**。
  - **一次全量里 `main-chain` 偶发红了**（`管理员验收通过` 卡在 `waitForURL` 15s，连带 `标记完成` 连点不上）。
    单跑 `main-chain` **11/11**、重跑整个全量 **18/18**，两次都不复现。
    这是"工作台行点击 → 跳看板"那一步的时序（行已经可见，但重渲染把上一帧的点击吃掉了），
    与这一轮的权限改动无关（管理员是系统管理员，永远放行）。
    **没修，也不冒充修好** —— 记在这儿：它降低的是"全量绿"的可信度，下次再撞到就从
    `main-chain.mjs` 第 7 段那行 `row.click()` 开始查（应改成"等跳转成功再点下一步"，而不是把 15s 调大）。
  - 前端无改动（口径在后端），`vue-tsc` / `check-unstyled` / `theme_literals` 均照旧通过。
- **对产品的净影响**（写在这儿，免得下一个人去猜）:
  1. 「移除项目成员」现在**真的把人请出项目**了 —— 他仍是团队成员（还能看团队、看公告、参与团队聊天），
     但项目里的内容一律进不去；想让他彻底看不到这个团队，要去**团队**里移除。
  2. 项目列表 = "我能进的项目"，不再是"我团队的所有项目"。同一件事只有一个答案。
  3. 项目负责人不会被锁在门外（身份兜底），也不会被移除（上一轮的规则）。
- **没做的事（明确记下来）**: `addMember` 仍然只允许添加**团队成员**（界面的候选人列表也是团队成员）。
  放宽成"任意用户"会牵连首页、通知、统计等多个口径，是另一件事，不在这一轮偷偷做。

## v2.22.36 — 功能闭环第二批：迭代删不掉、申请提完看不见（BUG-228~229）(2026-12-10)

> 上一轮定的尺子继续用：**建得出来 → 看得见 → 改得了 → 收得住场 → 通知到人 → 有据可查**。
> 这一轮量出来两处同类的断点 —— 都是"能开始，收不了场"。

### BUG-228 迭代建得出来，删不掉：`sprints` 只有建 / 改 / 开始 / 完成 [Medium]

- **文件**: `backend/mimo-app/.../controller/SprintController.java`、`service/SprintService.java`、
  `frontend/src/views/SprintView.vue`、`frontend/src/api/sprint.ts`
- **现象（修前）**: `SprintController` 有 14 个映射，**没有 DELETE**。名称打错、起止日期选错、
  甚至手快点两下多出来的那个空迭代，都只能一直挂在「迭代」页上；顶多把它「完成」掉，
  让它在列表里变成一个永远存在的历史条目。前端也没有删除按钮 —— 因为后端没有这个动作。
- **根因**: 这个功能当初按"迭代生命周期正向"实现（建 → 启动 → 快照 → 完成），
  **没有设计返回路径**。而 `sprints` 恰好被三张表引用（`issues.sprint_id` / `burndown_snapshots.sprint_id` /
  `delivery_daily_snapshots.sprint_id`），做删除的人必须先想清楚"里面的卡怎么办、快照怎么办" ——
  想不清就干脆不做，于是这个洞一直留着。
- **修法**（每条规则都给一句能照着做的话）:
  1. **进行中（ACTIVE）的迭代不许直接删** → 409「先点「完成」把它收掉（未完成的工作项会退回 Backlog），再回来删除」。
     这不是刁难：进行中的迭代删掉，正在干活的人会突然发现卡没地方归了。
  2. **里面还有工作项时默认拒绝** → 409 + **真实数量**（「还有 3 个工作项」），一行数据都不动；
     `?force=true` 才继续，那些工作项 `sprint_id` 置空退回 Backlog，并回报 `detachedIssueCount`。
  3. **连带清掉它的燃尽快照与交付日快照** —— 这是三张引用表里最容易忘的两张，
     不清就变成"指向不存在迭代的孤儿行"（`cleanup-residue.sql` 里一直在数这个数）。
  4. **审计**：`activity_logs` 记 `SPRINT/DELETE`，detail 写明"工作项 N 个，退回 Backlog M 个"。
  5. **权限比"看迭代"严一档**：`isProjectAdmin`（系统管理员 / 项目负责人 / 项目管理员 / 团队管理员），
     普通成员删不动（探针第 1m 条守着）。
  6. 界面上给按钮，但**进行中的那颗是灰的并写了为什么** —— 让用户学到规则，而不是点下去才被骂。
     删除走两步：先不带 `force` 打一次，把后端那句"还有 N 个工作项"原样拿来问第二次，确认后才带 `force`。
- **定级 Medium**: 不是数据错误，是"做错的事没有退路"——会一直堆在页面上，把迭代列表越挤越乱。

### BUG-229 变更申请提完就看不见了：只有"待我审"，没有"我提的" [High]

- **文件**: `backend/mimo-app/.../controller/IssueGovernanceController.java`、`service/IssueChangeRequestService.java`、
  `frontend/src/views/MyRequests.vue`（新增）、`frontend/src/router/index.ts`、`components/layout/MainLayout.vue`
- **现象（修前）**:
  - 后端只有 `GET /issue-change-requests/pending`（**待我审的**），没有"**我提的**"；
  - 前端只能在「工作项详情 → 版本与变更」页签里看**这一张卡**的申请 ——
    换句话说，提交完之后如果记不住是哪张卡（尤其跨项目时），进度就等于失联；
  - 撤回接口 `PUT /issue-change-requests/{id}/withdraw` 一直存在，但**界面上没有任何地方调用它**
    （除了那张卡自己的页签）。提错了只能求管理员驳回。
  - 审批申请那边其实早就有 `GET /approvals/my`，也早就有「我的申请」页签 ——
    但它挂在管理员的「审批管理」页里，侧边栏那条菜单**只对管理员显示**（`perm: 'approval.manage'`），
    页面本身其实人人都能进。于是普通成员：申请提得出去，进度看不见。
- **根因**: 同 BUG-226 一模一样的形状 —— **两个方向只做了一个**。
  "等我处理"是管理者视角（先做），"我提的"是普通成员视角（没做）。
  而入口这件事又是另一层：接口有、页面有、菜单不给 —— 用户按界面行事，界面就是事实。
- **修法**:
  1. 新增 `GET /api/issue-change-requests/my`：按提交时间倒序列出**自己**提的全部申请（含已通过 / 已驳回 / 已撤回，
     撤回后状态变 `WITHDRAWN` 而不是消失 —— 历史要能看见）；工作项已删的跳过（点进去会 404）。
  2. `ChangeRequestVO` 补 `projectId` / `projectName`：这是**跨项目**列表，不写项目名就没法分辨。
  3. 新增页面「我的申请」（`/my-requests`，**无任何权限要求**）：两个页签 —— 变更申请 / 审批申请，
     每行有状态、审批人、驳回原因、执行失败原因（审批通过但执行失败的情况一直存在，以前只有管理员看得到），
     PENDING 的行有「撤回」。
  4. 侧边栏「我的工作」组加一条「我的申请」（普通成员也看得见）。
     没有给它加权限：这一页存在的理由就是"普通成员也得看得见自己提了什么"，加权限等于白做。
- **定级 High**: 申请类功能的价值全在"跟踪"。提了看不见进度 = 这个功能只完成了一半，
  而且用户会反复重提（后端另一条规则"该工作项已有待处理的变更申请"会把他挡回来）。

### 三、验证

- 新探针 `e2e/sprint-delete-my-requests.mjs`（**43 条**，全绿）：迭代侧 17 条（进行中拒绝、有活拒绝且**数据一行没动**、
  强制删除真退 Backlog 并回报条数、404、列表不再出现、普通成员 403），申请侧 12 条
  （`/my` 只出自己的、带工作项标识与项目名、状态与理由、撤回后变 WITHDRAWN、别人的申请不混进来），
  界面 8 条（**侧边栏入口对普通成员可见 + 点得进去**、页面能开、两个页签、能看到自己那条、已撤回显示、切换正常）。
- 后端：`SprintServiceTest` 新增 4 条（进行中不许删 / 有活要 force / force 真退回 Backlog 且清两份快照 / 审计含条数），
  全套 **360 项（44 个类）** 全绿。
- `node e2e/run-all.mjs --probes`：**18/18 套、219/219 检查点、13/13 探针**，exit 0。
- `vue-tsc` / `check-unstyled` / `theme_literals --check` 全绿；`buglog_stats.py --check` 一致。

### 四、顺手记一笔（不是 bug，是踩过的坑）

单元测试里用 `LambdaUpdateWrapper.set(Issue::getSprintId, null)` 会抛
`MybatisPlus can not find lambda cache for this entity` —— Lambda 的 `.set()` 会**立刻**去查实体元数据，
而纯 Mockito 单测没有 MyBatis-Plus 运行时。改成 `UpdateWrapper` + 字符串列名 `"sprint_id"` 两边都能跑。
（这不是把测试改松：断言一条没减，只是换了一种在单测里也成立的写法。）

---

## v2.22.35 — 功能闭环：「项目成员」加进来就再也出不去（BUG-226~227）(2026-12-10)

> 用户这一轮的话：「你别把方向搞偏了，现在主要是搞功能广度和深度，不要一直追求 ci 和并发，
> 先把功能逻辑闭环。」
>
> 于是这一轮不追 bug，改尺子：把 44 个 Controller / 约 190 个接口按
> **建得出来 → 看得见 → 改得了 → 收得住场 → 通知到人 → 有据可查** 六段对了一遍，
> 第一个断在「项目成员」上 —— 而且断得很典型：**能开始，收不了场**。

### 一、先量：这条链断在哪一段（修前，开发库 + 代码）

| 环节 | 修前 | 修后 |
|---|---|---|
| 把人加进项目 | 有 `POST /projects/{id}/members/{userId}` | 同（另加 `POST /projects/{id}/members`，可指定角色） |
| 看项目里有谁 | **没有任何接口**，`GET` 404 | `GET /projects/{id}/members`，带角色 / 加入时间 / **未完成工作项数** |
| 改他的角色 | `project_members.role` 写进去，**全库没有一处读它** | `PUT /projects/{id}/members/{userId}/role`，且 role 真的算数（项目管理员能管成员、能改项目信息） |
| 请他出项目 | **没有接口**，加进来就出不去 | `DELETE /projects/{id}/members/{userId}`，他手上有活时 409 + 说清几个，`?force=true` 才连带改派 |
| 他能不能接活 | 指派不校验，团队里任何人都能被派 | 只能派给**项目成员**，否则 400 + 让他知道该去哪加人 |
| 通知 / 审计 | 加人**不通知**、不留痕；删人也一样 | 加 / 移 / 改角色都给本人发通知，`activity_logs` 各留一条（写明改派了几条） |
| 界面 | **这块在 UI 上根本不存在**（`api/project.ts` 里那个 `addProjectMember` 从没被调用过） | 项目概览 → 「成员」页签：名单 / 角色 / 未完成工作项数 / 添加 / 移除 / 改角色；非管理员只读并写明原因 |

一句话：**「项目成员」在这套系统里一直是半截功能** —— 写进去，看不见，改不了，也收不回。

### BUG-226 项目成员只有「加」这一半：列表没有、移除没有、`role` 写了从来没人读 [High]

- **文件**: `backend/mimo-app/.../controller/ProjectController.java`、`service/ProjectService.java`、
  `service/ProjectAccessService.java`、`frontend/src/views/ProjectOverview.vue`、`frontend/src/api/project.ts`
- **现象（修前）**:
  - `GET /api/projects/1/members` → **404**（接口不存在）。项目里到底有谁，只能翻数据库；
  - 想把误加的人去掉 → **没有接口**，`DELETE /projects/{id}/members/{userId}` 不存在；
  - 界面里连入口都没有：`ProjectOverview` 的页签只有「概览 / 看板 / 报告」。
- **根因**: 这条功能当初只做了"创建项目时把团队成员回填进 `project_members`"（外加 v2.22.30 给邀请成员补了同一件事），
  **没有任何一个动词去读、去改、去删这张表**。`role` 字段同理：建项目时写 `ROLE_ADMIN`、邀请时继承团队角色，
  然后……就没有然后了 —— `grep -rn getRole` 在业务代码里只出现在团队侧，项目侧一个都没有。
  于是"把某人设成项目管理员"这件事在系统里**不存在**，写进库里的那个值也没有任何效果。
- **影响**: ① 管理员无法回答"这个项目里有谁"；② 加错了人只能删整个项目；
  ③ 权限上，项目负责人（`projects.owner_id`）连自己项目的成员都管不了 —— 只有团队管理员能加人（`teamService.isTeamAdmin`），
  项目级的 role 更是摆设。
- **修法**:
  1. 三个新端点（列表 / 移除 / 改角色）+ 一个更顺手的添加端点（可带角色），权限统一到
     `ProjectAccessService#isProjectAdmin`（系统管理员 / 项目负责人 / 团队管理员 / **项目管理员**）；
  2. `isProjectAdmin` 真的去读 `project_members.role` —— 这就是让那个字段开始工作的那一步；
  3. 列表带 `openIssueCount`（一次 `GROUP BY` 取全项目，不逐个成员查），因为"移除他会不会打断工作"是用户真正要判断的事；
  4. 界面新增「成员」页签：名单、角色标签（项目负责人 / 项目管理员 / 团队管理员）、未完成工作项数、
     添加（只列团队里还没进项目的人）、改角色、移除；非管理员看到只读名单 + 一句"只有谁谁能调整成员"。
- **定级 High**: 不是安全洞，但它是**用户每天都在撞的功能缺失**，而且"加了人看不见、请不出去"会直接导致指派混乱。

### BUG-227 「项目成员」和「我能进这个项目」是两套口径：被移除照样能接活 [Medium]

- **文件**: `backend/mimo-app/.../service/IssueService.java`、`frontend/src/components/issue/IssueDetailDialog.vue`
- **现象（修前）**: 指派下拉的来源是**团队成员**（`getMembers(teamId)`），后端 create/update 一个字都不校验 `assigneeId`。
  也就是说：`project_members` 决定"首页统计、仪表盘、谁能被算进这个项目"，
  而"能不能进这个项目、能不能接活"只看 `team_members`。两套口径并存的结果是
  **一旦有了"移除项目成员"这个动作，它不会产生任何实际效果**：被移除的人照样能进项目、照样能被指派。
  （v2.22.30 的 BUG-214 修的是同一对口径的另一个方向：邀请成员没写 `project_members`，导致首页全 0。）
- **修法**: 明确一条闭环口径，并把它说在界面上：
  - **指派只能给项目成员**（`validateAssignee`：create 与 update 都校验，拒绝时告诉用户"先去项目成员里把他加进来"）；
  - 前端指派下拉 / 验收人判断统一改成**项目成员**（原来拉团队全员，会出现"选了人、提交时才被拒"）；
  - 移除的语义写清楚：**他仍然在团队里，所以仍然看得到这个项目；但他不能再接这个项目的活**。
    这句差别直接印在成员页签的说明里，而不是让用户自己猜"移除了是不是就锁门了"。
- **为什么不顺手把访问控制也改成 `project_members`**: 那会把历史项目里"团队成员但不在成员表"的人挡在门外
  （`project_members` 是项目创建那一刻的快照 + 邀请时的回填，中间漏过人），属于另一种界面对不上数据的撒谎。
  这一步留作单独一轮：先补数据、再加口径。
- **定级 Medium**: 目前没有越权读写（团队成员本来就有权看），危害是"管理动作没有效果"和"指派后才发现不行"。

### 二、收场时自己撞出来的（按既有口径记在版本段里，不单列编号）

1. **同一次移除写了两条审计**：Controller 上的 `@AuditLog(targetType="PROJECT_MEMBER")` 和 Service 里的
   `writeMemberActivity` 各写一条 —— 探针第 8d 条数出来的 `actions=…、ADD、ADD、REMOVE、REMOVE` 就是它。
   注解那条只有 `移除项目成员 userId=2939`，服务里那条才写着"未完成工作项 1 个，已改派为未指派 1 个"。
   处理：去掉端点上的 `@AuditLog`，只留细节更全的那条（探针第 8e 条守的就是它）。
2. **探针第一版把"页签不存在"和"登录还没完成"混成了一个红**：9a/9g 两条失败，复查发现是
   `waitForURL(/\/$|\/projects/)` 在登录页就匹配上了，随后 `goto` 被路由守卫弹回登录页 ——
   断言在登录页上找"添加成员"按钮，自然找不到。改成等 `localStorage.token` 落盘 + 离开 `/login`。
   顺手补了第 9h 条：**普通成员也要能看到完整名单**（只读不等于看不见），否则"只读"和"加载失败"在界面上长得一样。

### 三、验证（同一套判据，修前 / 修后）

- 新探针 `e2e/project-members.mjs`（**34 条**）：34/34 通过。覆盖
  列表数字是真的（派活后 `openIssueCount` 0 → 1）、有活时移除被拒且**一行数据不许动**、
  强制移除真的把工作项改成未指派并回报条数、移除后指派被 400、
  加回来又能指派（不把门焊死）、负责人不能移除/不能降级、项目管理员真的能改项目信息、
  三种通知到位、审计里有 ADD/REMOVE 且写着改派条数、
  以及界面上「成员」页签存在 / 能看到用户名 / 有「未完成工作项」列 / 普通成员看不到「添加成员」按钮。
- 后端：`ProjectMemberServiceTest`（**6 条**）守服务层规则；全套 `mvn test` **356 项（44 个类）** 全绿。
- `node e2e/run-all.mjs --probes`：**18/18 套、219/219 检查点、12/12 探针**，exit 0 ——
  指派校验与权限口径的改动没有打坏任何既有用例（`authz` 26 条、`cross-team-guard` 17 条照旧全绿）。
- `npx vue-tsc --noEmit` 通过；`check-unstyled` 与 `theme_literals --check` 均 0 命中
  （成员面板 17 个新类全部有样式，且只用主题 token）。
- `buglog_stats.py --check`：BUG **227** 条（Critical 6 / High 69 / Medium 90 / Low 62），KNOWN 0。


---

## v2.22.34 — 「导出」从来没下载成功过 + 业务失败一律回 HTTP 200 + 附件这条路的两笔账（BUG-220~225）(2026-12-09)

> 用户这一轮的话：「自己找个大任务做吧」。
> 于是挑了计划书里挂着**最久、牵扯最广**的那条：`GlobalExceptionHandler` 让业务异常的 HTTP 状态恒为 200。
> 顺着它往下量，撞出来的却是一个更大的事实 —— **「导出」这个功能，从有 UI 起就没真正成功过一次**：
> 用户点完按钮，请求发出去了、服务端也回了 200，但文件从来没落到硬盘上。
> 而这件事一直没被发现，恰恰是因为错误契约在撒谎：前端把"错误 JSON"当文件存下去的那条路，
> 谁都没走到过，因为连正常的文件都存不下来。

### 一、先量后改（UI 级，不是打接口）

用 headless Chromium 真的点「导出 → Excel / CSV / JSON」，监听 `download` 事件（修前，开发库）：

| 观察点 | 修前 | 修后 |
|---|---|---|
| 请求发出 | 是：`GET /api/data-port/issues/export?projectId=1&format=csv` → 200 | 同 |
| **`download` 事件** | **从不触发** | 触发，`issues-1-2026-12-09.csv` |
| 用户看到 | `导出失败：Failed to execute 'createObjectURL' on 'URL': Overload resolution failed.` | `已导出 issues-1-2026-12-09.csv` |
| 落地文件 | 没有 | Excel 4 412 B / CSV 811 B / JSON 3 830 B |

三种格式**全一样**：一个都下不下来。这就是"界面在撒谎"最典型的样子 —— 按钮在、请求通了、
服务端 200，用户手里什么都没有，屏幕上只有一句浏览器内部报错。

### BUG-220 导出按钮永远失败：把 `AxiosResponse` 当成 `Blob` 交给了 `URL.createObjectURL` [High]

- **文件**: `frontend/src/api/dataPort.ts`、`frontend/src/views/ProjectOverview.vue`
- **现象**: 点「导出」→ 三种格式全是 `导出失败：Failed to execute 'createObjectURL' on 'URL':
  Overload resolution failed.`，**一个文件都下不下来**。
- **根因**: 拦截器对 `responseType: 'blob'` 的响应是**原样返回整个 response**（文件在 `response.data` 里），
  而这里写的是 `const blob: Blob = res as unknown as Blob` —— 把一个普通对象交给了
  `URL.createObjectURL`，浏览器直接抛 TypeError。类型断言 `as unknown as Blob` 把编译器的嘴堵上了，
  于是 `vue-tsc` 一路绿灯。
- **修法**:
  1. 用 `res.data`（真的 Blob）；
  2. 用 `Content-Disposition: attachment` 判断"这真的是个文件"（**不能只看 content-type**：
     `format=json` 本来就是 `application/json`，一律当错误会把正常功能打死 —— 这条写进了代码注释）；
  3. 不是文件就把响应体当错误读出来抛给调用方，**绝不把错误 JSON 存成 `.csv`**；
  4. `a` 挂到 DOM 再点、`URL.revokeObjectURL` 延后 1 秒（部分浏览器立刻 revoke 会截断）；
  5. 成功提示从「已导出 CSV 文件」改成**带真实文件名**，并返回文件名。
- **尺子**: `e2e/export-flow.mjs`（6 条）：真点按钮、真收 `download`、真去读文件头
  （xlsx 的 `PK\x03\x04`、csv 的 BOM+`ID,Key`、json 能 parse 且 `total` 是数字），
  外加一条"服务端说不行时**不能落文件**、提示只弹一次且带服务端原话"。

### BUG-221 业务失败一律回 HTTP 200：只认状态码的地方全被骗 [Medium]

- **文件**: `backend/mimo-common/src/main/java/com/mimo/common/HttpStatusMapper.java`（新增）、
  `backend/mimo-app/src/main/java/com/mimo/config/ResultStatusAdvice.java`（新增）、
  `SecurityConfig.java`、`frontend/src/api/request.ts`
- **修前实测**（同一个后端，只换 jar）：

| 请求 | 修前 | 修后 |
|---|---|---|
| 登录：密码错 | **200** + code 1004 | **401** + code 1004 |
| 注册：用户名已存在 | **200** + code 1001 | **409** + code 1001 |
| 取不存在的工作项 / 项目 / 团队 | **200** + code 1301 / 1201 / 1101 | **404** + 同一个 code |
| 不带 token 访问 | **403 且响应体是空的** | **401** + `{"code":401,"message":"未授权，请先登录"}` |
| 普通用户看审计日志 | **200** + code 403 | **403** + code 403 |
| 参数越界（`size=999999`） | 400（v2.22.33 刚修的） | 400（没回退） |
| 导出 CSV 到不存在的项目 | **200 + `application/json`** | **404 + `application/json`** |

  最后一行就是最脏的那种：浏览器拿到 200 就当文件存下来，用户手里出现一个叫 `issues-….csv`、
  内容是 `{"code":1201,"message":"项目不存在"}` 的文件。

- **修法**: 一套映射、一个口径来源：
  1. `HttpStatusMapper.statusOf(code)`：401 认证没过、403 没权限、404 不存在、409 冲突、400 请求不成立，
     未知码只有落在 500..599 才当 500，**其余永远不是 200**；
  2. `ResultStatusAdvice`（`ResponseBodyAdvice`）对**所有** `Result` 响应体按 `code` 设状态 ——
     连"控制器直接 `return Result.error(...)`"的 8 处 AI 接口也一起收进来（只改异常处理器会漏掉它们）；
  3. `body` 契约**一个字没改**：还是 `{code, message, data}`，`code` 一个都没动（只认 body 的老前端不用动）；
  4. 顺手把 Security 的默认行为接住：配 `authenticationEntryPoint` → 401 + JSON、
     `accessDeniedHandler` → 403 + JSON（以前"没登录"回 403 且没有 body，"token 无效"回 401，
     同一个语义两种说法）。
- **尺子**: `e2e/error-contract.mjs`（14 条）：每条失败都断言**状态码 + body 里的 code + body 符合契约**，
  外加"成功路径照旧 200"和"7 条失败样例全部非 200"的汇总。
- **单测**: `HttpStatusMapperTest`（4 条）。其中一条是**枚举覆盖检查**：以后有人往 `ResultCode`
  里加新业务码却忘了归类，它会红，而不是悄悄落进 default 变成 400。

### BUG-222 JSON 导出是半截文件（而且 Content-Length 还说它是对的）[High]

- **文件**: `backend/mimo-app/src/main/java/com/mimo/controller/DataPortController.java`
- **现象**: 导出 JSON 得到的文件 `JSON.parse` 失败：`Expected ':' after property name in JSON at position 991`。
  实测 7 张工作项只导出 **1 001 字节**，`content-length` 也诚实地写着 1001 —— 服务端"认为"自己发完了。
- **根因**: `exportJson` 里 `new ObjectMapper()` **自己造了一个** —— 没有 `JavaTimeModule`，
  编到第一个 `createdAt`（`LocalDateTime`）就抛
  `InvalidDefinitionException: Java 8 date/time type java.time.LocalDateTime not supported by default`。
  更糟的是它**当时正在往响应流里写**：响应头已经 200 提交了，异常只能把流掐断，
  于是用户拿到一个"200 + 长度正确 + 内容是半截"的文件。
- **修法**: 用容器里那份带 `JavaTimeModule` 的 `ObjectMapper`；**先把字节序列化完再写响应**
  （失败时一个字节都没发出去，异常处理器还能回一个诚实的 4xx/5xx）。修后 3 830 → 4 090 字节、
  `total=7`、能 parse。
- **它为什么一直没暴露**: 因为 BUG-220 —— 这份 JSON 从来没被任何人下载下来过。两个 bug 叠在一起，
  互相掩盖了两年。
- 尺子同上（`export-flow.mjs` 第 3 条会真的 `JSON.parse` 下载到的文件）。

### BUG-223 401 这条路：把"密码打错"说成"登录已过期"，真过期时一句话都不说 [Medium]

- **文件**: `frontend/src/api/request.ts`、`frontend/src/views/Login.vue`
- **修前实测**（headless Chromium）:
  - 在**登录页**把密码打错 → 提示「登录已过期，请重新登录」（人家还没登录过）；
  - 把 token 换成垃圾再进项目页 → **一次弹 7 条**提示（1 条 401 + 6 条并发请求各自的「未授权」），
    最后**停在首页 `/`**、token 已清、没有任何一句话告诉他为什么。
- **根因**: 拦截器把 401 一律当"会话过期"；而 `router.push("/login")` 会被路由守卫挡回去 ——
  守卫看的是 Pinia 里的 token（`localStorage` 清了、store 没清），见"有 token 访问 /login"就把人送去工作台。
- **修法**:
  1. 按接口区分：`/auth/login`、`/auth/register` 的 401 是**操作结果**，只提示服务端原话，不清 token、不跳转；
  2. 会话过期**只处理一次**（2 秒时间窗），其余 401 静默失败，不再刷屏；
  3. 真正过期时**整页跳** `/login?expired=1`（顺带把 store 一起重置），登录页读到 `expired=1`
     自己补一句「登录已过期，请重新登录」—— 不补就是"莫名其妙被踢回来、没人说为什么"；
  4. 提示只弹一次：拦截器弹过之后在 error 上打 `mimoHandled`，调用方不再弹第二句。
- **尺子**: `e2e/session-401.mjs`（7 条）。

### BUG-224 中文名附件下载成 `file`：整个 `Content-Disposition` 被容器丢掉了 [Medium]

- **文件**: `backend/mimo-app/src/main/java/com/mimo/util/ContentDisposition.java`（新增）、
  `AttachmentController.java`、`WikiController.java`、`WikiService.java`、
  `frontend/src/components/issue/IssueDetailDialog.vue`
- **怎么发现的**: 修完 BUG-220 之后顺手量了一下**同族的另一条下载路径** —— 工作项附件。
  同一个接口传不同文件名，看响应头：
  | 上传的名字 | 修前 | 修后 |
  |---|---|---|
  | `ascii-probe.txt` | `attachment; filename="ascii-probe.txt"` | 同 + `filename*=UTF-8''ascii-probe.txt` |
  | `需求文档-中文名.txt` | **响应里根本没有 `content-disposition`** | `filename="____-___.txt"; filename*=UTF-8''%E9%9C%80…` |
- **根因**: 代码写的是 `"attachment; filename=\"" + 文件名 + "\""`。HTTP 头只能放 ISO-8859-1，
  中文塞进去是非法值，**Tomcat 把整个头抹掉**。前端 `IssueDetailDialog` 只认 `filename="..."`，
  拿不到就退到 `|| "file"` —— 用户下到一个**名叫 `file`、没有扩展名**的文件，双击打不开。
  文件明明有名字，只是响应里没说。
- **第二个毛病（Wiki 附件）**: 下载头用的是**磁盘文件名**（`{uuid}-{原名}`），
  用户下到的文件带着一串 UUID 前缀。
- **修法**:
  1. 新增 `util/ContentDisposition.attachment(name)`：按 RFC 6266 / 5987 同时给
     `filename="<纯 ASCII 兜底>"` 和 `filename*=UTF-8''<百分号编码的真名>`（空格用 `%20` 不用 `+`，
     双引号/反斜杠替换掉，否则 `filename=` 字段会被提前截断）；
  2. `WikiService#getAttachmentFileName`：回数据库里的原始名，不再用磁盘名；
  3. 前端解析顺序改成"先 `filename*`（`decodeURIComponent`）再 `filename=`"，并给下载加了 try/catch。
- **单测**: `ContentDispositionTest`（5 条）：ASCII / 中文（逐字符断言头里没有非 ASCII）/ 引号反斜杠 /
  空格编码 / 空名兜底。
- **尺子**: `e2e/attachment-name.mjs`（5 条）：两种名字的响应头、中文名能否从 `filename*` 还原、
  **浏览器最后存成什么名字**（让浏览器自己去下那个 URL —— 头丢了它会退回用 URL 末段的 id）、
  以及探针自己传的附件自己删干净。

### BUG-225 删掉工作项，附件文件还留在服务器上：只删行不删文件 [Medium]

- **文件**: `backend/mimo-app/src/main/java/com/mimo/service/AttachmentService.java`、
  `IssueService.java`、`DemoDataService.java`
- **怎么发现的**: 清 e2e 残骸时数了一下上传目录 —— `uploads/` + `backend/uploads/` 一共 **165 个
  17~21 字节的探针附件，而 `attachments` 表里一行都没有**。追下去发现不是用例的锅：
  `IssueService#delete` 一直只删 `attachments` 的行。
- **实测（修前，建卡 → 传附件 → 删卡）**:
  ```
  上传前 2 个文件 → 上传后 3 个（新增 6e5eb194-…txt）
  删卡 → HTTP 200
  删卡后 3 个文件（上传前是 2）   ← 文件没走
  结论：删了任务，附件文件还留在服务器上
  ```
  **第一次量的时候还栽了个跟头**：判据写成"删完和删完之前相等就算没病"，而上传后本来就有新文件，
  数量不变恰恰说明没删。改成"删卡后有没有回到**上传前**"，病才露出来。
- **为什么没人发现**: 界面上任务没了、附件列表也没了，用户以为附件跟着走了；
  数据库里行确实没了一行 —— **只有磁盘在涨**。同类"看不见的账"最容易被漏。
- **修法**: `AttachmentService#deleteFilesByIssues(issueIds)`：先按工作项取附件行、逐个
  `Files.deleteIfExists`（单个失败只记 warn，不连累删任务），再删行。`IssueService#delete`
  与 `DemoDataService`（重置演示数据时会批量删工作项）都改走它。
- **修后（同一条脚本）**: `删卡后 2 个文件（上传前是 2）` → `结论：文件跟着一起删掉了`。
- **单测**: `AttachmentServiceFileCleanupTest` 3 条（真删文件 / 文件已不在时不虚报个数 /
  空入参不碰数据库）。
- **顺带**: `e2e/workflow-guard.mjs` 里那句"删卡会连带删掉它的附件行，不用额外清"现在
  行和文件都成立了；`core-flows` 也改成上传后自己 `DELETE`（见第五节）。

### 二、顺手纠掉的「文档谎」和「数字谎」

- **`接口文档.md` 的〈全局错误码〉表有 5 行是错的**（和 `ResultCode.java` 对不上）：
  `1103` 写成「已在团队中」（实际是**非团队管理员**）、`1104` 写成「无权操作团队」（实际是**已是团队成员**，
  两者写反了）、`1202` 写成「项目名已存在」（实际是**非项目成员**）、
  `1301` 写成「列下仍有任务」（实际是**任务不存在**）、`1402` 写成「已有活跃 Sprint」
  （实际是**Sprint 日期冲突**）。已按枚举逐条重写，并加了 `HTTP` 一列。
- **`AGENTS.md` / `CLAUDE.md` 一直写着「338 项（42 个测试类）」** —— 其实当时是 **41** 个类。
  这轮真的变成 42 个类了（新增 `HttpStatusMapperTest`），所以数字碰巧对上了：**342 项 / 42 类**。
- `接口文档.md` 新增〈错误契约（v2.22.34 起）〉一節：状态码语义 + body 不变 + 哪些地方受影响
  （脚本、网关、浏览器下载）；`操作手册.md` 补〈导出〉与〈登录过期〉两段用户能看见的行为。

### 三、尺子（这轮新增 4 支，探针 7 → 11）

| 探针 | 条数 | 管什么 |
|---|---|---|
| `e2e/error-contract.mjs` | 14 | 失败的**状态码**对不对、body 合不合契约、成功路径有没有被焊死 |
| `e2e/export-flow.mjs` | 6 | 真点按钮 → 真下载 → 真读文件头；服务端报错时不落文件 |
| `e2e/session-401.mjs` | 7 | 密码错 vs 会话过期说的是不是人话、只弹一条、真的回到登录页 |
| `e2e/attachment-name.mjs` | 5 | 附件下载的文件名：响应头在不在、`filename*` 能否还原中文、浏览器最后存成什么名字 |

`authz.mjs`（26 条）和 `cross-team-guard.mjs`（17 条）在状态码改动后**一条都没红** ——
它们判的是"被拦住"，200 变 403 只让结论更干净。

### 四、回归

- 后端单测 **350 项 / 44 个测试类**全绿（原 338 + `HttpStatusMapperTest` 4 + `ContentDispositionTest` 5
  + `AttachmentServiceFileCleanupTest` 3）。
- `node e2e/run-all.mjs --probes` → **18/18 套、219/219 检查点、11/11 探针**（含新加 5 支探针共 52 条），exit 0。
- `probe-ui.mjs --gate` 四项全 0；`vue-tsc --noEmit` 通过；`buglog_stats --check` 与文件内统计表一致。

### 五、顺手清的「测试残骸」（不算 bug，算卫生）

量附件下载的时候顺手数了一下开发库：`uploads/` 52 个文件、`backend/uploads/` 113 个文件，
全是 17~21 字节的探针附件 —— 而 `attachments` 表里**一行都没有**了。

- **根因**：`e2e/core-flows.mjs` 第 4 步（上传附件）只断言"文件名出现在弹窗里"，
  附件本身从来没删；累计 165 个孤儿文件、几十个孤儿行。
- **修法**：① core-flows 上传后自己 `DELETE /api/attachments/{id}` 并删掉临时文件
  （不占检查点，但把结果打出来：`（收尾）DELETE /attachments/201 → 200`）；
  ② `cleanup-residue.sql` 补 §10：删 `e2e-attachment-%` / `需求文档-%` / `ascii-probe%` /
  `知识库-%` 的附件行，结果查询多一列 `leftover_e2e_attach`（跑完 0）。
  文件层面 SQL 删不掉，已在脚本里写明两条替代办法（用接口删，或清空 uploads/ 目录）。
- **修后**：`uploads/` 与 `backend/uploads/` 均 0 个文件；`attachments` 0 行；
  `cleanup-residue.sql` 结果是 `users 5 / teams 3 / projects 3 / issues_live 22 /
  leftover_e2e 0 / leftover_walk 0 / leftover_e2e_projects 0 / leftover_e2e_sprints 0 /
  orphan_notifications 0 / orphan_burndown 0 / leftover_e2e_attach 0`。

### 六、没修的（照旧挂着）

- `IssueVersionService#recordCurrent` / `SprintService#generateSnapshot` 的"先查再 +1"竞态；
- `SprintService` 五个写方法缺 `@Transactional`；
- `WikiService#getPage` 浏览量 +1 的丢失更新；
- `IssueService#delete` 吞异常；
- 普通成员没有「我的申请」菜单入口；
- `run-all` 报失败却可能一条 `FAIL` 行都不打（本轮又见了一次：`export-flow` 那种"失败但摘要里有"的情形）。

---

## v2.22.33 — 「一次能要多少」和「导出去的文件」：两个对外边界一直没设防（BUG-218、BUG-219）(2026-12-09)

> 用户这一轮的话：「继续做其他的吧，ui 以后慢慢补」。
> 于是从计划书〈下一轮优先级建议〉第 0 条（那批"读代码看得见、但没动手"的同族问题）里，
> 挑了两条**能先用尺子量出来**的：分页上限（一整族接口都没设防）与 CSV 导出（发给别人的文件）。

### 一、先量后改

动手之前没有一条是猜的。开发库当时是 522 张工作项、9784 条审计日志（用 `tools/seed-load.sql` 造的量级数据，
量完用 `tools/cleanup-load.sql` 删干净），直接打接口：

| 请求 | 修前 | 修后 |
|---|---|---|
| `POST /issues/query {"page":1,"size":20}` | 200，20 行 / 8 762 字节 / 199ms | 200，20 行 / 9 202 字节（**没变**） |
| `POST /issues/query {"size":100000}` | 200，**522 行 / 231 620 字节 / 363ms** | **400**「size 最大 200…」/ 52 字节 / 48ms |
| `POST /issues/query {"size":2147483647}` | 200，522 行 / 231 620 字节 | **400** 同上 |
| `POST /issues/query {"size":-1}` | 200，522 行（MP 把负数当"不分页"） | **400**「size 至少 1」 |
| `POST /issues/query {"size":0}` | 200，0 行（静默空） | **400**「size 至少 1」 |
| `POST /issues/query {"size":null}` | **500「服务器内部错误」**（拆箱 NPE） | **400**「size 不能为空」 |
| `POST /issues/query {"page":null}` | **500「服务器内部错误」** | **400**「page 不能为空」 |
| `POST /issues/query {"page":0}` / `{"page":-5}` | 200，静默当第 1 页 | **400**「page 从 1 开始」 |
| `GET /audit-logs?size=100000` | 200，**静默夹到 100 行**（手写 `Math.min(size,100)`） | **400**「审计日志一次最多 100 条」 |
| `GET /audit-logs?size=-1` | 200，**9784 行 / 2 234 813 字节 / 785ms**（夹紧挡不住负数） | **400**「size 至少 1」 |
| `GET /audit-logs?size=100` | 200，100 行（前端最大档） | 200，100 行（**没变**） |
| `GET /notifications?limit=100000` | 200，该用户全部通知一次返回 | **400**「通知一次最多 200 条」 |
| `GET /announcements?size=100000` | 200 | **400**「公告一次最多 200 条」 |

### BUG-218: 分页没有上限，而 `size=-1` / `size:null` 各有各的坏法 [Medium]

- **洞在三处，形状不一样**：
  1. `MyBatisPlusConfig` 只 `new PaginationInnerInterceptor(...)`、**没设 `maxLimit`** —— 全库所有走
     `selectPage` 的接口都没有上限；
  2. `IssueDTO.QueryRequest` 的 `page` / `size` **只有默认值、一条约束都没有**，Controller 也没 `@Valid` ——
     所以 `{"size":null}` 会在 `new Page<>(page, size)` 拆箱时报 NPE，最后落到兜底分支变成 500；
  3. `AuditLogController` / `EmailSendLogController` 手写 `size = Math.min(size, 100)` —— 挡得住 100000，
     **挡不住 -1**：MyBatis-Plus 对负数直接跳过 LIMIT，于是"有上限"的那个接口反而最容易被拉全表。
- **修法**（三处守卫，缺一不可）：

  | 位置 | 改动 |
  |---|---|
  | `MyBatisPlusConfig` | `pagination.setMaxLimit(200L)` —— 将来谁新加接口忘了校验，也不会一次拉超过 200 行 |
  | `IssueDTO.QueryRequest` | `@NotNull @Min(1) @Max(200)`（size）/ `@NotNull @Min(1)`（page）+ `IssueController#query` 加 `@Valid` |
  | 五个分页 Controller | 类上 `@Validated`，参数上 `@Min(1)` + `@Max`（审计/邮件日志仍是 **100**，其余 **200**）；删掉手写 `Math.min` |
  | `GlobalExceptionHandler` | 新增 `ConstraintViolationException` → 400 + 提示原文（以前这类参数错误落到兜底分支变 500） |
  | `NotificationService#listByUser` | 服务层再夹一次 1..200（它也被内部调用，不只走 Controller） |

- **上限为什么是 200，而不是"夹到 100"**：前端真的会传的最大值就是 `StoryMap` 的 `size: 200`
  （故事地图要一次画完所有故事）、`IssueDetailDialog` 的 100、Command Palette 的 15；审计页
  `page-sizes` 最大 100。所以 200 覆盖现有全部用法还有余量，而 100 会把故事地图打断。
- **为什么不"静默夹紧"**：夹紧是另一种撒谎 —— 调用方要 100000、你给 200 行还不说，他会以为
  "这个项目只有 200 条"。现在越界直接 400 并把上限写进话里，调用方知道该改请求。
- **定级 Medium**：需要登录、数据本身有权限隔离（不越权），危害是**资源放大**（内存与响应体积）
  和"参数写错被说成服务端崩溃"。如果配合并发重复打，可以把内存打爆 —— 所以不算 Low。

### BUG-219: 导出的 CSV 会执行标题里的公式 [Medium]

- **现象（修前实测）**：在演示项目里建四张卡，标题分别叫 `=1+1`、`@SUM(1+1)`、`+86`、`-2+3`，
  调 `GET /api/data-port/issues/export?projectId=1&format=csv`，四个单元格**原样落进文件**：

  ```
  12693,"DEMO-939","=1+1注入自检","TASK","MEDIUM","TODO",,,,,,2026-12-09T15:22:05
  12694,"DEMO-940","@SUM(1+1)注入自检","TASK",...
  ```

  用 Excel / WPS 打开这份 CSV，`=1+1` 会算成 **2**；换成 `=cmd|'/c calc'!A1` 就是 DDE 命令执行。
  标题是**任何团队成员**都能填的，导出的人是管理员 —— 这是一条"别人一打开导出文件就中招"的路径。
- **根因**：`q()` 只做了 RFC 4180 的"加引号 + 内部引号双写"，没管**以公式前缀开头**的值。
  xlsx / json 两种格式不受影响（POI 写的是字符串单元格，JSON 没有解释器）。
- **修法**：抽 `com.mimo.util.CsvSafe`（`quote` / `neutralize`），首字符是 `= + - @`、制表符或回车时
  前置一个半角单引号，其余字节一字不改；`DataPortController#q` 改成调它。单测 `CsvSafeTest` 5 项钉住
  （含"不该动的都不动"：` 前后有空格 `、`DEMO-939`、`1+1`、`a=b` 原样）。
- **为什么不用 `="..."` 包裹**：Excel 里看着一样，但 pandas / 数据库导入 / 纯文本查看会看到一个字面量 `=`
  —— 等于换个地方继续撒谎。
- **修之后（同一把尺子）**：4/4 全部转义，`"'=1+1注入自检"`；Excel 打开看不到那个单引号。
- **定级 Medium**：影响的是"导出者打开文件的瞬间"，现代 Excel 默认已关 DDE，但**公式求值仍在**
  （`=1+1` 变 2 会直接改掉报表里的数字），且入口对全体成员开放。

### 顺手修掉的两处"文档在撒谎"

1. `接口文档.md` 第 10 节写的是 `GET /api/data-port/export/issues` + `format=excel`，还写了
   `GET /api/data-port/template` —— 实际代码是 `@RequestMapping("/api/data-port")` +
   `@GetMapping("/issues/export")`，`format` 只认 `xlsx / csv / json`（传 `excel` 落到 default 分支
   按 xlsx 处理，所以**"看起来能用"**），而且**根本没有 template 端点**。已按代码改，没有的那条删掉。
2. 接口文档补了〈分页约定〉一节（每个接口的参数范围 + 越界返回哪句话），操作手册 §E.12 补了
   CSV 单引号这件事（用户会在导出的文件里看到它，得先知道为什么）。

### 尺子

- **新增 `e2e/bounds-guard.mjs`（20 条）**：`authz.mjs` 管"能不能看"、`cross-team-guard.mjs` 管
  "能不能写"，但没有一把尺子管**"一次能要多少、发出去的文件是什么"**。20 条 = 8 条坏参数（每种都要求
  **有话说**，不接受 5xx）+ 4 条"边界内的值照旧能用"（20 / 200 / 审计 100 / 通知 20）+ 6 条其它分页接口
  + 2 条 CSV（导出转义 + 自己建的 4 张卡删干净）。已挂进 `e2e/run-all.mjs`。
- **单测 +10**：`QueryRequestBoundsTest`（5 项：合法边界、超上界、非正数、page 起点、显式 null）、
  `CsvSafeTest`（5 项）。后端单测 **328 → 338**（40 → 42 个测试类）全绿。
- **顺手修掉一条尺子竞态**：`ai-degrade.mjs` 的「AI 未配置提示条」原来是"面板一出现就读 `count()`"，
  而提示条要等 `getAiUsage()` 回来才渲染（`AiChatPanel.vue` 里 `aiConfigured` 初值是 `true`）。
  单跑 3/3 通过，25 套连跑偶发 `count=0` —— 红的是尺子的时序。改成"等它出现（≤8 秒）"，
  并把实际等待毫秒写进详情，下次再红能一眼分辨"晚到"还是"真没有"。

### 环境噪音（不影响结论，但必须写下来）

这台开发机同时开着剪映（1.4 GB）、几个 Electron 应用，**可用内存只剩 0.6 GB / 15.9 GB**。
同一份 jar 上，`main-chain` 三次分别是 **101s 通过 / 130s 失败 9/11 / 360s 被超时杀掉（卡住）**，
`workflow-guard` 在内存最紧的那次 20s 登录超时；单独重跑都能过。
此外那次"失败 9/11"有个更该修的地方：**它一条 `FAIL` 行都没打**（只有摘要），
和 BUG-170/177 同一类问题（失败必须落在能被 CI 注解捞到的行上），已记进〈下一轮优先级建议〉。

### 没修的（清楚地留着）

- `GlobalExceptionHandler#handleBusinessException` 仍让业务异常恒 200（要连带改前端 blob 判断与全部断言）。
- `IssueVersionService#recordCurrent` / `SprintService#generateSnapshot` 的"先查再 +1"并发撞唯一键（会 500）。
- `SprintService` 的 start / complete / quick / completeWithMigration / addIssueToSprint 五个写方法没有 `@Transactional`。
- `WikiService#getPage` 的浏览量整行回写会覆盖同事刚保存的正文。
- `IssueService#delete` 每步 `catch + log` 后继续，接口照回"删除成功"。
- 普通成员没有「我的申请」菜单入口（导航结构，属于设计选择）。

## v2.22.31 — 普通成员这条路从来没人走过：他删得掉别人的卡（BUG-217）(2026-12-09)

### 为什么这轮要单独造一把尺子

仓库里 17 套 e2e 用的账号只有 `admin`（系统管理员）和 `zhangsan` / `lisi` —— 后两个**在开发库里都是团队管理员**。
也就是说「普通成员」这条主流程，一直是用管理者账号代跑的。v2.22.30 就是这么翻的车
（给审批页加 `requiresManager`，本机绿、CI 新库红）。所以这轮先补尺子：`e2e/member-flow.mjs`。

它自己造、自己删：注册 `zzmember…` → 管理员把他拉进团队 1 → 管理员造两张卡
（一张**指派给他**、一张**指派给 admin**，后者用来量"能不能删别人的东西"）→ 然后**以他的身份**走一遍：
登录 → 工作台（不该有管理员徽标 / 不该有「我的·全员」）→ 侧边栏（6 个管理入口都不该出现）→
项目列表 → 看板 → 界面新建任务 → 详情里改状态 / 评论 / 提交验收 → 收件箱 → 日历 → 团队页
（邀请按钮不该可用）→ 四条"不该能做"的接口（全员视角 / 邀请成员 / 删别人的卡 / 手打 `/admin/roles`）→ 收尾删干净。
**22 条断言**。

第一遍跑出来 **12/20 通过**。红的 8 条里 **7 条是尺子自己的错**（选择器凭空写：`.project-card`、
`/inbox`、`.calendar-grid`、把弹窗头部的「编辑任务」当成卡标题），**只有一条是真问题** —— 而这一条正好是最重的那种。

### BUG-217: 团队里任何人都能删掉别人的工作项，而审批页写着"删任务会先走审批" [High]

- **现象（修之前实测）**：一个新注册、刚被拉进团队的普通成员，对一张**指派给 admin** 的卡发
  `DELETE /api/issues/{id}` → **code=200「删除成功」**；紧接着用 admin 再删同一个 id → **1301 不存在**。
  不是"看着成功"，是真删掉了。
- **洞在哪很明确**：同一个接口对**不在任何团队**的外人 → **403「无权访问该项目」**
  （`ProjectAccessService#requireIssue` 这道门一直有）。所以问题不是"没有门"，而是
  **过了"能进这个项目"之后就没人管你是谁** —— 团队里任何人（包括今天刚被拉进来的新人）都能删掉别人手上的卡，
  只在操作日志里留一行。
- **同一件事还有第二半**：审批页的说明写着「删项目、**删任务**这类动到别人东西的操作，不会直接生效，
  而是先在这里生成一条请求」，而后端审批的 `targetType` 只有 `PROJECT_CREATE / PROJECT_UPDATE / PROJECT_DELETE` ——
  **根本没有 `ISSUE_DELETE` 这一类**。这句话从写下那天起就是假的。
- **修法（三处，同一个口径）**：
  1. `ProjectAccessService#requireCanDeleteIssue` —— 负责人 / 创建人 / 够管理级别的
     （系统管理员、项目负责人、团队管理员）能删，其他人 403，文案把"只有谁能删"直接说出来；
     挂在 `IssueController#delete`，与「提交验收 / 验收」同一族规则。
  2. 详情弹窗的「删除」按钮从 `v-if="isEdit"` 改成 `v-if="canDelete"`
     （`IssueVO` 早就有 `reporterId`，只是前端从来没接过这个字段）；后端仍会复核，界面只做"明显不能删的人别给按钮"。
  3. 审批页两句文案改成只说真的：**删项目 / 改项目**走审批，工作项的删除由负责人、创建人或管理员直接操作。
- **修之后（同一支探针、同一个账号，同一个手势）**：

  | 动作 | 修之前 | 修之后 |
  |---|---|---|
  | 普通成员删**别人**的卡（`DELETE /issues/12072`） | **200「删除成功」**（admin 再删得 1301） | **403**「只有这条工作项的负责人、创建人或管理员（项目负责人 / 团队管理员 / 系统管理员）能删除」 |
  | 普通成员删**自己负责**的卡 | 200（没人拦，也没人问） | **200**（该给的还是要给 —— 不然上面那条 403 可能只是"全都删不了"） |
  | 不在任何团队的外人删同一张卡 | 403「无权访问该项目」 | **403**（这条没被改坏） |

- **定级 High**：跨人、不可恢复、而且是对普通成员开放；界面还承诺了一道根本不存在的审批。

### 尺子自己错了七次（四次在这轮，三次在前几轮）

这一轮新写的 `member-flow` 第一遍红 8 条，其中 7 条是**尺子凭空写了选择器/路由**：

| 我写的 | 代码里的真东西 | 后果 |
|---|---|---|
| `.project-card, .el-card` | `.project-list__grid .list-card` | 量到「项目列表 0 张卡」，差点当成"普通成员看不到项目"报上去 |
| `/inbox` | `/email/inbox` | 撞上 catch-all 被弹回首页，看起来像"收件箱打不开" |
| `.calendar, .calendar-grid` | `.calendar-page` + `.cal-title` | 量到「日历容器 0」，差点当成"日历渲染不出来" |
| 弹窗头部文本当卡标题 | 头部是「编辑任务」，标题在第一个输入框里 | 断言「标题不符」 |

**教训（第三次写进文档了，这次换个说法）**：断言里的每个选择器都必须先在代码里找到出处，
否则你量到的 0 是"你没找到"，不是"它不存在"。凡是"页面上一片空白"的结论，先怀疑尺子。

### 收口

- 后端单测 **328** 条（40 个测试类，较上轮 +4：删工作项的四种人 —— 负责人 / 创建人 / 项目负责人可以，普通队友 403），全绿。
- e2e：**18 套 219 检查点** + **6 探针**（新增 `member-flow` 22 条）。本机 `run-all --probes` 全绿。
- **CI #120（`05e7798`）全绿**：`e2e` 与 `two-instance` 两个 job 都 success —— 新套件在**空库**上跑通
  （这是真正的考验：`seed-fresh-db.mjs` 只保证有团队 1 / 项目 1 / 三列看板和两张无负责人的基线卡，
  剩下的账号、卡片、团队关系全是它自己造的），并发 20 / 备份恢复演练 / 双实例照旧。
- 新套件的收尾自己删卡片并断言 `GET /issues/{id}` → 1301；`e2e/cleanup-residue.sql` 补了
  `走查任务%` / `走查自建%` / `越权靶子%` 三个兜底模式，结果里多一列 `leftover_walk`（本地清理后 = 0）。
- **顺手清掉的一笔账**：这份 `bug-log.md` 的头部写着"按版本倒序排列"，而 v2.22.30 被塞在 v2.22.19 下面、
  v2.22.19 又排在 v2.22.20 上面 —— 顺序是乱的。本轮按版本号重排了 63 个段落，**内容一字节没动**
  （脚本里断言了段落总长度不变），`buglog_stats --check` 仍然一致。

> **一句话总结这一轮**：把"普通成员"这条路真的走了一遍，才发现最重的问题不是"某个按钮不好用"，
> 而是**他删得掉别人的卡** —— 而界面一直承诺"这事会先走审批"。审批那一整套从来只处理项目，不处理工作项。

## v2.22.30 — 用两个账号把主流程走了一遍：写接口不查归属的七个洞（BUG-207~214）(2026-12-09)

> 这一轮的活是用户直接点的：「做完了的话你就好好整理一下这几天的任务，然后看看能不能优化一些代码，
> 有没有潜在的 bug，以管理员账号和普通账号分别跑一下流程。总有问题的。」
> 于是分三段做：**先补一把只打写接口的尺子 → 让红的地方说话 → 修完再量一遍**。

### 一、为什么以前的越权用例一条都没红

`e2e/authz.mjs` 存在很久了，26 条全绿。但它打的**全是读接口**（换个 projectId 能不能看到别人的看板/Wiki/
任务），26 条里没有一条是 POST/PUT/DELETE。这轮照着后端代码逐个看写路径，才发现"读路径都有校验、
写路径大面积没校验"——所以补了 `e2e/cross-team-guard.mjs`：注册一个不属于目标团队的外人，
逐条打写接口，**要求全部被拒**，同时用管理员打同样的接口**要求全部成功**（免得把门焊死）。

量出来的结果先摆在这里（同一份代码、同一台机器，修之前 / 修之后）：

| 检查点 | 修之前 | 修之后 |
|---|---|---|
| 外人往别人团队的工作项上传附件 | **200 操作成功**（真的写进去了） | 403 无权访问该项目 |
| 外人给别人的工作项写评论 | **200 操作成功** | 403 无权访问该项目 |
| 外人删除别人项目的工作流 | **200 删除成功** | 403 无权操作此项目 |
| 外人生成别人项目的报告草稿 | **200，正文里带着对方全部任务编号与标题** | 403 无权访问该项目 |
| 外人改别人的报告正文 | **200，正文已被覆盖** | 403 无权操作此报告 |
| 外人用自己项目的迭代去拽别人的任务 | **200**（那条任务的 sprintId 被改成外人的迭代） | 403 任务和迭代不在同一个项目里 |
| 把任务挪到别的项目的列 | **200 接受**，挪完这张卡在自己的看板上**消失** | 400 看板列不属于这个任务所在的项目 |
| 在自己团队提一条「删除项目 <别人团队项目 id>」的审批，管理员点通过 | **真把别人团队的项目删了**（含它的看板列与全部卡） | 建单就被拒：这个项目不属于该团队 |

合计 **5/14 通过 → 14/14 通过**，其中 1b/2b/5b 这些"管理员照常能做 / 数据没被动过"的对照点两轮都绿（修完是 16 条，收尾又补了第 9 条「探针自己删干净了」的自检，现在 **17/17**）。

### BUG-209: 上传附件 / 写评论 / 删工作流这三个写接口完全不校验归属 [High]

- **现象**：任何登录用户拿到别人的 `issueId`（自增，很容易遍历）就能往那张卡上挂文件、刷评论；
  拿到 `workflowId` 就能删掉别人项目的工作流。
- **为什么不只是"少一条数据"**：`WorkflowService#validateTransition` 在"项目没有激活工作流"时
  **直接放行一切状态转换**。删掉别人的工作流，等于顺手把对方的状态机门锁一起拆了 ——
  之后任何状态跳变、跨列拖动都不再被拦。评论那条还附带一个骚扰通道：`CommentService#create`
  会按指派人偏好发站内信/邮件，于是外人可以对着别人团队的任务持续推通知。
- **取证**：`e2e/cross-team-guard.mjs` 第 1/2/3 条，修之前三条都是 `http=200 code=200`（见上表）。
- **修法**：三个 Controller 的写方法补上同文件读方法早就在用的那道门 ——
  `projectAccessService.requireIssue(issueId, userId)`（附件、评论）、
  `assertTeamMember(workflowService.getProjectIdOf(workflowId), auth)`（工作流删除，
  新加 `WorkflowService#getProjectIdOf` 把 workflowId 映射回项目）。

### BUG-210: 报告的两个写/读接口都不校验资源和属主 [High]

- **现象①**：`POST /api/reports/generate` 按 `request.projectId` 把该项目**所有**任务的
  `issueKey + title` 拼进一份 Markdown 返回。换个 projectId 就能读到别人团队的任务清单。
- **现象②**：`PUT /api/reports` 只做 `selectById → setContent → updateById`，
  `userId` 连一个 if 都没进过。任何登录用户知道报告 id 就能覆盖别人写好的报告。
- **这个洞的迷惑性**：同一个 Controller 里 `submit` 与 `getById` **都**调了 `assertReportOwner`，
  只有"改正文"没有 —— 看着像已经做了鉴权。
- **取证**：探针第 4/5/5b 条，修之前 `code=200`，且响应正文里出现了对方任务标题（直接读出来的证据）；
  5b 复查"正文已被外人覆盖"。
- **修法**：`generateDraft` 补 `requireProject`；`updateContent` 补 `assertReportOwner`，
  并让 service 的 `userId` 真正有归属校验（Controller 层已经拦在入口）。

### BUG-211: 三个"对象归属"不校验的地方：列 / 迭代 / 审批目标 [High]

这一条是三个同族缺陷，症状不同、根因相同：**校验的是路径里那个"我有权限的对象"，而不是"真正被写的对象"**。

1. **看板列**：`PUT /api/issues` 的 `columnId` 谁都不查"这一列是不是本项目的列"。
   写成别的项目的列之后，`BoardService.getBoard` 只按 `issue.project_id` 取任务、再按"本项目列"分组渲染，
   于是这张卡**在任何一列里都找不到** —— 数据还在库里，用户看到的是"我的卡丢了"。
   拖卡路径更糟：`shiftSortOrdersFrom` 会对**别人项目**的 `issues` 行做区间 UPDATE（跨项目写）。
2. **迭代**：`PUT /api/sprints/{issueId}/add-to-sprint/{sprintId}` 只
   `assertTeamMemberBySprint(sprintId)`。路径里 issueId 在前、sprintId 在后，于是
   "管得住自己的迭代"就等于"能改任意任务的 sprintId"：那张卡从原项目的排期里消失，
   却出现在别人的燃尽图/速度图上。
3. **审批**：`ApprovalService#create` 只校验"你是这个团队的成员"，`dataJson` 原样存进库；
   执行时 `ApprovalExecutionService#deleteProject` 从 `dataJson.projectId` 取目标直接删。
   `teamId` 与 `dataJson.projectId` 从未比对 —— 在自己团队里提一条"删除项目 424"，
   审批人看到的是本团队的一条普通申请，点通过就真删了别人团队的项目（混淆代理）。
   审批人没做错任何事，错在单子没人核对归属。
- **取证**：
  - 列：探针第 7 条 —— 修之前"接口=接受"，`GET /board/{项目}` 里那张卡**没了**（`挪完还在自己看板上=false`）。
  - 迭代：探针第 6c/6d 条 —— 外人用**自己项目**的迭代去拽别人的卡，修之前 200 且 `sprintId` 被改。
  - 审批：探针第 8/8b 条 —— 修之前"建单=成功 审批=200 靶子项目还在=false"，**真删了**。
- **修法**：
  - `IssueService#updateInternal` 与 `BoardService#moveIssue` 统一走新加的
    `requireColumnOfProject(columnId, projectId)`（列不存在 → 404；不属于本项目 → 400 可读文案）。
    move 路径把这句放在工作流校验**之前**：列都不属于本项目时，先讲工作流只会让人更糊涂。
  - `SprintService#addIssueToSprint` 校验 `issue.projectId == sprint.projectId`。
  - `ApprovalService#create` 加 `requireTargetBelongsToTeam`（解析 dataJson 里可选的 `projectId`，
    项目必须属于这张单子的团队）；`ApprovalExecutionService#deleteProject` 再校一次（两道门，
    因为"真动手"在这里，历史 dataJson 也可能是直接改库塞进来的）。

### BUG-212: 删掉项目后用同一个 Key 再建，返回 500「服务器内部错误」 [Medium]

- **现象**：`DELETE /api/projects/{id}`（软删）→ `POST /api/projects` 用同一个 `key` → **http 500**。
- **取证**（本地实测三次都重现）：
  ```
  建项目 key=RK3565 → code=200；删掉 → code=200；同 Key 再建 → http=500「服务器内部错误」
  ```
- **根因**：`ProjectService.create` 的唯一性检查用 `projectMapper.exists(...)`，MyBatis-Plus 的逻辑删除
  会给它加上 `deleted = 0`；而 `projects.uk_project_key` 是**索引层面**的唯一，不看 `deleted` 标记。
  于是"检查说没有、插入撞唯一键"，`DuplicateKeyException` 不属于 `ConcurrencyFailureException`，
  落到 `handleOther` → 500。`ProjectMapper#selectAllKeysIncludingDeleted()` 这个方法是当初
  为同一个坑写的（注释里写着 v2.19.5 的同类事故），但 `create` 一直没用它。
  另一处同样成因：检查用的是**未大写**的原始值，写库才 `toUpperCase()`，顺序反了。
- **修法**：先 `trim().toUpperCase()` 再查 `selectAllKeysIncludingDeleted()`，
  冲突时给可读的 409「项目Key「RK3565」已被占用（已删除的项目同样占着这个 Key）」；
  并对并发抢同一 Key 的 `DuplicateKeyException` 兜成 409（那是一次正常的并发结果，不是服务器错误）。
- **验证**：同一条命令现在回 `code=409` + 上面那句文案（500 → 409）。

### BUG-213: 两张故事互设父级之后，任务列表永久 500 [High]

- **现象**：`A.parentId = B`、`B.parentId = A` —— 两次**普通更新**就能做到（写入侧只校验"父级是 STORY"，
  没有环检测）。之后一次列表查询就会无限递归 → `StackOverflowError`。
- **为什么这一次不是"偶发 500"**：`StackOverflowError` 是 `Error`，`GlobalExceptionHandler` 的
  `@ExceptionHandler(Exception.class)` 接不住；只要这两行数据还在，**任务列表、看板、工作台全部 500**，
  而且没有任何界面能把它改回来（只能改库）。
- **取证**（本地实跑）：
  ```
  A.parentId=B → code=200 更新成功
  B.parentId=A → code=200 更新成功      ← 成环被放行
  查询列表     → http=500 服务器内部错误 ← 读侧爆栈
  ```
- **修法**：两道。
  - 写入侧 `requireAcyclicParent(issueId, parentId)`：顺着 parentId 往上走（深度上限 50），
    撞到自己就 400「不能把任务挂到它自己的子任务下面（父子关系会成环）」。
  - 读取侧 `BatchContext.visiting`：递归组装子任务时标住"这一支已经在栈上"，环就停在重复节点上。
    库里已有的历史环也不会再把整个接口打死（兜底，不是正道）。
- **验证**：同上三步重跑 → 第二次写入 `code=400`（可读文案），列表查询 `code=200` 正常返回。

### BUG-214: 团队邀了人，他的首页说"加入或创建团队，开始第一个项目" [Medium]

- **现象**：团队管理员 `POST /api/teams/invite` 拉一个新人进来，新人打开首页看到的是
  **全新用户**的空仪表盘（"全部为 0 / 进来先建个团队"），但项目列表和看板都进得去。
- **取证**（本地，团队 1 有 2 个项目）：
  ```
  /projects/my → 1:Mimo 演示项目 / 24:示例项目：移动端改版
  /dashboard   → totalIssues:0 myProjects:[] ...（全 0）
  ```
- **根因**：同一个问题有两套口径 —— 权限判定与 `/projects/my` 走 `team_members`；
  首页仪表盘 `DashboardService` 走 `project_members`。`ProjectService.create` 会把团队成员回填进
  `project_members`，但 `TeamService.inviteMember` **只插 team_members**。反向同理：`removeMember`
  只删 team_members，被移除的人仍留在 project_members 里，首页继续把他的旧项目算进去、点进去却 403。
- **修法**：邀请/移除成员时同步维护 `project_members`（邀请按团队现有项目插入、角色继承团队角色；
  移除按团队项目删除）。
- **验证**：同一条命令重跑 → `/dashboard` 变成 `totalIssues:20 inProgressIssues:6 doneIssues:7
  myProjects:[1,24]`，与 `/projects/my` 一致。

### BUG-207: 审批管理的三件事对不上：谁能进、进了看什么、空状态说什么 [High]

这一条是"界面撒谎"的典型，三个层面叠在一起：

1. **普通成员手打 `/admin/levels` 能看到整页 L1~L4 卡片**，只是数据请求被后端 403 挡住
   —— 页面半开着，菜单里却没有这个入口。守卫与菜单不同口径。
2. **审批管理页对团队管理员是坏的**：`fetchData()` 无脑调 `getAllPendingApprovals()`（仅系统管理员），
   团队管理员必然 403；而它是 `Promise.all([...])`，一个失败两个都丢，`catch {}` 又把错误吞掉 ——
   于是「待审批」和「我的申请」**同时**变成"现在没有需要你审批的请求"／"你还没提过审批请求"。
   量到的实情：`lisi`（团队管理员）的 `/approvals/my` 有 **100 条**记录，页面却说"你还没提过"。
3. **入口本身也藏了**：侧边栏「审批管理」按 `approval.manage` 权限码显示，团队管理员没有这个码
   → 有功能、没入口。
- **修法**：
  - `ApprovalList.vue` 改成按 `adminScope` 取数：`SYSTEM` → 全员待审批；`TEAM` → 逐个团队问
    `GET /approvals/team/{id}/pending`（后端对非审批人回 403，跳过即可）并按 id 去重合并；
    `NONE` → **不发待审批的请求**，只显示「我的申请」（标题也从「处理团队成员的审批请求」变成
    「你提过的审批请求与处理结果」）。两个标签页**独立请求、独立报错**，
    读失败时给「没读出来（不是没有请求）」+ 重试按钮，与"真的没有"分开显示。
  - `/admin/levels` 的 `requiresPermission` 补成 `level.manage`；`/admin/audit-logs`、
    `/admin/webhooks`、`/admin/email-send-logs` 的守卫码从统一的 `role.manage` 改成各自菜单用的
    `audit.log.view` / `settings.manage`（以前只有 `settings.manage` 的账号菜单里看得见、点进去被弹回）。
  - 侧边栏「审批管理」加 `anyManager`：管理员**或**团队管理员都可见（普通成员没有入口，
    但他靠通知点进来 —— 见下面那条坑）。
- **两条自己踩过的坑（记下来免得下次重犯）**：
  1. 给这一页加 `requiresManager` 守卫的第一版直接读 `userStore.adminScope`，
     结果 **admin 自己也被弹回工作台**——刷新页面时 token 在 localStorage、`userInfo` 还是空的，
     `adminScope` 退回 `"NONE"`。修法是守卫里先 `await userStore.fetchUserInfo()`
     （现在这条 await 放在 `requiresPermission` 分支里，同族问题一起治）。
  2. **更重的那一刀是给整页加门槛**本身：CI run #112 红在 `chain-links.mjs` 的
     「审批通知点击后到审批页并高亮该请求」——申请人点通知要去看自己的申请进度，
     而门槛把他弹回了工作台。**本机是绿的**，因为本机 `lisi` 恰好是团队管理员；
     CI 是新库，`lisi` 不是 → `NONE` → 弹走。定案：这一页**不设** `requiresManager`，
     对外开；「待审批」只用 `v-if="isManager"` 藏起来，普通成员看到的是自己的申请列表。
     **教训**：拿"谁能进"当权限修复时，先问一句"进不来的人原本要在这一页干什么"。
- **验证**（三个账号各走一遍，`/admin/approvals` + `/admin/levels`）：

| 账号 | 侧边栏有「审批管理」 | `/admin/approvals` | `/admin/levels` | 「我的申请」 |
|---|---|---|---|---|
| admin（`SYSTEM`） | ✅ | 打开，两个标签；待审批 1 行（含走查那条，团队列有值） | 打开，4 张卡片 | 空态（他自己没提过） |
| lisi（`TEAM`） | ✅（修之前：没有） | 打开，两个标签；能看到它团队那条 | 弹回 `/`，提示「无访问权限：level.manage」 | **100 条**（修之前：说"你还没提过"） |
| 真·普通成员（`NONE`） | ✅ 没有（正确） | **能进**，但只有「我的申请」一个标签（副标题改成「你提过的审批请求与处理结果」） | 弹回 `/`（修之前：整页能看） | 空态：他自己确实没提过 |

### BUG-208: 每个页面的控制台都在报 unload 权限策略违规 [Low]

- **现象**：所有页面的控制台都有一条
  `[Violation] Permissions policy violation: unload is not allowed in this document.`
- **溯源**（`addInitScript` 包一层 `window.addEventListener` 才定位到）：
  `sockjs-client/lib/utils/event.js` 的 `attachEvent("unload")`（WebSocket 掉线重连那套），
  加上 `vue-router` 的 `useHistoryListeners` 注册 `pagehide`。**跟业务代码一行关系都没有**。
- **为什么值得修**：一条每页都出现的错误，用户不会读，但它把"新错误"淹掉了 —— 真出问题时也分不清。
- **修法**：显式对 unload opt-in —— dev 在 `vite.config.ts` 的 `server.headers`，生产在
  `frontend/nginx.conf` 的 `add_header Permissions-Policy "unload=(self)" always`（**两边都要**，
  只改一边就是"本地看不见、线上天天报"）。代价写在配置文件的注释里：这一页可能进不了 bfcache；
  哪天把 sockjs 换成原生 WebSocket，这行就该删掉。
- **验证**：新探针 `e2e/console-clean.mjs`（5 个页面）—— 加头之前 **5 条**违规、加头之后 **0 条**；
  未捕获异常两轮都是 0 条。

### 顺手清掉的（用例侧的洞，不单列 BUG 编号）

1. **探针自己的清理在撒谎**：`cross-team-guard.mjs` 建完临时团队后要用管理员 token 删，
   而 `TeamService#deleteTeam` 只允许**团队所有者**（系统管理员也不行，文案就是「仅团队所有者可删除团队」）。
   接口静默拒绝，探针不核返回码 —— 于是开发库里留了 6 个 `zz外人团队…`。收尾时在库里数出来的。
   修法：清理改用它自己的 token，并新增第 9 条断言「探针自己建的团队/项目都删干净了」。
   **这条记在这里的意思是**：尺子也必须遵守"运行完什么都不留下"，否则每跑一次库就更脏一点。
2. `e2e/cleanup-residue.sql` 补 `zz%` 前缀（用户 / 项目 / 团队 / 工作项标题）。
   外人的**账号**删不掉（仓库至今没有删除用户 API），只能靠这个兜底 —— 也是计划书里那条欠账的现场证据。
4. **CI 注解被「连坐」噪音挤掉真因**：run #112 红了两个套件，但注解里
   
ehearse.log 不存在 / probe-concurrent.log 不存在 / probe-ui.log 不存在 这类**后果**
   占掉了失败注解的名额（Actions 每步约 10 条），dmin-flow 那条真因被挤出去了 ——
   只能看到它的名字，看不到是哪一条。改法：连坐的日志缺失降级成 ::notice::（不占名额）；
   e2e 注解的 grep 从 6 条放到 12 条，并收进 用例执行异常 / TimeoutError / page.waitFor
   （**抛异常退出**的套件没有 FAIL 行，以前连栈都进不了注解）。
3. 本机演示库清了一次：`users 13 → 5`、`teams 13 → 3`、`projects 11 → 3`（都是逻辑删除的墓碑），
   `issues_live` 仍是 20、孤儿通知 0、孤儿燃尽 0。

### BUG-215: 全员任务流在空库里一张卡都没有，用例等到 25 秒超时打死整套 [High]

- **现象**：CI 连红三轮（#112 / #113 / #114）都在 `admin-flow.mjs`，报 `TimeoutError`；
  本机连跑三次 26/26 全绿。**本机绿、CI 红**这件事以前都是"靠碰巧有数据"（BUG-118 的老毛病）。
- **怎么定位的**（这轮先补了取证，才拿到答案）：
  - 注解被截断，只剩一行 `name: 'TimeoutError'`。先把 **失败套件的「输出尾部」挤进注解**
    （`run-all` 一定会打那 25 行），并把连坐的"日志不存在"降级成 `::notice::`（不占名额）——
    run #114 立刻给出**行号**：`admin-flow.mjs:208`，
    `waiting for locator('.flow-task').first().locator('.flow-task__title')`。
  - 第 208 行是「点任务卡片打开详情抽屉」，它前面要有一张 `.flow-task`。也就是说：
    **全员流一列一列都是空的**。
  - 根因不在前端也不在后端：空库预热补的两张**基线卡没有负责人** ——
    `seed-fresh-db.mjs` 只给了 `projectId / columnId / title / status`，
    `assigneeId` 是空的；而「全员任务流」是按**成员**分列、只放"分配给他的未完成任务"。
    没有负责人的卡不会出现在任何一个成员列里，于是 `.flow-task` = 0。
  - 本机为什么绿：开发库里有 `DEMO4-7`（zhangsan 负责、进行中、没提交过验收），
    全套用例一直是"碰巧有卡可用"。**这不是"本机代码更好"，是本机数据更旧。**
- **修法**（按本仓库的规矩：用例自己造、自己删）：
  1. `admin-flow` 进入全员流后先看 `/workbench/team` 有没有"带任务的成员"；没有就**自己造一张锚点卡**：
     优先挑名字带「进行中」的非终态列、`assigneeId` 给**别人**（自己负责的卡验不出"管理员代提交"），
     造完重读一次接口真值，收尾统一 `DELETE`（自造的卡都记在 `createdIssueIds` 里，
     删不掉会打 `⚠` 让你去 `cleanup-residue.sql` 查）。
  2. 顺手把"一张卡都没有"从**超时**改成**一条 FAIL + 跳过那三条抽屉检查**：
     以前是 `await ...innerText()` 等到 25 秒超时，把整套 26 条一起打死，
     剩下 20 多条一条数据都拿不到 —— 下次还是只能从注解里猜。
  3. `cleanup-residue.sql` 兜底两个标题前缀：`全员流锚点%`、`代提交验证%`。
- **验证**：
  - 本机 `E2E_FORCE_ANCHOR=1 node e2e/admin-flow.mjs`（开发库有卡，平时走不到这条路，
    所以留了这么个开关专门练它）→ **26/26**，日志里能看到
    `造了一张锚点卡：DEMO-…（zhangsan 负责，列 进行中）` 和 `收尾删掉自造的工作项：12022→200`；
    这条路顺带把「在项目里打开」那条 20 秒等待（第 571 行）也真跑了一遍。
  - 不带开关跑 `admin-flow` → 26/26（走原来的"用库里现成的卡"分支）。
- **同一个洞还有第二个受害者（CI #116）**：套件修好之后，红的是**控件探针**——
  `浮层没量成=1（任务详情抽屉）`。原因一模一样：探针打开抽屉要点一张 `.flow-task`，
  而 admin-flow 收尾把自己造的卡删了（**这是对的**），库又回到"没有带负责人的卡"。
  所以 `probe-ui.mjs` 也按同一套规矩自己造：没卡就造一张（优先「进行中」列、指派别人），
  量完统一 `DELETE`（实测 `DEMO-855` 造出来、抽屉四项全 0、`code=200` 删掉）。
  顺手把 gate 的失败行写全 —— 以前只有 `浮层没量成=1（任务详情抽屉）`，
  还得再翻日志才知道是"没卡可点"还是"页面没渲染"；现在带上原因（前 60 字）。
  本机想练这条路：`PROBE_FORCE_ANCHOR=1 node e2e/probe-ui.mjs http://localhost:5173 --gate`。
- **没做到的事（写清楚，别装）**：没有在**空库**上原样复现整套 CI 失败（本机没有第二个空库环境），
  所以"#111 为什么绿"只能推测（大概是前面某套巨例碰巧留了带负责人的卡）——
  这一点**没有证据，不作为结论**。下一次 CI（#115）若仍红，注解里已经会带行号与现场。

### BUG-216: 抽屉里的状态标签在暗色下等于看不见（1:1）[High]

- **怎么发现的**：CI run #115，`admin-flow` 只剩一条红：
  `FAIL 详情抽屉在暗色下无低对比文本 — [{"text":"待开始","ratio":1,"cls":"el-tag__content"}]`。
  对比度 **1** 的意思是"字色和底色完全一样" —— 不是"有点淡"，是**看不见**。
- **根因（两层叠加）**：
  1. `styles/global.css` 里那条修 info 浅色标签的规则是
     `.el-tag--info:not(.is-dark):not(.is-plain)` —— 但 Element Plus 2.x 给 `effect="dark"` 加的类是
     **`el-tag--dark`**，不是 `is-dark`。`effect="plain"` 也一样叫 `el-tag--plain`。
     于是**实色底**的信息标签也被涂成 `--text-secondary`。
  2. 本主题把 `--el-color-info` 定成浅灰蓝 `#94a3b8`（两个主题都是），而抽屉头部那个状态标签用的是
     `effect="dark"`（实色底）→ 底色 `#94a3b8`、文字也被涂成 `#94a3b8`：暗色 **1:1**、亮色 **1.2:1**。
  也就是说：**这条规则从 v2.22.19 写下那天起就是错的**，只是没有一把尺子量过抽屉头部。
- **修法**：
  - 选择器把两种写法都挡掉（`el-tag--dark` / `is-dark`、`el-tag--plain` / `is-plain`），只修浅色底那一种；
  - 抽屉头部的状态标签从 `effect="dark"` 改成 `effect="plain"`（浅底 + 同色字），与全站其它状态标签同一口径。
    为什么不是"换个更深的实色底"：`--el-color-info` 是浅灰蓝，白字压上去本来就只有 2.6:1，
    硬做成"实心徽标"要再造一套深色 token，而这处**没有**"必须最醒目"的理由。
- **验证（量出来的，不是看着像）**：同一把尺子再量一次抽屉头部：
  改前 `contentColor = rgb(148,163,184)`、`tagBg = rgb(148,163,184)`；
  改后 `cls = el-tag--info el-tag--plain`、字 `#94a3b8` 压在 `#141414` 上（≈7:1）。
  `admin-flow` 26/26 重新跑绿；`theme_literals --check` 0 处、`check-unstyled` 通过。

### 二、量了但没修的（写进下一轮清单，不假装做完了）

这轮按"能复现 → 能修 → 能验"的判据筛了一批，下面这些**读代码能看出问题、但没在这轮动手**，
每条都把证据位置写下来，下一轮照着做，不重新找：

| # | 问题 | 位置 | 为什么这轮不动 |
|---|---|---|---|
| 1 | 分页参数没有服务端上限（`size=100000` 会真拉十万行整行进内存） | `IssueDTO.QueryRequest` / `MyBatisPlusConfig`（`PaginationInnerInterceptor` 没设 `maxLimit`）/ `NotificationService#listByUser` | 要连 `maxLimit` + DTO 校验 + 前端所有列表页一起收，属于改口径，得单列一轮 |
| 2 | 任务版本号"先查后 +1"没锁，并发撞 `uk_issue_version` 会 500 并把这次编辑一起回滚 | `IssueVersionService#recordCurrent` | 需要并发压测复现，且修法（`MAX+1` 单条 SQL 或重试）要同时改 `generateSnapshot` 同族问题 |
| 3 | `SprintService` 的一组写方法没有 `@Transactional`（完成迭代+迁移任务半途失败会分裂） | `SprintService` 的 start/complete/quick/completeWithMigration/addIssueToSprint | 需要造"中途失败"才能证明，先记着 |
| 4 | Wiki 浏览量 +1 用整行 `updateById` 回写，会把同事刚保存的正文覆盖回去 | `WikiService#getPage` | 同上，要并发才复现；修法很小（`setSql("view_count = view_count + 1")`） |
| 5 | `IssueService#delete` 每步 `catch + log` 后继续，接口照回"删除成功"，子表可能一条没删 | `IssueService#delete`（6 个 catch 全部只 log） | 要制造子表锁超时才能证明 |
| 6 | CSV 导出没处理公式前缀（任务标题以 `=`/`+`/`-`/`@` 开头时 Excel 会执行） | `DataPortController#q` | 小改动，但这轮已经改了 8 个后端文件，先收口 |
| 7 | 业务异常的 HTTP 状态恒为 200（`code=403` 放在 body 里） | `GlobalExceptionHandler#handleBusinessException` | 这是全仓口径，改它要连带改前端 `blob` 下载判断与全部用例断言，必须单列一轮并有计划书 |
| 8 | `issue.getReporterId().equals(userId)` 未判空 | `IssueChangeRequestService:129` | 要造 `reporter_id IS NULL` 的历史数据才能证明，先记着 |
| 9 | `getSprintWorkload` 的 `issueCount` 数的是工时条数而不是任务数 | `WorkLogService:157` | 纯统计口径，等下一轮和工时报表一起改 |

### 三、收口

- 后端单测 **324** 条（40 个测试类，较上轮 +1：新增"拖到别的项目的列必须被拒"），全绿。
- e2e：17 套 **197** 检查点 + **6 探针**（新增「跨团队写越权」17 条、「控制台噪声」2 条）。
- 前端 `vue-tsc --noEmit`、`check-unstyled`、`theme_literals --check`、`buglog_stats --check` 全干净。
- 每一条修改都带"修之前/修之后"两组实测数字（见各条目），没有一条是靠读代码宣布修好的。

> **一句话总结这一轮**：读接口的越权早就有了尺子（26 条全绿），写接口一条都没有 ——
> 一量就有 7 个洞，其中最重的那条是"在自己团队里提一条审批，就能删掉别人团队的项目"。

### 四、CI 现在的样子（写完这一轮，红绿都记下来）

这一轮 CI 连红了五次才转绿，五次红**没有一次**是"改坏了业务代码"，全是"尺子/用例的假设在空库上不成立"
或者"尺子在量的地方本来就坏了"：

| run | 提交 | 红在哪 | 真因 | 修法 |
|---|---|---|---|---|
| #112 | `1be1816` | `chain-links` 审批通知点击后到不了审批页 | 上一版给 `/admin/approvals` 加的 `requiresManager` 把**申请人**也弹走了（本机 lisi 恰好是团队管理员，CI 新库不是） | 这一页对所有人开放，「待审批」用 `v-if` 只给管理者 |
| #113 | `25f3eed` | `admin-flow` `TimeoutError`，注解里只剩 `name: 'TimeoutError'` | **注解被截断**，还没定位 | 注解先带失败套件的「输出尾部」；连坐的"日志不存在"降级成 notice |
| #114 | `0da5d2d` | `admin-flow:208` `.flow-task` 一张都没有 | 空库基线卡**没有负责人** → 全员流按成员分列，全是空的（BUG-215） | 用例自己造锚点卡 + 收尾删；没卡时记 FAIL 而不是超时 |
| #115 | `e49b77c` | 抽屉「待开始」标签对比度 **1:1** | `global.css` 用 `:not(.is-dark)` 挡 `effect="dark"`，而 Element 的类名是 `el-tag--dark`（BUG-216） | 选择器补齐 + 抽屉改 `plain` |
| #116 | `838284b` | 套件全绿，红的是**控件探针**：`浮层没量成=1（任务详情抽屉）` | 同一个洞的第二个受害者（探针也靠"库里碰巧有卡"） | 探针同样自己造、量完删；gate 失败行带上原因 |
| **#117** | `c6c35c8` | **全绿** | — | 后端单测 → 打包 → 建表自检 → e2e 17 套 197 → 控件探针四项全 0 → 静态体检 → 量级数据 → 性能探针 → 并发 20 → 备份恢复演练 → 双实例，**30 个步骤全 success** |

**还没定位的一次（写清楚，别装成绿的）**：`#118`（`c3a0f03`，**只改了文档**）红在 `next-step.mjs`，
而 `#117`（`c6c35c8`）同一份功能代码是全绿的 → 判定为**抖动/环境相关**，不是这段改动引起的。
本机连跑 3 次 `next-step` 都是 6/6。这次连"是哪一条红"都没拿到 —— 因为它的尾巴 25 行全是 PASS
和「报告目录」，`FAIL` 被截在上面。所以又补了两处（都是"让失败自己说话"）：
`run-all` 失败时**先列出全部 FAIL 行**再打尾巴（最多 12 条）；Actions 注解也把 FAIL 行放在最前面，
尾巴只留 4 行。下次再红，注解第一行就是那条失败项。

**这五次红教会我们的一件事**：本机常年绿的用例，在空库/慢 runner 上会红——而红的**报错信息**
往往只够你说"这里不行"，不够说"为什么"。这一轮真正省时间的动作不是哪一次修代码，
而是**先把"失败现场"塞进匿名也能读到的地方**（注解），再修。这一条已经写进 `AGENTS.md` 的决策表。

## v2.22.29 — 空列和空泳道那片「暂无」，根本不是投放区（BUG-204）(2026-12-10)

### 上一轮留下的尾巴

v2.22.24（BUG-197）给两张卡片的手势都加了 `delay`，但当时只写了一句「缺陷泳道那一组没单独量过」。
这轮就补这把尺子：给 `e2e/probe-touch-drag.mjs` 加一段缺陷泳道（轻扫不许改状态、长按 300ms 必须能换泳道），
触屏探针 16 条 → **25** 条。

### 量出来的却是另一件事

探针第一次跑就红在「长按缺陷卡拖到右边那一列 → 状态没变」。追下去是三个层次，**前两个都是尺子自己的错**：

1. **落点算错**：探针拿"整列"的 box 去算落点，而 Sortable 只认列表本体（`.bug-column-body`）。
   空泳道的列表只有 45px 高，算出来的落点 y=414 已经在列表外面（列表 357..402）——拖了等于白拖。
2. **差点误判成 `:put` 签名写错**：Sortable 的 `group.put` 签名是 `(to, from, dragEl, evt)`，
   而模板里写的是 `(evt) => evt?.fromEl?.classList…`，看着就不对。于是写了个**变体矩阵**逐个真拖一遍：
   `() => true` / `!!from` / `!!from?.el` / `String(from.el.className)` / `contains(...)`——
   **五种写法全都能拖**。说明 vuedraggable 传进来的第一个参数就是事件对象，`evt.fromEl` 是当时的来源元素，
   原写法没问题。**结论：不是缺陷，不改行为**（只把写法换成显式签名，理由写在模板注释里，
   免得下一个人照着"看起来像错的"再改一遍）。
3. **真正的问题在几何**：把落点改回列表本体之后，**空列 / 空泳道的"暂无"那片**还是弹回——
   因为占位元素在列表**外面**，那片区域不属于任何 Sortable 列表。

### BUG-204: 空列 / 空泳道里「暂无任务」那片拖不进去，而且不报错 [Medium]

- **现象**：往一个空列（或空缺陷泳道）里拖卡，落在列的中下部（"暂无任务"图标那一带）→ 卡片**静默弹回原位**，
  一句提示都没有；只有落在列表顶部那 45–70px 里才放得进去。
- **为什么这么久没发现**：这条列平时"有卡"，列表被卡片撑满，整列都是投放区；只有**空列**才露出来。
  而空列恰恰是「新建一列 → 把卡挪进去」的必经场景。
- **修法**：
  - 占位改成绝对定位压在列表上方 + `pointer-events: none`：看得见"这列是空的"，指针却穿过去落在列表上；
  - 列表 `min-height` 70 → **120**（缺陷泳道那条 45 → 120），让整列可视区基本都落在投放区内。
  - **为什么不能把占位放进 draggable 内部**（第一版就是这么试的，红了一次）：Sortable 判断"空列表"用的是
    `lastChild(list)`，列表里只要有任何子节点（哪怕只是一句"暂无任务"），空列表投放判定就整条失效，
    拖过去仍然弹回。这条写在模板注释里。
- **定级 Medium**：不是"功能没有"（列表顶部能放、详情页也能改状态），但它是**静默失败**——
  用户以为拖过去了，界面弹回来什么也不说。

### 实测（A/B：同一手势、同一份数据，只改几何）

"修之前"那一列是**运行时注入旧 CSS** 量出来的（`min-height` 压回去 + 占位回到文档流），不是靠回忆：

| 场景 | 修之前 | 修之后 |
|---|---|---|
| 缺陷泳道：拖到空泳道的"暂无"那片 | 列表 **45px**（357..402），落点 y=430 → 弹回 ❌ | 列表 **120px**（357..477），落点 y=437 → `bugStatus=CONFIRMED` ✅ |
| 任务列：拖到空列的"暂无任务"上 | 列表 **70px**（370..440），落点 y=484 → 弹回 ❌ | 列表 **120px**（370..490），落点 y=410 → `columnId=2` ✅ |

### 缺陷泳道的触屏手势：量过了，是好的

补的那一段探针（8 条断言）：6 条泳道都渲染出来 → 能找到刚建的缺陷卡 → **轻扫 180px 不按**：
库里 `bugStatus` 仍是 `NEW`（没被拖走）→ 长按 300ms 再拖到相邻泳道：库里变成 `CONFIRMED` ✅。
顺带量到一条："目标泳道的列表 120px / 整列 164px"——投放区覆盖了整条泳道的大部分（这条断言留着防回退）。

### 顺手清掉的

- 本机演示库累积了 12 张遗留测试卡（8 张 `E2E任务…`、4 张 `误拖诊断…`）和 1 个遗留列
  （`投放测试列-…`，里面还塞着 4 张被误拖进去的卡）。都删了，看板回到 `待办 1 / 进行中 0 / 已完成 4`。
  顺带说明一件事：**空列平时根本看不到**，所以这条缺陷能活这么久。
- 探针收尾从"把缺陷卡状态写回 NEW"改成"直接删卡"：缺陷状态是单向门禁
  （`CONFIRMED` 回不到 `NEW`，接口 400），写回这一步注定失败，留着只会让日志撒谎。
- **顺藤摸到第二个"留垃圾"的地方**：`e2e/core-flows.mjs` 建完卡从不删，每跑一次演示库多一张
  「E2E任务…」（那 8 张就是这么来的）。补了收尾（用页面里的 token 走同一个 `DELETE /api/issues/{id}`），
  实测跑完 `（收尾删掉用例建的卡 11883：HTTP 200）`、6/6 通过、看板回到 `待办 1 / 进行中 0 / 已完成 4`。

### CI #107 打回第三条：用例靠别人留下的卡（BUG-205）

把 `core-flows` 的收尾补上（上面那条）之后，CI 立刻红了，而且不是一处：

| 套件 | CI #107 的结果 | 真因 |
|---|---|---|
| 新手引导（tour） | 失败 9/11 | 「4.跳过后页面仍可点击 — 卡片可点=false」「10.…页面卡片=0」：引导里有两步锚在卡片上，页面上一张卡都没有 |
| AI 降级（ai-degrade） | 失败 2/3 | `waitForSelector('.issue-card-wrapper')` 等 20 秒等不到 |
| 看板列设置（board-column-settings） | 失败（**0s**） | 第 193 行直接 `throw`：「演示看板上没有带卡片的列，用例没法验『有卡的列删不掉』」 |
| 链路口径（chain-links） | 失败（**0s**） | 第 118 行直接 `throw`：「项目下没有工作项」 |

四套要的是同一件事：**看板上得有卡**。而 CI 的库是每次新建的——迁移建表 + 灌演示账号 +
`e2e/seed-fresh-db.mjs` 建团队/项目/三列，**一张工作项都没有**。以前它们能过，是因为前面跑的
`core-flows` 每跑一次就往待办里留一张「E2E任务…」，后面的套件顺手拿它当锚点。
说白了是**库里的垃圾数据把用例喂饱了**。

### BUG-205: 四套用例默认「看板上一定有卡」，空库上整套 0 秒退出 [Low]

（用例侧。定级 Low：不影响用户，但会让 CI 的结论不可信——红了看不出为什么。）

- **现象**：CI #107 里四套红，其中两套是 `失败（0s）`：注解里只有一句「失败」，没有一行 PASS/FAIL。
- **真因**：三处硬前提（"有卡/有工作项/有带卡的列"）写在 `throw` 里，空库直接抛；一处是引导那两步
  锚在卡片上，没卡就少讲两步（BUG-185 的老问题，只是这次是"整页没卡"）。
- **修法**（两条都不是"把卡留下别删"）：
  1. **基线数据归预热脚本**：`e2e/seed-fresh-db.mjs` 在"项目里一张工作项都没有"时补两张
     `基线任务-1/2`（放进第一个非终态列，幂等——有卡就不动）。空库的默认形状从"三列、零卡"
     变成"三列、两张可拖可点的卡"，和开发机的演示库同形。
  2. **用例自己造、自己删**（五处）：`tour.mjs`（建卡 + `finally` 删，顺带多一条断言「0.用例自己造一张卡」）；
     `chain-links.mjs`（没有工作项就自己建一张，收尾删）；`board-column-settings.mjs`（没有"带卡的列"
     就自己建一张塞进第一个非终态列，收尾删）；`board-column-order.mjs`（起点列改成"**非终态列里的
     任务卡**"——它以前拿"第一个有卡的列"，演示库里那是已完成，拖出来被验收门禁拒绝
     `HTTP 200 + code 409`，看起来像"把手抢了卡片手势"）；`core-flows.mjs`（收尾删卡，见上）；
     `main-chain.mjs`（**注释里写着"删不掉再让 admin 兜底"，代码里根本没有兜底那一步**——于是每跑一次
     就在库里留一个「e2e项目验收…」，攒到 **12 个**才在清库时被发现；拿 admin 删一个实测 200，能删。
     补上兜底，并把清理结果打进日志：`清理：issue=200 / project=200 / team=200`）。
- **证据**：`seed-fresh-db.mjs` 的建卡 payload 真跑过一遍（建出 `DEMO-755`、「基线卡-探针校验」落在待办、
  `DELETE` 回 200、看板回到 `待办 1 / 进行中 0 / 已完成 4`）；`tour.mjs` 12/12、`core-flows` 6/6
  并打印「收尾删掉用例建的卡 …：HTTP 200」；本机 `run-all --probes` 全绿。
  空库分支（"补两张基线卡"）本机演示库里有卡，没法就地量——下次 CI run 会给真证据，这条写在下面。

### BUG-206: 「@提及通知」这条在开发机上一直是红的——被 @ 的人正好是指派人 [Low]

（用例侧。Low：用户看到的行为是**对的**，错的是用例挑卡的方式；但"同一份代码两套结论"本身就是质量问题。）

- **现象**：`chain-links.mjs` 的「@提及通知点击后直达工作项详情」在开发机上红——等 `.notif-item` 里
  文本「提到了你」超时 15 秒；同一套用例在 CI 上却是绿的。
- **量到的真因**：后端 `CommentService#notifyMentions` 有一行
  `if (target.getId().equals(notifiedAssignee)) continue;` —— **被 @ 的人如果刚收到「新评论」通知，
  就不再发「提到了你」**（避免同一件事打扰两次，这是有意的设计，不是漏发）。用例拿的是 `issues[0]`，
  本地演示库里那是 `DEMO-1`，它的指派人恰好是 admin，于是这条断言永远等不到「提到了你」。
  CI 的库里没有 `DEMO-1`，取到的是空指派卡，所以绿——**红的绿的都不是因为功能本身**。
- **取证**：`SELECT … FROM notifications WHERE type='MENTION'` 里，本地最后一条 MENTION 停在
  **2026-11-25**（`DEMO-1` 的指派人换成 admin 之后就没再产生过）；修完这条用例再跑，新记录正常出现。
- **修法**：挑卡时优先挑**指派人不是自己**的那条；一条都没有就自己造一张空指派的卡（收尾删）。
  跑完 `5/5 通过`，@提及那条的落点是 `/projects/1/board?issue=2`（`DEMO-2`，指派人是 lisi）。
- **顺手记一句产品口径**：这条**不是**产品 bug。别"顺手统一"成"总是发两条通知"——
  同一件事打扰两次，用户会关掉通知。

### 顺手清掉的（补）

- 本机演示库里还压着 **12 个** `e2e项目验收…` 项目（`main-chain` 每次跑留一个，见上）。
  已全部删掉：`GET /projects/my` 现在只剩 `Mimo 演示项目(1)` 与 `示例项目：移动端改版(24)`。

### 收口

`e2e` 17 套 **197** 条 + 4 探针（触屏探针 **25** 条）全绿；`vue-tsc` / `check-unstyled` /
`theme_literals --check` / `buglog_stats --check` 全部干净；本轮不动后端（后端 323 条单测不受影响）。

**CI #108（commit `099f43a`）全绿，18 分 56 秒**（两个 job 都绿，含 `two-instance`）——
这是"空库补基线卡"这条路径第一次在真实 runner 上走通：CI 的库每次都是新建的，
`seed-fresh-db` 走的是**悲观分支**（一张工作项都没有 → 补两张），而四套原来靠"别人留的卡"的用例
也都自己造了自己删。上一轮 #107 红的是同一批，9 分 53 秒。

> **空库分支怎么量的**：演示库有卡，`seed-fresh-db` 在本机走的是"已有工作项，不补"那条。为了不靠"应该能行"，
> 用它同样的 payload 在一个**真的空项目**上跑了一遍：`POST /projects` 建临时项目 416（自动生成三列、零卡）→
> `existing==0` 判定成立 → 建出 `EMPTYCHK-1/2`，「基线任务-1/2」落在**待办**、进行中与已完成仍空 →
> 删卡、删项目都回 200（临时项目已清掉）。也就是说：**乐观分支（有卡就不动）与悲观分支（空库补两张）
> 都真跑过**，不是推理。

---

## v2.22.28 — 列没接入工作流，别等拖一下才知道（BUG-203）(2026-12-10)

### 上一轮留下的尾巴

v2.22.26 把「建列自动接入工作流」补上了，但那时明确写了一句「**历史遗留的死胡同列不会自动修好**」。
这轮先量清这个状态还能不能造出来——能，而且是**设计器自己的合法操作**：

```
① 用设计器接口把「待办」这个节点删掉再保存 → HTTP 200（只留一个终态节点就能存）
② 看板：列还在，列上关于工作流的字段：notInWorkflows（这轮之前：一个都没有）
③ 拖一张 TASK 卡进去 → 400「「待办」这一列还没接入工作流：去…加个节点和连线，或者把这一列删掉」
```

也就是说：列在界面上和别的列一模一样，**用户只有拖一下被拒才知道**。报错文案上一轮已经改得可操作了，
但"提前说"和"撞上了才说"是两件事。

### BUG-203: 列没接入工作流时，列头什么都不说 [Medium]

- **现象**：一列没接进工作流时，看板列头没有任何标记；用户把卡拖进去才被 400 打回来。
- **来源只有两条**：① v2.22.26 之前建的老列（那时建列不补节点）；② 有人在工作流设计器里把节点删了。
- **修法**：
  - 后端 `BoardDTO.ColumnVO` 加 `notInWorkflows`（这一列缺哪些工作项类型的工作流，空 = 正常）；
    `WorkflowService.findColumnsMissingFromWorkflows` 一次查完项目里所有在用工作流，
    逐列算缺口——**没有工作流的类型不算缺口**（那种情况后端放行所有转换，报出来只是噪音）。
  - 前端列头挂一个琥珀色小标「未接入任务工作流」（`data-test="column-not-in-workflow"`），
    悬停说清两件事：后果（任务卡进不了这一列、也出不去）和修法（去设计器加节点和连线，或删掉这一列）。
- **为什么不是红色报错**：这不是"坏了"，是"这一列还没接进流程"，用户可能是有意的（列先建着、稍后接）。

### 实测

```
看板列： 1:待办 / 2:进行中 / 3:已完成
列对象上有哪些字段： id, name, color, sortOrder, isTerminal, notInWorkflows, issues
① 设计器删掉节点「待办」→ HTTP 200
② 看板列还在：是；列上关于工作流的字段：notInWorkflows
③ 拖卡进去 → 400（措辞同上）
④ 还原工作流 → 节点 3 个 / 连线 4 条
```

界面侧（e2e 新增 4 条）：正常时没有标记 → 删掉节点后那一列立刻标出「未接入任务工作流」、
库里缺口正好是 `["TASK"]` → 悬停提示含「进不了这一列」与「工作流设计器」 → 节点加回去标记消失。

### 顺手抓到的一个真问题：套件还原会把终态写回去

第一次跑新用例时红了两次，两次都不是产品的问题，值得记下来：

1. **挑错了列**：用例想删一个非终态节点的列，却用了"用例开始时"的快照挑列——而中间第 7/8 步
   把两个列的终态来回拨过，挑中的正好是当时唯一的终态列，保存被「工作流至少需要一个终态节点」拦下。
   改成**现读一次库**再挑。
2. **快照抓晚了**：工作流快照是在"改完终态之后"抓的，而保存工作流会
   `syncTerminalFlags` 把节点上的终态写回列——于是还原时把中途拨过的终态又写回列上，
   跑完库里变成「待办=终态、已完成=普通列」。改成**在任何改动之前**抓快照，并把工作流还原放在最后一步。
   修完连跑两次，收尾后库里都是 `待办 0 / 进行中 0 / 已完成 1`。

这两条说明 v2.22.26 的"写回列"是真生效的——写回是把双刃剑，谁都可能拿一份过期的配置把列改回去。

---

## v2.22.27 — CI 又红了：这次是引导只讲 4 步（BUG-202）(2026-12-10)

### 现象

v2.22.26 推上去之后 CI #101 红在 10m16s，注解只有一行：

```
FAIL  1.进看板自动出现引导 — popover=1 进度=1 / 4 标题=新建工作项
```

`1 / 4`：看板引导本该有 **6 步**，实际只有 4 步。少掉的正好是锚在卡片上的两步
（计时胶囊 / 卡片上的快捷操作）。本地跑同一套 17 个套件全绿——**只有慢环境才露**。

### 我没能复现，所以先说清楚改的是什么

按"没复现就别急着修"的规矩，我先试着把这一帧复现出来，没成功：

- 把 `/api/board/1` 延迟 2.5 秒 → 引导会**等**（不弹），不是只讲 4 步；
- 把延迟拉到 8 秒 → 超过就绪预算，引导**不弹**（`popover=0`），也不是 4 步；
- 看板接口是「列 + 卡片」一起回来的，所以"列已经渲染、卡片还没到"这一帧在我这儿构造不出来。

也就是说：**根因没坐实**。CI 当时页面到底是什么状态（真空看板？数据晚到？还是别的），
注解里只有一个 `1 / 4` 看不出来。这条按"现象 + 判据"记，不按"我修好了根因"记。

### BUG-202: 引导的就绪门槛靠"猜" [Medium]

- **以前的判据**：DOM 里出现 `.board__column-empty`（任务列空态）就算"数据到了"。
  这是**猜**——列渲染出来的那一瞬间也可能是空的，谁先谁后没有保证。
- **现在的判据**：看板自己报。`ProjectBoard.fetchBoard()` 拉完（**成功或失败**）才把
  `.board__columns[data-board-ready="1"]` 挂上，`useTour.boardDataRendered()` 先看这个属性。
  失败也算就绪——那时看板确实是空的，引导讲 4 步是实话，不能让引导一直等下去。
- **预算也改了**：看板主题的就绪等待 4s → 10s，并写明理由（等的是真数据；等不到就**不弹**，
  宁可不弹也不弹一套少讲两步的）。本地 4s 够用，CI 那种冷启动 + 首屏 chunk 编译会擦边。

### 尺子也一起改了（这次的重点）

原来的第 1 条断言写死「总步数 ≥ 5」，它把两件事混在一起：**产品少讲了两步** 和 **看板本来就空**。
看板真的是空的时候只有 4 步，那是实话，不该判红。现在拆成两条：

| 检查点 | 判据 | 看板空的时候 |
|---|---|---|
| `1.进看板自动出现引导` | 弹了 + 有跳过按钮 + 总步数 ≥ 4，并**打印卡片数** | 通过（4 步） |
| `1b.有卡片时引导是完整 6 步` | 页面上有卡片时，总步数必须 ≥ 6 | 自动通过（0 张卡） |

这样下次再红，注解里会直接写着 `卡片=15 进度=1 / 4`——一眼分辨是"数据没渲染完就起引导"
还是"看板真空"。BUG-185 的回归守卫也还在（第 10 条：接口延迟 2.5 秒仍须 6 步）。

### 实测

```
PASS  1.进看板自动出现引导 — popover=1 进度=1 / 6 标题=新建工作项 卡片=15
PASS  1b.有卡片时引导是完整 6 步 — 卡片=15 进度=1 / 6
PASS  10.看板数据晚到，引导仍是完整 6 步 — 进度=1 / 6 页面卡片=15
通过 11/11
```

引导套件 10 → 11 条；全量 e2e 191 → 192 条检查点。

---

## v2.22.26 — 看板列与工作流：从两套事实到一套（BUG-199/200/201）(2026-12-10)

### 欠账

计划书「还差的」里挂着一句：**「工作流设计器里的节点顺序与看板列顺序仍是两套」**。
这轮把它量到底——不是"顺序"两套，是**名字、存在、能否流入**全是两套。

### 量法：用真接口把四条路径走一遍

```
看板列： 1:待办 / 2:进行中 / 3:已完成
工作流： 1:待办 / 2:进行中 / 3:已完成（4 条连线）

① 新建一列「探针新列」→ 工作流节点 3 个（看板列 4 个）——新列在流程里根本不存在
② 把一张 TASK 卡拖进新列 → 400「工作流不允许从「进行中」转换到「探针新列」」
③ 把「待办」改名成「待办改」→ 看板显示「待办改」，工作流节点还是「待办」
④ 反方向：在设计器里把节点改名 → 保存成功，看板列名纹丝不动
```

四条里有三条是"界面在撒谎"：新列看起来和别的列一模一样却永远拖不进卡；同一个状态在两页上叫两个名字。

### BUG-200: 新建的看板列永远拖不进卡 [High]

- **现象**：看板新建一列，卡片拖过去 400「工作流不允许从「进行中」转换到「新列」」。
  界面上这列和别的列没有任何区别，也没有任何提示。
- **根因**：`board_columns` 与 `workflows.config` 是两份独立数据。建列只写前者；
  而 `validateTransition` 要求"目标列必须在工作流的节点里、且这条连线存在"，否则直接拒。
  于是新列是个**死胡同**：能建、能看、不能用。
- **修复**（`BoardService.createColumn` → `WorkflowService.attachColumnToWorkflows`）：
  建列后自动把它接进项目里所有**在用**工作流——补节点（坐标排在最后一个节点右边）并补连线：
  **非终态列 ↔ 新列 双向**、**新列 → 终态列 单向**。
  - 为什么非终态要双向：第一版只加了"非终态 → 新列"，实测把卡拖进新列后**回不去**了
    （400「不允许从「探针新列」转换到「进行中」」）——新列成了单行道。加上反向边才通。
  - 为什么终态不给"回新列"的边：做完了要回中途，应该先经过某个非终态列，别给流程开暗门。
- **报错也改了措辞**：目标列不在工作流里时不再说「不允许」（那听起来像权限问题），
  直接说「「X」这一列还没接入工作流：去「工作流设计器」给它加个节点和连线，或者把这一列删掉」。

### BUG-199: 列名/颜色两套事实，两个方向都不同步 [Medium]

- **现象**：改看板列名 → 设计器节点名不变；在设计器改节点名 → 看板列名不变。颜色同理。
- **根因**：`board_columns.name/color` 与 `workflows.config.nodes[].name/color` 各存一份，
  两边都不看对方。终态在 v2.22.13 已经收口到列上（`overlayTerminalFlags`），名字没跟上。
- **修复**：跟终态一个套路——
  - 读侧 `overlayColumnIdentity`：绑定到列的节点，名字/颜色一律取列上的值（自由节点不受影响）；
  - 写侧 `syncColumnIdentity`：保存工作流时把节点的名字/颜色写回列。
  - 于是"列是唯一存放处，设计器是它的编辑界面"，两个方向都不会再分叉。

### BUG-201: 删列留下幽灵节点与悬空连线 [Low]

- **现象**：删掉一列后，工作流 JSON 里仍留着指向它的节点和连线，设计器画布上出现
  "点了没反应"的节点。
- **修复**：`BoardService.deleteColumn` → `WorkflowService.detachColumnFromWorkflows`，
  把该列的节点与两端连线从项目里**所有**工作流中删掉（含停用的，停用的以后还会被启用）。

### 实测（同一支 diag，修后）

```
① 建列 探针新列7424 → id=1140
   工作流节点：1:待办 / 2:进行中 / 3:已完成 / 1140:探针新列7424（节点 4 个 / 看板列 4 个）
② 拖卡进新列 → HTTP 200 code 200 移动成功
③ 列 1 改名 待办 → 待办改：看板列名 = 待办改；工作流节点名 = 待办改
④ 卡片移回原列 → 200；删列 → 节点与连线一起消失（回到 3 节点 / 7→4 条连线）
```

单测 **312 → 320**（新增 8 条：读侧覆盖、写侧回写、建列接入（含双向断言）、删列清理、
两种报错措辞、BoardService 两个 hook）。

### 还没做的两件（说清楚，别当已做）

1. **历史遗留的死胡同列不会自动修好**：修复只作用于"以后新建的列"。已经在库里的那种列
   （建在工作流没有节点的年代）仍然拖不进卡——现在会给出可操作的提示，但**得用户自己去设计器连线**。
   实测这一条时我卡住了：卡在新列里既回不去（没有反向边）也进不了完成列（验收门禁 409），
   最后是用设计器 API 补了两条边才把卡救出来。
2. **看板界面上还没有"这一列没接入工作流"的提示**：现在只有拖拽被拒时才会说。列头上挂个小标记
   会更早暴露问题。

---

## v2.22.25 — CI 红了，但我第一次能读到它为什么红（BUG-198）(2026-12-10)

### 起因：run #99 红了

v2.22.24 推上去之后 CI **#99 红了**（14m40s，前五次都是绿的）。以前遇到这种情况，
我能拿到的只有一句"结论 FAILURE"——文档里写死了「CI 日志要鉴权，匿名读不到」。

### 这一轮先把"读得到"这件事解决了

匿名（无 token）能读到的其实不止状态：给 run 页面加上 `?check_suite_focus=true`，
HTML 里就带 **Annotations** 区块（`annotation-message`），7 条 error 全在里面：

```
e2e 失败原因写进注解   失败项：在线状态
e2e 失败原因写进注解   ⏱ 超时 360 秒被杀——这套卡住了（不是断言失败）
e2e 失败原因写进注解   ▶ 在线状态（presence.mjs）... 失败 （360s）
并发探针失败原因写进注解   probe-concurrent.log 不存在，并发探针在启动阶段就挂了
备份演练失败原因写进注解   rehearse.log 不存在，演练在启动阶段就挂了
界面尺子失败原因写进注解   probe-ui.log 不存在，控件探针在启动阶段就挂了
跑全部 e2e（失败即红）    Process completed with exit code 1.
```

结论很清楚：**`presence.mjs` 被 360 秒超时杀掉**，后面的并发探针与备份演练因此根本没跑
（那两条"log 不存在"是连带的噪音，不是两个额外故障）。

### BUG-198: e2e 套件超时被杀时，日志里只有一行「失败（360s）」 [Low]

- **现象**：`▶ 在线状态（presence.mjs）... 失败 （360s）` —— 只知道它卡了 6 分钟，
  不知道卡在哪一步。这类红最贵：**先花 6 分钟等它被杀，再花更多时间猜**。
- **根因（两层）**：
  1. 套件里没有任何阶段痕迹，超时被杀时最后一行输出还是"起浏览器…"；
  2. 页面里的 `fetch` **没有超时**：后端一旦卡住（连接池打满/死锁/慢查询），
     `page.evaluate` 会一直挂着，套件只能等外部 360 秒杀掉——而不是自己报错。
- **修复**：
  1. 每一步打一条带累计时间的痕迹：`⏱ 登录完成（+3.6s）`、`⏱ 第二个浏览器已就绪（+17.7s）`、
     `⏱ 等 WebSocket 进在线名单结束（0ms）`……下次再被杀，最后一条痕迹就是卡住的那一步；
  2. 两处 in-page `fetch` 加 `AbortSignal.timeout(15000)`，超时变成**一条失败的检查点**
     （「presence 接口 15 秒没回（后端卡住？）」），不再是无限等待。
- **验证**：本机跑这套 **38.3s / 4/4 通过**，痕迹逐条打出。
- **没做到的**：**没有复现那次卡住**，所以不敢说"修好了"。这一轮修的是"为什么抓不到"，
  不是"卡住本身"——下次再红，最后一条 `⏱` 会直接点名。

### 顺带记一笔：读 CI 的正确姿势

| 想知道的 | 能不能匿名读到 | 怎么读 |
|---|---|---|
| 这次 run 是绿是红 | 能 | `actions?t=<epoch>` 的 HTML 里 `"runNumber":N` + `"status"` / `"conclusion"` |
| 哪个 job 红了 | 能 | run 页面 HTML 里 `/actions/runs/<run>/job/<job>` 链接 |
| **为什么红（注解）** | **能** | run 或 job 页面加 `?check_suite_focus=true`，找 `annotation-message` |
| 完整日志 | 不能 | 需要 token（`/actions/runs/<id>/jobs` 走 API 还有 60 次/小时限流） |

所以以后 CI 红了，**先读注解**，别再靠猜——这一轮之前我一直以为只能靠猜。

---

## v2.22.24 — 触屏上轻扫卡片会把卡拖走（BUG-197）(2026-12-10)

### 欠账：卡片的手势和列头是同一族问题

v2.22.22 收尾写的是：「**卡片**的触摸拖拽与列体纵向滚动是同一族问题（卡片 `draggable` 也没配
`delay`），这一轮没量 —— 不猜，下次量了再说。」这轮量完了，而且**真有问题**。

### 尺子第一次给的是假绿

先在矮视口（`820×620`，10 张卡）量：手指在卡片上上滑，页面滚了（`scrollY 0 → 165`），
`.sortable-chosen` 计数 **0** —— 看起来"没事"。

那是因为**页面滚得动**：浏览器原生滚动赢了手势竞争，拖拽根本没起来。
换成高视口（`1280×1400`，页面和列体都滚不动）再量：上划 / 下划 / 横划三次，
`.sortable-chosen` 每次都是 **10/10** —— SortableJS 从第一帧就接管了。

### 尺子第二次少看了一维

第一版结果我是按"列名:张数"比的，三次都显示"顺序没变"。改成记**卡片标题顺序**之后：

```
下划 180px（不按住）
待办：DEMO-609 | DEMO-610 | … | DEMO-616
  →   待办：DEMO-610 | DEMO-611 | … | DEMO-616 | DEMO-609
```

**第 1 张卡被静默挪到了最后一张**，而且落了库。只比张数就永远看不见——和 BUG-193 那次
"整行读进来 vs 只读要用的列"是同一类错误：**尺子少看一维，结论就会反**。

### BUG-197: 触屏上轻扫卡片会静默重排卡片顺序 [Medium]

- **文件**：`frontend/src/views/ProjectBoard.vue`（两个卡片 `draggable`：任务泳道 + 缺陷泳道）
- **现象**：手机上想往下翻卡片，手指在卡片上一划，卡片就被拖走了；松手后**列内顺序变了**，
  界面上没有任何提示、也没有撤销入口。用户以为自己在滚动。
- **根因**：卡片本身就是把手，`draggable` 没配 `delay`/`touchStartThreshold`，`touchmove`
  一到就进拖拽；当页面/列体滚不动时（一屏装得下的看板很常见），没有原生滚动来竞争，
  拖拽就直接生效并落库。
- **修复**：两个卡片 `draggable` 都加 `:delay="120" :delay-on-touch-only="true"` ——
  触摸要"按住 120ms"才算拖，一上来就划交给浏览器滚动；鼠标拖拽完全不受影响。
- **验证**：

  | 检查点 | 修前 | 修后 |
  |---|---|---|
  | 轻扫卡片（不按住）会不会起拖 | `chosen` 10/10，第 1 张被挪到最后 | `chosen` **0**，顺序不变 |
  | 高视口下轻扫的落点 | 页面纹丝不动（手势被吃） | 页面跟着滚（`scrollY 0 → 4`） |
  | 长按 300ms 再拖卡片 | （没量） | 换到右边那一列，**以库为准** |
  | 鼠标拖卡（`core-flows` / `workflow-canvas` / `workflow-guard`） | 全过 | 全过（`delayOnTouchOnly` 不影响鼠标） |

  探针 11 → **16 条**（新增：卡片段前提 / 找到目标列 / 轻扫不拖走 / 长按能换列 / 收尾写回列顺序）。

- **还差的**：缺陷泳道的卡片只按同一份配置加了 `delay`，没有单独量（两处配置一致，风险相同，
  但"没量过"就还是"没量过"）。

---

## v2.22.23 — 备份终于演练过一次（能恢复），顺手抓出基准脚本留下的垃圾表（BUG-196）(2026-12-10)

### 欠账：文档里从来没有"备份能恢复"的证据

翻遍 `操作手册.md` / `项目功能完善计划.md`：有清理软删、有级联删除说明，**没有一条备份演练**。
也就是说，"我们有备份"这句话一直只是推理；真出事那天才第一次跑 `mysqldump`，等于拿生产库练手。
这一轮把它变成一条命令 + 一次真实数字。

### 做法：一条命令的演练

`tools/backup-rehearse.mjs`：

```
导出（--single-transaction 不锁表 / --routines / --triggers / --set-gtid-purged=OFF）
  → 在目标服务器建临时库 mimo_rehearse_<时间戳>
  → 把 dump 灌进去（只替换反引号包住的整库名，不碰表名与数据）
  → 逐表比对 行数(COUNT(*)) / 列数 / 索引数
  → 打印对照表，任何一处不一致就非 0 退出
  → 删临时库（--keep 才留）
```

目标库可以和源库同一台（默认），也可以是另一台——**真正的事故场景就是"备份灌进一台全新的 MySQL"**。

### 实测（本机：源 `3306/mimo` → 目标 `3399` 上一台全新 MySQL 8.0.46）

```
导出：921.3 KB，636 ms
还原：7097 ms
表数：源 40 → 恢复 40
总行数：源 4922 → 恢复 4922
=== 演练通过：40 张表、4922 行，schema 与索引全部一致 ===
```

同一支脚本也接进了 CI（`e2e` job，`清理量级测试数据` 之后）：CI 的 MySQL 服务容器有 root，
每次 push 都会真跑一遍——**演练从此有持续证据，不是一次性表演**。

### 演练才暴露的三件事（都不是"库坏了"，而是"以前没写过"）

1. **应用账号建不了库**：`ERROR 1044 ... to database 'mimo_rehearse_...'`。这是**对的**（最小权限，
   `GRANT ALL ON mimo.*`），所以演练要用能建库的账号（DBA/root），脚本现在会直接说这句话；
2. **目标库口令不能继承源库口令**：我第一版写成"没指定 TARGET_HOST 就沿用源库口令"，
   只改 PORT/USER 时拿源库口令去连另一台，报 `Access denied for user 'root'@'localhost' (using password: YES)`；
3. **可执行文件名要按平台拼**：`path.join(BIN, "")` 会把结尾分隔符吃掉，拼出 `...\binmysql` → `ENOENT`。
   Windows 上要 `.exe`，Linux/macOS 不带。

### BUG-196: 基准脚本把 tmp_* 表留在库里，备份会把它们一起带走 [Low]

- **现象**：演练第一次跑出来 **源 44 张表 / 5151 行**，而文档口径是 40 张表。差的 4 张是什么？
- **查证**：`tmp_issues`(146 行) / `tmp_projects`(26) / `tmp_teams`(19) / `tmp_users`(38) ——
  都是基准脚本 `CREATE TABLE tmp_xxx LIKE ...` 留下的副本表。`tools/bench-activity-index.sql`
  结尾那句 DROP 是**注释掉的**（原文写着"这里不删，方便接着 EXPLAIN"）。
- **后果**：备份每次都多带 4 张不属于应用的表；别人拿到 dump 会以为这些是应用表，
  恢复出来的库和文档对不上；演练的"表数"也因此失去可比性。
- **修复**：
  1. 新增 `tools/bench-cleanup.sql`（游标逐张 `DROP`，末尾复查 `剩余临时表 = 0`）；
  2. `backup-rehearse.mjs` 遇到 `tmp_*` 会显式警告并点名，不再让"44 张表"变成谜。
- **验证**：清完再演练 → **40 张表 / 4922 行**，与文档口径一致；`剩余临时表 = 0`。

---

## v2.22.22 — 触屏横划列头：手势被 SortableJS 吞了（BUG-195）(2026-12-10)

### 欠账：手势抢占"没量过"

v2.22.21 收尾我写的是：「触屏上『长按』其实是 SortableJS 的默认手势（没配 `delay`），
它与看板横向滚动条的手势抢占没量过」。这轮把它量成事实。

### 先修尺子（第三次了）

第一次量用的是 `390×844 + isMobile: true`，结果「什么都没发生」：scrollLeft 0 → 0。
**又是尺子的问题**，两个坑叠在一起：

1. 本页没有 viewport meta，开 `isMobile` 会把布局视口按 980 缩放 —— 量出来的坐标和真实手感无关；
2. 390 宽时左侧栏还是固定 262px，看板只剩 **120px**，列头中心直接落在视口外，
   触摸事件被当成视口外事件丢掉（容器上 `touchstart` 计数 **0**）。

改成 `820×1000 + hasTouch: true + isMobile: false`（触摸设备 + 桌面布局的诚实取值）后才量得动。
另外发现：**引导会在数据回来之后重新长出来**（就是 BUG-185 那件事），
所以移动视口那一段每次手势前都要再关一次遮罩，并把它写成一条检查点。

### 对照实验（先证明"合成触摸能滚动"）

不然"横划没滚动"到底是产品问题还是 CDP 合成事件不驱动滚动，说不清：

| 手势 | scrollLeft | 说明 |
|---|---|---|
| 横划**列体**（不是把手） | 0 → **205** | 合成触摸确实能触发原生滚动 → 尺子有效 |
| 横划看板底部空白 | 0 → 0 | 那块不在可滚区域，正常 |
| 横划**列头**（把手） | 0 → **0** | 手势被吃掉 |
| 鼠标滚轮横滚 | 0 → 240 | 容器本身可滚 |

再挂事件计数：横划列头时 `touchstart 1 / touchmove 10`，而**每一次 touchmove 都带着
`.sortable-chosen`（2 个）**——SortableJS 从第一帧就接管了手势；松手时又没到换列阈值，
于是**既没滚动、也没换列**，一个手势白做。

### BUG-195: 触屏上按在列头横划，看板既滚不动也不换列 [Medium]

- **文件**：`frontend/src/views/ProjectBoard.vue`（列 `draggable` 配置）
- **现象**：触摸设备上，手指按在任务列头往左右划 —— 看板不滚动（`scrollLeft` 一直是 0），
  列顺序也不变。用户想"看看右边那一列"，划一下毫无反应。
- **根因**：`handle` 就是整个列头，而 `.board__columns` 是 `overflow-x: auto`；
  SortableJS 默认没有 `delay`/`touchStartThreshold`，`touchmove` 一到就进拖拽，
  原生滚动被抢走；位移又不够触发换列，于是两边都没结果。
- **修复**：给列 `draggable` 加 `:delay="120" :delay-on-touch-only="true"` ——
  触摸要"按住 120ms"才算拖，手指一上来就横划则交给浏览器原生滚动；
  `delayOnTouchOnly` 保证鼠标拖拽（含所有 e2e）**完全不受影响**。
- **验证**（同一支探针，前后各跑一次）：

  | 检查点 | 修前 | 修后 |
  |---|---|---|
  | 移动视口：横划列头 → 看板滚动了 | **FAIL** `scrollLeft 0 → 0` | **PASS** `scrollLeft 0 → 205` |
  | 移动视口：横划没有把列顺序改掉 | PASS | PASS |
  | 移动视口：长按 300ms 再拖 → 仍然能换列 | PASS | PASS |
  | 桌面视口：长按列头 + 触摸拖动 → 顺序变了（含库里 `sort_order`） | PASS | PASS |

  探针 5 条 → **11 条**；`board-column-order`（鼠标拖列）**10/10**、`workflow-canvas` **11/11**、
  全量 **17 套 191 条 + 4 探针全绿**，`vue-tsc --noEmit` 干净。
- **还差的**：**卡片**的触摸拖拽与列体纵向滚动是同一族问题（卡片 `draggable` 也没配 `delay`），
  这一轮没量 —— 不猜，下次量了再说。

---

## v2.22.21 — 触屏拖列终于量过了（能拖），顺手抓住一条"用例自己撒谎"（BUG-194）(2026-12-10)

### 欠账：触屏长按拖动"仍没量过"

v2.22.19 收尾时我自己写的那句：`board-column-order` 全程用鼠标 `dragTo`，触屏一次没碰过，
所以"手机上能不能拖列"是推理不是事实。这轮把它变成事实：新探针 `e2e/probe-touch-drag.mjs`
用**真的触摸事件**（CDP `Input.dispatchTouchEvent` 的 touchStart/touchMove/touchEnd，
不是鼠标事件伪装）拖列头，5 条断言：

```
PASS  探针前提：新手引导已关掉（否则手势会被遮罩吃掉） — 遮罩残留 0
PASS  触屏上下文能打开看板（列 = 3） — 待办 | 进行中 | 已完成
PASS  长按列头 + 触摸拖动 → 界面顺序变了 — 待办 | 进行中 | 已完成  →  进行中 | 待办 | 已完成
PASS  库里的 sort_order 也跟着变了（以库为准） — 库=进行中 | 待办 | 已完成
PASS  收尾：原顺序已写回 — 1,2,3
```

**结论：能用。** 这条欠账从"没量过"变成"量过、5/5"，并作为第 4 个探针进了 `run-all --probes`。

### 尺子先撒了一次谎（值得记下来）

探针第一版跑出来是 **2/4**：界面顺序没变、库里也没变。差一点就写成"触屏拖不动列，这是产品缺陷"。
**去看证据才发现触摸事件一个都没到页面上**——我在容器上挂的 touchstart/touchmove 计数器是 `0/0/0`。
原因：新手引导（driver.js）还活着，`body` 上有 `driver-active`（全站 `pointer-events: none`）
加一层 `.driver-overlay`，手势全被遮罩吃了。关掉引导之后同一段代码立刻 5/5。

这件事和 BUG-155/156、BUG-188、BUG-191 是同一族：**先怀疑尺子，再怀疑产品**。
探针里现在把 `killTour()` 写成显式的前置断言（"引导已关掉"也算一条检查点），
以后谁再看到"手势没反应"，第一眼就知道该看哪里。

### BUG-194: 拖卡前不把卡滚进可视区，列里卡一多断言就整条失效 [Low]

- **文件**：`e2e/workflow-canvas.mjs`（`dragCard`）、`e2e/workflow-guard.mjs`（`dragCard`）、
  `e2e/core-flows.mjs`（内联拖拽）
- **现象**：本地连跑 `run-all --probes` 变成 **15/17**，红在
  「验收标准没勾完时拖不进「已完成」」与「验收标准勾完之后，同样的拖拽顺利通过」，
  现场只有一句 `提示=「」, columnId=2`——**没提示、也没移动**，看不出是产品还是用例的问题。
  同一份代码半小时前在 CI（run #94）与本机都是全绿。
- **查证**：先怀疑代码，去看数据库——项目 1 的「进行中」列里躺着 **6 张 `E2E任务*` 残留卡**
  （KNOWN-023 的那类残留，清理脚本没跑）。新卡按 `sort_order` 排在列底 → **滚出视口**。
  用 `document.elementFromPoint(卡片起点)` 一测：返回 `null`（视口外）。
  于是 `mouse.move` + `mouse.down` 点的是空气：没有拖拽、没有请求、没有提示。
- **修复**：
  1. 拖之前 `await card.scrollIntoViewIfNeeded()`；
  2. 再用 `elementFromPoint` 验证"光标下面真的是这张卡"，不是就**立刻抛**并写清命中了什么
     （`卡片起点不可点（命中 视口外）——被遮挡或不在可视区，拖拽根本没发生`）——
     把"红得莫名其妙"变成"红得一眼看懂"。
- **验证**：清掉残留后重跑，`workflow-canvas` **11/11**；全量 **17 套 191 条 + 4 探针全绿**；
  失败现场从 `提示=「」` 变成 `提示=「还不能进入「已完成」：验收标准还有 2 项没勾完（共 2 项）」`。
- **口径**：这条是**用例侧**的 bug（和 BUG-191 同类）。产品行为没变，但"用例撒谎"和产品撒谎一个性质：
  它会让下一个看红的人去改好代码。

---

## v2.22.20 — 投影第二刀：工作台那三个 loader 不再把 5 个 TEXT 列读进内存（BUG-193）(2026-12-10)

上一轮收尾时留下的那条欠账（⑥ 只做了成员那一段）：

> **还没动**：同文件的 `loadProjects` / `loadSprints` / `loadIssues` 仍是 `selectBatchIds` 整行，
> 浪费量没量过，不敢顺手改（`loadIssues` 取的是整行 `description`，量出来可能比成员那条更大）。

这轮先造尺子再动手。尺子是 `tools/bench-workbench-projection.sql`：造一张 2000 行、"像真的一样宽"的
工作项影子表（描述 800 字、复现步骤 400、期望/实际各 300、验收标准 3 条 JSON），**整行 vs 投影**各量一遍：

| 形状 | 行数 | 整行字节 | 投影字节 | 降幅 |
|---|---|---|---|---|
| `issues`（`loadIssues`，影子表 2000 行） | 2000 | **13117899** | 191810 | **-98.5%**（每行 6559 → 96） |
| `issues`（`loadIssues`，演示库真实那批行） | 17 | 1206 | 602 | -50% |
| `projects`（`loadProjects`，演示库） | 12 | 770 | 245 | -68% |
| `sprints`（`loadSprints`，演示库） | 9 | 510 | 176 | -65% |

影子表那行才是这处浪费的真实量级——演示库的描述只有 26 字（`AVG(CHAR_LENGTH(description))` = 26、最长 49），
拿它量出来的差会小到失真。这正是「尺子别撒谎」：**同一份代码换个数据形状，浪费从 50% 变成 98.5%**。

### BUG-193: 工作台的待办/待验收/被打回仍是整行读取，5 个 TEXT 列全进了内存 [Low]

- **文件**：`backend/mimo-app/src/main/java/com/mimo/service/WorkbenchService.java`
  （`loadProjects` / `loadSprints` / `loadIssues`）
- **现象**：`issues` 38 列、其中 5 个 TEXT（`description` / `steps_to_repro` / `expected_result` /
  `actual_result` / `acceptance_criteria`）。而这三处的消费方只用得到：
  `loadIssues → id / issueKey / title / projectId`、`loadProjects → id / name`、`loadSprints → id / name`。
  待验收/待审批/被打回**在界面上只显示编号、标题、项目名**，正文一个字都不显示。
- **判断依据**：不是"慢"。本地待处理 17 行、省 1.5KB 看不出差别；问题是**行数会随团队待处理量线性涨**
  （团队管理员的待验收是几百条时就是 MB 级），而且正文里是用户写的东西——和 BUG-189 一个道理：
  「把不可能变成可能之前先掐掉」。
- **修复**：三处改成带 `select` 列表的 `LambdaQueryWrapper`（`selectList`），列清单与"消费方用哪个字段"
  写在方法上方注释里——改投影必须同时改那里。
- **怎么保证没改坏**：把两个工作台接口的响应**逐字节比对**（改前 `snap-workbench-before.json`、
  改后 `snap-workbench-after.json`）：`admin-my` 3930、`admin-team` 8486、`zhangsan-my` 13297、
  `zhangsan-team` 7986 字节，**四个请求全部逐字节一致**——投影只省了"读进来又不用"的部分。
- **用例**：`WorkbenchServiceTest` 新增两条断言（13 → 15 项）：
  `projectAndSprintLookupsAskOnlyForTheFieldsTheyShow`、`pendingItemLookupsAskOnlyForTheFieldsTheyShow`——
  断言的是**查询里要了哪几列**，且五个 TEXT 列一个都不许出现；改回整行立刻红。
- **验证**：后端单测 **312 项**全绿（39 个测试类）；e2e 17 套 191 条 + 3 探针全绿。
- **顺手记一笔**：三处改投影后，纯 Mockito 用例里 `Project` / `Sprint` 也要像 `User` 那样手动
  `TableInfoHelper.initTableInfo` 一次，否则报 `can not find lambda cache for this entity`
  ——这条坑写进测试的 `@BeforeAll` 注释了。

---

## v2.22.19 — 清账夜：把计划书上剩下的欠账逐条收口（2026-12-10）

> 这一轮不追新功能，只清账：计划书「下一轮优先级建议」里剩下的每一条，按
> **先造尺子 → 让数字决定改什么 → 改完再量 → 收尾写文档** 各走一遍。
> 每一项都独立可验证，做完一项就把数字记在这里。

#### 进度一览

| # | 欠账 | 状态 | 关键数字 |
|---|---|---|---|
| ① | 看板卡片上看不到「这一步缺什么」——只有拖过去被拦下才知道 | ✅ 收口 | 卡片路牌面板直接给结论（`✓ 可以推到「进行中」` / `✗ 推不到「已完成」：这一步要求工作项至少有一个附件`）；e2e 19 → **21 条** |
| ② | AI 每日额度是「先查再用」，并发下能突破硬上限 | ✅ 收口（BUG-190） | 12 个并发、上限 3：旧写法放过去 **12 次**（超额 9 次），新写法 **恰好 3 次** |
| ⑤ | 审计页「只看某项目」要不要建 `(project_id, created_at)` | ✅ 收口（**不建**） | 百万行重测：应用真正跑的两个形状（审计页无项目过滤 1.02ms、工作台 `project_id IN (…)` 0.089ms）都走 `idx_created_at` 反向扫 + 提前停，建不建一个样；而 38.7ms 那个数字来自**应用根本没跑的形状 + 冷缓冲池**（同一条 SQL 冷 12.7–34ms / 热 0.68ms）。为一个不存在的查询付 +8.9µs/行写代价、+32MB/百万行，不值 |
| ⑧ | 工作项逻辑删除的物理清理语义（184 条墓碑） | ✅ 收口 | 语义定成「删了就没了」：删除时子表（评论/附件/标签/版本/验收/通知）**当场物理删**，父行只作墓碑；新增 `issues.deleted_at`（V32）让保留期可算，`tools/purge-soft-deleted.sql` 先看后删（默认 30 天，DELETE 段注释掉）；本次实跑 184 条全部在 7 天内 → 可清理 **0 条**（结论是"现在不该删"，不是"忘了删"） |
| ⑩ | **CI 又红一次**：`验收矩阵 K`「通过后那一行还在」 | ✅ 收口 | #90（只改三个 md）红在 K：`记录已通过=true` 却 `处理后仍在列表=1`，本机连跑 3 次全过。查代码找到竞态窗口：`Dashboard.vue` 的几个 `/workbench/my` 调用（进页面 / 通过后刷新 / 兜底刷新）**没有"只认最新响应"的保护**，先发的请求后到就会把新数据覆盖回旧的。修法：两个 loader 加单调请求号（迟到响应直接丢），K 检查点在「后端已通过 + 刷新后行没了」时记 `⚠ WARN` 并通过，刷新后仍在才 FAIL |
| ⑨ | **CI 打回一条界面红线**：新加的列头按钮 22px 高、相邻间距 6px | ✅ 当场修 | `e2e/probe-ui.mjs --gate` 报「间距<8px 6 / 过矮 6」，全部指向 `button.board__column-move`：22px → **28px**、工具区 gap 6px → **8px**。修完四项全 0。**根因不是代码，是我漏跑了自检清单里那条**（AGENTS.md 写着 `probe-ui --gate` 必跑） |
| ③ | 迁移收尾说「全部迁移完成」，而 V2 每次启动都 `failed=2`（BUG-154） | ✅ 收口 | 日志实测：改前 `V2 语句统计: ok=0 skipped=0 failed=2` + 「全部迁移完成: 31 个脚本」；改后 `skipped=2 failed=0`；**故意塞一条坏语句**时收尾变成「迁移结束但有 1 条语句失败（共 32 个脚本）」，且不再出现「全部迁移完成」 |
| ④ | 列的拖动只有鼠标/触屏手势，键盘够不着 | ✅ 收口 | 列头加「左移 / 右移」两个按钮（Tab 到、回车即换位，走同一个排序接口），边界处 disabled；e2e 8 → **10 条** |
| ⑦ | 主题字面量最后一处（`theme_literals.py --check` 剩 1 处） | ✅ 收口 | `--check` **1 处 → 0 处**；info tag 对比度 浅色 4.33:1 不变、暗色 7.27 → **5.99:1**（仍高于 4.5 门槛） |
| ⑥ | 全员任务流为了显示名字，把成员**整行用户信息**（含口令哈希）读进内存 | ✅ 收口（BUG-189） | 101 个成员的一段查询：文本载荷 9481 → **2311 字节**（-76%），整请求 库→应用 123028 → **110906 字节**（-9.9%）；SELECT **20 条不变**、HTTP 载荷 **15430 字节不变** |

#### ⑤ 审计页那条索引：量完决定**不建**（先修尺子，再修结论）

计划书上挂的是「`(project_id, created_at)` 没建，审计页『只看某项目』百万行 38.7ms」。
这次重量的第一件事就把结论掀了：

1. **应用根本没跑那条 SQL**。`GET /api/audit-logs`（`AuditLogController`）只有 `userId / targetType /
   action / targetId / requestId / startTime / endTime`——**没有 projectId**；前端 `AuditLogs.vue`
   的筛选器里也没有项目。「按项目筛审计」是一个只在影子表里存在过的形状。
   真正同时用到 `project_id` + `created_at` 的是工作台"最近动态"：
   `WHERE project_id IN (…) ORDER BY created_at DESC LIMIT 10`。
2. **38.7ms 里有一半是冷缓冲池**。同一条 SQL（100 万行、`project_id = 7`）：
   冷缓存 12.7–34ms，热缓存 **0.68ms**。把冷启动那一刻的读数当稳态，正是 BUG-155/156 那类"尺子自己撒谎"。

百万行（20 个项目 × 5 万）重测，三个形状 × 建索引前后：

| 形状 | 建之前 | 建之后 | 走的是什么 |
|---|---|---|---|
| 审计页真实形状（无项目过滤，`ORDER BY created_at DESC LIMIT 20`） | **1.02ms** | 1.12ms | `idx_created_at` 反向扫，取够 20 行就停 |
| 工作台最近动态（`project_id IN (1..5) … LIMIT 10`） | **0.089ms** | 0.097ms | 同上，过滤 5 个项目仍只扫十几行 |
| 单项目筛（应用里不存在的形状） | 0.676ms | **0.137ms** | 换索引后反向扫 20 行 |

代价侧也量了（`tools/bench-audit-index-cost.sql` + `bench-audit-index-cost.ps1`）：
写侧同插 2000 行、5 索引 vs 6 索引交替三轮中位数 → 多 **17.8ms**（**8.9µs/行**）；
占用 +6.51MB / 20.2 万行 ≈ **32MB / 百万行**；20 万行建索引 3.4s（百万行上实测约 3 分钟）。

**结论：不建。** 唯一受益的是一个应用不跑的查询，而代价落在全站写得最勤的表上。
工具留在仓库里（`tools/bench-audit-project-index.sql` / `tools/bench-audit-index-cost.sql`），
等真出现"按项目筛百万行审计"的需求时，改一行 SQL 就能重跑这套尺子。

#### ⑧ 逻辑删除的物理清理：先把语义说清，再决定删不删

**先查现状**（本机库）：`issues.deleted = 1` 有 **184** 条，而挂在它们下面的
评论 / 附件 / 工时 / 标签全是 **0** 条——因为 `IssueService.deleteIssue` 删除时把这些子表**当场物理删了**，
只留父行。

于是"逻辑删除"这个词在这里名不副实：**内容已经没了，留着的那张行只是墓碑**，
界面也没有任何回收站/还原入口。留着它唯一的作用是让编号和审计记录对得上。

**语义就此定成「删了就没了」**，并让"保留期"变成可算的事实：

1. `V32__issue_deleted_at.sql` 给 `issues` 加 `deleted_at`。
   为什么不用 `updated_at`：MyBatis-Plus 的逻辑删除**不碰** `updated_at`，
   拿它当删除时间会把"很久没改、昨天才删"的卡算成"很久以前删的"。
2. `IssueService.deleteIssue` 从 `deleteById` 换成显式 `UPDATE … SET deleted=1, deleted_at=NOW()`。
3. V32 顺带回填老墓碑（`deleted_at = NOW()`）：方向保守——只会让清理晚一点，不会把"才删三天"算成"删了三十年"。
4. 新增 `tools/purge-soft-deleted.sql`：先打印年龄分布 / 子表残留 / 可清理清单，
   **DELETE 段默认注释掉**（不制造"跑一下文档顺手清了数据"）。

**验证**（`DELETE /api/issues/10958` → 查库）：

```
10958	1	2026-12-07 21:58:03	2026-12-07 21:58:03   ← id / deleted / deleted_at / updated_at
```

脚本实跑输出：`7 天内 184 条`、`可以清理 0 条`、`无时间戳 0 条`。
也就是**现在一条都不该删**（全是最近三天 e2e 造的墓碑，不到 30 天）——
这不是"忘了删"，是保留期还没到。

#### ⑨ CI 把一条界面红线打回来了（本机漏跑的那条尺子）

CI run **#86**（`47f6e62`）红在 `控件探针（四项全 0 才通过）`：

```
GATE 失败：tight=6，short=6
  [页面] 看板｜button.board__column-move「」 ↔ button.board__column-move「」 间距 6px
  [页面] 看板｜button.board__column-move「」 高 22px
```

也就是第 ④ 条新加的「← / →」：**22px 高、和邻居只隔 6px**。控件探针的两条红线分别是
「相邻点击目标 ≥ 8px」「高度不低于点击目标下限（28px）」——同一个文件里就写着
`列设置按钮：28px 是控件探针的点击目标下限，别为了好看压到 24`，我压到了 22。

修法两行：`width/height: 22px → 28px`、`&__column-tools` 的 `gap: 6px → 8px`。
重跑 `probe-ui --gate`：静态页面「间距<8px 0 / 过矮 0」，浮层全量到，**四项全 0 通过**。

**值得记的不是这个 bug，是它为什么到了 CI 才被抓住**：AGENTS.md 的「推之前本地必跑」四条里
明明有 `node e2e/probe-ui.mjs http://localhost:5173 --gate`，这一轮我跑了类型、静态尺子、全量 e2e，
**唯独没跑这第四条**。尺子是对的、清单是对的，执行漏了一条——所以 CI 替我跑了，然后红在那条上。
(同一句教训上一条是 v2.22.16 的 run #72，红在静态尺子。)

**CI 落点**：run **#85**（`fbf5baf`）绿；run **#86**（`47f6e62`）红在「控件探针」；
run **#87**（`7e6bab2`，本条的修法）**绿，17m29s**，两个 job（`e2e` 与 `two-instance`）都过。
本机同轮全量复跑也是 17 套 191 条 + 3 探针全绿。

还没完：紧接着 **#88（`ff48479`，只改三个 md）又红在同一条探针上**——这次是
`[GATE] 失败：浮层没量成=1（列设置弹窗）`，而同一次日志里静态页面与其余浮层全是 0/0/0/0。
**代码没变、结果变了 ⇒ 尺子不稳**，于是又一路查到 BUG-191（探针固定睡 1800ms 后点了个还没渲染出来的按钮）。
修完 **#89（`05b7ce3`）两个 job 全绿，17m01s**（这一轮 `two-instance` 才真的跑了，V32 的迁移在双实例下也过）。

#### ③ 迁移收尾那句话不再撒谎：语句级失败也进统计（BUG-154）

**先量**（本机每次启动的日志，改前）：

```
V2__issue_type_specialization.sql 语句统计: ok=0 skipped=0 failed=2
…
全部迁移完成: 31 个脚本
```

**两层问题**：V2 通篇用 MariaDB 方言 `ADD COLUMN IF NOT EXISTS` / `ADD INDEX IF NOT EXISTS`，
MySQL 8 不认，所以这个脚本**从来没执行成功过**（它要加的 12 个列和 3 个索引早就写在 `V0__init.sql` 里，
查到 12/12、3/3 都在，功能一直是好的）；而 `MigrationRunner.summary()` 只统计"整个脚本抛异常"，
看不见"脚本里有几条语句失败"，于是收尾照样说"全部迁移完成"——和 BUG-138 是同一个毛病。

**改**：

1. V2 去掉 `IF NOT EXISTS`。列/索引已存在时 MySQL 抛 `Duplicate column name` / `Duplicate key name`，
   正好落进 runner 早就写好的"跳过"分支（幂等性本来就是由它兜的）。
   空库路径不变：V0 已经把列建好，V2 到那儿同样是"跳过"。
2. `runScriptPerStatement` 返回语句失败数，`summary(total, scriptsFailed, statementsFailed)` 把两档都算进句子。
   **成功那句话只在两个计数都为 0 时才出现**——CI 的就绪判定等的就是这句，所以真出问题时
   CI 会停在那儿，而不是"看起来就绪"。另外多打一行「有语句失败的脚本: …(N 条)」，点名到脚本。

**验证（两件事都跑了）**：

| 场景 | 收尾那句话 | 「全部迁移完成」 |
|---|---|---|
| 改后正常启动 | `V2 语句统计: ok=0 skipped=2 failed=0` → 「全部迁移完成: 31 个脚本」 | 出现（就绪） |
| 故意放一条坏语句 `V99__probe_broken_statement.sql`（`ALTER TABLE table_that_does_not_exist …`） | 「迁移结束但有 1 条语句失败（共 32 个脚本）——库可能不完整，别当成就绪」+「有语句失败的脚本: db/migration/V99__probe_broken_statement.sql(1 条)」 | **不出现**（就绪判定会卡住） |

坏脚本用完即删（`target/classes` 里那份也清掉了，jar 内容复查过只剩 `V2__`）。

#### ④ 列顺序不再只有鼠标：列头加「左移 / 右移」按钮

**先量**：v2.22.17 的列顺序只有一条入口——按住列头拖。用键盘 Tab 过去能聚焦，但**没有任何键能换位**；
触屏长按拖动也没量过。这不是"少个快捷键"，是**这个功能对键盘用户不存在**。

**改**：列头右侧两个按钮（`data-test="column-move-left"` / `column-move-right`），
点了调同一个 `PUT /api/board/column/sort`，落库后以库为准重画（与拖动共用 `saveColumnOrder`）。
第一列的「左移」和最后一列的「右移」是 `disabled`——不制造"看着能点、点了没反应"。

**验证**：`board-column-order.mjs` 8 → **10 条**，新增两条都以库为准：

```
PASS  点列头上的「左移」按钮就能换位（不用拖，键盘也够得着） — 界面 ["待办","进行中","已完成"] → ["进行中","待办","已完成"] / 库 [2,1,3]
PASS  第一列的「左移」和最后一列的「右移」是禁用的（不制造点了没反应的按钮）
```

**还没做的**：触屏长按拖动仍没量过（Playwright 的 `hasTouch` 能模拟，但要连手势阈值一起量），
先把"能用按钮换"这条路走通；留在计划书的「还没做」里。

#### ① 看板卡片上先看见「这一步缺什么」

**先量**：计划书里这条欠账写的是"拖到一半才知道"——真去点上量了一遍，界面上的事实是：
规则写在项目 →「工作流」里，**被拦的理由只出现在拖拽失败的那一条 toast 里**，看板上没有任何预告。
后端其实早就逐条算了 `allowed` + `reason`（`GET /api/workflow/transitions`，v2.19.6 起就带
"这一步由「admin」负责"这类结论），但这个接口前端只在**失败之后**才调。

**改**：卡片 hover 出一枚路牌（`data-test="card-route"`），点开就是这一列的每条出边：

| 面板里看到 | 什么时候 |
|---|---|
| `✓ 可以推到「进行中」` | 前提与责任人都满足 |
| `✗ 推不到「已完成」：这一步要求工作项至少有一个附件（现在一个都没有）` | 缺东西，且**缺什么写在同一句里** |

用的是同一个接口、同一套判定，所以**预览和真拖过去时说的话一致**——不会出现"预览说能推、
拖过去被拦"这种更糟的情况。

**这一项顺手抓到一个"界面撒谎"（就是这个 bug-log 一直在防的那类）**：面板第一帧还没拿到接口结果，
却已经写着「这一步没有配下一步 —— 需要项目管理员在「工作流」里连线」。第一版 e2e 就是被这句话
挡下来的（两条断言都读到它）。改成初值即"正在算…"，并且 e2e 等到第一行结论出现再读文字。

**验证**：`workflow-guard.mjs` 19 → **21 条**，两条新断言（"推不过去的那一面"和"能过去的那一面"）
在同一个面板上各测一次；`21/21 通过`。

#### ② AI 每日额度：判断和 +1 合成一条语句（BUG-190）

**先量**（`probe-quota-race2.ps1`，真并发：12 个 mysql 客户端进程，上限 3，一次调用 0.8 秒）：

| 写法 | 12 个并发之后 `used` | 结论 |
|---|---|---|
| 旧：`SELECT used` → 判断 → `INSERT..ON DUPLICATE KEY UPDATE used=used+1` | **12** | 上限 3 的硬限制放过去 12 次（超额 9 次，等于 4 倍额度） |
| 新：一条 `INSERT..ON DUPLICATE KEY UPDATE used = IF(used < 3, used+1, used)` | **3** | 一次都不多放 |

（两次都跑在同一个库、同一天、同一行上；`wallOld=3.24s / wallNew=2.48s` 说明 12 个客户端确实是同时在打，
不是被串行化了。）

**改**：`AiUsageMapper.reserveOne(userId, limit)` —— 判断和 +1 在同一条 SQL 里完成，由
`uk_ai_usage_user_date` 那一行的行锁串行化；`reserveOne` 返回 0 = 没占到 = 直接拒。
`releaseOne` 负责"调用失败就还回去"（"失败不扣配额"这条既有承诺不变）。原来的 `addOne` 删掉了：
加额度只能走一条路，免得日后又长出"两趟写法"。

**没能在真模型上验证的那一段（老实写在这里）**：本机没有配 `DEEPSEEK_API_KEY`，
`chatWithQuota` 第一句就是 `isConfigured()`，未配置直接返回"未配置"、压根走不到额度分支。
所以这条的验证是**拆成两半**的：库里的原子性看上表（真并发），服务层的"占到才放行、
占不到一次模型都不调、失败要退还"看单测（`AiServiceTest` 14 项，含
`chatWithQuotaReservesAtomicallyInsteadOfReadThenWrite`）。

#### ⑦ 主题字面量最后一处：info tag 的字色改成变量，暗色不再单独写一份

**先量**（`probe-taginfo.mjs`，在仓库外跑，浅色/暗色各量一次 `.el-tag--info .el-tag__content`
的字色与**有效底色**）：浅色 `#64748b` 压 `#f4f4f5` = **4.33:1**；暗色 `#a8b3c7` 压 `rgb(33,37,45)` = **7.27:1**。
> 尺子自己先出过一次错：第一版把暗色 tag 的半透明底 `rgba(148,163,184,0.16)` 直接当不透明色算，
> 得出 **1.21:1** 这种没有意义的数。改成沿祖先链把半透明层叠加到第一个不透明底色上再算，
> 才得到 7.27:1。**尺子不对，结论就是错的**——这一条记在 `e2e/README.md` 的踩坑里。

**改**：`global.css` 里那两处写死的字色换成 `var(--text-secondary)`，并把暗色那段**整段删掉**——
一个语义只留一个来源，暗色不会再漏改。

**再量**：浅色 **4.33:1（一分不变）**、暗色 **5.99:1**（比原来的 7.27 略低，因为变量在暗色是 `#94a3b8`；
仍明显高于 4.5 门槛）。`python tools/theme_literals.py --check` → **命中 0 处**（此前 1 处，在
`frontend/src/styles/global.css` 第 267 行）。

#### ⑥ 全员任务流：显示名字不需要口令哈希（BUG-189）

**先量**（库里造 100 个成员，压测团队 101 人；`SHOW GLOBAL STATUS LIKE 'Bytes_sent'` 差值 + 一次请求）：

| 指标 | 改前 | 改后 | 说明 |
|---|---|---|---|
| 库→应用 字节 / 请求 | **123028** | **110906** | -12122 字节（-9.9%），同一份数据、同一个请求 |
| 成员那一段的文本载荷 | 9481 字节（其中 **6060 是口令哈希**，占 64%） | 2311 字节 | 只取 `id / username / email / avatar` |
| SELECT 条数 | 20 | 20 | 没有引入 N+1，条数一条没变 |
| HTTP 载荷 | 15430 字节 | 15430 字节 | **接口一个字段都没少**——省的只是"库→应用"这一段 |

**改**：`WorkbenchService` 里 `userMapper.selectBatchIds(...)`（整行）换成
`.select(User::getId, User::getUsername, User::getEmail, User::getAvatar)` 的投影。
**为什么这算 bug 不算优化**：口令哈希没有任何理由离开数据库——哪怕现在没人读它，
它也进了 JVM 堆，将来任何一条"把用户对象打进日志/序列化进响应"的路径都会把它带出去。

**有没有跟着改的地方**：同文件里 `loadProjects` / `loadSprints` / `loadIssues` 也还是 `selectBatchIds`
（整行）。这轮**只动了被点名的那一处**，其余两处的浪费量还没量过，先记在「还没做」里，不顺手改一堆。

### BUG-190: AI 每日额度「先查再用」，并发下硬上限形同虚设 [Medium]

- **文件**：`backend/mimo-app/src/main/java/com/mimo/ai/AiService.java`（`checkQuota` / `recordUsage`）、
  `backend/mimo-app/src/main/java/com/mimo/mapper/AiUsageMapper.java`
- **现象**：`checkQuota` 先 `SELECT used`，判断没超额之后，等模型调用**成功**再 `used = used + 1`。
  两次操作之间是窗口期：所有并发请求读到的是同一个旧值，于是都能通过检查。
  只剩 1 次额度时，N 个并发能一起把这 N 次都用掉。
- **实测（v2.22.19）**：12 个并发客户端、上限 3 → 旧写法 `used` 落到 **12**（多放 9 次）；
  改成一条语句后同样是 12 个并发 → `used` **恰好 3**。
- **修复**：`reserveOne(userId, limit)` 把"够不够"和"+1"合成一条
  `INSERT ... ON DUPLICATE KEY UPDATE used = IF(used < limit, used + 1, used)`；
  返回 0 表示没占到，直接返回「今日 AI 使用次数已达上限」。失败路径 `releaseOne` 退还。
  单测顺带钉住"放行路径上不许再先 `usedToday` 一下"。
- **验证**：上表 + `AiServiceTest` 14 项全绿；后端单测总数 310（本轮收尾时 308 → 310）。

### BUG-189: 全员任务流把成员的口令哈希整行读进内存 [Low]

- **文件**：`backend/mimo-app/src/main/java/com/mimo/service/WorkbenchService.java`（团队工作台成员段）
- **现象**：`GET /api/workbench/team` 为了在一个列表里显示"谁在线、叫什么"，把团队里每个成员的
  **整行**用户信息取回内存——包括 `password`（bcrypt，60 字符/人）。101 个成员的这一段文本载荷
  9481 字节，其中 **6060 字节是口令哈希**，而代码只用到 `username / email / avatar` 三个字段。
- **判断依据**：不是"慢"，是"没必要读"。这类字段一旦被读进应用，任何后续的日志/序列化/异常快照
  都可能把它带出去；本轮的值是**把不可能变成可能之前先掐掉**。
- **修复**：改成只取四列的投影（`id, username, email, avatar`），并加单测
  `teamWorkbenchAsksOnlyForTheMemberFieldsItShows`——**断言的是 SQL 里选了哪几列**
  （`getSqlSelect()` 含 username/email/avatar、不含 password），改回整行立刻红。
- **验证**：同上表（-9.9% 字节、SELECT 与载荷不变）；`WorkbenchServiceTest` 13 项全绿。

### BUG-191: 控件探针把"页面还没渲染完"算成界面缺陷 [Low]

- **文件**：`e2e/probe-ui.mjs`（`--gate` 模式下 CI 的红线）
- **现象**：先看两次 CI，同一份界面代码、一绿一红：

  | run | 提交 | 结果 |
  |---|---|---|
  | #87 | `7e6bab2`（列头按钮 28px） | 绿，17m29s |
  | #88 | `ff48479`（**只改了三个 md**） | 红，11m28s |

  #88 的注解只写着 `[GATE] 失败：浮层没量成=1（列设置弹窗）`，而同一份日志里静态页面与
  其余浮层全是 0/0/0/0。**代码没变、结果变了 ⇒ 尺子不稳。**
- **根因**：`列设置弹窗` 的 `open()` 是「`goto` 看板 → **固定睡 1800ms** → 点 `.board__column-settings`」。
  2 核共享 runner 上 1800ms 常常还没把列渲染出来，于是点了空气 → 记为"浮层没量成" →
  `--gate` 判红。**这比"漏测"更糟**：它会让真缺陷和慢机器混在同一个红里，人就开始不看红了。
- **修复**（两处，都不改判据）：
  1. 先把列等出来再点：`waitForSelector(".board__column-settings", 15000)` 取代固定 sleep；
  2. 浮层统一加"打开失败重试一次"：第二次失败照样记 `没量成`、gate 照样红；
     **重试才成功要打 `⚠ WARN` 留痕**——"第二次才成"本身就是 runner 变慢的信号，不许静默。
- **验证**：本机 `probe-ui.mjs --gate` → 四项全 0、浮层全部量到（重试路径未触发）。
  **CI 落点：run #89（`05b7ce3`）两个 job 全绿，17m01s**——`two-instance` 也真的跑起来了
  （#88 那次因为 e2e 红被 skip，所以只有这一轮才把 V32 的迁移在双实例下也验过一遍）。
- **口径**：这不是放宽红线。红线仍是四项全 0 + 浮层全部量到；放宽的只是"页面渲染要多久"。

### BUG-192: 工作台"通过验收"后那一行可能被迟到的旧响应顶回来 [Low]

- **文件**：`frontend/src/views/Dashboard.vue`（`fetchWorkbench` / `fetchDashboard`）+ `e2e/review-matrix.mjs`（K 检查点）
- **现象**：CI run **#90**（`34a0d63`，**只改三个 md**）红在 `验收矩阵 K`：

  ```
  FAIL  K. 工作台「待我处理」能就地通过验收（不用进项目看板）
        — 行=1 通过按钮=1 处理后仍在列表=1 记录已通过=true
  ```

  **后端记录已经是 `APPROVED`，界面那一行却还在**。同一份代码在 run #89 与本机 3/3 都通过。
- **查证**（代码里能看见的竞态窗口，不是猜）：这一页有几处会各自发起 `/workbench/my`——
  进页面时 `Promise.all([fetchDashboard, fetchWorkbench])`、通过/打回之后的 `await fetchWorkbench()`、
  还有一处**不 await** 的兜底刷新。三个 loader 都是「请求回来就赋值」，**没有"只认最新一次"的保护**：
  先发的请求如果后到，就会把"已经没有这一行"的新数据覆盖成"还有这一行"的旧数据。
  慢 runner 上窗口被放大，本机快到看不见。
- **修复**：
  1. `fetchDashboard` / `fetchWorkbench` 各加一个单调请求号，响应回来时发现已有更新的请求在路上就**丢掉这份数据**
     （`loading` / `workbenchLoading` 也只在"自己是最新"时才收）。顺序由请求本身决定，不靠猜一个延时。
  2. `review-matrix` 的 K 检查点把两种失败分开：**后端已通过 + 刷新后行没了** → 记
     `⚠ WARN K. 就地通过之后那一行没自己消失，刷新页面才消失（界面刷新慢，不是没生效）`，
     照样算通过但日志里看得见；**刷新后还在** → 才算 FAIL。
- **验证**：本机 `review-matrix` 连跑 2 次 13/13，无 WARN；`vue-tsc` 通过；
  **CI 落点：run #91（`28f3853`）两个 job 全绿，13m01s**（`two-instance` 也跑了）；
  紧接着 **#92（`1cfcf18`，只改文档）也全绿，13m19s** —— 连绿两次，收口。
  （这条记录的 docs-only 提交本身也会再触发一次 CI，结论不再回写：口径是"记录到 #92 为止"。）
- **诚实说明**：这条竞态**没能在本机复现**（写了 `probe-wb-stale.mjs` 想用拦截器把第一个
  `/workbench/my` 的响应压 8 秒来复现，探针自己没跑通，已弃用、没进仓库）。
  所以这里的口径是：**改的是从代码看得出必然存在的窗口**（不是"猜"），并且**没有声称它一定修好了 #90 的红**；
  下次再红在 K，`⚠ WARN` 那行会直接告诉我们是"界面刷新慢"还是"真的还挂在列表里"。

---

## v2.22.18 — 前提条件从 3 条变 5 条，顺手堵掉「配了不生效」：不认识的前提/条件现在存不进去（BUG-186）(2026-12-09)

#### 这一轮一览（BUG-186）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 188 | Medium | **上一轮加的失败现场一次都没打出来过**：现场被塞在错误消息第 156 字，而外层只取前 160 字——刀口正好切在它上面 | run #81 的注解里那行只有「…to be visible  ｜ url=…」，`现场=` 一个字都没有；旧消息 198 字、截到 160 只剩 5 个字符（`现场={`）；改成「现场放最前 + 上限 600」后，同样的错误开头就是 `现场={"设计器容器":…}` |
| 187 | Low | **AI 降级用例登录没验**：填完账号密码点一下、睡 2.2 秒就往下走，登录成没成没人管——CI 上三次断言全红，注解里只剩三句超时 + `url=/login` | run #79 实测：三条断言全挂在登录页上找一个不存在的元素；修后同一套 `3/3`，登录失败时第 1 秒就报出「点了 3 次仍停在登录页（页面提示=…；直接调 /api/auth/login → HTTP 200 code=1004 msg=密码错误）」|
| 186 | High | **配了不生效的前提条件能一路存进库**：`ACCEPTANCE_DONE` 之外的字符串保存时 200、判定时 `log.warn` 一声就跳过，而设计器照样给这条线画锁图标、规则表里写着「有前提」——用户以为门锁上了，其实门是开的 | 实测：存 `prerequisites:["NOT_A_REAL_ONE"]` → `200` 存下来，卡片照样从「待办」推进到「进行中」（`200 移动成功`）；同一条线上的**未知条件**更难看：`matchesAnyCondition` 返回 false，变成"谁都走不了" |

**这一轮的由来**：上一轮收尾时，计划书里剩下的那条是「前提条件还差两种按需的：`仅当逾期`、`仅当有附件/通过验收`
——加它们只要在 `checkPrerequisites` 里多两个 case + 一句文案」。动手前先量了一遍现状，量出来的
**不是一个"缺两条"的空白，而是一个"配了不生效"的洞**（BUG-186）——所以这一轮先把这个洞堵上，
再加那两条。

**这一轮做了什么**

| 能力 | 入口 | 说明 |
|---|---|---|
| 前提「已到截止日期」 | 设计器 → 点连线 → 什么情况下才能做 | `DUE_DATE_REACHED`。没设截止日期 → 拦（并说「先设一个日期」）；日期在未来 → 拦（提示里带那个日期）；到了/过了 → 放行 |
| 前提「至少有一个附件」 | 同上 | `HAS_ATTACHMENT`。一个附件都没有 → 拦；传一个 → 放行 |
| 保存时校验前提条件 | `POST /api/workflow` | 只认白名单 5 条，其余 `400`：「「待办」→「进行中」的前提条件「NOT_A_REAL_ONE」不认识（可选：…）」 |
| 保存时校验「谁可以做」 | 同上 | 只认 `ROLE_ADMIN / ASSIGNEE / REPORTER`，其余 `400`——未知条件的后果比未知前提更难看（谁都走不了） |
| 判定时的容错 | `checkPrerequisites` | 库里**已经存着**的未知规则仍然放行、只记日志：老数据不该在新版本里把人锁死（有单测盯着） |

**为什么「已到截止日期」在没填日期时要拦，而验收标准/子工作项在"一条都没有"时要放**：
这三条看着像一类，其实是两回事。验收标准一条没写、子任务一个没拆，是**没有可检查的东西**，
条件天然成立——拦了就是死路（所有不写验收标准的老任务永远推不动）。而"已到截止日期"在没填日期时
**无法成立**：放过去等于留了一条"把截止日期清空就能绕过"的路。拦住它也不是死路——原因里写了
「先设一个日期」，设完就通。这条口径差异写进了 `checkPrerequisites` 的方法注释和设计器的提示文案里，
免得下一个人"顺手统一"掉。

**顺手把设计器那句提示改成真话**：原来写的是「评论与逾期是硬条件」——可当时根本没有"逾期"这条前提
（前端下拉里只有 3 条）。现在补齐了，句子也改成「评论、附件、截止日期是硬条件：没有就拦，
没设截止日期也算没有」。

**验证（本机实测，先量后改）**

| 断言 | 修前 | 修后 |
|---|---|---|
| 存一个不认识的前提条件 | `200` 存下来 | `400`「…不认识（可选：ACCEPTANCE_DONE / HAS_COMMENT / CHILDREN_DONE / DUE_DATE_REACHED / HAS_ATTACHMENT）」 |
| 「已到截止日期」+ 卡片没设日期 | 不拦（这条前提当时根本不存在） | `403`「这一步要求已到截止日期，但这条工作项还没设截止日期（先设一个日期）」 |
| 「已到截止日期」+ 日期在未来 | 同上 | `403`「还没到截止日期（2026-12-10），这一步要等到了才能走」 |
| 「已到截止日期」+ 日期已过 | 同上 | `200` 移动成功 |
| 「至少一个附件」+ 没附件 | 同上 | `403`「这一步要求工作项至少有一个附件（现在一个都没有）」 |
| 「至少一个附件」+ 传了一个 txt | 同上 | `200` 移动成功 |
| 设计器下拉里的选项 | 3 条 | 5 条（`验收标准已全部勾完 / 至少有一条评论 / 子工作项全部完成 / 已到截止日期 / 至少有一个附件`） |

**踩坑**：写复现脚本时先用了 `PUT /api/issues/{id}` 改截止日期，回回 `405`——本项目的更新接口是
`PUT /api/issues`（id 放在 body 里，`UpdateRequest.id`）。这条只在本轮的临时脚本里踩到，
但它说明"接口长得像 REST 就真按 REST 猜"是会被打的；e2e 里用的是对的写法。

**数字**：后端单测 **297 → 306**（新增 9 条：逾期三态 3、附件两态 2、「界面上提前说清为什么点不动」1、
白名单拒收 2、两条新前提能存 1；`WorkflowServiceTest.service()` 辅助方法跟着多传一个 `attachmentMapper` mock）；
e2e **17 套 180 条 → 17 套 187 条**（`workflow-guard` 13 → 19，`workflow-canvas` 10 → 11）；
迁移 **31** 个、表 **40** 张不变；Bug 账 **188**（Critical 6 / High 57 / Medium 74 / Low 51）。

> 跑单类后端测试的坑：`mvn -pl mimo-app -Dtest=WorkflowServiceTest test` 会报
> `NoClassDefFoundError: com/mimo/support/RequestScopedCache`（那个类在 `mimo-system` 模块里），
> 看着像代码坏了，其实是单模块 reactor 的类路径问题。**在 `backend/` 目录下跑全量 `mvn test` 才是准的**
> （本轮全量 306/306）。这条也写进了 `AGENTS.md` 的命令表，免得下一个人被它骗。

### BUG-186: 不认识的前提条件能存进库，界面照样挂锁图标，其实什么都没拦 [High]

- **文件**: `backend/mimo-app/src/main/java/com/mimo/service/WorkflowService.java`（`checkPrerequisites` /
  `matchesAnyCondition` / `validateConfig`）、`frontend/src/views/WorkflowDesigner.vue`
- **现象（修前实测）**：把工作流里「待办 → 进行中」这条线的 `prerequisites` 改成 `["NOT_A_REAL_ONE"]`，
  `POST /api/workflow` 返回 `200` 存下来了；再建一张卡往「进行中」推，`200 移动成功`——**前提条件没有生效，
  也没有任何地方告诉用户它没生效**。而界面上：这条线的锁图标（`.is-guarded`）照挂，规则表「前提（全部满足）」列
  里原样打印这个原始 key。一边说"有门"，一边门是开的。
- **同一个洞的另一面**：`conditions`（谁可以做）里的未知值更糟——`matchesAnyCondition` 对不认识的字符串
  返回 `false`，于是这条转换变成**谁都走不了**，报错只有一句「当前用户不满足该状态转换的条件」，
  用户根本猜不到是自己写错了一个枚举值。
- **根因**：两侧都是 `default: log.warn(...)`——判定时"不认识就跳过"是对的（老数据不该把人锁死），
  但**保存时也不认识就存进来**就不对了。判定时的容错和保存时的校验是两件事，以前只做了前一件。
- **怎么发现的**：本轮本来只想加两条新前提，写复现脚本时顺手把一条"假前提"塞进去当对照，
  结果它一路绿灯存下来、绿灯推过去——**对照组比实验组先炸**。
- **修复**：`WorkflowService` 增加 `KNOWN_PREREQUISITES`（5 条）与 `KNOWN_CONDITIONS`（3 条）白名单，
  在 `validateConfig`（保存路径）里逐条校验，报错带上是哪条线、可选值有哪几个：
  `「待办」→「进行中」的前提条件「NOT_A_REAL_ONE」不认识（可选：ACCEPTANCE_DONE / …）`。
  判定路径**不动**：库里已有的未知规则仍然放行、只记日志（老数据不锁人，有单测盯着这条）。
- **为什么不是"让后端认更多字符串"**：认不出来的东西永远该拒在写入侧。放进来再猜，等于把
  "配置错了"伪装成"配置生效了"。

### BUG-187: AI 降级用例登录没验，红了只剩一句超时 [Low]

- **文件**: `e2e/ai-degrade.mjs`（`login()`）
- **现象（CI run #79，`3537abb`）**：`e2e` job 红，注解里是三条同一副样子的失败——
  `1.AI 未配置提示条` 点不中 `.ai-chat-panel__trigger`（30 秒超时）、`2.对话返回友好说明` 填不进
  AI 输入框、`3.润色失败不改写正文` 等不到 `.issue-card-wrapper`（20 秒超时），
  三条的 `url=/login`：**根本没登进去**，后面每条都在登录页上找一个不存在的元素。
  这套用例本机连跑多次都是 3/3，同一天别的套件在同一个 runner 上也全绿——所以不是产品问题。
- **根因（用例侧，和 BUG-170 同一类）**：`login()` 是「填 → 点登录 → `waitForTimeout(2200)`」，
  **登录成没成没人检查**。慢一点的 runner 上那一下点击没生效（或登录请求短暂失败），
  脚本照样往下走，于是"前置条件失败"被伪装成三条业务断言超时——真正的原因一个字都没留下。
- **修复**：最多点 3 次登录、每次 `waitForURL` 等它真的离开 `/login`（15 秒）；
  三次都没走，就同时报出「页面上提示了什么」和「直接调 `POST /api/auth/login` 是什么结果」，
  并以 `FAIL 0.登录（前置条件）` 的形状报出来（`run-all` 与 CI 注解只认 `FAIL` 开头的行，
  见 BUG-170 / BUG-177），然后退出——不把异常留成一句没有来源的堆栈。
- **顺带量到的事实**：这套用例的登录路径是**唯一**会跑「界面登录」的那批之一（另有 5 套同形状），
  也就是说这类脆弱点还有几处；本轮只动真正红过的那一处，其余的等它们真红再按同样方式收拾。
- **验证**：修后本机 3/3；再把密码故意改错跑一遍（临时副本，不进仓库），确认新的失败路径会说
  「点了 3 次仍停在登录页（页面提示=「无」；直接调 `/api/auth/login` → `HTTP 200 code=1004 msg=密码错误`）」
  ——**尺子坏了要先能自证**，不能只证明"能过"。

**CI 落点**：run **#79（`3537abb`，v2.22.18 本体）红**在「跑全部 e2e」——只有 `AI 降级` 一套失败（0/3），
其他 16 套全过；`two-instance` 因此 skipped。红的原因是上面这条**用例侧**问题，产品代码没动。
修完（BUG-187）同内容再推一次：**run #80（`146eb5f`）两个 job 全绿**——`e2e` **10m22s**（其中「跑全部 e2e」6m03s）、`two-instance` **2m10s**，`AI 降级` 3/3。**产品代码一行没动、超时一行没改**：红的是一把不会报错的尺子，修的就是尺子。
再往后 **run #81（`a23e181`，只改文档）又红**在同一个老地方：`workflow-guard` 18/19，检查点「设计器责任人下拉」，`.workflow-designer__overview` 20 秒没出来——**和 run #76 同一句超时、同一个检查点**（两次之间 #77/#78/#80 都绿）。这次红出了真东西：v2.22.17 为 #76 加的「现场」取证**一次也没生效过**（BUG-188，Medium，用例侧）。
修完（BUG-188）再推：**run #82（`3cb79e6`）两个 job 全绿**——`e2e` **11m36s**（其中「跑全部 e2e」6m06s，19 套里 `workflow-guard` 这次第一次就渲染出来了，没有 WARN）、`two-instance` **1m53s**。这一轮推送的落点：#79 红（AI 降级→BUG-187）、#80 绿、#81 红（只改文档，设计器→BUG-188）、#82 绿、**#83（只改文档）13m 全绿**——「只改文档就红」这条老毛病这次没再出现，因为两处洞都堵在了用例侧。

### BUG-188: 上一轮加的失败现场，一次也没打出来过——它被 160 字截断吃掉 [Medium]

- **文件**: `e2e/workflow-guard.mjs`（`oneLine` / `waitDesigner`）
- **现象（run #81，`a23e181`，只改文档）**：`workflow-guard` 18/19，红在检查点「设计器责任人下拉」，
  注解那一行是
  `设计器概览 20000ms 内没出现：TimeoutError: … to be visible ｜ url=/projects/1/workflow 页面="…"`
  ——**没有「现场=」**。而 `现场=`（设计器容器 / 加载遮罩 / 空态 / 画布节点）正是 v2.22.17 为 run #76
  专门加的取证代码：**它从来没有出现在任何一次注解里**。
- **根因**：现场被塞在 `waitDesigner` 错误消息的**中间**（第 156 字起），而外层
  `record(..., oneLine(e))` 只取前 **160** 字 —— 刀口正好切在「现场={」上。
  更讽刺的是同一处的注释写着"要把多行压成一行，否则注解里只剩一句超时"：压成一行之后又被截短，**等于换个地方丢现场**。
- **自证**（`probe-oneline.mjs`，在仓库外跑，用 #81 的原文复算）：旧消息全长 198 字、`现场=` 在第 156 字、
  截到 160 只剩 5 个字符；新写法把 `现场=` 放在第 0 字、上限 600，同样的错误开头就是
  `现场={"设计器容器":true,"加载遮罩":1,"空态":0,"画布节点":0}`。
- **修复**：① 现场提到消息**最前面**（先证据、后叙述）；② `oneLine` 默认上限 **160 → 600**
  （CI 注解那侧本来就是 900）；③ `waitDesigner` 第一次没出来时**重新载入再等一次**——
  如果重载后出来了，仍然打一行 `⚠ WARN`（含现场）留在日志里，**绝不静默放过**；重载后仍不出来才判 FAIL，并把两次现场都带上。
- **为什么允许一次重载**：#76 与 #81 两次红在**同一个检查点、同一句超时**，而本机十几次全绿；
  同一路由在上一个检查点（「不点编辑就能看懂规则」）刚刚渲染成功过，所以不是"路由首次编译慢"。
  这更像"这一次请求/首帧没成"。重载-retry 的目的是**把这两类分开**：真起不来会连续两次失败，
  抖动只会失败一次并留下 WARN。**没有加超时、没有吞掉断言。**
- **还没定论的**：设计器偶尔 20 秒不出来的根因仍未确认。下一条线索已经在消息里了——
  如果再红，第一句就是"容器在不在、遮罩有没有、是不是空态"，能直接区分"前端没渲染"和"接口没回来"。

---

## v2.22.17 — 列可以拖了：顺序落库、卡片手势不被抢、顺手堵掉一条越权排序与一次「少讲两步」的引导（BUG-183~185）(2026-12-08)

#### 这一轮一览（BUG-183~185）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 183 | Low | **接口文档把自己的请求体写错了**：`PUT /api/board/column/sort` 的示例写成裸数组 `[1, 3, 2]`，而 DTO 只有一个字段 `columnIds` —— 照文档写必 400 | 实测：裸数组 → `400 请求体格式不正确，需要合法的 JSON`；`{"columnIds":[1,2,3]}` → `200 排序成功` |
| 184 | High | **排序列只校验了第一个 id**：控制器拿 `columnIds.get(0)` 判项目成员，往里夹别人项目的列 id，那些列的顺序会被一起改 | 实测：只管项目 1 的账号把项目 296 的列顺序改了（列 836：`sort 2 → 1`）；修后 `400 这些列不属于同一个项目` + 顺序一行没动 |
| 185 | Medium | **新手引导会少讲两步**：就绪门槛只看容器、不看数据，卡片晚到时那两步（计时胶囊 / 卡片快捷操作）被静默跳过——满屏是卡，引导只讲 4 步 | 把 `/api/board/1` 延迟 3 秒必现（`进度=1 / 4`，卡片 6 张）；修后同一探针 `1 / 6` |

**这一轮的由来**：上一轮收尾写的下一步是「看板上拖整列换顺序（`PUT /api/board/column/sort` 同样只有后端）」。
v2.22.16 把列的**属性**补齐了（改名 / 终态 / 新建 / 删），但**顺序**还是只能去工作流设计器里排——
而排顺序这件事，用户的直觉就是"在看板上抓着一列往左拖"。

**这一轮做了什么**

| 能力 | 入口 | 说明 |
|---|---|---|
| 列顺序 | **按住任务列头**往左右拖 | 松手即调 `PUT /board/column/sort`，成功后重新拉一次看板（以库为准），提示「列顺序已保存」 |
| 顺序没变 | —— | 不发请求（SortableJS 的 `@end` 在"拖了但落回原位"时也会触发） |
| 保存失败 | —— | 明确弹「列顺序没保存成功，已恢复原来的顺序」并重拉看板，**不会停在"看起来改好了、其实没存"** |
| 卡片拖拽 | 原样 | 外层 draggable 的 `handle` 只认列头，卡片那层 draggable（`group=tasks`）不受影响——这条有断言盯着 |

**为什么把手是"整个列头"而不是每列加一个拖拽按钮**：列头本来就是最像"把手"的东西，
再加一个 28×28 的按钮（控件探针的下限）会把列头挤满，而列头还要放名字、终态标、卡数、齿轮。
`cursor: grab` + 一个 `Rank` 图标就是全部提示。代价是不支持键盘——记在「还做不到的」里。

**验证（新套件 `e2e/board-column-order.mjs`，8 条断言，已进 `run-all`）**

| 断言 | 实测 |
|---|---|
| 每个任务列头都有拖动把手 | 把手 3 个 / 列 3 个 |
| 列头的鼠标形状是「能抓」（grab） | `cursor=grab` |
| 拖动第 1 列到最右：界面顺序左移一位 | `["待办","进行中","已完成"]` → `["进行中","已完成","待办"]` |
| 库里 `sort_order` 也变了：列 id 顺序 == 界面顺序 | 库里 `[2,3,1]` |
| 库里的 `sort_order` 是 `0..n-1` 连续递增 | `[0,1,2]` |
| 刷新页面后新顺序还在（真落库） | 刷新后仍是 `["进行中","已完成","待办"]` |
| 拖回原位：界面与库都回到跑之前的顺序 | 界面 `["待办","进行中","已完成"]` / 库 `[1,2,3]` |
| 拖列用的把手没抢走卡片拖拽（拖一张卡，库里那张卡真的换了列） | 卡 10778：列 2 → 1，接口 `200/200` |
| 新手引导：看板数据晚到也讲满 6 步（BUG-185） | 延迟 2.5s 后 `进度=1 / 6`（修前 `1 / 4`） |

> 这一套红过两次，**两次都红在尺子**，值得记：
> 1. 第一版把卡片往「已完成」拖 —— 那是**终态列**，后端照着验收门禁拒了
>    （`HTTP 200` + `code:409`「最新验收轮次尚未通过，不能将任务移到完成列」）。
>    看着像"把手把卡片的手势抢走了"，其实是落点选错了。改成落到**非终态列**才量到真东西。
> 2. 第一版的断言写成 `cardMoved !== null`（布尔 `!== null` 恒真）——**这条从来没验过任何东西**。
>    改成"拖之前记下起点列有哪些卡，拖完问库，那张卡的 `column_id` 到底换没换"，并把接口
>    返回的那句话带进结论里。

**BUG-184 是怎么发现的**：本来只想给新接口补一句「前端已接」，顺手核对了 §6.5 的请求体，
发现文档写的是裸数组（BUG-183）。核对文档就得核对实现，于是看到了控制器那行注释
「取第一个列的 projectId 来校验」——**"取第一个"这三个字就是这个洞**。写了个复现脚本
（注册一个只属于团队 1 的账号 → 拉进团队 1 → 用 `[项目1的列, 项目296的列]` 调排序）：

```
5) 探针用户能看项目1: 200
   探针用户看项目296: 403 无权访问该项目
6) 动手前 项目296 顺序: 826:0 831:1 836:2
7) 夹带排序请求: 200 200 排序成功
8) 动手后 项目296 顺序: 826:0 831:1 836:1
   结论： 项目296 的顺序被一个只管项目1的账号改了 —— 越权成立
```

修完同一条脚本再跑一遍：

```
7) 夹带排序请求: 200 400 这些列不属于同一个项目，无法一起排序
8) 动手后 项目296 顺序: 826:0 831:1 836:2
   结论： 项目296 顺序没变（没越权成功）
```

**数字**：后端单测 **294 → 297**（新增 3 条：夹带别的项目要拒、缺 id 要报错不是静默跳过、
同一个 id 重复要拒；原来那条"按给定顺序重写"改成 stub `selectBatchIds`，因为实现改成一次性批量取）；
e2e **16 套 170 条 → 17 套 180 条**（新套件 8 条 + `authz` 加 1 条跨项目排序 + `tour` 加 1 条 BUG-185 回归）；
迁移 **31** 个、表 **40** 张不变；Bug 账 **185**（Critical 6 / High 56 / Medium 73 / Low 50）。

**CI 落点**：run **#76（`393066d`）红**在「跑全部 e2e」——
`workflow-guard` 12/13，挂在「设计器责任人下拉」：
`locator('.workflow-designer__overview')` 等 20 秒超时（注解里带了 `url=/projects/1/workflow` 与页面文案，
说明**壳子渲染了、设计器没出来**）。本机跑同一条用例 **3 次全 13/13**，同一天两次全量也是 13/13，
按"不复现的 runner 侧红"处理（见下一段），先如实记下、再推一次同内容看是否复发——
**复跑 #77（`518af5a`，只多了这段记录 + 一条诊断）两个 job 全绿**（`e2e` **9m52s** / `two-instance` **2m19s**），
`workflow-guard` 13/13。同一份产品代码、同一台 runner 池，隔一轮就绿了：这就是"不复现"的证据，
也说明当时**不该**去改那条 20 秒（改了等于把真问题藏起来）。

**顺手让下一次红自带证据**：把那条裸的 `locator(...).waitFor({ timeout: 20000 })` 换成
`waitDesigner()`——超时时一并打出「有没有设计器容器 / 有几个 loading 遮罩 / 是不是空态 /
画布上有几个节点」。理由和 #54 那次一样：**现场丢了，就等于这轮什么都没学到**。
（同一文件里两处裸等法都换了；改完本机 13/13。）

### BUG-185: 看板数据晚到时，新手引导静默少讲两步 [Medium]

- **怎么发现的**：收尾跑全量时，「主链路」和「新手引导」两套用例**同时**红在同一条断言上，
  进度都读到 `1 / 4`（本该 6 步）。两套不同的用例红在同一个数字上，不像抖动，像一条真规则被踩了。
- **确定性复现**（本机，临时探针把 `GET /api/board/1` 延迟 3 秒）：

  ```
  首次出现（相对导航，ms）: {"引导":925,"卡片":3623}
  引导进度: 1 / 4 ｜ 标题: 新建工作项 ｜ 页面卡片数: 6
  ```

  引导在 925ms 就起来了，卡片 3623ms 才到——**用户看到的是"满屏是卡，引导只讲 4 步"**。
- **根因**：`useTour.ts` 的就绪门槛 `waitForAnchor()` 只等容器
  （`#create-task-btn` 或 `.board__columns`），而看板引导 6 步里有 2 步锚在卡片
  （`.issue-card-wrapper`：计时胶囊、卡片上的快捷操作）；`resolveSteps()` 的规则是
  **锚点不在就跳过这一步**（这条规则本身是对的，避免讲到错的元素上）。
  容器一渲染就有、数据是异步来的，于是数据一慢就少两步，而且**没有任何提示**。
- **第一次修错了（记下来）**：门槛里加了一句"有卡 **或** 有「暂无任务」空态"——
  结果还是 4 步。原因是缺陷列（`.bug-column`）是静态渲染的，它的空态在数据回来之前就在 DOM 里，
  门槛在 500ms 就被它放行了。**修完要再量一次**，这次量出来了：`emptyIn` 全是
  `board__column board__column--bug bug-column`。
- **修法**：`boardDataRendered()` 只认**任务列**里的证据（`.issue-card-wrapper` 或
  `.board__column-empty`，且 `!el.closest('.bug-column')`），门槛对 `board` 主题等它出现
  （仍受 4 秒上限保护，超时照旧放行，不会卡死引导）。
- **验证**：
  - 延迟 3 秒：`{"引导":3836,"卡片":3369}` → `1 / 6`（引导等到卡片之后才起）；
  - 不延迟：`{"引导":823,"卡片":407}` → `1 / 6`（**没有为了等数据把引导往后拖**）；
  - `e2e/tour.mjs` 新增第 10 条断言：**在用例里把接口延迟 2.5 秒**，断言"总步数 ≥ 6"——
    这条把竞态变成了确定性用例，以后谁把门槛改回去，CI 会红。套件 9 → **10 条**。
- **为什么算 Medium**：不是崩溃，但它是"界面撒谎"那一类——引导承诺"带你看懂看板"，
  却因为一次慢加载悄悄少讲两步，而且用户无从得知。修前它还会让 CI 间歇性变红（本机全量跑已红两次）。

### BUG-183: 接口文档把排序列的请求体写成了裸数组，照文档写必 400 [Low]

- **现象**：`接口文档.md` §6.5「排序列」的请求体示例是 `[1, 3, 2]`，而
  `BoardDTO.SortRequest` 只有一个字段 `columnIds`。照文档写出来的客户端，**第一次调用就是 400**。
- **实测**（同一台本机、同一个 token）：
  - `PUT /api/board/column/sort` body `[1,3,2]` → `HTTP 400 {"code":400,"message":"请求体格式不正确，需要合法的 JSON"}`
  - body `{"columnIds":[1,2,3]}` → `HTTP 200 {"code":200,"message":"排序成功"}`
- **根因**：写文档时按"REST 风格排个序，传个 id 数组"顺手写的，没对着 DTO 核。这类错误
  **永远不会被测试抓到**——它只伤害"照着文档写代码的人"，而那通常是下一个开发者，或者未来的自己。
- **为什么算 bug 而不是"文档小瑕疵"**：这一轮之前的账里已经有同款（BUG-057 是文档/代码前缀不一致），
  口径一直是「文档说的和代码做的不一样，就是 bug」。而且这次的代价很直接：它把唯一一个
  "排序列"的入口教错了，而这个入口恰好是这一轮要接的那条。
- **修法**：改成 `{"columnIds": [1, 3, 2]}`，并把三件事写在同一节里：
  ① 下标就是新的 `sort_order`（不是"你自己传的值"）；
  ② 没传的列不动；
  ③ **权限口径是这个接口的边界**（见 BUG-184），以及前端现在从哪儿调它。
- **验证**：按改后的文档发一次请求 → `200 排序成功`；顺带成了 BUG-184 的起点。

### BUG-184: 排序列只校验第一个列 id 的项目，夹带别人的列也能改 [High]

- **现象**：`PUT /api/board/column/sort` 只对 `columnIds.get(0)` 做项目成员校验，
  `BoardService.sortColumns` 则对数组里**每一个** id 直接 `updateById`。于是：
  只要第一个 id 属于你有权限的项目，后面夹多少个别人的列 id，都会被照单重排。
- **复现**（本机，账号 `e2e_order_probe` 只属于团队 1 / 项目 1）：
  该账号 `GET /board/296` → `403 无权访问该项目`；但 `PUT /board/column/sort {columnIds:[1, 836]}`
  → `200 排序成功`，项目 296 的列 836 `sort_order` 从 `2` 变成 `1`（和列 831 并列）。
- **根因**：授权检查放在了控制器，而控制器只看得到"第一个列属于哪个项目"——它没有那个信息
  （也没去查）判断"其余列是不是同一个项目"。`BoardController` 里那句注释写得很坦白：
  「排序列属于某个项目，取第一个列的projectId来校验」。**"取第一个"这三个字，本身就是这个洞。**
- **为什么以前没发现**：看板界面从来不会发这个请求（v2.22.17 之前前端一次都没调过），
  e2e 也没碰过它；`authz.mjs` 的越权清单是一堆 `GET`，没有"数组型 body 的写接口"这一类。
- **修法**：把不变式挪到**能看到每一列 `projectId` 的地方**——`BoardService.sortColumns`：
  1. 一次性 `selectBatchIds` 取回所有列；
  2. 有一个 id 不存在 → `COLUMN_NOT_FOUND`「看板列不存在（id=…），无法排序」
     （以前的写法是 `if (col != null)` **静默跳过**：发 5 个 id、改 3 个、还回你 200）；
  3. 任何一列的 `projectId` 与第一列不同 → `BAD_REQUEST`「这些列不属于同一个项目，无法一起排序」，**一行都不写**；
  4. 数组里同一个 id 出现两次 → `BAD_REQUEST`「列的 id 有重复，无法排序」
     （否则同一列会被写成两个顺序，最后一个生效，"顺序"就成了看运气）。
- **验证**：
  - 单测 **294 → 297**：`sortColumnsRejectsColumnsFromDifferentProjects` /
    `sortColumnsRejectsUnknownColumnInsteadOfSkippingIt` / `sortColumnsRejectsDuplicatedId`，
    三条都断言 **`updateById` 一次都没被调**（不只是"抛了异常"）。
  - `e2e/authz.mjs` 加一条跨项目排序断言（`25 → 26` 条）：`code=400` 且另一个项目的顺序一字未变。
  - 本机复现脚本改前 `200 排序成功` + 顺序被改；改后 `400 这些列不属于同一个项目` + 顺序没动。
- **仍然没做到的（写清楚）**：控制器的成员校验仍然只对第一个 id 做（现在它和服务的"同项目"检查
  组合起来才安全）。要把两件事收在一处，得让控制器先按第一个 id 取出 `projectId`、
  再把整组 id 交给"必须属于该 projectId"的校验——这一轮选了"在服务里查一次 + 不动控制器签名"，
  代价是**两个地方各管一半**。如果以后加"跨项目批量拖列"这种需求，这里必须重新设计。

## v2.22.16 — 看板自己管列：改名、终态、新建、删除（BUG-182）(2026-12-07)

#### 这一轮一览（BUG-182）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 182 | Low | **源码里的中文注释被写成了乱码**：`ProjectBoard.vue` 有 4 行注释是"UTF-8 被当 GBK 读了一遍再存回去"的残骸（`// 鐪嬫澘搴曢儴缁熻…`），其中 3 行还夹着私用区字符（U+E178 / U+E0A3 / U+E74D） | 不影响运行，但注释是**给下一个人看的事实**，坏掉的注释和撒谎是一个性质。修法：按上下文把这 4 行重写回人话，并扫了一遍全仓确认没有第二处 |

**这一轮的由来**：计划书 §八 第 4 条一直挂着「**看板自己的列设置入口**（`POST/PUT /board/column`
前端从没调过）」——终态这件事最直接的使用者就是看板（拖进去算不算完成），可用户在看板上
只看到一个只读的「终态」小标，想改只能去工作流设计器里勾。**后端三个端点早就写好了**
（`POST/PUT/DELETE /api/board/column`，都带项目成员校验），缺的只是前端那层入口。

**这一轮做了什么**

| 能力 | 入口 | 说明 |
|---|---|---|
| 列设置 | 每个任务列头右侧的齿轮（28×28，控件探针的下限） | 弹窗里改**列名**、切**终态列** |
| 新建列 | 列尾的虚线卡片「+ 新建列」 | 默认普通列（不按列名猜终态，那是旧口径），建完排在最右 |
| 删除列 | 列设置弹窗里的「删除这一列」 | 列里还有卡时**按钮点不动**，并写明"先把它们挪走"；后端也会拒（`该列下还有任务，无法删除`） |

**为什么文案里要写「改名不会改变这个标记」**：v2.22.13 之前终态是按列名猜的
（含「完成 / done / 关闭 / closed」就算终态），把「已完成」改名成「已发布」，
整列第二天就不再算完成、燃尽图当天断崖（BUG-171）。现在终态是库里的 `is_terminal`，
但**这个"改名不改口径"的事实必须写在用户看得见的地方**，否则下一个改名字的人还会提心吊胆。

**验证（新套件 `e2e/board-column-settings.mjs`，17 条断言，已进 `run-all`）**

| 断言 | 实测 |
|---|---|
| 每个任务列都有「列设置」入口 + 有一个「新建列」 | 按钮 3 个 / 列 3 个，新建入口 1 个 |
| 弹窗里的列名与终态开关**照抄库里** | 弹窗 `已完成 / true`，库里 `已完成 / is_terminal=1` |
| 改列名后列头显示新名字、**终态小标还在** | `已发布579907` + 小标仍在（BUG-171 的界面回归） |
| 刷新页面后仍在（真落库） | 刷新后名字与终态都在；库回查 `name=已发布579907 / is_terminal=1` |
| 空列名保存被拦下 | 前端提示「列名不能为空」，库里没被写成空 |
| 有卡的列：删除按钮在、但点不动 | 按钮 1 个、`disabled=true`（这一列 1 张卡） |
| 关掉终态 → 小标消失、库里 0 | 小标消失；库回查 `is_terminal=0` |
| 普通列能设成终态（反向也通） | 弹窗初值 `false` → 列头有标 → 库里 `1` |
| 「+ 新建列」建出来的列按勾选存成终态 | 标题含「新建列」，库里 `id=878 / is_terminal=1` |
| 新列出现在看板最右边 | 第 4 列（共 4 列） |
| 空列删得掉：库里没了、看板也少一列 | 库里剩 3 列 / 看板 3 列 |
| 还原后列名、终态小标、库里三处一致 | `已完成 / true` 三处对齐 |

> 第一次跑这条套件时红了一次，**红在用例自己**：数「看板还剩几列」时用了 `.board__column`，
> 而缺陷那 6 列（`board__column--bug`）也在 DOM 里（`v-show` 藏着），于是"库里剩 3 列 / 页面数出 9"。
> 改成只数任务列（`.board__column-settings`）后 17/17。**尺子的口径错了先修尺子**，别去改产品。

**这一轮顺手做的两件事**

1. **把新界面纳入控件尺子**：`probe-ui.mjs` 的浮层从 11 个变 **12 个**（多了「列设置弹窗」），
   四项指标（内容溢出 / 间距 < 8px / 点击目标 < 28px / 徽标异常）全 0 —— 新做的界面必须被量到，
   否则"四项全 0"这句话就不包含它。
2. **扫了一遍全仓的乱码**：按"GBK 回编码 → UTF-8 解码能否得到正常中文"和"有没有私用区字符"
   两种判据扫 `frontend/ src/ backend/ docs`，除这 4 行外没有第二处（`scan` 脚本见本轮提交里的说明）。

**一件被 CI 红线抓到的事（推之前漏跑了一条本地命令）**

**run #72（`0b4ee75`）的 `e2e` job：后端单测 / 打包 / 前端类型检查与构建 / 「跑全部 e2e」（16 套 170 条）
/ 控件探针**全绿**，然后**「静态体检」1 秒就红**——`tools/check-unstyled.mjs` 报了 1 个
「模板用了、样式里没有」的类：`.column-settings__switch-text`（我给弹窗里那行文案包了一层容器，
却只给里面的 `__switch-title` / `__switch-hint` 写了规则）。
**为什么会漏**：本地收尾跑了 `vue-tsc --noEmit` + 三个探针 + `run-all --probes`，**就是没跑这条静态尺子**，
而它是 CI 的红线。**修法**：给容器补 `flex: 1; min-width: 0;`（本来也该有——不然开关会被长文案挤走）。
修后本地按 CI 的原样跑 `node tools/check-unstyled.mjs --selftest && node tools/check-unstyled.mjs`：
自测通过、`扫描 71 个文件…没有「用了但没样式」的交互类`、exit 0；再跑 `probe-ui --gate`（四项全 0）、
新套件 17/17、`run-all --probes` 16/16 全绿。
**这一条的教训不是"要小心"，而是本地收尾清单少一行**：静态尺子（`check-unstyled`）以后和 `vue-tsc`
一起进"推之前必跑"，它比 e2e 便宜得多（1 秒），抓的正是"写了类没写样式"这种肉眼看不见的账。

**一件没复现、所以没改产品的事（写清楚，别让它变成"以为量过了"）**

全量跑 `run-all --probes` 时，「在线状态」（`presence.mjs`）被 `run-all` 的 360 秒看门狗杀了一次，
尾部输出只到「基线：开页面前已有 2 人在线」这一行 —— 说明它挂在基线之后、第一条断言之前，
也就是**起浏览器**那一段（当时机器被前面十几套的 Chromium 挤着）。紧接着单跑这支套件**两次都 4/4 全过**，
随后全量重跑也 16/16 全绿。按「没复现就别急着修」：**没有改产品**，只做了两件让下次不白等的事——
`chromium.launch` 加 **60 秒上限**（卡住就明确报"浏览器没起来"，而不是让整轮白等六分钟）、
起浏览器前后各打一句进度日志（下次真挂，尾部输出能直接指出挂在哪一步）。

**最终落点（CI）**

| run | 提交 | 结果 |
|---|---|---|
| **#72** | `0b4ee75` | `e2e` job **红**：后端单测 / 打包 / 前端构建 / 全部 e2e（16 套 170 条）/ 控件探针全绿，「静态体检」1 秒红（少一条样式，见上一节）；`two-instance` 被跳过 |
| **#73** | `fa5701a` | **两个 job 全绿**：`e2e` 10m36s（其中「跑全部 e2e」6m01s、「控件探针」55s、「静态体检」绿、并发探针 3s）、`two-instance` 1m51s（跨实例写探针绿） |
| **#74** | `66f603e` | 只改文档（本段的落点表）也全绿：`e2e` 10m37s（「跑全部 e2e」6m03s）/ `two-instance` 1m45s —— 文档说的和 runner 上真跑的一致 |

**数字**：单测 **294 项不变**（后端这一轮没动代码）；e2e 15 套 153 条 → **16 套 170 条**；
迁移 **31** 个、表 **40** 张不变；Bug 账 **182**（Critical 6 / High 55 / Medium 72 / Low 49）。

### BUG-182: 源码里的中文注释被写成了乱码 [Low]

- **现象**：`frontend/src/views/ProjectBoard.vue` 里有 4 行注释长这样：
  `// 鐪嬫澘搴曢儴缁熻<E178>锛堝叧鑱旀姤鍛婃暟鎹<E1C6>級`、
  `// 杩?澶╃殑鎶ュ憡`、`// 蹇<E0A3>嵎鎿嶄綔锛氭柊寤哄伐浣滈」 / 鐢熸垚鎶ュ憡`、`// 底部概览<E74D>`。
- **根因**：某次编辑把 UTF-8 的中文按 GBK 读了一遍、又按 UTF-8 存回去（典型的多字节编码互转事故）；
  其中一部分字节无法映射，被替换成私用区字符（U+E178 等）或问号。
  这类损坏**不会报错**：JS 注释里什么字都合法，于是就这么留下来了。
- **为什么值得修**：注释是"给下一个人看的事实"。这 4 行里有 3 行讲的是**为什么**——
  「近 7 天的报告」「快捷操作：新建工作项 / 生成报告」「看板底部统计（关联报告数据）」——
  读代码的人看到的却是一串鬼画符，等于这几条经验没了。
- **修法**：按上下文把这 4 行重写成中文；同时用两种判据扫全仓（GBK 回编码可逆 + 私用区/替换符），
  确认只剩这 4 处（已全修）。
- **验证**：扫描脚本输出「合计 0 行」；`npx vue-tsc --noEmit` 通过；`run-all` 16 套 170 条全绿。
- **没做的事（写清楚）**：没有把"扫描乱码"接进 CI。原因是它的判据只能抓"可逆的 GBK 事故"和
  "私用区字符"，抓不到已经被替换成问号的那种（这轮 4 行里就有 1 行是这样）；
  接成红线会给人"已经防住了"的错觉。要真防住，得在编辑器/提交钩子那层按字节校验。

## v2.22.15 — 两台机器同时写：跨实例探针 + AI 额度只有一份账（BUG-181）(2026-12-04)

#### 这一轮一览（BUG-181）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 181 | Medium | **AI 每日额度按"进程"各算一份**：用量记在 `AiService` 的 `ConcurrentHashMap` 里，一部署两个实例就各自计数——用户实际能用 2 倍额度，`GET /api/ai/usage` 报的「剩余次数」还随"问到哪个实例"变（两台机器说不同的话），进程重启更是直接清零 | 跨实例探针实测：旧构建两台都报 `used=0`，而库里该有 3 次。修法：迁移 **V31** 建 `ai_usage_daily`（一人一天一行）+ `INSERT ... ON DUPLICATE KEY UPDATE used = used + 1`。修后 **A/B 都报 `used=3 / remaining=97`** |

**这一轮的由来**：v2.22.14 收尾写的下一步是「① 跨实例并发：两个进程同时写同一个项目」。
单实例并发能靠进程内的东西（请求级行缓存、代理、重试）兜住一半，跨进程就只剩数据库自己
（唯一键、行锁、`LAST_INSERT_ID` 的会话归属）。而线上的"接口 500 但单机复现不出来"，多一半落在这条缝里。

**先造尺子**：新探针 `e2e/perf-multi-instance.mjs`——一半请求打 A（:8080）、一半打 B（:8081），
共用同一个 MySQL，五个场景 13 条断言（抢编号 / 抢排序位 / 抢同一个位置 / 抢同一张卡 / 快照与日志 / AI 额度）。
它接进了 CI 的 `two-instance` job —— 那个 job 以前**只验"读"**（在线状态、跨实例广播），写路径一次都没在两个进程上量过。

**这一轮量出来什么**

| 场景 | 量到的 | 结论 |
|---|---|---|
| 两台实例报的 AI「已用次数」 | 旧构建各报 **0**，而库里该有 3 次 | **真问题**，见 BUG-181 |
| 跨实例建卡 40 次（A/B 各一半） | 40/40，编号唯一且连号，死锁 +0 | 站得住（`LAST_INSERT_ID` 是会话级的，序列表共享） |
| 跨实例拖拽：不同位置 / 同一个位置 | 全成功，列内排序位**不重号** | 站得住 |
| 跨实例抢同一张卡（12 个请求） | 12/12，无 500，最终列与状态自洽 | 站得住 |
| 混合移动后日志与锁 | MOVE 日志 +20（没放大），死锁 +0，锁等待 +35 | 站得住 |
| **「并发钉同一位会留下并列排序位」**（一直记在"没做"里的那条） | 单实例 40 并发 × 2 轮、跨实例 40 并发 × 2 轮：并列**始终 0** | **量了不会发生**，见下 |

**关于那条"没做"**：曾经担心"两张卡同时拖到第 0 位会各自看到列里没别人、都写成 0"，
于是加了一把列锁（`SELECT ... FROM board_columns WHERE id=? FOR UPDATE`）。加完摘掉再量：
**并列排序位始终是 0**——因为"给目标位置腾地方"那句 `shiftSortOrdersFrom` 是对
"目标列里 `sort_order >= 位置`"的**区间 UPDATE**，InnoDB 给这段区间加的 next-key 锁，
本来就把同列的插入串行化了。也就是说这不是"没做"，而是**从来不会发生**；
多出来的一把锁只会白付延迟。所以：**锁撤掉了**，改成把这条不变式写成探针断言
（`并发拖到列顶不留并列排序位`）——哪天真的漏了会红在探针上，而不是靠一把多余的锁兜着。

> 这条和上一轮的教训正好成对：上一轮是"没复现就不算修好"，这一轮是"**没复现就别急着修**"。
> 一个不存在的问题，最贵的不是修它的代价，而是它会让人以为那一块已经量过了。

**最终落点**：run #70（`3e53193`）**两个 job 全绿**——`e2e` 10m23s（含并发探针）、
`two-instance` 2m01s，其中新加的「跨实例写探针（两个进程同时写同一项目，断言不通过即红）」
第一次在真实 runner 上跑过（它现在和主 job 的并发探针一样，是**门槛**而不是只出数字）。

### BUG-181: AI 每日额度按进程各算一份，两台实例说两个数 [Medium]

- **现象**：同一台机器起两个后端（:8080 / :8081）、共用一个库，同一个用户在两台上问
  `GET /api/ai/usage`，拿到的「已用次数 / 剩余次数」互不相干——更糟的是**两个数都可能不对**：
  用量记在 `AiService.dailyUsage` 这个 `ConcurrentHashMap` 里，只统计"打到本进程的调用"。
  于是 ① 限额形同虚设（两家各算一份，用户能用 2 倍额度）；
  ② 界面上那个"剩余次数"随负载均衡轮到哪台而变；③ 进程重启清零，等于没有额度。
- **为什么以前没发现**：单进程开发环境里这三条都不显形；`two-instance` job 只验读路径。
  这轮把写路径搬到两个进程上之后，探针第一次问就红：库里写了 `used=3`，
  两台实例都答 `used=0`。
- **修法**：
  1. 迁移 `V31__ai_usage_daily.sql`：新表 `ai_usage_daily (user_id, usage_date, used, ...)`，
     `UNIQUE KEY uk_ai_usage_user_date (user_id, usage_date)` —— 一人一天一行，账只有一份。
  2. `AiUsageMapper`：
     - `addOne(userId)` = `INSERT ... VALUES (uid, CURRENT_DATE, 1) ON DUPLICATE KEY UPDATE used = used + 1`
       （两台机器同时 +1 时由唯一键决定只有一个插入者，另一个走更新分支，**不会各自读旧值再回写**）；
     - `usedToday(userId)` = `SELECT COALESCE(MAX(used),0) ... WHERE usage_date = CURRENT_DATE`。
  3. `AiService` 去掉 `ConcurrentHashMap`，`checkQuota` / `getRemainingQuota` / `recordUsage` 全部改读库。
     用户可见的行为不变（仍然是"只有真正拿到模型输出才计一次"）。
- **验证**：
  - 单测 **292 → 294**：新增「限额是两台实例共用的同一份账」与「额度用完直接拒绝、不再记一次」；
    原来那条"成功后扣一次"从"断言最后剩 99"改成"断言 `addOne` 恰好被调一次"（更贴近落库这件事）。
  - 跨实例探针 S5：先 `INSERT` 一行 `used=3`，再分别问 A/B —— 修前两台都 `used=0`（红），
    修后 **A `used=3/remaining=97`、B `used=3/remaining=97`**（绿）。
  - 迁移在启动日志里可见：`V31__ai_usage_daily.sql 语句统计: ok=1 skipped=0 failed=0`，
    「全部迁移完成: **31** 个脚本」。
- **仍然没做到的（写清楚，不装作没有）**：`checkQuota` 是"先读再写"，两台机器在同一个瞬间
  各自读到 99 时会双双放行，所以**极端并发下可能多用一两次**。这比"每家各算一份、能多用一倍"
  已经收窄了两个数量级；要彻底消掉得把"占额度"做成一次原子操作（先 +1 再看是否超限、超了回滚），
  代价是把失败路径也写进事务——这一轮没做，记在这里。

## v2.22.14 — 二十个人同时点：并发下的 500、慢半拍的排序位、被统计否掉的写（BUG-173~176）(2026-12-03)

#### 这一轮一览（BUG-173~176）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 173 | **High** | **二十个人同时建卡，13 个拿到 500**：编号靠「最大值 + 1」，同一瞬间所有请求算出同一个号，一起往同一个唯一键上插 → 撞键 + 间隙锁互等成死锁，而分配器只 catch 了"撞键"，死锁漏成 500 | 20 并发实测 **7/20 成功、13 个 500**；日志里两种根因都在：`Duplicate entry 'LOAD1-105'`、`Deadlock found when trying to get lock`。修法：迁移 **V29** 建 `issue_key_sequences` 原子自增取号 + 死锁映射成可重试的 409。修后 **40/40、120/120 全成，编号连续无重复** |
| 174 | Medium | **统计能一票否掉用户的写**：一次拖动会在同一事务里重算整份交付快照（先删后插 8 行），20 个移动同时进同一项目时这群 DELETE 抢同一段间隙锁、互等成死锁，被牺牲的正是用户那次移动 | 20 并发移动 **18/20**（2 个死在这上面）。修法：快照刷新挪到**事务提交之后**单独跑，失败只记 warn。修后 **20/20** |
| 175 | Medium | **拖到最上面，卡片还在下面**：服务端把前端给的 `sortOrder` 原样写库、不挪别人，于是它和新位置那张**共用一个排序位**；列内排序是稳定的 → 用户看到的是没上去 | e2e 探针实测"拖到第 0 位后列内第一张不是它"。修法：`shiftSortOrdersFrom`（目标列里 >= 位置的全部 +1 再写自己）。修后**列内第一张就是刚拖的那张** |
| 176 | Low | **偶发死锁没有重试**：挪位让"同一列被多人同时插队"更容易绕成环，20 并发移动时 1~2 个请求报 409（虽然文案诚实，但卡片确实没动） | 死锁是 InnoDB 的正常机制，"重试就好"的错误不该让用户看见。修法：`BoardController.moveWithRetry` 在**事务外**重试 3 次 + 抖动弹。修后 **20/20、40/40** |
| 177 | Low | **用例用固定 sleep 等数据，红了也不说原因**：`验收矩阵` 的 K 在 goto 之后 `waitForTimeout(3000)` 就去找「待我处理」那一行，runner 慢一点就是"行=0"；而失败详情缩进在 FAIL 的下一行，CI 注解只捞 `FAIL` 开头的行 → **现场丢了，只剩失败项名字** | CI run #63（本轮推送）红在 `验收矩阵 12/13`，注解里只有 `FAIL K. …` 没有原因；本机连跑 2 次 13/13 全过。修法：改成等那一行自己出现（20s）+ 等它自己消失（15s），失败时把 URL 与面板内容拼进同一行 |

**这一轮的由来**：上一轮收尾的"下一步建议"里有一条一直没做——**写路径的并发压力**。
串行的 `perf-write` 只证明"一次写多快"，证明不了抢号、抢排序位、抢同一份快照行、死锁这些
**只在同时发生时才出现**的事。所以先造了一支探针（`e2e/perf-concurrent.mjs`），再让数字决定改什么。

**修前 vs 修后（同一台机器，20 并发 × 2 轮）**

| 场景 | 修前 | 修后 |
|---|---|---|
| 同一项目同时建卡 40 次 | 成功 6 / 失败 34（其中 13 个是 **500**） | **40/40**，编号 40 个无重复、连续 |
| 同时拖进同一列 | 20/20（但都写同一个排序位） | 20/20，且"拖到列顶"真的排第一 |
| 同一张卡被 20 个请求同时拖 | 20/20，最终状态自洽 | 20/20（有 2 个走死锁重试） |
| 一批移动同时进同一项目 | **18/20**（2 个死锁 409） | **20/20** |
| 一次移动落几条活动日志 | 1 条 | **1 条**（并发下也没放大） |
| 40 并发 × 3 轮（更狠一档） | — | **12/12 断言全绿**，建卡 p95 **909ms**、移动 p95 **1221ms** |

### BUG-173: 并发建卡 13/20 是 500 [High]

- **现象**：20 个请求同时在同一项目建卡，只有 **7 个成功**，13 个返回 `500 服务器内部错误`，
  用户看到的是"系统坏了"，重试一次通常又能成功——最容易被当成"偶发抖动"糊过去的那种错。
- **根因两层**：
  1. **取号方式**：编号是「项目内当前最大值 + 1」（`selectMaxIssueKeySequence`）。
     同一瞬间的 20 个请求读到的是同一个最大值，于是 20 个都想插 `LOAD1-105`。
  2. **抢同一个唯一键**：20 个事务同时往 `uk_issue_key` 这**一个**唯一键上插，重复键检查要拿同一段间隙锁，
     互等成环 → InnoDB 判死锁、挑一个牺牲（`DeadlockLoserDataAccessException`）。
     而分配器只 `catch (DataIntegrityViolationException)`（撞键），死锁属于 `ConcurrencyFailureException`，
   **漏到全局异常处理器 → 500**。所以"撞键"只是表象，真凶是死锁没被当成"可重试"。
- **为什么以前看不出来**：`IssueKeyAllocator` 是 v2.19 为 KNOWN-004 写的（撞键就重新取号），
  它的注释也承认"两个并发事务可能读到同一个最大值"——但当时没人量过 20 并发，重试 5 次看着够用。
  实测才知道：**重试救不了死锁**，而死锁是这里的主要失败形态。
- **修法**：
  1. 迁移 `V29__issue_key_sequence.sql`：新表 `issue_key_sequences (project_id, prefix, next_seq)`，
     按现有 `issue_key` 反算 `MAX(序号)` 回填（实测 7 行：`DEMO-` 291、`DEMO4-` 15、`LOAD1-` 106、`LOAD2..5-` 各 100）。
  2. 取号换成**单语句原子自增**：
     `INSERT ... VALUES (..., LAST_INSERT_ID(1)) ON DUPLICATE KEY UPDATE next_seq = LAST_INSERT_ID(next_seq + 1)`
     + `SELECT LAST_INSERT_ID()`（MySQL 8 的 INSERT 没有 RETURNING）。
     每个请求拿到的一定是不同的号 → **没有"一群人抢同一个键"这回事**，也就没有那类死锁。
  3. 撞键重试**降级成兜底**（序列表被手工改坏、有人绕过接口插了更大的号），次数用尽仍是可读的 409。
  4. **死锁故意不在分配器里重试**并写清理由：死锁是**事务级**回滚，同一事务里再插只会撞"事务已回滚"；
     重试必须在事务外（`BoardController.moveWithRetry` 就是这么做的）。
  5. `GlobalExceptionHandler` 新增 `ConcurrencyFailureException` → **409「并发冲突：同一时刻有别人在改这条数据，请重试」**。
     这是安全网：即便将来别处再冒出并发失败，也不会再伪装成"服务器内部错误"。
- **验证**：
  - 单测 `IssueKeyAllocatorTest` 6 条：首号是 1、序列表给什么用什么、撞键重取、5 次用尽报 409、
    **死锁不在同一事务里重试**（原样上抛）、序号非法（null/0）宁可报错也不发 0 号。
  - 单测 `GlobalExceptionHandlerTest` 新增 2 条：死锁/锁等待超时 → 409 且文案含"重试"。
  - 单测 `BoardControllerTest` 4 条：死锁重试一次即成功、锁等待也重试、三次都撞上才抛、普通业务错误不重试。
  - 探针实测：20 并发 40/40、40 并发 120/120，编号连续无重复；InnoDB 死锁 **+0**。

### BUG-174: 统计能一票否掉用户的写 [Medium]

- **现象**：修掉编号之后，并发移动仍有 2/20 失败，错误同样是死锁 409。
- **根因**：`BoardService.moveIssue` 里调 `deliveryAnalyticsService.refreshTodaySnapshot(projectId)`，
  它是"读全项目 → 删掉当天快照 → 重新插入"（日志里看得到 `DELETE FROM delivery_daily_snapshots ... Updates: 8`），
  而这个调用**挂在移动的事务里**。20 个移动同时进同一项目 → 20 组 DELETE 抢同一段间隙锁再互相等 INSERT → 死锁，
  牺牲的正是用户那次移动。**派生数据（统计）不该有能力否掉用户的写。**
- **修法**：把刷新注册到 `TransactionSynchronization#afterCommit`。两个考虑都写进了代码注释：
  - 必须在提交**之后**：若提前挪进独立事务，它看不到本次改动，快照反而会少算这一次；
  - 刷新失败/超时只记 warn：用户的写已经落库，下一次写入会重算（当天聚合落后几秒没有语义损失）；
  - `@Transactional(timeout = 3)` 兜住连接池（20 并发时池子只有 10 条）。
- **验证**：20 并发移动 18/20 → **20/20**；再加 40 并发 × 3 轮，仍 **40/40**。

### BUG-175: 拖到最上面，卡片还在下面 [Medium]

- **现象**：把卡片拖到某一列的**最上面**，松手后它并没有排第一，而是和原来第一位那张"并列"，
  实际显示在后面。用户的第一反应是"没拖成功"，再拖一次还是那样。
- **根因**：`PUT /board/issue/move` 的 `sortOrder` 被**原样写库**，服务端不挪别人：
  目标位置那张卡还占着同一个值。而列内排序是 `Comparator.comparing(Issue::getSortOrder)`（稳定排序），
  并列时谁在前由取出来的顺序决定 → 新拖的那张（id 更大）排在后面。**界面在撒谎，只是平时没人盯着两行的顺序看。**
- **修法**：`IssueMapper.shiftSortOrdersFrom(columnId, fromIndex, excludeId)`
  —— 先给"插进第 N 位"腾地方（目标列里 `sort_order >= N` 的全部 +1，排除自己），再写自己。
  同列内从 3 挪到 0 也不会因为"先把自己 +1"而错位。
- **验证**：探针 `S2b` 串行"拖到列顶"→ **列内第一张就是刚拖的那张**；单测 `BoardServiceTest` 新增 2 条
  （会挪位、`sortOrder` 为空时不挪）。
- **覆盖率补充**（如实记）：并发同时钉同一个位置时，服务端仍然只保证"单个请求把别人挪开"，
  极端情形下并列排序位还是可能出现。探针把它作为**观察项**打印（本次实测 0 个），不判红——
  单机 20 个请求同一毫秒钉同一位不是用户会做的事，也不影响数据正确性。

### BUG-176: 偶发死锁没有重试 [Low]

- **现象**：`shiftSortOrdersFrom` 让"同一列被多人同时插队"的锁顺序更容易绕成环：T1 挪到 B、T2 挪到 A，
  各自先锁别人的行 → 死锁。修完 174 之后仍能看到 1~2 个 409。
- **为什么不是"回退挪位"**：挪位修的是用户看得见的错（BUG-175），而死锁是并发写库的固有代价。
  正确的处理方式是**重试**，不是放弃正确性。
- **修法**：`BoardController.moveWithRetry` —— 最多 3 次，每次抖 10~30ms（同时撞上的人不该在同一微秒再相遇）；
  3 次都撞上才把 `ConcurrencyFailureException` 抛给 `GlobalExceptionHandler` 变成 409。
  **重试放在 Controller 层是故意的**：`moveIssue` 是 `@Transactional`，死锁把它的事务打掉了，
  只有在事务**外面**重来才有意义（Spring 代理保证每轮都是新事务）。
- **验证**：单测 4 条（见 BUG-173 的验证列表）；探针 20 并发与 40 并发移动均 **全成**。

### 功能：并发写探针 `e2e/perf-concurrent.mjs`

一支专门问"同时发生会怎样"的探针。串行的 `perf-write` 量延迟，它量**正确性**：

| 场景 | 问的问题 | 断言 |
|---|---|---|
| S1 抢编号 | 同一项目同时建卡 | 全部成功、编号不重复、**连号**（不因重试跳号） |
| S2 抢排序位 | 多张卡同时拖进同一列（都插第 0 位） | 都落到目标列、没有失败；并列排序位作为观察项打印 |
| S2b 串行拖到列顶 | 拖到最上面之后 | 列内第一张就是它（BUG-175 的正题） |
| S3 抢同一张卡 | 同一张卡被 20 个请求同时拖 | 不 500、最终列与状态自洽、计时不跳成小时级 |
| S4 抢快照行 | 一批移动同时进同一项目 | 全部成功、**一次移动仍只落一条活动日志**、p95 < 1500ms |

- 判据与其它探针一致：**慢/多不报错**，但"本该成立的事"不成立就 exit 1（这轮 4 个 BUG 全是它先红的）。
- 已挂进 CI：主 job 里造完量级数据后跑 `--concurrency 20`，**当门槛用**（先装 `mysql-client`，因为要读 InnoDB 锁计数与落库结果）。
- 只在「压测团队」里造数据、跑完自己删卡；找不到压测团队就 exit 2，绝不往演示项目里灌脏数据。

### BUG-177: 用例用固定 sleep 等数据，红了也不说原因 [Low]

- **现象**：本轮推送后的 **CI run #63** 红在 `验收矩阵 12/13`。GitHub 注解里只有一行
  `FAIL  K. 工作台「待我处理」能就地通过验收（不用进项目看板）`——**没有原因**，
  连"行=0 还是点不到按钮"都看不出来。本机同一份代码连跑 2 次 **13/13 全过**。
- **根因两层**：
  1. **固定 sleep**：这条检查点 `goto(/dashboard)` 之后 `waitForTimeout(3000)` 就去找
     「待我处理」面板里那行卡片。runner 上接口慢一点、Vite 按需编译慢一点，3 秒就不够 →
     `行=0` → 判红。这正是 v2.22.11（BUG-168）在别处修过的同一类竞态。
  2. **现场丢失**：`record()` 把失败详情缩进打印在 `FAIL` 的**下一行**，而 CI 的注解脚本
     只捞以 `FAIL` 开头的行——于是失败原因永远进不了注解（v2.22.9 给 `AI 降级` 修过同一件事）。
- **修法**（都在用例侧，不改产品）：
  1. 改成**等那一行自己出现**（`waitFor visible`，20 秒预算）、通过后**等它自己消失**
     （`waitFor detached`，15 秒），不再用固定 sleep 猜。
  2. 失败时把现场拼进同一行：`url=… 面板行数=… 面板="…"`。
  3. `record()` 改成"PASS 换行打印详情、FAIL 一行带原因"，注解从此能看见为什么红。
- **没复现就不算修好**：本机连跑 2 次全过，**没有在 runner 上复现**这次红灯，所以只声称
  "把这一类的容错和现场补上"，不声称"确认了它到底是产品还是环境"。下次再红，注解里会直接给出行数与面板内容。

### BUG-178: 序列行还没建出来时，并发建卡会撞死锁（探针在干净库上只有 9/20） [High]

- **现象**：`perf-concurrent.mjs` 在本机一个**刚灌完量级数据**的库上跑，S1「抢任务编号」只有
  **9/20 成功**，其余全是 `409 并发冲突：同一时刻有别人在改这条数据，请重试`；
  第二轮更差（0/20），断言里写着「编号 0 个」。同一份代码在前一天的库上明明是 **40/40**。
- **根因**：差的是 `issue_key_sequences` 里**有没有 LOAD1- 这一行**。
  - 行**已存在**时：`bumpIssueSeq` 走的是 `ON DUPLICATE KEY UPDATE` 的更新分支 —— 只是同一行
    串行 UPDATE，20 并发排队通过（v2.22.14 前面量到的 40/40 就是这个状态）。
  - 行**不存在**时：20 条语句全落在**同一个还不存在的唯一键**上，插入意向锁要等同一段间隙，
    InnoDB 互等成死锁/锁等待 → 事务被打掉 → 409。等有人成功建出这一行之后才会好。
  - 而"行不存在"恰恰是新库的现实：迁移 `V29` 只给**已经有工作项**的项目回填；量级数据是
    `tools/seed-load.sql` 用 SQL 直接插的项目 + 工作项，整段绕过了应用，没有任何地方建这一行。
    （也说明前一天那 40/40 是"行早就在了"的幸运，不是这轮修得对。）
- **修法**：把「行必须在并发开始之前就存在」当作不变式，三个来源都补上：
  1. **迁移 `V30`**：升级时给**所有**项目补齐序列行（含没有任何工作项的），
     回填值仍是 `MAX(已用后缀)`，与 `V29` 口径一致，并用 `GREATEST` 保证重复执行不倒退。
  2. **建项目时**：`ProjectService.create` 调 `issueMapper.initIssueSeq(projectId, key + "-")`
     （`INSERT IGNORE`、`next_seq = 0`）。e2e 的 `seed-fresh-db.mjs` 走的也是接口，同样被覆盖。
  3. **SQL 种子**：`tools/seed-load.sql` 末尾按 `MAX(issue_key 后缀)` 自行回填（它在第 7 步
     才插那 500 个工作项，所以放在文件最后）。
  - **兜底**：新增 `ConcurrentWriteRetry`（`com.mimo.support`），`IssueController.create` 与
    `BoardController` 的移动都用它——在**事务外**重开事务、最多 3 次、带 10~30ms 抖动。
    顺手把 `BoardController` 里手写的那份重试循环收进同一个工具类，避免两处各写一遍。
- **量出来的证据**（本机，模拟 CI 的干净库：先 `cleanup-load.sql`，再 `seed-load.sql`）：
  - 修前：S1 **9/20**，整轮 **5/10** 断言，退出码 1；
  - 修后：S1 **20/20 × 2 轮 = 40/40**，编号 `LOAD1-101 … LOAD1-140` 连续无跳号，
    S2/S2b/S3/S4 全过，整轮 **12/12**，退出码 0，`InnoDB 死锁 +0`。
- **教训**：上一轮"40/40"是在**行已存在**的库上量的，等于只验证了 UPDATE 分支。
  探针要能打红，得先让库回到"第一次"的样子——现在「先清库、再灌量级数据」已经写进本机复跑流程。

### BUG-179: 一套用例挂住时，整套 CI 静默跑满 45 分钟，什么都没有留下 [Medium]

- **现象**：只改文档的那次推送（CI **run #66**，commit `b27b6b6`）卡在「跑全部 e2e」这一步。
  同一份代码的上一轮 **#65** 跑完只用 5m55s，这一轮从 13:43 一直 `in_progress` 到 14:24，
  最后被 job 的 45 分钟上限**取消**——注解没有、产物没有、日志要鉴权读不到，等于**零现场**。
- **根因两侧**（都不是"哪个用例写错了"，而是尺子自己的两个缺口）：
  1. `e2e/run-all.mjs` 的 `run()` 只等子进程 `close`，**没有超时**。任何一套卡在"等一个永远不来的事件"上，
     整套就静默挂到 job 上限为止（本机 18 项里最慢的一套约 90 秒）。
  2. workflow 里「e2e 失败原因写进注解」「失败时留存日志」两步的条件都是 `if: failure()`，
     而**取消不是失败**，于是 45 分钟里唯一的证据来源也一起没了。
- **修法**：
  1. `run-all.mjs` 加**看门狗**：单套默认 6 分钟（`--suite-timeout-ms` 或 `MIMO_E2E_SUITE_TIMEOUT_MS`，
     下限 30 秒），到时 `SIGKILL`（等不到事件时 SIGTERM 也可能不被处理），
     打印「⏱ 超时 N 秒被杀——这套卡住了（不是断言失败）」并继续跑剩下的套件。
  2. 注解与产物两步改成 `if: failure() || cancelled()`；注解在"没有 FAIL 行"时把**最后一条
     `▶ 套件…`** 打出来——那正好是卡住的那一套。
- **验证**（看门狗真跑过）：造一个 `setInterval(() => {}, 1000)` 的假套件（事件循环永不退出），
  用改好的 run-all 跑 → 30 秒被 SIGKILL、退出码 1、输出里明确写着"这套卡住了（不是断言失败）"；
  对照：`await new Promise(() => {})` 这种 Node 自己会以 exit 13 退出，验不到看门狗，所以刻意用了定时器写法。
- **没复现就不算修好**：**到底是哪一套挂住、为什么挂，这一轮没有查到**（runner 上的现场已经随着取消消失）。
  所以只声称"挂住时 6 分钟内能点名、取消也留现场"，不声称修掉了那次挂住本身。
  下次再挂，注解里会直接给出套件名，届时再查根因。
- **上线后**：run #67 与 #68 的「跑全部 e2e」都正常跑完（5m55s / 5m27s），看门狗一次没触发；
  #67 那次真正红的是并发探针（见 BUG-180），注解一步就把三行原因直接摊在页面上——
  这正是这一条要的效果：**红了要看得到原因，卡住了要六分钟内点名**。

### BUG-180: 探针把"连接被断开"当成并发写失败，连号还只看响应 [Medium]

- **现象**：CI **run #67** 的并发探针 **3 秒**就红，注解里两行：
  `FAIL 并发建卡全部成功 — 成功 39 / 失败 1（0:TypeError: terminated）` 和
  `FAIL 编号是连号的 — 101 … 140，共 39 个（中间有空洞）`。
  可是 20 并发 × 2 轮本该造 40 张——**库里其实 40 行都在**，丢的只是一个响应。
- **根因两侧**：
  1. **把网络层的事算成产品的事**：Node 20 的 `fetch`（undici）会复用 keep-alive 连接，
     服务端按 `maxKeepAliveRequests` / `keepAliveTimeout` 关掉空闲连接时，客户端拿到
     `TypeError: terminated`。这跟"并发写撞死锁"完全是两回事，却进了同一个失败计数。
  2. **连号看的是响应**：探针把响应里带回的编号拼成序列判断连号，响应丢一个就以为跳号了。
     这违反了这个仓库自己的规矩——**界面/断言要说真话，得看真实数据，不是看守不看得见的那一面**。
- **修法**（都在探针侧）：
  1. `api()` 显式 `Connection: close`：每请求一条新连接。这不是放水——每个请求都要重新握手，
     对服务端只会更苛刻；只是不再让"复用连接正好被服务端关掉"这类噪音混进来。
  2. **S1 改成"以库为准"**：按 `title LIKE 'PERF-C-<本批标记>%'` 回查 `issues`，
     编号唯一性与"连号"都用库里的行判，响应只用来数"产品回了几次 200"。
  3. 把**连接被断开**与**产品回错误**分开统计（S1/S3/S4 都改了）；
     S4 的日志放大判据从 `日志增量 == 成功次数` 放宽成 `成功次数 ≤ 日志增量 ≤ 请求次数`
     ——响应丢了但写成功时，前者会误报。
  4. 顺手修一个隐患：`STAMP` 原来只取毫秒后 6 位（约 16.7 分钟就重复），而现在要按它回查库，
     撞上上一轮会让"这批落了几行"算错，加了一段随机后缀。
- **量出来的证据**（本机）：
  - 20 并发 × 2 轮：**12/12**，S1「库里 40/40 行（产品回 200 的 40 次）」，编号 101…140 连续；
  - 40 并发 × 3 轮：**12/12**，库里 **120/120** 行，编号 141…260 连续，
    「连接被断开 0 个」，移动 p95 **1064ms**，`InnoDB 死锁 +0 / 锁等待 +143`。
- **说明**：runner 上那一例没有直接复现（本机是同一类现象），但 `TypeError: terminated` 的来源
  已按 undici 的 keep-alive 语义定位；下一轮 CI 若不再红，才说明这条修对了。
- **上线后（2026-12-03，run #68 / `0e95d44`）**：`e2e` job **9m35s 全绿**——
  「跑全部 e2e」5m27s、「并发探针（20 并发）」**成功**、控件探针与静态体检都过；
  `two-instance` job **2m06s 全绿**。修完之后并发探针在 runner 上第一次不再红。

### 这一轮没做、但记在这里的

- **并发钉同一位的极端情形**仍可能留下并列排序位（见 BUG-175 的覆盖率补充）。要彻底消除得"每次移动重编号整列"
  （N 条 UPDATE），代价与收益（只影响同列内相对顺序）不成比例，先记着。
- **千万行 + 多进程**这两层没量：本轮只压单实例（连接池 10 条）。`Innodb_row_lock_waits` 在 40 并发下 +87，
  说明锁竞争已经量到了，但"跨实例同时写同一项目"还没有场景。
- 迁移 `V29` 的序列表按 `(project_id, prefix)` 存。项目改 key 之后是一段新前缀、从 1 开始——
  与升级前行为一致，但**老前缀的号不会迁到新前缀**，这是有意的（老编号要能对上历史）。
- 顺手量到一处**既有**欠账（不是这轮引入的）：`python tools/theme_literals.py --check` 在
  `frontend/src/styles/global.css` 报 **1 处**——`.el-tag--info` 那对写死的 `#64748b` / `#a8b3c7`
  （v2.22.5 为了把对比度从 2.8:1 抬到 4.3:1 手挑的一对）。它是"按主题给两个不同值"，换成
  `var(--text-secondary)` 大概率也能成立，但要重新量对比度；这轮没动它，先记下来。

---

## v2.22.13 — 工作流的两个缺口：终态写进数据、前提条件多两条（BUG-171~172）(2026-12-03)

#### 这一轮一览（BUG-171~172）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 171 | Medium | **改个列名就改了完成口径**：「是不是完成列」靠名字里有没有「完成/done/关闭/closed」猜，列名一改，完成数、完成率、趋势图、验收门禁全跟着变 | 新增 `board_columns.is_terminal` + 迁移 V28 回填（实测 2 个项目共 7 列：`已完成`=1，其余=0）；判定改成「有标记看标记，没标记才看名字」；e2e 新增 6 条检查点（`工作流守卫` **13/13 通过**） |
| 172 | Low | **AI 降级用例杀引导杀早了**：先杀引导、再等看板，看板引导在数据回来后自己长出来，遮罩盖住卡片 | 全量跑 `AI 降级 2/3`，报 `看板卡片点击失败（20000ms）`；Playwright 的完整错误里写着 `<svg class="driver-overlay"> subtree intercepts pointer events` |

**上一轮收尾写的下一步是「补工作流的两个缺口」**：前提条件只有「验收标准全勾完」这一条、
终态只能是名字里带「完成」的那一列。两条都动到了判定本身，所以合并成一轮做：

1. **前提条件**多了两条：`HAS_COMMENT`（至少一条评论）、`CHILDREN_DONE`（子工作项都完成）。
2. **多终态**：「已完成」与「已上线」可以并列，靠列上的标记区分，不再靠名字。

### BUG-171: 改个列名就改了完成口径 [Medium]

- **现象**：把看板列「已完成」改名成「已发布」，那条列上的工作项立刻**不再算完成**——
  项目完成数掉下来、速率图和累积流图的完成事件消失、`issue.status` 也还是 `DONE` 但看板不当它是终态列。
  反过来，随便新建一个叫「完成验证」的列，它一出生就是终态列，谁也没说过要这样。
- **根因**：终态是**猜**出来的。判定只有一处依据——列名匹配 `完成/done/关闭/closed`
  （`BoardColumnRules.isTerminalName`），`columnToStatus`、`columnToBugStatus`、趋势图的终态列集合
  全部套这一条规则。列名是自由文本，被当成了一条规则来用。
- **为什么以前"将就"了**：v2.22.0（BUG-121）发现设计器里那个「终态」复选框勾了不生效——
  因为看板根本不看那个字段。当时的修法是**把开关收掉、改成只读徽标**（不撒谎优先），
  但根因（判定没有数据来源）留在原地。这一轮补的是那笔账。
- **修法**：
  1. `board_columns.is_terminal TINYINT NULL`：`1`=终态、`0`=不是、`NULL`=老数据/没表态。
  2. 迁移 `V28__board_column_terminal.sql` 一次性回填：先按老规则把「名字里带完成类词」的写成 `1`，
     其余写 `0`——**保证升级当天口径不变**，之后改名字才不再影响判定。
  3. 判定收口到 `BoardColumnRules.isTerminal(column)`：显式标记优先，`NULL` 才退回列名。
     `BoardService.columnToStatus/columnToBugStatus`、`isTerminalColumn`、工作台趋势图全部改走它。
  4. 设计器和看板都能看到并修改这个标记：设计器节点卡片新增「终态（拖进来就算完成）」勾选框，
     保存时写回看板列（`syncTerminalFlags`）；看板列头对终态列显示「终态」小标。
  5. 读出自愈：`GET /workflow` 时按看板列的 `is_terminal` 回填节点（`overlayTerminalFlags`，一次批量查），
     避免「设计器说终态、看板说不是」变成两套事实。
- **多终态的统计口径（这轮定下来的）**：**所有终态列都算完成**，哪一列完成靠列名/列 id 区分
  （工作项详情、看板、报表都已经带上了列信息）。这样"完成率"是"进入任意终态的比例"，
  「已上线」不再需要被写成「已完成」才能进统计。
- **验证**：
  - 单测 `BoardColumnRulesTest`（5 条）钉住三条硬规矩：显式标记压过列名、显式否定也压过列名、没标记才看名字。
  - 单测 `WorkflowServiceTest` 新增 9 条：两条新前提条件的拦住/放行/没有子任务不拦/未知条件不拦，
    以及"勾了终态要写回列"、"节点没表态就别动列"。
  - e2e `工作流守卫` 新增 6 条（列自己标终态、拖进去就算完成、列改名不改口径、
    缺评论被拦且提示说清、写了评论就能过），**13/13 通过**。
  - 迁移在真实库上跑过一次：`schema` 里 7 列，`已完成`→1、其余→0，与升级前的口径一致。

### 功能：前提条件从 1 条变 3 条

原来只有「验收标准已全部勾完」。它解决的问题是"别在活没干完时就推走"，但真实流程里还有两种常见卡点：

| 前提条件 | 文案 | 不满足时的提示 | 「一条都没有」怎么办 |
|---|---|---|---|
| `ACCEPTANCE_DONE` | 验收标准已全部勾完 | 验收标准还有 N 项没勾完 | **不拦**（老任务没有验收标准） |
| `HAS_COMMENT` | 至少有一条评论 | 这一步要求工作项下至少有一条评论（现在一条都没有） | 拦（评论是硬条件） |
| `CHILDREN_DONE` | 子工作项全部完成 | 子工作项还有 N 个没完成（共 M 个） | **不拦**（没拆子任务的老任务不该被锁死） |

「未知前提条件不拦人」这条也留了单测：旧版本写下的配置名（比如将来改了枚举）不该在新版本里把人锁死，
只在日志里留一条。

### BUG-172: AI 降级用例杀引导杀早了 [Low]

- **现象**：全量跑里 `AI 降级` 只过 2/3，第三条报
  `看板卡片点击失败（20000ms）：locator.click: Timeout 20000ms exceeded`。单跑这套也复现。
- **根因**：这套用例是**唯一**不写 `localStorage.mimo_tour_state`、只靠 `killTour()` 的。
  它的顺序是 `goto(看板) → killTour() → waitBoardReady() → 点卡片`。
  而看板引导是**数据回来之后**才启动的（`maybeAutoStart` 先等 400ms 再 `startTour`），
  所以 `killTour()` 那 0.6 秒的"没看见遮罩"正好落在引导启动之前——它一返回，遮罩就长出来了。
  Playwright 的完整错误里写着真凶：`<svg class="driver-overlay driver-overlay-animated"> subtree intercepts pointer events`。
- **为什么这轮才红**：这套用例一直是"跟时序赛跑"的写法，页面渲染快慢一变（这轮看板列头多了一个徽标）
  就翻车。这不是新引入的缺陷，是**一直在那的竞态**被这轮的时间差掀开了。
- **修法**（用例侧，与其余 15 套对齐）：
  1. `context.addInitScript` 里把三个主题的引导都写成 `done`——确定，不赛跑。
  2. 顺序改成 `goto → waitBoardReady() → killTour()`：先等看板画出来，再确认引导不在。
- **验证**：单跑 `AI 降级` **3/3 通过**（修前 2/3），随后全量重跑 **15/15 套、153/153 检查点、探针 3/3 全绿**。

### 这一轮没做、但记在这里的

- 看板列的「终态」目前只能在**工作流设计器**里改（勾节点上的开关），看板上只有只读小标。
  看板自己的"列设置"入口本来就没有（`POST/PUT /board/column` 前端从没调过），补一个入口是下一轮的事。
- 多终态的"哪一列"目前只到列名/列 id 粒度，还没有"上线阶段"这类语义维度（比如发布批次）。

---

## v2.22.12 — 同一行被取了两次：带参数的诊断 + 按 id 的请求级行缓存（BUG-169~170）(2026-12-03)

#### 这一轮一览（BUG-169~170）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 169 | Low | **同一行在一个请求里被取了两次**：Controller 为了鉴权取一次，Service 组装返回体又取一次 | 带参数量出 4 个接口各有 1~2 组完全相同的 `WHERE id=?`；新增按 id 的请求级行缓存后 **迭代概览 8→6、燃尽图 7→6、工作项详情 8→7、速率图 7→6、累积流图 6→5、我的工作台 20→19**，**重复组全部归零** |
| 170 | Low | **用例不检查前置接口的返回码**：邀请静默失败，症状跑到 20 秒后变成「看板空白」 | 全量跑里 `工作流守卫` 红了一次：`看板列 20000ms 内没出现`，页面只到面包屑。真因是`/teams/invite` 没成功（后端日志里有两条 403「无权访问该项目」），而用例当时没看它的返回码 |

**上一轮收尾写的下一步是「先让诊断脚本带上参数，确认 `/workbench/my` 里那三对 `WHERE id=?`
是不是同一行」。这轮照做了——结果推翻了一半假设**：

- `issues WHERE id=?` 与 `users WHERE id=?` 那两对**不是重复**：一条是工作项本身，一条是被指派人；
  只有 `projects WHERE id=24` 是真重复（待审批与待验收两个 VO 各查了一次同一个项目名）。
- 顺手把「重复」量到别的接口上，才看清真正普遍的形状：**Controller 的鉴权先取一次、Service 再取一次**。

| 接口 | 修前 | 修后 | 重复的是什么 |
|---|---|---|---|
| 迭代概览 `/sprints/{id}/stats` | 8 | **6** | `projects WHERE id=217` ×2、`sprints WHERE id=262` ×2 |
| 燃尽图 `/sprints/{id}/burndown` | 7 | **6** | 同一项目取两次 |
| 工作项详情 `/issues/{id}` | 8 | **7** | `issues WHERE id=4467` ×2 |
| 速率图 `/analytics/project/{id}/velocity` | 7 | **6** | `projects WHERE id=217` ×2 |
| 累积流图 `/analytics/project/{id}/cfd` | 6 | **5** | 同一项目取两次 |
| 我的工作台 `/workbench/my` | 20 | **19** | `projects WHERE id=24` ×2（两个 pending VO） |

（表里是 `query-probe` 的 `Com_select` 差值；`sql-trace2.mjs` 数的是后端日志里的语句条数，
同一请求下比探针少 1 条——那是 MySQL 连接的会话语句，一直如此。下文的"现象"里用的是日志条数。）

**分组**：相同项 = BUG-169（同一行取两次）｜ 工具类 = 诊断脚本第二版（带参数，仓库外）｜
被推翻的假设 = 见结尾「这一轮改掉的判断」。

### BUG-169: 同一行在一个请求里被取了两次 [Low]

- **现象**：`/sprints/{id}/stats` 一次请求 7 条 SQL，其中 `SELECT … FROM projects WHERE id=217 AND deleted=0`
  出现 **2 次**、`SELECT … FROM sprints WHERE id=262` 也 **2 次**；`/issues/{id}` 的
  `issues WHERE id=4467` 2 次；`/analytics/…/velocity` 与 `/cfd` 的同一项目各 2 次。
  形状完全一致：**先鉴权（Controller 私有 `assertXxx`）、再组装（Service）**，两处都直接
  `mapper.selectById(id)`，谁也不知道对方刚查过。
- **根因**：项目/迭代/工作项的"按 id 取一行"散在 Controller 与 Service 里各写一遍，没有共享的地方。
  这类重复**不是 N+1**（问的是一行，不是 N 个），`IN` 批量压不掉；也不是上一轮的权限缓存
  （那是"谁能做什么"，这是"这行是什么"），两个命名空间该分开。
- **修复**：新增 `com.mimo.support.RowCaches`——按 id 的项目/迭代/工作项读缓存，挂在
  `RequestScopedCache` 的 `row` 命名空间上（请求结束即失效；**没有请求上下文就不缓存**），
  把四处"鉴权取一次 + 组装再取一次"的两端都改成走它：
  `ProjectAccessService`（`requireProject`/`requireIssue`/`canAccessProject`/`canManageProject`）、
  `SprintController` 的两个 `assertXxx`、`IssueController.assertProjectMember`、
  `DeliveryAnalyticsController`、`IssueService.getById`、`SprintService.getSprintStats`、
  `WorkbenchService.projectName`、待审批/待验收两个 VO 的项目名解析。
- **失效点（这条最容易漏）**：写到项目/迭代/工作项就必须 `RowCaches.invalidateAll()`——
  Controller 先取一次做鉴权、Service 改完，如果还有人从缓存里读，拿到的就是改之前那一份。
  在 8 个服务类的 **30 处**写语句后面各加了一行（`ProjectService` / `SprintService` / `IssueService` /
  `BoardService` / `SprintPlanningService` / `IssueClaimService` / `IssueReviewService` / `DemoDataService`）。
  粒度是整个命名空间：**宁可我多清一次，也不要漏一行**。
- **数字**：六个接口共少打 **7 条**查询（见上表），量过的 5 个接口里**重复组全部归零**。
- **守住它**：`RowCachesTest` 7 条——同 id 只查一次 / 换 id 不串 / 迭代与工作项同理 /
  **查不到也记住**（null 是答案）/ **写入清过必须重查**（`before → invalidate → after` 两行数据）/
  无请求上下文每次都查 / **null id 不查库**。

### BUG-170: 用例不检查前置接口的返回码，真因被拖成一句超时 [Low]

- **现象**：全量 `run-all` 里 `工作流守卫` 红了一次（本地！不是 CI）：`6/7`，
  `FAIL 责任人拦住非责任人 — Error: 看板列 20000ms 内没出现 … ｜ url=/projects/1/board
  页面="Mimo 工作台 / 项目 / 看板 Mimo 演示项目 搜索… e2e-wfowner984625"`。
  页面已经渲染出来了（面包屑、搜索框、用户名都在），**就是没有看板列**；同一套用例单独跑 **8/8**。
- **真因**：这一段要先造一个"团队里但没有管理权限"的账号（注册 → 搜索 → 邀请进团队），
  三步都是裸 `await api(...)`，**返回码没看**。后端日志里那两条
  `业务异常: code=403, message=无权访问该项目` 就是这名账号在看板接口上被拒——
  也就是说邀请那一步没成功，后面必然表现为"看板空白"。而用例只会说"20 秒没等到列"。
- **为什么值得记**：这跟 BUG-168 是**同一类**问题的两面——一个是"等的时间不够"，一个是
  "前提没成立却报成等待超时"。CI 的 run #50 / #57 也红在同一句超时上，当时只能猜；
  这回本机复现并拿到现场，才看清要先怀疑**前置接口**。
- **修复**：把这一段的前置三步改成"每步都看返回码，错了立刻带着返回体报错"：
  注册失败 → `注册待验证账号失败：{…}`；搜不到 → `刚注册的账号在搜索里找不到：{…}`；
  邀请失败 → `把账号加进团队失败（后面会表现为看板空白）：{…}`。
  这样下次同样的失败会在**第 1 秒**说出真因，而不是第 20 秒。
- **顺手保留的证据**：BUG-168 加的 `waitBoard` / `ctxNote` 正好把"页面渲染了但没有列"这个
  现场打了出来——没有它，这次又是只有一句超时。

**这一轮改掉的判断（都记着，免得下次又猜）**：

- **「三对 `WHERE id=?` 都是重复」是错的**：`issues WHERE id=?` 与 `users WHERE id=?` 那两对是
  **不同的行**（工作项 vs 指派人）。上一轮的猜测之所以写进计划书，是因为当时的 `sql-trace.mjs`
  只按语句形状分组——**形状相同 ≠ 同一行**，这正是这轮把脚本升级成带参数的原因。
- **`/workbench/team` 18 条没再降**：它里面没有"同一行取两次"，18 条是 13 次批量查询 + 5 次权限判定。
  再降要走合并查询那条路（计划书第 2 优先项），不是缓存能解决的。
- **行缓存的收益本来就小**（每个接口 1~2 条），但它消掉的是"重复劳动"这种**会随调用点增加而变多**的
  东西；而且它让 `/issues/{id}` 这类高频接口的 Controller 与 Service 共享同一次读取，
  后面再加鉴权也不会又变成 3 次。

**CI**：run **#60**（`df4a828`）**9 分 51 秒全绿**——后端 262 项、e2e 15 套 148 检查点 + 3 探针、
控件探针四项全 0、静态体检、性能探针、双实例 job 全过。接在 #58、#59 之后**连续第三次全绿**。
本轮改动全在后端读路径上（行缓存 + 30 处失效），CI 的写链路用例（拖拽、流转、审批、认领）
一次没红，说明"写完就清"这 30 行没漏。

---

## v2.22.11 — 权限判定改成「一次请求只问一次」（BUG-166~168）(2026-12-03)

#### 这一轮一览（BUG-166~168）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 166 | Low | **同一批人的超级管理员身份被每个权限码各查一次**：`usersWithPermissionInScope` 每个团队都重跑一遍批量判定 | `/workbench/team` 上 `user_roles … WHERE r.code=?` **3 条**、`role_permissions … WHERE p.code=?` **5 条**，其中**完全重复的 2 条** |
| 168 | Low | **用例等元素的 20 秒预算撞上 Vite 按需编译**：CI 只预热了入口模块 | run #57（`ea80040`）红在 `越界拖拽被拦 — locator.waitFor: Timeout 20000ms exceeded.`，注解里连「哪个选择器等不到」都没有；同一次提交本机 8/8、上一轮 #56 也全绿 |
| 167 | Medium | **权限判定没有请求边界**：同一个「这人是不是管理员」在一个请求里被问多遍，每次 1~6 条 SQL | 一次 `/workbench/team` 里 `isSystemAdmin` 被问 2 遍、批量判定被问 2 遍；新增 `RequestScopedCache` 后 **22 → 19**、`/workbench/my` **21 → 20** |

**这一轮用的还是上一轮那支尺子**（`e2e/query-probe.mjs`），但在压测数据上多了两步：
先 `node C:\...\sql-trace.mjs /workbench/team`（仓库外的临时脚本，见下）把「一个请求的 SQL 清单」
按语句形状分组，看清**哪几句是同一件事被问了多次**，再决定缓存什么。

| 接口 | 修前 | 修后 | 说明 |
|---|---|---|---|
| 全员任务流（分页 8 人） | 22 | **19** | 权限相关的 8 条里 3 条是重复问 |
| 我的工作台 | 21 | **20** | 少的那条是 `users WHERE id=?`（旧字段判定被复用） |
| 累积流图（CFD） | 6 | 6 | 上一轮已收口 |
| 其余 23 个接口 | — | 不变 | 每个请求只问一两次，缓存命中不了第二次 |

**分组**：真重复 = 166（同一批人、不同权限码）｜ 缺基础设施 = 167（没有请求级缓存）｜
判据/工具类改动 = 见末尾（`sql-trace` 只在仓库外，临时诊断用）。

> 上一轮收尾写的下一步是「权限判定要能『一次请求只问一次』，做法是请求级缓存」。
> 真做起来发现要分成两半：**一半是把重复的问句合并**（166，纯浪费），
> **另一半才是缓存**（167）。只做缓存的话，166 那两条重复查询也只会被缓存成「查了两次、命中的是同一份答案」。

### BUG-166: 同一批人的超级管理员身份被每个权限码各查一次 [Low]

- **现象**：`/workbench/team` 的 SQL 清单里，`select … from user_roles ur JOIN roles r ON r.id = ur.role_id
  WHERE r.code = ? AND ur.user_id IN (…100 多个 id…)` 出现 **3 次**，`… JOIN permissions p … WHERE p.code = ?`
  出现 **5 次**。同一个批次（同一批成员）、同一时刻，问的却是同一件事的不同措辞。
- **根因**两处：
  1. `usersWithPermission(userIds, code)` 内部固定追加一条「谁有 SUPER_ADMIN 角色」的查询，而这跟
     **问的是哪个权限码无关**——`filterTeamAdmins` 先问 `role.manage`、再问 `team.manage`，
     同一批人的超级管理员身份就被查了两遍。
  2. `usersWithPermissionInScope` 里每个团队都 `new HashSet<>(usersWithPermission(...))` 重算一遍，
     N 个团队 = 2N 条完全重复的查询（上一轮记的「4 + 2×团队」里那个 `2×` 就是这么来的）。
- **修复**：把「超级管理员身份」从 `usersWithPermission` 里拆出来，单独按**这批人**缓存
  （`superAdminIds(userIds)`，键与权限码无关）；`usersWithPermission(ids, code)` 的结果本身也按
  `(code, 排序后的 ids)` 缓存——于是第二个团队拿的是同一份答案，`2×` 直接消失。
- **数字**：`/workbench/team` 里权限相关的查询 **8 → 5**（`role_permissions` 5→4、`user_roles` 3→1）。

### BUG-167: 权限判定没有请求边界，同一个问题在一个请求里被问多遍 [Medium]

- **现象**：`/workbench/team` 一次请求里，`isSystemAdmin(operator)` 被问 2 遍（页面范围判定 + 成员标记），
  `filterTeamAdmins` 也被算了两遍（一次给"能不能看团队设置"、一次给成员徽标）。
  `/workbench/my` 里同理：`users WHERE id=?` 出现 3 次，其中一次就是旧字段管理员判定。
  每次判定 1~6 条 SQL（旧字段 1 条；RBAC 角色 + 权限 2 条）。
- **根因**：`AccessControlService` / `RoleService` 的判定是**纯函数式**写法——每次都真去查库，
  没有任何"这个请求里已经问过了"的记忆。这不是 N+1（问的是同一件事，不是一件事问 N 个不同对象），
  用 `IN` 批量也压不掉。
- **修复**：新增 `com.mimo.support.RequestScopedCache`——挂在当前请求的 attributes 上，
  提供 `get(namespace, key, loader)` / `invalidate(namespace)`：
  - **请求结束即失效**（容器丢弃 attributes），不跨请求、不跨用户；
  - **没有请求上下文时不缓存**（定时任务 / WebSocket 推送 / 单元测试）：宁可多查一条，
    也不要在无请求线程里持有一份可能过期的判定；
  - 缓存 **null 也要记住**（"查不到"也是一种答案，否则会一直重问）；
  - 键一律带"输入全貌"（用户 id + 权限码 + 作用域 + 排序后的 id 集合），**写入路径主动失效**。
  接进去的五处：`AccessControlService.isSystemAdmin/isTeamAdmin/resolveAdminScope/filterTeamAdmins`、
  `RoleService.hasPermission/usersWithPermission/usersWithPermissionInScope`。
- **失效点**（写权限的地方必须立刻清缓存，否则"同一个请求里先改后判"会读到旧答案）：
  `RoleService.assignRole/revokeRole/saveRole/deleteRole`（RBAC 侧）、
  `TeamService` 建团队/加成员/改成员角色/转让群主 4 处、`UserLevelService` 自动升管理员 1 处（旧字段侧）。
- **数字**：`/workbench/team` **22 → 19**、`/workbench/my` **21 → 20**；
  单点重复的判定（同一请求里问 3 次的场景）从 3 次查询降到 1 次。
- **守住它**：`AccessControlServiceTest` 加 5 条、`RoleServiceTest` 加 3 条，钉三件事——
  ① 同一请求内只问一次库（`verify(userMapper, times(1))`）；
  ② **换个用户就是另一个问题**（答案不能串，这是这种缓存最危险的失效方式）；
  ③ **没有请求上下文时每次都查**（`times(3)`）——外加"null 也要缓存""改权限后缓存失效"。

### BUG-168: 用例的 20 秒预算撞上 Vite 的按需编译（run #57）[Low]

- **现象**：`run #57`（`ea80040`，本轮）红在 `工作流守卫`：`FAIL 越界拖拽被拦 — locator.waitFor:
  Timeout 20000ms exceeded.`。这句是套在整段外面的兜底 `catch`，所以连"等的是哪个选择器"都没说。
  同一份提交本机 `workflow-guard` **8/8**、上一轮 `#56` 的同一套也全绿；`#50`（`2112961`，只改文档）
  红的是同一套里的 `责任人拦住非责任人`，注解里同样是**一句光秃秃的超时**。
- **查下去看到的东西**：CI 的「预热前端编译」只 `curl /src/main.ts` —— **只编译了入口**。
  Vite 是**按路由按需编译**的：看板、设计器、分析这些懒加载页面，第一次被访问时才把整片依赖图编出来。
  本机量了一遍（清掉 `frontend/node_modules/.vite` 重启，`node e2e/warm-frontend.mjs`）：

  | 首次编译 | 本机（冷缓存） | 说明 |
  |---|---|---|
  | 登录页 + 入口 | **9.7s** | 之后每个路由 0.4～1.9s |
  | `/projects/1/board` | **1.85s** | 最贵的路由，ECharts/拖拽那一整片 |
  | 10 个路由合计 | **7.4s** | 热缓存后 6.9s（差异全在第一次） |

  runner 是 2 核共享机，普遍比本机慢 4～10 倍：`9.7s × 5 ≈ 48s`。用例给"等某元素出现"的预算是
  **20 秒**（`locator.waitFor` 的固定值），于是**同一份代码在一台忙着的 runner 上就会红**。
  这就是 #50 / #57 那两句超时的形状——同一套用例、同一个 runner 池、同一句报错。
- **修复（两件，都不宣称"治好了"）**：
  1. **预热所有用例会去的路由**：新增 `e2e/warm-frontend.mjs`（登录一次 → 逐个访问 10 个路由 →
     打印每个的首帧耗时），CI 里放在「安装 Playwright」之后、「跑全部 e2e」之前，
     `continue-on-error: true`（预热失败不该让整轮变红，该红的事由用例去红）。
     干净的名字留给原来那步：「预热前端编译（入口）」+「预热前端编译（各路由）」。
  2. **失败现场不再只剩一句超时**：`workflow-guard.mjs` 补了 `oneLine()`（把多行异常压成一行，
     否则 CI 的逐行 `grep` 只留第一行）与 `ctxNote(page)`（当时的 URL、页面上的字、已经弹出的提示条），
     并把四处在等看板列的裸 `waitFor` 换成 `waitBoard(page)`——超时了会说"等的是 `.board__column`，
     20 秒没出现，当时停在 `/projects/1/board`，页面上写着……"。
- **为什么不说"已修好"**：没能在本机复现那 20 秒超时（本机冷缓存 1.85s）。按项目一直的规矩——
  **没复现就不算修好**；这次做的是"把概率降下去 + 下次红了能看清"，并把量到的数字留在上面。
- **守住它**：`workflow-guard` 本机 8/8（改完立刻跑了一遍，确认 `oneLine/ctxNote/waitBoard` 三个
  新函数在四条分支里都能用）；`warm-frontend.mjs` 自身容错（任何一步失败只打印、exit 0）。

**这一轮没修的、以及为什么**：

- **`/workbench/team` 剩下 19 条的地板**：18 条里 5 条是权限（`role.manage` 全局、`team.manage` 全局、
  `team.manage` × 2 个团队、超级管理员身份），其余 13 条各是一次批量查询（团队/成员/项目/工作项/
  迭代/看板列/两条活动日志聚合）。再往下要合并的是"同一张表同一批人 × 多个权限码/多个团队"——
  得给 `PermissionMapper` 加 `code IN (…)` / `scope_id IN (…)` 的合并查询。收益是每多一个团队省 1 条，
  本项目当前最多 2 个团队，先不为此加自定义 SQL（计划书里立了条目）。
- **`/workbench/my` 的 20 条**：`issues WHERE id=?` 2 条、`projects WHERE id=?` 2 条、`users WHERE id=?` 2 条——
  看着像"同一行取两次"，但按语句形状分组**看不出 id 是否相同**，得逐句带上参数才能定。
  这件事（同一请求内同一行只取一次）留给下一轮：它需要在服务层做"读穿透缓存"，风险比权限判定大
  （工作项是会被改的对象），要么按 id 缓存并在更新处失效，要么先把调用点合并。
- **`sql-trace.mjs` 没进仓库**：它是诊断用的临时脚本（读后端日志里 `==> Preparing:` 行，
  按语句形状分组），依赖本机日志路径，属于"机器专属"，按项目规矩留在仓库外。
- **CI**：`run #57`（`ea80040`）**红**——`工作流守卫` 的 `越界拖拽被拦` 超时（见 BUG-168）。
  同一提交本机 `run-all` **15/15 套 148/148 检查点 + 3 探针全绿**（`authz` 25/25、`admin-flow` 26/26，
  权限相关面没有回归），后端 `mvn test` **255 项全绿**，`probe-ui --gate` 四项全 0。
  所以这次红不是本轮权限改动的功能问题，而是**用例的时间预算**问题；诊断已经补上（`oneLine`/`ctxNote`/
  `waitBoard`），预热也扩到全部路由。
  随后 **`run #58`（`0d21df4`）12m20s 全绿**——同一份用例、同一个 runner 池，加了逐路由预热后一次过；
  日志里 `预热完成：10 个路由，合计 …` 那行就是它的作用面。
  **这一节到此为止**：再出现同类超时，按 BUG-168 处理（先看注解里的 `url=… 页面="…" 提示="…"`），
  不再为「把 run 号写进文档」追一轮新提交。

---

## v2.22.10 — 一个请求到底查了几次库：三个 N+1 量出来再修掉（BUG-163~165）(2026-12-02)

#### 这一轮一览（BUG-163~165）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 163 | Medium | **项目列表是 N+1**：`toVO` 每个项目各查一次用户、一次团队 | 7 个项目 = **14 条** `SELECT … WHERE id=?`；`/projects/my` **17 次查询/请求**、`/projects/team/{id}` 13 → 批量后各 **5** |
| 164 | Low | 趋势图的「终态列名」按项目逐个查 | `/workbench/team` 7 个项目 = 7 条 `board_columns`，一条 `project_id IN (…)` 就够：**28 → 22** |
| 165 | Medium | **读接口在写库**：累积流图每次请求都重算今天那张快照 | 一次 `/analytics/{id}/cfd` = 4 条 INSERT + 1 条 DELETE + 把该项目**全部**工作项搬进内存；**17 → 6** |

**这一轮的尺子是新写的一支**：`e2e/query-probe.mjs` —— 用 `SHOW GLOBAL STATUS` 的
`Com_select/insert/update/delete` 前后差值，量「一个请求到底查了几次库」。在压测数据上
（100 用户 / 5 项目 / 500 工作项 / 5000 日志，管理员可见 7 个项目）跑 26 个接口：

| 接口 | 修前 | 修后 |
|---|---|---|
| 我的工作台 | 33 | **21** |
| 全员任务流（分页 8 人） | 28 | **22** |
| 累积流图（CFD） | 17 | **6** |
| 项目列表（我参与的） | 17 | **5** |
| 项目列表（团队） | 13 | **5** |

**分组**：真 N+1 = 163、164 ｜ 读路径偷偷写 = 165 ｜ 尺子第一版自己撒谎 = 见末尾（判据把「正常的一次性查询」也喊成 N+1，改判据不记编号）。

> 上一轮收尾时留下的下一步写的是「继续扫『循环里查库』，`WorkbenchService` 之外还有若干 `for (…) mapper.select*`」。
> 这轮没有照着 grep 结果逐个怀疑，而是先把「几次库」量成数字——**一量才发现最贵的三处里有两处不在循环里**，
> 而在 `stream().map(this::toVO)` 和一函数一名里（`ensureTodaySnapshot`）。

### BUG-163: 项目列表每个项目各查一次用户和团队 [Medium]

- **现象**：`e2e/query-probe.mjs` 在压测数据上量到 `/projects/my` **17 次查询/请求**、
  `/projects/team/{id}` **13 次**，而这两个接口只是「列项目」。切换数据量立刻露馅：
  演示库（2 个项目）时是 7 次，压测数据（7 个项目）时 17 次——**多出来的正好是每个项目 2 条**。
- **根因**：`ProjectService.toVO` 里 `userMapper.selectById(ownerId)` + `teamMapper.selectById(teamId)`，
  两个列表接口都是 `stream().map(this::toVO)`。项目越多，单行查询越多；前端列表页一刷新就是 N 组往返。
- **修复**：新增 `toVOs(List<Project>)`，把 `ownerId`/`teamId` 去重后各做一次 `selectBatchIds` 再拼 VO；
  单个项目的 `toVO` 转调它（行为不变，仍是 2 条）。`listByTeam` / `listByUser` 改用批量版。
- **数字**：`/projects/my` **17 → 5**、`/projects/team/{id}` **13 → 5**、`/workbench/my` **33 → 21**
  （工作台的项目卡片走同一条映射）。
- **守住它**：新增 `ProjectServiceTest`（2 条）——钉的是**查询次数**：
  `verify(userMapper, times(1)).selectBatchIds(any())` + `verify(userMapper, never()).selectById(any())`，
  3 个项目 / 2 个负责人 / 2 个团队的情况下列表照常拼出名字。

### BUG-164: 趋势图的终态列名按项目逐个查 [Low]

- **现象**：`/workbench/team` 量到 28 次查询，其中 `select … from board_columns WHERE (project_id = ?)` **7 条**。
- **根因**：`buildTrend` 里 `for (Long projectId : projectIds) terminalNames.addAll(terminalColumnsOf(projectId, cache))`，
  缓存只保证「同一个项目不重复查」，跨项目仍是一次一条。
- **修复**：一条 `board_columns WHERE project_id IN (…)` 取回这几个项目的列，在内存里按 `project_id` 分组，
  终态判定仍交给 `BoardColumnRules`（判定只在一处，SQL 不参与判定）。逐项目的私有方法随之删掉，
  原因写在替换处的注释里。
- **数字**：`/workbench/team` **28 → 22**（剩下的 8 条是权限判定，见下）。

### BUG-165: 累积流图每次读都重算今天那张快照，读接口在写库 [Medium]

- **现象**：`/analytics/{id}/cfd` 量到 17 次查询，逐条抓出来是：`select issues（整项目）`、
  `select issue_reviews`、`DELETE delivery_daily_snapshots WHERE project_id=? AND snapshot_date=?`、
  **4 条 INSERT**（四种状态各一行）。一个只读接口，每刷一次页面就删了重写今天的快照。
- **根因**：`getCfd` 无条件调 `refreshTodaySnapshot(projectId)`。而快照本来就是**事件驱动**的——
  看板移动、验收提交/通过、迭代规划三处都会主动刷新（`BoardService` / `IssueReviewService` / `SprintPlanningService`）。
  读路径再算一遍纯属重复劳动，成本还跟项目规模成正比（要把该项目全部工作项搬进 JVM）。
- **修复**：新增 `ensureTodaySnapshot`，只在「今天这张快照还不存在」时补算（新项目、跨天）。
  判断成本 = 1 条按 `(project_id, snapshot_date)` 命中索引的 `EXISTS`。
- **数字**：`/analytics/{id}/cfd` **17 → 6**，且不再产生 INSERT/DELETE。
- **守住它**：`DeliveryAnalyticsServiceTest` 加 2 条——「今天已有快照时不该删/插/搬全量工作项」
  （`verify(never()).delete/insert`、`verify(issueMapper, never()).selectList`）、
  「真的缺快照时仍旧补：1 次 DELETE + 4 条 INSERT」。

**这一轮没修的、以及为什么**：

- **权限判定（`filterTeamAdmins`）固定 4 + 2×团队 条查询**，是 `/workbench/team` 剩下 22 次里最大的一块。
  要压下去得做**请求级缓存**（一次请求内同一 `(用户, 权限码)` 只查一次）。这是跨接口的公共改造，
  顺手改会把权限口径的风险面放大——留给下一轮，先在计划书里立条目。
- **`/workbench/my` 的 21 次**：除了 3 条 `users WHERE id=?`、2 条 `issues WHERE id=?` 属于同一请求内
  重复取同一行，其余是各不相同的单条查询（工作项、迭代、待验收、变更申请、工时、通知），不是 N+1。
- **CI**：`run #53`（`5d985c9`）**12m01s 全绿**；`run #52`（`390af0f`）11m56s 全绿。
  但 `run #54`（`a75e523`，**只改文档**）红了：`失败项：AI 降级`、`▶ AI 降级… 失败 2/3（29s）`、
  `  FAIL  3.润色失败不改写正文 — TimeoutError: page.waitForSelector: Timeout 20000ms exceeded.`
  —— 丢的是 `waitBoardReady()` 那句 `.issue-card-wrapper` 20 秒。同一份代码本地连跑 3 次全过、
  `#53` 的 e2e 也全过，所以**不是这轮改动**；但根因取不到：Playwright 的异常是多行的，
  日志里 `grep` 只拿到第一行，`｜ url=… 页面="…"` 那段现场正好被切掉。已把失败详情压成一行
  （`oneLine()`），带 URL 与页面文本——**下次再红能看见真相**。远端如此，本地复现不出。
  随后 `run #55`（`4a21e67`）**11m29s 全绿**，同一份 e2e 用例、同一个 runner 池。
  **这一节到此为止**：只改文档的推送若再红，按上面这条 flake 结论处理（先看注解里的
  `｜ url=… 页面="…"`），不再为「把 run 号写进文档」追一轮新提交。
- **尺子第一版判据自己撒谎**：最初把 ≥5 一律标成「⚠ 疑似 N+1」，结果 `工作流配置 5`、`评论列表 5`
  这种「鉴权 + 主查询 + 关联」的正常接口也被喊成 N+1。改成按量出来的分布定档
  （≤5 正常 / 6~9 偏多 / ≥10 要解释），并把「为什么是这个阈值」写进脚本头部。
  属于工具进主干前自己改掉，按既往口径只记段落、不单列编号。

---

## v2.22.9 — 写路径：一条写记了两条日志，一个索引纯交税（BUG-150~162）(2026-12-01)

#### 这一轮一览（BUG-150~162）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 150 | Medium | **一次写落两条活动日志**：`@AuditLog` 切面记一条，服务层 `new ActivityLog()` 再记一条 | 新建/更新/删除工作项、更新/删除项目各 ×2；日志表每条都要维护索引 |
| 151 | Medium | 切面里 `targetId` 填的是**父对象**的 id | ISSUE 记 projectId（151）、PROJECT 记 teamId（1）、COMMENT 记 issueId、APPROVAL 记 teamId → 按对象查「历史动态」全查不到 |
| 152 | Low | `request_id` 每行各自随机 UUID | 审计页「串联同请求」串的是空气；MOVE 干脆没填（NULL） |
| 153 | Low | `activity_logs.idx_project` 纯交税 | 影子表 2 万行插入：6 索引 **1267.6ms** vs 5 索引 **1126.3ms**（-11%）；读侧 6 条查询零损失 |
| 154 | Low | 迁移收尾说"全部迁移完成"，而 V2 每次启动都失败两条语句 | V2 用的是 MariaDB 语法 `ADD COLUMN IF NOT EXISTS`，MySQL 8 不认；本轮日志里它 `failed=2`，收尾照样写"全部迁移完成: 26 个脚本" |
| 155 | Low | 写探针的时间窗用了 UTC | 机器在 +8 区，窗口等于往前挪 8 小时：显示"本轮 629 条"，同口径换成北京时间后是 **80** 条 |
| 156 | Low | 写探针的"删除"是逻辑删除，残骸把下一轮读数带偏 | 跑完 3 轮 issues 619→**689** 行，读探针「全员任务流」85ms→**140ms**，差点被当成"删索引把读搞慢了" |
| 157 | Low | 引导出现的时机晚于"杀引导"，遮罩挡住看板卡片 | CI 只给一句 locator.click: Timeout 30000ms exceeded.（用例里有两处 click）；本地取证 elementFromPoint(卡片中心) 命中遮罩的 <path> |
| 158 | Low | 写探针漏了验收那两条；写放大按 action 汇总，评论和新建撞在同一个 `CREATE` 上 | 第一版查 `action=COMMENT` 得 **0 条**，差点写成"评论不写日志"；按 `(action, targetType)` 分项后每步 **1.00**、记工时 **0** |
| 159 | Medium | `idx_target`/`idx_user` 没带 `created_at`：用它排序要回表 + filesort，`idx_user` 干脆被优化器放弃 | 100 万行：「历史动态」**248ms**（冷 1171ms）、「按操作人筛」**211ms** → V27 覆盖索引 **0.058 / 0.025ms** |
| 160 | Low | e2e「筛「空闲」」只在"全队不到 30 人"时成立：`pageSize=30` 却断言筛出总数 === 本页人数 | 灌 100 人压测数据后立刻红（筛出 34 人 / 本页 30 人）；功能是对的，是检查点写死了数据量 |
| 161 | Low | 「新建 Sprint」在 Vite **冷启动**首次编译该路由时会点空：日期灌进还没挂上的输入框 → 什么都不发 | 搬完仓库第一次跑全量 e2e 就红：`POST /sprints=null 弹窗还开着=true 校验提示=无`；预热后 6/6、清缓存后冷启动又 6/6（共 4 次通过），改成"填完回读 + 只重试一次 + 失败时打出输入框里到底有什么" |

| 162 | Low | 清理脚本从来不管**迭代**：`core-flows` 每跑一次新建一个 `E2E迭代<随机>`，越跑越多 | 搬完仓库顺手一数：演示项目 **56 个迭代，52 个是 e2e 造的**；迭代页首屏全画出来、概览类用例取 `sprints[0]` 随时取到空测试迭代。补 §9 + 结果表加 `leftover_e2e_sprints`（数字表原来只数 issue/project），清完 56 → **4 个真迭代** |

**分组**：写路径的真成本 = 150 ｜ 审计字段说假话 = 151、152 ｜ 索引只留该留的 = 153、159（一个删、一个换）｜ 尺子自己撒谎 = 154、155、156、158、162 ｜ 尺子跑不稳 / 尺子写死数据量 = 157、160、161｜ 归档不归档 = 量出来的结论，不是 bug（见本节末尾）。

> 用户只说了两个字：「写」。上一轮收尾时留下的下一步就是"把写路径量一遍，看 `activity_logs` 的索引要不要收敛"。
> 结果这次不是"调优"，是**发现写路径有一半的日志是重复的**——量一件事之前，先得确认它是不是真的只干了一次。

### BUG-150: 一次写落两条活动日志 [Medium]

- **现象**：`POST /issues` 之后，`activity_logs` 里同一件事有两行：

  ```
  request_id=9518edb2…  action=CREATE  target_id=151   创建任务: PERF-W-…
  request_id=NULL       action=CREATE  target_id=2631  创建了任务 LOAD1-130: PERF-W-…
  ```

  一行来自 `IssueController` 上的 `@AuditLog` 切面，一行来自 `IssueService` 里的
  `activityLogMapper.insert(actLog)`。**两条都写，谁也不知道另一条存在。**
- **范围**：`IssueController` CREATE/UPDATE/DELETE、`ProjectController` UPDATE/DELETE —— 共 5 条路径
  每次写都双份（不是全站，别夸大）。
- **代价**：每条日志要维护索引；用户那边看到的是「历史动态」里两行几乎一样的东西。
- **修复**：新增 `service/ActivityLogService` 作为**唯一写入口**，切面和业务都走它；
  服务层本来就有 `target_id` 正确、描述更具体的那一条，所以把 5 个控制器上的注解去掉
  （不是删日志，是删重复那条）。
- **验证**：同一脚本跑「新建 + 改缺陷状态」，`GET /audit-logs/target?targetType=ISSUE&targetId=2693`
  返回 **3 条**（创建 1 + 缺陷状态 1 + 更新 1），改前同样的动作是 5 条（创建 2 + 缺陷状态 1 + 更新 2）。

### BUG-151: 切面的 `targetId` 填的是父对象 id [Medium]

- **现象**：`@AuditLog(targetType = "'ISSUE'", targetId = "#request.projectId")` ——
  类型说"这是工作项"，id 却是项目 id。同类还有：

  | 注解位置 | targetType | 原来填的 targetId | 实际含义 |
  |---|---|---|---|
  | `IssueController.create` | ISSUE | `#request.projectId` | 项目 id |
  | `ProjectController.create` | PROJECT | `#request.teamId` | 团队 id |
  | `CommentController.create` | COMMENT | `#request.issueId` | 工作项 id |
  | `ApprovalController.create` | APPROVAL | `#dto.teamId` | 团队 id |

- **为什么一直没人发现**：SpEL 解不出值只是填 null，解出"别的对象的 id"则完全静默——
  这一行看起来有值、能入库、能翻页，只是**按对象查永远查不到**。
- **修复**：新对象的 id 只有返回值里才有，所以统一改成 `#result.data.id`；
  `TeamController.create` 原来是干脆不填（NULL），这次一并补上。
- **验证**：手工建一个项目 / 一条评论 / 一个团队，然后按新 id 查 `/audit-logs/target` ——
  三个都命中 1 条（改前是 0 条）。

### BUG-152: `request_id` 每行随机，「串联同请求」串不起来 [Low]

- **现象**：切面里 `entity.setRequestId(UUID.randomUUID().toString())`——每一行一个新 UUID。
  审计页那个「按 requestId 筛选」的输入框于是只能查到"这一行自己"，`BoardService` 写的 MOVE 日志
  更是连 request_id 都没有（NULL）。
- **修复**：requestId 由 `ActivityLogService` 统一给：优先用请求头 `X-Request-Id`，
  否则**生成一次并挂在当前请求上**，同一个 HTTP 请求里的多条日志共用它。
- **验证**：改一次缺陷状态（一个请求写 UPDATE + BUG_STATUS 两条），两条的 requestId 相同
  （`5cfafeac…×2`）；改前是两条不相关的 UUID。

### BUG-153: `activity_logs.idx_project` 纯交税 [Low]

- **怎么量的**：`tools/bench-activity-index.sql` 用 `CREATE TABLE … LIKE activity_logs` 铺 4 张影子表，
  索引数不同、各插 **20000** 行，用 `TIMESTAMPDIFF(MICROSECOND, @t0, NOW(6))/1000` 计时：

  | 变体 | 索引数 | 插 2 万行 |
  |---|---|---|
  | A 全部 | 6 | **1267.6 ms** |
  | B 去掉 `idx_project` | 5 | **1126.3 ms**（-141 ms，-11%） |
  | C 再去掉 `idx_request_id` | 4 | 1010.5 ms（-257 ms） |
  | D 只留复合索引 | 1 | 711.9 ms |

  「省了就一定好」不能拍脑袋，所以 `tools/bench-activity-read.sql` 逐条对照读侧（EXPLAIN ANALYZE）：

  | 查询 | 有 idx_project | 没有 | 说明 |
  |---|---|---|---|
  | 审计页默认 `ORDER BY created_at DESC LIMIT 20` | 0.028 ms | 0.017 ms | 都走 `idx_created_at` |
  | 只按项目 `COUNT(*)`（4000 行） | 0.916 ms | 1.040 ms | 改走复合索引最左前缀 |
  | 只按项目 + 时间倒序第一页 | 0.114 ms | 0.075 ms | 都走 `idx_created_at` |
  | 工作台趋势（项目 + 动作 + 时间窗） | 3.32 ms | 2.98 ms | 都走覆盖索引 |
  | 工作台最近动态（项目 IN + 倒序 LIMIT 10） | 0.064 ms | 0.118 ms | 都走 `idx_created_at` |

- **结论**：`idx_project` 服务的每条查询都有替代（复合索引前缀 / `idx_created_at`），
  最差一条差 0.05 ms 量级；而每条日志省一棵 B+ 树是实打实的。→ `V26__activity_log_index_slim.sql` 删掉。
- **为什么没顺手删 `idx_request_id`**：它省得更多（再 116 ms），但那是「串联同请求」的唯一支撑，
  删了之后按 request_id 查会退化成全表扫（20000 行时 **0.007 ms → 6.17 ms**，并随行数线性变差）。
  功能在用，就不拿功能换写性能。

### BUG-154: 迁移收尾说"全部迁移完成"，而 V2 每次启动都在失败 [Low]

- **现象**：本轮启动日志里

  ```
  V2__issue_type_specialization.sql 语句统计: ok=0 skipped=0 failed=2
  …
  全部迁移完成: 26 个脚本
  ```

  原因是 V2 通篇用 MariaDB 方言 `ADD COLUMN IF NOT EXISTS` / `ADD INDEX IF NOT EXISTS`，MySQL 8 不认。
  它依赖的 5 个列其实早在 `V0__init.sql` 里就建好了（查 `information_schema.columns` 确认 5/5 存在），
  所以功能一直是好的，只是这个脚本从来没执行成功过。
- **为什么记一笔**：`MigrationRunner.summary()` 只看"脚本级异常"，看不见"语句级失败"，
  于是收尾那句话和 BUG-138 是同一个毛病——**它说的话和事实不一致**。
- **状态**：**已于 v2.22.19 修复**。两步一起做：
  1. V2 去掉 MariaDB 方言（`ADD COLUMN IF NOT EXISTS` → `ADD COLUMN`），列已存在时由 runner 的
     "duplicate ⇒ 跳过"分支接住（`V2 语句统计: ok=0 skipped=2 failed=0`）；
  2. `summary(total, scriptsFailed, statementsFailed)` 把**语句级失败**也算进收尾那句，
     且"全部迁移完成"只在两个计数都为 0 时出现——故意塞一条坏语句实测收尾变成
     「迁移结束但有 1 条语句失败（共 32 个脚本）——库可能不完整，别当成就绪」，就绪信号随之消失。
  单测 `MigrationRunnerSummaryTest` 覆盖"只有语句级失败""两档同时失败"两种形状。

### BUG-155: 写探针的时间窗用了 UTC [Low]

- **现象**：`new Date(Date.now() - 5000).toISOString()` → UTC 字符串，而库里 `created_at` 是本地时间。
  在中国机器上这等于把窗口往前挪 8 小时，"本轮新增 629 条日志"其实是"最近 8 小时 629 条"，
  算出来的"每次写 6.29 条"纯属幻觉。
- **修复**：按本地时间拼 `yyyy-MM-dd HH:mm:ss`。同口径重跑：100 次写 → **80 条**日志
  （20 次记工时本来就不写日志 + 20 次删除排在统计之后）。
- **顺手加的话**：指标旁边写清"多少算正常"（>2 值得查 / 1~2 正常 / <1 正常），
  否则下一个人看到 0.80 还得再猜一次。

### BUG-156: 写探针的"删除"是逻辑删除，残骸带偏下一轮读数 [Low]

- **现象**：跑完三轮写探针后 `issues` 从 619 行涨到 689 行（70 行软删的 `PERF-W-*` 还在），
  接着跑读探针，最慢的「全员任务流」从 85ms 变成 140ms、又变 155ms——
  差一点得出"删了一个索引把读搞慢了"的错误结论。
- **根因**：探针里 `DELETE /issues/{id}` 走的是业务删除（`deleted=1`），它测的是**接口**，
  但清场需要的是**物理删除**。两件事被混在一步里。
- **修复**：`tools/perf-cleanup-write.sql` 按 `PERF-W-` 前缀物理清（连带评论/工时/标签/评审/变更申请/附件/日志），
  并在探针头部写明"默认删除是逻辑删除，清场用这个脚本"。
  清完再跑读探针：619 行、85/137ms 量级，回到基线。

### BUG-157: 引导出现的时机晚于"杀引导"，遮罩挡住看板卡片 [Low]

- **现象**：run #37（**只改文档的提交**）红在 e2e，注解只有一句
  `FAIL 3.润色失败不改写正文 — TimeoutError: locator.click: Timeout 30000ms exceeded.`
  而这条用例里有**两处** `click`（点看板卡片、点润色按钮），看报告分不清是哪一处，
  更看不出当时页面上是什么。本地同一份代码连跑两轮（其中一轮专门重启后端做冷启动）全绿。
- **根因**（本地复现 + 现场取证）：新手引导由路由触发，出现时间不确定。用例里原来的写法是
  "等 2.5 秒 → 杀一次引导"，引导若在 2.5 秒**之后**才出现（CI runner 更慢），那一次就杀空了，
  随后引导自己弹出，`.driver-overlay` 盖在页面上。实测取证（`diag-board.mjs`）：
  `bodyClass="driver-active driver-fade"`、`driverOverlay=true`，
  `document.elementFromPoint(卡片中心)` 命中的是一个 `<path>`（引导遮罩的 SVG）——
  所以 Playwright 一直等"元素可点"，30 秒后超时。
- **修复**（三处，改的是尺子不是分数）：
  1. `killTour` 改成**循环确认**：看到遮罩就杀，杀完再连续 0.6 秒确认它没再出现，最多等 8 秒；
     `ai-degrade.mjs` 与 `core-flows.mjs` 两个文件都换掉了同一段一次性写法（后者只是侥幸没红）；
  2. 点看板卡片前先 `waitBoardReady()`：等 `.issue-card-wrapper` 真的出现、`.el-loading-mask` 消失，
     不再靠 `waitForTimeout(2500)` 赌它画完了；
  3. 点击包成 `clickStep(步骤名, locator)`，超时消息里带步骤名 + 当时的 URL 与页面首行文字。
- **验证**：改前本地连续 3 次失败（每次都是 20 秒点不动），改后连续 3 次 3/3 通过；
  全量 e2e 15/15 套 148/148 条通过。

### BUG-158: 写探针的写放大口径把"评论"和"新建"糊成了一条 [Low]

- **现象**：给写探针补验收那两条（提交 / 通过）时，顺手把"写放大"从"总日志数 ÷ 总写次数"
  改成分 action 统计。第一版查的是 `action=COMMENT` → **0 条**，差点在文档里写下
  "评论不写活动日志"。同一轮 `action=CREATE` 却是 30 条，比新建的 20 次请求还多。
- **根因**：评论的日志是 `CommentController` 上的注解记的，
  `action='CREATE' + target_type='COMMENT'`（detail 是"添加评论到任务#…"）。
  只看 action 就把"评论"算进了"新建"里；自己造的比值又正好把它藏住。
- **修复**：口径改成按 `(action, targetType)` 分项，每行都对着代码里一个写入口：
  `CREATE+ISSUE`（新建，含验收组的前置创建）、`CREATE+COMMENT`（评论）、`UPDATE`、`MOVE`、
  `REVIEW_SUBMIT`、`REVIEW_APPROVED`、`WORKLOG`（预期 0）、`DELETE`。
  统计挪到删除之后（原来在删除之前数，`DELETE` 永远读到 0）。
- **验证**（20 轮）：每一步 **1.00**（一次请求一条日志）、记工时 **0.00**、合计 200 写 → 180 条。
  上一轮修的"一次写记两条"若回来，这张表会有一行 > 1。

### BUG-159: 两个索引没带排序列，「历史动态」在百万行上要 248ms [Medium]

- **现象**：`tools/bench-activity-index.sql` 那轮只量了"删索引会不会把读搞慢"，读侧用的是
  20 万行影子表，六条查询都在 1ms 上下，于是结论写成"读侧零损失"。这轮把量尺升到
  20 万 / 100 万两档，才发现真正慢的不是"缺索引"，而是**两个索引的最后一列不是排序键**：

  | 查询 | 20 万行 | 100 万行（冷缓冲池） |
  |---|---|---|
  | 任务详情「历史动态」`WHERE target_type=? AND target_id=? ORDER BY created_at DESC LIMIT 50` | 10.4ms | **248ms（1171ms）** |
  | 审计页「按操作人筛选」`WHERE user_id=? ORDER BY created_at DESC LIMIT 20` | 153ms | **211ms** |

- **根因**：`idx_target (target_type, target_id)` 能定位行，但 `created_at` 不在索引里 →
  先把命中的 406 / 2020 行**全部回表**再 filesort；回表是随机 I/O，于是耗时跟命中行数成正比。
  `idx_user (user_id)` 更糟：优化器估算后直接放弃它，改成倒着扫 `idx_created_at` 边扫边过滤、
  命中再去回表——所以人越多、日志越多，这条会**匀速变慢**。
- **修复**（V27，`V27__activity_log_covering_indexes.sql`）：
  `idx_target → (target_type, target_id, created_at)`、`idx_user → (user_id, created_at)`。
  索引**还是 5 个**（只是两条各加一列），不是"又加索引"。
- **验证**：
  - 读：`Covering index lookup … (reverse)`，**20 万行 0.096ms / 100 万行 0.058ms**（历史动态）、
    **0.032 / 0.025ms**（按操作人）；100 万行比 20 万行还快，因为只读索引页、行数不参与。
  - 写：交替三轮各插 2000 行（`tools/bench-activity-write-ab.sql`）：
    窄索引 72.0 / 69.9 / 75.4ms，覆盖索引 65.6 / 67.2 / 59.0ms —— **没有变慢**。
  - 真库（7289 行）上 `EXPLAIN ANALYZE` 确认改走覆盖索引；读探针新增的 3 条审计接口
    本地 p50 12 / 11 / 9ms。
- **顺手发现、本轮不动的**：`WHERE project_id=? ORDER BY created_at DESC` 只能吃到
  `idx_activity_project_action_time` 的前缀（中间隔着 `action`），20 万行 19.4ms / 100 万行 38.7ms。
  涨幅温和，再建一条 `(project_id, created_at)` 会让索引回到 6 个，收益不抵维护成本 → 记进计划书。

### BUG-160: 检查点写死了数据量，「筛空闲」在全队 104 人时红 [Low]

- **现象**：本地灌了压测数据（100 人团队）后跑全量 e2e，`管理员视角` 第一次红：
  `FAIL 筛选在服务端生效（筛「空闲」后每个人 openCount 都是 0） — 筛出 34 人 / 全队 104 人`。
- **根因**：这条检查点用 `?only=idle&pageSize=30` 请求，却断言 `memberTotal === members.length`。
  全队 104 人里 34 人空闲 → 总数 34 ≠ 本页 30。**功能是对的**（每行 openCount 确实是 0），
  是检查点把"最多一页"当成了前提。CI 上人少，所以一直没露。
- **修复**：按分页口径断言 `members.length === min(pageSize, memberTotal)`，并保留"每人 openCount=0"
  与"筛出 ≤ 全队"两条；复核提示里把本页人数一起打出来。
- **验证**：单跑 `admin-flow` 26/26；本地全量 e2e 15/15 套 148/148 条（带 100 人压测数据）。

### BUG-161: Vite 冷启动时「新建 Sprint」会点空，报出来却是"后端没收到" [Low]

- **现象**：把仓库换到另一个目录（顺手重起了前后端）之后，
  第一次跑全量 e2e，`核心流程` 5/6：
  `FAIL 6.新建 Sprint — POST /sprints=null 4xx=0 弹窗还开着=true 校验提示=无`。
  `=null` 的意思是**一个 POST 都没发出去**，`4xx=0` 说明后端没拒绝过任何请求——
  但报出来的样子很像"后端不认这个请求"。
- **根因**：这条用例新起 Vite 后第一次访问 `/projects/1/sprints`，该路由的模块还在首次编译，
  弹窗里的日期控件还没挂上，`fill("2026-11-20")` 落在旧节点上被静默丢弃；日期为空 → 点「确定」什么都不发，
  而 Element Plus 那种"值没进模型"的空表单**不一定会渲染 `.el-form-item__error`**，于是"校验提示=无"。
  同一份代码在 Vite 预热后连跑 2 次 6/6；清掉 `node_modules/.vite` 再冷启动仍 6/6（共 4 次通过）。
- **修复**（改尺子，不改产品）：填完日期**回读一遍** `inputValue()`；空了就等 800ms **只重试一次**
  （真丢两次说明是产品问题，不能被重试掩盖）；失败信息里补上"名称/日期输入框里到底是什么"，
  下次再红能一眼看出是没填进去还是被后端拒了。
- **老实说**：原来那次红只有 1 个样本，修好后又冷启动两次都过了——**不能算复现闭环**，
  只能算"改了尺子、并且出错时的信息足够诊断"。这条继续观察，再红一次就有第二手证据。

### BUG-162: 清理脚本清不到迭代，e2e 每跑一次就往演示项目里塞一个 [Low]

- **现象**：搬家后顺手数了一下演示项目的迭代——`SELECT COUNT(*) FROM sprints` = **56**，
  其中 `E2E迭代%` **52 个**。`core-flows` 第 6 步每跑一次就建一个，而 `e2e/cleanup-residue.sql`
  从头到尾没碰过 `sprints`（它只清 issue / project / 用户 / 孤儿）。
- **为什么不是"难看而已"**：① 迭代页把这些全画出来，读探针的"迭代列表"数字里混了测试数据；
  ② 概览、燃尽这两类用例取 `sprints[0]`，取到哪个取决于 id 顺序，随时可能取到空的测试迭代
  （下一个"偶发红"的种子）；③ 每个迭代都带 `burndown_snapshots`，跟着一起长。
- **修复**：`cleanup-residue.sql` 增 §9（先删快照、再删 `E2E迭代%` / `E2E-%` 的迭代），
  并把结果表挪到**文件末尾**——原来它夹在 §7 和 §8 之间，§8/§9 删掉的行不会体现在数字里，
  第一次跑就打印出"清了 52 个、还剩 52 个"的假报告。
- **验证**：`sprints` 56 → **4**（剩下的都是真迭代）；再跑一遍数字表全 0：
  `leftover_e2e_sprints=0`、`orphan_burndown=0`；`tools/integrity-check.sql` 16 项全 0；
  全量 e2e 15/15 套 148/148 条。

### 归档还是不归档：量完之后的结论（不是 bug，是决策）

`activity_logs` 要不要归档，取决于"表长大之后哪一条查询会疼"。这轮把 20 万 / 100 万行两档的
六条真实查询都量了（`tools/bench-activity-scale.sql`）：

| 查询 | 20 万行 | 100 万行 | 结论 |
|---|---|---|---|
| 审计页默认翻页 | 0.03ms | 0.04ms | 走 `idx_created_at`，与行数无关 |
| 审计页只看某项目 | 19.4ms | 38.7ms | 前缀索引 + 小 filesort，温和 |
| 工作台 7 天趋势 | 3.1ms | 7.9ms | 复合索引正主 |
| 历史动态（改前） | 10.4ms | 248ms | **V27 修掉 → 0.058ms** |
| 按操作人筛（改前） | 153ms | 211ms | **V27 修掉 → 0.025ms** |
| 按时间切老数据（归档要用） | 55ms | 181ms | 唯一**线性涨**的一条 |

**结论**：慢的根因是索引形状，不是表太长。所以

1. **现在不归档**——本地 7 千行，归档只会让人怀疑"审计页怎么少了一半"；
2. **触发条件**（写进 `AGENTS.md` 决策表）：行数 > 500 万，或"按保留期切老数据"那条扫描 > 500ms；
3. 真到那天用 `tools/archive-activity-logs.sql`：分批（每批 5000 行）搬到同结构的
   `activity_logs_archive`，**不是删除**，需要时能查能回灌；带 `@dry_run` 试运行。
   这轮在 `activity_logs_copy` 上真跑过一遍：4 批搬走 6491 行（2000/2000/2000/491），主表剩 798。

### 这一轮量出来的写路径数字（本地，`tools/seed-load.sql` 量级：619 工作项 / ~6.9k 日志）

本轮把写探针从 6 项扩到 8 项（补了提交验收、通过验收——验收要用两个身份：
提交人不能验收自己，探针里是 `load001` 提交、admin 通过）。20 轮的结果：

| 写操作 | 改前 p50 / p95 | 改后 p50 / p95 |
|---|---|---|
| 新建工作项 | 31 / 55 ms | 33 / 56 ms |
| 更新工作项 | 26 / 68 ms | 27 / 33 ms |
| 移动工作项 | 30 / 62 ms | 38 / 48 ms |
| 加评论 | 18 / 52 ms | 25 / 45 ms |
| 记工时 | 17 / 33 ms | 18 / 25 ms |
| 删除工作项 | 29 / 45 ms | 26 / 34 ms |
| 提交验收（新量） | — | 37 / 88 ms |
| 通过验收（新量） | — | 30 / 47 ms |

**别把这张表读成"变快了"**：20 个样本、单机、噪声比差异大（p50 有升有降）。
真正确定的有四件事：

1. 每次写落的日志行数：**2 → 1**（新建/更新/删除工作项、更新/删除项目这 5 条路径），
   写放大逐项可查（`CREATE+ISSUE`、`CREATE+COMMENT`、`UPDATE`、`MOVE`、`REVIEW_SUBMIT`、
   `REVIEW_APPROVED`、`DELETE` 全是 1.00，记工时 0.00）；
2. `activity_logs` 索引数：**6 → 5**（写放大 -11%，见 BUG-153），且剩下的 5 个里有 2 个换成覆盖索引（V27，见 BUG-159）；
3. 审计字段不再说假话：`target_id` 指向对象本身、同请求共用一个 `request_id`、MOVE 也有 request_id 了；
4. 归档：**量出来不需要**（百万行六条读查询都不随行数线性变慢），触发条件和现成脚本都留好了。

**没做的事**（都写进计划书了）：

- ~~`MigrationRunner.summary()` 仍然看不见语句级失败（BUG-154）~~ → **v2.22.19 已收口**（V2 去方言 + 两档失败都进收尾句子）；
- 没做并发重压（多进程同时写）、也没在千万行上量——百万行这档已经跑完，结论在这个量级成立；
- `idx_request_id` 留着没删，是为了保「串联同请求」这个功能，不是因为它便宜；
- `(project_id, created_at)` 这条没建（见 BUG-159 末尾），审计页"只看某项目"百万行 38.7ms，先记着。

**CI**：run #36（`b9416cf`）两个 job 全绿，墙钟 **12m16s**（`e2e` job 608 秒 / 30 个 step，`two-instance` 123 秒 / 17 个 step）。
**run #37（`624f0f0`，只改文档）红在 e2e** → BUG-157；修好后 **run #38（`a7d5479`）全绿**，墙钟 **11m36s**（`e2e` 569 秒、`two-instance` 120 秒）；
再推一次纯文档的 **run #39（`79bf7fb`）也全绿**（11m30s）——「只改文档也红」这条复发路径确认堵住了。
第二轮（V27 + 探针扩到 8 项）的 **run #40（`05357d3`）全绿** 11m00s（`e2e` 537 秒、`two-instance` 115 秒）；
带全部改动的 **run #42（`d3d4c2e`）全绿**，墙钟 **13m49s**（`e2e` 646 秒 / 30 step、`two-instance` 101 秒 / 17 step）。
#41 是这次推送被 concurrency 取消的，不是红。收尾只改文档的 **run #44（`f28b5db`）也全绿**（12m8s，
`e2e` 605 秒 / `two-instance` 101 秒）——「只改文档也红」这条复发路径仍然堵着（#43 同样是被 concurrency 取消）。
**搬家之后连续三条也全绿**：run **#45（`4868da7`）13m52s**、**#46（`b971d04`，只改路径）12m 级**、
**#47（`a086985`，BUG-161/162 的修）12m42s**（`e2e` 572 秒 / `two-instance` 124 秒）——
其中 #47 的 `e2e` job 是在**干净 runner + 全新库**上跑改过的 `core-flows`，等于把 BUG-161 那处改动也验了一遍。

**也红过一次，但不是代码**：run #50（`2112961`，只改文档 + 一处 e2e 的 git 兜底）红在两条超时——
`workflow-guard` 的「责任人拦住非责任人」`locator.waitFor: Timeout 20000ms`、控件探针在启动阶段就挂了（`probe-ui.log` 不存在）。
**紧接着的 #51 同内容全绿**，所以判为 runner 抖动 / 前端冷启动偏慢这一类。没复现就不写进 BUG 账，记在这里备查。

> 为什么 #42 比 #40 多了 109 秒？逐 step 对比（拉 `/jobs` 看每步耗时）发现：
> **`安装 Playwright` 21s → 98s（+77s，缓存没命中）**，`前端依赖、类型检查与构建` +10s、
> `跑全部 e2e` +17s、后端单测 +3s，其余都是 ±1s 噪声。也就是说**不是 V27 或探针让它变慢的**——
> 差一个数量级的东西才值得怀疑，这里最贵的那一项是外部依赖下载。

---

## v2.22.8 — 把静态尺子伸到"动态类名"上，自测抓到尺子自己瞎（BUG-147~149）(2026-11-29)

#### 这一轮一览（BUG-147~149）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 148 | Medium | 判据的"主干兜底"把 `a__b` 退成 `a`，于是 `.board__preset-btn` 只要 `.board` 有样式就算过——**正好放过 BUG-139 那一类** | 自测（改名 `.wiki__page-actions`）时发现工具仍报"干净"；只退 `--modifier` 后一次报出 **7** 条，其中 4 条是真缺陷 |
| 147 | Medium | 动态拼接的类名（`` `a--${x}` `` / 脚本里写死的类名）从来没被查过 | 模板 12 个前缀 + 脚本 6 个字面量原先被当"半截名字"丢弃；现在按前缀反查变体样式，查不到即报 |
| 149 | Low | 4 个类**完全没规则**：Wiki 两个按钮区、工时操作区、AI 欢迎头像 | `wiki__page-actions` / `wiki__attachment-actions` / `worklog__actions` / `ai-chat-panel__avatar` |

**分组**：尺子的"看得见" = 147 ｜ 尺子的"不许瞎" = 148 ｜ 被这次扩面量出来的真缺陷 = 149。

> 用户的原话是"把 `check-unstyled` 扩到 `components/`"。先量了一下才发现口径不对：
> `frontend/src` 一直是**递归**扫的，`components/` 早就在里面（71 个文件里有 40 多个是组件）。
> 真正没被覆盖的是**动态拼出来的类名**——那才是 `components/` 里最容易"用了但没样式"的地方。
> 所以这一轮不是"改个路径"，是"补一类检测"，而补检测的过程本身抓到了两个尺子自己的毛病。

### BUG-148: 判据把"元素类没样式"放过了（自测抓到的） [Medium]

- **现象**：`isStyled()` 会把 `a__b` 逐级退成 `a` 再判，于是只要 `.board` 有样式，
  `.board__preset-btn` 就算"有样式"。**这恰好是这个工具当初要抓的 BUG-139**。
- **怎么发现的**：扩完代码先做自测——把 `.wiki__page-actions {` 改个名再跑，工具仍然说"干净"。
  第一反应是"改错了地方"，第二次才确认是判据本身把报告吃掉了。
- **修复**：只退 `--modifier`（变体继承主干样式是正常写法），**不退 `__element`**
  （元素类没有规则就是缺样式，正是要抓的）。
- **代价**：真·三层嵌套 `&__type { &--story }` 会被误报成"变体没样式"——所以同轮把
  SCSS 嵌套从"取前缀配后缀"的近似改成**按花括号真解析 `&`**（`resolveClasses`），
  拼出 `.flow-task__type--story` 这种完整类名，误报归零。

### BUG-147: 动态拼接的类名从来没被查过 [Medium]

- **现象**：`` :class="`team-flow__stat--${tone}`" `` 拼出来是 `team-flow__stat--` 这种半截名字，
  旧代码当成"不是类名"直接跳过。于是"变体样式根本没写"这件事**永远查不出来**。
- **修复**：
  1. 从模板字符串里提取动态前缀（12 个），逐个反查样式里有没有以它开头的真实类名
     （写死的 `.x--ok`，或 `&--#{$tone}` 拼出来的）；
  2. `<script>` 段里的类名字面量也收进来（6 个，如 `board__type-btn--bug`）；
  3. 新增输出段「动态拼出来的类名，样式里没有任何变体」——有则 `exit 1`。

### BUG-149: 4 个类一条规则都没有 [Low]

| 类 | 位置 | 后果 |
|---|---|---|
| `.wiki__page-actions` | 文档页头「编辑 / 历史 / 上传」 | 靠 `el-button + el-button` 的 8px 外边距勉强排开，窄屏换行乱、不靠右 |
| `.wiki__attachment-actions` | 附件行的「下载 / 删除」 | 同上 |
| `.worklog__actions` | 工时页「添加工时」 | 容器没规则，靠父级 `space-between` 硬定位 |
| `.ai-chat-panel__avatar` | AI 面板欢迎卡片的「AI」头像 | **裸 div 里两个字母**，没有圆形底色（消息头像 `__msg-avatar` 有，欢迎卡片这个漏了） |

- **修复**：前三个补 `display: flex` + `gap: var(--space-1/2)` + `flex-shrink: 0`（页头那个再加 `justify-content: flex-end`），
  并消掉 Element 的按钮外边距重复（`gap` 与 `margin-left` 会叠成 16px）；
  头像复用消息头像的渐变底 + 白字，放大到 40px。
- **另外 3 条核实过"不需要样式"**，进 `KNOWN_OK` 并写清理由：`.report-page__tabs`（`el-tabs` 自带）、
  `.perm-toolbar__count`（纯文字计数）、`.user-badge__text`（徽标内文字，尺寸由外层给）。

### 顺手做的：尺子自己也过量一遍（`--selftest`）

- 造一个临时夹具（`$TMP/frontend/src/components/Fixture.vue`），里面故意漏写一个类、
  写一个带 `&--` 变体的类、写一个只有 `&__x` 的类，然后跑真扫描并断言四件事：
  **报得出漏写的**、**不误报带变体的**、**不误报有规则的**、**有发现就 exit 1**。
- 已接进 CI（`静态体检` 那一步先跑 `--selftest`）：尺子坏了会安静地说"干净"，
  那比代码坏了更危险。
- 目前 5 项断言全过。

**这一轮的数字**：

| 项目 | 改前 | 改后 |
|---|---|---|
| 扫描口径 | 模板 `class` / `:class` 字面量 | 上述 + **动态前缀 12 个 + 脚本字面量 6 个** |
| 报出的类（判据收紧后） | — | **7 条：4 条真缺陷已修 + 3 条核实不需要** |
| `KNOWN_OK`（已核实不需要样式） | 5 | **8**（每条带理由并打印） |
| 尺子自测 | 无 | **5 项断言，进 CI** |
| 本工具结论 | 0 缺失（但判据有洞） | **0 缺失 + 8 已核实 + 12 动态前缀全找到变体** |

### 真实 runner 上的结果（run #34）

| 项目 | 结果 |
|---|---|
| Run #34（commit `f4f1a6d`） | **success**，墙钟 12m17s（比 #32 的 11m35s 多 42 秒 = 「静态体检」里多的那步 `--selftest` + 468 行工具改动跑一遍） |
| `静态体检` 步骤 | 绿：自测 5 项断言全过 → 真代码 0 缺失 + 8 已核实 + 12 个前缀全找到变体 |
| 同轮的 #33（上一轮的文档提交 `0c2f94b`） | success，11m43s |

> `--selftest` 在 Linux runner 上跑的是同一套逻辑（`mkdtemp` 造夹具 → spawn 自己 → 断言），
> 第一次实跑就绿。这一轮真正要验的也不是数字，而是**「判据改动之后尺子还准不准」**——
> 自测就是为这件事准备的，而它在开发机上已经当场抓到过 BUG-148。

### 没做的事

1. **`#{…}` 变量的变体仍然只能按前缀判**：`&--#{$tone}` 拼不出具体类名，
   工具只知道"有变体"，不知道"`tone` 会不会传成 `--warn` 却没人写"。
   这类只能靠运行时探针（`probe-ui` 的徽标/颜色项）兜。
2. **`<script>` 里的类名只收"长得像类名"的字面量**（含 `__` 或 `--`），
   像 `const cls = cond ? "a" : "b"` 这种裸词仍然收不到——收窄是为了不把普通字符串当类名。
3. **仍只扫 `frontend/src`**：`index.html` 里的类、以及将来可能出现的 `packages/*` 没覆盖。

---

## v2.22.7 — 把尺子接进 CI，顺手量到全站最矮的点击目标（BUG-145~146）(2026-11-28)

#### 这一轮一览（BUG-145~146）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 146 | Medium | 两个界面尺子只在开发机上跑过，**CI 一次都没拦过** | `probe-ui --gate` + `check-unstyled` 进主 job（排在灌量级数据之前）；runner 先装 `fonts-noto-cjk` 对齐字体 |
| 145 | Low | 日期面板的翻页箭头**只有 16px**，全站最矮的点击目标 | 新增「下拉选项 / 日期选择面板」两个浮层 → 量出 4 个 16px 箭头，覆盖到 **24px** |

**分组**：闸门 = 146 ｜ 界面 = 145。顺序是"先接线，再接新界面"——因为接新界面才量到 145。

> 上一轮（v2.22.6）把探针伸进了 9 个浮层，但**它只在开发机上跑**。
> 这个项目最贵的一次教训（KNOWN-024）就是"CI 从没在真实 runner 上跑过"，
> 探针不进 CI 是同一个错误的缩小版：数字有了，没人拦。

### BUG-146: 界面尺子没进 CI，等于"量过但没拦" [Medium]

- **现象**：`probe-ui.mjs` 和 `check-unstyled.mjs` 都只出数字、永远 `exit 0`，
  CI 的主 job 里没有它们。也就是说：谁把按钮改回 24px、谁新增一个没样式的类，
  全绿照样绿。
- **修复**：
  1. `probe-ui.mjs` 加 `--gate`：四项（溢出 / 间距 / 过矮 / 徽标）任一 > 0 即 `exit 1`；
     **浮层没打开也算失败**——选择器改了就量不到，瞎了的探针比红了的探针更危险。
  2. `check-unstyled.mjs` 有缺失类即 `exit 1`，在 Actions 里额外打一条 `::error::`（前 6 个类名）。
  3. CI 主 job 末尾加两步（**排在灌量级数据之前**：5000 条活动日志会把页面撑成另一种形状，
     那时量到的不是用户平时的界面）。
  4. runner 上先 `sudo apt-get install -y fonts-noto-cjk`：GitHub runner 默认没有中文字体，
     中文会渲染成方框，而探针量的是宽度——字体不对齐，量出来的数字和用户机器不是一回事。
- **顺手修的一个自己挖的坑**：`--gate` 是第 3 个位置参数（截图目录位）之外的开关，
  第一版没过滤 `--` 开头的参数，`probe-ui <url> --gate` 于是在仓库根建了个名叫 **`--gate` 的文件夹**，
  里面装了一堆 png。现在位置参数只认非 `--` 开头的，`git status` 才干净。

### BUG-145: 日期面板的翻页箭头 16px —— 全站最矮的点击目标 [Low]

- **怎么发现的**：给探针加了两个"第二层浮层"（teleport 到 body 的下拉与日期面板），
  一共 11 个浮层。第一次量「日期选择面板」就报 **6 处过矮 + 3 处间距 0**。
- **拆分**（不是全部都该修）：
  - 4 个 `.el-picker-panel__icon-btn`（上一年/上一月/下一月/下一年）**只有 16px** —— 真缺陷，全站最矮；
  - 2 个 `.el-date-picker__header-label`（「2026 年」「12 月」，Element 给它们 `role="button"`）20px
    —— 文字型，高度天然等于行高，判成"过矮"只会逼着撑破行高 → 判据里加"文字型 role=button"档；
  - 3 处 0 间距：日期格子的 grid 紧贴 + 「上一年/上一月」这对连体导航 → 按 grid/paired-nav 排除。
- **修复**：`global.css` 里给日期面板的图标按钮统一 `min-width/min-height: var(--control-h-xs)`（24px），
  只放大**命中区**、不动图标尺寸（观感不变、手感变好）；年/月标题给 24px 行高 + hover 底色。
- **判据新增两档（写清理由才允许加）**：
  - 「纯图标按钮」（只有 svg/icon、一个字都没有）合格线 24px —— 与 `is-link`/`is-text` 同级，
    都是"有下限但不必到 28px"；
  - 「文字型 `role="button"`」合格线 20px —— 它是文字，不是按钮。
- **效果**：日期面板 间距 **3 → 0**、过矮 **6 → 0**（其中 4 个箭头 16px → 24px 后转入 24px 档）。

### 这一轮的数字

| 指标（`e2e/probe-ui.mjs --gate`） | 改前 | 改后 |
|---|---|---|
| 覆盖界面 | 12 页 + 9 浮层 | **12 页 + 11 浮层**（新增下拉选项 / 日期选择面板） |
| 浮层段：点击目标高 < 28px | **10** | **0** |
| 浮层段：相邻间距 < 8px | **4** | **0**（grid 与连体导航排除） |
| 浮层段：内容溢出 / 徽标异常 | 0 / 0 | 0 / 0 |
| 静态页段（四项） | 0 / 0 / 0 / 0 | 0 / 0 / 0 / 0 |
| 是否进 CI | **否**（永远 exit 0） | **是**（`--gate` 四项全 0 才过；`check-unstyled` 有缺失即红） |

### 真实 runner 上的结果（run #32 —— 新红线的第一次实跑）

| 项目 | 结果 |
|---|---|
| Run #32（commit `4b407d0`） | **success**，墙钟 11m35s（比 #30 的 10m55s 多 40 秒：字体安装 + 控件探针 + 静态体检两步） |
| 新增步骤「控件探针（四项全 0 才通过）」 | 绿：12 页 + 11 浮层，四项全 0，输出 `[GATE] 通过` |
| 新增步骤「静态体检（用了但没样式即红）」 | 绿：0 缺失 + 5 已核实 |

> 这一轮真正要验的不是"数字对不对"（开发机量过了），而是**判据在 Linux runner 上稳不稳**——
> 字体、时序、数据量都和开发机不同。第一次就绿，说明 `fonts-noto-cjk` 那步是必要的、也够用。
> 但**只验了一轮**，所以下面第 2 条照旧保留。顺带：#31（上一轮的文档提交）也是 success，11m21s。

### 没做的事

1. **`check-unstyled` 仍只扫 `frontend/src`**：`components/` 下的动态类（`:class` 拼出来的组合）没覆盖，
   而它恰恰是最容易"用了但没样式"的地方。扩过去要处理"组合类名"，不是改个路径的事。
2. **探针在 runner 上的数字稳不稳，只验证了一轮**：如果后面出现随机红（比如字体/时序抖动），
   要么给数字加容差，要么退回"只记录不拦"——**但那时必须写清为什么**，不能默默降级。
3. **截图不进 CI**：`probe-ui` 支持存截图，但 Actions 的产物下载要鉴权，本项目没配 token，
   存了也没人看（BUG-136 同一个坑）。所以"好看"这一项仍然只能在开发机上看。

---

## v2.22.6 — 把尺子伸进"要交互才出现"的界面（BUG-143~144）(2026-11-28)

#### 这一轮一览（BUG-143~144）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 143 | Medium | 探针只量了 12 个静态页面，**浮层一条都没量过** | 新增 9 个浮层（命令面板/通知/AI 面板/新建工作项/工作项弹窗/任务抽屉/迭代规划/日历事件/角色弹窗）；量出 **间距 1 处 + 过矮 3 处** → 修完全 0 |
| 144 | Low | 静态尺子两轮误报，且"核实过没问题"和"没查到"混在一起 | 判据两次收紧 **194 → 23 → 6**，剩余 5 个进"已核实无需样式"清单（带理由），现在报 0 |

**分组**：覆盖面 = 143 ｜ 尺子自己 = 144。顺序也是发现顺序：先把浮层接进探针 → 量出 AI 面板和抽屉的 4 处缺陷 →
回头收拾静态尺子剩下的那 6 条。

> 上一轮（v2.22.5）把「丑」量成了数字，但只量了 12 个页面。
> 用户每天真正在点的是**命令面板、AI 面板、任务抽屉、各种弹窗**——那些地方位置最挤、最容易挤爆，
> 而它们"要交互才出现"，一行都没被量过。这一轮把尺子伸进去。

### BUG-143: 浮层界面从来没被量过 —— 一量就 4 处 [Medium]

- **现象**：`probe-ui.mjs` 只覆盖 12 个静态路由。命令面板（Ctrl+K）、通知下拉、AI 面板、
  新建工作项下拉、工作项弹窗、任务详情抽屉、迭代规划抽屉、日历新建事件、角色编辑弹窗，
  这些"要交互才出现"的界面**完全没进过任何探针**。
- **做法**：给探针加 B 段。每个浮层一条 `{label, open, scope}`：`open()` 负责把它打开，
  `scope` 是**只量浮层内部**的选择器（不然会连背后那页一起量，数字对不上）。
  两个坑当场踩到，都写进注释：
  - 「新建工作项」：页面上同时存在好几个 `.el-dropdown-menu`（别的下拉的隐藏容器，高度 0），
    按 attached 等会立刻返回，量到的是隐藏层 → 改成等 `:visible`；
  - 「任务详情抽屉」：`.flow-task` 是**全员任务流**的卡片，「我的」模式下根本没有 →
    要先点 `.admin-scope` 的「全员」再点卡片（第一版直接点，25 秒超时）。
- **量出来的 4 处缺陷**（其他 7 个浮层是干净的）：
  | 位置 | 控件 | 改前 | 改后 |
  |---|---|---|---|
  | AI 面板 | 「通用对话 / 项目知识库」两个裸 `<button>` | 24px 高、间距 **4px** | **28px**、包成胶囊分段控件（组内 2px，设计允许） |
  | 任务详情抽屉 | 关闭按钮 `.task-drawer__close` | **26px** | **28px**（`--control-h-sm`）+ 焦点环 |
- **效果**：浮层段 溢出 0 / 间距<8px **1 → 0** / 过矮 **3 → 0** / 徽标 0；静态页段维持全 0。

### BUG-144: 静态尺子两轮误报，"核实过没问题"和"没查到"混在一起 [Low]

- **现象**：`tools/check-unstyled.mjs` 第一版报 194 个"模板用了但样式里没写过"的类，其中 **150 个是假的**：
  把 `:class` 里的 JS 表达式（`['a', cond]`、`activeTab`）当类名；把 SCSS 嵌套 `&__x` 拼出来的类当没写。
  修完判据报 23 个，补完看板那批后 20 个——但里面还有一堆 `&__overview-num { &--bug {} }` 这种
  **两层嵌套**（样式里只出现 `&__overview-num` 和 `&--bug`，拼出来的 `.board__overview-num--bug` 谁都匹配不到）。
- **修复**：加"主干剥离"——`a__b--c` 依次退成 `a__b`、`a`，任一有样式就算有样式；`user-badge--`
  这种模板拼接的半个类名直接跳过。判据收紧后 23 → 20 → **6**。
- **剩下 6 个逐个核实**（这一步不能省，否则工具就变成噪音源）：
  `.role-tabs` / `.role-table` / `.td-chat-emoji-btn` 是 Element 组件（`el-tabs`/`el-table`/`el-button`）的语义标记，
  样式由 Element 给；`.review-panel` / `.governance-panel` 是容器类，规则挂在 `__header`/`__body` 上。
  → 进 `KNOWN_OK` allowlist 并**打印出来带理由**，"已核实不需要"与"没查到"从此能区分。
- **效果**：现在报 **0 个缺失 + 5 个已核实**（另有 1 个模板拼接产物被跳过）。

### 这一轮的数字

| 指标（`e2e/probe-ui.mjs`） | 改前 | 改后 |
|---|---|---|
| 覆盖界面 | 12 个静态页面 | **12 个页面 + 9 个浮层** |
| 浮层段：点击目标高 < 28px | **3** | **0** |
| 浮层段：相邻间距 < 8px | **1** | **0**（AI 面板改成胶囊分段，组内 2px 属设计） |
| 浮层段：内容溢出 / 徽标异常 | 0 / 0 | 0 / 0 |
| 静态页段（四项） | 0 / 0 / 0 / 0 | 0 / 0 / 0 / 0 |
| `tools/check-unstyled.mjs` 缺样式类 | 6（其中 5 个是核实过的） | **0 缺失 + 5 已核实** |

### 真实 runner 上的结果（run #30）

| 项目 | 结果 |
|---|---|
| Run #30（commit `16a9d8e`，本轮的代码 + 文档） | **success**，墙钟 10m55s |
| job `e2e` | 9m16s（前端依赖 / 类型检查 / 生产构建 / 15 套 e2e / 3 探针全绿） |
| job `two-instance` | 1m34s |

> 补一条上一轮没查到的事：run **#29**（v2.22.5 的文档补记 `a191b72`）最终是 **cancelled**，
> 不是失败——它跑了 45 分钟后被本轮这次推送按 concurrency 规则取消了（新推送顶掉旧运行）。
> 所以"#29 状态没查到"的真正答案是"它不会再有结果了"；代码改动本身在 run #28 已经绿过。

### 没做的事

1. **`el-select` / `el-date-picker` 的选项浮层没量**：它们是 teleport 到 body 的弹层，
   不在浮层的 `scope` 里。要么给探针加"打开下拉并量 `.el-select-dropdown`"，要么放弃——
   下一轮再定，现在如实写在这里。
2. **"好看"仍然只能靠人看截图**：探针能证明"不挤、不裁、点得准"，证明不了"好看"。
   每轮的截图存在仓库外工作区的截图目录（见 `LOCAL-ENV.md`，12 页 + 9 浮层）。
3. **没把这些探针接进 CI**：`probe-ui` 要 12 页 + 9 浮层跑一遍（约 3 分半），
   而且数字在 runner 上会不会抖还没量过。接进去之前先得让它在两个环境跑出一致结果。

---

## v2.22.5 — 前端观感：把"丑"量成数字（BUG-139~142）(2026-11-28)

#### 这一轮一览（BUG-139~142）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 139 | Medium | 看板筛选栏 7 个类**全仓库没有一条样式** | 一直是浏览器原生按钮 → 补 chip 样式；`tools/check-unstyled.mjs` 报 23 个，修完 20 个 |
| 140 | Medium | 管理员徽标 16px 高，行高（12）比字号（12）还小 | 三档 22/25/28px + token 化；顺手去掉入场微光（它把 `scrollWidth` 撑大 77px） |
| 141 | High | 控件没有尺度：点击目标 95 处 < 28px、相邻间距 14 处 < 8px | 定 `--control-h-*` / `--space-*` / `--radius-*`；探针 **95→0、14→0** |
| 142 | Low | 尺子自己会误报，还分不清"故意省略"和"被切半截" | 三类假阳性判据修正；`probe-text` 拆出 ellipsis 档 |

**分组**：样式根本不存在 = 139 ｜ 渲染缺陷 = 140 ｜ 尺度 = 141 ｜ 尺子本身 = 142。
下面的小节按**发现顺序**排：先量（141 的探针）→ 量出"过矮 95" 才顺着看板的 6px 间距找到"根本没有样式"（139）
→ 徽标"被截"带着看，发现 16px 高、行高 12（140）→ 最后回头修探针自己的三类误报（142）。

> 上一轮（v2.22.4）把「性能」从推理变成了数字。这一轮问的是同一个问题的另一面：
> **"能点"和"好看"之间的差距，能不能也量出来？**
>
> 起点是一句用户原话：「字体超出按钮、按钮间隙过小、管理员标签渲染错误、按钮/ui 过于丑陋」。
> 这四句都不是 bug 报告，是**观感**。要做的是把它们翻译成可测量的判据，然后改到归零——
> 否则下一轮换个页面，还是"看着丑"。

### BUG-141: 控件没有尺度 —— 95 处点击目标比 24px 还矮，14 处按钮黏在一起 [High]

- **现象**：`el-button size="small"` 只有 **24px** 高，`link`/`text` 型只有 **18px**（Element Plus 的
  `padding: 2px` + `line-height: 1`）；相邻按钮间距有 **0px**（靠 HTML 换行空白）、4px、5px、6px 四种；
  分段控件（我的/全员）整组 26px、单个选项 22px。视觉结果就是"挤、飘、点不准"。
- **根因**：项目里**没有任何一层管控件尺度的东西**。`variables.css` 有颜色、阴影、圆角，
  但高度和间距全靠各组件手写，于是 4/5/6/7/10/14px 混着用。
- **修复**：在 `variables.css` 补一层尺度 token，`global.css` 补一层控件基座：
  | token | 值 | 用处 |
  |---|---|---|
  | `--space-1/2/3/4/5/6/8` | 4/8/12/16/20/24/32px | 间距只准用这几档 |
  | `--control-h-xs/sm/` / `-lg` | 24/28/**32**/40px | 控件高度四档 |
  | `--radius-xs/sm/md/lg/xl/pill` | 6/8/10/12/16/999px | 圆角六档 |
  | `--focus-ring` | `0 0 0 3px rgba(79,70,229,.22)` | 全站统一焦点环 |
  - `.el-button` 32px、`--small` **28**、`--large` 40、`is-link/is-text` **24**（WCAG 2.2 的点击目标下限）；
  - `.el-button + .el-button` 间距统一 **8px**（原来 Element 默认 12、组件里又覆写成 4）；
  - `.el-input__wrapper` / `.el-select__wrapper` 同档 32px——**并排不齐高**是廉价感的第二大来源；
  - `.el-button--primary:hover` 从 `opacity: .85`（整钮变半透明）改成"底色加深 + 一圈柔光"。
- **效果**（`e2e/probe-ui.mjs`，12 个页面，1440×900，同一判据）：**过矮 95 → 0、相邻间距 <8px 14 → 0**。
  文字链按钮另计：11 处 24px，属 xs 档（没到 28，但过 24 的点击下限）。

### BUG-139: 看板筛选栏那 7 个类，一条样式都没有 [Medium]

- **现象**：看板顶部的「全部/缺陷/故事/我的」预设、类型筛选、工作项/缺陷 tab，
  是**浏览器原生按钮**：灰色 3D 斜面、UA 默认 13.33px 字、上下内边距 1px（整排不到 24px 高），
  彼此间距由 HTML 换行产生的空白决定（4~6px 不等）。用户说的"按钮过于丑陋"最直接的就是这里。
- **根因**：`.board__filters` / `.board__presets` / `.board__preset-btn` / `.board__type-filters` /
  `.board__type-btn` / `.board__kanban-tabs` / `.board__tab` / `.board__toolbar-actions` 这些类
  只在模板里用 `:class` 拼出来，**全仓库没有一条 CSS 命中**（`git grep board__preset-btn` 只有模板那一行）。
  没人报过 bug，因为它不溢出、不裁字、路由也对——探针测不到"丑"。
- **修复**：`ProjectBoard.vue` 补齐 chip 样式：28px 高、8px 间距、1px 描边、`--radius-sm`（tab 用胶囊 + 32px），
  选中态改成"淡品牌底 + 品牌描边"（原来选中只改字重，对比度低到看不出来），类型筛选保留自己的类型色。
- **顺手做了把尺子**：`tools/check-unstyled.mjs` —— 扫"模板用了但样式里没写过"的类。
  第一版报了 194 个，**150 个是假阳性**（把 JS 表达式当类名、把 SCSS 嵌套 `&__x` 当没写），
  修好判据后是 23 个；补完看板这 6 个类之后 **20 个**（剩下的多是 `--modifier`，基类有样式，属正常）。

### BUG-140: 管理员徽标 16px 高，行高比字号还小 [Medium]

- **现象**：顶栏/成员列表里的「管理员」小徽标只有 **16px** 高，`font-size: 12px` 而 `line-height: 12px`
  ——行高比字号小，中文上下沿被切掉一点，配 40px 头像像一张贴纸。用户说的"管理员标签渲染错误"。
- **根因**：`AdminBadge.vue` 的 `--small` 是 `padding: 1px 7px 1px 5px` + 继承来的 `line-height: 12px`。
  另外它有一道 `::after` 微光扫过动画，终点 `translateX(120%)`，实测把父元素的 `scrollWidth`
  从 65px 撑到 **142.68px**（探针因此把每个徽标都报成"被截 77px"）。
- **修复**：三档按 1.35 倍行高给足高度（**22 / 25 / 28px**）、颜色全走 `--badge-admin-*` token
  （暗色另有一套，浅色那一套的 `#7c2d12` 压在暗底上只有 2.6:1）、`flex: 0 0 auto` 不许被挤扁、
  **去掉微光动画**（满屏闪一下更像渲染出错，而且它就是那个 77px 假阳性的来源）。
- **效果**：徽标异常 **12 → 0**（`probe-ui`，判据含"高度 < 20px 且有文字"）。

### BUG-142: 探针自己会误报，还分不清"故意省略"和"被切半截" [Low]

- **现象**：新探针第一次跑就报 16 处"徽标被截 77px"，全是假的；`probe-text` 把团队详情
  「关联项目」卡片的**故意省略号**算成"真裁切"（那个卡片改动前后量出来一模一样：名字框 90px、内容 120px，
  是 216px 固定栅格 + `text-overflow: ellipsis` 的正常结果）。
- **根因**：三类判据没考虑实际情况——
  ① 装饰性伪元素（`::after` 的微光/渐变）会撑大 `scrollWidth`；
  ② 绝对定位的**子元素**是浮层（按钮右上角的计数角标本来就该压在边框外，看板「报告 1」量出来超 6px 就是这么来的）；
  ③ 连体控件（`admin-scope`、`profile-tabs`、`el-button-group`、`task-tabs`）0 间距是设计，不是缺陷。
- **修复**：`probe-ui.mjs` 加①（排除装饰伪元素）②（有绝对定位后代就跳过溢出判定）③（连体容器单列一档）；
  `probe-text.mjs` 把 `text-overflow: ellipsis` 的截断单列"省略号档"打印，**不算失败**，
  只有盒子窄到 60px 以下（省略号已经吃光信息）才仍算真裁切。
- **一句话**：尺子报错了比没尺子更糟——所以修完样式必须回头再校一次尺子。

### 这一轮的数字（同一个探针、同一批页面、同一套判据）

| 指标（`e2e/probe-ui.mjs`，12 页 / 1440×900） | 改前 | 改后 |
|---|---|---|
| 内容溢出控件 | 0 | **0**（唯一一处 6px 是「报告 1」的角标浮层，判据②排除） |
| 相邻点击目标间距 < 8px | **14** | **0** |
| 点击目标高 < 28px | **95** | **0**（文字链按钮 11 处 24px 另计，属 xs 档） |
| 徽标异常（截断/折行/压字/太扁） | **12** | **0** |
| `tools/check-unstyled.mjs` 报"用了没样式"的类 | 23 | 20（看板 6 个类补齐） |

具体控件（浏览器里量的 computed 值）：

| 控件 | 改前 | 改后 |
|---|---|---|
| `.el-button--small` | 24px | **28px** |
| `.el-button.is-link/is-text` | 18px（`padding: 2px`） | **24px**（`padding: 0 6px`） |
| 看板预设/类型/tab 按钮 | 原生按钮（~21px，UA 内边距） | **28px**（tab 32px） |
| `.admin-scope` 组 / 选项 | 26px / 22px | **32px / 28px** |
| `.task-tab` | 28px | **30px** |
| `.admin-badge--small` | 16px（行高 12） | **22px**（行高 16） |
| 相邻按钮间距 | 0 / 4 / 5 / 6 / 12px 混用 | **8px**（`--space-2`） |

### 真实 runner 上的结果（run #28）

| 项 | 实测 |
|---|---|
| Run | [#28](https://github.com/Oo7350/mimo/actions/runs/46392044679)（`143e184`，push 触发） |
| 结论 | **两个 job 全绿**；`e2e` **8 分 11 秒**（09:35:58 → 09:44:08）、`two-instance` 1 分 51 秒 |
| 前端构建 | 53 秒（`npm ci` + `vue-tsc` + `build`）——本机跑不通的 `build` 在 Linux runner 上正常，这也是本轮把生产构建交给 CI 的依据 |
| 跑全部 e2e | 5 分 36 秒通过（15 套 148 条 + 3 探针） |
| 探针那三步 | 建表自检 38 张表 / 造量级数据 / 性能探针 / 清数据 全绿 |

> 说明：`probe-ui.mjs` 与 `tools/check-unstyled.mjs` **没有**接进 CI —— 前者要按页面截图人工看、后者是静态体检，
> 两个都是"改样式时自己跑一遍"的工具。要不要把它们做成红线（像 `probe-text` 那样红）留到下一轮再定，
> 因为 12 页面的数字在 runner 上会不会抖，还没量过。

### 没做的事，以及为什么（别把"没做"当成"做完了"）
1. **没有引第三方 UI 主题包/皮肤**。用户提的"去 GitHub 或样式站下个好看的样式"这条路，
   在本项目上是**负收益**：Element Plus 的主题是 CSS 变量驱动的，第三方皮肤包（绝大多数是
   整套 SCSS 覆写 + 自己的间距体系）会和 `variables.css` 的 `--el-color-*` 覆写互相打架，
   换完要么一屏两套圆角、要么暗色主题直接失效。这里已经有 token 层，改 token + 补控件基座
   是同一件事的"可回滚版本"——而且每一档都能被探针量出来。
2. **本地 `npm run build` 在这台机器上跑不通**（`[vite:build-html] emitted fileName ... "../../../Users/<用户名>/..."`，
   路径含中文导致 rollup 相对化出错）。本轮的验证组合是：`vue-tsc --noEmit` 通过 + 三个探针 + 15 套 e2e,
   生产构建交给 CI 的 Linux runner；这条环境坑写进了 `AGENTS.md` 的本地环境一节。
3. **文字链按钮保持 24px**，没抬到 28px。它们在表格行内、字号 12px，抬到 28 会让行高再涨 4px，
   而 24px 正好是 WCAG 2.2 点击目标的下限——这是取舍，不是遗漏。
4. **只量了 12 个页面**。侧边栏、命令面板、弹窗内部的控件没进探针（弹窗需要交互才出现），
   它们的样式走的是同一套 `.el-button` 基座，但"没量过"就是没量过。

---


## v2.22.4 — 量级验证：把「性能」从推理变成数字（BUG-126~138）(2026-11-27)

#### 这一轮一览（BUG-126~138）

| # | 严重度 | 一句话 | 关键数字 / 落点 |
|---|---|---|---|
| 126 | Medium | 全员任务流给每个成员各判一次管理员 | 101 人 **606→28 条 SELECT**，p95 **540→125ms**（`filterTeamAdmins`） |
| 127 | Medium | 统计卡片按成员 + 按迭代逐条查 | **40→8 条 SELECT**，补 `ReportServiceTest`（4 条，守数字也守条数） |
| 128 | Medium | 近 7 天趋势把明细整批搬进 JVM | 改库里 `GROUP BY DATE(created_at)`；终态判定仍只在 `BoardColumnRules` |
| 129 | Low | 在线状态逐人问 Redis | 每人 2 次往返 → 批量 |
| 130 | Medium | 双实例 job 先灌种子、后起后端 | 空库没表可灌 → 改成"启动 → 种子" |
| 131 | Medium | "后端就绪"其实是假的 | 探活 ≠ 建完：HTTP 端口比迁移先开（就绪信号最终由 134 定案） |
| 132 | Medium | 索引"有"但用不上 + 有一个完全重复 | 加 `(project_id, action, created_at)`、`(sprint_id, status)`，删重复的 `idx_created` |
| 133 | Low | 压测数据不像真数据 | 量出来的是"空转"的时间 → 造数补齐 |
| 134 | Medium | 就绪信号指错一行日志 | `Started MimoApplication` 比迁移跑完**早 7.6 秒** → 只认"迁移完成 + 登录能过" |
| 135 | Medium | 双实例同时跑迁移链 | 8081 180 秒没起来 → 两实例**串行启动** |
| 136 | Medium | 闸门红了，但读不到为什么红 | `tee` 落盘进产物 + `::error::` 注解 + `ctxNote()` |
| 137 | Medium | `workflow-guard` 在 CI 上偶发 6/7 | 固定 `waitForTimeout(2200)` 等不到提示条 → 等条件 + 明确重试留痕 |
| 138 | Medium | 迁移一个都没跑成也说"全部迁移完成" | 两句不同的话，带失败数（`summary(total, failed)` + 3 条单测） |

**分组**：性能与量级 = 126 127 128 129 ｜ 索引层 = 132 133 ｜ 闸门自己 = 130 131 134 135 136 137 ｜ 日志诚实 = 138。
下面的小节按**发现顺序**排列，不是编号顺序——故意不重排：这一轮好看的地方恰恰在因果链（先量出慢 → 再发现索引没用上 → 修完发现闸门自己是坏的 → 修闸门时又撞出日志说谎）。

> 上一轮把闸门修好了（CI 真实 runner 全绿）。这一轮问的是另一个问题：
> **"功能都对"之后，这些接口在人多的团队里还站得住吗？**
>
> 答案在动手之前是"不知道"——开发库常年是 **3 个用户 / 20 个工作项 / 1156 条活动日志**，
> 所有关于"分页了""批量查了"的结论都是读代码推出来的，没人量过。这一轮先造量，
> 再量，再改，最后给改前/改后的数字。

### 先说怎么量（这一轮的方法本身要能复现）

| 环节 | 做法 | 文件 |
|---|---|---|
| 造量 | 100 用户 / 1 团队 / 5 项目 / 500 工作项 / 1000 评论 / **5000 活动日志**，全部挂在一个独立「压测团队」下，**不掺进演示数据** | `tools/seed-load.sql`（幂等，751ms 灌完） |
| 清量 | 按团队/项目整块删干净，跑完 e2e 前必须清（否则 100 个成员会把全员任务流撑大） | `tools/cleanup-load.sql` |
| 量延迟 | 对 18 个核心读接口打 N 轮，给出 p50 / p95 / max，按 p95 倒序 | `e2e/perf-probe.mjs` |
| 量 SQL 条数 | `SHOW GLOBAL STATUS LIKE 'Com_select'` 前后差值（`mimo` 账号没有 SUPER，`general_log` 开不了，这条路能走通） | 手工，命令见下 |
| 找热点 | 一边压一边用 `jcmd Thread.print` 采样后端线程栈 | 手工 |

```bash
# SQL 条数：改前/改后用的都是这一条
mysql -umimo -p -N -B -e "SHOW GLOBAL STATUS LIKE 'Com_select';"   # 请求前
curl -s -H "Authorization: Bearer $TOKEN" localhost:8080/api/workbench/team
mysql -umimo -p -N -B -e "SHOW GLOBAL STATUS LIKE 'Com_select';"   # 请求后，相减
```

### BUG-126: 全员任务流给每个成员算一次「是不是管理员」，100 人 = 606 条 SELECT [Medium]

- **现象**：`/api/workbench/team?memberPage=1&pageSize=8` 在 100 人的团队上 **433ms、606 条 SELECT**；
  同一个接口在 3 个成员的开发库上是 30ms 上下，所以一直"看着挺好"。
- **根因**：`WorkbenchService` 里每个成员调一次 `accessControlService.isTeamAdmin(userId, teamId)`，
  单人判定要 6 条 SELECT（旧字段 `users.role` 1 条 + 旧字段 `team_members.role` 1 条 +
  RBAC 角色 2 条 + RBAC 权限 2 条）。101 个成员 × 6 = 606，条数随人数线性涨。
- **修复**：新增批量判定 `AccessControlService#filterTeamAdmins(userIds, teamIds)`，条数固定
  （旧字段 2 条 + 系统管理员口径 2 条 + 每个团队 2 条，与人数无关）。
  口径**一个字没改**：旧字段 ∪ RBAC，命中即管理员——并且专门写了一条"批量版必须等于逐人版"的
  等价性用例（`batchShouldAgreeWithSingleUserCheck`），四个用户分别覆盖旧字段 / RBAC 全局 /
  RBAC 团队作用域 / 纯成员，两条路径逐人比对。
- **效果**：**606 条 → 28 条 SELECT，p95 540ms → 125ms**。

### BUG-127: 项目统计卡片按成员/按迭代逐条查，40 条 SELECT 只为画 2KB 的图 [Medium]

- **现象**：`/api/reports/stats/{projectId}` 在 100 人项目上 **40 条 SELECT / 108ms**，
  而响应体只有 1.9KB（三张小图）。
- **根因**：成员分布是 `for (成员) userMapper.selectById(...)`；迭代速度是
  `for (迭代) selectCount × 2`。
- **修复**：成员一次 `selectBatchIds`；迭代那几轮的工作项一次取回内存里数。
  这个接口此前**一个测试都没有**，本轮补了 `ReportServiceTest`（4 条），既守数字也守条数
  （`verify(userMapper, never()).selectById(...)`、`verify(issueMapper, never()).selectCount(...)`）。
- **效果**：**40 条 → 8 条 SELECT**；迭代速度与库里真值对齐（100 条 / 33 条 DONE 都对上）。

### BUG-128: 近 7 天趋势把明细整批搬进 JVM，5 千条日志就卡在这儿 [Medium]

- **现象**：改完上面两条，接口还剩 250ms 左右；线程栈采样 6 次里有 **4 次**停在
  `WorkbenchService.buildTrend` 的那条 `activityLogMapper.selectList` 上。
- **根因**：为了画 7 个点，把近 7 天所有 `CREATE`/`MOVE` 明细（含 `detail` 文本）全查进内存再数。
  开发库一天几十条看不出来，5000 条活动日志时就是几百毫秒。
- **修复**：聚到下推到库里（`GROUP BY DATE(created_at)`，最多回 7 行）。
  「完成」的判定仍然只在 Java 侧一处（`BoardColumnRules.isTerminalName`）：终态列名由 Java 算好传给 SQL，
  SQL 只做"描述里的目标列名 = 该项目现有的某个终态列名"，并要求该项目**当前确实存在**这个列
  ——列被改名后更早的历史事件照旧跳过，少算不多算，与改造前一致。
  等价性用真实数据验：改前改后 7 天趋势**逐日逐字段完全相同**
  （11-21 新建 83、11-23 100、11-24 119、11-25 37、11-26 123/完成 6、11-27 96/完成 2）。
- **效果**：这一段从"几百行明细"变成 2 条聚合查询、共 7 行返回值。

### BUG-129: 在线状态逐人问 Redis，100 个成员 = 200 次往返 [Low]

- **现象**：`PresenceService#filterOnline` 对每个成员调一次 `isOnline`，Redis 实现每次 2 次往返
  （`SISMEMBER` + `SCARD`）。100 个成员就是 200 次网络调用，比查库还贵。
- **修复**：先取一次在线集合 `store.onlineUserIds()`（在线人数天然很小），再在内存里求交集。
- **说明**：这条在内存实现下几乎无感，是 Redis 模式下才显现的成本。

### BUG-130: 双实例 CI job 先灌种子再起后端，空库里没有表可灌 [Medium]

- **现象**：新加的 `two-instance` job 第一次在真实 runner 上跑，
  第 7 步「灌演示账号」**1 秒内红**（`Table 'mimo.users' doesn't exist`），后面三步全 skipped。
  同一份 workflow 里的主 job 是绿的，所以这不是"CI 环境不行"，是**我新写的那一半不对**。
- **根因**：步骤顺序写反了。`seed-demo.sql` 灌的是 `users` / `teams` / `team_members`，
  而空库里**一张表都还没有**——建表是后端启动时 `MigrationRunner` 干的活。
  主 job 里同样的命令能跑，是因为主 job 的顺序是「启动后端（建表）→ 灌种子」。
  我排新 job 时凭印象写，没照着旁边那个已经绿了三次的 job 抄。
- **修复**：`前端依赖 → 启动两个实例（等登录接口就绪）→ 灌种子 → 双实例验证`。
  管理员由 `MIMO_BOOTSTRAP_ADMIN_*` 在启动时自动建出，所以探活不依赖种子；
  种子里才有的是 `lisi` 与团队 1，双实例用例要它们，所以放在启动之后。
- **顺带修的一个更隐蔽的问题**：`perf-probe.mjs` 第一版"永远退出 0"——登录失败、
  接口全 404 也是一片绿，**这正是 KNOWN-024 那个老毛病（闸门装了没人读结果）的翻版**，
  只不过这次闸门是我自己刚焊上去的。改成：慢不报错（仍然不设门槛），
  但"登录失败 / 有接口没跑通 / `--only` 没匹配"一律非 0；
  另外没找到「压测团队」时明确打印"本次只代表空库基线，别拿它下结论"。
- **教训**：CI 步骤的**顺序就是依赖关系**（建表 → 种子 → 用例），不是排版。
  旁边已经有绿的 job 时，抄它的顺序比"自己再想一遍"快得多，也安全得多。

### BUG-131: 「后端就绪」其实是假的——HTTP 端口比迁移先开，登录能在建表中途成功 [Medium]

- **现象**：修完 BUG-130 再推，主 job 反而红了，红在「建表结果自检」：
  **只建出 25 张表**（应为 38）。而前一步「启动后端」是绿的——它靠登录接口探活，
  也就是说**接口能登录、库却没建完**。同一份 workflow 前三次都过了，只有这次撞上。
- **根因**：Spring Boot 的启动顺序是「先开 HTTP 端口 → 再跑 `ApplicationRunner`」，
  而建表恰好写在 `ApplicationRunner`（`MigrationRunner`）里。迁移跑到一半时 `users` 表已经存在，
  `AdminBootstrap` 与登录都正常，于是"探活通过"和"库建完"不是一回事。
  之前的绿灯全是靠迁移够快（CI 上 10 秒内跑完）凑出来的，属于**时序运气**，不是正确性。
- **修复**：就绪判定改成两个条件同时成立——
  ① `grep -q "Started MimoApplication" backend.log`（这句日志在 Runner 全部跑完之后才打，
  等于"迁移完成"）；② 登录接口能过。另外把「建表结果自检」改成"最多等 60 秒再看，
  最后一次不达标才红"，并在失败时打印 `MigrationRunner` 日志与现有表清单
  （`MigrationRunner` **不写迁移记录表**，只打日志，所以翻日志才是真相）。
  双实例 job 的两个实例同步改成同样的判定。
- **教训**：**"服务能响应"不等于"服务准备好了"。** 就绪信号要选那个"依赖全部完成之后才会出现"的证据
  （本例是一句日志），而不是"最早出现的那个能用的东西"（本例是 HTTP 端口）。
- **⚠️ 补记（v2.22.4，BUG-134）：这条的修法是错的。** 当时认定
  `Started MimoApplication` "在 ApplicationRunner 之后才打"，据此把它当成就绪信号——
  本地拿空库实测，这句在 **14:25:07.737** 打出，最后一条迁移
  `[MigrationRunner] 全部迁移完成` 在 **14:25:15.345** 才出现：**早了 7.6 秒，方向完全反了**。
  也就是说 CI 的"启动后端"这步从那以后一直在假就绪放行；#14/#15 能绿，靠的是下一步
  「建表结果自检」自己带了 60 秒轮询在兜底，不是这个信号起的作用。
  真信号见 BUG-134。

### BUG-132: 索引"有"但用不上——三条热点查询全表扫，另有一个索引和它的兄弟完全重复 [Medium]

- **现象**：N+1 都拆完之后 `/workbench/team` 还剩 125ms。用 `EXPLAIN ANALYZE` 把趋势那两条聚合查询的
  真实计划拉出来，看到的是 `type=ALL`（扫 40000 行 `activity_logs` 再筛）、
  「移动」那条按项目 join 时每个项目先捞 7000+ 行。
- **根因**：`activity_logs` 上其实有三个相关索引（`idx_project` / `idx_created` / `idx_created_at`），
  但**都是单列的**。查询形状是 `project_id IN (...) AND action = ? AND created_at >= ?`，
  一条单列索引只能命中其中一个条件，剩下两个还得逐行筛——优化器干脆挑"扫全表"。
  顺带看出另一件事：`idx_created` 与 `idx_created_at` 是**同一个索引**（都只含 `created_at`），
  V16 加索引时没注意到 V0 里已经有一个同构的兄弟，白写一份。
- **修复**：`V25__hot_query_indexes.sql`——加 `(project_id, action, created_at)` 复合索引，
  删掉重复的 `idx_created`。合并了"加该加的"和"删不该留的"两件事。
- **效果**（同一份量级数据：4 万行活动日志，近 7 天窗口内 3.6 万行）：

  | 量什么 | 改前 | 改后 |
  |---|---|---|
  | 新建趋势（EXPLAIN ANALYZE 实测） | 31.4ms（扫 40104 行） | **16.4ms**（覆盖索引定位） |
  | 移动趋势（同一份数据） | 63.7ms（每项目捞 7774 行） | **47.2ms**（索引条件下推，每项目 4008 行） |
  | 接口 `/workbench/team`（A/B 关掉/装回索引，缓存已热，12 轮） | p95 **387ms** / p50 369ms | p95 **141ms** / p50 116ms |

  第一次 A/B 量出的是 759ms → 177ms（4.3 倍），**不敢用**：那一轮 MySQL 缓冲池还是冷的，
  慢的一部分是"从磁盘读"，不是"没索引"。反向再做一遍（先撤索引、再装回）才确认：
  稳的是 387 → 141。**量出来的数要先问一句"这是不是我刚改的那个东西造成的"。**
- **教训**：**索引不是"加到就有用"**。同一轮里有两个看着更该建的，量完决定不建（见下）。

### 顺带：量完之后**决定不建**的两个索引（留证据，省得下次再来一轮）

| 候选 | 直觉理由 | 实测 | 结论 |
|---|---|---|---|
| `issues (project_id, deleted)` | 看板/报表/工作台都带 `project_id = ? AND deleted = 0` | 1.7 万行副本上：选中 17%（单项目）时全表扫 6.45ms、走索引 **7.65ms**（更慢）；选中 87%（5 个项目）时两者都在 7~8ms，优化器直接忽略索引 | **不建**，留 `idx_project` |
| `issues (sprint_id, status)` | 迭代速率统计只要 3 列，能做成覆盖索引 | 选中 0.9% 的迭代时 6.47ms → **0.33ms**（约 20 倍）；选中 87% 时优化器正确改回全表扫 | **建**（选择性好就赚、差也不亏） |

原因很实在：压测数据里同一项目的行是连续插入的，聚簇索引本来就把它们摆在相邻页上——
顺序扫比"3000 次索引查找 + 回表"更便宜。**"这条 SQL 有 WHERE 就建索引"是错的直觉。**

### BUG-133: 压测数据不像真数据，量出来的是"空转"的时间 [Low]

- **现象**：第一版 `tools/seed-load.sql` 把活动日志的 `detail` 写成了 `压测活动 LOAD1-1 #123`。
  于是「移动到终态列」那条趋势查询在压测数据上**一行都统计不到**——它靠
  `TRIM(SUBSTRING_INDEX(detail,'移动到',-1)) = 列名` 判定"完成"。
  我拿这条查询量了耗时，得到"几毫秒、挺快"的结论：**那是查询立刻返回空的时间。**
- **根因**：造数据时只想着"数量要够"，没想"文案要被代码认得"。压测数据不进代码路径，量出来的就不是那条路径。
- **修复**：`detail` 改成真实文案（`创建工作项 X` / `将 X 移动到 已完成|进行中|待办`），
  并在 seed 末尾多打一列 `move_to_done`，让人一眼看到"这条判定路径到底有没有数据"
  （现在是 5000 条里 556 条移到已完成，近 7 天查出 28/28/14/42 的真实日分布）。
- **连带补掉一个危险条件**：`tools/cleanup-load.sql` 原本是
  `WHERE project_id IN (压测项目) OR detail LIKE '压测活动 %'`——那个 `OR` 是"按文案删"，
  靠的是只有压测数据才有的前缀。一旦把新文案塞进去，这个 `OR` 就会把**演示项目和 e2e 的正常活动日志一起删掉**。
  改成：先把压测项目 id 抓进临时表，全部按 id 删，一句文案匹配都不留。
- **教训**：**压测数据的形状也是被测代码的一部分。** 数据不像真的，量出来的"快"可能是没干活。

### BUG-134: 就绪信号指错了一行日志——`Started MimoApplication` 比迁移跑完还早 7.6 秒 [Medium]

- **现象**：BUG-131 之后 CI 一直绿，所以没人再看这个判定。这一轮本地起空库时顺手看了一眼日志顺序：

  ```
  14:25:07.737  Started MimoApplication in 13.848 seconds
  14:25:15.345  [MigrationRunner] 完成: db/migration/V9__issue_gantt.sql
  14:25:15.345  [MigrationRunner] 全部迁移完成: 25 个脚本
  ```

  也就是说 `grep "Started MimoApplication"` 在迁移**开始之前**就匹配上了。
- **根因**：Spring Boot 的启动顺序是「刷新上下文（打完 `Started …` 日志）→ 跑 `ApplicationRunner`」，
  而建表在 `ApplicationRunner` 里。BUG-131 的推断（"这句在 Runner 之后才打"）是错的——
  那轮之所以看起来修好了，是因为下一步「建表结果自检」自己带了最多 60 秒轮询，
  把真相盖住了。**一个假信号被另一个假信号替换，然后被第三步的耐心救了。**
- **修复**：`MigrationRunner` 在循环结束后打一行
  `[MigrationRunner] 全部迁移完成: N 个脚本`，CI 的两个 job 都改成等这一行 + 登录能过；
  失败时除了 tail 日志，还会打印"这行出现次数"和"最后 10 条迁移日志"，
  下次再红能直接看出是"没跑完"还是"登录不通"。
  不按 `完成: V9…` 判：脚本按**字典序**执行，最后一个可能是 `V9`，中间插一个 `V26` 就又不准了。
- **教训**：**判"准备好了"，就去读那个组件的收尾日志，别用框架的通用启动日志猜。**
  而且断言必须能自证：`全部迁移完成: 25 个脚本` 这句话里就带着"跑了几个"，比"出现过某句"结实。

### BUG-135: 双实例同时跑迁移链，8081 180 秒没起来 [Medium]

- **现象**：推上索引那一版（`c495897`）后，[run #16](https://github.com/Oo7350/mimo/actions/runs/45948776881)
  主 job 绿（8 分 16 秒），`two-instance` job 红在第 8 步「启动两个实例」：
  `实例 8081 180 秒内未就绪`。同一份 workflow 前两次（#14/#15）都是绿的。
- **根因（可疑但无法 100% 证实，如实记录）**：两个实例**同时**对着空库跑同一条迁移链，
  两边都在 `CREATE TABLE` / `CREATE INDEX`，撞上就按"已存在"跳过（`MigrationRunner` 的设计），
  谁也不能保证自己那份是完整的；再叠加"就绪判的是假信号"（BUG-134），
  8081 很容易在 180 秒里一直"看起来没起来"。
  本地用同一个 jar、同一个空库、同样的并发顺序起了两遍都成功（各 21 秒就绪），
  所以**没有复现**——只能说这是竞态，不是必现。CI 的日志没下载下来（无 token），
  只能靠现象推断，这一点不含糊其辞。
- **修复**：两个实例**串行启动**——先起 8080、等它 `全部迁移完成` + 能登录，再起 8081。
  多花约 20 秒，换掉一个随机红。另外把就绪判定换成 BUG-134 的真信号。
- **教训**：**"两个进程干同一件初始化的事"是设计问题，不是运气问题。**
  上一次绿不代表这次会绿：能随机红的东西，早晚会红在你要给人演示的那一次。

### BUG-136: 闸门红了，但读不到为什么红 [Medium]

- **现象**：`41bd8cf`（只改文档，代码与 #17 一字节没差）的 [run #18](https://github.com/Oo7350/mimo/actions/runs/45955430162)
  `e2e` job 红在「跑全部 e2e」（07:02:50 → 07:08:44，5 分 54 秒），`two-instance` 被跳过。
  想去查是哪条检查挂了，才发现**没有任何可读出口**：
  - 注解只有一句 `Process completed with exit code 1.`（还有两条 Node 20 弃用警告）；
  - 产物 `e2e-logs` 里只有 `backend.log` / `frontend.log` / `e2e/xss-report.md`——
    **e2e 自己的输出没落盘**，因为那一步是 `run: node e2e/run-all.mjs …`，输出只进了 action 日志；
  - action 日志的下载地址要鉴权，这个仓库没配 token。
- **判断**：同一份代码 8 分钟前（#17）是绿的，本地连跑 **3 轮**（15 套 148 检查点 + 3 探针）也全绿，
  所以**这是 flaky，不是代码回归**。但"哪一条检查"这件事，现在说不清——这一点不含糊其辞。
- **修复**：把检测（红了）和诊断（为什么红）分开补：
  1. e2e 步骤改成 `… 2>&1 | tee e2e-run.log`（带 `set -o pipefail`，不然 `tee` 会把退出码吃掉），
     并把 `e2e-run.log` 加进产物；双实例那步同样处理（`two-instance-run.log`）；
  2. 新增 `if: failure()` 步骤，把 `▶ … 失败 …` 和 `失败项：…` 这几行用 `::error::` 打成**注解**——
     注解是**匿名也能读到**的唯一出口，下次红了不用猜。
- **修完的 run #20（commit `25cf904`）两个 job 全绿**：`e2e` **8 分 08 秒**（启动后端 9 秒、
  建表自检 1 秒、e2e 本体 5 分 39 秒），`two-instance` **1 分 49 秒**（两个实例串行启动 24 秒）；
  两个新增的 `if: failure()` 注解步骤都在位（本次 skipped，说明没红）。
- **教训**：**闸门只负责"红"，不负责"为什么红"。** 后一半也得设计：
  失败时的关键信息要主动挤进"读得到的地方"（注解 / 产物），而不是留在"需要凭证才能拿到的地方"。
  这一条和 KNOWN-024（永远退出 0 的探针）是一对：一个是不肯红，一个是红了不肯说。
- **注解机制第一次就兑现了价值**：紧接着的 run #21（同样只改文档）又红，这次注解直接写明
  `▶ 工作流守卫（workflow-guard.mjs）... 失败 6/7（40s）`、`失败项：工作流守卫`——
  不用再猜是哪一套了。详见 BUG-137。
- **本地复查时又踩到同一类坑，顺手补上**：连跑第 2 轮时 `ai-degrade.mjs` 整组 **0/3**，
  三条的报错都是 `waiting for locator … Timeout 30000ms`——看不出是页面坏了还是浏览器连不上。
  一路查下去是两件事叠在一起：① 重启前端时从**软链路径**（软链目录 → 真实目录）
  起 Vite，Vite 把模块 id 解析成真实路径、却按软链根找文件，于是
  `Pre-transform error: Failed to load url /src/main.ts … Does the file exist?`，
  浏览器拿到未转译的原始 TS（`Failed to resolve module specifier "vue"`）→ 白屏；
  ② 那次重启还漏了 `--host`，Vite 只绑 `::1`，`127.0.0.1` 直接拒连。
  两处改进：套件失败时把"当时停在哪个 URL、页面上有什么字"一起打出来（`ctxNote()`）；
  `e2e/README.md` 写明本机起前端的正确姿势（真实路径 + `--host=127.0.0.1`，以及
  `npm run dev -- --host 127.0.0.1` 这种写法为什么是错的门）。
- **这一轮的教训（两条并一条）**：**白屏和"功能坏了"在 e2e 里长得一模一样。**
  所以失败信息里必须有"页面当时是什么样"，否则你会花半小时读业务代码，而问题在启动命令的参数里。

### BUG-137: `workflow-guard` 在 CI 上偶发 6/7——固定 sleep 等不到提示条 [Medium]

- **现象**：run #21（`1889010`，同样只改文档）e2e 又红，这次注解直接指出
  `▶ 工作流守卫（workflow-guard.mjs）... 失败 6/7（40s）`、`失败项：工作流守卫`。
  注意条数是 **6/7**——平时是 8 条，说明有一段本该 `record` 两条的地方只记了一条，
  也就是那段**中途抛了**（越界拖拽那段正是"拦下来"+"告诉用户还能去哪"两条一起记）。
- **本地复现不出来**：连跑 **5 次都是 8/8**。所以这条也只能按"共享 runner 更慢"来推断，
  不装成确定结论。
- **根因（推断，有依据）**：`dragCard()` 拖完写死 `await page.waitForTimeout(2200)` 就去读
  `.el-message`。vuedraggable 的拖拽是鼠标事件序列，慢机上鼠标轨迹落点/后端校验/提示渲染
  任何一环慢一点，2200ms 就读不到提示 → `blocked=false` → 该段抛错 → 只 `record` 一条 →
  总数变 7。CI 上跑的正是这条路径。
- **修复**：
  1. 新增 `dragAndWaitForTip()`：**等条件**（`.el-message` 可见，最多 5 秒），不再等死时间；
  2. 越界拖拽与「允许的移动」各加一次**明确的重试**：第一次没出提示 / 库里 `columnId` 没动，
     就再拖一次，并在 detail 里写"拖了两次"——抖动不冒充"功能坏了"，但也不悄悄吞掉；
  3. 注解的 grep 增加 `FAIL ` 行（原来只抓 `▶ … 失败` 和 `失败项`，抓不到具体哪条检查、detail 是什么）。
- **验证**：改动前连跑 5 次 8/8，改动后连跑 3 次 8/8；**push 后 [run #22](https://github.com/Oo7350/mimo/actions/runs/45967779418) 两个 job 全绿**（整体 10 分 53 秒，08:42:40 → 08:53:33 UTC）。
- **教训**：**固定 `sleep` 等于"在最快的机器上验过"。** 能等条件就别等时间；
  必须重试时，重试要留痕（detail 里写清楚），否则它就从"稳定性补丁"变成"掩盖问题"。
  另外，"用例总数从 8 变 7"本身就是最好的线索：**数量变了，说明某段没走完**。

### BUG-138: 迁移一个都没跑成，收尾也说"全部迁移完成" [Medium]

- **怎么发现的**：机器重启后恢复环境，MySQL 没起来，后端照样启动。日志上半部是 **462 行
  `Communications link failure`**（25 个脚本逐条失败），收尾却打
  `[MigrationRunner] 全部迁移完成: 25 个脚本`——而这句正是上一轮刚给 CI 用的**就绪证据**（BUG-134）。
- **为什么 CI 没被它坑**：就绪判定要"这行**且**登录能过"。库挂了登录必失败，所以闸门没漏；
  上一轮加的"还要能登录"这一步在这里救了场。但**人看日志会被骗**，而且我给这行写的注释
  （"库建完了的唯一证据"）在最需要它的时候说了反话。
- **修复**：`MigrationRunner` 记失败数，收尾按结果措辞——
  - 全成功：`INFO  全部迁移完成: N 个脚本`（文案不变，CI 的 grep 不用改）；
  - 有失败：`ERROR 迁移结束但有 F 个脚本失败（共 N 个）——库可能不完整，别当成就绪`
    （**不含**"全部迁移完成"，所以 grep 不会误匹配）。
  文案抽成 `summary(total, failed)` 便于单测，新增 3 条用例（全成 / 全败 / 部分失败），后端 **237 项**。
- **实测两条路**：
  - 把 `MIMO_DB_URL` 指到 3999（没人监听）→ 日志
    `ERROR … 迁移结束但有 25 个脚本失败（共 25 个）——库可能不完整，别当成就绪`，
    全文**再无**"全部迁移完成"；
  - 正常启动 → 仍打 `全部迁移完成: 25 个脚本`，登录正常。
- **CI**：[run #24](https://github.com/Oo7350/mimo/actions/runs/46338136626)（`2cd957c`）两个 job 全绿，
  整体 10 分 46 秒（01:59:56 → 02:10:42 UTC）。
- **教训**：**"证据"要经得起最坏情况。** 日志的行文本身就是接口：成功和失败必须长得不一样，
  而且最好带数字（跑了几个、败了几个）。一句在所有情况下都出现的话，等于没说。

### 真实 runner 上的最终结果（run #14，commit `76b2a11`）

| job | 耗时 | 结果 |
|---|---|---|
| `e2e`（19 step） | **8 分 45 秒**（04:49:43 → 04:58:28 UTC） | **success**，含新增的「造量级数据 → 性能探针 → 清量级数据」三步 |
| `two-instance`（9 step） | **2 分 1 秒**（04:58:30 → 05:00:31 UTC） | **success**，跨实例在线 + 跨实例广播首次在真实 runner 上通过 |

[run #14](https://github.com/Oo7350/mimo/actions/runs/45942184401)。前一次（#12 主 job 绿、双子 job 红 BUG-130）
和 #13（主 job 红 BUG-131）都留了记录，不抹掉——**这轮 CI 的三次推送，恰好把"新写的闸门自己有没有毛病"
验了一遍**：第一次红在顺序，第二次红在就绪判定，第三次才两个 job 同时绿。
  另外：绿灯连续出现三次也不代表稳——它可能只是没撞上那个窗口。

**索引那一版（run #16，commit `c495897`）又多了一次红，红得很有价值**：

| job | 耗时 | 结果 |
|---|---|---|
| `e2e`（20 step） | 8 分 16 秒 | **success**（含建表自检 38 张表、造量级数据、性能探针、清数据） |
| `two-instance`（11 step） | 4 分 33 秒 | **failure**：`实例 8081 180 秒内未就绪`（BUG-135） |

查这一红的过程还牵出了 BUG-134：本地起空库时发现 CI 判的
`Started MimoApplication` **比迁移跑完早 7.6 秒**，也就是 BUG-131 那次"修复"治的是错的地方，
之前几轮的全绿是下一步自检的 60 秒轮询在兜底。于是这一轮把信号换成
`[MigrationRunner] 全部迁移完成`，并把两个实例改成串行启动。

**修完之后的 run #17（commit `65d9c92`）两个 job 全绿**：

| job | 耗时 | 结果 |
|---|---|---|
| `e2e`（20 step） | **9 分 34 秒**（06:41:58 → 06:51:32 UTC） | **success**。[启动后端](https://github.com/Oo7350/mimo/actions/runs/45953520014) 只花 **13 秒**、紧接着的「建表结果自检」**0 秒**就过——因为这次等的是真信号，等到就是建完了 |
| `two-instance`（11 step） | **1 分 44 秒**（06:51:35 → 06:53:19 UTC） | **success**，两个实例串行启动后一次通过 |

[run #17](https://github.com/Oo7350/mimo/actions/runs/45953520014)。串行启动没有变慢（1m44s 对 #14 的 2m01s）：
第二个实例的迁移在库已建好时是一串"已存在"跳过，几秒就跑完。

### 收口时顺手清掉的两笔旧账
| 事项 | 处理 | 结果 |
|---|---|---|
| 计划书的路线图快照还停在 **v2.19.5** | 更新到当前版本，并把"还剩什么"改成实话 | 已改 |
| "示例项目被逻辑删除后行仍在表里" | 新增 `tools/cleanup-soft-deleted.sql`（按项目维度连子行一起物理删除），**先自测**：造一个逻辑删除项目 → 跑脚本 → 校验全清 | 清掉 **3 个逻辑删除项目 / 31 个工作项 / 1 条活动日志 / 1 个看板列** |
| 双实例（跨实例在线+广播）只在开发机跑过 | 写进 CI（新增 `two-instance` job，mysql + redis 两个 service，两个后端进程共用一个 Redis） | 见 CI 记录 |
| `e2e/two-instance-presence.mjs` 写死了 Windows 绝对路径 | 改成按脚本位置解析（`MIMO_FRONTEND_MODULES` 可覆盖） | Linux 上不再 `MODULE_NOT_FOUND` |

> 还剩一类残留没动，写清楚免得下次当成"没清干净"：**工作项级逻辑删除**（`issues.deleted = 1`，
> 属于仍然存在的项目）。它们来自 e2e 与「重置演示数据」，项目还在所以按项目维度清理的脚本够不着。
> **v2.22.19 已把语义和工具补齐**（见 v2.22.19 第 ⑧ 条）：`issues.deleted_at` 让保留期可算，
> `tools/purge-soft-deleted.sql` 先看后删、默认保留 30 天。当时这批是 42 条，本轮实测已到 **184** 条，
> 且全部不到 30 天 → 可清理 0 条（结论是"现在不该删"）。

### 改前 / 改后（同一台机器、同一份量级数据、同一轮 10 次）

| 接口 | 改前 p95 | 改后 p95 | 改前 SELECT | 改后 SELECT |
|---|---|---|---|---|
| `/workbench/team`（100 成员） | 540ms | **125ms**（再加索引：141ms @4 万行日志，见 BUG-132） | 606 | **28** |
| `/reports/stats/{id}`（100 人项目） | 108ms | **< 30ms** | 40 | **8** |
| `/board/{id}`（100 卡片、41KB） | 47ms | 47ms | 7 | 7 |
| 其余 15 个核心接口 | 全部 < 60ms | 同量级 | 每条 ≤ 3 | 同 |

> 一条方法论上的话：**"分页了"不等于"没白干"**。全员任务流早就分了页（每页 8 人），
> 但它仍然把所有成员、所有工作项都算了一遍——分页只省了带宽，没省查询。
> 这类问题只有量出来才会露头，读代码时它长得完全像"已经优化过"。

> 而**"批量查了"也不等于"查得快"**：BUG-126~129 把 606 条 SELECT 压到 28 条之后，
> 接口还剩 125ms，剩下的时间花在"少数几条但扫得很凶"的查询上——
> 这一层只有 `EXPLAIN ANALYZE` 看得见，`Com_select` 数条数发现不了（BUG-132）。

---

## v2.22.3 — 关闭 KNOWN-024：CI 在真实 runner 上第一次全绿 (2026-11-27)

> 这一轮没有新 Bug，是把上一轮"只差人点一下"的那步走完，以及**顺手纠正了一句不准确的记录**。

**真实 runner 上的结果**（`workflow_dispatch`，commit `5747663`）：

| 指标 | 实测值 |
|---|---|
| Run | [#8](https://github.com/Oo7350/mimo/actions/runs/45926155601)，`workflow_dispatch`，commit `5747663` |
| 结论 | **success**（job 35 个 step 全绿，唯一 skipped 的是「失败时留存日志」——它本来就只在 failure 时跑） |
| 总耗时 | **8 分 36 秒**（02:04:39 → 02:13:15 UTC） |
| 后端单测 | 31 秒（225 项，与本地一致） |
| 空库建表 | 成功，`建表结果自检` 通过（门槛 ≥30，本地实测 38） |
| 灌种子 / 预热项目 | 各 1 秒内（`docker exec` + `seed-fresh-db.mjs` 都通了） |
| 前端依赖+类型检查+构建 | 56 秒（`npm ci` + `vue-tsc` + `vite build`） |
| 安装 Playwright | 19 秒（`playwright@1.65.1` + `--with-deps chromium`） |
| **跑全部 e2e** | **5 分 41 秒，success**（15 套 148 条 + 3 探针） |

**不是一次偶然**：推送文档后由 `push` 触发的
[#9](https://github.com/Oo7350/mimo/actions/runs/45928085911)（commit `e9a1219`）**再次全绿**——
8 分 57 秒、e2e 步骤 5 分 43 秒，35 个 step 同样全 success。两条触发路径（手动 dispatch / push）
都验过了。

**同时纠正一句记录**：KNOWN-024 一直写着"**从没**在真实 runner 上跑过"。查 Actions 历史才发现
[v2.22.0 的 #4](https://github.com/Oo7350/mimo/actions/runs/45775384583) **就跑过一次，并且红了**——
红在「启动后端」：等了 180 秒也登不进去（那时空库没表、没账号，正是 BUG-123/125 的样子），
后续 4 个 step 全 skipped。也就是说：**证据一直在那里，只是没人去看它**，
而记录写成了"没跑过"，听起来像"没机会跑"，实际是"跑过、红了、没人管"。
后者更糟——它让人以为闸门没装，其实是闸门装了却没人读结果。

> 教训：**"未验证"和"验证失败"必须分开写。** 前者是没证据，后者是有反证据；
> 把后者写成前者，下一次就会带着同一个错再推一遍。

---

## v2.22.2 — 全新环境从零到绿：空库建不出表、启动顺序撞车、空库没有账号（BUG-123）(2026-11-26)

> 这一轮是冲着 KNOWN-024（"CI 从没在真实 runner 上跑过"）去的。想着"跑不起来大概率是
> YAML 写错了"，于是先在本机把 CI 的步骤**原样演一遍**：起一个独立的空 MySQL 实例、
> 空库、按 CI 的顺序走。结果第一步就红了——而且不是 YAML 的问题，是**仓库里根本建不出数据库**。
>
> 教训写在最后：**没演练过的 CI 配置，等于没写**。

### BUG-123: 全新数据库建不出来（基础建表脚本从没被执行过） [High]

- **现象**：对着空库启动后端，日志显示 `Started MimoApplication`（看着像成功），
  但库里只有 23 张表，`users` / `teams` / `projects` / `issues` 一个都没有，
  任何接口都返回建表失败。CI 第一次跑就倒在"登录接口探活"那一步。
- **根因**：基础建表脚本 `resources/db/init.sql`（18 张表）**从来没有被程序执行过**。
  `MigrationRunner` 只扫 `db/migration/V*.sql`；`init.sql` 唯一出现的地方是
  `AGENTS.md` 里一条手工命令，而那条命令的路径还是旧的（`backend/src/main/resources/...`，
  实际在 `backend/mimo-app/src/main/resources/...`）。所以：本机库是几个月前手工灌出来的，
  谁都没再验过"从零建库"这条链路。
- **修复**：
  - `init.sql` 搬成迁移链的第一环 `db/migration/V0__init.sql`（`V0` 排序最前），
    只留 DDL、`CREATE TABLE IF NOT EXISTS`，老库跑一遍是空操作。
  - 测试账号与演示团队**拆出去**成 `db/seed-demo.sql`，需要显式执行。
    建表是任何环境都该自动发生的；"默认口令的账号"不是——这两件事混在一个文件里，
    就只能是"要么全自动带上 admin/123456，要么全都不建表"。
  - `application.yml` 的 `url` 改成 `${MIMO_DB_URL:…}`：以前写死 `localhost:3306/mimo`，
    CI 里那行 `MIMO_DB_URL` 是句废话，连到别的库根本改不了。

### BUG-124: 两个启动期 Runner 顺序未定，空库上先查表后建表 [High]

- **现象**：修完建表脚本，空库启动直接崩：`Table 'mimo.users' doesn't exist`，
  `Application run failed`，进程退出。
- **根因**：`MigrationRunner`（建表）和空库引导（插管理员）都实现 `ApplicationRunner`，
  **谁先跑没写**。都不标 `@Order` 时顺序取决于扫描顺序，实际是引导先跑，
  于是它查的第一张表还没建。这事在"库早就建好"的开发机上永远看不见。
- **修复**：`@Order(HIGHEST_PRECEDENCE)` 给建表、`@Order(LOWEST_PRECEDENCE)` 给引导，
  并加一条单测（`AdminBootstrapTest.shouldRunAfterMigrationsAndMigrationsFirst`）
  直接断言两者的顺序值——不然下次有人加 Runner 又会重演。

### BUG-125: 空库一个账号都没有，而 CI 第一步就要登录 [High]

- **现象**：表建好了，`POST /api/auth/login {admin/123456}` 仍然 401——库里没有任何用户。
- **修复**：新增配置显式开启的空库引导 `mimo.bootstrap.admin-username/password`
  （`AdminBootstrap`）：配了就在"账号不存在时"建一个管理员，并同时写旧字段
  `users.role=ROLE_ADMIN` 和 RBAC 的 `user_roles(SUPER_ADMIN, GLOBAL)`
  ——只写一半会得到"能进后台、但某些按权限码判定的按钮一点就 403"的半截管理员。
  默认留空 = 不引导；只配用户名不配密码也拒绝（不猜默认口令）。
  顺便把重复插入打掉：V5 迁移会给 1/2/3 号用户预埋铭牌，空库引导出来的 admin 正好是 1 号，
  直接插会撞 `user_levels` 唯一键——这也是演练时真崩过一次的原因。

### 收口 KNOWN-024 到什么程度

| 之前 | 现在 |
|---|---|
| "CI 配置写了，但没在真实 runner 上跑过，也没人 garantee 它能跑起来" | 本机**按 CI 步骤从零演过一遍**：独立空 MySQL 实例 → 空库启动 → 自动建 38 张表 → 灌演示账号 → 建项目 → 全量 e2e **15 套 148 条 + 3 探针全绿** |
| YAML 里的命令没人核过 | 每个步骤都用"本机验证过的同一条命令"，并补了 `建表结果自检`（表数 < 30 就红）、`预热前端编译`（别把 Vite 冷启动算进用例超时） |
| `MIMO_DB_URL` 等环境变量形同虚设 | `application.yml` 真的读它了；CI 显式写 `MIMO_REALTIME_STORE=memory`（CI 没有 Redis，别指望 auto 探测可复现） |

**仍然没做到的**：真在 GitHub runner 上跑一次。这条还得人开 Actions 页面点 Run workflow，
或给一个带 `actions:read` 的 token。KNOWN-024 继续挂着，但现在它只剩"环境差异"这一层风险，
不再是"配置里藏着一堆必崩的坑"。

### 验证

- 后端 `mvn test`：**225 项全绿**（217 → 225，新增 `AdminBootstrapTest` 8 条：
  未配置不动手、只配用户名不猜口令、已存在不覆盖密码、正常建号+铭牌+授权、
  已有铭牌不重复插、已授权不重复插、角色缺失仍建号、Runner 顺序断言）。
- 空库从零演练（独立 MySQL 实例 `3307`，data 目录全新初始化）：
  `tables=38`、`users=admin`、`user_roles=1`、登录 200。
- `db/seed-demo.sql` 连跑两遍幂等（`INSERT IGNORE` + 两条纠正目标的 `UPDATE`）。
- 全量 e2e：**15/15 套、148/148 检查点、3/3 探针**（在这套零起点环境上跑出来的）。

### 顺带修掉的"用例假设了本机脏数据 / 假设了页面很快"

| 现象 | 真因 | 改法 |
|---|---|---|
| `admin-flow` 只能在开发机上绿：`全员`入口等 25 秒也不出现 | 用例要的 zhangsan 是「旧字段兜底的团队管理员」（`team_members.role=ROLE_ADMIN`），但开发库里他能用是因为**历史上被手工加过 DEVELOPER 全局角色**；种子脚本却把他灌成普通成员 | `seed-demo.sql` 里显式给 (team 1, user 2) → `ROLE_ADMIN`，并加 `UPDATE` 纠正已被灌错的库；用例一条没改（它测的是产品行为） |
| `admin-flow` 的「管理员代提交」那条红：`提交验收` 按钮不存在 | 两个假设叠在一起：① 它挑的是"进行中、非缺陷"的卡，**没排除已经验收通过的**（那种卡按设计就没有这个按钮）；② 也没排除**自己负责**的卡（自己负责时"能提交"理所当然，验不出代提交）。换台机器/换个库就跑偏 | 候选加两个条件：`owner ≠ admin` 且 `/issues/{id}/reviews` 为空；库里实在没有合适候选时**自己造一张**（TASK 指给 zhangsan、置为进行中）再走看板深链 |
| 同上，偶发：深链开了但弹窗没出现 | 看板 `?issue=` 的弹窗要等 `fetchBoard()` 回来才开，用例固定等 `2600ms`，项目大时会不够 | 改成等 `.el-dialog` 可见（20 秒），失败时把 `url` / 弹窗数 / 按钮列表打出来——固定毫秒等待是这个仓库里最反复的假红来源 |
| `presence` 在连跑时红：「关页后在线人数没回落」 | 判的是**总人数**。连跑十几套时，前面套件的浏览器会话正在陆续心跳超时下线，"我加一人、别人掉一人"总数不变。改成比基线也不行（同样在动） | 判"自己的 id 是否在 `onlineUserIds` 里"：开页必须出现、关页必须消失。另外把固定 `waitForTimeout(3000)` 换成"等自己的 id 出现（最多 25 秒）"，慢机器不再假红 |
| `core-flows` 连跑时偶发：「6.新建 Sprint」报 `POST /sprints=null`（一个请求都没发） | 进页面后固定等 `1800ms` 就点「新建 Sprint」、再固定等 `900ms` 就填表。整套连跑时 Vite 可能正在重编译，页面慢一拍 → 按钮点空、弹窗没挂上就填表，**请求根本没发出去**，报出来却像后端不认 | 改成等按钮可见（20 秒）→ 等弹窗可见（15 秒）→ 等真正的 `POST /api/sprints` 响应（20 秒）；失败时额外打印"弹窗还开着没 / 表单校验提示"，下次一眼能看出是卡在表单还是接口 |

### 跨平台体检（把"Linux 环境差异"这层也先查一遍）

KNOWN-024 剩下的唯一风险是"Windows 上绿、Linux runner 上红"。既然 CI 跑不了，就先把
**能静态查出来的差异**逐项过一遍（这一节记的是查的过程与结论，不是新 bug）：

| 查什么 | 结果 |
|---|---|
| e2e 里有没有写死 `C:\` / `process.platform` / `cmd.exe` / `path.win32` | **0 命中**（唯一一处是 `presence-source-label.mjs` 的默认模块路径写成了本机绝对路径——已改成退回包名 `playwright`，否则 CI 上会报看不懂的 `MODULE_NOT_FOUND`） |
| 有没有 `require("./本地文件")` 这种大小写敏感引用 | **没有**：所有套件只 require playwright（或 `frontend/node_modules` 里的 esbuild/marked/dompurify，由 `npm ci` 落地），无仓库内相对引用 |
| 子进程怎么起 | `run-all.mjs` 用 `spawn(process.execPath, …)`，不是 `"node"` 也不是 `shell: true`；`xss-markdown.mjs` 依次试 `$GIT_EXE` → `git` → 一条本机 UCRT 路径，前两个在 Linux 上就是对的 |
| 仓库里存的行尾 | `git ls-files --eol`：索引里 **575 个文件全 LF、0 个 CRLF、0 个 mixed**，Linux 检出不会踩 `\r` |
| 那还防什么？ | 加 `.gitattributes` 把 `*.sql / *.mjs / *.ts / *.vue / *.yml / *.sh` 钉成 `eol=lf`，二进制声明 `binary`——`core.autocrlf` 是**每台机器各自的设置**，别人 clone 时不设就又会把 CRLF 带进来 |
| workflow 的 shell 坑 | ① `tables=$(… docker exec …)` 一旦多一行 warning，`[ "$tables" -lt 30 ]` 会报 `integer expression expected`，看不出真因 → 加 `tr -dc '0-9'` + `${tables:-0}`；② 后台起前后端改用 `nohup`，避免 step 结束时被 SIGHUP 带走（那会让上一步"成功"、下一步"连不上"） |

> 一句话：这批检查**不能代替真跑一次**，但能把"大概率会红"的低级差异先清掉，
> 让第一次真实运行时剩下的问题确实是环境级的（比如 runner 上 mysql 客户端版本、sudo 装浏览器依赖）。

### 教训

**没演练过的 CI 配置等于没写。** 这份 YAML 之前看着挺像样：服务容器、healthcheck、环境变量、
探活循环、产物留存都有。但把它当命令逐条执行时，第一个 30 秒就撞上"仓库建不出数据库"。
写配置的人和跑配置的人如果是同一个动作，坑早就暴露了；问题就在于**没人真的跑一遍**。

---

## v2.22.1 — 迭代规划的空态说清原因（BUG-122）+ 计划书里两条过时备注改成实话 (2026-11-26)

> 这一轮是从"计划书还剩什么没做"开始查的，查出来三件事：一条真欠（迭代规划空态），
> 两条**早就做完了却没勾**（Wiki 历史版本/差异、字号收敛）。文档里留着"未做"，
> 比少写一条更糟——下一个人会照着它重做一遍。

### BUG-122: 迭代规划的候选空态只有一句话，不区分原因也不给出路 [Low]

- **现象**：AI 规划面板里，Backlog 候选为空时只有一句写死的「Backlog 暂无可规划工作项」。
  但候选为空的**三种原因**下一步完全不同：项目里一项工作项都没有（该去建）、
  未完成的都排进迭代了（该去干活，不是去建）、全都做完了（该建下一批）。
  一句话打发三种情况，用户只能自己猜。
- **根因**：后端其实算出了原因（`summary` + `risks` 里就写着），但前端空态把这两样都丢掉了，
  换成了自己的固定文案——**后端说清了，界面又盖回去了**，和 v2.22.0 那个假的「终态」开关同源。
- **修复**：
  - 后端 `SprintPlanVO` 增 `emptyReason`：`NO_ISSUES` / `ALL_DONE` / `ALL_SCHEDULED` /
    `NOTHING_PLANNABLE`（兜底）；`summary` 与 `risks` 按原因分别写具体数字，
    例如「未完成的 2 项工作项都已经排进迭代了，Backlog 里没有剩下的。」
  - 前端空态改用后端给的 `summary` 作主文案，下面写「下一步：…」并给一个
    「去项目看板建工作项」按钮，直接把路指出来。
  - 有候选时 `emptyReason` 为 null 且不下发（Jackson `NON_NULL`），不干扰正常路径。
- **教训**：空状态是界面上最容易被写死的地方，而它恰恰是用户最需要指路的时候。
  空态文案必须由"为什么空"算出来，不能拍一句通用的话。

### 计划书里两条过时备注（不是 bug，是文档在误导）

| 计划书原话 | 实际情况 |
|---|---|
| 仍未做：Wiki 历史版本/差异 | **v2.13.7 就做了**（版本快照 + 列表 + 回看 + 回滚），v2.13.8 补了差异对比 |
| 仍未做：字号体系收敛（全仓还有 100+ 处 10–11px） | **0 处**：`BUG-116` 那轮把 106 处全抬到 12px，`font-size` 已无 <12px 声明 |

两条已就地改成"已做 + 当时的版本号"，并保留在计划书里作为记录（删掉会让人以为从没规划过）。

### 验证

- 后端 `mvn test`：**217 项全绿**（`SprintPlanningServiceTest` 9 → 12，新增：空项目 / 全排期 /
  全完成 三种原因各一条 + 有候选时不设 `emptyReason`）。
- 新 e2e `e2e/sprint-plan-empty.mjs` **6 项全绿**：空项目报 `NO_ISSUES` 且指路去建、
  有候选时不出空态原因（正常路径没被影响）、全排期报 `ALL_SCHEDULED`（出路是做完手上的）、
  全完成报 `ALL_DONE`（出路是建下一批）、界面上把原因与「下一步」都显示出来、
  空态里的出路按钮可点。
- 全量 `node e2e/run-all.mjs --probes` → **15 套 148 条 + 3 探针全绿**。

### 顺手修掉两个"用例太脆"（不是产品缺陷，记下来防复发）

这两个都是我这套 e2e 自己的问题，跑全量时才暴露，属于"环境相关"而非"功能坏了"：

| 现象 | 真因 | 改法 |
|---|---|---|
| `workflow-guard` 整套 **0 条检查点**就超时 | 登录页 `domcontentloaded` 偶发 >20 秒（连跑十几套 + 后端刚重启，Vite 重新编译首屏） | 登录页导航加重试（45 秒超时 × 2），并注明这是环境抖动；断言一条没改 |
| `presence` 报「关页后在线人数没归零」 | 断言写死 `onlineCount === 0`，而开发机上有人真开着页面；改成"比基线多 1"也不行——在线人数按**人**去重，默认 admin 登录时本机已有 admin 会话，再开一页人数不变 | 改用现场注册的独立账号 `e2e-presence{stamp}`：它开页前一定不在线，于是"开页 +1、关页回到原水位"无歧义；顺带把第 1 条改成"比基线多 1" |

教训：**"跑绿过"不等于"稳定"**。全量连跑一次就把两条脆用例照出来了，而这正是 `run-all.mjs` 存在的意义。

---

## v2.22.0 — 工作流：脱离看板列的自由节点 + 可视化连线 + 「验收标准勾完才能完成」(2026-11-26)

> 计划书里挂了几轮的待办：「脱离看板列的自由节点」。以前节点主键就是 `columnId`，
> 等于"流程里的一步必须先是一列"——想加个「上线」步骤，得先去建列，顺序是反的。
> 这一轮把身份还给节点：**节点是流程状态，看板列由它投影**。设计器也从"拖列的网格"
> 变成了真画布（拖节点、拖连线），并补上第一个"什么情况下才能做"的前提条件。
> 做的时候还翻出一个会撒谎的开关（BUG-121）。

### 节点身份与列投影

- **`WorkflowNode` 增三样**：`nodeKey`（稳定身份，画布连线用它）、`x` / `y`（画布坐标）。
  `columnId` 变成可空——可空才谈得上"先有流程，后有列"。旧配置（只有 `columnId`）
  读出时按 `col-{columnId}` 补身份、按顺序补坐标，历史数据不用迁移（config 是 JSON，不动表结构）。
- **保存链路三步**：`normalizeConfig`（补身份/坐标、把连线两端的 `nodeKey` 与 `columnId` 互相补齐）
  → `projectFreeNodes`（**缺列的节点建一列并回填**，记下新建的列名）→ `validateConfig`。
  顺序不能反：不先投影就校验，自由节点永远是"没有列"的非法状态。
- **不静默建列**：`WorkflowVO.createdColumns` 把新建的列名带回前端，界面提示
  「为「上线」自动创建了看板列（它们原本没有落脚的地方）」。偷偷多出一列比报错更让人困惑。
- **一个列只能是一个节点的落脚点**：两个节点共列，工作项就说不清在流程哪一步。
  保存时直接拒绝并说清是哪个节点重复绑定。
- **删节点不删列**：列里可能还有工作项，自动删列是破坏性操作。界面上说清、文档里写明，
  要删列去看板删。
- **为什么不许"节点没有列也能停"**：工作项总得停在某一列上，界面才画得出来。
  让节点凭空存在、看板却看不见它，等于让界面撒谎——这正是这个项目一直在修的病。

### 画布（`WorkflowDesigner.vue`）

- **节点卡片 + SVG 贝塞尔连线 + 箭头**。节点绝对定位，拖动后坐标跟着保存
  （下次打开还是你摆的样子，不会被排成一行）。
- **拖动把手放在卡片左上**：卡片里全是输入控件（改名 input、责任人 select），
  整卡 `mousedown` 会把这些点击吞掉——第一版就是这么错的，e2e 直接抓到"拖了但没动"。
- **连线两条路**：从节点右侧圆点拖到另一个节点；或者点一下圆点、再点目标节点
  （触屏、手抖、Playwright 都更吃这一套）。
- **点连线 → 设置面板**：「谁可以做（任一）」+「什么情况下才能做（全部）」两栏，
  外加"删除这条"。
- **踩到的坑（自己写的 bug，记下来防复发）**：最初 `mouseup` 就把"连线中"状态清掉，
  而浏览器在"按下在 A、松开在 B"时会把 `click` 派发到**共同祖先**（画布），
  于是画布先清状态、目标节点的 click 再执行已经晚了——表现是"拖了半天没连上"。
  改成：`mouseup` 只结束拖动，点空白才放弃连线。

### 前提条件：第一条是「验收标准全部勾完」

- **两类条件分开**：`conditions` = 谁可以做（**任一命中**即可，原有语义不变）；
  新增 `prerequisites` = 什么情况下才能做（**必须全部满足**）。
  混在一个字段里用 OR 语义，就会出现"管理员绕过验收标准"，等于没配。
- **`ACCEPTANCE_DONE`**：解析 `issue.acceptanceCriteria`，有没勾完的就拒绝，提示
  「还不能进入「已完成」：验收标准还有 2 项没勾完（共 2 项）」。拦的时候把数说清，
  而不是"条件不满足"。
- **一条验收标准都没写的工作项不受这条限制**：否则不写验收标准的老任务会永远推不动，
  那不是严格，是把流程变成死路。这一条在文档与界面上都写明。
- **`GET /api/workflow/transitions` 增可选 `issueId`**：给了才提前算得出"还差几项"，
  不给就只能对"谁可以做"下结论（老调用方照旧）。看板拖拽被拦时前端会带上它，
  于是拦下来的那句话是准确的数字，不是猜的。
- **模板不默认加这条前提**：默认套用会让所有项目立刻被卡住。要收紧，自己在连线上加。

### BUG-121: 设计器里的「终态」复选框勾了不生效 [Medium]

- **现象**：设计器每个节点有个「终态」勾选框，勾了之后看板/工作台的"终态"判定完全不变。
- **根因**：两套口径。看板与工作台判终态用的是 `BoardColumnRules.isTerminalName(columnName)`
  （列名含「完成」或 `done`），而工作流配置里的 `isTerminal` **只被用于"至少一个终态"的校验**。
  勾选框改的是后者，看起来能改行为，其实什么都没有。
- **修复**：勾选框删掉，改成只读徽标（按同一口径判定）；保存时按同一口径回填 `isTerminal`，
  校验照旧。说明文字写清「终态判断与看板一致（列名含「完成」或 done）」。
- **教训**：一个可以点、但不影响任何行为的控件，比没有这个控件更糟——
  用户会以为自己改了规则，然后在看板上被现实打脸。

### 验证

- **后端 `mvn test`：214 项全绿**（`WorkflowServiceTest` 25 → 32，新增 7 项：
  自由节点投影建列、`nodeKey` 归一化与连线两端对齐、连线指向不存在节点被拒、
  验收标准未勾完被拦/全部勾完放行/没写验收标准不拦、可用转换里带上前提原因）。
- **新 e2e `workflow-canvas.mjs`：10 项全绿**
  ① 设计器是画布（卡片 + 连线都画出来了）② 拖节点坐标真的变
  ③ 新节点可以先不绑列（卡片写明"保存后自动建列"）④ 从圆点拖到另一节点连出一条线
  ⑤ 点连线能加前提（面板两栏）⑥ 保存时自动建列并**明确提示建了哪一列**
  ⑦ 前提存下来了（`prerequisites` 含 `ACCEPTANCE_DONE`）⑧ 看板上真的多了这一列
  ⑨ 验收标准没勾完时拖不进「已完成」（提示含"还有 2 项没勾完"，卡片留在原列）
  ⑩ 勾完之后同样的拖拽顺利通过。收尾把工作流恢复原样、删掉自动建的列。
- **回归**：`workflow-guard.mjs` 8 项全过（选择器改到 `[data-workflow-canvas]`，
  断言语义没变：节点数 = 责任人下拉数）。
- **全量**：`node e2e/run-all.mjs --probes` → **14 套 142 条 + 3 探针全绿**（退出码 0）。
  实测确认收尾干净：看板仍是 待办/进行中/已完成 三列，STORY 工作流 4 条规则、0 条前提。

---

## v2.21.0 — Redis 真的用起来了：跨实例在线状态与实时广播（关闭 KNOWN-002）(2026-11-26)

> KNOWN-002 一直写着"Redis 已引入但没实际使用"。这一轮查下来，情况比记录里更彻底：
> `MimoApplication` 把 `RedisAutoConfiguration` 排除了，所以 `StringRedisTemplate` 这个 bean
> **从来不存在**；两处 `@Autowired(required = false)` 的注入永远是 null，
> `redisTemplate != null` 的守卫永远不成立——所谓"单设备登录 Token 校验"从来没跑过。
> 而 WebSocket 用内存简单 broker，多实例部署时在线人数与消息各算各的，且**没有任何提示**。

### 收口 KNOWN-002：可切换的在线状态与广播

- **抽出 `PresenceStore`**：`connect / disconnect / touch / onlineUserIds / isOnline / onlineUserCount`
  外加 `name()` / `shared()`。原来那堆 `ConcurrentHashMap` 原样搬进 `InMemoryPresenceStore`
  （行为不变），新增 `RedisPresenceStore`。
- **Redis 键与 TTL**：`mimo:presence:sess:{sessionId}` = userId（90s）、
  `mimo:presence:user:{userId}` = SET(sessionId)（90s）、`mimo:presence:online` = SET(userId)。
  本实例每 30 秒心跳续期一次；心跳发现 TTL 已过期会**重新登记**（`touch` 收的是「会话 → 用户」映射，
  就是为了自愈）。读在线列表时顺手摘掉索引里的死键，免得越积越多。
- **为什么用 TTL 而不是"断线就删"**：进程被杀、网络闪断时根本收不到 DISCONNECT，
  只靠删除会让在线人数只涨不跌。TTL + 心跳保证"最长 90 秒收敛"，
  代价是刚断线的一小段时间可能多算——比永久多算一个人强。
- **`RealtimeBridge`**：`WebSocketService` 不再直接调 `SimpMessagingTemplate`。
  `LocalRealtimeBridge` = 原来行为；`RedisRealtimeBridge` = 本地先投一次 + 发布
  `{origin, destination, payload}` 到 `mimo:bus:realtime`，各实例收到后投给自己的订阅者，
  **origin 等于自己的直接丢掉**（否则本机用户会收到两遍，表现为"聊天消息重复"）。
  payload 用 Spring 那个 `ObjectMapper` 序列化，日期格式与本地投递一致。
- **装配方式**：`RedisAutoConfiguration` **仍然排除**，连接工厂/模板由 `RealtimeRedisConfig`
  按 `mimo.realtime.*` 自己建；`mimo.realtime.store=auto`（默认）启动时探一次 Redis（300ms 超时），
  通就用 Redis、不通就用进程内。两个配置类靠互斥条件（`RedisReachableCondition` +
  `RedisUnreachableCondition`）装配，不用 `@ConditionalOnMissingBean`——后者取决于配置类解析顺序，
  顺序一变就是"两套 bean 都在"或"一套都没有"。
- **降级要说出来**：Redis 一旦抛异常（连不上/超时/命令超时 500ms），`RedisPresenceStore`
  标记 degraded、之后读写走进程内表、`shared()` 变 false；接口多返回
  `presenceStore` / `presenceShared` / `presenceNote` 三个字段，团队页写「N 人在线（仅本实例）」
  + 一个说明图标。**看不见"准不准"的数字，比看到一个不准的数字更糟**——这是 KNOWN-013/025 同一类病。
- **单设备登录显式化**：接上 Redis 后 `StringRedisTemplate` 真的存在了，原来静默跳过的校验会突然生效，
  同账号在两个浏览器登录会互相踢掉（开发调试与 e2e 立刻全崩）。加 `mimo.security.single-device-login`
  开关，默认关，注释里写明原因。
- **顺手修掉的两个构建/配置坑**（见下方 BUG-119 / BUG-120）。

### BUG-119: `mvn clean package` 产出的是瘦 jar，启动报 "no main manifest attribute" [Medium]

- **现象**：`mimo-app/pom.xml` 声明了 `spring-boot-maven-plugin`，但 `mvn clean package -DskipTests`
  只产出 0.9MB 的普通 jar；仓库里那个 69MB 可运行 jar 是当初手工跑 `spring-boot:repackage` 得来的，
  所以"照文档打包"其实拿不到能 `java -jar` 的东西。
- **根因**：`spring-boot-starter-parent` **不会**自动给你加 `repackage` 执行（那是 Spring Initializr
  生成项目时才写的），只声明插件不绑执行就等于没接上 package 阶段。
- **修复**：在 `mimo-app/pom.xml` 显式加 `<executions><execution><id>repackage</id><goals><goal>repackage</goal></goals>
  </execution></executions>`。现在 `mvn clean package -DskipTests` 直接得到 69MB 可运行 jar，
  且只有 app 模块被 repackage（common/system 保持普通 jar）。
- **教训**：打包配置也要按"跑一遍文档里的命令"验证，不能只看"以前能跑起来"。

### BUG-120: 误用 `spring-boot:repackage` 直接把依赖模块打成空壳 jar [High]

- **现象**：为了补上 BUG-119，我先手工跑了 `mvn ... package spring-boot:repackage`（没加 `-pl`），
  结果 goal 作为 `default-cli` 在所有模块上执行：`mimo-common` 没有 main class，
  repackage 失败并把 `mimo-common-1.0.0-SNAPSHOT.jar` 替换成 **22 字节的空壳**（原内容进了 `.jar.original`），
  随后 `mimo-app` 打出来的胖 jar 里缺 `BOOT-INF/lib/mimo-common`，启动时报
  `NoClassDefFoundError: com/mimo/common/AuditLog`。
- **根因**：`default-cli` 的 goal 会对 reactor 里每个模块都执行一遍，而 `repackage` 只对"有 main class 的
  可执行模块"成立。
- **修复**：`mvn clean package` 重跑整个 reactor（不只是 app），并确认 `mimo-common` 10KB、
  `mimo-system` 36KB、`mimo-app` 69MB；以后只在 `-pl mimo-app` 上跑 repackage。
- **教训**：`mvn <goal>` 在聚合工程里的作用范围是"每个模块"，不要拿它当单模块命令用。

### 验证（真机双实例，不是 mock）

- 起了两个后端（:8080 / :8081）共用同一个 MySQL 与 Redis，用 STOMP 客户端连 **B** 实例，然后：
  - 问 **A** 实例的 `/api/teams/1/presence` → `onlineUserIds` 里出现 B 上的那个用户（跨实例共享）；
  - 通过 **A** 实例发团队聊天 → 连在 **B** 上的客户端收到同一条消息（跨实例广播）；
  - 关闭客户端 → A 看到的在线数回落（DISCONNECT 立即清理）。
  - 脚本：`e2e/two-instance-presence.mjs`（5 项）。
- **反向对照**：把探针用的实例改成 `MIMO_REALTIME_STORE=memory` 再跑一遍，
  "跨实例共享"与"跨实例广播"两项**按预期不成立**（`--local` 模式）——
  证明上面测到的是真共享，而不是巧合或单机路径。
- 界面口径：新增 `e2e/presence-source-label.mjs`（6 项），用拦截接口的方式覆盖两种口径：
  `presenceShared=false` 时文案必须出现「（仅本实例）」+ 说明图标，`true` 时不许出现。
  实测文案：`2 人在线（仅本实例） · 4 位成员` / `2 人在线 · 4 位成员`。
- **TTL 与心跳实测**（临时脚本挂一个真实页面，不进仓库）：页面保持打开 110 秒，
  `/teams/1/presence` 每 10 秒采样一次，`onlineCount` **全程为 1**（超过 90 秒 TTL 仍在线，
  说明 30 秒心跳确实把 session 键续上了）；页面被强杀后 `mimo:presence:*` 在约 10 秒内清空
  （走 WebSocket 关闭 → `SessionDisconnectEvent`），不会留下长期在线的人。
  过程中差点误判一次：先看 `mimo:presence:online` 里还留着 userId、而 `redis-cli --scan` 又返回空，
  差点登记成"索引泄漏"——实际是这个 Redis 5.0 的 `--scan` 在 PowerShell 下没匹配到，
  换 `keys` 一看键都在，且那条残留属于用户自己开着的浏览器会话。教训：排查用 `KEYS` 复核，别只信一次 `SCAN`。
- 后端 `mvn test`：**207 项全绿**（新增 15 项：`PresenceServiceTest` +3 委托与心跳、
  `RedisPresenceStoreTest` 7 项键与 TTL 契约及降级、`RedisRealtimeBridgeTest` 5 项含"自己的消息必须丢掉"）。
- 全量 e2e：`node e2e/run-all.mjs --probes` → **13 套 132 条 + 3 探针全绿**（退出码 0，Redis 模式下跑）。

---

## v2.20.1 — 全员任务流：分页、服务端筛选、7 天趋势（关闭 KNOWN-025）(2026-11-25)

> 上一版把"全员任务流"做出来了，但它是**一次把所有成员的所有任务铺开**：
> 团队一大，首屏就是一堵墙，而且看不出"上周谁在忙、这周是不是更快了"。
> 这一轮补的就是这两件事，但做着做着发现分页会把原来的筛选**变成假的**——
> 那是这轮真正的收获。

### 收口 KNOWN-025：分页 / 筛选 / 趋势

- **分页在服务端**：`GET /api/workbench/team` 新增 `memberPage` / `pageSize`（默认 8，上限 30）
  与 `taskLimit`（每人最多带回几条任务，默认 6，上限 20）。前端切页不算分页——
  请求照样把全量数据拉下来，只是"看起来分页了"。切页顺序是**先筛选 → 再排序 → 最后切页**，
  所以第一页永远是"最该管的几个人"。
- **筛选与排序也搬到服务端**（`keyword` / `only` / `sort`）。这是做分页时连带发现的真问题：
  以前筛选按钮上的"有逾期 3"是拿**当前页 8 个人**算的，点进去可能只看到 1 个人。
  现在筛选按钮不显示条数，改由分页文案写"筛出 N / 全队 M"，分母不再骗人。
- **概览数字永远按全队算**，不受筛选影响：否则筛一下"空闲"，顶上的"未完成/逾期"
  就变成空闲成员的合计，看着像全队突然轻松了。
- **任务截断与计数分离**：`tasks` 受 `taskLimit` 限制，但 `taskTotal` / `openCount` /
  `overdueTaskCount` 一律按全部任务算——拿被截断的列表去算负载，标签就会说谎。
  界面在被截断的成员卡下写"还有 N 项没显示（共 M 项）· 点击展开"，展开到上限后差额会继续如实显示。
- **7 天趋势**（`trend` / `trendNote`）：数据取自 `activity_logs` 的**真实事件**——
  新建 = `CREATE`，完成 = `MOVE` 且目标列是终态列。**故意不用 `issues.updated_at` 近似**：
  项目没有单独的完成时间字段，拿更新时间冒充会在"改个标题"时虚增完成数。
  口径（含"列改名后更早的事件可能统计不到"）随接口下发，界面写在图下面。
- **判定只写一处**：新增 `util/BoardColumnRules`，看板拖拽的"终态列"判断与趋势统计共用它。
  以前这个判断是 `BoardService` 的私有方法，别处要用只能再抄一遍（与 BUG-115/117 同一类毛病）。
- 修掉两个自己写出来的问题：
  1. `vo.setMembers(streams)` 残留在分页代码之后，会把分页结果覆盖成全量——
     页码在变、数据没切，典型的"看着分页了其实没分"。
  2. 新按钮把 `--color-primary-solid` 当**文字色**用，暗色下压卡片只有 2.82:1；
     主题审计当场抓到（与 BUG-111 同一类）。改用随主题提亮的 `--color-primary`。

### 验证

- 后端 `mvn test`：**192 项全绿**（新增 5 项：分页切页与越界夹取、任务截断而计数不截断、
  服务端筛选与排序、趋势只数真实 MOVE 事件、事件描述解析）。
- e2e `admin-flow`：**26 条全绿**（新增 6 条：服务端分页真的切了数据、翻页换人、
  截断但计数不变、筛选在服务端生效、7 根趋势柱与口径脚注、分页文案"第 x/y 页 · 共 N 人"）。
- 全量回归：`node e2e/run-all.mjs --probes` → **12 套 126 条 + 3 探针全绿**（退出码 0）。
- 实测数据（开发库）：趋势 11-20 新建 13 / 完成 5、11-24 新建 35、今天新建 32 / 完成 1；
  柱高按当周最大值归一（35 → 42px，17 → 20.6px，0 → 2px 基线）。
- 暗色对比度实测：趋势脚注 4.34:1、日期 4.34:1、标题 16.3:1、分页文案 4.76:1；
  `theme-audit` 亮暗两套各 14 页：浅色块 0 / 低对比 0 / 小于 12px 0。

---

## v2.19.8 — 管理员视角：身份看得见、全员任务流、任务详情抽屉 (2026-11-24)

> 用户要求：「管理员账号要和普通账号突出区别，他的任务列表和看板可以看到所有成员的任务流，
> 然后点击的话可以看细致的具体任务，我希望把这个功能做好一点，具体动画和流程精美一点。」
>
> 这一轮之前，"是不是管理员"这件事在界面上**零痕迹**：顶栏只看得到用户名，
> 管理员和普通成员长得一模一样；而"我的任务"只显示分给自己的，
> 管理员想知道"每个人手上有什么、卡在哪"，只能一个个问或者点进每个看板翻。

### 管理员身份：从"没有痕迹"到"一眼认得出"

- 新增 `components/common/AdminBadge.vue`：盾牌图标 + 琥珀渐变 + 入场时一道微光（`prefers-reduced-motion` 下不闪），
  `quiet` 变体用于列表里大量出现的地方。
- 顶栏用户名旁边显示徽标（`系统管理员` / `团队管理员`），头像加一圈金色描边；
  工作台 Hero 也显示一次——**这样"我能看全员任务流"才有人知道**。
- 判定口径与后端口径一致（旧 `role` 字段 / RBAC `role.manage` / `team.manage`），
  但前端只用来决定显示，真正的权限在后端（前端藏起来不等于安全）。
- 团队页成员列表、全员任务流的成员列也复用同一个徽标，语言统一。

### 全员任务流（`GET /api/workbench/team`）

- 范围三条口径写在 `WorkbenchService#getTeamWorkbench` 的 Javadoc 里：
  **系统管理员看全部团队 / 团队管理员只看自己管理的团队 / 成员包含"手上没活的人"**。
  第三条是刻意的：空闲本身是信息，团队 3 人里 2 人没活，管理员得知道。
- 返回：`summary`（成员数、在线数、未完成、进行中、逾期、已完成、**未指派**）
  + 每人一条 `MemberStreamVO`（负载等级 + 一句话负载依据 + 排序好的任务）。
- **负载标签给依据**：`OVERLOADED / BUSY / NORMAL / IDLE` 不只是上色，还带
  `loadReason`（"已有 2 项逾期，未完成 8 项"）；逾期权重最高——一件事逾期了，数量多少都无所谓。
- 性能：工作项、项目、迭代、前置依赖、在线状态各查一次，**不是每人一次**
  （10 人团队按人查就是 40 次往返；管理员每刷一次页面都要付这个代价）。
- 未指派任务单独一栏并排在成员列之前：那是"没人认领但必须有人做"的一类。

### 前端：三个人一起看的东西，动画要"有信息量"

- `components/workbench/TeamFlowBoard.vue`：成员列网格，**交错入场**（每列 70ms、每张任务卡 40ms），
  负载条宽度 = 相对最忙那个人的比例（"谁堆活"一眼可比），逾期任务红底 + 左侧色条按负载分级。
- 工具条：成员/任务搜索、`全部 / 有逾期 / 进行中 / 空闲` 筛选（带人数）、`按负载 / 按姓名 / 按逾期` 排序。
- 工作台面板在「全员」视角下**占满整行**（`grid-column: 1 / -1`）：按人分列放不进半栏。
- `components/issue/TaskDetailDrawer.vue`：右侧抽屉展示单个工作项——类型/编号/标题/状态/优先级/
  逾期天数/故事点/标签、6 个字段格、Markdown 描述、验收标准（完成度）、缺陷信息、子任务、
  底部「在项目里打开」出口。加载时是骨架 → 内容分段淡入，**不跳页**（判断完直接看下一个人）。
- 看板：管理员多一个「全员泳道」开关（按指派人分泳道本来就是"看全员任务流"的办法，但没人知道），
  用金色描边与普通筛选项区分。

### BUG-110: 详情抽屉按 Esc 关不掉 [Low]

- **文件**: `frontend/src/components/issue/TaskDetailDrawer.vue`
- **现象**: e2e 里鼠标点开抽屉后按 Esc 没反应（点关闭按钮正常）。
- **根因**: Element 抽屉自带的 `close-on-press-escape` 是挂在**抽屉容器**上的 keydown；
  用鼠标点完卡片后焦点不在容器内，按键收不到。
- **修复**: 打开时在 `window` 上挂 `keydown` 捕获监听、关闭/卸载时摘掉，Esc 一定生效。
- **教训**: 依赖组件库的快捷键时，先确认真实焦点在哪；UI 用例要点"用户实际的点击顺序"。

### BUG-111: 统计卡标签压在淡色底上只有 2.95:1 [Low]

- **文件**: `frontend/src/components/workbench/TeamFlowBoard.vue`
- **现象**: 亮色下"进行中"统计卡的标签文字与淡紫底对比度 2.95:1，低于 3:1 门槛。
- **根因**: 标签用了 `--text-muted`（亮色 `#7c8798`），而卡片底是 `--color-primary-lighter` 淡紫。
- **修复**: 标签改用 `--text-secondary`；暗色不变（暗色下 muted 本来就够）。
- **教训**: "淡色底 + 弱化文字"是最容易掉到 3:1 以下的组合，新卡片一律用 secondary。

### BUG-112: 在线人数统计用了两套口径，单测里恒为 0 [Low]

- **文件**: `backend/mimo-app/src/main/java/com/mimo/service/WorkbenchService.java`
- **现象**: 新写的单测断言 `summary.onlineMemberCount = 1` 失败，实际 0。
- **根因**: 成员循环里用 `presenceService.filterOnline(...)` 算在线集合，而 summary 又调用了一次
  `countOnlineAmong(...)`；后者的 mock 没打桩，于是返回 0 —— 同一次请求里问了两遍在线状态。
- **修复**: 只调一次 `filterOnline`，summary 用 `onlineUserIds.size()`。
- **教训**: 同一个事实在一个方法里问两次，就会出现"两处数字不一样"的隐患；单测先抓到了。

### 用例自身写错的三处（补记，不算 BUG）

第一版 `e2e/admin-flow.mjs` 有 3 条 FAIL，全是**用例写错**，不是产品 bug：

| 断言 | 错在哪 | 改法 |
|---|---|---|
| 管理员顶栏有徽标 | 登录后立刻数 `.admin-badge`，而徽标要等 userInfo/权限码回来 | `waitFor({ state: 'visible' })` 最多等 10 秒 |
| Esc 能关掉抽屉 | 关闭后 `el-drawer` 内容仍留在 DOM（只是隐藏），`count() === 0` 永远不成立 | 判 `isVisible()` |
| 普通成员被拒（403） | 断言 HTTP 状态码；本项目业务错误用**响应体 `code`** 表达（HTTP 仍是 200） | 断言 `body.code === 403` |

第三条尤其容易误判：`GlobalExceptionHandler` 对 `BusinessException` 返回 HTTP 200 + `code`，
所以"越权被挡住"在浏览器 Network 面板里看不出红色。这一点也写进了 `AGENTS.md` Decision Log。

### 新增验收用例：`e2e/admin-flow.mjs`（15 条）

身份徽标（管理员有/普通成员没有）、`我的 / 全员` 切换、成员列数 = 接口人数、
概览数字与接口一致、点卡片开抽屉且标题一致、抽屉字段非空、Esc 关闭、
普通成员调接口被拒（`code=403` + 说明）、
以及**新界面自己的可读性**：全员视图与抽屉在亮色/暗色下均无低对比文本、无横向溢出（两种主题各量一次）。

那条对比度检查当场抓到了 BUG-111；这条用例今后就是这批 UI 的回归网。

### BUG-113: 团队管理员（旧字段）看不到管理员入口——功能"做了但等于没做" [High]

- **文件**: `frontend/src/views/Dashboard.vue`、`components/layout/MainLayout.vue`、`views/ProjectBoard.vue`
- **现象**: 用户看到成品后直接说"**管理员账号的刚刚给你说的功能你没有给我实现啊**"。
  实测三个开发账号：`admin` 有徽标有切换、`lisi` 有、**`zhangsan` 什么都没有**，
  但 `GET /api/workbench/team` 对 zhangsan 返回 `scope=TEAM`（后端放行）。
- **根因**: 前端自己拼判定：`userStore.isAdmin || has('role.manage') || has('team.manage')`。
  zhangsan 是 `users.role = ROLE_MEMBER`、RBAC 里没有角色，但
  `team_members.role = ROLE_ADMIN`（v2.7 之前的旧字段）—— `AccessControlService` 认这条旧路径，
  前端看不到它，于是把入口整个藏了。**判定在两处各写一遍，必然对不上。**
- **修复**: 判定收敛到后端一处 —— `AccessControlService#resolveAdminScope(userId)` 返回
  `SYSTEM / TEAM / NONE`，写进 `/api/user/profile` 与登录响应的 `adminScope` 字段；
  前端 `store/user.ts` 只读这个结论（`isManager` / `managerLabel`），
  工作台、顶栏、看板三处入口全部改读它，前端不再自己拼权限码。
- **教训**: ① 这类"前端判断能力、后端判断权限"的地方，前端**必须只读后端结论**，
  否则后端每加一条兜底路径（旧字段、白名单、迁移开关），前端就会多一处说谎；
  ② 自测账号要覆盖"权限来源不同的账号"：admin（旧字段）、lisi（RBAC）、zhangsan（旧字段团队级），
  只测 admin 会漏掉 zhangsan 这种。
- **回归**: `e2e/admin-flow.mjs` 新增 2 条（旧字段团队管理员有徽标与入口、切全员能看到成员列且
  `scope=TEAM`），共 17 条；三个账号的实测结论写进用例注释。
- **顺带修的可发现性**：第一版入口只放在「我的任务」面板标题里，用户实测"看不到这个功能"。
  Hero 区补一个金色「全员任务流」按钮（点了滚到面板并切视角），并把用例改成**从 Hero 按钮进入**
  （而不是点面板里的开关）—— 如果哪天这个按钮没了，用例会红。合计 18 条。
### BUG-114: 抬字号"浮出水面"的低对比 tag 没同步修 + 新组件缺键盘焦点环 [Medium]

- **文件**: `styles/global.css`、`styles/variables.css`、`components/workbench/TeamFlowBoard.vue`、
  `components/issue/TaskDetailDrawer.vue`、`views/Dashboard.vue`、`views/ProjectBoard.vue`
- **现象**: 把字号从 11/11.5px 抬到 12px 后，`theme-audit` 报出亮色 `el-tag` 的 info 浅 tag
  （`待开始`/`草稿`，`#909399` on `#f4f4f5`）2.8:1、danger 实心 tag（`高风险`，白字压 `#f87171`）2.77:1；
  同时发现新组件的按钮类控件（`flow-task` / `team-flow__chip` / `admin-scope__option` /
  `dash-hero__admin-entry` / `board__admin-flow`）`outline: none`，键盘 Tab 走过去看不见。
- **根因**: ① 这些 tag 以前 11.5px 小于体检阈值所以没被报 —— 抬字号让它们"浮出水面"，
  但我只改了字号、没回头查对比度；② 新组件只写了 `:hover`，漏了 `:focus-visible`。
- **修复**: ① `--el-color-danger`/`--el-color-error` 亮暗统一压到 `#dc2626`（白字 4.6:1），
  亮色 `--el-color-warning` 从 `#fbbf24`（亮黄压亮底 1.56:1）压到 `#b45309`（深棕黄 4.6:1），
  暗色块保留亮黄（深底要亮字）；info 浅 tag 文字从 `#909399` 抬到 `#64748b`（4.3:1）。
  ② 迭代页"进行中"徽标 `#10b981` on 浅绿底 2.31:1 → 压深到 `#059669`（4.5:1）。
  ③ 新组件（TeamFlowBoard / TaskDetailDrawer / Dashboard / ProjectBoard）所有可点控件
  补 `:focus-visible` 键盘焦点环。
- **教训**: "一处改、多处消"的操作（全局抬字号）会改变被体检命中的元素集合 —— 改完必须立刻
  重跑体检，不能只跑自己改的那几个组件。这次 theme-audit 全站重扫揪出了 4 条隐藏低对比
  （info tag / danger 实心 tag / warning 文字 tag / sprint 进行中徽标）。
- **回归**: `theme-audit` 亮/暗两套主题 0 低对比 / 0 浅色块；小字从 54 处降到 32 处。
### BUG-115: 管理员在成员的任务上"操作按成员逻辑"——写门槛比读门槛严 [High]

- **文件**: `backend/.../service/IssueReviewService.java`、`IssueChangeRequestService.java`、
  `frontend/src/components/issue/governance/IssueReviewPanel.vue`
- **现象**: 用户原话："**管理员账号点击全员工作流进入成员的项目面板后，进行操作怎么是成员的逻辑？**"
  实测（admin 打开 lisi 负责的任务）：详情面板里明写着
  **「只有任务负责人（lisi）可以提交验收」**，管理员被当成普通成员挡住；
  接口层同样返回 `code=403 只有任务负责人可以提交验收`。
- **根因（两条口径打架）**:
  1. **读门槛**在 `ProjectAccessService`：系统管理员 / 团队成员 / 团队管理员三者任一即可；
     **写门槛**却各自实现一遍，`IssueReviewService` 与 `IssueChangeRequestService` 里都只认
     `team_members` 有一行 —— 于是管理员"能看进去，一动手就被拦"，且系统管理员看别的团队时
     连写都进不去。
  2. **同一条治理链上两套规则**：同一个 `IssueReviewService` 里，「验收」分支给了管理员逃生口
     （`isAdmin`），「提交验收」分支没给。成员休假时管理员连代提交都做不到。
- **修复**:
  1. 两个 Service 的 `assertProjectMember` 改为委托 `ProjectAccessService.requireProject(...)`，
     写门槛与读门槛合成一个口径（单测用 `verify` 锁住"必须走统一入口"）。
  2. `submit()` 抽出 `assertCanSubmit(issue, submitterId)`：负责人 **或** 管理员（系统管理员 /
     项目负责人 / 团队管理员）都能提交，报错文案改成"只有任务负责人或管理员可以提交验收"。
  3. 前端 `IssueReviewPanel` 的 `isAdmin` 补上 `userStore.isManager`（后端算好的 `adminScope`）——
     旧字段兜底的团队管理员在 RBAC 里没有 `team.manage`，只看权限码会被判成普通成员（同 BUG-113）。
- **刻意保留**: 管理员代提交后**不能自己验收**（`submitterId == userId` 直接拒），职责分离不变；
  也就是说管理员代提交后要由报告人/另一位管理员验收。
- **回归**: 新增单测 `IssueReviewServiceSubmitGateTest` 7 条（负责人/普通成员/系统管理员/
  项目负责人/团队管理员/未指派两例/门槛委托）；`e2e/admin-flow.mjs` 新增 1 条
  （从全员流点成员任务 → 在项目里打开 → 「提交验收」可点且无拦截说明），共 19 条。
- **教训**: "能看见但动不了"是最难自证的一类缺陷 —— 读接口通、界面正常渲染，只有真去点一下才暴露。
  **凡是 `isXxxMember()` 这类判定，只能有一个入口**；再次验证了"同一件事两处各写一遍必然对不上"。
### BUG-116: 全站还剩 106 处 <12px 小字（历史遗留），抬字号又暴露两处布局问题 [Low]

- **文件**: 26 个文件、106 处 `font-size` 声明（`CalendarView` 19 / `TeamDetail` 10 / `SprintView` 10 /
  `AiChatPanel` 8 / `Dashboard` 8 / `ProjectBoard` 7 …）
- **现象**: 上一轮（BUG-114）只收了新组件与常见组件，实测各页仍有 9–11.5px 的文字：
  看板概览标签 11px、项目概览动态时间 11px、日历格子 11px、等级/角色管理 11.5px、
  日历时刻侧栏甚至 9px。
- **修复**: 一次性把 `9 / 9.5 / 10 / 10.5 / 11 / 11.5px` 全部抬到 12px（106 处），
  然后用"裁切探针"（`overflow: hidden` 且 `scrollHeight/scrollWidth` 超出）逐页验证是否撑坏：
  13 个真实路由 **小字 0 / 页面横向溢出 0**，只剩两处被裁切。
- **抬字号暴露的布局问题（顺手修）**: 团队详情「关联项目」卡片里的删除按钮原本是
  `opacity: 0` —— 看不见但**仍占 ~60px 宽度**，把项目名挤到 46px；字号一变大，省略号更明显。
  改成悬停时绝对定位浮在右上角（`pointer-events` 跟着回收），项目名可用宽度 46px → 83px。
  余下 1 处是超长项目名（"示例项目：移动端改版"）在 185px 卡片里的正常省略号，不再处理。
- **教训**: ① 全局改字号这类"一处改、多处"的操作，必须配一个**布局探针**（是否裁切、是否横向溢出），
  只看小字数量归零不算通过；② `opacity: 0` 的按钮仍是布局成员 —— 这是"看不见的占位"，
  比 12px 字号更值得修；③ 探测脚本要覆盖**真实路由**（`/projects/1/sprints` 而不是 `/sprints`），
  否则路由兜底重定向会让你误判"这个页面没问题"（我第一次就踩了，四个页面全部量成同一个页面）。
- **回归**: 13 页小字 0；`theme-audit` 亮暗 0 低对比 / 0 浅色块；e2e 7 套 66 条全绿。
### BUG-117: 十几处"自己实现的写门槛"口径不一致——管理员进别人的团队能看不能动 [High]

- **文件**: `ProjectAccessService`（新增 3 个判定方法）+ 9 个 Controller/Service：
  `BoardController`、`IssueController`、`IssueGovernanceController`、`RagController`、
  `DeliveryAnalyticsController`、`WorkflowController`、`SprintController`、`TeamController`、
  `SprintPlanningService`、`WikiService`、`WorkLogService`（4 处）、`IssueReviewService`
- **现象**（BUG-115 的同族问题，这次是系统性排查出来的）:
  1. **系统管理员进别人团队 = 403**：`SprintController`、`TeamController` 的判断是
     "团队成员 **或** 团队管理员"，漏了系统管理员 —— 而项目/看板接口是放行的，于是
     "能进项目，打不开迭代、看不到团队页"。
  2. **注释和代码直接矛盾**：`WikiService.requireMember` 注释写"含系统/团队管理员"，
     代码只放行了系统管理员，团队管理员进不去知识库。
  3. **团队管理员看不到待验收**：`IssueReviewService.pendingReviews` 先用
     `isTeamMember` 过滤，不在成员表里的团队管理员直接被 `continue` 掉。
  4. **删别人的工时**只有"创建人或团队管理员"，系统管理员反而删不掉。
- **根因**: 同一个判断题（"这人能不能动这个项目"）被 11 个地方各写一遍，
  每次漏一个角色。BUG-115 修了两个，这次把剩下的全部收敛。
- **修复**: `ProjectAccessService` 增加三个**判定用**（不抛异常）方法，成为唯一口径：
  | 方法 | 口径 | 用在哪 |
  |------|------|--------|
  | `canAccessProject(projectId, userId)` | 系统管理员 / 团队成员 / 团队管理员 | 看板、任务、工作项治理、知识库、交付分析、工作流、迭代规划、工时 |
  | `canAccessTeam(teamId, userId)` | 同上，按团队 | 团队详情 |
  | `canManageProject(projectId, userId)` | 系统管理员 / 项目负责人 / 团队管理员 | 删除别人的工时等"管理层"动作 |
  各调用点保留自己的错误文案（"无权操作此看板"…），只把判定换掉。
- **刻意不动**: 团队聊天（`ChatController`，成员私聊不该被管理员随便翻）、
  建/改/删项目与团队加入审批（`ProjectController`/`ApprovalController`，本来就该是团队管理员）。
- **回归**: `ProjectAccessServiceTest` 由 3 条扩到 **9 条**（系统管理员不在团队里、团队管理员不在成员表里、
  外人、项目不存在、团队读、项目管理层）；`WikiServiceTest`/`SprintPlanningServiceTest`/`AccessControlTest`
  改成注入**真实**的 `ProjectAccessService`，避免"测的是 mock 不是规则"。后端 **187 项**全绿。
- **现场双向验证**（真库）：临时建团队 39 + 项目 43，把 admin 从 `team_members` 删掉后
  以系统管理员身份请求 5 个接口全部 `200`；同一批接口换外人账号全部 `403`。
  验证数据与迁移文件 `e2e/cleanup-bug117.sql` 已清理（projects/teams/columns/workflows/wiki 全 0）。
- **教训**: ①"能看不能动"和"能动看不到"是一对，只修一边必翻车 —— 收敛到**唯一入口**才根治；
  ②注释不是契约，"注释说含团队管理员"这种地方最该当成缺陷线索；
  ③单测里如果注入的是 mock，测的是调用形状，不是规则本身；关键判定要用真实实现。
### BUG-118: e2e 套件之间共享同一个库，`admin-flow` 假设"最后一位成员有任务"——单独跑绿、连跑必红 [Low]

- **文件**: `e2e/admin-flow.mjs`、新增 `e2e/run-all.mjs`、`.github/workflows/e2e.yml`
- **现象**: 把 12 套 e2e 串起来跑（为了接 CI），`admin-flow` 第 19 条
  `Timeout waiting for .member-stream >> .flow-task` 超时；单独跑立刻通过。
  同一轮 `workflow-guard` 也红了一次，之后再跑两次都绿。
- **根因**: 用例取 `.member-stream` 的**最后一个**当"有人有任务的成员列"。
  而全员任务流按成员列表顺序渲染 —— `admin-flow` 自己会注册 `e2e-flowmember*`、
  `core-flows`/`authz` 也会注册临时账号，这些**空闲成员排在最后**，
  于是挑中的那一列是空的，等一个永远不出现的卡片。
  换句话说：**套件不是彼此独立的**，它们共享一个库；谁先跑决定了后者看到的成员顺序。
- **修复**:
  1. 判定改为"挑真正带任务卡片的成员列"（`filter({ has: .flow-task })`），并新增一条检查
     `全员流里至少有一个成员带着任务卡片`——不静默跳过，没有就判失败并打印列数。
  2. 新增 `e2e/run-all.mjs`：一条命令跑全部套件 + 3 个探针，汇总检查点，失败打印输出尾部，
     **有失败退出码 1**（可直接当 CI 判据）；`--only` / `--probes` / `--base` / `--api` 可调。
  3. 新增 `.github/workflows/e2e.yml`（MySQL service + 起前后端 + 跑 `run-all.mjs`）。
- **诚实声明**: CI 配置**没有在真实 GitHub runner 上跑过**（本机无此能力），
  本地用同一条命令验证过两轮全绿；`run-all.mjs` 本身的正/负向行为都验过
  （坏地址 → 退出码 1 且打印 `ERR_CONNECTION_REFUSED`）。
- **数字更正**: 之前文档一直写"e2e 7 套 66 条"，实际仓库里有 **12 套**——
  `core-flows / tour / ai-degrade / xss-markdown / authz` 这 5 套一直在跑、也一直是绿的，
  只是没被纳入我手敲的那 7 条命令里。现在是 **12 套 120 条 + 3 探针**。
- **教训**: ① "我手工跑了 N 套"不等于"仓库里有 N 套"，收口前先 `ls e2e`；
  ② 共享真实数据库的用例天然有顺序依赖，选择器别假设"最后一个是什么"，
  要么挑可验证的目标，要么每个套件自造数据；
  ③ 一条命令 + 退出码，是把"记得跑"变成"不可能忘"的唯一办法。
### 工具补丁：`theme-audit.mjs` 对"两层叠放"控件的测量盲区（非 BUG）

新加的「我的 / 全员」滑动开关，选中项的白字压在**兄弟节点**（滑动指示块）的靛蓝底色上。
审计脚本往上找祖先底色，只能找到容器灰底，于是报"白字压灰底 1.18:1"——
**这是量具的问题，不是界面的问题**（真实叠放是白字压 `#4f46e5`，约 6.3:1）。

处理方式不是加 `skip` 糊过去，而是按真实叠放关系取指示块底色再算，
并在脚本里写清"为什么这里要特例"。改完 `dark 0/0 / light 0/0` 的基线仍然成立。
同类盲区还有渐变背景（已有跳过规则）——量具的边界要写在量具里，别写在人的记忆里。
### KNOWN-025: 全员任务流没有分页，也不含历史趋势 [Low] — 2026-11-25 已解决

- 现状（原记录）：一次请求返回所选团队**所有成员的所有未完成任务**（只有"已完成"的计数，不返回明细）。
- 影响：团队 30 人、未完成 500+ 时首屏会明显变慢；也看不到"上周谁在忙"这类趋势。
- 为什么当时不做：开发库只有 3 人 20 个工作项，做分页/趋势等于在想象的数据上设计。
- **已解决（2026-11-25 / v2.20.1）**：
  - **分页**：`GET /api/workbench/team` 新增 `memberPage` / `pageSize`（默认 8，上限 30）、
    `taskLimit`（每人最多带几条任务，默认 6，上限 20）。**切页在后端做**，
    否则"分页"只是视觉效果、请求照样拉全量。被 `taskLimit` 截掉的任务只给计数
    （`taskTotal`），前端写"还有 N 项没显示·点击展开"（展开到上限 20，按钮文案始终是真实差额）。
  - **筛选/排序也搬到服务端**（`keyword` / `only` / `sort`）：这个是做分页时才发现的连带问题——
    以前筛选在前端算，分母是"当前页 8 个人"，于是"有逾期 3"点进去可能只看到 1 个人。
    现在筛选按钮不再显示条数，改由分页文案写"筛出 N / 全队 M"。
  - **趋势**：返回近 7 天的 `trend`（每天 `created` / `done`），数据取自 `activity_logs`
    的真实事件：新建 = `CREATE`，完成 = `MOVE` 且**目标列**是终态列。
    故意不拿 `issues.updated_at` 近似——项目没有完成时间字段，用更新时间会在"改个标题"时虚增完成数。
    口径随接口下发（`trendNote`），界面上直接写在图下面，不藏在图表背后。
  - 顺带把"终态列"的判定抽成 `BoardColumnRules`（看板拖拽与趋势统计共用一处），
    以前写在 `BoardService` 私有方法里，别处要用只能再抄一遍。
  - 概览数字（成员/未完成/逾期/空闲）**永远按全队算**，不受筛选影响：
    筛一下"空闲"就让"未完成"变成 0 的话，看着像全队突然轻松了。
- 已知边界（写进 `trendNote` 与代码注释）：列被改名后，更早的历史事件里旧列名匹配不上会被跳过
  （少算不多算）；趋势只统计当前还能看到的项目。
- 位置：`WorkbenchService#getTeamWorkbench`、`BoardColumnRules`、`TeamFlowBoard.vue`。

### 验证

- 后端 `mvn test`：**171 项全绿**（新增 4 项：按成员分组与逾期标记、空闲成员保留、
  非管理员被拒、团队管理员只看自己团队）。
- e2e：**7 套 62 条全绿**（review-matrix 13 / admin-flow 15 / main-chain 11 / workflow-guard 8 /
  next-step 6 / chain-links 5 / presence 4）。
- `vue-tsc` 通过；`npm run build` 通过；`probe-layout` 15 页面 0 溢出 0 裁切。
- 数据库：跑完整套 e2e 后 `leftover_e2e=0`、`integrity-check.sql` 16 项全 0。

---

## v2.19.7 — 暗色模式的颜色逻辑 + 界面在编的数字 + 5 条 Low 收口 (2026-11-24)

> 这一轮不加功能，只收拾"已经做出来但做得不诚实、不好看"的地方：
> 暗色模式下浅色块与隐形标题、团队页拿"成员总数"当"在线人数"、部署脚本一敲就上生产。
> 同时补了两把尺子，让"配色对不对""数据有没有孤儿"不再靠肉眼：
> `e2e/theme-audit.mjs`（开浏览器量实际底色与对比度）、`tools/integrity-check.sql`（16 类引用关系）。

### BUG-105: 暗色主题下 Element 品牌色被重置成默认蓝 [High]

- **文件**: `frontend/src/styles/variables.css`
- **现象**: 切到深色后，主按钮/单选框/日历选中态从品牌靛蓝变成另一种蓝（`#409EFF`），
  与亮色主题不是一套色，看起来像"两个产品"。
- **根因**: `element-plus/theme-chalk/dark/css-vars.css` 在 `html.dark` 里把
  `--el-color-primary` 重新赋成 Element 默认蓝；我们的品牌色只写在 `:root`，
  同级选择器下被它盖掉。`--el-color-primary-light-7/8/9`（Element 当"浅色底"用的）
  也没跟着换，暗色下会冒出浅紫色小块（`el-tag--primary`、plain 按钮）。
- **修复**: `[data-theme="dark"]` 与 `html.dark` 双写 primary 全家桶；`light-7/8/9`
  改成低透明度 rgba；`el-button--*:not(.is-plain)` 单独压深底色（白字要压得住），
  `is-plain` 则用亮一档的字色。
- **教训**: 覆盖设计系统时，**派生变量要跟着一起覆盖**；只改主色，浅色派生会露馅。

### BUG-106: 把文字色当底色用，暗色下按钮与选中态直接消失 [High]

- **文件**: `views/Login.vue`、`views/Register.vue`、`views/ProjectBoard.vue`、`styles/global.css`
- **现象**: 暗色下登录按钮看不见；看板「全部/故事/任务/缺陷」选中项、分段控件选中项
  变成"白字压白块"，对比度实测 1.05–1.18:1。
- **根因**: 用 `--text-primary` 当实心块底色（亮色下它是深墨色，看着像黑按钮；
  暗色下它是近白色，于是白字压白底）。分段控件的选中态更直接——写死了 `background:#fff`。
- **修复**: 新增语义变量 `--color-primary-solid`（两种主题都是深靛蓝，白字 4.6:1）给实心色块；
  分段控件选中态改用 `var(--bg-card)`。约定：`--text-*` 只当文字色，永不当底色。
- **教训**: 变量名带语义（"文字色"）就别拿来当另一件事用；跨主题的坑几乎都出在这。

### BUG-107: 页面标题写死深色，暗色下整行看不见 [High]

- **文件**: `views/ProjectList.vue`、`views/CalendarView.vue`
- **现象**: 暗色模式下"项目列表""日历"两个页面标题几乎不可见（对比度 1.09–1.13:1）。
- **根因**: 标题用 `ShinyText`（渐变 + `background-clip:text`），调用处传 `color="#0f172a"`
  写死深色。工作台早就传的是 `var(--text-primary)`，属于没统一。
- **修复**: 两处改成 `color="var(--text-primary)"`。
- **教训**: 渐变文字读不到"当前主题"，颜色必须由调用方给变量。

### BUG-108: 头像白字压在浅色底上看不清 [Medium]

- **文件**: `frontend/src/utils/color.ts`
- **现象**: 人员头像（琥珀 `#f7b955`）上的首字母白字对比度 1.75:1，团队绿 `#00b96b` 2.58:1。
- **根因**: 三色系取的是"好看"的亮色，但头像上压的是白字，没算对比度。
- **修复**: 压深到 `#2563eb / #047857 / #b45309`（白字 5.0–5.5:1）；另加 `readableInk()`，
  给"颜色来自数据"的地方（日历事件条）按底色自动选白字或深字。
- **教训**: 颜色是**数据带出来**的地方，写死 `color:#fff` 就一定有一批数据翻车。

### BUG-109: 引用了不存在的 CSS 变量，面板没有底色 [Medium]

- **文件**: `components/issue/governance/IssueVersionPanel.vue`、`views/DeliveryAnalytics.vue`、
  `components/common/{VelocityChart,BurndownChart,CfdChart,AiChatPanel,EmptyGuide}.vue` 等
- **现象**: 版本面板与交付分析里有几块区域没有背景色（透出页面底），暗色下尤其糊；
  图表空状态的文字颜色也没跟上主题。
- **根因**: 写了 `var(--surface-secondary)`（无 fallback）、`var(--text-tertiary)`、
  `var(--mimo-text-primary)` 等**从未定义**的变量——早期设计系统的残留名。
- **修复**: 全部换成真实变量（`--bg-subtle` / `--text-muted` / `--text-secondary` 等）。
- **教训**: 无 fallback 的 `var()` 失效时是"静默降级"，屏幕上看不出是 bug，只会觉得"丑"。

### BUG-104: 逻辑删除的项目留下了 project_members 孤儿 [Medium]

- **文件**: `tools/integrity-check.sql`（新）、`e2e/cleanup-residue.sql`
- **现象**: 新写的体检脚本一扫就报 `项目成员指向不存在的项目 = 6`，
  6 行都挂在 `deleted=1` 的项目 10 / 23 上。
- **根因**: 项目是**逻辑删除**、`project_members` 是**物理删除**，两者不会自动同步；
  现行代码（`ProjectService.deleteProject` / `DemoDataService.clear`）都是"先删成员再删项目"，
  但这 6 行来自更早的删除路径（手工 SQL / 旧脚本），于是留下孤儿。
- **修复**: 清掉现存 6 行；`cleanup-residue.sql` 加 §8 通用孤儿清理（跑完 e2e 兜一遍）；
  新增 `tools/integrity-check.sql` 覆盖 16 类引用关系，一分钟内可查完。
- **教训**: 没有外键就别指望"数据一定对"，得有个随时能跑完的体检表。

**KNOWN-013 收口：团队页的"在线人数"不再是成员总数**

- 以前 `onlineCount = computed(() => members.value.length)`，文案改「N 位成员」只是消了误导，
  页面上仍然没有真实在线数据。
- 现在：`PresenceService` 维护 `sessionId → userId`；`WebSocketAuthInterceptor` 在 CONNECT 登记、
  DISCONNECT 注销，`WebSocketPresenceListener` 用 `SessionDisconnectEvent` 兜住
  "网络闪断 / 进程被杀"（没有 DISCONNECT 帧）。接口 `GET /api/teams/{id}/presence`
  返回 `onlineCount / totalMembers / onlineUserIds`；团队页显示「N 人在线 · M 位成员」，
  在线成员头像挂绿点，首屏补两次短延时刷新 + 30 秒轮询。
- **顺手发现的真问题**：简单 broker 默认不发心跳，关掉页面后服务端要等 Tomcat 会话超时
  才认为人走了——在线人数会长时间虚高。给 `enableSimpleBroker` 配
  `setHeartbeatValue(10s)` + 调度器后，e2e 的"关页面 → 20 秒内回落到 0"才成立。
- 已知边界（写在 `PresenceService` 类注释里）：只算本实例（与 KNOWN-002 同源）、
  多标签页按 userId 去重、断线最迟一个心跳周期才掉。

**KNOWN-016 收口：deploy.ps1 加确认步骤**

- 原脚本"执行即发布"：直接 `Stop-Process` 杀本地 java、`mvn clean package`、scp 覆盖生产、
  `systemctl restart`，五步连跑无停顿。
- 现在先打印要动的目标与 5 个动作，再 `Read-Host` 要求敲 `y`；`-Force` 才跳过（CI 用）。
  `scp` / `ssh` 失败也补了显式判断，不会失败后继续打印 "Done"。
- 自测：`"n" | powershell -File deploy.ps1` → 「已取消，什么都没改。」退出码 1。

**KNOWN-021 收口：硬编码颜色有了尺子**

- 新增 `tools/theme_literals.py`：把样式块里的**中性色字面值**（深字 `#0f172a`、白底 `#fff`、
  浅底 `#f1f5f9`、边框 `#e2e8f0` 等）映射到语义变量；`--check` 只统计、`--write` 才落盘。
  本轮 `--write` 一次替换 **82 处 / 10 个文件**（SprintView 独占 58 处），之后 `--check` 归零。
  它故意不动品牌色/状态色/渐变/图表配色——那些是刻意的。
- 判据从"肉眼看着还行"变成两个可复现的数字：`theme_literals.py --check ＝ 0`、
  `e2e/theme-audit.mjs` 暗色 `浅色块 0 / 低对比 0`。
- 残留的 `rgba(255,255,255,…)` 都在渐变/深色 hero 上，属刻意设计，不在检查范围。

**KNOWN-007 处理口径：不修外键，改给体检工具**

- 结论：**保持无外键**。逻辑删除与外键约束冲突太大（删项目会级联失败），
  加外键的代价高于收益。
- 补偿：`tools/integrity-check.sql` 定期体检 + 文件头写清"为什么没有外键"。
  本轮的 BUG-104 就是这个工具扫出来的。

**KNOWN-023 收口：跑完 e2e 不留垃圾**

- `cleanup-residue.sql` 已能按前缀清账号/团队/项目，本轮补 §8 通用孤儿清理。
- 跑完整套 e2e 后核对：`leftover_e2e=0`、`orphan_notifications=0`、`orphan_burndown=0`，
  且 `integrity-check.sql` 16 项全 0。

### 验证

- 后端 `mvn test`：**167 项全绿**（新增 `PresenceServiceTest` 6 项、`TeamServiceTest` 在线人数 1 项）。
- e2e：`presence.mjs` **4/4**；5 套旧用例回归全绿，合计 **47 条断言**。
- `e2e/theme-audit.mjs`：暗色 `浅色块 0 / 低对比 0`，亮色 `0 / 0`（14 个页面 × 2 主题）。
- `tools/integrity-check.sql`：16 类引用关系全 0。
- `vue-tsc` 通过；`npm run build` 通过。

---

## v2.19.6 — 工作流节点能指定责任人了：一步一交接，卡在谁那一目了然 (2026-11-24)

> 上一轮之后还剩一个空洞：工作流能规定"从哪到哪"，却规定不了"这一步归谁"。
> 于是"开发 → 测试 → 验收 → 上线"这种多节点移交，配不出真实的责任链。

### 节点责任人（工作流配置的节点上多了 `ownerUserId`）

- 设计器里每个节点多一个「责任人」下拉（选项来自团队成员，可清空）。**留空 = 不限制**。
- 语义是"**谁负责把工作项从这一步交给下一步**"：指定之后，只有这个人能推动该节点的流转，
  其他人拖动会被告知「这一步由「张三」负责，只有他或项目管理员能推进」。
- 项目管理员（系统管理员 / 项目负责人 / 团队管理员）永远能推进——这是**故意留的逃生口**：
  责任人休假、离职、调岗时流程不能卡死。这条写进了接口文档和设计器提示里。
- 只读表格多一列「这一步谁负责」，节点卡片上挂责任人标签：不点编辑就看得出谁管哪一段。

### 顺手把"能不能走"搬到前端（`GET /workflow/transitions`）

以前这个接口只回"有哪些目标列"，前端只能先让用户拖、被拦住再解释。现在每条转换带：

| 字段 | 含义 |
|------|------|
| `fromOwnerId` / `fromOwnerName` | 出发节点的责任人（这一步该谁管） |
| `allowed` | 当前登录用户能不能走 |
| `reason` | 不能走时的一句话原因（「这一步由「张三」负责」/「只有项目管理员能执行这一步」） |

看板 `whereCanIGo()` 据此区分两种情形：能走 → "当前可以从这里去：进行中"；
全被责任人挡住 → 直接说"这一步由「张三」负责，你推不动这一步"。

**只下确定的结论**：`reason` 只对"责任人不是当前用户"和"规则写着仅管理员"两种情况给判断；
`ASSIGNEE` / `REPORTER` 这类条件需要具体工作项才判得准，接口不猜，真正的拦截仍在
`validateTransition` 里做——避免出现"接口说不允许、实际又能过"的假提示。

### 配置校验

`validateConfig` 现在校验责任人必须是真实用户：配错 id 直接
`400 节点「测试」的责任人不存在（userId=…）`，而不是存进去之后"所有人都推不动，
还查不出为什么"。

### 自测踩到的坑（值得记一笔）

写 e2e 时先拿 `zhangsan` 当"普通成员"验证拦截，结果卡片顺利过去了。查库才发现
**开发库里 admin / zhangsan / lisi 在 `team_members` 里的 role 全是 `ROLE_ADMIN`**——
三个人都是团队管理员，而"管理员能推进"是设计内的放行口。于是用例改成现场注册一个
`e2e-wfowner*` 账号、以 `ROLE_MEMBER` 拉进团队再验证（`cleanup-residue.sql` 按 `e2e-%`
前缀收掉它）。教训：**用"看起来像普通成员"的既有账号测权限，可能测的是管理员路径**。

顺带修掉一处提示重复：被责任人挡住时后端已经回了完整一句，前端又拼了一句
"…，你推不动这一步"，同一层意思出现两遍；现在只在能补充方向时才合并。

### 验证

- 后端 `mvn test`：**160 项**全绿（WorkflowServiceTest 19 → 25，新增 6 条：
  非责任人被拒 / 责任人放行 / 管理员兜底放行 / 接口说出卡在谁那里 / 责任人不存在拒绝保存 /
  读配置回填责任人名字）。
- e2e `workflow-guard`：**8/8**（新增 4 条：纯成员推不动、提示点名、管理员能推、
  设计器每节点都有责任人下拉）。真拖拽 + 真登录，不是 mock。
- 前端 `vue-tsc` 通过、`npm run build` 通过。

---

## v2.19.5 — 待验收的事在工作台就能处理；示例数据能生成也得能收回 (2026-11-24)

> 两件都是"链路闭合"的收尾：一件是把动作搬到用户真正待的地方，一件是把上一轮开的门装上回程。

### 工作台「待我处理」直接通过 / 打回

以前验收人处理一条待验收，要走 **项目列表 → 看板 → 卡片 → 验收页签 → 通过** 五步换一个按钮；
工作台明明已经把"待我处理"聚合出来了，点进去却只是跳转。现在这一行直接给「通过 / 打回」：

- 通过：可选一句验收说明，留空两点就能收工；
- 打回：必须填原因（前端拦 + 后端同一规则），提交人会收到通知并进「被驳回」；
- 做完就地刷新列表，不整页跳转；变更审批仍只给「去审批 →」——
  因为审批前必须先看影响分析，就地批是不负责任的。
- 面板底下加一句实话：**验收通过后工作项不会自动完成**，负责人回看板标记完成（门禁会放行）。
  否则用户会以为点了通过就结束了。

用例 `review-matrix.mjs` 加了第 K 条：admin 在 `/dashboard` 的「待我处理」里点通过 → 记录变 APPROVED、
该行从列表消失。首跑红了一次：断言按 issueKey 全局找行，把"我的任务"里的同一张卡也数了进去，
改成限定「待我处理」面板内匹配。

### BUG-103: 清除示例数据后再生成 → 500（Duplicate entry 'DEMO2'）[Medium]

- **现象**: 点「清除示例数据」成功，再点「生成示例数据」就 500：
  `Duplicate entry 'DEMO2' for key 'projects.uk_project_key'`。
- **根因**: 两层。① 项目是**逻辑删除**（`deleted=1`），`allocateProjectKey()` 用普通 `selectList`
  只看得见未删除的行，于是又挑了 `DEMO2`——而 `uk_project_key` 是唯一索引，不看 deleted 标记；
  ② `findDemoProject()` 同样只看未删除行，所以表面上"没有示例数据"，才走到新增这一步。
- **修复**: `ProjectMapper` 加 `selectAllKeysIncludingDeleted()` / `selectByNameIncludingDeleted()`
  两条自定义 SQL（绕过 `@TableLogic` 过滤），分配 Key 一律问前者。补两条单测：
  一条把"清除后再分配"复现成断言（期望 `DEMO4`），一条守住原来的"取第一个空闲 Key"。
- **教训**: 唯一索引 + 逻辑删除同时存在时，"这个值还能不能用"必须连已删除行一起看。

### 示例数据一键清除（把 v2.19.2 开的门装上回程）

- 新端点 `DELETE /api/admin/demo-data`（只给系统管理员、幂等）。删的就是生成器自己造的东西：
  示例项目 → 工作项 → 评论 / 工时 / 验收 / 版本快照 / 变更申请 / 附件 / 标签 / 通知 →
  看板列 / 迭代 / 燃尽快照 / 报告 / 动态 / 工作流 / 交付快照 / Wiki → 项目本体；
  团队只在"除了示例项目没别的项目"且名字是「示例团队」时才删，避免连坐用户自己的团队。
- 首版只删了最直接的几张表，实测留下三类孤儿：`delivery_daily_snapshots`（16 行）、
  `burndown_snapshots`（8 行，因为 sprint 是**物理**删除）、以及早就存在的 44 条
  `notifications`（指向被硬删的工作项）。补齐后重跑，孤儿归零。
- 入口：项目列表页头按钮按状态切换成「清除示例数据」，工作台空库那条也同步切换。

### e2e 清库脚本也修了

`e2e/cleanup-residue.sql` 以前先物理删 `sprints` 再也没人管 `burndown_snapshots`，
也不管 `notifications` 的引用；这次补上"先删快照再删 sprint"，末尾加一段**全局孤儿收尾**
（通知指向不存在工作项 / 燃尽快照指向不存在 sprint / 交付快照指向不存在项目），
结果查询也带上 `orphan_notifications`、`orphan_burndown` 两列，跑完就能看是不是 0。

### 验证

- 后端 `mvn test`：**154 项**全绿（新增 5 条：清除的权限 / 级联范围 / 团队保留 / 团队回收 /
  Key 分配要看软删行）。
- e2e：`review-matrix` **13/13**（新增 K）；回归 `workflow-guard` 4/4、`main-chain` 11/11、
  `next-step` 6/6、`chain-links` 5/5。
- 前端 `vue-tsc` 通过、`npm run build` 通过。
- 接口实测：生成(23) → 清除 → 状态 `exists:false` → 再生成(24) 正常，清除后孤儿数据 0。

---

## v2.19.4 — 验收按角色分工：谁该看到按钮，界面别撒谎 (2026-11-24)

> 这一轮补 KNOWN-017 剩下的那半：**多角色验收矩阵**。写着写着撞到一个真问题——
> 界面上「通过 / 打回」对谁都显示，只有点下去才被后端拒绝。

### BUG-102: 验收面板不判权限，提交人和无关成员也能看到「通过 / 打回」 [Medium]

- **现象**: 打开任意工作项的「验收」页签，只要有一条 PENDING 记录，**所有人**都能看到
  「通过」「打回」两个按钮；「提交验收」按钮同理，非负责人也看得到。
  点了才会被后端拒（`不能验收自己提交的结果` / `只有项目管理员或报告人可以验收` /
  `只有任务负责人可以提交验收`）。
- **根因**: `IssueReviewPanel.vue` 里 `v-if="item.status === 'PENDING'"` 只判了状态，
  没有判"我是谁"。后端 `IssueReviewService.assertReviewer` 规则齐全，前端从来没对齐过。
- **影响**: 最典型的"功能看着有、用起来像坏的"——提交人被告知可以点，点了就报错；
  旁观者同样。这类交互正是"浮于形式"的观感来源。
- **修复**: 面板按后端同一口径判定（`canSubmit` / `canReview`）：
  - 能提交 = 我是负责人；未指派时 = 我是报告人或管理员；
  - 能验收 = 记录 PENDING + 我不是提交人 + （我是系统管理员 / 团队管理员 / 项目负责人 / 报告人）；
  - 没有按钮的人改为看到一句说明：提交人看到"这是你自己提交的，等报告人或项目管理员验收"，
    其他人看到"等报告人或项目管理员验收，你可以先看进度"。
  - 上下文（报告人、项目负责人）由面板自己 `getIssueById` + `getProjectById` 取，
    拿不到就宁可不显示按钮（不给点了会 403 的入口）。
- **顺带确认（不是 bug）**: 验收通过后工作项**不会**自动进「已完成」。设计如此——
  看板侧有 review gate：最新一轮没通过时拖进完成列会被 409 拦住
  （`最新验收轮次尚未通过，不能将任务移到完成列`）；通过之后由负责人拖/点「标记完成」收工，
  详情页「下一步」里就有这个按钮。用例把这两头都钉住了。

#### KNOWN-017 收口：验收权限矩阵进 e2e

新增 `e2e/review-matrix.mjs`（**12 条**，自己建团队/项目、跑完可用 `cleanup-residue.sql` 收掉）：

| # | 断言 | 结果 |
|---|------|------|
| A | 非负责人提交验收被拒（403 只有任务负责人…） | ✓ |
| B | 负责人提交 → PENDING | ✓ |
| C | 提交人验收自己被拒（403 不能验收自己提交的结果） | ✓ |
| D | 普通成员验收被拒（403 只有项目管理员或报告人可以验收） | ✓ |
| I | 界面上提交人看不到通过/打回，只看到"在等谁" | ✓ |
| J | 界面上报告人看得到通过/打回 | ✓ |
| E1 | 跳步被工作流挡（400 工作流不允许从「待办」转换到「已完成」） | ✓ |
| E2 | 验收没通过不能进完成列（409 review gate） | ✓ |
| E3 | 验收通过后能进完成列，工作项变 DONE | ✓ |
| F | 已处理的验收记录不能再操作（400） | ✓ |
| G | 打回必须填原因；打回后状态回退 + 进提交人「被驳回」 | ✓ |
| H | 团队管理员（RBAC `team.manage`，非系统管理员）能验收 | ✓ |

于是 KNOWN-017 从"部分已解决"改为 ✅ 已解决：核心链路现在有 5 套 e2e 共 **38 条**
（main-chain 11 / next-step 6 / chain-links 5 / workflow-guard 4 / review-matrix 12）。
仍然没接 CI，这条另立 KNOWN-024。

### 账目更正（这一节顺手对平）

上一版统计把"KNOWN-017 部分已解决"当成已关闭算了，导致 KNOWN 未关闭写 6、总计写 107。
按本文件一贯口径（部分解决仍计未关闭）这次重算：**BUG 102 + KNOWN 未关闭 7 = 总计 109**。

### 验证

- 后端 `mvn test`：149 项全绿（本轮无后端改动）。
- e2e：`review-matrix` **12/12**；回归 `workflow-guard` 4/4、`main-chain` 11/11、
  `next-step` 6/6、`chain-links` 5/5。
- 前端 `vue-tsc` 通过、`npm run build` 通过。
- 用例数据随后用 `e2e/cleanup-residue.sql` 收干净（用户 3 / 团队 1 / 项目 2）。

---

## v2.19.3 — 合并另一台机器的工作流自动生成：两边的改动对上号 (2026-11-24)

> 昨晚另一台机器推了 4 个提交（`dc94d84` 工作流按看板列自动生成 + 认领审批自动推进、
> `7c125ee` 审批通知重复弹 + 个人动态存储型 XSS、`bc779e3` 文档、`c51955d` 合并）。
> 我这边的 v2.19.1 / v2.19.2 已推上去，所以是快进合并（`5f77217 → c51955d`），没有冲突。

### 合并后两边的改动确实咬得上（逐条验过）

- **他们的自动生成 + 我的"看不懂"修复**：`WorkflowService.ensureDefaultWorkflows` 在项目创建时
  按看板列生成 STORY / TASK / BUG 三套默认工作流（Scrum，前进+回退），`GET /api/workflow/project/{id}`
  对存量项目懒补齐。我这边加的只读概览正好接上：实测示例项目（id=10）首次访问生成 3 套、
  每套 4 节点 6 条规则，页面顶部显示「自动生成」标签 + 「从→到→谁可以这么做」规则表；
  再查一次仍是 3 套（幂等）。
- **文案对齐**：合并后的 `PageHint` 已被改成"默认按看板列自动生成（Scrum，前进+回退都允许）；
  删掉配置 = 随便拖"，但同一页还多了一段几乎重复的说明。删掉重复段，只留
  「看板上被挡住时会告诉你「当前可以从这里去：…」」。
- **我这边的工作全部还在**（合并后逐个 grep 确认）：设计器只读概览、看板 `whereCanIGo` 提示、
  `ElMessage.closeAll` 去重、详情页单人团队死锁提示、`EmptyGuide` 与审批两个空态、
  演示数据接口与入口。

### 发现的文档版本号对不齐（记下了，正文没改）

同一件事在三个地方标了三个版本：他们的提交写 `v2.17.1`、`CLAUDE.md` 写 `v2.18.1`、
合并后实际是 `v2.19.3`。`项目功能完善计划.md` §4.1 的"实现状态（v2.17.1）"段落**内容准确**，
只是编号旧，暂时保留正文；`AGENTS.md` 统一按 v2.19.3 记，`CLAUDE.md` 头部版本号已同步并注明
"以 AGENTS.md 与本文件为准"。

### 验证（合并后重跑，不是"上次是绿的"）

- 后端 `mvn test`：**149 项全绿**（我的 142 + 他们的 `WorkflowServiceTest` 3 项、
  `IssueClaimServiceTest` 4 项）。
- e2e：`workflow-guard` 4/4、`main-chain` 11/11、`next-step` 6/6、`chain-links` 5/5。
- 前端 `vue-tsc` 通过、`npm run build` 通过。
- 本地环境一度整套停着（MySQL 3306 / 后端 8080 / 前端 5173 都没在跑），先起 MySQL 后端才正常；
  注意 `toolchain\start-mysql.ps1` 是 UTF-8 无 BOM，用 PowerShell 5.1 跑会因中文乱码解析失败，
  需用 pwsh 或直接起 `mysqld`。

---

## v2.19.2 — 空状态别只说"暂无"，空库要有数据可看 (2026-11-23)

> 这一轮不加新功能，专门清两条一直挂着的 Medium：**KNOWN-019（空状态缺下一步）** 和
> **KNOWN-020（没有演示数据入口）**。两条其实是同一个病根：
> 页面在"什么都还没有"的状态下不给用户任何出路 —— 要么对着"暂无数据"发呆，
> 要么看着一堆 0 以为功能没做。

### KNOWN-019: 空状态缺少「下一步」引导 → ✅ 已解决

- **原现象**: 多数空列表只有"暂无 xx"四个字；只有甘特图和收件箱给了可执行指引。
- **做法**: 新增通用组件 `components/common/EmptyGuide.vue`，把空状态要做的事定成三条——
  这里会出现什么（title）、为什么现在是空的/它有什么用（reason）、下一步点哪里（action 主按钮）。
  纯展示组件，只 emit 不猜业务。
- **落地页面**（本轮把"只写暂无"的几处全部换掉）:
  - 公告：管理员看到「发布第一条公告」，普通成员看到"公告只在管理员发布后出现"——
    不再给普通成员一个点了会 403 的按钮；
  - 邮箱绑定：「绑定第一个邮箱」+ 一句"用你自己的 IMAP/SMTP 账号，密码只用于登录邮件服务器"；
  - Webhook：「创建第一个 Webhook」+ 说明"没配也不影响系统本身，只是外部系统收不到消息"；
  - 审批管理两个页签（表格空态改用 `#empty` 插槽）：说清"什么操作会落到这里"；
  - 工作台空库的"三步上手"后面加一条"或：一键生成示例数据"（见 KNOWN-020）。
- **仍未覆盖**: 工作台内部小面板（暂无动态 / 没有被驳回的变更）、Wiki 的历史版本/差异、
  迭代规划里的 Backlog 空态。这些属于"局部信息为空"，指引价值低，留待需要时再补。

### KNOWN-020: 缺少演示数据初始化入口 → ✅ 已解决

- **原现象**: 空库只有 3 用户 / 1 团队。工作台、迭代健康度、交付分析、审计日志全是 0 或空，
  既没法试用也没法演示 —— 看到的是"一堆 0"，很容易被当成"这功能没做完"。
- **做法**: 后端 `POST /api/admin/demo-data`（`DemoDataService`），一次事务里生成一套自洽数据：
  团队 → 项目 → 4 个看板列 → 3 个迭代（进行中/规划中/已完成）→ 15 个工作项（四种状态、三种类型、
  含逾期与临期）→ 5 条评论 → 6 条工时 → 3 条验收（其中 2 条 <b>PENDING 且提交人不是管理员</b>，
  这样「待我处理」里真的有东西）→ 2 份报告 → 5 条审计动态 → 2 条通知。
- **三个刻意的设计**:
  1. **幂等**：以项目名 `示例项目：移动端改版` 为标记，已生成过就返回现状（`created=false`），
     反复点不会把库堆满；
  2. **只给管理员**：`AccessControlService.isSystemAdmin` 判定，普通成员点了是 403 提示，
     前端也不显示入口（实测 zhangsan 看不到按钮）；
  3. **不碰已有数据**：只新建自己的项目和团队，删掉那个项目就干净了。
- **前端入口**: 工作台空库的三步上手后加"或：一键生成示例数据"；项目列表页头对管理员常驻
  「生成示例数据」按钮（有项目时也能用，这是实际演示最常用的入口）。共用
  `composables/useDemoData.ts`，确认框会列清"会建什么、不会动什么"。
- **自测撞到的一处 500（已修）**: 第一版把项目 Key 写死成 `DEMO`，而 `projects.key` 上有
  **全局**唯一索引，dev 库里的 demo 项目本身就占着 `DEMO` —— 一点就
  `Duplicate entry 'DEMO' for key 'projects.uk_project_key'`。改成先读现有 Key 再取
  （`allocateProjectKey()`），并补了单测 `shouldPickAFreeProjectKeyBecauseProjectKeyIsGloballyUnique`
  钉住它。这类"硬编码唯一值"的错误用单测挡比靠手点便宜得多。
- **顺手清掉的历史残留**: dev 库里躺着早期 e2e 跑挂留下的 8 条 `E2E任务*` 和一组
  「链路团队 / 链路项目」—— 演示数据想好看，这些必须先清掉（已按依赖顺序删除并核对计数）。

### 验证

- 后端：`mvn test` **142 项全绿**（新增 `DemoDataServiceTest` 4 项：拒绝非管理员、
  已有数据时幂等、真的铺满 15 卡/3 迭代/含"别人提交的待验收"、项目 Key 不硬编码）。
- 接口实测：`POST /api/admin/demo-data` → `created=true, issueCount=15`；再点一次 →
  `created=false, issueCount=15`（幂等）。
- 界面实测（Playwright）：工作台从空变成「当前共有 5 项个人任务 · 2 项审批或验收等待你处理」；
  看板/交付分析/审计日志均有内容；审批管理两个空态、Webhook 空态渲染出引导文案与按钮；
  管理员看得到「生成示例数据」、zhangsan 看不到。
- 前端 `vue-tsc` 通过。

---

## v2.19.1 — 「工作流不知所云」：配好了看不见、挡住了不说往哪走 (2026-11-23)

> 反馈只有六个字：**工作流不知所云**。去页面上一看，确实——这一页把"规则"藏起来了。

### BUG-101: 工作流配好之后看不懂，被拦住也不说还能去哪 [Medium]

- **现象（两部分，同一根因：信息只在一个视角里存在）**:
  1. 打开 `/projects/1/workflow`，页面上只有一行「当前「STORY」类型已配置工作流: scrum 工作流
     [编辑] [删除]」。**允许什么、禁止什么，一个字都没有** —— 得先点「编辑」进入拖拽画布才看得见。
     而画布本身是一堆抽象词：节点、转换规则、终态、执行条件 (空=所有人)，没有一处解释它们
     对应到看板上的什么东西。
  2. 看板上真被挡住时，提示是「工作流不允许从「待办」转换到「已完成」」——
     然后呢？用户不知道现在到底能往哪拖。后端 `/api/workflow/transitions`（可用转换列表）
     **前端从来没调用过**，接口一直在那儿。
- **修复**:
  - 设计器加只读概览（`ruleRows` 计算属性）：已保存的节点以彩色块列出、终态单独标出，
    规则渲染成表格「从 → 到 → 谁可以这么做」，条件翻成「任何成员 / 仅管理员 / 仅指派人 / 仅报告人」。
    不点「编辑」就能看懂。
  - 顶部加 `PageHint`：说明「不配置=随便拖，配置后只能走这些路径，按工作项类型分别生效，保存即生效」；
    空状态文案改成「「Story」类型没有配置工作流 —— 这一类型的任务可以随便拖」，并提示其它类型的状态。
  - 保存/套用模板的提示改成有信息量的：保存 → 「已生效：现在看板上「Story」只能按这 4 条规则移动」；
    模板 → 「模板已套用，确认或修改后点「保存工作流」才真正生效」（以前说"已应用"，容易以为已经生效）。
  - 看板侧接入 `getAvailableTransitions`：被挡时把消息合并成一条
    「工作流不允许从「待办」转换到「已完成」。当前可以从这里去：进行中」。
    注意 `request.ts` 的响应拦截器对非 200 已经弹过一条，所以这里先 `ElMessage.closeAll()` 再弹，
    否则会叠两条一样的 toast。
- **不是装饰的取证**: 新增 `e2e/workflow-guard.mjs`（4 条）—— 造一张自己的 STORY 卡，
  ① 设计器不点编辑就能看到 4 条规则和「谁可以这么做」列；
  ② 把它从「待办」拖到「已完成」（scrum 模板不允许跳步）→ 卡片回到原列，`columnId` 仍是 1；
  ③ 提示里带「当前可以从这里去：进行中」；
  ④ 再拖到「进行中」（允许）→ `columnId=2`、`status=IN_PROGRESS`。
  当前 **4/4**。
- **遗留**: 规则目前只能"看"和"手写"，不能可视化地拖动连线（画布还是拖看板列那种）；
  条件只支持三种角色，不支持"必须填完工时""必须通过验收"这类业务条件。

### 验证

- 前端 `vue-tsc` 通过。
- e2e：`workflow-guard.mjs` **4/4**；主线三套回归（`main-chain` 11/11、`next-step` 6/6、
  `chain-links` 5/5）不受影响。

---

## v2.19.0 — 主线自证：让一个全新账号走完 团队→项目→迭代→任务→验收→完成→报告 (2026-11-23)

> 这一轮不加功能。拿一个刚注册的账号，只走界面，从"建团队"走到"看报告"，
> 走到哪一步卡住就当成 bug 修。首轮 **5/9**，现在 **11/11**。
>
> 之后补一句自我校正：首跑那 4 个红里，有一个（Sprint 创建）**是判错了** ——
> 界面其实有提示，是用例自己没填必填项。真正的缺陷比记的小得多，已在本段改写。
> 记在这里是因为"用例红了就等于产品坏了"这个推断，本轮错了两次（另一次见 e2e 引导遮罩那条）。

### BUG-099: 有资格验收的人在「待我处理」里看不到这条待验收 [High]

- **现象**: 新账号建团队 → 邀请 admin 进团队 → 把任务提交验收。admin 打开工作台，
  `GET /api/workbench/my` 的 `pendingTaskReviews` 是**空数组**；但 admin 直接打开这个工作项，
  验收面板里"通过"按钮好好地在（后端 `assertReviewer` 也认他是管理员）。
- **根因（两处口径不一致）**:
  1. `IssueReviewService.listPendingForUser` 的规则是"团队成员 + 非提交人 + （系统管理员 / 项目负责人 /
     团队管理员 / 报告人）"，而 `WorkbenchService.mapPendingReviews` 又把结果按
     `projectService.listByUser(userId)`（我的项目）过滤了一遍。系统管理员、团队管理员往往
     **不在项目的成员表里** —— 于是"能批的人在待办里看不到，看得到的人未必能批"。
     `mapPendingChanges`（变更审批）是同一个写法，同一个毛病。
  2. `getMyWorkbench` 开头还有 `if (projectIds.isEmpty()) return emptyWorkbench();`：
     一个人不在任何项目里，整页就是空的，连他能审批的入口都一起没了。
- **修复**:
  - 两处 map 去掉"我的项目"二次过滤（只保留 `issue == null` 判空）—— 权限口径只由
    `listPendingForUser` 决定，不再各说各话。
  - `projectName()` 遇到不在缓存里的项目现查一次；`loadProjects` 改成可变 `HashMap`
    （原来是 `Collections.emptyMap()`，往里补项目会直接抛 `UnsupportedOperationException`）。
  - `getMyWorkbench` 不再因为"没有项目"整页返回空，只跳过需要项目列表的那几个查询。
- **真实栈对照**: 修前 admin `/api/workbench/my` → `pendingTaskReviews: []`；修后同一条待验收
  出现在「待我处理」，点进去 → `/projects/{id}/board?issue={id}` → 切「验收」→ 通过 → 状态 `APPROVED`。
- **回归防线**: `WorkbenchServiceTest` 新增 `shouldShowPendingReviewsFromProjectsImNotIn`
  （"无项目 + 有可审批的待验收"），`e2e/main-chain.mjs` 第 8 步从工作台入口验收。

### BUG-100: 表单校验失败时 `validate()` 的 reject 没人接（Sprint / 工时） [Medium]

> **先说更正**：这条最初记成"点创建没有任何反应、也没有任何提示"——**是错的**。
> 回看真实界面：起止时间没选时字段下方一直有红字「请选择起止时间」，弹窗也不会关。
> 当时是被自己的用例带偏了：用例从没选过日期，断言又只看"接口里有没有新 Sprint"，
> 于是把"用例没填必填项"写成了"产品没提示"。真实缺陷是下面这个。

- **现象**: 新建 Sprint、记录工时，必填项没填就点提交 —— 界面表现其实正常（红字 + 弹窗不关），
  但控制台里有一条被吞掉的异常（Playwright 记为 `pageerror: Object`）。
- **根因**: `SprintView.handleCreate()` 与 `WorkLogTab.handleCreate()` 都写成
  `await createFormRef.value.validate()` 而不接 reject。Element Plus 的 `validate()`
  校验不过时是 **reject**：异常没人接就成了未处理异常；更要紧的是**代码继续往下跑**
  —— 工时弹窗在"没通过校验"之后照样 `creating = true` 并发出请求，等于让服务端再兜一次错。
- **修复**: 两处都改成 `const valid = await validate().catch(() => false); if (!valid) return`。
  Sprint 侧另留一条兜底提示（`请选择 Sprint 的起止时间`），正常路径不会走到。
- **取证方式（这次才做对）**: 不要只断言接口，先读页面本身 ——
  `.el-form-item__error` 得到 `["请选择起止时间"]`、toast 为空、弹窗仍在；
  同时监听 `pageerror` 才看见那条被吞的异常。
- **顺带**: 全前端只有这两处是这种写法（`await .*\.validate\(\)` 共 2 命中），已全部修掉。

### 单人团队：验收本身是一个死锁（本轮补上说明与出口）

- **现象/根因**: 验收要求"不能验收自己提交的结果"，而单人团队里提交人往往同时是项目负责人 +
  报告人 —— 唯一"能验收"的只剩自己。任务会永远停在待验收，界面上一个字都不解释。
- **修复**: 详情页在"待验收 + 团队里除我之外没有别人"时给一条警示，说清规则并提供「去邀请成员」
  （`IssueDetailDialog` 的 `checkReviewable()` + `.next-step-blocked`）。
- **用例**: `main-chain.mjs` 先断言这条提示确实出现，再去邀请成员、再验收 —— 提示和真流程一起验。

### 新增 `e2e/main-chain.mjs`（主线自证）

- 11 个检查点，全程走界面（只有"注册一个全新账号"用接口，注册页不是考察点）：
  建团队 → 建项目 → 建迭代 → 看板建任务 → 待办→进行中 → 提交验收 → 无人验收提示 → 邀请成员 →
  管理员从工作台验收通过 → 一键标记完成 → 项目报告有生成入口。
- 顺手修掉两个用例可靠性问题：
  - 引导遮罩：真正的 key 是 `localStorage.mimo_tour_state`（按主题存 `{status,v}`），
    用例之前写的 `sessionStorage` 假 key 完全无效 —— sprint 页的引导自动启动，遮罩把点击吃掉，
    表现成"按钮点不动"，白查了半天。
  - 报告页断言前不再直接读 `body.innerText`（页面还没挂载就读，会误判成"没有生成入口"）。
- 清理改先用新账号自己的权限删（项目负责人/团队管理员），删不掉才打警告，不再假装成功。

### 验证

- 后端 `mvn test`：**138 通过**（v2.18.5 为 137，新增 1 条）。
- 前端 `vue-tsc` 通过。
- e2e：`main-chain.mjs` **11/11**、`next-step.mjs` **6/6**、`chain-links.mjs` **5/5**。
- 真实栈：见 BUG-099 的修前/修后对照。

---



> 起因只是收尾时顺手 `select count(*) from user_roles`：89 行。库里一共 13 个用户，
> 每人最多只该有 1 条 GLOBAL 授权 —— 多出来的 76 行全是重复。

### BUG-098: 每启动一次后端，就重复插一遍角色授权 [High]

- **现象**: `user_roles` 里 admin 有 13 条完全相同的 `SUPER_ADMIN/GLOBAL` 记录，其余用户各
  4~13 条不等；`GET /api/role/user/{id}/assignments` 也跟着返回十几条重复角色。
  重复条数正好等于后端启动次数（当天重启了 13 次）。
- **根因（两处，缺一不可）**:
  1. `db/migration/V11__rbac.sql` / `V12__fix_user_role_migration.sql` 用
     `INSERT IGNORE INTO user_roles ... scope_id = NULL` 做幂等。表上确有唯一键
     `uk_user_role_scope (user_id, role_id, scope_type, scope_id)`，但 **MySQL 的唯一键认为
     NULL 互不相等**，GLOBAL 行（scope_id 为 NULL）等于完全不受约束，`INSERT IGNORE` 从不"忽略"。
     而 `MigrationRunner` 每次启动都会把所有 `V*.sql` 重跑一遍（没有版本记录表），于是每次 +1。
  2. `RoleService.assignRole` 的幂等检查写的是
     `.eq(req.getScopeId() == null, UserRole::getScopeId, null)`，生成的 SQL 是 `scope_id = NULL`
     —— 恒为假。所以走接口手动分配同样每次插一条。
- **修复**:
  - 迁移脚本改为 `INSERT ... SELECT ... WHERE NOT EXISTS (… scope_id IS NULL)`（NULL 安全）；
    `V12` 开头新增一段可重复执行的重复行清理，只保留 `id` 最小的那条。
  - `RoleService.assignRole` 改成 `scopeId == null ? wrapper.isNull(...) : wrapper.eq(...)`，
    并用 `selectCount` 判断。
  - **没有新建 `V2x` 迁移**：schema 层面给 `scope_id` 加 `NOT NULL DEFAULT 0` 才是彻底的解法，
    但那要占一个新版本号，与今晚要推的工作流/面板迁移号有冲突风险。当前做法在代码层解决了
    全部两条写入路径，schema 变更留待后续统一排。
- **真实栈对照**: 修复前 `user_roles` 89 行（每人 4~13 份）；带修复的 jar 启动一次 → 13 行
  （每人 1 份）；再启动一次 → 仍是 13 行（日志 `V12 … ok=3 skipped=0 failed=0`）；
  连续 3 次 `POST /api/role/assign` 同一角色 → 分配记录数 1 → 1，不再增长。
- **回归防线**:
  - `RoleServiceTest` 加两条用例直接断言生成的 SQL（`scope_id IS NULL` / `scope_id = ?`）。
    旧用例只 mock 了 mapper 返回值，看不到 SQL 长什么样，所以这个 bug 一直没被拦住。
  - 新增 `RoleMigrationScriptTest`：迁移脚本里禁止对 `user_roles` 用 `INSERT IGNORE`，
    且写入语句必须带 `NOT EXISTS`；`V12` 必须含去重语句。
  - 顺带关闭 KNOWN-022（`user_roles` 唯一键对 GLOBAL 行失效）——以代码层幂等替代 schema 变更。

### 首屏「接下来做什么」先下结论的假状态 [Medium]

- **现象**: `e2e/next-step.mjs` 有一次失败："提示=当前没有卡在你这儿的事，三件事=0"，
  可是同一时刻接口 `GET /api/workbench/my` 明确返回 1 条任务。
- **根因**: 区块的渲染条件是"首屏 dashboard 已加载"，而它依赖的是**工作台的另一路请求**。
  数据没到时 `nextUps` 为空 → 直接渲染成"没有卡在你这儿的事"——界面先撒一次谎再改口。
- **修复**: 工作台加载中显示骨架屏与"正在整理你今天该做的事…"，不再输出结论；
  用例侧改为等待"结论态"（有事项 / 上手清单 / 空态）而不是等区块可见。

### 验证

- 后端 `mvn test`：**137 通过**（v2.18.4 为 133，新增 4 条）。
- 前端 `vue-tsc` 通过；`e2e/next-step.mjs` **6/6 连跑两次**稳定；`e2e/chain-links.mjs` **5/5**。
- 真实栈：两次启动 `user_roles` 行数 13 → 13；`/api/role/user/1/assignments` 返回 1 条。

---

## v2.18.4 — 主链路给出「下一步」+ 修菜单可点却进不去的权限口径 (2026-11-23)

> 上一轮（v2.18.3）把断掉的线接上了，这一轮回答"接上之后每一步该点哪里"：
> P1 工作项详情的四段链路、P2 工作台首屏的"接下来做什么"、P3 每页一句话定位。
> 顺带挖出一个"看得见、进不去"的权限口径问题。

### BUG-097: 「设置」菜单能看见，点进去被弹回工作台 [High]

- **现象**: 登录一个 `users.role = ROLE_ADMIN`、但 RBAC 里只有 DEVELOPER 的账号，
  侧边栏「设置」分组正常显示（含角色权限 / 操作审计 / Webhook / 邮件日志），
  点任一条却跳回工作台，顶部提示"无访问权限：role.manage"。
- **根因（两条口径打架）**:
  1. 菜单可见性 = RBAC 权限码 **∪** 旧字段 `ROLE_ADMIN`（v2.18.3 的 `isLegacyAdmin` 兜底）；
  2. 路由守卫的 `meta.requiresPermission` 只判 RBAC —— 于是"菜单按并集显示、守卫按 RBAC 拒绝"。
  这与后端 `AccessControlService.isSystemAdmin`（同样是并集）也不一致。
  另外 `store/permission.ts` 的 `fetch()` 写的是 `if (loading.value) return`，
  两个入口（MainLayout 挂载 + 路由守卫）同时触发时，后到的那次拿到 `undefined` 就走，
  `loaded` 仍是 false → `has()` 判无权限。
- **修复**:
  - 守卫与后端同口径：`permStore.has(code) || userInfo.role === 'ROLE_ADMIN'`；
  - `fetch()` 改为**返回同一个在途 Promise**（`inflight`），并发调用都等同一个请求；
    同一会话成功拉取后不再重复请求。
- **决定性对照（真实栈 + 真实浏览器）**: 临时把 lisi 的 `users.role` 改成 `ROLE_ADMIN`
  （RBAC 仍是只有 14 个码的 DEVELOPER），访问 `/admin/audit-logs`：
  - 守卫只判 RBAC（旧行为）：`url=/`、页面没渲染 → **点进去被弹回**；
  - 守卫判并集（修复后）：`url=/admin/audit-logs`，页面与说明文案正常渲染。
  验证后已把 lisi 的角色改回 `ROLE_MEMBER`。

### P1: 工作项详情给出「下一步」（四段链路 + 唯一主动作）

- **问题**: 链路各段散落在不同地方 —— 状态在「基本信息」的下拉框、验收在第六个 Tab、
  报告在项目菜单里。做完一件事之后，界面上没有任何地方告诉你"然后呢"。
- **实现**: `IssueDetailDialog.vue` 顶部新增「下一步」条：
  - 四段节点 `待办 → 进行中 → 待验收 → 已完成`，按 status + 最新验收记录高亮"走到哪一段"；
  - 一句话说明 + 一个主动作（必要时附第二个出口）：
    待办→**开始处理**；进行中→**提交验收**（可直接拉起提交弹窗）或直接标记完成；
    验收中→**去验收处理**；被打回→**重新提交验收**（带打回原因）；已通过→**标记完成**；
    已完成→**查看项目报告** / 回到看板。
  - 状态推进复用「保存」的同一份载荷（抽出 `buildPayload()`），所以看板列、bugStatus、
    依赖字段不会两条路分叉；失败会回滚界面状态，不让界面骗人。
  - `IssueReviewPanel` 通过 `@loaded` 回传验收记录（详情页不再重复请求），
    并 `defineExpose` 出 `openSubmitDialog()` 供「下一步」直接调用。

### P2: 工作台首屏「接下来做什么」

- **问题**: 首屏是"平台有什么"（统计卡 + 四五个面板），不是"你现在该做什么"；
  0 数据时更是全 0，只能靠新手引导讲控件。
- **实现**: `Dashboard.vue` 在统计卡下面加一块：
  - 有数据时按"卡住别人 → 卡住自己 → 快到期"排序给最多三件事（被打回 / 待我处理 / 已逾期 /
    进行中 / 待开始），每条直达对应工作项；
  - 一个项目都没有时切成三步上手清单：建项目 → 建迭代 → 建第一个任务。

### P3: 每页一句话定位（`PageHint`）

- 新增 `components/common/PageHint.vue`，给 Webhook 集成、操作审计、邮件发送日志、公告、
  日历、收件箱、邮箱绑定七个页面各补一句"这一页解决什么问题"。
- Webhook 那一句如实写明**当前只覆盖工作项新建/更新/删除三种事件** ——
  以前页面看着像通用集成，实际只在这三处触发（v2.18.3 审计发现），与其让人猜不如写在页面上。

### 验证

- 新增 `e2e/next-step.mjs`：**6/6 通过**（四段链路文案与主动作、点「开始处理」后接口状态真的变
  IN_PROGRESS、提交验收弹窗被拉起、首屏三件事可点且直达、审计页说明文案渲染）。
- 回归 `e2e/chain-links.mjs`：**5/5 通过**。
- 前端 `npm run build`（含 `vue-tsc`）通过；本轮无后端改动。
- 用例造出来的工作项由脚本删除（走 `DELETE /api/issues/{id}`，服务端软删），
  临时改的 `users.role`、临时授予的角色、审批与通知数据均已还原/清理。

---

## v2.18.3 — 功能链路闭合：把"散着的功能"接成一条路 (2026-11-23)

> 起因是你那句"很多功能遍布很散，没有形成一股完整的链条……很多东西浮于形式"。
> 逐个查下去，功能其实都在，坏的是**页与页之间的那一步**：入口指向重复、链接落不到地方、
> 通知点了没反应、菜单还在用旧字段判断。这一轮**不加任何新功能**，只把已有的线接上。

### BUG-093: `@RequirePermission` 切面 NPE，「角色权限」页所有写操作 500 [High]

- **现象**: `POST /api/role/assign` 直接 `500 服务器内部错误`。后端日志：
  `NullPointerException: Cannot invoke "com.mimo.common.RequirePermission.scopeType()" because "rp" is null`。
- **根因**: `PermissionAspect` 写的是 `@Around("@annotation(rp) || @within(rp)")`。
  两个切点用 `||` 合并时，参数绑定**只在命中的那一支有效**，另一支传 `null`；
  `RoleController` 用的是方法级注解 → 命中 `@annotation`，`@within` 那支给的就是 `null`。
- **影响**: 角色新增 / 删除 / 分配 / 撤销 **四个写接口全部 500** ——
  也就是说 v2.18.2 刚统一的 RBAC 权限口径，在管理页面上根本没有被真正用过。
- **修复**: 切点改成全限定名（不再绑定参数），advice 内用 `resolveAnnotation()` 依次从
  方法 → 实现方法 → 声明类取注解；取不到就放行而不是 NPE。
- **验证**: 新增 `PermissionAspectTest` 5 项（方法级拒绝 / 方法级放行 / 类级生效 / 未登录 401 /
  无注解放行）；真实栈 `POST /api/role/assign` → `code=200`，`DELETE /api/role/assign` → `code=200`
  （修复前同一个请求是 500）。

### BUG-094: 所有通知邮件里的「查看详情」都是死链 [High]

- **现象**: `EmailNotificationService#buildActionUrl` 给 comment / assignment / mention / issue_status
  一律返回 `/issues/{id}`；而 `frontend/src/router/index.ts` **没有这条路由**，也没有 `addRoute`
  动态注册 → 点开被 catch-all 兜走，落到登录页或工作台。等于每封通知邮件的按钮都作废。
- **修复**: 新增落地页 `frontend/src/views/IssueRedirect.vue` + 路由 `issues/:id`：
  用 issueId 反查 projectId，再 `replace` 到 `/projects/{pid}/board?issue={id}`（用 replace 是为了
  按"返回"不回到中转页）；403 / 404 分别给出"无权限 / 已删除"的提示与两个出口，不留白屏。
  后端不用改 —— 它拼的 `/issues/{id}` 现在真的存在了。
- **验证**: `e2e/chain-links.mjs` 用例 2，真实浏览器访问 `/issues/13` →
  落到 `/projects/1/board?issue=13` 且详情弹窗打开。**基线（改动收起后）同一用例 20s 超时失败。**

### BUG-095: 工作台 4 个快捷入口指向同一个页面 [Medium]（KNOWN-014 收口）

- **现象**: `Dashboard.vue` 的 `quickActions` 里「项目管理 / 看板视图 / Sprint / 项目报告」
  四项 `route` 全是 `/projects` —— 点"看板视图"永远看不到看板，用户以为功能没做。
- **修复**: 改为 `computed`，看板 / 迭代 / 报告带上「我的项目」第一个（接口按最近活跃返回）的
  projectId；没有项目时退回项目列表，并用按钮 title 说明"先创建或加入一个项目"。
- **验证**: `e2e/chain-links.mjs` 用例 1，落到 `/projects/1/board`，title=`打开「Mimo 演示项目」的看板`
  （基线 15s 超时失败）。

### BUG-096: 审批类通知点了回工作台 [Medium]

- **现象**: `handleNotifClick` 只认 `relatedType === 'ISSUE'`，其余一律 `router.push('/')`。
  审批结果通知（`relatedType = APPROVAL_REQUEST`）就这样被吞掉 —— 收到"审批已通过"，
  点进去却回到工作台，还得自己去设置里翻。
- **修复**: ISSUE → `/issues/{id}`（和邮件同一个入口，一处修两处通）；
  APPROVAL_REQUEST → `/admin/approvals?id={id}`；`ApprovalList.vue` 支持 `?id=`，
  高亮那一行并在顶部提示"来自通知"。
- **验证**: `e2e/chain-links.mjs` 用例 5（lisi 提 PROJECT_UPDATE → admin 通过 → lisi 点通知 →
  `/admin/approvals?id=3`）；基线代码读 `git show HEAD:` 可见只有 ISSUE 分支、其余 `push('/')`。

### 技术债（不计入条目）：前端「设置」菜单改按 RBAC 能力判断

- **现象**: `MainLayout.vue` 用 `userStore.userInfo?.role === 'ROLE_ADMIN'` 决定要不要显示整个
  「设置」分组。后端 v2.18.2 已把"是不是管理员"收敛到 `AccessControlService`（RBAC 优先），
  前端还在看旧字段 → 只在 RBAC 里有角色的管理员**后端放行、前端藏起来**。
- **修复**: 用 `usePermissionStore` 逐项判权限码（`level.manage` / `role.manage` /
  `approval.manage` / `audit.log.view` / `settings.manage`），分组成员为空则整组不显示；
  旧字段只保留"权限码还没拉回来"时的兜底，避免刷新瞬间菜单闪一下。
- **验证**: `e2e/chain-links.mjs` 用例 3 —— lisi（`users.role=ROLE_MEMBER`）临时授予 RBAC
  `SUPER_ADMIN`：授权前看不到管理项 → 授权后看得到 → 用例结束时自动撤销。
  基线代码读的是旧字段，这条恒为 false，所以该用例在基线上必红。

### 等级 ≠ 权限：把话说在页面上

- **问题**: `UserLevel` 后端只有 `UserLevelService` 自己的 CRUD，**没有任何业务逻辑读它** ——
  改 L1-L4 不改变任何人的可用功能。而页面副标题写的是"配置 L1-L4 铭牌权限体系"，与事实不符。
- **处理**: 副标题改为"权益铭牌：只影响展示（头像徽章、等级名），不参与任何权限判断"，
  顶部加一条 `el-alert` 说明"等级 ≠ 权限"并给出跳转「角色权限」的入口。
  **没有删功能**，只是不再让它假装有作用。

### 验证

- `mvn test`：**133 通过**（v2.18.2 是 128，新增 `PermissionAspectTest` 5 项）。
- 前端 `npm run build`（含 `vue-tsc` 类型检查）通过。
- 真实浏览器 `e2e/chain-links.mjs`（新增）：**5/5 通过**；同文件在基线代码上 **2/4 通过**
  （用例 1、2 必红；用例 4/5 是新增后才有诊断力）。
- 真实栈冒烟：`POST /api/role/assign` 200 / `DELETE` 200；`/issues/13` 落地；
  用例产生的审批、通知、临时角色授权已从开发库清理（approvals=0、stray_grants=0）。

---

## v2.18.2 — 技术债清理：权限口径 / AI 可复现 / 通知触发点 (2026-11-23)

> 计划书 §七 的三条遗留项。都不是"新 bug"，是"老做法会持续产生 bug"的结构性欠账，
> 因此登记在本文件但**不计入 BUG/KNOWN 条目数**（统计口径不变，仍为 100）。

### 技术债①: 新旧权限判断并存 → `AccessControlService` 单一入口

- **问题**: 11 处各写各的 `"ROLE_ADMIN".equals(user.getRole())`，公告还从 JWT 的 `ROLE_ADMIN` 授权项里读。
  同一句"是不是管理员"在不同接口上口径不同 —— 计划书原文就是「个别接口可能绕过 RBAC」。
- **取证位置**: `backend/mimo-app/.../service/` 的 `ApprovalService`、`IssueChangeRequestService`、
  `IssueReviewService`、`ProjectAccessService`、`TeamService`、`WorkflowService`、`WikiService`、
  `UserLevelService`，以及 `controller/` 的 `UserLevelController`、`ApprovalController`、`AnnouncementController`。
- **修复**: 新增 `com.mimo.service.AccessControlService`，只回答两个问题：
  `isSystemAdmin`（RBAC 权限码 `role.manage`，V11 里仅授予 SUPER_ADMIN）+ 旧字段兜底；
  `isTeamAdmin`（系统管理员 ∪ RBAC `team.manage` 的 TEAM 作用域 ∪ `team_members.role=ROLE_ADMIN`）。
  两套口径**求并集**：老管理员不会被误挡（回归为零），"只在 RBAC 里有角色、旧字段没同步"的账号也能生效。
  旧字段这条路可用 `mimo.access.legacy-role-fallback=false` 关掉，关掉即纯 RBAC 判定。
- **为什么旧字段先查**: 旧路径各一次查询，RBAC 路径要查角色 + 权限两张表；而
  `ProjectAccessService.requireProject` 在每个请求上都会被调用，让管理员/成员在第一次查询就短路，
  避免所有读接口白多两次 SQL。
- **验证**: `AccessControlServiceTest` 11 项，含"旧字段命中后不再查 RBAC""只在 RBAC 有 `role.manage`
  的账号不再被拒""团队判定必须落在 TEAM 作用域""开关关闭后 `ROLE_ADMIN` 彻底失效"。

### 技术债②: AI 输出不可复现 → 提示词版本化 + 采样参数真的下发

- **取证（两处硬伤）**:
  1. `AiChatRequest.temperature/maxTokens` **一路被丢弃**：`AiService.chat` 调的是 `provider.chat(sys,user)`，
     `DeepSeekProvider` 内部硬编码 `0.7 / 1024`。Controller 里那句
     `.temperature(0.3)  // 低温度保证结构化输出稳定` 是注释，从未生效 —— 结构化输出其实一直按 0.7 采样。
  2. `AiChatResponse.model` 从没被赋过值，`AiProvider` 也没有模型名可问：复盘时连"用的哪个模型"都答不上。
- **修复**:
  - `AiProvider` 新增 `chat(sys, user, temperature, maxTokens)`（抽象）与 `getModel()`；
    原 2 参版本降为 `default` 走默认值，老调用点零改动。
  - `AiService` 每次调用打一行 `[AI] model=… prompt=… temperature=… maxTokens=…`，
    并把 `model / temperature / promptRef` 填进响应；`chatJson` 改走 `chat()`，JSON 分支同样留痕。
  - 新增 `com.mimo.ai.prompt.PromptRegistry` + `PromptTemplate`：6 个提示词
    （`ISSUE_POLISH` / `ISSUE_PRIORITY` / `ISSUE_DRAFT` / `STORY_SPLIT` / `STORY_POINTS` / `CHAT_DEFAULT`）
    集中登记，每个带 `CODE@vN` 与正文指纹（改文案忘改版本号能被抓）；温度与 maxTokens 跟提示词写在一起，
    结构化输出 ≤ 0.3。`AiController` 里 6 处内联 systemMessage 与 `buildParseIssueSystemPrompt()` 全部删除。
- **验证**: `PromptRegistryTest` 7 项（版本格式、结构化提示词温度上限、指纹稳定/随正文变化、
  未登记 code 直接抛、上下文追加不改版本）；`AiServiceTest` 新增 3 项，直接断言
  `verify(aiProvider).chat("sys","hi",0.2,512)`、缺省值回落 `INLINE@v0`、JSON 分支下发 0.3。

### 技术债③: 通知触发点遗漏 → 评论 @提及

- **取证**: `CommentService.create` 只通知 `issue.assigneeId`。评论里写 `@某人` 不会有任何反应，
  而"@ 一下"正是团队里最主要的派活方式。
- **修复**: `parseMentions` 解析提及（收窄字符集：`@张三，谢谢` 解析成「张三」，邮箱 `a@b.com` 不算提及）→
  按用户名查人 → 站内通知 `type=MENTION` + WebSocket 实时推送；跳过作者本人、
  跳过刚收到「新评论」的指派人（同一件事不打扰两次）。
  `NotificationService.mapEmailType` 把 `MENTION` 归到既有的 `comment` 邮件偏好，不新增开关。
- **验证**: `CommentServiceTest` 4 项（被 @ 者收到含任务 key 与作者的通知、自己/不存在的人不通知、
  指派人只收一条、字符集边界）。

- **回归**: `mvn test` **128 项全绿**（改造前 103 项，+25：AccessControlService 11、PromptRegistry 7、
  AiService +3、CommentService +4）。

- **真实栈冒烟**（`java -jar` + 本地 MySQL 8，端口 18080，因为单测用的裸构造覆盖不到新 Bean 的装配）：
  - 应用启动成功 → `AccessControlService` 注入 `RoleService` 无循环依赖，容器正常起来（这是单测看不到的风险）；
  - 评论 `@zhangsan …` → 库里出现 `user_id=2 type=MENTION related_id=13` 的通知（改造前这条记录不可能存在）；
    同一 issue 再发 `@admin 自己@自己` → `MENTION` 计数仍为 1，确认不给自己发；
  - `lisi`（`users.role=ROLE_MEMBER`）发公告 → `code=403 无权操作，仅管理员可发布/编辑公告`，库里没多出行；
  - 临时给 zhangsan 插一条 RBAC `SUPER_ADMIN`（旧字段仍是 MEMBER）→ 同一接口 `code=200` 创建成功，
    随后已删除该临时授权 —— 这就是"两套口径求并集"的实证：改造前这个账号会被挡在门外；
  - `POST /api/ai/estimate-story-points` 日志出现
    `[AI] model=deepseek-chat prompt=STORY_POINTS@v1 temperature=0.2 maxTokens=512`
    （改造前无 prompt 标识，且实际下发的是硬编码的 0.7）。
  - 冒烟用的评论/公告/通知已清理，未在开发库里留下测试数据。冒烟过程中新发现 KNOWN-022。

---

## v2.18.1 — Markdown / 邮件正文 XSS 修复（取证驱动）(2026-11-23)

### BUG-092: 「正则黑名单」清洗挡不住 XSS，`<details ontoggle>` 在真实浏览器里直接执行 [High]

- **严重程度**: High（存储型 XSS —— 恶意内容只要落进评论 / Wiki / 公告 / 报告 / AI 气泡 / 邮件正文，
  点开页面的**其他成员**就会中招；邮件正文那条更糟，发信人可以是团队外任何人）
- **文件**: `frontend/src/utils/markdown.ts`（`renderMarkdown()` 的调用点 6 个：
  `CommentSection.vue`、`Wiki.vue`、`Announcements.vue`、`ReportList.vue`、`AiChatPanel.vue`、`IssueDetailDialog` 相关）、
  `frontend/src/views/EmailInbox.vue`（自己另抄了一份更弱的正则清洗）
- **现象**: 用户输入经 `marked` 渲染后直接 `v-html`。所谓防护是 `sanitize()` 里的 8 条正则：
  删 `<script>`/`<iframe>`/`<object>`/`<embed>`、删带引号的 `on\w+="…"`、删 `javascript:` 字符串。
- **取证方式**: 新增 `e2e/xss-markdown.mjs` —— 不需要后端/前端 dev server，用 Playwright 起真实 Chromium，
  把仓库里真实的 `markdown.ts` 用 esbuild 转译后**原样执行**（不是抄副本），渲染结果用 `innerHTML` 注入
  （与 `v-html` 完全一致），再用 `window.__xssFired` 哨兵判断**脚本是否真的执行**，而不是 grep 关键词。
- **实测（修复前 = git HEAD 的版本，6/10 挡住）**:

  | 载荷 | 结果 |
  |---|---|
  | `<details open ontoggle=window.__xssFired=true>` | **脚本已执行** —— 事件处理器不带引号就不匹配正则 |
  | `[点我](jav&#x61;script:window.__xssFired=true)` | 实体解码后得到 `javascript:` 链接，点一下就执行 |
  | `<math><mtext><table><mglyph><style><img …>` | mXSS 解析器混淆，`<style>` 留在 DOM 里 |
  | `<style>div{background:url("javascript:…")}</style>` | `<style>` 标签根本没被处理 |

  邮件正文那份清洗连 `javascript:` 都不删，同一批载荷全过。
- **根因**: 用正则做 HTML 过滤 —— 正则不懂 HTML 解析，引号可有可无、字符可用实体编码、
  浏览器还会为修正畸形标签重新分组（mXSS）。黑名单又永远漏项。
- **修复**: 换成 DOMPurify（按真实 DOM 解析 + 白名单重建），`sanitizeHtml()` 统一出口，
  Markdown 与邮件正文共用；`dompurify` 从 `jspdf`/`html2pdf.js` 的间接依赖提为直接依赖（`^3.4.8`）。
- **验证**: `node e2e/xss-markdown.mjs` 当前工作区源码 **10/10 PASS**（含"正常 Markdown 仍能渲染"回归项），
  同一脚本跑修复前的 `git HEAD` 版本稳定复现 3 条失败 + 1 条真执行，证明用例本身有诊断力；
  `npm run build`（vue-tsc + vite）通过，新增 DOMPurify 使 markdown 共享块 69.6 kB / gzip 23 kB。
- **仍未做**: 后端存储前不做 strip（只靠前端白名单，导出/第三方消费方仍需自行转义）；
  `Profile.vue` 的活动流 `v-html="item.text"` 走的是后端拼的文案，本次未纳入。

---

## 历史补录 — 2026-11-20 审计

> 用户要求"系统出现过的 bug 都要登记"。审计方式：把仓库里所有 `fix:` 提交拉出来，
> 逐条对照 bug-log 的条目，找出**改了代码但没写文档**的 8 个问题（BUG-084~091）。
> 这些都不是新问题，是当时直接修掉、漏了记录的；细节以对应提交的 diff 为准。

### BUG-084: 移动/删除任务报 500，`Field 'user_id' has no default value` [High]

- **严重程度**: High（看板核心操作直接不可用）
- **文件**: `BoardController` / `BoardService`、`IssueController` / `IssueService`
- **现象**: 拖拽移动任务、删除任务返回 500，后端日志为 `Field 'user_id' has no default value`。
  两次独立踩坑：v2.6.2（删除）、v2.6.4（拖拽移动）。
- **根因**: 写 `activity_logs` 时 `user_id` 为必填，但 controller → service 链路没把当前用户传下去。
- **修复**: 两个入口都补 `userId` 透传（提交 `056b3a0`、`9af0c17`）。
- **教训**: 审计日志类"横切"字段必须由 service 显式接收，不能依赖 `SecurityContext` 隐式取（单测里没有上下文就会炸）。

### BUG-085: `spring.sql.init` 在 Spring Boot 2.7 + MySQL 下不执行迁移，缺表导致接口 500 [High]

- **严重程度**: High（本地/服务器都可能缺表，表现为某个模块整体 500）
- **文件**: `backend/mimo-app/src/main/java/com/mimo/config/MigrationRunner.java`、`application.yml`
- **现象**: 本地库 `work_logs` 表一直没被创建，打开看板时 WorkLog 接口 500。
- **根因**: `spring.sql.init` 在 2.7 上的行为依赖 `schema.sql` 位置与数据源初始化时机，对 MySQL 不可靠；
  迁移脚本写进 `spring.sql.init.data-locations` 后并没有按预期执行。
- **修复**: 改为自定义 `MigrationRunner implements ApplicationRunner`，启动时显式按版本号执行 `V*.sql`，
  重复执行把 `Duplicate column` / `already exists` 视为已执行（提交 `80d5adf`）。
- **后续**: 这个类后来又修过两次——注释剥离（V17 文件名以注释开头被整条跳过）与连接泄漏（没归还 Hikari 连接）。

### BUG-086: 甘特图接口 404（部署跑的是旧 jar）+ 前端 5xx 拦截器吞掉后端错误信息 [High]

- **严重程度**: High（新功能"写了但没上线"，且错误提示无法排障）
- **文件**: `backend/pom.xml`、`application.yml`、`frontend/src/api/request.ts`、`IssueDetailDialog.vue`
- **现象**: 甘特图页面 404；同时 AI 创建任务失败时前端只弹"服务器错误"，看不到后端具体原因。
- **根因**: ① 部署打包没有显式 `mainClass`，repackage 出来的 jar 不是最新代码，`GanttController` 根本没加载；
  ② `request.ts` 的 5xx 分支只用了通用文案，丢掉了 `response.data.message`。
- **修复**: pom 显式指定 mainClass + 启用一次性迁移；拦截器改成 4xx/5xx 都优先展示后端 message（提交 `b36f18b`）。

### BUG-087: 新用户/无项目成员用户的工作台显示全库统计，而不是零数据 [Medium]

- **严重程度**: Medium（新注册用户打开首页就看到别人的任务量，数据口径错误）
- **文件**: `backend/.../service/DashboardService.java`
- **现象**: 刚注册、不属于任何项目的账号，工作台统计卡片有数字（把全库记录算进去了）。
- **根因**: 统计查询没有按"当前用户可访问的项目集合"过滤，直接全表统计。
- **修复**: 重写 DashboardService，无项目成员关系时返回零数据（提交 `f72e56a`，随后 `be3aefb` 让文案区分
  "没有项目"与"有项目但没任务"两种空态）。
- **教训**: 所有聚合接口都要先收敛"可见范围"，再统计。

### BUG-088: 工作台背景不是纯白底（MagnetLines 装饰层压在白底上）[Low]

- **严重程度**: Low（观感问题）
- **文件**: `frontend/src/views/Dashboard.vue`
- **现象**: 工作台页面整体偏灰/有网格纹理，与其它页面的纯白卡片不一致。
- **修复**: 移除 MagnetLines 背景层（提交 `ac88330`）。
- **备注**: 属于早期"炫技装饰"留下来的，后续统一到设计 token。

### BUG-089: 登录/注册页品牌名与光效不一致（品牌名用发光字抢焦点）[Low]

- **严重程度**: Low（视觉一致性）
- **文件**: `frontend/src/components/layout/AuthLayout.vue`、`views/Register.vue`
- **现象**: 登录页 Mimo 品牌名带 ShinyText 流光，比表单还抢眼；注册页表单标题又没有同样的强调，两页观感割裂。
- **修复**: 品牌名恢复静态深色 `#1a1a2e`，把紫光效果挪到注册页表单标题上，与登录页对齐（提交 `eebac92`、`f71c8df`）。

### BUG-090: 本地 java 进程持有 jar 的 mmap 锁，`mvn clean` 删不掉文件导致部署失败 [Medium]

- **严重程度**: Medium（部署脚本第一次跑必失败，且报错看不出原因）
- **文件**: `deploy.ps1`
- **现象**: 后端还在跑的时候执行部署脚本，`mvn clean` 报无法删除 `mimo-app-*.jar`。
- **根因**: Windows 上运行中的 JVM 对 jar 持有内存映射锁；脚本没有先停旧进程。
- **修复**: deploy.ps1 增加 0/4 "Kill local Java"阶段（WMI 按 jar 名找进程并 `Stop-Process`），
  并给 `mvn clean package` 加 3 次重试（提现 Defender/文件系统瞬时占用，提交 `000b9d6`）。
- **备注**: 本次开发中又踩过一次同样的坑（会话里因为 jar 被占用导致 `mvn package` 失败），说明这个保护是必要的。

### BUG-091: 前端构建/运行时导入错误集合（import 路径、缺失导入）[Low]

- **严重程度**: Low（构建直接红，但一眼可见、修起来快）
- **文件**: `components/issue/shared/CommentSection.vue`、`components/common/AiChatPanel.vue`、`views/AuthLayout.vue`
- **现象与修复**:
  - `CommentSection.vue` 引用 `@/stores`（复数），实际目录是 `@/store` → 构建报模块找不到（提交 `e1c57cb`）
  - `AiChatPanel.vue` 用了 `computed` 但没从 `vue` 导入 → 运行时 `computed is not defined`（提交 `0bc60e9`）
  - 同一批 TS 构建错误（8 处）随 `init.html` 粒子动画一起修掉（提交 `0f63ca3`）
- **教训**: 这些都能被 `vue-tsc` 拦住，所以 `npm run build` 必须进 CI，不能只在发布前手动跑。

---

## v2.17.0 — 新手引导重做 (2026-11-20)

> 触发原因：用户反馈"这个引导太简陋而且有逻辑问题"。
> 用真实浏览器把旧引导的完整生命周期跑了一遍（自动触发 → 逐步 → 跳过 → 关闭 → 重播），
> 确认了 4 个逻辑问题，外加 2 个本轮踩到的文档/工具链问题，一并登记。

### BUG-078: 引导第 3 步锚点与文案不符——锚在「创建任务」按钮上讲 Sprint [High]

- **严重程度**: High（引导把人指到错误的位置，比没有引导更糟）
- **发现版本**: v2.17.0（读代码 + 浏览器逐步确认）
- **文件**: `frontend/src/composables/useTour.ts`
- **现象**: 引导共 3 步。第 1 步锚 `#create-task-btn` 讲"创建任务"；第 2 步讲"看板列"（居中气泡 + 手动给第一列加 outline）；
  第 3 步的 `element` **仍然是 `#create-task-btn`**，文案却是"Sprint 迭代：创建 Sprint 来规划迭代周期，
  使用燃尽图跟踪团队进度"。用户看到一个高亮的"新建任务"按钮，被告诉这是 Sprint 功能。
- **根因**: 三步共用同一个选择器，写的时候省事复制粘贴；第 3 步本想讲侧边栏/Sprint 入口却没有对应的稳定选择器。
- **修复**: 步骤改为"锚点函数 + 找不到就跳过"，重写为 3 个主题共 17 步（欢迎 5 / 看板 6 / 协作 6），
  每步锚到真实的元素：`#create-task-btn`、`.board__columns`、`.issue-card-wrapper`、`.board__filters`、
  `.mimo-sidebar__menu`、`.cmd-trigger`、`.ai-chat-panel__trigger`，以及按文案定位的侧边栏菜单项（迭代/交付分析/知识库）。
- **验证**: `e2e/tour.mjs` 断言看板主题进度为 `1 / 6`，逐步标题与锚点一致（用例 1、6）

### BUG-079: 引导遮罩会锁死整站点击，退出路径不可靠（body 残留 driver-active）[High]

- **严重程度**: High（用户第一反应是"页面卡死了"，直接把新用户劝退）
- **发现版本**: v2.17.0（浏览器实测）
- **文件**: `frontend/src/composables/useTour.ts`
- **现象**: 引导自动弹出后，遮罩拦截全站点击——实测此时点看板卡片无效（`clickable=false`）。
  driver.js 给 `<body>` 加的 `driver-active` 是 `pointer-events: none` 的来源；
  只要销毁路径没走到（实例被覆盖、手动删 DOM、路由中途切换），这个类就留在 body 上，
  引导消失了但整站永远点不动。本项目的 E2E 用例里早就有"必须手工 `body.classList.remove('driver-active')`"的绕行代码，
  说明这个问题在实际使用中反复出现。
- **根因**: 只在 `onDestroyed` 里做收尾，没有兜底清理；也没有"已有实例先销毁"的保护。
- **修复**: 所有退出路径（完成 / 跳过 / Esc / 关闭 / 路由切换）统一走 `safeDestroy()`：
  销毁实例 → 移除 `.driver-overlay`、`.driver-popover`、`#driver-dummy-element` → 清 `driver-active-element` 等类
  → 清 body/html 上的 `driver-active`、`driver-fade`、`driver-simple` → 还原 `pointer-events`。
  路由 `watch` 里调用 `abortTourOnNavigate()`，切换页面不会把遮罩带到新页面。
- **验证**: `e2e/tour.mjs` 用例 2（跳过后 popover/overlay 均为 0、body 无 driver-active）、
  用例 4（跳过后卡片可点）、用例 7（Esc 退出后同样干净）

### BUG-080: 引导入口"看过一次就永久消失"，跳过也算完成 [Medium]

- **严重程度**: Medium（新用户想再看一遍时找不到入口）
- **发现版本**: v2.17.0
- **文件**: `frontend/src/composables/useTour.ts`、`components/layout/MainLayout.vue`
- **现象**: 账号菜单里的「功能引导」带 `v-if="!tourDone"`，而 `tourDone` 是 `onMounted` 时
  从 localStorage 读的一次性快照——引导一结束就再也不更新，条目状态和真实状态脱节；
  同时 `onDestroyed` 无条件 `markTourCompleted()`，**点「跳过」也被记成完成**，于是入口彻底消失，
  用户没有任何办法把引导调回来看。
- **根因**: 引导状态只有一个布尔值，且"跳过"与"完成"没有区分；入口存在性绑在这个布尔上。
- **修复**: 状态改成按主题记录的 `{ status: 'done'|'skipped', v, at }`（`mimo_tour_state`，带 `TOUR_VERSION`）；
  跳过只记 `skipped`，不影响下次；菜单入口改为常驻三个主题（快速上手 / 看板实操 / 协作与治理），
  点任意一个都强制重播（`force: true`）。旧的 `mimo_tour_completed` 标记做了自动迁移。
- **验证**: `e2e/tour.mjs` 用例 3（跳过后 `status=skipped`）、用例 5（入口常驻）、
  用例 6（能重播）、用例 9（走完最后一步才记 `done`）

### BUG-081: 引导可从任意页面触发，但内容写死看板 [Medium]

- **严重程度**: Medium（在工作台点「功能引导」，看到的是看板相关的三步文案和居中气泡）
- **发现版本**: v2.17.0
- **文件**: `frontend/src/composables/useTour.ts`
- **现象**: 自动触发只在 `/projects/:id/board` 生效，但同一套步骤也能从账号菜单手动调用；
  driver.js 对找不到的 `element` 会退化到一个屏幕中央的 0×0 dummy 元素，
  于是气泡悬空显示"创建任务 / 看板列 / Sprint 迭代"，与当前页面毫无关系。
- **根因**: 一套步骤不分页面，且没有"锚点不存在时怎么办"的策略。
- **修复**: 主题化 + 页面守卫：`board` 主题要求路径含 `/board`，`collab` 要求 `/projects/`，
  不满足时只提示"看板引导需要在项目看板页启动"，不启动也不再把这个主题记成已完成；
  步骤锚点解析不到就跳过该步，整套都解析不到则提示"当前页面没有可引导的内容"。
- **验证**: `e2e/tour.mjs` 用例 8（首页点「看板实操」→ popover=0 且提示需要在看板页启动）

### BUG-082: 文档把 SSE 流式对话写成 GET，实现是 POST [Low]

- **严重程度**: Low（照文档接第三方会直接 405）
- **发现版本**: v2.17.0
- **文件**: `CLAUDE.md`、`AGENTS.md`
- **现象**: 两处文档写 `SSE流式对话(GET /api/ai/chat/stream)` / `GET /api/ai/chat/stream (SSE)`，
  但 `AiController` 是 `@PostMapping("/chat/stream")`——早期为了绕开 URL 长度限制从 GET 改成了 POST，
  文档没跟上。按文档发 GET 会拿到 405。
- **修复**: 文档改为 `POST /api/ai/chat/stream`（body 传 `message` / `systemPrompt`），并说明为什么用 POST。

### BUG-083: e2e 运行说明与实际不符，跑一次就弄脏工作区 [Low]

- **严重程度**: Low（第一次照着 README 跑必然失败）
- **发现版本**: v2.17.0
- **文件**: `e2e/README.md`、`e2e/core-flows.mjs`
- **现象**: README 写 `npm i -g playwright` + `node e2e/core-flows.mjs`，但 ESM 的 `import 'playwright'`
  不会去全局目录找，实际报 `ERR_MODULE_NOT_FOUND`；另外脚本把 `shots-suite/`、`suite-report.md`、
  临时附件都写进**当前工作目录**（仓库根），跑一次 `git status` 就多出一堆未跟踪文件。
- **修复**: 支持 `PLAYWRIGHT_MODULE` 指向仓库外的 playwright 包；产物统一落到脚本同目录；
  新增 `e2e/.gitignore`；README 补上准确的运行命令与环境变量说明。

---

## v2.16.2 — Wiki 目录越权修复 + 请求参数校验 (2026-11-20)

> 触发原因：KNOWN-017 的"越权场景未验证"一直没做。补了一套接口级越权用例
> （`e2e/authz.mjs`，注册一个不在团队里的外人账号去打 23 个读接口），第一次跑就漏了一个。

### BUG-076: Wiki 目录树未校验项目成员，任何登录用户可列出他人知识库结构 [High]

- **严重程度**: High（跨租户信息泄漏，无需任何特殊权限）
- **发现版本**: v2.16.2（越权用例首跑）
- **文件**: `backend/mimo-app/src/main/java/com/mimo/service/WikiService.java`、`controller/WikiController.java`
- **现象**: `GET /api/wiki/tree?projectId=1` 用一个刚注册、不属于任何团队的外人账号调用，
  返回 200 与完整目录：页面标题、作者、更新时间、层级结构。
  同一批对照接口（页面详情 `/wiki/pages/{id}`、版本历史、附件列表）都正确返回 403「无权访问该项目知识库」。
- **根因**: `getTree(Long projectId)` 只调了 `requireProject(projectId)`（确认项目存在），
  漏掉了其它 Wiki 接口都在用的 `requireMember(projectId, userId)`；
  Controller 也没把 `Authentication` 里的 userId 传进来——签名里压根没有 userId，所以"忘了校验"在编译期看不出来。
- **修复**: `getTree(Long projectId, Long userId)` 内部改调 `requireMember`，Controller 传入 `getUserId(auth)`；
  成员访问路径实测仍为 200，没有把授权改成一刀切。
- **验证**: `e2e/authz.mjs` 25 条断言全 PASS（23 个越权目标全部 403、成员读目录 200、缺参数 400）；
  新增 `WikiServiceTest` 2 项回归（非成员被拦且不再查目录内容、项目不存在报 404）

### BUG-077: 缺少必需参数返回「服务器内部错误」，把调用方错误伪装成服务端崩溃 [Medium]

- **严重程度**: Medium（排障成本高：前端少传一个参数，看起来像后端挂了）
- **发现版本**: v2.16.2
- **文件**: `backend/mimo-app/src/main/java/com/mimo/common/GlobalExceptionHandler.java`
- **现象**: `GET /api/wiki/search?projectId=1`（漏了 `q`）返回
  `{"code":500,"message":"服务器内部错误"}`，HTTP 也是 200；`GET /api/issues/abc`（id 非数字）同样 500。
- **根因**: `GlobalExceptionHandler` 只处理了 `BusinessException` / `BindException` / `AccessDeniedException`，
  `MissingServletRequestParameterException`、`TypeMismatchException`、`HttpMessageNotReadableException`、
  `MethodArgumentNotValidException` 全部落到兜底的 `Exception` 分支 → 500。
- **修复**: 四类调用方错误逐一接管，统一返回 400 + 具体原因
  （`缺少必需参数: q` / `参数类型不正确: id` / `请求体格式不正确，需要合法的 JSON` / 字段校验消息）；
  路径变量转换失败时 `propertyName` 为 null 的坑用 `MethodArgumentTypeMismatchException.getName()` 单独处理。
- **验证**: `GlobalExceptionHandlerTest` 3 项；接口实测：
  缺 `q` → 400「缺少必需参数: q」，`/issues/abc` → 400「参数类型不正确: id」

---

## v2.16.1 — AI 降级链路修复（无 Key 场景）与前端解包修复 (2026-11-20)

> 触发原因：KNOWN-018「未配置 AI Key 时的用户提示未验证」一直没有实测。按"AI 不可用时
> 应该降级、应该给友好提示"的规格跑了一遍，发现降级路径不是降级，而是把错误当成结果。

### BUG-072: AI 不可用时 `/ai/polish` 把错误说明当润色结果返回 200 [High]

- **严重程度**: High（会把用户正文直接改坏）
- **发现版本**: v2.16.1（KNOWN-018 实测）
- **文件**: `backend/mimo-app/src/main/java/com/mimo/ai/AiProvider.java`、`DeepSeekProvider.java`、`AiService.java`、`ai/dto/AiChatResponse.java`、`controller/AiController.java`
- **现象**: 未设置 `DEEPSEEK_API_KEY` 时 `POST /api/ai/polish` 返回
  `{"code":200,"data":"AI 服务未配置，请设置环境变量 DEEPSEEK_API_KEY"}`。
  前端把 `data` 当润色结果展示，用户点「应用」后任务描述被整段替换成这句错误提示——正文丢失。
- **根因**: `AiProvider.chat()` 的契约是"返回字符串内容"，未配置 Key 和调用异常时把错误说明
  当成内容返回；`AiChatResponse` 又没有错误标记，`AiController.polish` 无从判断，
  只能 `Result.success(response.getContent())`。
- **修复**: 引入 `AiUnavailableException`（message 直接面向用户，细节只进日志）+
  `AiProvider.isConfigured()` + `AiChatResponse.error` 标记；
  provider 未配置/调用失败一律抛异常（流式则推送同一句说明后结束）；
  `AiService.chatWithQuota` 捕获后返回带 error 标记的响应；
  `polish` 检测到 `hasError()` 返回 `503`，前端只弹提示、不动正文。
- **验证**: 未配置 Key 下 `polish` → `{"code":503,"message":"AI 服务未配置…"}`；
  浏览器用例断言"点润色后描述框内容不变、无预览卡、有错误提示"（`e2e/ai-degrade.mjs` 3/3 PASS）

### BUG-073: 解析类接口把上游原文拼进 500 消息，且失败也扣配额 [Medium]

- **严重程度**: Medium（内部实现细节泄漏到用户提示；配额被白白消耗）
- **发现版本**: v2.16.1
- **文件**: `backend/mimo-app/src/main/java/com/mimo/ai/AiService.java`、`controller/AiController.java`、`common/ResultCode.java`
- **现象**: `POST /api/ai/suggest-tasks` 返回
  `{"code":500,"message":"AI 拆分失败: AI返回格式异常: AI 服务未配置，请设置环境变量 DEEPSEEK_API_KEY"}`
  ——前端弹出的 toast 直接暴露出"AI返回格式异常"这类实现细节。
  同时 `/api/ai/usage` 的 `used` 在失败后也会 +1。
- **根因**: `AiService.chatJson` 把模型原始返回的前 200 字符拼进异常消息；controller 的
  `catch (Exception e)` 又把 `e.getMessage()` 原样透出；`chatWithQuota` 先 `recordUsage` 再判断结果。
- **修复**: `chatJson` 原始内容只写日志（截断 300 字），异常消息改为
  「AI 返回的内容无法解析，请重试」；controller 区分 `AiUnavailableException`（503，友好文案）
  与其它异常（500，通用文案）；`chatWithQuota` / `chatStreamWithQuota` 加 `isConfigured()`
  前置判断，失败不计用量；`ResultCode` 新增 `SERVICE_UNAVAILABLE(503)`。
- **验证**: 同上三接口返回 503 + 中文说明；`used` 在多次失败后仍为 0

### BUG-074: 前端 `api/ai.ts` 解包多了一层，AI 功能整体失效 [High]

- **严重程度**: High（AI 相关功能实际全部不可用，但看起来"能点"）
- **发现版本**: v2.16.1（排查 BUG-072 时发现 AI 面板 Provider 一直显示 `Unknown`）
- **文件**: `frontend/src/api/ai.ts`
- **现象**: AI 面板 Provider 标签永远 `Unknown`、用量永远 `0/100`；润色返回空串
  （点「应用」等于清空描述）；优先级建议永远落回 `MEDIUM / 无法解析AI响应`；
  智能创建、Story 拆分拿不到结构化数据。后端接口日志显示 200 且内容正常。
- **根因**: axios 响应拦截器 `request.ts` 已经把 `Result` 本体返回
  （`return res`，`res` 即 `response.data`），业务数据就在 `res.data`；
  `api/ai.ts` 里却写 `res.data?.data`，多解一层永远拿到 `undefined`，
  于是全部走了 `|| 默认值` 兜底。同仓其它 api 模块（issue/rag/role…）都是正确的 `res.data`。
- **修复**: 6 处 `res.data?.data` → `res.data`（polish/priority/parse-issue/suggest-tasks/
  estimate-story-points/usage），并给润色加空值防御（空内容抛错，不写回表单）
- **验证**: `e2e/ai-degrade.mjs` 第 1 条断言 Provider 与提示条正常；`npm run build` 通过

### BUG-075: 任务详情「AI 润色」是死代码，按钮从来没渲染出来 [Medium]

- **严重程度**: Medium（功能宣称有、界面没有）
- **发现版本**: v2.16.1
- **文件**: `frontend/src/components/issue/IssueDetailDialog.vue`
- **现象**: `handlePolish` / `applyPolish` / `polishedText` 三个成员都有定义，
  但模板里没有任何按钮引用它们，「AI 润色」实际不可达；同页的「AI分析」按钮有入口。
- **修复**: 在基本信息页签增加「AI 润色描述」按钮 + 结果预览卡（取消 / 应用到描述），
  三种工作项类型的描述都绑在 `form.description` 上，一处入口全部生效；
  描述为空时按钮禁用，避免无意义调用
- **验证**: 按钮在真实浏览器里渲染且 disabled 状态随描述内容变化；应用流程走预览卡二次确认

---

## v2.16.0 — 看板进行中自动计时 (2026-11-20)

### BUG-071: 停止计时不生效——MyBatis-Plus `updateById` 默认忽略 null 字段 [High]

- **严重程度**: High（功能看起来做了，实际"停表"永远失败）
- **发现版本**: v2.16.0（开发过程中由接口验证发现）
- **文件**: `backend/mimo-app/src/main/java/com/mimo/entity/Issue.java`
- **现象**: 把任务从「进行中」拖到「已完成」后，`in_progress_seconds` 确实累加了，但
  `in_progress_started_at` 仍是旧时间，看板上已完成的任务还在"继续计时"
- **根因**: 停止计时依赖把 `inProgressStartedAt` 置为 `null`，而 MyBatis-Plus 的 `updateById`
  默认策略是 `NOT_NULL`（忽略 null 字段），这条 UPDATE 里根本没有 `in_progress_started_at` 列。
  同类坑在 v2.13.8 Wiki 目录拖拽（`parentId=null` 移回根级）已经踩过一次
- **修复**: 字段上加 `@TableField(updateStrategy = FieldStrategy.IGNORED)`，强制把 null 写进 UPDATE
- **验证**: 接口复跑 `待办 → 进行中 → 已完成`：`startedAt` 由 `null` 变为时间戳再回到 `null`，
  `seconds` 从 0 累加到 6；UI 上已完成卡片只剩灰色累计时长
- **经验**: 凡是"取消/清空"类字段更新，都要显式确认 null 是否落库；必要时用
  `LambdaUpdateWrapper.set(field, null)` 或 `updateStrategy = IGNORED`，
  不能假设 `updateById` 会把 null 写进去

---

## v2.15.8 — 真实使用审计 + 信息架构 + 暗色模式 (2026-11-20)

> 触发原因：用户反馈"很多功能不知道怎么用、很多功能跑不通、暗色模式效果很差"。
> 用 Playwright 以真实用户身份跑了一遍（25 个页面逐页截图 + 抓 4xx/5xx + 7 条核心流程真填真提交），
> 以下缺陷全部有可复现证据（失败请求、错误文案、截图），不是推测。

> **本轮审计结论（完成度）**：25 个页面都能打开，但"能打开"不等于"能交付"。
>
> - 请求层：2 处断链直接暴露给用户（概览页右上角 404、Webhook 项目下拉 405）
> - 交互层：2 处首屏即阻断（引导遮罩拦截点击、暗色下弹窗全浅色），另有 4 处硬编码颜色
> - 信息架构：2 处结构性问题（项目概览无入口、侧边栏 13 项平铺）
> - 验证覆盖：7 条核心流程里，只有 Wiki 新建 / 报告生成 / 日历事件 / 公告发布 / 导出 PDF / 概览统计 / Webhook 下拉
>   这 7 个动作拿到了接口级通过证据；**建任务、评论、附件、拖拽、验收、变更审批、Sprint 启停均未闭环验证**（见 KNOWN-017）
> - 结论：roadmap 上"已完成"的功能数量与"被验证过能用"的功能数量差距明显，后续应以"可演示 + 可自动化验证"为完成标准，而不是接口存在即勾选

### BUG-057: 项目概览统计请求 `/api/api/...` 双前缀导致 404 [High]

- **严重程度**: High（主页面直接报错、统计卡空白）
- **发现版本**: v2.15.6
- **文件**: `frontend/src/views/ProjectOverview.vue`
- **现象**: 进入项目概览，右上角红色 toast `Not Found`；Network 里 `GET /api/api/reports/stats/1` → 404
- **根因**: axios 实例 `baseURL: '/api'`（`api/request.ts`），而此处又手写 `request.get('/api/reports/stats/' + id)`，两段 `/api` 叠加
- **修复**: 改为 `/reports/stats/{id}`；并全仓 grep 确认其余 `/api/` 字样只出现在 `SockJS('/api/ws')` 与 AI 的 `fetch('/api/ai/chat/stream')` 这类非 axios 调用里
- **验证**: 复跑后 `GET /api/reports/stats/1` → 200，页面无错误提示

### BUG-058: Webhook 页项目下拉调用不存在的 `GET /api/projects` 返回 405 [Medium]

- **严重程度**: Medium（功能半残：「生效范围=项目」永远选不到项目）
- **发现版本**: v2.13.5
- **文件**: `frontend/src/views/Webhooks.vue`
- **现象**: 新建/编辑 Webhook 时项目下拉为空；`GET /api/projects?size=200` → 405 Method Not Allowed
- **根因**: 后端只有 `/projects/my` 与 `/projects/team/{teamId}`，没有列表接口 `/projects`；catch 里又把异常静默吞掉，所以界面只表现为"空下拉"
- **修复**: 改用 `/projects/my`；保留空数组兜底但不再假装成功
- **验证**: `/projects/my` → 200，页面无 4xx

### BUG-059: 看板接口遇到 `column_id` 为空的 Issue 抛 NPE 整体 500 [High]

- **严重程度**: High（整个看板不可用）
- **发现版本**: v2.13.8（潜伏已久，导入数据/直接调 API 创建即可触发）
- **文件**: `backend/mimo-app/src/main/java/com/mimo/service/BoardService.java`
- **现象**: `GET /api/board/{projectId}` → 500；后端日志 `java.lang.NullPointerException: element cannot be mapped to a null key`，栈顶在 `BoardService.getBoard` 的 `Collectors.groupingBy`
- **根因**: `issues.stream().collect(Collectors.groupingBy(Issue::getColumnId))`；通过 Excel/CSV 导入、或直接 POST `/api/issues` 未指定 `columnId` 时该字段为 null，JDK 的 groupingBy 不接受 null key
- **修复**: 空列任务统一归入首列（项目无列时用哨兵 key 兜底）；列内按 `sortOrder` 排序时对 null 做 `nullsLast` 保护
- **测试**: 新增 `shouldPutIssuesWithoutColumnIntoFirstColumn`、`shouldReturnEmptyColumnsWhenProjectHasNoBoard`，后端单测 64 → 66 全绿

### BUG-060: 侧边栏引用不存在的 `Inbox` 图标 [Low]

- **严重程度**: Low（每次渲染产生 Vue 告警，菜单项缺图标）
- **发现版本**: v2.13.0
- **文件**: `frontend/src/components/layout/MainLayout.vue`
- **现象**: 控制台每次渲染 `[Vue warn]: Failed to resolve component: Inbox`，收件箱菜单左侧空白
- **根因**: `@element-plus/icons-vue` 共 294 个图标，没有 `Inbox`，模板却写了 `<Inbox />`
- **修复**: 改用 `Postcard`

### BUG-061: `el-tag` 传空字符串 `type` + 12 处模板类型不匹配 [Low]

- **严重程度**: Low（控制台告警刷屏，掩盖真实问题；引入 `components.d.ts` 后直接阻断构建）
- **发现版本**: v2.1 ~ v2.15.6
- **文件**: `ProjectList.vue`、`TeamDetail.vue`、`CalendarView.vue`、`ReportList.vue`、`BugCard.vue`、`BugTableView.vue`、`AiIssueCreator.vue`、`AcceptanceCriteria.vue`、`CommentSection.vue`、`EventForm.vue`、`RoleManage.vue`、`Wiki.vue`
- **现象**: 控制台大量 `Invalid prop: validation failed for prop "type". Expected one of [...] got value ""`；启用 unplugin 生成的 `components.d.ts` 后，`vue-tsc` 报 12 处 TS2322/TS2345/TS2367
- **根因**: 把空字符串当作"默认样式"传入；事件回调签名与 Element Plus 实际类型不符（el-checkbox 的 `CheckboxValueType`、el-radio-group 的 `string|number|boolean`、el-tree 的 `Node` + `DragEvent`）
- **修复**: 统一改 `primary` 并给映射函数补精确返回类型；事件签名按 EP 类型修正（`v === true` 归一化、`dropType` 收敛为字面量联合、`onKeydown` 接收 `Event | KeyboardEvent`）

### BUG-062: 首次进入看板时引导遮罩拦截点击且没有「跳过」[High]

- **严重程度**: High（新用户第一屏就"点不动"，直接判定产品卡死）
- **发现版本**: v2.2
- **文件**: `frontend/src/composables/useTour.ts`
- **现象**: 首次进看板弹出 driver.js 引导（1 of 3），遮罩层拦截全页点击，popover 上只有「上一步 / 下一步 / 完成 / ×」；点击看板任何按钮都无响应
- **根因**: driver.js 的 overlay 默认拦截指针事件；配置里没有提供 skip 入口，且「完成」要连点 3 步才出现
- **修复**: `onPopoverRender` 注入「跳过引导」按钮，点击即 `d.destroy()` 并写入已完成标记
- **验证**: 断言"跳过引导"可见，点击后 `.driver-overlay` 数量为 0

### BUG-063: 暗色模式从未启用 Element Plus 暗色主题 [High]

- **严重程度**: High（暗色模式下弹窗/表格/输入框全是浅色，整体割裂）
- **发现版本**: v2.1
- **文件**: `frontend/src/main.ts`、`frontend/src/store/app.ts`
- **现象**: 切到暗色后，`el-dialog` / `el-table` / `el-input` / `el-calendar` 仍是白色；顶部 header 也是浅灰
- **根因**: 只设置了 `<html data-theme="dark">`（仅驱动自定义 CSS 变量），而 Element Plus 的暗色主题要求 `<html class="dark">` + 引入 `element-plus/theme-chalk/dark/css-vars.css`
- **修复**: `main.ts` 引入 dark css-vars；`applyTheme()` 同时 `classList.toggle('dark', dark)`
- **验证**: `document.documentElement.classList.contains('dark')` → true，表格/输入框背景变为 `rgb(20,20,20)`

### BUG-064: 日历页暗色下整页白底，且 Sass 颜色运算编译失败 [High]

- **严重程度**: High（暗色下该页几乎全白；修一半还会整页变成红色报错层）
- **发现版本**: v2.8.0
- **文件**: `frontend/src/views/CalendarView.vue`
- **现象**: ① 暗色下日历主体仍为白底黑字；② 把 SCSS 变量改成 CSS 变量后，Vite 直接报 `[sass] $color: var(--bg-hover) is not a color`，页面只剩错误覆盖层
- **根因**: ① 文件顶部 `$primary:#409eff;$border:#e4e7ed;$text:#303133;$bg:#f5f7fa;$card:#fff` 全是硬编码浅色；② 有两处 `darken($bg,3%)` 对颜色做运算，CSS 变量无法参与 Sass 运算
- **修复**: 除 `$primary`（有 `rgba($primary,.x)` 运算）外，其余改为 `var(--text-primary)` 等 CSS 变量；两处 `darken($bg,3%)` 换成 `filter: brightness(1.12)`；`month-cell` / `today` / `other` 在 `global.css` 补暗色覆盖（实际类名是 `month-cell`，不是 `cal-cell`）
- **验证**: 暗色日历白格计数 13 → 0

### BUG-065: 首页问候语硬编码深色，暗色下几乎不可见 [Medium]

- **严重程度**: Medium（首页第一行文字看不清）
- **发现版本**: v2.1
- **文件**: `frontend/src/views/Dashboard.vue`
- **现象**: 暗色下「早上好，admin」呈深蓝色，和黑底几乎融在一起
- **根因**: `<ShinyText color="#0f172a" shine-color="#7c3aed" />` 写死了浅色主题的配色
- **修复**: 传 `var(--text-primary)` / `var(--color-accent)`，由主题变量决定

### BUG-066: 任务弹窗「甘特图排期」区块硬编码淡紫渐变 [Low]

- **严重程度**: Low（暗色下弹窗底部一块刺眼亮斑）
- **发现版本**: v2.9.3
- **文件**: `frontend/src/components/issue/IssueDetailDialog.vue`
- **现象**: 暗色新建/详情弹窗底部出现浅紫卡片
- **根因**: `background: linear-gradient(135deg, #f5f3ff 0%, #eef2ff 100%)` + `border: 1px solid #e0e7ff` 写死
- **修复**: 改用 `--color-primary-lighter`，并在暗色块里把它定义为半透明紫 `rgba(99,102,241,.16)`

### BUG-067: 暗色调色板过黑且 `--text-muted` 未定义 [Medium]

- **严重程度**: Medium（层次不可辨、部分文字颜色静默失效）
- **发现版本**: v2.1
- **文件**: `frontend/src/styles/variables.css`
- **现象**: 页面 `#030304` 配卡片 `#111114`，卡片边界看不出来；Dashboard 多处 `color: var(--text-muted)` 因变量未定义而回退成继承色
- **根因**: 暗色 token 取值过暗；`--text-muted` 只被引用从未定义
- **修复**: 重做暗色盘（页 `#0b0d13` / 卡 `#151822` / 列 `#10131b` / 悬停 `#1e2230`，边框与次要文字提亮）；补 `--text-muted`（亮色 `#94a3b8`、暗色 `#7b8798`）

### BUG-068: 项目概览页没有任何入口 [High]

- **严重程度**: High（信息架构缺陷：项目主页要先猜路径才能到达）
- **发现版本**: v2.1
- **文件**: `frontend/src/views/ProjectList.vue`、`frontend/src/views/ProjectOverview.vue`
- **现象**: 项目列表卡片整体 `@click` 直接跳 `/projects/{id}/board`；`/projects/{id}`（概览）只能从看板左上角返回
- **根因**: 卡片点击目标写成 board；概览页的跳转按钮集中堆在 hero 区（12 个）
- **修复**: 卡片点击进概览；概览 hero 只保留「新建工作项/新建日程/导入/导出」这类动作，交付分析/甘特图/工作流/知识库收进项目内导航

### BUG-069: 侧边栏 13 项平铺 + 项目内入口分散 [Medium]

- **严重程度**: Medium（"工具堆砌感"，用户不知道从哪开始）
- **发现版本**: v2.1
- **文件**: `frontend/src/components/layout/MainLayout.vue`
- **现象**: 一级菜单 13 个平级入口（工作台/项目管理/团队管理/个人信息/日历/公告/邮箱/等级/角色/审批/审计/Webhook/邮件日志）；项目内功能又分散在 hero 按钮、页面 tab、看板工具栏三处
- **根因**: 功能按"新增顺序"堆到菜单，没有信息架构分层
- **修复**: 三层导航（我的工作 / 项目 / 团队 / 设置）+ 项目内固定导航（概览/看板/迭代/时间线/报表/知识库/交付分析/工作流/故事地图），管理类功能下沉到「设置」，个人设置收进头像菜单

### BUG-070: 前端产物体积过大（入口 1.2 MB / ECharts 全量 / html2pdf 全量）[Medium]

- **严重程度**: Medium（首屏白屏时间长，弱网明显）
- **发现版本**: v2.1
- **文件**: `frontend/src/main.ts`、`vite.config.ts`、6 个图表组件、`ReportList.vue`
- **现象**: 生产构建入口 chunk 1227.8 kB、ECharts 共享块 1011.3 kB、ReportList 971.3 kB
- **根因**: Element Plus 全量 `app.use` + 全部图标注册；`import * as echarts from 'echarts'` 把全量图表类型打进包；html2pdf 静态引入
- **修复**: Element Plus/ECharts 改按需，html2pdf 改动态 import
- **验证**: 入口 1227.8 → 414.9 kB（−66%）、ECharts 1011.3 → 617.0 kB（−39%）、ReportList 971.3 → 11.0 kB（−99%）、JS 总量 −17%

---

## v2.9.0 — AI 助手流式对话稳定化 (2026-06-17)

### BUG-049: AI 助手 SSE 端点返回 406 Not Acceptable [High]

- **严重程度**: High（功能不可用）
- **发现版本**: v2.8.0
- **文件**: `backend/src/main/java/com/mimo/controller/AiController.java`
- **现象**: AI 助手发送消息时返回 `HttpMediaTypeNotAcceptableException: Could not find acceptable representation`
- **根因**: Spring MVC 的 content negotiation 在匹配 `text/event-stream` 时未找到对应的 `HttpMessageConverter`，加上 `SseEmitter` 内部用 `ResponseBodyEmitter` 返回，触发了 converter 链的查找
- **修复**: 放弃 `SseEmitter` / `StreamingResponseBody`，改用 `javax.servlet.AsyncContext` 原生异步 API + `void` 返回 + 在主线程 `flushBuffer()` 立即提交响应头，完全绕开 Spring MVC 的 content negotiation 和 message converter 链

### BUG-050: StreamingResponseBody 触发 HttpMessageNotWritableException [High]

- **严重程度**: High
- **发现版本**: v2.8.0
- **文件**: `backend/src/main/java/com/mimo/controller/AiController.java`
- **现象**: 后端日志 `No converter for [class java.util.LinkedHashMap] with preset Content-Type 'application/javascript;charset=UTF-8'`，导致部分 AI 请求无响应
- **根因**: `StreamingResponseBody` 在异步分发时 Spring MVC 仍尝试用 `LinkedHashMap` 作为返回值，错误地把 Content-Type 推断为 `application/javascript`（来自 fetch POST 默认 Accept 头）
- **修复**: 同 BUG-049，使用 `AsyncContext` 直接写响应，**不返回任何对象**给 Spring MVC 处理

### BUG-051: AI 助手长消息 URL 过长触发 ERR_ABORTED [High]

- **严重程度**: High
- **发现版本**: v2.8.0
- **文件**: `frontend/src/api/ai.ts`, `backend/.../AiController.java`
- **现象**: 用户输入超长消息（如 `495000000....` 一长串数字）时，浏览器报 `net::ERR_ABORTED`，后端未收到任何请求
- **根因**: `chatStream` 最初用 GET 请求 + `URLSearchParams` 将 message 拼接到 URL 中，超长消息导致 URL 超过浏览器/Tomcat 的 URL 长度限制（~8KB），请求被提前终止
- **修复**:
  - 前端 `fetch` 改用 `POST` + `body: JSON.stringify({ message, systemPrompt })`
  - 后端 `@PostMapping("/chat/stream")` + `@RequestBody Map<String, String>` 接收
  - 不再受 URL 长度限制

### BUG-052: AI 助手连续发送触发旧请求 ERR_ABORTED [Low]

- **严重程度**: Low（噪音）
- **发现版本**: v2.8.0
- **文件**: `frontend/src/components/common/AiChatPanel.vue`
- **现象**: 用户连续发送多条消息时，控制台出现 `net::ERR_ABORTED http://localhost:8080/api/ai/chat/stream`
- **根因**: `handleSend()` 没有先 abort 上一个未完成的 fetch，新的 controller 覆盖了全局 `abortController`，旧请求被浏览器以 aborted 方式终止
- **修复**: `handleSend()` 开头先 `abortController?.abort()` 终止旧请求，避免控制台噪音
- **已知问题**: AI 助手暂未接入项目上下文（`systemPrompt` 固定），用户需通过 `systemPrompt` 参数手动注入项目信息；后续计划支持自动从 session 加载项目上下文

### BUG-053: 服务器部署 V7 数据库迁移未执行导致日历 500 [High]

- **严重程度**: High（功能不可用）
- **发现版本**: v2.9.0
- **文件**: 服务器 `mimo` 数据库、`backend/src/main/resources/db/migration/V7__calendar_events_team_id.sql`
- **现象**: 服务器上点击日历菜单，浏览器 console 报 `GET /api/calendar?... 500`，后端日志 `17:38:33 ERROR` 触发 `JwtAuthenticationFilter.extractToken` 抛 `StrictHttpFirewall.validateAllowedHeaderValue` (因为后续 SQL 异常被异常处理链冒泡到过滤器链)
- **根因**:
  1. `docker-compose.yml` 用 `mysql:/docker-entrypoint-initdb.d/init.sql` 挂载初始化脚本，**仅在 MySQL 数据卷首次创建时执行一次**
  2. 项目未启用 Flyway，新加的 `V6__calendar_events.sql` / `V7__calendar_events_team_id.sql` **不会自动跑**
  3. 服务器上 `calendar_events` 表已存在（V6 手工合并过）但**缺 `team_id` 列**（V7 没跑）
  4. `CalendarEventService.selectByUserAndDateRange` 在 SQL 中 select `team_id` → MySQL 报 `Unknown column 'team_id'` → 异常冒泡成 500
- **修复**:
  1. **服务器端立即执行**: `mysql -u root -p <库名> -e "ALTER TABLE calendar_events ADD COLUMN team_id BIGINT NULL AFTER user_id; CREATE INDEX idx_calendar_events_team_id ON calendar_events(team_id);"`（口令交互输入，别写在这里）
  2. **代码侧改进（待办）**: 启用 Flyway 自动化迁移 / 把 V6+V7 合并到 `init.sql` 并挂卷
- **教训**: Docker 持久卷 + init.sql 是"一次性"模式，后续每次 schema 变更必须有自动化迁移工具接管

### BUG-054: 前端 ai.ts 写死 localhost:8080 导致生产环境 AI 助手 ERR_CONNECTION_REFUSED [High]

- **严重程度**: High（生产 AI 助手完全不可用）
- **发现版本**: v2.8.0（v2.9.0 暴露）
- **文件**: `frontend/src/api/ai.ts:85`
- **现象**: 服务器部署后浏览器 console 报 `net::ERR_CONNECTION_REFUSED http://localhost:8080/api/ai/chat/stream`
- **根因**: `chatStream()` 用原生 `fetch` 调用 SSE 端点，URL 写死 `http://localhost:8080/api/ai/chat/stream`。开发环境 Vite 代理会重写，但生产环境直接读这个 URL → 浏览器把 `localhost` 当作本机 127.0.0.1 → 拒绝连接
- **修复**: 改为相对路径 `/api/ai/chat/stream`，依赖 Vite (dev) / nginx (prod) 反代

### BUG-055: nginx worker 进程无法读 dist/assets 目录导致 JS MIME 错 [High]

- **严重程度**: High（前端完全无法加载）
- **发现版本**: v2.9.0
- **文件**: 服务器 `/root/Mimo/frontend/dist/assets/`
- **现象**: 浏览器 console `Failed to load module script: Expected a JavaScript-or-Wasm module script but the server responded with a MIME type of "text/html"`
- **根因**: scp 部署后 `/root/Mimo/frontend/dist/assets/` 权限为 `drwx------` (700)——只允许 root 进入。nginx worker 进程以 `nginx` 用户运行，**没有 `o+x` 权限**进入此目录，`try_files $uri $uri/ /index.html` 末尾的 fallback 把 `/assets/index-XXX.js` 路径转给 `/index.html`（823 字节 + text/html），浏览器拒绝执行
- **修复**: `chmod -R o+rx /root/Mimo/frontend/dist`（或 `chown -R nginx:nginx /root/Mimo/frontend/dist`）
- **教训**: scp 上传时保留 `umask 022` 的默认权限较安全；建议部署脚本加 `chmod -R o+rX` 后置步骤

### BUG-056: 生产环境 application.yml 缺 deepseek.api-key 段 [Medium]

- **严重程度**: Medium（功能降级，AI 助手不可用但其他正常）
- **发现版本**: v2.9.0
- **文件**: 服务器 `/root/Mimo/backend/src/main/resources/application.yml`
- **现象**: AI 助手返回 "AI 服务未配置，请设置环境变量 DEEPSEEK_API_KEY"
- **根因**: 部署时 `application.yml` 没包含 v2.8.0 加入的 `deepseek.api-key` 配置段。后端 DeepSeekProvider 用 `@Value("${deepseek.api-key:}")` 读默认空字符串
- **修复**: 两种方式任选
  1. **推荐**: 在 `/etc/systemd/system/mimo-backend.service` 的 `[Service]` 段加 `Environment="DEEPSEEK_API_KEY=sk-xxx"`，然后 `systemctl daemon-reload && systemctl restart mimo-backend`
  2. 编辑 `/root/Mimo/backend/src/main/resources/application.yml` 加：
     ```yaml
     deepseek:
       api-key: sk-xxx
     ```
     然后 `systemctl restart mimo-backend`
- **教训**: 生产环境**敏感配置（API key、密码）必须通过环境变量注入**，不应 hardcode 到 yml（已被 .gitignore 排除 / 应在部署时渲染）

---

## v2.8.0 — AI Copilot + 粒子动画 + 构建修复 (2026-06-16)

### BUG-043: ProjectBoard.vue 中文乱码导致构建失败 [Critical]

- **严重程度**: Critical（构建阻塞）
- **发现版本**: v2.7.3
- **文件**: `frontend/src/views/ProjectBoard.vue`
- **现象**: `vite build` 报错 `[vue/compiler-sfc] Unexpected token`，看板页加载失败 `TypeError: Failed to fetch dynamically imported module`
- **根因**: 文件中大量中文注释和标签文本出现乱码（如 `鉁?`、`鈹?` 等），导致 Vue 模板解析器和 SCSS 编译器无法正确解析；同时存在函数名拼写错误（`han]leBoardSync`）、标签未闭合、SCSS 括号不匹配等问题
- **修复**:
  - 使用 PowerShell 批量替换乱码文本为正确的中文内容
  - 修正函数名 `han]leBoardSync` → `handleBoardSync`
  - 修复模板中未闭合的标签和字符串
  - 调整 SCSS 样式结构，确保括号匹配，整合孤立的 CSS 代码块

### BUG-044: AI 助手请求返回 404 [High]

- **严重程度**: High（功能不可用）
- **发现版本**: v2.7.3
- **文件**: `frontend/src/api/ai.ts`, `backend/.../AiController.java`, `backend/.../SecurityConfig.java`
- **现象**: AI 助手发送消息时返回 `AxiosError: Request failed with status code 404`，路径 `/api/api/ai/chat/stream`
- **根因**:
  1. 前端 `ai.ts` 中请求 URL 已包含 `/api` 前缀，但 axios baseURL 也配置了 `/api`，导致双重前缀
  2. 后端 `SecurityConfig` 未开放 AI 接口的匿名访问权限
- **修复**:
  - 移除 `ai.ts` 中多余的 `/api` 前缀，确保请求路径为 `/ai/chat/stream`
  - 在 `SecurityConfig` 中添加 `/api/ai/**` 到白名单

### BUG-045: chatStream 参数顺序导致 TypeScript 编译错误 [Medium]

- **严重程度**: Medium（构建阻塞）
- **发现版本**: v2.8.0-dev
- **文件**: `frontend/src/api/ai.ts:79`
- **现象**: `error TS1016: A required parameter cannot follow an optional parameter`
- **根因**: `chatStream(message, systemPrompt?, onChunk)` 中必选参数 `onChunk` 位于可选参数 `systemPrompt` 之后
- **修复**: 调整参数顺序为 `chatStream(message, onChunk, systemPrompt?, ...)`

### BUG-046: AiChatPanel 类型错误与重复定义 [Medium]

- **严重程度**: Medium（构建阻塞）
- **发现版本**: v2.8.0-dev
- **文件**: `frontend/src/components/common/AiChatPanel.vue:35,124,135`
- **现象**:
  1. `error TS2304: Cannot find name 'computed'` — 第 124 行使用 `computed()` 但未导入
  2. `error TS2551: Property 'providerName' does not exist on type 'AiUsageInfo'` — 应为 `provider`
  3. 存在重复的 `computed(() => ...)` 函数定义
- **修复**:
  - vue import 中添加 `computed`
  - `u.providerName` → `u.provider`
  - 删除重复的 computed 函数

### BUG-047: AuthLayout canvas 可能为 null [Medium]

- **严重程度**: Medium（构建阻塞）
- **发现版本**: v2.8.0-dev
- **文件**: `frontend/src/components/layout/AuthLayout.vue:205-206`
- **现象**: `error TS18047: 'canvas' is possibly 'null'`
- **根因**: `onResize()` 函数中使用 `canvas.width` 和 `canvas.height`，但 canvas 来自 `ref<HTMLCanvasElement | null>(null)`，TypeScript 无法排除 null 可能性
- **修复**: 在 `onResize()` 入口添加 `if (!canvas) return` 守卫

### BUG-048: color.ts PALETTE 变量未定义 [Medium]

- **严重程度**: Medium（构建阻塞）
- **发现版本**: v2.8.0-dev
- **文件**: `frontend/src/utils/color.ts:24`
- **现象**: `error TS2304: Cannot find name 'PALETTE'`
- **根因**: `avatarColor()` 函数引用了 `PALETTE` 数组，但该变量从未定义
- **修复**: 定义 PALETTE 为 6 组双色渐变色数组（靛蓝/粉红/青色/橙色/紫色/青蓝）

---

## v2.7.3 — 代码质量加固 (2026-06-15)

### BUG-035: N+1 查询风暴导致看板性能严重下降 [Critical]

- **严重程度**: Critical（性能）
- **发现版本**: v2.7.2
- **文件**: `IssueService.java`, `TeamService.java`, `ApprovalService.java`, `ReportService.java`
- **现象**: 看板页面加载 30 个任务卡片时触发约 180 次数据库查询，页面响应缓慢
- **根因**: `IssueService.toVO()` 对每条 issue 独立查询 column/user/labels/parent/children 共 6 次；`TeamService.listMembers()` 循环内逐条查用户名
- **修复**:
  - 新建 `BatchContext` 工具类，统一管理批量预加载
  - `toVO()` 改为先批量 `selectById` 预加载所有关联数据到 Map，再从 Map 取值
  - 看板 30 卡片：~180 次 → ~6 次数据库查询

### BUG-036: Controller 不安全的 Principal 类型强转 [High]

- **严重程度**: High（稳定性）
- **发现版本**: v2.7.2
- **涉及文件**: DashboardController, ProjectController, TeamController(10处), UserController(3处)
- **现象**: `(Long) auth.getPrincipal()` 在 principal 类型变化时抛 ClassCastException → 500
- **根因**: Spring Security 的 principal 可能是 String、UserDetails 或自定义类型，直接强转不安全
- **修复**: 统一使用 `getLongPrincipal()` 辅助方法，内部用 `instanceof Number` 安全类型判断 + 分步校验

### BUG-037: init.sql 缺少 3 张表导致新部署报错 [High]

- **严重程度**: High（部署）
- **发现版本**: v2.7.2
- **文件**: `backend/src/main/resources/db/init.sql`
- **现象**: 新环境部署时仅运行 init.sql 会缺表，聊天/审批/等级功能全部 500
- **根因**: `chat_messages`、`approval_requests`、`user_levels` 三张表仅在 Flyway migration 脚本中存在
- **修复**: 将 migration V4/V5 中的建表语句同步到 init.sql

### BUG-038: AiController 手写 JSON 解析器脆弱 [Medium]

- **严重程度**: Medium（健壮性）
- **发现版本**: v2.7.2
- **文件**: `AiController.java:96-104`
- **现象**: AI 返回含逗号/冒号/嵌套的 JSON 时解析失败，返回空 Map
- **根因**: 手写的 `parseSimpleJson()` 仅支持最简单的 key:value 格式
- **修复**: 删除手写 parser，改用 Jackson `ObjectMapper.readValue(json, new TypeReference<Map<String,String>>(){} )`

### BUG-039: NotificationService LIMIT 拼接 SQL 注入风险 [Medium]

- **严重程度**: Medium（安全）
- **发现版本**: v2.7.2
- **文件**: `NotificationService.java:31`
- **现象**: `.last("LIMIT " + limit)` 直接拼接参数到 SQL
- **修复**: 改用 MyBatis-Plus `Page<Notification>` 分页查询 API

### BUG-040: 多处硬编码参数无法灵活配置 [Low]

- **严重程度**: Low（可维护性）
- **涉及位置**:
  - Sprint 周期 14 天 / 快速创建任务数 5 → `SprintService.java`
  - 审批过期天数 7 天 → `ApprovalController.java`
  - 聊天撤回窗口 2 分钟 → `ChatService.java`
  - 看板列名中文硬编码 → `ProjectService.java`
- **修复**: 全部改为 `@Value("${xxx.yyy:默认值}")` 可在 application.yml 中覆盖

### BUG-041: 评论无删除入口 [Low]

- **严重程度**: Low（功能缺失）
- **发现版本**: v2.6.0+
- **文件**: `CommentSection.vue`
- **现象**: 后端有 `DELETE /api/comments/{id}` 端点但前端无删除按钮
- **修复**: 新增 `deleteComment` API 函数 + CommentSection 删除按钮（仅作者可见）+ ElMessageBox 确认弹窗

### BUG-042: 前端 v-html 存在 XSS 风险 [Medium]

- **严重程度**: Medium（安全）
- **发现版本**: v2.7.2
- **文件**: `TeamDetail.vue`(renderMention), `markdown.ts`(sanitize)
- **现象**: `renderMention()` 未转义 HTML 即插入 `<span>` 标签；`sanitize()` 未过滤 embed/javascript:/data: 协议
- **修复**: renderMention 先做 HTML 实体转义再高亮 @mention；sanitize 补充过滤 embed 标签和危险协议

---

## v2.7.2 — 安全加固 (2026-06-14)

### BUG-033: DeepSeek API Key 暴露在前端代码中 [Critical]

- **严重程度**: Critical（密钥泄露）
- **发现版本**: v2.7.2
- **文件**: `frontend/src/api/ai.ts`
- **现象**: DeepSeek API Key (`sk-e1b6b4b...`) 硬编码在前端 JS 中，任何人查看源码即可获取
- **根因**: 前端直接调用 DeepSeek 外部 API，Key 无法隐藏
- **修复**:
  - 新建后端 `AiController.java`，提供 `/api/ai/polish` 和 `/api/ai/priority` 代理端点
  - API Key 移至 `application.yml` 的 `deepseek.api-key` 配置项
  - 前端 `ai.ts` 删除硬编码 Key，改为调用后端代理
- **影响**: 修复前 API Key 可被滥用产生费用

### BUG-034: 13 个 Controller 端点缺少授权检查 [High]

- **严重程度**: High（越权操作）
- **发现版本**: v2.7.2
- **涉及 Controller**: IssueController, BoardController, SprintController, CommentController, AttachmentController, NotificationController, ChatController, UserLevelController, ApprovalController, ReportController, ProjectController
- **现象**: 任何已登录用户可操作其他团队/用户的数据（创建看板列、删除 Sprint、查看他人团队聊天等）
- **根因**: Controller 端点仅依赖 Spring Security 的"已认证"检查，缺少业务级权限校验
- **修复**:
  - `TeamService` 新增 `isTeamMember(teamId, userId)` 方法
  - 每个 Controller 添加 `getLongPrincipal(auth)` 安全类型转换
  - 写操作端点添加 `assertTeamMemberByProject/Sprint/Column` 校验
  - 删除操作校验资源归属（评论/附件/通知/报告）
  - 管理员端点添加 `assertAdmin()` 校验
- **具体端点修复**:
  - IssueController: acceptance-criteria CRUD → 校验项目团队成员
  - BoardController: createColumn/updateColumn/deleteColumn/sortColumns → 校验项目团队成员
  - SprintController: create/start/complete/quickStart/complete-migration/addIssueToSprint/snapshot → 校验项目团队成员
  - CommentController: 新增 delete 端点，仅评论作者可删除
  - AttachmentController: delete → 仅上传者可删除
  - NotificationController: markRead → 校验通知归属用户
  - ChatController: send/history → 校验团队成员身份
  - UserLevelController: listAll/setLevel → 校验系统 admin
  - ApprovalController: listAllPending/cleanupExpired → 校验系统 admin；listPendingByTeam → 校验团队管理员
  - ReportController: submit/getById → 校验报告归属用户
  - ProjectController: addMember → 校验团队管理员

---

## v2.7.2 — 审批通知反馈 + 自动降级容错 (2026-06-14)

### BUG-028: 团队详情页成员增删项目报错 500 [High]

- **严重程度**: High
- **发现版本**: v2.7.1
- **文件**: `frontend/src/views/TeamDetail.vue`, `frontend/src/views/ProjectList.vue`
- **现象**: 普通成员在团队详情页创建/删除项目时，页面显示"服务器错误"(500)，而非走审批流程
- **根因**: 前端 `handleCreateProject()` / `handleDeleteProject()` 虽然有 `isTeamAdmin` 判断，但后端返回 403/500 时 axios 拦截器直接弹通用错误，没有降级机制
- **修复**: 三层防御
  1. 非管理员直接调用 `createApproval()` 跳过后端 API
  2. 管理员调用 API，若后端返回 403/500 则自动降级为审批请求
  3. 审批请求本身失败时显示友好提示而非"服务器错误"

### BUG-029: 审批通过/拒绝后申请人无任何反馈 [High]

- **严重程度**: High（功能缺失）
- **发现版本**: v2.7.1
- **文件**: `backend/.../ApprovalService.java`, `frontend/.../MainLayout.vue`
- **现象**: 管理员审批通过或拒绝后，提交审批的成员完全不知道结果
- **根因**: 后端 `approve()` / `reject()` 方法只更新数据库状态，没有通知机制
- **修复**:
  - 后端: `ApprovalService` 新增 `sendApprovalNotification()` 方法，在 approve/reject 时自动写入 `notifications` 表
  - 新增通知类型: `APPROVAL_APPROVED`（绿色弹窗）、`APPROVAL_REJECTED`（橙色弹窗含原因）
  - 前端: `MainLayout.vue` 新增 `checkApprovalNotifications()`，页面加载时拉取未读审批通知并弹窗提示

### BUG-030: admin 员工等级管理页面人员不全 [Medium]

- **严重程度**: Medium
- **发现版本**: v2.7.1
- **文件**: `backend/.../UserLevelService.java`
- **现象**: 系统管理员在"员工等级管理"页面只能看到有 `user_levels` 记录的用户，新注册用户不显示
- **根因**: `UserLevelService.listAll()` 只查了 `user_levels` 表，没有该表记录的用户被遗漏
- **修复**: 改为先查 `users` 表获取所有注册用户，再 left join `user_levels`；无等级记录的用户默认显示 L1

### BUG-031: admin 点击审批菜单显示"仅管理员可查看所有待审批请求" [High]

- **严重程度**: High
- **发现版本**: v2.7.1
- **文件**: `backend/.../ApprovalController.java`
- **现象**: 系统管理员(admin)点击左侧"审批管理"菜单，页面报错"仅管理员可查看所有待审批请求"
- **根因**: `ApprovalController.listAllPending()` 中 `(Long) auth.getPrincipal()` 强转可能因 principal 类型不匹配导致 userId 为 null，进而查询用户失败
- **修复**: 改用 `instanceof Number` 安全类型判断 + 分步校验（principal → userId → user → role），拆分为三个独立异常

### BUG-032: 铭牌(UserBadge) UI 尺寸偏小 [Low]

- **严重程度**: Low
- **发现版本**: v2.7.1
- **文件**: `frontend/src/components/common/UserBadge.vue`
- **现象**: 用户等级铭牌文字太小（medium=11px, small=10px），视觉上不协调
- **修复**: 调整为 medium=12px, small=11px, large=14px，增加 `line-height: 1.6`

---

## v2.7.1 — 审批权限强化 (2026-06-13)

### BUG-024: 前端审批 API 路径重复 /api 前缀 [High]

- **严重程度**: High
- **发现版本**: v2.7.0
- **文件**: `frontend/src/api/approval.ts`
- **现象**: 审批拒绝、撤回、清理超时三个操作调用 API 时返回 404
- **根因**: `rejectRequest`, `withdrawApproval`, `cleanupExpiredApprovals` 三个函数的 URL 写成了 `/api/api/approvals/...`（重复 `/api` 前缀）
- **修复**: 去除重复前缀，改为 `/api/approvals/...`

### BUG-025: 管理员审批列表始终为空 [High]

- **严重程度**: High
- **发现版本**: v2.7.0
- **文件**: `frontend/src/views/ApprovalList.vue`, `backend/.../ApprovalController.java`
- **现象**: 管理员进入"审批管理"页面，列表始终无数据
- **根因**: 前端调用 `getPendingApprovals(0)` 传入 teamId=0，后端按 teamId 查询永远返回空
- **修复**:
  - 后端新增 `GET /api/approvals/pending` 端点（admin-only，返回所有团队待审批请求）
  - 前端改为调用 `getAllPendingApprovals()`

### BUG-026: 非管理员可直接删除项目绕过审批 [Critical]

- **严重程度**: Critical（权限绕过）
- **发现版本**: v2.7.0
- **文件**: `backend/.../ProjectController.java`
- **现象**: 任何已登录用户直接调用 `DELETE /api/projects/{id}` 即可删除项目，无需审批
- **根因**: `ProjectController.create()` 和 `deleteProject()` 没有权限检查
- **修复**: 两个端点添加 `teamService.isTeamAdmin(teamId, userId)` 检查，非管理员返回 403

### BUG-027: ApprovalService 编译错误 [High]

- **严重程度**: High
- **发现版本**: v2.7.0
- **文件**: `backend/.../ApprovalService.java`
- **现象**: 部署时后端编译失败
- **根因**:
  1. `projectService.create(createReq)` 缺少第二个参数 `requesterId`
  2. 返回类型不匹配：`ProjectVO` 无法转换为 `Project`
- **修复**: 补上缺失参数，将接收类型改为 `ProjectVO`

---

## v2.7.0 — 团队管理员权限 + 审批系统 (2026-06-12)

### BUG-023: 项目列表只显示自己创建的项目 [Medium]

- **严重程度**: Medium
- **发现版本**: v2.6.0
- **文件**: `backend/.../ProjectService.java`
- **现象**: 团队成员只能看到自己创建或被加入的项目，看不到团队其他成员创建的项目
- **根因**: `ProjectService.listByUser()` 通过 `project_members` 表关联查询，仅返回用户直接关联的项目
- **修复**: 改为查询用户所在团队的所有项目；创建项目时自动将团队成员加入 `project_members`

---

## v2.6.0 — 看板 Tab 切换 + 删除/移动修复 (2026-06-12)

### BUG-021: 删除任务报错 500 [Critical]

- **严重程度**: Critical
- **发现版本**: v2.5.0
- **文件**: `backend/.../IssueService.java`
- **现象**: 删除任务时后端返回 500 Internal Server Error
- **根因**: `IssueService.delete()` 没有清理 `notifications` 表中 `relatedType='ISSUE'` 的关联记录，外键约束导致删除失败
- **修复**: 完整级联删除顺序：comments → attachments → labels → notifications → 子任务 parentId 置空 → issue 本身，全部在同一事务中执行

### BUG-022: BUG 类型任务拖拽移动报错 500 [High]

- **严重程度**: High
- **发现版本**: v2.5.0
- **文件**: `backend/.../BoardService.java`
- **现象**: 将 BUG 类型任务拖到新列时，后端返回 500
- **根因**: `BoardService.moveIssue()` 直接设置 `bugStatus` 而不校验状态转换规则，非法转换导致数据库约束或业务逻辑异常
- **修复**: 新增 `isValidBugTransition()` 方法，包含完整状态转换矩阵验证；非法转换时只更新位置不更新状态，不抛异常

---

## v2.5.0 — 聊天撤回 + 单设备登录 + @提及 (2026-06-11)

### BUG-019: 无效 JWT 返回 403 而非 401 [Medium]

- **严重程度**: Medium
- **发现版本**: v2.4.0
- **文件**: `backend/.../JwtAuthenticationFilter.java`
- **现象**: Token 过期或无效时，前端收到 403 Forbidden 而非 401 Unauthorized，导致用户看到"无权限"而非"请重新登录"
- **根因**: 无效 JWT 被传递到 Spring Security 授权阶段，返回 403 而非 401
- **修复**: `JwtAuthenticationFilter` 对无效/过期 Token 直接通过 response writer 返回 401 JSON

### BUG-020: 同一账号可多设备同时登录 [Medium]

- **严重程度**: Medium
- **发现版本**: v2.4.0
- **文件**: `backend/.../UserService.java`, `backend/.../JwtAuthenticationFilter.java`
- **现象**: 同一账号可在多个浏览器/设备同时登录，无互踢机制
- **根因**: 后端无 Token 唯一性校验
- **修复**:
  - 登录时将新 Token 写入 Redis (`mimo:token:{userId}`, 24h TTL)
  - 每次请求校验请求头 Token 与 Redis 存储的是否一致，不一致返回 401 "账号已在其他设备登录"

---

## v2.3.1 — 看板拖拽与状态修复 (2026-06-10)

### BUG-016: 快速完成按钮不移动任务到完成列 [High]

- **严重程度**: High
- **发现版本**: v2.3.0
- **文件**: `frontend/src/views/ProjectBoard.vue`
- **现象**: 点击任务卡片上的"快速完成"按钮后，任务状态变为 DONE 但仍停留在原列
- **根因**: `updateIssue` 只发送了 `status='DONE'` 而没有发送 `columnId`，后端不会自动移动列
- **修复**: 快速完成时查找"已完成"列的 ID，同时发送 `status` + `columnId`；BUG 类型额外发送 `bugStatus='CLOSED'`

### BUG-017: 看板拖拽始终显示"移动失败" [Critical]

- **严重程度**: Critical
- **发现版本**: v2.3.0
- **文件**: `frontend/src/views/ProjectBoard.vue`
- **现象**: 在看板中拖拽任务卡片后，始终弹出"移动失败"提示
- **根因**: 使用筛选功能时，被隐藏的卡片使用 `display: none`，导致 sortablejs 的索引计算错误
- **修复**: 将隐藏方式从 `display: none` 改为 `visibility: hidden; height: 0; overflow: hidden`，保持元素在文档流中

### BUG-018: Linux 部署环境拖拽不工作 [Medium]

- **严重程度**: Medium
- **发现版本**: v2.3.0
- **文件**: `frontend/src/views/ProjectBoard.vue`
- **现象**: 在 Linux 服务器部署后，看板拖拽功能完全不可用
- **根因**: vuedraggable 配置了 `force-fallback: true`（HTML5 DnD 降级模式），在某些 Linux 浏览器上不兼容
- **修复**: 移除 `force-fallback: true`，使用原生 HTML5 Drag and Drop API

---

## v2.0.0 — 工作项类型分化 (2026-06-08)

### BUG-011: 优先级选择器重复 [Low]

- **严重程度**: Low
- **发现版本**: v2.0.0-dev
- **文件**: 各类型任务弹窗组件
- **现象**: STORY/TASK/BUG 三个弹窗中各自定义了优先级下拉选择器，存在重复代码
- **修复**: 统一为一个共享的优先级选择器组件

### BUG-012: BUG 环境信息编辑时不回显 [Medium]

- **严重程度**: Medium
- **发现版本**: v2.0.0-dev
- **文件**: `frontend/src/components/issue/bug/BugDialog.vue`
- **现象**: 编辑 BUG 任务时，环境信息（操作系统/浏览器/版本）字段为空
- **根因**: 编辑模式下未将 `environment` 字段拆分回三个输入框
- **修复**: 编辑时解析 `environment` 字段并回填到对应输入框

### BUG-013: 创建模式下验收标准不可用 [Medium]

- **严重程度**: Medium
- **发现版本**: v2.0.0-dev
- **文件**: `frontend/src/components/issue/story/AcceptanceCriteria.vue`
- **现象**: 创建 STORY 时验收标准区域被禁用，只能在编辑模式添加
- **修复**: 启用创建模式下的验收标准编辑（本地编辑，创建时一起提交）

### BUG-014: 数据库中存在垃圾 board_columns 记录 [Low]

- **严重程度**: Low
- **发现版本**: v2.0.0-dev
- **文件**: 数据库
- **现象**: `board_columns` 表中存在不属于任何项目的孤立记录
- **修复**: 手动清理垃圾数据；创建项目时确保看板列正确关联 projectId

### BUG-015: "新建工作项"按钮命名不统一 [Low]

- **严重程度**: Low
- **发现版本**: v2.0.0-dev
- **文件**: `ProjectBoard.vue`, `ProjectOverview.vue`
- **现象**: 不同页面的新建按钮文案不一致（"新建任务"/"新建工作项"/"创建"混用）
- **修复**: 统一为"新建工作项"

---

## v1.x — 基础平台 (2026-06-08 之前)

### BUG-001: 注册接口返回 404 [High]

- **严重程度**: High
- **发现版本**: v1.0.0-dev
- **文件**: `backend/.../AuthController.java`
- **现象**: 前端调用注册接口返回 404 Not Found
- **根因**: 前端发送的 Content-Type 不正确，或使用了 GET 而非 POST 方法
- **修复**: 确保注册接口使用 POST + `application/json`

### BUG-002: JWT Token 过期后页面白屏 [Medium]

- **严重程度**: Medium
- **发现版本**: v1.0.0-dev
- **文件**: `frontend/src/api/request.ts`
- **现象**: Token 过期后，API 返回 401 但前端未处理，页面卡在白屏
- **修复**: axios 响应拦截器中处理 401，清除 localStorage 并跳转到登录页

### BUG-003: WebSocket 连接未携带认证信息 [High]

- **严重程度**: High
- **发现版本**: v1.0.0-dev
- **文件**: `backend/.../WebSocketAuthInterceptor.java`
- **现象**: WebSocket 连接后无法接收个人通知，服务端报认证失败
- **根因**: STOMP CONNECT 帧未携带 `Authorization` 头
- **修复**: 前端在 STOMP connect 时传入 JWT Token

### BUG-004: 看板拖拽后其他用户看不到变化 [High]

- **严重程度**: High
- **发现版本**: v1.0.0-dev
- **文件**: `backend/.../BoardService.java`, `frontend/.../ProjectBoard.vue`
- **现象**: 用户 A 拖拽任务后，用户 B 需要刷新才能看到变化
- **根因**: 后端拖拽操作后未通过 WebSocket 广播
- **修复**: `BoardService.moveIssue()` 操作后通过 `WebSocketService` 向 `/topic/board/{projectId}` 广播 `ISSUE_MOVED` 事件

### BUG-005: 通知点击无法跳转到对应任务 [Medium]

- **严重程度**: Medium
- **发现版本**: v1.0.0-dev
- **文件**: `frontend/.../MainLayout.vue`
- **现象**: 点击通知铃铛中的任务通知，页面不跳转
- **根因**: 通知数据缺少 `projectId` 字段，无法构建正确的跳转 URL
- **修复**: 后端 `IssueVO` 新增 `projectId` 字段，前端根据 `projectId` + `issueId` 跳转到 `/projects/{projectId}/board?issue={id}`

### BUG-006: 团队成员列表不显示角色 [Low]

- **严重程度**: Low
- **发现版本**: v1.0.0-dev
- **文件**: `frontend/.../TeamDetail.vue`
- **现象**: 团队详情页的成员列表没有显示角色标签（管理员/成员）
- **修复**: 后端 `MemberVO` 返回 `role` 字段，前端渲染角色标签

### BUG-007: Sprint 燃尽图数据为空 [Medium]

- **严重程度**: Medium
- **发现版本**: v1.0.0-dev
- **文件**: `backend/.../SprintService.java`
- **现象**: 启动 Sprint 后燃尽图无数据
- **根因**: 启动 Sprint 时未生成首日快照
- **修复**: `startSprint()` 方法中自动调用 `generateSnapshot()` 生成首日快照

### BUG-008: 日报生成内容为空 [Medium]

- **严重程度**: Medium
- **发现版本**: v1.0.0-dev
- **文件**: `backend/.../ReportService.java`
- **现象**: 生成日报时内容为空
- **根因**: 查询条件有误，无法匹配当天完成的任务
- **修复**: 修正日期查询条件，使用 `LocalDate` 而非 `LocalDateTime` 比较

### BUG-009: 深色模式下部分组件样式异常 [Low]

- **严重程度**: Low
- **发现版本**: v1.0.0-dev
- **文件**: `frontend/src/styles/variables.css`
- **现象**: 切换深色模式后，部分卡片、按钮颜色未变化
- **根因**: 部分组件使用硬编码颜色值而非 CSS 变量
- **修复**: 将硬编码颜色替换为 CSS 变量（`var(--bg-primary)` 等）

### BUG-010: 附件上传后列表不刷新 [Low]

- **严重程度**: Low
- **发现版本**: v1.0.0-dev
- **文件**: `frontend/.../IssueDetailDialog.vue`
- **现象**: 上传附件后，附件列表未更新
- **修复**: 上传成功后重新调用 `listByIssue()` 刷新列表

---

## 已知未修复问题

### KNOWN-028: 快捷完成跳过待验收判断 [High] ✅ 已修复（工作空间分支）

拖动返回 409，快捷完成返回 200，验收仍待处理。原因是更新与拖动走不同校验。

**修复**　完成入口统一检查最后一轮验收。 见提交 `b2338a6`。

### KNOWN-029: 同轮验收产生两个结论 [High] ✅ 已修复（工作空间分支）

4 次并发均同时通过和打回，各发 4 条通知。原因是读取待处理后按主键更新。

**修复**　条件更新限制每轮只能写入一次结论。 见提交 `b2338a6`。

### KNOWN-030: 终态列改名后结项误迁移 [High] ✅ 已修复（工作空间分支）

状态 DONE，预览完成 0，结项退回 Backlog。原因是快捷按钮猜列名，结项使用终态标记。

**修复**　完成入口与结项使用终态标记。 见提交 `b2338a6`。

### KNOWN-031: 启动第二迭代后两个状态仍为 ACTIVE [Medium] ✅ 已修复（工作空间分支）

第一项活跃标记为假，状态却仍为进行中。原因是启动只清旧标记。

**修复**　普通启动和快捷启动共用项目锁，冲突返回 409。并发两次普通启动及混合启动均只有一个成功。见 `e2e/sprint-start.mjs`。

### KNOWN-032: 删除原列后恢复的卡不在看板 [High] ✅ 已修复（工作空间分支）

恢复成功，详情可查，看板找不到。原因是恢复保留已经失效的列 ID。

**修复**　原列失效时先选同项目且完成状态匹配的列，写入前锁定并复查。见 `e2e/restore-card.mjs`。

### KNOWN-033: 恢复后的卡仍受已删迭代约束 [High] ✅ 已修复（工作空间分支）

原迭代返回 404，改标题返回 409。原因是恢复时只清删除标记，未核对迭代。

**修复**　原迭代不可用时明确确认退回 Backlog，或先恢复原迭代。隔离库验证恢复后修改标题和重新排期均成功。

### KNOWN-034: 清空字段后保存未生效 [Medium] ✅ 已修复（工作空间分支）

指派人和日期清空后刷新仍有旧值。原因是普通更新将空值当成未修改。

**修复与验证**　编辑任务时加载所属故事，主动清除时提交 null。后端区分省略字段与清空操作，显式写入 SQL NULL 并刷新行缓存。隔离 MySQL 与 Chromium 运行 `e2e/issue-clear.mjs`，三项清空后刷新回读、重新认领均通过。未提交的字段保留原值，迭代内直接清空日期返回 409，同次取消指派也未写入。

### KNOWN-035: 历史日报包含未来工作项 [High] ✅ 已修复（工作空间分支）

12 月 1 日的报告包含 12 月 27 日新建的卡。原因是只按更新时间下界筛选，其他分组读取当前状态。

**修复与验证**　隔离 MySQL 验证跨年周报、零点边界、完成后改名与重开。报告按完成事件和期末版本生成，排除后来创建的卡。缺少事件不推算，当前删除的卡不计。 见 `e2e/report-history.mjs`。

### KNOWN-036: 草稿无法编辑且定稿仍可被覆盖 [Medium] ✅ 已修复（工作空间分支）

界面只能保存原文，提交后更新接口仍成功。原因是缺少编辑控件和后端状态约束。

**修复与验证**　草稿可编辑、预览和保存。保存、提交共用数据库行锁。并发两次提交仅一次成功，定稿后写入返回 409。浏览器验证定稿只读和 PDF 下载。 见 `e2e/report-history.mjs`。

## 历史已处理问题

### KNOWN-026: 指定数据库后迁移仍切回 mimo [High] — 已解决（v2.22.48）

新库缺少两张表，连接池中有连接指向原库。原因是V5、V6 固定切库。

**BUG-252**　双库回归与旧库升级通过，见本版验证。

### KNOWN-027: 首次注册报错但用户已存在 [High] — 已解决（v2.22.48）

ID 2、3 注册报 500，首个账号仍能登录。原因是演示等级预占 ID，注册分两次写入。

**BUG-253**　空库连续注册、故障回滚与同名重试通过。

### KNOWN-001: @PreAuthorize 角色前缀 Bug [Low] — 2026-11-23 复核：已失效

- **文件**: `backend/.../TeamController.java`
- **现象**: `@PreAuthorize("hasRole('ROLE_ADMIN')")` 实际检查的是 `ROLE_ROLE_ADMIN`，永远不会匹配
- **原因**: Spring Security 的 `hasRole()` 自动添加 `ROLE_` 前缀
- **建议修复**: 改用 `hasAuthority('ROLE_ADMIN')`
- **当前状态**: 未修复（该注解目前未被实际依赖，权限校验在 Service 层手动实现）
- **复核（2026-11-23）**: 全后端已搜不到任何 `@PreAuthorize`（0 命中），注解被整体移除，
  前缀陷阱不复存在；权限一律在 Service 层显式判断，本条作废。

### KNOWN-002: Redis 未实际使用 [Low] — 2026-11-26 已解决（v2.21.0）

- **文件**: `pom.xml`, `application.yml`
- **现象**: `spring-boot-starter-data-redis` 已引入，Redis 配置已写入，但仅用于单设备登录 Token 校验，WebSocket 仍使用内存代理
- **影响**: 多实例部署时 WebSocket 消息无法跨实例同步
- **建议**: 切换到 Redis-backed WebSocket message broker
- **复核（2026-11-26）**: 实际情况比记录的还严重——`MimoApplication` 排除了 `RedisAutoConfiguration`，
  `StringRedisTemplate` 从未存在过，两处 `@Autowired(required=false)` 永远是 null，
  连"单设备登录校验"都从未运行；`spring.redis.*` 是一段死配置。
- **收口（v2.21.0）**:
  - 在线状态抽成 `PresenceStore`：默认进程内（行为不变），探测到 Redis 时用 `RedisPresenceStore`
    （`mimo:presence:sess|user|online` + 90 秒 TTL + 30 秒心跳续期）；
  - 下行消息抽成 `RealtimeBridge`：`RedisRealtimeBridge` 本地投一次 + 发布到 `mimo:bus:realtime`，
    各实例按 `origin` 丢自己的那份，保证每个浏览器只收一次；
  - 连不上 Redis 不影响启动（`mimo.realtime.store=auto` 启动探测），降级后接口下发
    `presenceShared=false` / `presenceNote`，界面写「N 人在线（仅本实例）」；
  - 单设备登录改用 `mimo.security.single-device-login`（默认关）——接上 Redis 后它本来会突然生效。
- **验证**: 双实例真机（:8080 A / :8081 B 共用一个 Redis）——B 上的连接出现在 A 的在线列表、
  A 发的团队聊天被 B 上的客户端收到、断开后立即回落；改成 `memory` 模式再跑一遍，
  这两条**按预期不成立**（`e2e/two-instance-presence.mjs`）。后端 207 项测试、e2e 13 套 132 条 + 3 探针全绿。
- **边界**: 断线到"算离线"最长差一个 TTL（90 秒），因为进程被杀时收不到 DISCONNECT；
  在线状态仍只表示"连着 WebSocket"，不等于活跃度。

### KNOWN-003: 上传目录配置缺失 [Low] — 2026-11-23 复核：已修复

- **文件**: `backend/.../AttachmentService.java`
- **现象**: `mimo.upload.dir` 属性未在 `application.yml` 中设置，使用默认值 `./uploads`
- **影响**: 部署时附件保存路径不可控
- **复核（2026-11-23）**: `application.yml:54-55` 已显式写成 `dir: ${MIMO_UPLOAD_DIR:./uploads}`，
  部署时用环境变量覆盖即可，本条关闭。

### KNOWN-004: Issue Key 生成存在并发冲突风险 [Medium] — 2026-11-23 已修复

- **文件**: `backend/.../IssueService.java`、新增 `backend/.../IssueKeyAllocator.java`
- **现象**: 多个用户同时创建任务时，`issueKey` 可能重复
- **根因**: `count + 1` 方式非原子操作，高并发下可能生成相同 Key
  （后来改过一版「取项目内最大值 + 1」，但两个并发事务仍可能读到同一个最大值，非原子问题依旧）
- **已修复（2026-11-23 / v2.18.0）**:
  - 抽出 `IssueKeyAllocator`，把「取号 + 插入」收成一个可重试单元：撞 `uk_issue_key` 就重新取号再插，
    最多 5 次；仍冲突才抛 `409 任务编号分配冲突，请稍后重试`，不再把 DuplicateKeyException 抛成 500
  - 能在同一事务内重试的依据：MySQL/InnoDB 的重复键错误只回滚当前语句，事务仍然可用
  - 用例：`IssueKeyAllocatorTest` 3 项（首次取号 / 撞号后重新取号成功 / 连续撞号给出可读错误）
- **仍未做**: 没上真正的数据库序列或分布式锁——单库单实例够用，多实例部署前需要换方案

### KNOWN-005: 删除团队后项目数据成为孤儿 [Medium] — 2026-11-23 已修复

- **文件**: `backend/.../TeamService.java`
- **现象**: 删除团队后，该团队下的项目及其 issues/board/sprints 不受影响但无归属团队
- **根因**: `deleteTeam()` 仅删除 `team_members` 和 `teams`，项目表标注"独立存在"
- **为什么必须修**: 项目列表按「用户所在团队」过滤（`ProjectService.listByUser`），
  失去团队的项目谁都看不到、也删不掉，只能靠手工改库
- **已修复（2026-11-23 / v2.18.0）**: 删除团队时先遍历该团队下所有项目，
  逐个走 `projectService.deleteProject()`（复用既有的级联删除：看板列 / 任务 / 项目成员 / 报告 / Sprint），
  再删成员关系和团队本身；整体在一个事务里，中途失败会整体回滚
- **用例**: `TeamServiceTest` 4 项（连带删项目 / 无项目不误删 / 非所有者拒绝 / 团队不存在）
- **取舍说明**: 选的是「级联删除」而不是「保留孤儿 + 管理视图」——团队删除本就是不可逆操作，
  留一堆没人能访问的数据只是延迟爆炸

### KNOWN-006: 审批通过后执行失败无补偿机制 [Medium] — 2026-11-23 已修复

- **文件**: `backend/.../ApprovalService.java`、新增 `ApprovalExecutionService.java`、`V24__approval_execution_tracking.sql`、`ApprovalController`
- **现象**: 审批通过后 `executeApprovedAction()` 若执行失败（如项目创建失败），审批状态已变更为 APPROVED，但操作未实际生效
- **根因**: 审批和执行在同一个事务中，但异常被 catch 后没有回滚，只 `e.printStackTrace()`
- **已修复（2026-11-23 / v2.18.0）**:
  - 审批结果与执行结果拆成两个状态：`approval_requests` 新增
    `exec_status` / `exec_error` / `exec_attempts` / `last_exec_at`
  - 执行挪进独立的 `ApprovalExecutionService`，用 `REQUIRES_NEW` 单独事务：
    执行失败只回滚执行自己（不会留下「项目建了一半」的脏数据），审批结果仍然有效
  - 失败原因落库（截断 500 字），日志用 SLF4J 记全栈，不再 printStackTrace
  - 新增补偿入口 `POST /api/approvals/{id}/retry-execution`（需管理员）：
    只允许「已通过且未执行成功」的审批重试，已成功的直接拒绝
  - 前端展示字段：`ApprovalRequestVO` 增加 `execStatus` / `execError` / `execAttempts` / `lastExecAt`
  - 用例：`ApprovalServiceTest` 6 项（失败留痕 / 成功标记 / 重试成功 / 重试仍失败 / 已成功拒绝重试 / 非管理员拒绝）
- **仍未做**: 没有接自动重试队列（失败需人工点重试）；执行成功但审批更新提交失败这种极端窗口仍未处理

### KNOWN-007: 数据库无外键约束 [Low] — 已解决（判定为设计选择 + 补体检工具，v2.19.7）

- **文件**: `init.sql`
- **现象**: 所有表之间通过应用层代码维护关系，无 DB 级外键
- **影响**: 可能出现孤立的 `comments`、`attachments` 等记录
- **当前状态**: 设计选择，非必须修复

- **收口（v2.19.7）**: 明确**不建外键**（逻辑删除与外键冲突），补偿手段是
  `tools/integrity-check.sql`（16 类引用关系，一分钟跑完）。本轮 BUG-104 就是它扫出来的。

### KNOWN-008: Sprint 快速创建限制前 5 个任务硬编码 [Low] — 2026-11-23 复核：已修复

- **文件**: `backend/.../SprintService.java`
- **现象**: `createQuickSprint()` 中 `if (added >= 5) break` 硬编码了 5 个任务的限制
- **建议修复**: 改为可配置参数
- **复核（2026-11-23）**: 已改成配置项 `sprint.quick-create-tasks:5`（`SprintService.java:27-28` 声明，
  第 157 行 `if (added >= quickCreateTasks) break` 使用），调容量不用改代码。

### KNOWN-009: 团队/项目/Sprint/评论均无更新端点 [Medium] — 2026-11-23 已修复

- **文件**: `TeamController`、`ProjectController`、`SprintController`、`CommentController` 及对应 Service/DTO
- **现象**: 创建后可删除但无法编辑，缺少 PUT 更新端点
- **影响**: 用户无法修改团队名/描述、项目名/Key、Sprint 名称/日期、评论内容
- **已修复（2026-11-23 / v2.18.0）**，四个端点：

  | 端点 | 权限 | 可改字段 |
  |---|---|---|
  | `PUT /api/teams/{id}` | 团队管理员 | 名称（查重）、描述 |
  | `PUT /api/projects/{projectId}` | 团队管理员 | 名称、描述 |
  | `PUT /api/sprints/{id}` | 项目成员 | 名称、目标、起止日期（不可倒挂、已结束不可改） |
  | `PUT /api/comments/{id}` | 仅评论作者 | 内容 |

  - 项目 **Key 故意不可改**：任务编号 `issue_key` 的前缀就是项目 Key，改了会让所有历史编号失效
  - 评论不做「管理员代改」：评论是审计痕迹，只有作者本人能改
  - 团队改名会查重（沿用 `TEAM_NAME_EXISTS`），描述传空串表示清空、传 null 表示不改
  - 用例：`TeamServiceTest`（改名/查重场景）、`SprintServiceTest` 4 项、`CommentServiceTest` 3 项
- **仍未做**: 前端还没有接入这四个端点的编辑 UI（本轮只补后端能力），
  接口文档 `接口文档.md` 已补，前端改动建议单独一轮做（涉及团队/项目设置页表单）

### KNOWN-010: 默认看板列名硬编码中文 [Low] — 2026-11-23 复核：已修复

- **文件**: `backend/.../ProjectService.java`
- **现象**: 默认列名"待办/进行中/已完成"写死在代码中
- **影响**: 非中文部署时列名不便
- **复核（2026-11-23）**: 已改成配置项 `@Value("${board.default-columns:待办|#909399,进行中|#409EFF,已完成|#67C23A}")`
  （`ProjectService.java:23`），默认值仍是中文，但新建项目时可用配置覆盖。

### KNOWN-011: 聊天/评论使用 v-html 无 XSS 防护 [Medium] — 2026-11-23 已修复（实测后升级为 BUG-092）

- **文件**: `frontend/src/utils/markdown.ts`、`frontend/src/views/EmailInbox.vue` 及 6 处 `v-html` 调用点
- **现象**: 用户输入的聊天内容和评论经 `renderMarkdown()`/`renderMention()` 后直接通过 `v-html` 渲染
- **本次复核结论（2026-11-23）**:
  - `renderMention()` 早已先做 HTML 转义再高亮，这一条**不再是问题**（`TeamDetail.vue:780-789`）
  - 真正的问题在 `renderMarkdown()`：`sanitize()` 是正则黑名单，被 `<details ontoggle>` 直接绕过并执行，
    另两条（实体编码 `javascript:`、mXSS 留 `<style>`）也能穿；受影响面不止原记录的 2 处，实际 **8 处 `v-html`**
  - 详细取证（真实浏览器 + 哨兵变量）与修法见 **BUG-092**
- **已修复（2026-11-23 / v2.18.1）**: `sanitizeHtml()` 改用 DOMPurify 白名单，Markdown 与邮件正文共用；
  `e2e/xss-markdown.mjs` 10 条载荷全绿（修复前 6/10）
- **仍未做**: 后端不做 strip，导出件与第三方消费方需自行转义

### KNOWN-012: 离开团队使用 window.location.href 触发全页刷新 [Low] — 2026-11-23 复核：已修复

- **文件**: `frontend/src/views/TeamDetail.vue`
- **现象**: 移除成员自己离开团队后，使用 `window.location.href = '/teams'` 而非 Vue Router
- **影响**: 全页刷新丢失 Vue 状态
- **复核（2026-11-23）**: 全前端已无 `window.location.href`（0 命中），离开团队改走 router 跳转，本条关闭。

### KNOWN-013: 在线人数始终显示总成员数 [Low] — 已解决（v2.19.7）

- **文件**: `frontend/src/views/TeamDetail.vue`
- **根因**: `onlineCount = computed(() => members.value.length)` 取的是成员总数
- **建议修复**: 通过 WebSocket 统计真实在线连接数
- **复核（2026-11-23）**: 仍在（`TeamDetail.vue:591`），但**文案已改成"N 位成员"**（第 166 行），
  不再对外宣称是"在线人数"，误导消除；真实在线统计仍未实现，故保持未关闭。

- **收口（v2.19.7）**: 实现 `PresenceService` + `GET /api/teams/{id}/presence`，
  团队页显示真实「N 人在线 · M 位成员」，并为简单 broker 配了 10 秒心跳；
  `e2e/presence.mjs` 4/4 覆盖（含"关页面后在线数回落到 0"）。详见 v2.19.7 段。

### KNOWN-014: 工作台快捷操作 5 个按钮 4 个指向同一路由 [Low] — 2026-11-23 已修复（v2.18.3 / BUG-095）

- **文件**: `frontend/src/views/Dashboard.vue`
- **现象**: "新建任务"/"看板视图"/"Sprint"/"报告" 都跳到 `/projects`
- **复核（2026-11-23）**: 仍在 —— `Dashboard.vue:404-410` 的 `quickActions` 里
  「项目管理 / 看板视图 / Sprint / 项目报告」四项 `route` 全是 `'/projects'`（只有团队管理是 `/teams`）。
- **建议修复**: 分别路由到看板创建弹窗、Sprint 管理、报告页
- **已修复（2026-11-23 / v2.18.3）**: `quickActions` 改为 `computed`，看板 / 迭代 / 报告三项带上
  「我的项目」第一个（接口按最近活跃返回）的 projectId；没有项目时退回 `/projects` 并用 title 说明
  "先创建或加入一个项目"。真实浏览器用例见 `e2e/chain-links.mjs` 用例 1。

### KNOWN-015: 审批"拒绝原因"输入框取消时行为不一致 [Low] — 2026-11-23 复核：已修复

- **文件**: `frontend/src/views/ApprovalList.vue`
- **现象**: `ElMessageBox.prompt` 的 cancel 回调中，Element Plus 返回 `'cancel'` 或 `'close'`，但只检查了 `'cancel'`
- **影响**: 某些情况下用户点 X 关闭后仍会执行 reject 请求
- **复核（2026-11-23）**: 已修复 —— `ApprovalList.vue:92-93` 现在 `.catch(() => null)` 之后紧跟
  `if (reason === null) return`，取消与关闭都不会再发 `rejectRequest`。

### KNOWN-016: 部署脚本 deploy.ps1 无确认步骤 [Low] — 已解决（v2.19.7）

- **文件**: `deploy.ps1`
- **现象**: 执行即覆盖服务器生产环境，无确认提示
- **建议修复**: 加 `Read-Host "确认部署? (y/n)"` 确认步骤
- **复核（2026-11-23）**: 仍在 —— `deploy.ps1` 全文件无 `Read-Host` / 无二次确认，
  0/4～4/4 五步直接连跑（其中第 0 步会 `Stop-Process` 杀掉占用 jar 的 java 进程）。


- **收口（v2.19.7）**: 加目标说明 + `Read-Host` 确认（`-Force` 跳过，给 CI 用），
  `scp`/`ssh` 失败显式抛错。自测 `"n" | powershell -File deploy.ps1` → 退出码 1、什么都没改。

### KNOWN-017: 核心业务链路缺少端到端验证 [High] — ✅ 已解决（v2.19.4）

- **文件**: `e2e/core-flows.mjs`、`frontend/src/views/ProjectBoard.vue`、`components/issue/IssueDetailDialog.vue`、`views/SprintView.vue`
- **现象**: 「新建任务 → 拖拽 → 评论 → 附件 → 提交验收」这条主链路，此前只验证到"弹窗能打开、接口存在"，没有任何一条端到端跑通并断言结果
- **已解决（2026-11-20）**: 新增 `e2e/core-flows.mjs`，用真实浏览器 + 接口断言覆盖 6 条链路，
  当前 **6/6 全绿**：创建任务、拖拽进入进行中（含自动计时启动）、发表评论、上传附件、提交验收、新建 Sprint；
  运行结果逐次写入 `e2e/last-run.md`，失败会截图。跑法与踩坑记录见 `e2e/README.md`
- **已补充（2026-11-20 / v2.16.2）**: 越权访问 403 已覆盖——`e2e/authz.mjs` 注册一个不在团队里的外人账号，打 23 个项目/团队/Sprint/任务/管理端读接口，全被 403 拦住，同时验证成员自己访问仍为 200；首跑即发现 Wiki 目录泄漏（BUG-076）
- **仍未覆盖**: 变更审批（申请 → 审批 → 自动执行）、Sprint 启动/完成与未完成任务迁移、Excel 导入 / PDF 导出、WebSocket 广播一致性
- **再补（2026-11-23 / v2.19.0）**: 新增 `e2e/main-chain.mjs` —— **一个全新账号只走界面**，从建团队
  一路走到看报告（11 个检查点，当前 11/11）。它和 `core-flows.mjs` 的区别是：不是"每个功能各验一次"，
  而是"一条链必须首尾相接"，链路中间任何一环断掉都会红。首跑 5/9，抓到了 BUG-099 和单人团队验收死锁
  （另有两条红是它自己没填必填项 / 引导遮罩没关好，属误报，已在校正里说明）。
  仍留在"未关闭"的原因：只覆盖主线一遍、没有多角色矩阵（前端其余页面、健壮性/异常分支仍无自动化），
  也还没接进 CI。
- **✅ v2.19.4 已解决**: 补上最后一环——**多角色验收矩阵** `e2e/review-matrix.mjs`（12 条，
  A–J 全部走真实接口 + 真实浏览器），把"谁能提交、谁不能验收自己、普通成员能不能批、
  团队管理员算不算管理员"这些按角色分的规则钉住；首跑就抓出 BUG-102（面板不判权限）。
  加上 v2.19.1 的 `workflow-guard.mjs`（4 条）与之前的 `main-chain`（11）、`next-step`（6）、
  `chain-links`（5），核心链路现在有 **5 套 38 条**断言，跑法与清单见 `e2e/README.md`。
  仍未覆盖：变更审批自动执行、Sprint 启动/完成与未完成任务迁移、Excel 导入/PDF 导出、
  WebSocket 广播一致性（这几条单独的 KNOWN 已各自记着；CI 见 KNOWN-024）。
- **风险**: 上述环节坏了仍不会被发现；后端只有 Service 层单测，前端其余页面无自动化
- **建议**: 按 `e2e/README.md` 的"还没覆盖"清单继续补，最终接进 CI

> **v2.19.8 新登记**：KNOWN-025（全员任务流没有分页、也不含历史趋势，Low）。
> 条目正文写在文件顶部 v2.19.8 段里（同一条不写两个标题，`tools/buglog_stats.py` 按标题计数）。

### KNOWN-024: e2e 用例没有接进 CI，只能本地手工跑 [Low] — 2026-11-27 已解决（真实 runner 全绿）

- **文件**: `e2e/*.mjs`、`e2e/run-all.mjs`、`.github/workflows/e2e.yml`
- **现象**（原记录）: 5 套 38 条用例全靠人工 `node e2e/xxx.mjs` 触发；改完代码没人跑就等于没测，
  合代码时也没有"红了不许合"的闸门
- **风险**: 回归靠自觉。这一轮我自己就出现过"合并后忘了重跑"，靠补跑才补回证据
- **已落地（2026-11-25 / v2.20.0）**:
  - `e2e/run-all.mjs`：一条命令跑全部 **12 套 120 条 + 3 个探针**，汇总检查点，
    失败打印输出尾部，**有失败退出码 1**；支持 `--only` / `--probes` / `--base` / `--api`。
    正/负向都验过：坏地址 → 退出码 1 且打印 `ERR_CONNECTION_REFUSED`。
  - `.github/workflows/e2e.yml`：MySQL service + 起后端 + `vite preview` + 跑 `run-all.mjs`，
    失败留存日志工件。
  - 顺带修掉 BUG-118（连跑时 `admin-flow` 因"挑最后一列成员"而超时）。
- **仍未闭合的部分（如实记）**: 这份 workflow **没在真实 GitHub runner 上跑过**
  （本机没有 CI 能力），首次接入需要留一次调参时间。等它真红/真绿过一次再关掉这条。
- **2026-11-26 / v2.22.2 进展（BUG-123~125 就是演练照出来的）**:
  - 本机按 workflow 的步骤**从零演了一遍**（独立空 MySQL 实例、空库、同一条命令），
    第一个 30 秒就撞上"仓库建不出数据库"——原来 `init.sql` 从没被执行过、
    启动期 Runner 顺序未定、空库没有任何账号。三条都修了，详见 BUG-123~125。
  - 演练环境（零起点）上全量 e2e **15 套 148 条 + 3 探针全绿**，
    说明"从空库到全绿"这条链路本身没有别的暗坑了。
  - workflow 也改成与本机验证过的命令一致：用 `vite` dev server（`preview` 不配代理会全 404）、
    `MIMO_BOOTSTRAP_ADMIN_*` 引导管理员、`docker exec` 灌演示账号、建表结果自检、
    预热前端编译、`playwright@1.65.1` 装在仓库外。
  - **只剩一层风险：Linux/runner 与 Windows 的环境差异**。仍需人开一次 Actions 页面点
    Run workflow（或给带 `actions:read` 的 token）。
- **已解决（2026-11-27 / v2.22.3）**:
  - 真实 runner 上跑通：[run #8](https://github.com/Oo7350/mimo/actions/runs/45926155601)，
    `workflow_dispatch`，**8 分 36 秒全绿**，其中「跑全部 e2e」**5 分 41 秒**；
    空库自动建表（自检 ≥30 通过）、`docker exec` 灌种子、`seed-fresh-db.mjs` 预热、
    `playwright@1.65.1` + `--with-deps chromium` 全部在 Linux 上一次过。
  - 上 CI 前的 5 处"环境差异"也都提前消掉了：`vite preview` 换 dev server（preview 不配代理）、
    `PLAYWRIGHT_MODULE` 的外置安装、`presence-source-label` 写死的 `C:/…` 默认路径、
    `.gitattributes` 钉 LF、`docker exec` 输出清洗 + `nohup` 起服务。
  - 顺带纠正记录本身：v2.22.0 那次（[#4](https://github.com/Oo7350/mimo/actions/runs/45775384583)）
    **其实跑过并红在「启动后端」**，此前被记成"从没跑过"。两条的区别很大：
    "没跑过"是没证据，"跑过红了"是有反证据没人看。
- **原始建议**: MySQL service + 起后端 + 起前端 + 依次跑用例，任一非 0 退出即失败。

### KNOWN-018: 未配置 AI Key 时的用户提示未验证 [Medium] — 2026-11-20 已解决

- **文件**: `backend/.../ai/`、`frontend/src/components/common/AiChatPanel.vue`、`e2e/ai-degrade.mjs`
- **现象**（原记录）: 本地未设 `DEEPSEEK_API_KEY`，AI 面板/智能创建/Story 拆分/健康度解读的降级表现未知
- **实测结论**: 降级路径当时是坏的，直接命中 4 个 Bug（BUG-072~075）：润色把错误说明当结果写回正文、
  解析类接口把上游原文透出、失败也扣配额、前端解包多一层导致 AI 功能整体失效
- **已解决（2026-11-20 / v2.16.1）**:
  - 后端：`AiUnavailableException` + `isConfigured()` + `AiChatResponse.error` 标记；
    未配置/失败统一返回 503 + 面向用户的中文说明，失败不计当日用量
  - 前端：`api/ai.ts` 解包修正；AI 面板顶部提示条「后端未配置模型 Key，AI 功能暂不可用」；
    润色加空值防御
  - 用例：`e2e/ai-degrade.mjs` 3 条浏览器断言（提示条 / 对话友好说明 / 润色失败不改写正文），
    当前 3/3 PASS；后端新增 7 条单测（`AiServiceTest`），后端测试 71 → 78 全绿
- **仍未验证**: 配置了真实 Key 后的正常返回路径（需要有效的 DeepSeek Key），
  以及 RAG 问答/AI Sprint 规划在 Key 有效时的引用质量

### KNOWN-019: 空状态缺少「下一步」引导 [Medium] — ✅ 已解决（v2.19.2）

- **文件**: `views/Wiki.vue`、`views/ApprovalList.vue`、`views/Announcements.vue`、`views/TeamList.vue`、`views/ProjectList.vue`
- **现象**: 多数空状态只有"暂无数据"；只有甘特图（"为 Issue 设置计划起止后…"）和收件箱（"尚未绑定任何邮箱，请先去邮箱绑定"）给了可执行指引
- **风险**: 新用户面对空列表不知道点哪里，加剧"不知道怎么用"的观感
- **建议**: 统一空状态组件，强制包含一句可操作指引 + 一个主按钮
- **✅ v2.19.2 已解决**: 新增 `components/common/EmptyGuide.vue`（title / reason / action 三段式），
  公告页、邮箱绑定、Webhook、审批管理两个页签、工作台空库均已换用它；
  公告页对普通成员不显示"发布"按钮（见 v2.19.2 段）。
  局部小面板的空态（工作台"暂无动态"、Wiki 历史版本/差异、迭代 Backlog）仍保持原样，理由同段内说明。

### KNOWN-020: 缺少演示数据初始化入口 [Medium] — ✅ 已解决（v2.19.2）

- **文件**: `backend/.../db/init.sql`、前端无对应入口
- **现象**: 空库只有 3 用户 / 1 团队；工作台、Sprint 健康度、交付分析、RAG、审计日志等页面全为 0 或空，无法体验也无法演示
- **风险**: 验收/答辩时看到的是"一堆 0"，容易被判定为未完成
- **建议**: 提供「一键生成演示数据」脚本或 `/admin/demo-data` 接口（项目 + Sprint + 20 条 Issue + 评论 + 工时）
- **✅ v2.19.2 已解决**: `POST /api/admin/demo-data`（只给系统管理员、幂等、不碰已有数据），
  一次生成 项目 + 4 列 + 3 迭代 + 15 工作项 + 评论/工时/验收/报告/动态/通知；
  前端入口在工作台空库末尾和项目列表页头。见 v2.19.2 段落（含写死 `DEMO` 导致 500 的自测记录）。

### KNOWN-021: 前端仍有硬编码颜色残留 [Low] — 已解决（v2.19.7）
- **文件**: `frontend/src/**/*.vue`、`styles/global.css`
- **现象**: 全仓仍有约 42 处 `rgba(255,255,255,…)`、10 处 `background: #fff`、若干 `#f8fafc/#f5f7fa/#f1f5f9`；本次只修了已经被截图暴露出来的部分
- **风险**: 换主题或新增页面时继续出现"某一块是白的"
- **建议**: 增加 stylelint 规则禁止颜色字面量（或至少警告），逐步替换为 CSS 变量

- **收口（v2.19.7）**: 新增 `tools/theme_literals.py`（`--check` 归零才合格，
  `--write` 本轮替换 82 处/10 文件）+ `e2e/theme-audit.mjs`（暗色浅色块 0、低对比 0）。
  建议里的"stylelint 规则"用这个脚本等效实现：它只禁中性色字面值，不动品牌色与渐变。

### KNOWN-022: `user_roles` 的唯一约束对 GLOBAL 角色失效，同一授权被重复写入 [Medium] — ✅ 已解决（v2.18.5）

- **文件**: `backend/mimo-app/src/main/resources/db/migration/V11__rbac.sql`（建表 + `INSERT IGNORE`）、
  `V12__fix_user_role_migration.sql`
- **现象（v2.18.2 冒烟时实测）**: 本地开发库 `user_roles` 共 **50 行**，而实际只有
  `admin→SUPER_ADMIN`、`zhangsan→DEVELOPER`、`lisi→DEVELOPER` 三条授权，每条重复 **10 次**。
- **根因**: 表上确有 `UNIQUE KEY uk_user_role_scope (user_id, role_id, scope_type, scope_id)`，
  但 GLOBAL 行的 `scope_id` 是 **NULL**，而 MySQL 的唯一索引把多个 NULL 视为互不相同 ——
  唯一约束对全局角色**完全不生效**，`INSERT IGNORE` 便每次都能插进去一条。
- **影响**: 每次重放迁移/重建演示库都会再叠一份；`PermissionMapper` 的 `JOIN user_roles` 结果集随之膨胀
  （`SELECT DISTINCT` 兜住了正确性，所以表现为"悄悄变慢 + 数据看着很脏"，不是权限算错）。
- **✅ v2.18.5 已解决（未动 schema，见 BUG-098）**:
  - 写入侧两条路径全部改成 NULL 安全判重：迁移脚本 `INSERT ... SELECT ... NOT EXISTS`，
    `RoleService.assignRole` 用 `isNull` / `selectCount`；
  - `V12` 增加可重复执行的重复行清理，历史脏数据一次性收掉（本地实测 89 行 → 13 行）；
  - 新增 `RoleMigrationScriptTest` 与两条断言 SQL 形状的 `RoleServiceTest` 用例守住回归。
  - **为什么仍不改 schema**: 给 `scope_id` 加 `NOT NULL DEFAULT 0` 才是根治，但要占一个新迁移编号；
    等你手上未推送的工作流/面板那批推上来、编号确定后再统一排，届时这两道判重仍然兼容 0 值。

### KNOWN-023: e2e 用例不清自己造的账号 / 团队 / 项目，开发库会累积残留 [Low] — 已解决（v2.19.7）

- **文件**: `e2e/*.mjs`
- **现象（v2.19.2 清库时实测）**: dev 库里躺着 8 个 `probe-*` / `wiki-probe-*` / `chain*` 账号、
  一组「链路团队/链路项目」和 8 条 `E2E任务*`。issue 级数据大多删得干净，但**账号、团队、项目删不掉**——
  删项目在本系统里要走审批流程，脚本没有"删掉我刚建的东西"的通道。
- **风险**: 跑几十次 e2e 后，项目列表、团队列表全是 `链路团队741614` 这种名字，
  演示和截图都没法用；也会干扰"工作台该显示什么"这类断言。
- **现状**: 提供了可重复执行的清理脚本 `e2e/cleanup-residue.sql`（按前缀/名字定位，按依赖顺序删，
  只碰用例数据），跑一次即可收干净（本地实测：用户 15 → 3、项目 3 → 2、`E2E任务*` → 0）。
- **建议（未做）**: 给测试账号加"测试数据"标记 + 一个管理员专用的 `DELETE /api/admin/test-data`；
  或者 CI 里用独立数据库，跑完直接丢弃容器。当前按 Low 挂着。


---

## Bug 统计

严重程度四行仅统计已修复的 BUG。另有 6 项 High、3 项 Medium 待修，见上方复核表。

| 严重程度 | 数量 |
|---------|------|
| Critical | 6 |
| High | 84 |
| Medium | 96 |
| Low | 67 |
| **已修复（BUG 条目）** | **253** |
| **已知未修复（KNOWN 条目）** | **9** |
| **总计** | **262** |

| 版本段 | BUG 条数 |
|--------|---------|
| v2.22.48 — 部署与注册（BUG-252、253） (2026-12-27) | 2 |
| v2.22.47 — 个人设置页签与窄屏布局（BUG-251） (2026-12-27) | 1 |
| v2.22.46 — 「我的申请」分页参数收下就丢 + 页签数字是本页条数（BUG-250） (2026-12-14) | 1 |
| v2.22.45 — 删卡把历史一起物理删了 + 彻底删除不删文件 + 台账漏手动删除（BUG-245~249） (2026-12-14) | 5 |
| v2.22.44 — 被驳回之后就成死路 + 落地页吞参数（BUG-243~244） (2026-12-14) | 2 |
| v2.22.43 — 变更申请提完之后没人知道 + 卡住没出路 + 人走了没人收（BUG-241~242） (2026-12-12) | 2 |
| v2.22.42 — 「还剩 30 天」没人管 + 校验注解是死代码 + 探针关引导是假的（BUG-238~240） (2026-12-12) | 3 |
| v2.22.41 — 删除之后没有退路 + 同秒删两次会误复活（BUG-236~237） (2026-12-11) | 2 |
| v2.22.40 — 完成迭代 = 什么都没做 + 「已完成」被当成没做完（BUG-234~235） (2026-12-11) | 2 |
| v2.22.39 — 停用了还在给他派活 + 人走了活没人接（BUG-233） (2026-12-11) | 1 |
| v2.22.38 — 账号生命周期：人怎么离开（BUG-231~232） (2026-12-11) | 2 |
| v2.22.37 — 功能闭环第三批：项目级可见性（BUG-230） (2026-12-10) | 1 |
| v2.22.36 — 功能闭环第二批：迭代删不掉、申请提完看不见（BUG-228~229） (2026-12-10) | 2 |
| v2.22.35 — 功能闭环：「项目成员」加进来就再也出不去（BUG-226~227） (2026-12-10) | 2 |
| v2.22.34 — 「导出」从来没下载成功过 + 业务失败一律回 HTTP 200 + JSON 导出是半截文件 + 401 把密码错说成登录过期 + 中文名附件下载成 file（BUG-220~225） (2026-12-09) | 6 |
| v2.22.31 — 普通成员主流程走查：他删得掉别人的工作项 + 审批页承诺了不存在的「删任务走审批」 (BUG-217) (2026-12-09) | 1 |
| v2.22.30 — 双账号走查：写接口不查归属的七个洞（上传/评论/删工作流/改报告/跨项目列/跨项目迭代/审批混淆代理）+ 项目 Key 复用 500 + 故事成环 500 + 邀请成员首页全 0 + 审批管理与权限页对不上 + 每页 unload 告警 + 空库全员流没卡把整套用例打死 + 实色状态标签文字与底色同色（1:1）(BUG-207~216) (2026-12-09) | 9 |
| v2.22.29 — 空列/空泳道那片「暂无」不是投放区（拖过去静默弹回）+ 用例侧三笔账（靠别人留的卡 / 被 @ 的人正好是指派人）(BUG-204/205/206) (2026-12-10) | 3 |
| v2.22.28 — 列没接入工作流，列头提前说（不用等拖一下被拒） (2026-12-10) | 1 |
| v2.22.27 — 引导的就绪门槛从"猜"改成"看板自己说" (2026-12-10) | 1 |
| v2.22.26 — 看板列成了唯一事实（建列能用、改名同步、删列不留幽灵） (2026-12-10) | 3 |
| v2.22.25 — 超时被杀时终于知道卡在哪 (2026-12-10) | 1 |
| v2.22.24 — 卡片轻扫不再被拖走 (2026-12-10) | 1 |
| v2.22.23 — 备份真的演练过一次 (2026-12-10) | 1 |
| v2.22.22 — 触屏横划不再被吞 (2026-12-10) | 1 |
| v2.22.21 — 触屏拖列量过了 (2026-12-10) | 1 |
| v2.22.20 — 投影第二刀 (2026-12-10) | 1 |
| v2.22.19 — 清账夜 (2026-12-10) | 4 |
| v2.22.18 — 前提条件 3 → 5 条 + 不认识的配置存不进去 + 两处用例侧的洞（BUG-186~188）(2026-12-09) | 3 |
| v2.22.17 — 列可以拖了：顺序落库 / 卡片手势不被抢 / 文档请求体写错 / 越权排序列 / 引导少讲两步（BUG-183~185）(2026-12-08) | 3 |
| v2.22.16 — 看板自己管列：改名、终态、新建、删除；顺手修掉源码里的乱码注释（BUG-182）(2026-12-07) | 1 |
| v2.22.15 — 两台机器同时写：跨实例探针 + AI 额度只有一份账（BUG-181）(2026-12-04) | 1 |
| v2.22.14 — 并发下的 500 / 排序位不腾地方 / 统计否掉用户的写 / 死锁没重试 / 用例固定 sleep / 序号行没建出来时的并发建卡 / 用例挂住时整套 CI 静默跑满 / 探针把连接断开当成写失败（BUG-173~180）(2026-12-03) | 8 |
| v2.22.13 — 改个列名就改了完成口径：终态写进数据 + 前提条件多两条（BUG-171~172）(2026-12-03) | 2 |
| v2.22.12 — 同一行被取了两次 + 用例不检查前置返回码（BUG-169~170）(2026-12-03) | 2 |
| v2.22.11 — 权限判定「一次请求只问一次」：超级管理员身份按权限码重复查 / 判定没有请求边界 / 用例的 20 秒预算撞上 Vite 按需编译（BUG-166~168）(2026-12-03) | 3 |
| v2.22.10 — 一个请求到底查了几次库：项目列表 N+1 / 趋势图逐项目查列 / 累积流图读接口写库（BUG-163~165）(2026-12-02) | 3 |
| v2.22.9 — 写路径：一次写落两条日志 / 切面 target_id 填错 / 索引纯交税 / 排序键没进索引 / 尺子自己撒谎（BUG-150~162）(2026-12-01) | 13 |
| v2.22.8 — 静态尺子扩到动态类名：SCSS 嵌套真解析 + 动态前缀反查 + 尺子自测进 CI（BUG-147~149）(2026-11-29) | 3 |
| v2.22.7 — 尺子接进 CI + 量到全站最矮的点击目标：日期面板箭头 16px → 24px（BUG-145~146）(2026-11-28) | 2 |
| v2.22.6 — 尺子伸进浮层：9 个交互界面进探针 + AI 面板/抽屉控件修到 28px + 静态尺子收干净（BUG-143~144）(2026-11-28) | 2 |
| v2.22.5 — 前端观感：控件尺度 token + 看板筛选栏补样式 + 管理员徽标重做 + 探针校尺（BUG-139~142）(2026-11-28) | 4 |
| v2.22.4 — 量级验证 + 缺失索引 + 就绪信号 + 双实例串行 + 红了能看见原因 + 拖拽别用 sleep + 迁移日志别撒谎（BUG-126~138）(2026-11-27) | 13 |
| v2.22.3 — 关闭 KNOWN-024：CI 在真实 runner 上第一次全绿（无新 BUG）(2026-11-27) | 0 |
| v2.22.2 — 全新环境从零到绿：空库建不出表 / 启动顺序撞车 / 空库没账号（BUG-123~125）(2026-11-26) | 3 |
| v2.22.1 — 迭代规划空态说清原因（BUG-122）+ 计划书两条过时备注改成实话 (2026-11-26) | 1 |
| v2.22.0 — 工作流自由节点 + 画布连线 + 验收标准前提（BUG-121 终态开关不生效）(2026-11-26) | 1 |
| v2.21.0 — Redis 真的用起来了：跨实例在线状态与广播（关闭 KNOWN-002，BUG-119/120）(2026-11-26) | 2 |
| v2.20.0 — e2e 一键入口 + CI 配置 + 连跑必红的用例（BUG-118）(2026-11-25) | 1 |
| v2.20.1 — 全员任务流分页 + 服务端筛选 + 7 天趋势（关闭 KNOWN-025，修复测试自身缺陷）(2026-11-25) | 0 |
| v2.19.8 — 管理员视角：身份徽标 + 全员任务流 + 任务详情抽屉（BUG-110~113）(2026-11-24) | 4 |
| v2.19.7 — 暗色配色系统性修正 + 在线人数落实 + Low 收口（BUG-104~109）(2026-11-24) | 6 |
| v2.19.6 — 工作流节点责任人 + 交接说明（无 BUG，纯功能）(2026-11-24) | 0 |
| v2.19.5 — 工作台就地验收 + 示例数据一键清除（BUG-103）(2026-11-24) | 1 |
| v2.19.4 — 验收面板按角色显示按钮（BUG-102）+ 验收权限矩阵用例 (2026-11-24) | 1 |
| v2.19.3 — 合并另一台机器的工作流自动生成（无新 BUG）(2026-11-24) | 0 |
| v2.19.2 — 空状态引导 + 演示数据入口（关闭 KNOWN-019/020，不新增 BUG）(2026-11-23) | 0 |
| v2.19.1 — 工作流配好看不见 / 挡住不说往哪走（BUG-101）(2026-11-23) | 1 |
| v2.19.0 — 主线自证（工作台看不到能验收的待验收 / Sprint 静默失败）(2026-11-23) | 2 |
| v2.18.5 — 角色授权重复堆积 + 首屏假结论 (2026-11-23) | 1 |
| v2.18.4 — 主链路「下一步」+ 菜单/守卫权限口径统一 (2026-11-23) | 1 |
| v2.18.3 — 功能链路闭合（断链/假入口/切面 NPE）(2026-11-23) | 4 |
| v2.18.1 — Markdown/邮件 XSS 修复（取证驱动）(2026-11-23) | 1 |
| 历史补录 — 2026-11-20 审计 | 8 |
| v2.17.0 — 新手引导重做 (2026-11-20) | 6 |
| v2.16.2 — Wiki 目录越权修复 + 请求参数校验 (2026-11-20) | 2 |
| v2.16.1 — AI 降级链路修复（无 Key 场景）与前端解包修复 (2026-11-20) | 4 |
| v2.16.0 — 看板进行中自动计时 (2026-11-20) | 1 |
| v2.15.8 — 真实使用审计 + 信息架构 + 暗色模式 (2026-11-20) | 14 |
| v2.9.0 — AI 助手流式对话稳定化 (2026-06-17) | 8 |
| v2.8.0 — AI Copilot + 粒子动画 + 构建修复 (2026-06-16) | 6 |
| v2.7.3 — 代码质量加固 (2026-06-15) | 8 |
| v2.7.2 — 安全加固 (2026-06-14) | 2 |
| v2.7.2 — 审批通知反馈 + 自动降级容错 (2026-06-14) | 5 |
| v2.7.1 — 审批权限强化 (2026-06-13) | 4 |
| v2.7.0 — 团队管理员权限 + 审批系统 (2026-06-12) | 1 |
| v2.6.0 — 看板 Tab 切换 + 删除/移动修复 (2026-06-12) | 2 |
| v2.5.0 — 聊天撤回 + 单设备登录 + @提及 (2026-06-11) | 2 |
| v2.3.1 — 看板拖拽与状态修复 (2026-06-10) | 3 |
| v2.0.0 — 工作项类型分化 (2026-06-08) | 5 |
| v1.x — 基础平台 (2026-06-08 之前) | 10 |

> 统计口径：直接按 `### BUG-0NN` / `### KNOWN-0NN` 标题解析，已知未修复 = KNOWN 条目里未标"已解决"的
> （只写「部分已解决」仍计为未关闭）。数字由 `tools/buglog_stats.py` 生成，改完条目后重跑即可校对，不再手写：
>
> ```bash
> python tools/buglog_stats.py --check --list-open   # --check 会拿文件里这张表对账，不一致退出码 1
> ```
>
> 这个脚本在 v2.19.4 之前其实**并不存在**（本行一直这么写，但文件没有），所以统计长期靠手算，
> 也就出了"017 部分解决被当成关闭"的账。现在脚本已补上，并且用"故意把总计改错"反向验过一次确实能报红。
>
> **2026-11-23 校对**：`tools/buglog_stats.py` 不在当前工作区，本次按同一口径手工重算，并修掉三处不一致 ——
> ① 上版 `总计 110` 是 KNOWN 未关闭还有 19 条时的旧值（v2.18.0 已降到 15，总计没跟着改），
> 现按 `总计 = BUG 条目 + KNOWN 未关闭` 修正为 100；
> ② 本轮复核把 6 条「其实早就修好、只是没标」的 KNOWN（001 / 003 / 008 / 010 / 012 / 015）标为已修复，
> 加上 KNOWN-011 收口，未关闭 15 → 8；
> ③ 严重程度四档合计仍等于 BUG 条目数（6 + 37 + 31 + 18 = 92）。
>
> **2026-11-23 补记**：v2.18.2 冒烟时新发现 KNOWN-022（`user_roles` 唯一约束对 GLOBAL 失效），
> KNOWN 未关闭 8 → 9、总计 100 → 101；本轮的技术债修复不产生 BUG 条目，故 BUG 数仍为 92。
>
> **2026-11-23 补记（v2.18.3）**：功能链路闭合这一轮新增 4 条 BUG（093 切面 NPE / 094 邮件死链 /
> 095 假入口 / 096 审批通知落地），并关闭 KNOWN-014（4 个入口同路由）。于是
> BUG 已修复 92 → 96（High 37→39、Medium 31→33，四档合计 6+39+33+18 = 96）、
> KNOWN 未关闭 9 → 8、总计 101 → 104。教程"等级≠权限"的说明与前端菜单权限口径修正属于
> 表述/口径修正，不单列条目。
>
> **2026-11-23 补记（v2.18.4）**：新增 BUG-097（菜单可见但守卫拒绝 / 权限码并发拉取），
> BUG 已修复 96 → 97（High 39 → 40，四档合计 6+40+33+18 = 97），总计 104 → 105。
> 本轮的 P1/P2/P3（下一步、接下来做什么、每页一句话）是功能增强，不记 BUG 条目。
>
> **2026-11-23 补记（v2.18.5）**：新增 BUG-098（每次启动重复插角色授权 + assign 幂等失效），
> 并关闭 KNOWN-022。于是 BUG 已修复 97 → 98（High 40 → 41，四档合计 6+41+33+18 = 98）、
> KNOWN 未关闭 8 → 7、总计维持 98 + 7 = 105。首屏"数据未到先下结论"的假状态记在
> BUG-098 同一版本段内，不单列条目（属于本轮新增功能的自身缺陷）。
>
> **2026-11-23 补记（v2.19.0）**：主线自证这一轮新增 BUG-099（能验收的人在待我处理里看不到，
> High）与 BUG-100（Sprint 点创建静默失败，Medium）。于是 BUG 已修复 98 → 100
> （High 41 → 42、Medium 33 → 34，四档合计 6+42+34+18 = 100）、KNOWN 未关闭仍为 7、
> 总计 105 → 107。单人团队"验收死锁"的提示条属于补齐缺失指引，不单列 BUG；
> KNOWN-017（核心链路缺 e2e）本轮补了 `e2e/main-chain.mjs` 但只覆盖主线一遍走通，
> 仍按"部分解决"计为未关闭。
>
> **2026-11-23 补记（v2.19.1）**：新增 BUG-101（工作流配好之后看不懂、被拦住不说往哪走，Medium）。
> 于是 BUG 已修复 100 → 101（Medium 34 → 35，四档合计 6+42+35+18 = 101）、
> KNOWN 未关闭仍为 7、总计 107 → 108。
> 另：BUG-100 的定级与描述在 v2.19.1 之前已自行更正过一次（原记"点创建没反应"是误判，
> 真实缺陷是 `validate()` 的 reject 没人接），更正过程写在该条目开头。
>
> **2026-11-23 补记（v2.19.2）**：本轮不产生新的 BUG 条目，把两条 Medium 的 KNOWN 关掉——
> KNOWN-019（空状态引导）与 KNOWN-020（演示数据入口）；同时新登记 KNOWN-023（e2e 用例不清
> 自己造的账号/团队/项目，开发库会累积残留，Low，已给出 `e2e/cleanup-residue.sql`）。
> 于是 KNOWN 未关闭 7 → 6（−2 已解决 +1 新登记）、总计按"BUG 条目 + KNOWN 未关闭"
> 口径从 108 → 107（BUG 数仍为 101，四档合计不变）。
> 演示数据生成器第一版写死项目 Key `DEMO` 触发过 `uk_project_key` 唯一索引冲突（500），
> 属开发期自测发现、未进主干即已修掉，按既往口径只在段落里记录并补单测，不单列 BUG 编号。
>
> **2026-11-24 补记（v2.19.3）**：合并另一台机器推上来的 4 个提交（工作流按看板列自动生成 +
> 认领审批自动推进、审批通知去重、个人动态 XSS），快进合并、无冲突，本轮**不产生 BUG 条目**，
> 账目不变（BUG 101 / KNOWN 6 / 总计 107）。同批改动在三个地方标了 v2.17.1、v2.18.1、
> 实际 v2.19.3 三个版本号，已统一到 v2.19.3 并说明以 `AGENTS.md` 与本文件为准。
>
> **2026-11-24 补记（v2.19.4）**：新增 BUG-102（验收面板不判权限，「通过/打回」对所有人显示，
> Medium）；关闭 KNOWN-017（核心链路缺 e2e，High），同时新登记 KNOWN-024（e2e 未接 CI，Low）。
> 于是 BUG 已修复 101 → 102（Medium 35 → 36，四档合计 6+42+36+18 = 102）、
> KNOWN 未关闭 6 → 7、总计 107 → 109。
> **账目更正**：上一版把"KNOWN-017 部分已解决"直接算成已关闭，导致 KNOWN 未关闭少记 1
> （写 6，按本文件一贯口径应为 7）、总计少记 1（写 107，应为 108）；本节按 017 计入未关闭重算，
> 再叠加 017 关闭与 024 登记，得 KNOWN 7 / 总计 109。判断是否关闭只看标题：写了「✅ 已解决 / 已修复 / 已失效」的算关闭，只写「部分已解决」或什么都没写的算未关闭（当前 7 条：002/007/013/016/021/023/024）。

>
> **2026-11-24 补记（v2.19.5）**：新增 BUG-103（清除示例数据后再生成撞唯一索引，Medium）。
> 于是 BUG 已修复 102 → 103（Medium 36 → 37，四档合计 6+42+37+18 = 103）、
> KNOWN 未关闭仍为 7、总计 109 → 110。
> 同轮的「工作台待我处理就地通过/打回」「示例数据一键清除」是功能补齐，不算 BUG；
> "首版清除漏掉三类孤儿数据"属本轮新功能自测发现，按既往口径写在该版本段里，不单列编号。
- **收口（v2.19.7）**: `cleanup-residue.sql` 补 §8 通用孤儿清理；跑完整套 e2e 后
  `leftover_e2e=0 / orphan_notifications=0 / orphan_burndown=0`，`integrity-check.sql` 16 项全 0。
