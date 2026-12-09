# Mimo 图标集（自有 SVG）

这套图标是本仓库自己画的 **24×24 线性图标**，用来替换／补充 `@element-plus/icons-vue` 里那些
语义对不上菜单的地方（比如「迭代」原来借 `TrendCharts`、「公告」借 `BellFilled`）。

> **状态（v2.22.32）**：**26 张已接进侧边栏**（`MainLayout.vue` 的全局导航 + 项目内导航共 22 个菜单项）。
> 几何尺寸是量出来的（见「自检」）；**形状仍没有人眼复核过**——第一版图形是按坐标推的，
> 谁接手都请先在预览页上过一遍再改。
>
> 换掉 Element 图标之后在运行中的界面上量到的（`/` 与 `/projects/1/board`，view 1280×900）：
> 菜单项 **13/13 与 9/9** 全部渲染成自有 SVG，`el-icon` 残留 0（项目页那 1 个是「← 全部项目」返回链接，故意保留），
> 空图标 0，渲染尺寸统一 **18×18**，**描边色 == 菜单文字色**（`currentColor` 真的生效），控制台 0 条 error。

## 一、规格（改任何一个都要跟着改）

| 项 | 值 |
|---|---|
| 画布 | `viewBox="0 0 24 24"`，**不写 `width`/`height`**（尺寸交给 CSS / `el-icon`） |
| 描边 | `stroke-width="2"`，`stroke-linecap="round"`，`stroke-linejoin="round"` |
| 填充 | 根节点 `fill="none"`；**颜色只允许 `currentColor`** |
| 安全区 | 墨迹（含 1px 半描边）落在 `1..23` 之内，实测都在 `2.2..22.1` |
| 视觉尺寸 | 单边 14–18（`action-plus` 14.0 最小，`nav-megaphone` 17.9 最大） |
| 禁止 | `<style>`、`<text>`、`<filter>`、`id=`、写死的颜色（`fill="#..."`）、内嵌字体、`url(#...)` |
| 命名 | `nav-*`（导航）、`state-*`（状态）、`action-*`（动作），kebab-case |

## 二、清单

| 文件 | 语义 | 替换 / 对应的菜单 |
|---|---|---|
| `nav-home.svg` | 工作台 | 侧边栏「工作台」（原 `HomeFilled`） |
| `nav-calendar.svg` | 日历 / 时间线 | 「日历」「时间线」（原 `Calendar`） |
| `nav-megaphone.svg` | 公告 | 「公告」（原 `BellFilled`） |
| `nav-inbox.svg` | 收件箱 | 「收件箱」（原 `Postcard`） |
| `nav-mail-account.svg` | 邮箱绑定 | 「邮箱绑定」（原 `Connection`） |
| `nav-folder.svg` | 项目列表 | 「项目列表」（原 `Folder`） |
| `nav-team.svg` | 团队管理 | 「团队管理」（原 `UserFilled`） |
| `nav-board.svg` | 看板 | 项目内「看板」（原 `Tickets`） |
| `nav-sprint.svg` | 迭代 | 项目内「迭代」（原 `TrendCharts`） |
| `nav-workflow.svg` | 工作流 | 项目内「工作流」（原 `Share`） |
| `nav-report.svg` | 报表 | 项目内「报表」（原 `Document`） |
| `nav-wiki.svg` | 知识库 | 项目内「知识库」（原 `Notebook`） |
| `nav-storymap.svg` | 故事地图 | 项目内「故事地图」（原 `Collection`） |
| `nav-approval.svg` | 审批 | 「审批管理」（原 `Checked`） |
| `nav-analysis.svg` | 交付分析 | 项目内「交付分析」（原 `DataAnalysis`） |
| `nav-overview.svg` | 概览 | 项目内「概览」（原 `Grid`） |
| `nav-timeline.svg` | 时间线（甘特） | 项目内「时间线」（原也用 `Calendar`，与「日历」撞图形） |
| `nav-level.svg` | 等级管理 | 「等级管理」（原 `Medal`） |
| `nav-role.svg` | 角色权限 | 「角色权限」（原 `Lock`） |
| `nav-audit.svg` | 操作审计 | 「操作审计」（原 `Document`，与「报表」撞图形） |
| `nav-webhook.svg` | Webhook 集成 | 「Webhook 集成」（原 `Setting`） |
| `nav-mail-log.svg` | 邮件发送日志 | 「邮件发送日志」（原 `Message`） |
| `state-check.svg` | 验收通过 / 完成 | 验收面板、状态标签 |
| `state-alert.svg` | 风险 / 逾期 | 逾期标记、告警条 |
| `action-spark.svg` | AI / 智能建议 | AI 面板、润色按钮 |
| `action-plus.svg` | 新建 / 添加 | 各处「+ 新建」 |

## 三、怎么用（本仓库当前的做法，以及备选）

**当前做法（零新增依赖）**：`frontend/src/components/common/MimoIcon.vue` 用 Vite 自带的
`import.meta.glob("../../assets/icons/*.svg", { query: "?raw", eager: true })` 把所有 SVG 源码打进
组件，渲染成**真的 `<svg>` 元素**：

```vue
<MimoIcon name="nav-board" :size="18" />          <!-- 名字 = 文件名去掉 .svg -->
```

导航配置里因此存的是**字符串文件名**（`{ label: '看板', path: '…', icon: 'nav-board' }`）。
好处：颜色走 `currentColor`（侧边栏 hover / 激活 / 暗色主题自动跟随）、对比度与普通 DOM 一样可量、
不需要第二套深色图、不引 `vite-svg-loader`。名字写错时渲染为空且**不打日志**（控制台噪声会被
`e2e/console-clean.mjs` 判红）。

> 折叠态有个 Element 的坑：它只把 `.el-icon` 设成 24px 居中
> （`.el-menu--collapse > .el-menu-item [class^=el-icon]`），`.mimo-icon` 不在那条选择器里，
> 左边 20px 内边距会把 18px 图标顶到右侧 —— 实测左右留白 **20/2**（几乎贴右边线）。
> 折叠时去掉左右内边距 + `justify-content: center` 后实测 **7/7** 居中。

**备选一：当普通图片用**（不跟随主题变色）：
   ```vue
   <script setup lang="ts">
   import boardUrl from "@/assets/icons/nav-board.svg?url";
   </script>
   <img :src="boardUrl" alt="" width="18" height="18" />
   ```
3. **当组件用（推荐，跟着文字颜色走）**：装一次 `vite-svg-loader`，
   ```bash
   cd frontend && npm i -D vite-svg-loader
   ```
   ```ts
   // vite.config.ts —— plugins 里加一行
   import svgLoader from "vite-svg-loader";
   plugins: [vue(), svgLoader({ svgo: false }), Components({ ... })]
   ```
   ```vue
   <script setup lang="ts">
   import BoardIcon from "@/assets/icons/nav-board.svg";
   </script>
   <el-icon :size="18"><BoardIcon /></el-icon>
   ```
   `svgo: false` 是故意的：默认 svgo 会按需删属性，`currentColor` 与 `stroke-linecap`
   有可能被它的优化规则动到，图标要么失真要么变色。

**不要用图标字体**：改色麻烦、无障碍差、tree-shake 不掉，这个项目所有依赖都是按需引入的。

## 四、放进页面时必须守的规矩（本仓库自己的闸门）

- **不许写死颜色**：`python tools/theme_literals.py --check` 必须 0 处；图标里只能是 `currentColor`
  或 `var(--text-secondary)` 这类主题 token。
- **对比度**：`node e2e/theme-audit.mjs` 会量浅色/暗色两套主题。图标用 `currentColor` 就等于继承
  文字色，和文字一起被量；别用 `--text-disabled` 那种接近背景的色（BUG-216 就是这么翻车的）。
- **控件尺寸**：`node e2e/probe-ui.mjs http://localhost:5173 --gate` 要求按钮高 ≥28px、相邻间距 ≥8px。
  纯图标按钮最容易挂在这里（18px 图标 + 6px padding 是不够的）。
- **无障碍**：纯图标按钮必须有 `aria-label` 或 `title`；`el-icon` 里的 SVG 已带 `aria-hidden="true"`。
- 尺寸只用 16 / 18 / 20 三档（侧边栏 18、表格行内 16、按钮 16–18）。

## 五、自检（改动后跑一遍）

```bash
# 1) 结构与颜色规矩：viewBox / 描边 / currentColor / 禁用物 / 命名
python tools/check-icons.py

# 2) 真实墨迹范围（浏览器 getBBox，含 1px 半描边），确认没出界、视觉尺寸在 14–18
node tools/icon-bbox.mjs
```

两个脚本都是「不通过就非 0 退出」，可以直接挂进 CI。
