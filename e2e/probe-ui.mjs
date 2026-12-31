/**
 * UI 体检探针（v2.22.5 建，v2.22.6 扩到浮层）。
 *
 * 为什么再加一把尺子：`probe-layout.mjs` 只判"整页横向溢出"和"文字被裁且没有省略号"，
 * 这两项长期是 0——但用户眼睛看到的不是这两项。他们说的是：
 *   ① 按钮里的字超出了按钮；② 两个按钮挨得太近，容易点错；
 *   ③ 管理员标签渲染不对（被压扁/换行/图标压字）；④ 按钮和控件本身不好看。
 * ①②③ 都能量，④ 只能靠截图看，所以这个探针同时出数字和截图。
 *
 * 两段覆盖（v2.22.6 加了第二段，因为"量过 12 个页面"不等于"量过界面"）：
 *   A 段 静态页面：12 个路由，直接量。
 *   B 段 浮层界面：命令面板 / 通知下拉 / AI 面板 / 新建工作项浮层 / 工作项弹窗 /
 *        任务详情抽屉 / 迭代 AI 规划抽屉。这些**要交互才出现**，以前一条都没量过——
 *        而它们恰恰是"每天都在用、位置又最挤"的地方。
 *        量的时候只量**浮层内部**（scope 选择器），不量背后的页面。
 *
 * 判据（每条都写清为什么这么定）：
 *   A. 内容溢出控件：`scrollWidth > clientWidth + 1`，且没有 `text-overflow: ellipsis`
 *      —— 有省略号是"故意截断"，没有就是"挤爆了"。
 *      **排除装饰性伪元素**：`.admin-badge::after` 那道入场微光是 `position:absolute` 且
 *      动画到 `translateX(120%)`，会把父元素的 `scrollWidth` 撑大 77px——第一版探针就是被它骗了，
 *      报了 16 处"徽标被截"的假阳性（徽标实际宽 67px，内容 65px，一个字都没截）。
 *      **排除绝对定位的后代**：那是浮层（按钮右上角的计数角标本来就该压在边框外）。
 *   B. 相邻点击目标间距 < 8px：鼠标误点的经验阈值，也是 8px 间距栅格的下限。
 *      **排除连体控件**（分段控件 / 按钮组 / 单选组）：它们的 0 间距是设计，不是缺陷，
 *      单独计数为「连体组」。
 *   C. 点击目标高 < 28px：低于这个值在触控板/触屏上都难受（WCAG 2.2 目标尺寸下限是 24px）。
 *      `is-link` / `is-text` 型按 24px 的 xs 档单列，不算缺陷。
 *   D. 徽标异常：被截断 / 折成多行 / 图标与文字重叠 / 有文字却不到 20px 高。
 *
 * 已知边界（别把它当"全覆盖"）：`el-select` / `el-date-picker` 的选项浮层是 teleport 到 body 的，
 * 不在浮层 scope 里，所以它们的选项没被量到；阴影/圆角/配色这类"好看"也必须人看截图。
 *
 * 跑法：
 *   node e2e/probe-ui.mjs                                   # 默认 http://127.0.0.1:5173
 *   node e2e/probe-ui.mjs http://127.0.0.1:5173 C:\\shots    # 顺便每页/每浮层存一张截图
 */
import { createRequire } from "node:module";
import fs from "node:fs";
import path from "node:path";

const require = createRequire(import.meta.url);
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || "playwright");

// 参数：位置参数才是 base / 截图目录，`--` 开头的是开关。
// （这个过滤是补出来的：`node e2e/probe-ui.mjs http://127.0.0.1:5173 --gate` 曾把 `--gate`
//   当成截图目录，在仓库里建了一个名叫 `--gate` 的文件夹，装了一堆 png。）
const flags = process.argv.slice(2).filter((a) => a.startsWith("--"));
const positional = process.argv.slice(2).filter((a) => !a.startsWith("--"));
const BASE = positional[0] || "http://127.0.0.1:5173";
const SHOT_DIR = positional[1] || "";

const PAGES = [
  ["工作台", "/"],
  ["项目列表", "/projects"],
  ["项目概览", "/projects/1"],
  ["看板", "/projects/1/board"],
  ["迭代", "/projects/1/sprints"],
  ["报告", "/projects/1/reports"],
  ["工作流", "/projects/1/workflow"],
  ["团队详情", "/teams/1"],
  ["个人设置", "/profile"],
  ["审批", "/admin/approvals"],
  ["审计日志", "/admin/audit-logs"],
  ["等级管理", "/admin/levels"],
];

if (SHOT_DIR) fs.mkdirSync(SHOT_DIR, { recursive: true });

// ─────────────────────────────────────────────────────────────
// 量一遍。scopeSelectors 为空 = 整页；给了就只量第一个命中且可见的容器内部。
// 这个函数会被 Playwright 序列化后丢进浏览器执行，所以只能用浏览器全局。
// ─────────────────────────────────────────────────────────────
function measureIn(scopeSelectors) {
  const firstVisible = (sel) => {
    for (const el of document.querySelectorAll(sel)) {
      const cs = getComputedStyle(el);
      if (cs.display === "none" || cs.visibility === "hidden" || Number(cs.opacity) === 0) continue;
      const r = el.getBoundingClientRect();
      if (r.width > 1 && r.height > 1) return el;
    }
    return null;
  };

  let root = document.body;
  if (scopeSelectors && scopeSelectors.length) {
    let found = null;
    for (const sel of scopeSelectors) {
      found = firstVisible(sel);
      if (found) break;
    }
    if (!found) return { missing: scopeSelectors.join(" | ") };
    root = found;
  }

  const vis = (el) => {
    const cs = getComputedStyle(el);
    if (cs.display === "none" || cs.visibility === "hidden" || Number(cs.opacity) === 0) return false;
    const r = el.getBoundingClientRect();
    return r.width > 1 && r.height > 1;
  };
  const describe = (el) => {
    const txt = (el.innerText || el.textContent || "").replace(/\s+/g, " ").trim().slice(0, 24);
    const cls = (el.className || "").toString().split(/\s+/).filter(Boolean).slice(0, 3).join(".");
    return `${el.tagName.toLowerCase()}${cls ? "." + cls : ""}「${txt}」`;
  };

  const CLICKABLE = "button, .el-button, a.el-button, [role='button'], .btn";
  const BADGE = ".admin-badge, .user-badge, .el-tag, .el-badge__content";

  // 装饰性伪元素 / 绝对定位后代 → 都是"浮层",不算内容溢出
  const decorative = (el) => {
    for (const pe of ["::after", "::before"]) {
      const cs = getComputedStyle(el, pe);
      if (cs.content && cs.content !== "none" && cs.position === "absolute") return true;
    }
    for (const child of el.querySelectorAll("*")) {
      const cs = getComputedStyle(child);
      if (cs.position === "absolute" || cs.position === "fixed") return true;
    }
    return false;
  };

  // 连体控件：0~2px 间距是设计（分段控件、按钮组、日期网格的格子、日期面板的双箭头导航）。
  // 日期面板那两条是 v2.22.7 加进探针之后才暴露的：Element 的「上一年/上一月」是一对挨着的
  // 图标按钮，日期格子本身也紧贴——它们是 grid/paired-nav，不是"两个能点错的按钮"。
  const SEGMENTED = [
    "admin-scope",
    "el-button-group",
    "el-radio-group",
    "segmented",
    "btn-group",
    "profile-tabs",
    "role-tabs",
    "report-page__tabs",
    "ai-chat-panel__mode-switch",
    "el-picker-panel",
    "el-date-picker",
  ];
  const inSegmented = (el) => {
    let p = el.parentElement;
    for (let i = 0; i < 3 && p; i++, p = p.parentElement) {
      const cls = String(p.className || "");
      if (SEGMENTED.some((s) => cls.includes(s))) return true;
    }
    return false;
  };

  // A. 内容溢出控件
  const squeezed = [];
  for (const el of root.querySelectorAll(`${CLICKABLE}, ${BADGE}`)) {
    if (!vis(el)) continue;
    const cs = getComputedStyle(el);
    if (cs.textOverflow === "ellipsis") continue;
    if (decorative(el)) continue;
    const cut = el.scrollWidth - el.clientWidth;
    if (cut > 1) squeezed.push({ el: describe(el), cut });
  }

  // B. 同一行相邻点击目标间距 < 8px
  const tight = [];
  let segmented = 0;
  const groups = new Map();
  for (const el of root.querySelectorAll(CLICKABLE)) {
    if (!vis(el)) continue;
    const parent = el.parentElement;
    if (!parent) continue;
    if (!groups.has(parent)) groups.set(parent, []);
    groups.get(parent).push(el);
  }
  for (const [, list] of groups) {
    if (list.length < 2) continue;
    const boxes = list
      .map((el) => ({ el, r: el.getBoundingClientRect() }))
      .sort((a, b) => a.r.left - b.r.left);
    for (let i = 1; i < boxes.length; i++) {
      const a = boxes[i - 1].r;
      const b = boxes[i].r;
      const rowOverlap = Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top);
      if (rowOverlap < Math.min(a.height, b.height) * 0.5) continue;
      const gap = b.left - a.right;
      if (gap < 0 || gap >= 8) continue;
      if (inSegmented(boxes[i].el)) {
        segmented++;
        continue;
      }
      tight.push({ a: describe(boxes[i - 1].el), b: describe(boxes[i].el), gap: Math.round(gap) });
    }
  }

  // C. 点击目标太矮
  //   三档豁免，都不是"放水"，理由直接写在判断里：
  //   ① `is-link` / `is-text` 型（表格行内的文字按钮）走 24px 的 xs 档；
  //   ② **文字型的 role="button"**（`<span role="button">2026 年</span>`，Element 日期面板的
  //      年/月标题就是这种）：它的高度天然等于行高（20px），既不是按钮也不是图标——把它判成
  //      "过矮"只会逼着给文字加 padding 把行高撑破。按文字档计，不算缺陷；
  //   ③ **纯图标按钮**（里面只有 svg/icon、一个字都没有，如日期面板的翻页箭头）：
  //      24px 即合格（WCAG 2.2 的目标下限）。给到 28px 会把日期面板的头部挤成两层——
  //      这一档和文字链同级，都是"有下限但不必到 28"。
  const short = [];
  const textBtn = [];
  for (const el of root.querySelectorAll(CLICKABLE)) {
    if (!vis(el)) continue;
    const h = el.getBoundingClientRect().height;
    if (h <= 0 || h >= 28) continue;
    const isTextBtn = el.classList.contains("is-link") || el.classList.contains("is-text");
    if (isTextBtn && h >= 24) {
      textBtn.push({ el: describe(el), h: Math.round(h) });
      continue;
    }
    const tag = el.tagName.toLowerCase();
    const isTextRole = el.getAttribute("role") === "button" && tag !== "button" && tag !== "a";
    if (isTextRole && h >= 20) {
      textBtn.push({ el: describe(el), h: Math.round(h) });
      continue;
    }
    const noText = !(el.textContent || "").trim();
    const iconOnly = noText && !!el.querySelector("svg, i, .el-icon");
    if (iconOnly && h >= 24) {
      textBtn.push({ el: describe(el) + "(图标钮)", h: Math.round(h) });
      continue;
    }
    short.push({ el: describe(el), h: Math.round(h) });
  }

  // D. 徽标异常
  const badges = [];
  for (const el of root.querySelectorAll(BADGE)) {
    if (!vis(el)) continue;
    const r = el.getBoundingClientRect();
    const cs = getComputedStyle(el);
    const lh = parseFloat(cs.lineHeight) || parseFloat(cs.fontSize) * 1.5;
    const wrapped = r.height > lh * 1.9 + 8;
    const clipped = !decorative(el) && el.scrollWidth - el.clientWidth > 1;
    const svg = el.querySelector("svg");
    const text = el.querySelector(".admin-badge__text, .user-badge__text, span");
    let overlap = false;
    if (svg && text) {
      const sr = svg.getBoundingClientRect();
      const tr = text.getBoundingClientRect();
      overlap = sr.right > tr.left + 0.5 && tr.width > 0;
    }
    const cramped = r.height > 0 && r.height < 20 && !!(el.textContent || "").trim();
    if (wrapped || clipped || overlap || cramped) {
      badges.push({ el: describe(el), wrapped, clipped, overlap, cramped, h: Math.round(r.height), lh: Math.round(lh) });
    }
  }

  return { root: String(root.className || root.tagName).slice(0, 40), squeezed, tight, segmented, short, textBtn, badges };
}

// ─────────────────────────────────────────────────────────────
// B 段：要交互才出现的界面。open() 负责把浮层打开，scope 只量浮层内部。
// ─────────────────────────────────────────────────────────────
const SURFACES = [
  {
    label: "命令面板",
    scope: [".cmd-palette"],
    open: async (page) => {
      await page.goto(`${BASE}/`, { waitUntil: "domcontentloaded" });
      await page.waitForTimeout(1200);
      await page.keyboard.press("Control+k");
      await page.waitForSelector(".cmd-palette", { timeout: 8000 });
      await page.waitForTimeout(500);
    },
  },
  {
    label: "通知下拉",
    scope: [".notification-dropdown"],
    open: async (page) => {
      await page.goto(`${BASE}/`, { waitUntil: "domcontentloaded" });
      await page.waitForTimeout(1200);
      await page.locator(".mimo-header__bell").click({ force: true });
      await page.waitForSelector(".notification-dropdown", { timeout: 8000 });
      await page.waitForTimeout(600);
    },
  },
  {
    label: "AI 面板",
    scope: [".ai-chat-panel__body"],
    open: async (page) => {
      await page.goto(`${BASE}/`, { waitUntil: "domcontentloaded" });
      await page.waitForTimeout(1200);
      await page.locator(".ai-chat-panel__trigger").click({ force: true });
      await page.waitForSelector(".ai-chat-panel__body", { timeout: 8000 });
      await page.waitForTimeout(600);
    },
  },
  {
    label: "新建工作项",
    scope: [".el-dropdown-menu"],
    open: async (page) => {
      await page.goto(`${BASE}/projects/1/board`, { waitUntil: "domcontentloaded" });
      await page.waitForTimeout(1800);
      await page.locator(".board__toolbar-actions").getByRole("button", { name: /快捷操作/ }).click();
      // 页面上同时存在好几个 .el-dropdown-menu（别的下拉的隐藏容器，高度 0），
      // 只有点开的那个有高度——按"attached"等会立刻返回，量到的就是隐藏层。
      await page.locator(".el-dropdown-menu:visible").first().waitFor({ timeout: 8000 });
      await page.waitForTimeout(500);
    },
  },
  {
    label: "工作项弹窗",
    scope: [".issue-dialog", ".el-dialog"],
    open: async (page) => {
      await page.goto(`${BASE}/projects/1/board`, { waitUntil: "domcontentloaded" });
      await page.waitForTimeout(1800);
      await page.locator(".issue-card-wrapper").first().click();
      await page.waitForSelector(".el-dialog", { timeout: 10000 });
      await page.waitForTimeout(900);
    },
  },
  {
    // 列设置弹窗（v2.22.16）：新做的界面必须被尺子量到，否则"四项全 0"就不包含它
    label: "列设置弹窗",
    scope: [".column-settings-dialog", ".el-dialog"],
    open: async (page) => {
      await page.goto(`${BASE}/projects/1/board`, { waitUntil: "domcontentloaded" });
      // 先等列真的渲染出来再点（v2.22.19，BUG-191）：原来固定睡 1800ms，
      // 在 2 核 runner 上这一下常常还没渲染完 —— 于是点了个不存在的按钮，
      // 探针把这记成"浮层没量成"，看起来像界面坏了，其实只是页面还没到。
      await page.waitForSelector(".board__column-settings", { timeout: 15000 });
      await page.locator(".board__column-settings").first().click();
      await page.waitForSelector(".el-dialog", { timeout: 10000 });
      await page.waitForTimeout(800);
    },
  },
  {
    label: "任务详情抽屉",
    scope: [".task-drawer"],
    open: async (page) => {
      await page.goto(`${BASE}/`, { waitUntil: "domcontentloaded" });
      // 等实际请求完成再判断空态，避免在工作台还没加载时创建多余的卡。
      const loadFlow = async (button) => {
        const [response] = await Promise.all([
          page.waitForResponse(r => new URL(r.url()).pathname === "/api/workbench/team"),
          button.click(),
        ]);
        if (!response.ok()) throw new Error(`读取全员任务流失败 HTTP ${response.status()}`);
        await response.finished();
        await page.locator(".admin-scope__hint button:not(.is-loading)").waitFor();
      };
      await loadFlow(page.locator(".admin-scope__option").nth(1));
      // v2.22.30（BUG-215 同源）：空库里"没有负责人"的基线卡不会出现在任何成员列，
      // 全员流一张 .flow-task 都没有 → 抽屉打不开、探针把它记成 `浮层没量成`。
      // CI #116 就红在这里（e2e 套件全绿，只剩探针）。规矩是"探针自己造、自己删"。
      if ((await page.locator(".flow-task").count()) === 0 || process.env.PROBE_FORCE_ANCHOR === "1") {
        const seeded = await ensureFlowTask(page);
        if (seeded?.id) {
          seededIssueIds.push(seeded.id);
          console.log(`  全员流没卡，先造一张锚点卡：${seeded.key}（${seeded.owner} 负责，列 ${seeded.column}）—— 量完删掉`);
          // 切回「全员」会复用原来的空列表。通过页面的刷新按钮读取新建任务。
          await loadFlow(page.locator(".admin-scope__hint").getByRole("button", { name: "刷新" }));
        } else {
          console.log(`  ⚠ 锚点卡没造出来：${JSON.stringify(seeded)}`);
        }
      }
      await page.locator(".flow-task").first().click();
      await page.waitForSelector(".task-drawer__title", { timeout: 12000 });
      await page.waitForTimeout(700);
    },
  },
  {
    label: "迭代规划抽屉",
    scope: [".planner"],
    open: async (page) => {
      await page.goto(`${BASE}/projects/1/sprints`, { waitUntil: "domcontentloaded" });
      await page.waitForTimeout(1800);
      await page.locator("button:has-text('AI 规划')").first().click();
      await page.waitForSelector(".planner", { timeout: 12000 });
      await page.waitForTimeout(900);
    },
  },
  {
    label: "日历新建事件",
    scope: [".el-dialog"],
    open: async (page) => {
      await page.goto(`${BASE}/calendar`, { waitUntil: "domcontentloaded" });
      await page.waitForTimeout(1800);
      await page.locator("button:has-text('新建')").first().click();
      await page.waitForSelector(".el-dialog", { timeout: 10000 });
      await page.waitForTimeout(800);
    },
  },
  {
    label: "角色编辑弹窗",
    scope: [".el-dialog"],
    open: async (page) => {
      await page.goto(`${BASE}/admin/roles`, { waitUntil: "domcontentloaded" });
      await page.waitForTimeout(1800);
      await page.locator("button:has-text('新建角色')").first().click();
      await page.waitForSelector(".el-dialog", { timeout: 10000 });
      await page.waitForTimeout(800);
    },
  },
  // 下拉选项与日期面板是 teleport 到 body 的**第二层**浮层（不属于任何 dialog / drawer），
  // v2.22.6 那套 scope 机制刚好能覆盖：各给一条独立 surface，只量它自己。
  {
    label: "下拉选项",
    scope: [".el-select-dropdown"],
    open: async (page) => {
      await page.goto(`${BASE}/projects/1/board`, { waitUntil: "domcontentloaded" });
      await page.waitForTimeout(1800);
      const filters = page.getByRole("button", { name: /^筛选/ }).first();
      if (await filters.getAttribute("aria-expanded") === "false") await filters.click();
      await page.locator(".board__filter-select").first().click();
      await page.locator(".el-select-dropdown:visible").first().waitFor({ timeout: 8000 });
      await page.waitForTimeout(500);
    },
  },
  {
    label: "日期选择面板",
    scope: [".el-picker-panel"],
    open: async (page) => {
      await page.goto(`${BASE}/calendar`, { waitUntil: "domcontentloaded" });
      await page.waitForTimeout(1800);
      await page.locator("button:has-text('新建')").first().click();
      await page.waitForSelector(".el-dialog", { timeout: 10000 });
      await page.waitForTimeout(600);
      await page.locator(".el-dialog .el-date-editor input").first().click();
      await page.locator(".el-picker-panel:visible").first().waitFor({ timeout: 8000 });
      await page.waitForTimeout(500);
    },
  },
];

const browser = await chromium.launch({ headless: true });
const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
await context.addInitScript(() => {
  const done = { status: "done", v: 2, at: new Date().toISOString() };
  localStorage.setItem("mimo_tour_state", JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))));
});
const page = await context.newPage();
page.setDefaultTimeout(25000);

await page.goto(`${BASE}/login`, { waitUntil: "domcontentloaded" });
await page.getByPlaceholder("请输入用户名").fill("admin");
await page.getByPlaceholder("请输入密码").fill("123456");
await page.getByRole("button", { name: /登\s*录/ }).click();
await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 20000 });

const report = [];
const tag = (r) =>
  `溢出控件 ${r.squeezed.length} ｜ 间距<8px ${r.tight.length} ｜ 连体组 ${r.segmented || 0} ｜ 过矮 ${r.short.length} ｜ 文字链 ${r.textBtn?.length || 0} ｜ 徽标异常 ${r.badges.length}`;

// ───── A 段：静态页面 ─────
console.log("=== A 段：静态页面 ===");
for (const [label, url] of PAGES) {
  try {
    await page.goto(`${BASE}${url}`, { waitUntil: "domcontentloaded" });
    await page.waitForTimeout(1400);
    if (SHOT_DIR) await page.screenshot({ path: path.join(SHOT_DIR, `page-${label}.png`), fullPage: false });

    const result = await page.evaluate(measureIn, null);
    report.push({ kind: "page", label, url, ...result });
    console.log(`${label.padEnd(6, "　")} ${tag(result)}`);
  } catch (e) {
    console.log(`${label} 失败：${String(e).slice(0, 120)}`);
    report.push({ kind: "page", label, url, error: String(e).slice(0, 200) });
  }
}

// ───── B 段：浮层 ─────
console.log("\n=== B 段：浮层（要交互才出现） ===");
// 浮层打不开时重试一次（v2.22.19，BUG-191）。
// 为什么：run #88 在 2 核 runner 上把「列设置弹窗」记成 `浮层没量成=1`，而同一次提交在本机与
// run #87 上四项全 0 —— 探针偶尔踩在"页面还没渲染完"的那一下。
// 这**不是放宽红线**：第二次还打不开就照常抛，caller 记 `没量成`、gate 照样红；
// 重试成功也要打 ⚠ WARN 留痕（出现了几次"第二次才成"本身是信号：runner 变慢了/页面变重了）。
const openWithRetry = async (page, s) => {
  try {
    await s.open(page);
  } catch (e) {
    const first = String(e).split("\n")[0].slice(0, 140);
    console.log(`⚠ WARN ${s.label}：第一次没打开（${first}），重载后再试一次`);
    await page.keyboard.press("Escape").catch(() => {});
    await page.waitForTimeout(600);
    await s.open(page);
    console.log(`⚠ WARN ${s.label}：第二次才打开 —— 第一次是慢，不是界面坏了（但要知道它发生过）`);
  }
};

// 自己造的那张锚点卡记在这里，量完统一删（探针不留残渣是硬规矩）
const seededIssueIds = [];

/** 在「全员任务流」里造一张带负责人的卡：优先「进行中」列，指派给别人 */
const ensureFlowTask = async (page) =>
  page.evaluate(async () => {
    const token = localStorage.getItem("token");
    const j = async (p) => {
      const r = await fetch(`/api${p}`, { headers: { Authorization: `Bearer ${token}` } });
      return (await r.json().catch(() => ({})))?.data;
    };
    const projects = await j("/projects/my");
    const project = Array.isArray(projects) ? projects[0] : null;
    if (!project) return { error: "这个账号没有项目" };
    const board = await j(`/board/${project.id}`);
    const cols = board?.columns || [];
    const col = cols.find((c) => !c.isTerminal && c.name.includes("进行中")) || cols.find((c) => !c.isTerminal) || cols[0];
    const team = await j("/workbench/team");
    const members = team?.members || [];
    const owner = members.find((m) => m.username !== "admin") || members[0];
    if (!col || !owner) return { error: `列=${cols.length} 成员=${members.length}` };
    const res = await fetch("/api/issues", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
      body: JSON.stringify({
        projectId: project.id,
        title: `探针锚点 ${Date.now().toString().slice(-5)}`,
        type: "TASK",
        priority: "MEDIUM",
        assigneeId: owner.userId,
        columnId: col.id,
        status: col.name.includes("进行中") ? "IN_PROGRESS" : "TODO",
      }),
    });
    const created = (await res.json().catch(() => ({})))?.data;
    return { id: created?.id, key: created?.issueKey, owner: owner.username, column: col.name };
  });

for (const s of SURFACES) {
  try {
    await openWithRetry(page, s);
    if (SHOT_DIR) await page.screenshot({ path: path.join(SHOT_DIR, `ui-${s.label}.png`), fullPage: false });

    const result = await page.evaluate(measureIn, s.scope);
    if (result.missing) {
      console.log(`${s.label.padEnd(7, "　")} 没找到浮层容器：${result.missing}`);
      report.push({ kind: "surface", label: s.label, error: `容器缺失 ${result.missing}` });
    } else {
      report.push({ kind: "surface", label: s.label, ...result });
      console.log(`${s.label.padEnd(7, "　")} ${tag(result)}`);
    }
    await page.keyboard.press("Escape").catch(() => {});
    await page.waitForTimeout(300);
  } catch (e) {
    console.log(`${s.label} 失败：${String(e).slice(0, 120)}`);
    report.push({ kind: "surface", label: s.label, error: String(e).slice(0, 200) });
  }
}

// 删掉自己造的锚点卡（量完就没用了）
for (const id of seededIssueIds) {
  const code = await page
    .evaluate(async (issueId) => {
      const token = localStorage.getItem("token");
      const r = await fetch(`/api/issues/${issueId}`, {
        method: "DELETE",
        headers: { Authorization: `Bearer ${token}` },
      });
      return (await r.json().catch(() => ({})))?.code;
    }, id)
    .catch(() => "evaluate 失败");
  console.log(`  收尾删掉探针自造的锚点卡 ${id}（code=${code}）`);
}

const sumOf = (list, key) => list.reduce((n, r) => n + (Array.isArray(r[key]) ? r[key].length : r[key] || 0), 0);

for (const [name, list] of [
  ["静态页面", report.filter((r) => r.kind === "page")],
  ["浮层界面", report.filter((r) => r.kind === "surface")],
]) {
  console.log(
    `${name}合计：溢出 ${sumOf(list, "squeezed")} ｜ 间距<8px ${sumOf(list, "tight")}（连体组 ${sumOf(list, "segmented")}）｜ 过矮 ${sumOf(list, "short")}（文字链 ${sumOf(list, "textBtn")}）｜ 徽标异常 ${sumOf(list, "badges")}`
  );
}
const errs = report.filter((r) => r.error);
if (errs.length) console.log(`\n没能量成的：${errs.map((e) => `${e.label}(${e.error.slice(0, 40)})`).join("、")}`);

// 明细（每类最多 10 条，够定位就行）
const dump = (key, fmt) => {
  const all = report.flatMap((r) => (r[key] || []).map((x) => ({ at: r.label, kind: r.kind === "surface" ? "浮层" : "页面", ...x })));
  if (!all.length) return;
  console.log(`\n--- ${key} 明细（前 ${Math.min(10, all.length)}/${all.length}）---`);
  for (const x of all.slice(0, 10)) console.log(`  [${x.kind}] ${x.at}｜${fmt(x)}`);
};
dump("squeezed", (x) => `${x.el} 超出 ${x.cut}px`);
dump("tight", (x) => `${x.a} ↔ ${x.b} 间距 ${x.gap}px`);
dump("short", (x) => `${x.el} 高 ${x.h}px`);
dump("badges", (x) => `${x.el} 高 ${x.h}px（行高 ${x.lh}）${x.clipped ? " 被截" : ""}${x.wrapped ? " 折行" : ""}${x.overlap ? " 图标压字" : ""}${x.cramped ? " 太扁" : ""}`);

await browser.close();

// ─────────────────────────────────────────────────────────────
// --gate：把数字当红线（CI 用）。默认不加 = 只出数字、永远 exit 0。
//
// 为什么默认不开：这台机器的问题是"读不到结果就以为绿了"，反过来"每次都拦"也会让红线变成噪音。
// 所以只有明确写了 --gate 才按四项判红，判据和上面打印的合格线一致（全 0）。
// 有一个例外：**浮层没能打开**（选择器变了、页面改版）也算红——那是探针瞎了，
// 瞎了的探针比红了的探针更危险。
// ─────────────────────────────────────────────────────────────
const GATE = flags.includes("--gate");
if (GATE) {
  const fails = [];
  for (const key of ["squeezed", "tight", "short", "badges"]) {
    const total = sumOf(report, key);
    if (total > 0) fails.push(`${key}=${total}`);
  }
  // v2.22.30：只写浮层名字等于没说 —— run #116 的注解里就只剩 `浮层没量成=1（任务详情抽屉）`，
  // 还得再翻一遍日志才知道是"没卡可点"还是"页面没渲染"。原因一起写进失败行。
  if (errs.length)
    fails.push(
      `浮层没量成=${errs.length}（${errs.map((e) => `${e.label}: ${String(e.error).slice(0, 60)}`).join(" / ")}）`,
    );
  if (fails.length) {
    console.log(`\n[GATE] 失败：${fails.join("，")}`);
    console.log("::error::控件探针未通过：" + fails.join("，"));
    process.exit(1);
  }
  console.log("\n[GATE] 通过：四项全 0，浮层全部量到");
}
