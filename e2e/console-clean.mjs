/**
 * 控制台噪声探针（v2.22.30，BUG-208）。
 *
 * 起因：这几天走主流程时注意到**每一个页面**控制台里都有这么一条：
 *
 *   [Violation] Permissions policy violation: unload is not allowed in this document.
 *
 * 一个每个页面都报的错误，用户不会去读，但它一直在那儿 —— 真出问题时也分不清哪条是新的。
 * 顺着 `addInitScript` 包了一层 `window.addEventListener` 才定位到来源：
 * `sockjs-client/lib/utils/event.js` 里的 `attachEvent("unload")`（WebSocket 掉线重连那套），
 * 加上 `vue-router` 的 `useHistoryListeners` 注册 `pagehide`。跟业务代码一行关系都没有。
 *
 * 这个探针做两件事：
 *   1. 量：逐页收集控制台里所有 error/warning 与未捕获异常，把 unload 违规的条数钉住；
 *   2. 守：未捕获异常（pageerror）必须是 0 —— 那是真的坏，不是噪声。
 *
 * 判据（红了就是红了）：unload 违规 0 条 + 未捕获异常 0 条。
 * 做法是给前端显式 opt-in（`Permissions-Policy: unload=(self)`，dev 在 vite.config.ts，
 * 生产在 nginx.conf）—— 代价与理由写在这两个配置文件里，不藏在这里。
 *
 * 跑法：node e2e/console-clean.mjs http://localhost:5173
 */
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || "playwright");

const BASE = process.argv[2] || "http://localhost:5173";
const ACCOUNT = { username: "admin", password: "123456" };

const UNLOAD = /unload is not allowed|Permissions policy violation/i;

const results = [];
function record(name, ok, detail = "") {
  results.push({ name, ok });
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? " — " + detail : ""}`);
}

const pages = [
  { label: "登录页", path: "/login", needLogin: false },
  { label: "工作台", path: "/", wait: ".dashboard, .workbench, .page-header" },
  { label: "看板", path: "/projects/1/board", wait: '[data-test="columns-sortable"]' },
  { label: "任务列表", path: "/projects/1/issues", wait: ".el-table, .issue-list, .page-header" },
  { label: "审批管理", path: "/admin/approvals", wait: ".approval-page" },
];

const browser = await chromium.launch({ headless: true });
try {
  const context = await browser.newContext({ viewport: { width: 1280, height: 900 } });
  const page = await context.newPage();
  page.setDefaultTimeout(30000);

  /** 每一页的"脏东西"，收尾统一打印（红了要能一眼看出是哪条、来自哪一页） */
  const noise = [];
  let current = "启动";
  page.on("console", (msg) => {
    const text = msg.text();
    if (msg.type() === "error" || msg.type() === "warning" || UNLOAD.test(text)) {
      noise.push({ page: current, kind: `console.${msg.type()}`, text });
    }
  });
  page.on("pageerror", (err) => {
    noise.push({ page: current, kind: "pageerror", text: String(err?.message || err) });
  });

  // 先量登录页（还没登录时的控制台）
  current = "登录页";
  await page.goto(`${BASE}/login`, { waitUntil: "domcontentloaded" });
  await page.waitForTimeout(1200);

  await page.getByPlaceholder("请输入用户名").fill(ACCOUNT.username);
  await page.getByPlaceholder("请输入密码").fill(ACCOUNT.password);
  await page.getByRole("button", { name: /登\s*录/ }).click();
  await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 30000 });

  // 关掉引导（driver.js 会在每页首次进入时弹，遮罩不影响这里，但会多出 console 噪声）
  for (let i = 0; i < 40; i++) {
    const shown = await page.locator(".driver-overlay, .driver-popover").count();
    if (shown) {
      const skip = page.getByText("跳过引导").first();
      if (await skip.count()) await skip.click({ force: true }).catch(() => {});
      await page.evaluate(() => {
        document.querySelectorAll(".driver-overlay, .driver-popover").forEach((el) => el.remove());
        document.body.classList.remove("driver-active", "driver-fade");
      });
      continue;
    }
    break;
  }

  for (const p of pages) {
    if (!p.needLogin === false) {
      // 登录页已经在最前面量过；这里只走需要登录的页面
    }
    if (p.path === "/login") continue;
    current = p.label;
    await page.goto(`${BASE}${p.path}`, { waitUntil: "domcontentloaded" });
    if (p.wait) await page.waitForSelector(p.wait, { timeout: 20000 }).catch(() => {});
    await page.waitForTimeout(1500);
  }

  // 再回登录页量一次（前端路由已启动，sockjs/vue-router 都已挂上）
  current = "登录页（退出后）";
  await page.evaluate(() => {
    localStorage.clear();
    sessionStorage.clear();
  }).catch(() => {});
  await page.goto(`${BASE}/login`, { waitUntil: "domcontentloaded" });
  await page.waitForTimeout(1200);

  const unload = noise.filter((n) => UNLOAD.test(n.text));
  const pageErrors = noise.filter((n) => n.kind === "pageerror");
  const others = noise.filter((n) => !UNLOAD.test(n.text) && n.kind !== "pageerror");

  record(
    "控制台没有「unload 权限策略违规」（该条以前每个页面都报）",
    unload.length === 0,
    unload.length ? `${unload.length} 条，例如：${unload[0].page}｜${unload[0].text.slice(0, 90)}` : "0 条"
  );
  record(
    "控制台没有未捕获异常（pageerror）",
    pageErrors.length === 0,
    pageErrors.length ? `${pageErrors.length} 条，例如：${pageErrors[0].text.slice(0, 120)}` : "0 条"
  );

  // 其它 error/warning 不判红（第三方组件自己的告警天天变），但要打出来 —— 免得"看不见"当成"没有"
  if (others.length) {
    console.log(`\n其它控制台告警 ${others.length} 条（不判红，留底备查）：`);
    for (const o of others.slice(0, 12)) console.log(`  [${o.kind}] ${o.page}｜${o.text.replace(/\s+/g, " ").slice(0, 140)}`);
    if (others.length > 12) console.log(`  …还有 ${others.length - 12} 条`);
  } else {
    console.log("\n其它控制台告警：0 条");
  }

  const failed = results.filter((r) => !r.ok);
  console.log(`\n=== ${results.length - failed.length}/${results.length} 通过 ===`);
  if (failed.length) {
    console.log("::error::控制台探针未通过：" + failed.map((f) => f.name).join("、"));
    process.exitCode = 1;
  }
} finally {
  await browser.close();
}
