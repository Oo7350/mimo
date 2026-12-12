/**
 * 预热前端编译（v2.22.11，BUG-168）。
 *
 * 为什么需要它：CI 里只 `curl /src/main.ts` —— 那只编译了**入口**。Vite 是**按路由按需编译**的，
 * 一个懒加载页面（看板、设计器、分析）第一次被访问时才把它那一整片依赖图编出来。
 * 在 2 核共享 runner 上，这一下可能要十几秒；而用例里"等看板列出现"给的是 20 秒固定预算，
 * 于是**同一份代码在同一台 runner 上时红时绿**（run #50 的 `责任人拦住非责任人`、
 * run #57 的 `越界拖拽被拦`，注解里都只有一句 `locator.waitFor: Timeout 20000ms exceeded.`）。
 *
 * 这个脚本干的事：登录一次，然后按用例真的会去的路由逐个访问一遍，把编译在"跑用例之前"做完，
 * 并把每个页面的首帧耗时打出来（这样下次真慢了，日志里有数字，而不是"感觉慢"）。
 *
 * 跑法：node e2e/warm-frontend.mjs [BASE] [PROJECT_ID]
 * 它**不作为门槛**：任何一步失败只打印警告，不 exit 非 0——预热失败不该让整轮变红，
 * 真正该红的事由用例去红。
 */
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const requirePlaywright = () => {
  const mod = process.env.PLAYWRIGHT_MODULE || "playwright";
  return require(mod);
};

const BASE = process.argv[2] || "http://localhost:5173";
const PROJECT_ID = process.argv[3] || "1";
const ADMIN = { username: "admin", password: "123456" };

/** 用例真的会去的地方（run-all 的 15 套串起来覆盖的页面），顺序按"最贵的最先" */
const ROUTES = [
  `/projects/${PROJECT_ID}/board`,
  `/projects/${PROJECT_ID}/workflow`,
  `/projects/${PROJECT_ID}/analytics`,
  `/projects/${PROJECT_ID}/sprints`,
  `/projects/${PROJECT_ID}`,
  `/workbench`,
  `/teams`,
  `/projects`,
  `/calendar`,
  `/admin/roles`,
];

async function main() {
  const { chromium } = requirePlaywright();
  const browser = await chromium.launch();
  const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
  // 新手引导的遮罩会吃掉点击，用例里都关掉，这里也一样
  await context.addInitScript(() => {
    try {
      const done = { status: "done", v: 2, at: new Date().toISOString() };
      localStorage.setItem(
        "mimo_tour_state",
        JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }])))
      );
    } catch {
      /* 忽略 */
    }
  });
  const page = await context.newPage();

  const started = Date.now();
  await page.goto(`${BASE}/login`, { waitUntil: "domcontentloaded", timeout: 120000 });
  // 选择器跟其它用例保持一致（`main-chain.mjs` 用的就是这两个 placeholder）
  await page.getByPlaceholder("请输入用户名").fill(ADMIN.username, { timeout: 60000 });
  await page.getByPlaceholder("请输入密码").fill(ADMIN.password, { timeout: 60000 });
  await page.locator(".auth-form__submit").click();
  await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 60000 });
  console.log(`登录 + 入口编译：${Date.now() - started}ms`);

  let total = 0;
  for (const route of ROUTES) {
    const t0 = Date.now();
    try {
      await page.goto(`${BASE}${route}`, { waitUntil: "domcontentloaded", timeout: 60000 });
      // 编译完成的标志：有可见内容（`#app` 里有子节点），比 networkidle 稳
      await page
        .waitForFunction(() => (document.querySelector("#app")?.childElementCount || 0) > 0, {
          timeout: 60000,
        })
        .catch(() => {});
      const ms = Date.now() - t0;
      total += ms;
      console.log(`预热 ${route}：${ms}ms`);
    } catch (e) {
      console.log(`预热 ${route}：失败（忽略）—— ${String(e).split("\n")[0].slice(0, 120)}`);
    }
  }
  console.log(`预热完成：${ROUTES.length} 个路由，合计 ${total}ms`);
  await browser.close();
}

main().catch((e) => {
  console.log(`预热脚本自身失败（忽略，不影响门槛）：${String(e).split("\n")[0].slice(0, 160)}`);
  process.exit(0);
});
