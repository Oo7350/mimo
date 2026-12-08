/**
 * 触屏拖动列顺序的探针（v2.22.21）
 *
 * 欠账出处：v2.22.19 收尾时写的是「**触屏长按拖动仍没量过**，先记着」——
 * 列顺序那一套用例（`board-column-order.mjs`）全程用鼠标 `dragTo`，触屏一次没碰过。
 * 于是"手机上到底能不能拖动列"一直是推理，不是事实。
 *
 * 这个探针只做一件事：**用真的触摸事件**（CDP `Input.dispatchTouchEvent`，
 * 不是鼠标事件伪装）去拖列头，然后以库为准看顺序变没变。
 *
 * 判据（红了就是红了，不放宽）：
 *   1. 触屏上下文里能打开看板并拿到列（前提）；
 *   2. 长按列头之后横向拖动 → **界面顺序变了**；
 *   3. **库里的 `sort_order` 也跟着变了**（以库为准，不是只改了内存）；
 *   4. 收尾：不管前面红没红，都把原顺序写回去，并断言恢复成功。
 *
 * 为什么用 CDP 而不是 `page.touchscreen.tap`：Playwright 的 touchscreen 只有 tap，
 * 手势要自己发 touchStart/touchMove/touchEnd，否则测的还是鼠标路径。
 *
 * 跑法：node e2e/probe-touch-drag.mjs http://localhost:5173
 */
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || "playwright");

const BASE = process.argv[2] || "http://localhost:5173";
const API = process.env.MIMO_API || "http://localhost:8080/api";
const ACCOUNT = { username: "admin", password: "123456" };
const PROJECT_ID = 1;

const results = [];
function record(name, ok, detail = "") {
  results.push({ name, ok });
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? " — " + detail : ""}`);
}

async function api(method, path, body, token) {
  const res = await fetch(`${API}${path}`, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  return res.json().catch(() => null);
}

async function loginToken() {
  const json = await api("POST", "/auth/login", ACCOUNT);
  if (!json?.data?.token) throw new Error("登录失败: " + JSON.stringify(json).slice(0, 160));
  return json.data.token;
}


/**
 * 关掉新手引导（driver.js）。**这一步是探针自己踩过的坑**：第一版没关，
 * 于是 body 上有 driver-active（全站 pointer-events: none）+ .driver-overlay 盖着，
 * 我发的触摸事件一个都没到页面上（容器上的 touchstart/touchmove 计数全是 0），
 * 却被读成触屏拖不动列——差一点就把尺子的毛病当成产品缺陷写进 bug-log。
 * 只删 DOM 不清 body 的类不行，那样后面的点击也会被吞。
 */
async function killTour(page, { timeout = 8000 } = {}) {
  const deadline = Date.now() + timeout;
  let goneSince = 0;
  while (Date.now() < deadline) {
    const shown = await page.locator(".driver-overlay, .driver-popover").count();
    if (!shown) {
      if (!goneSince) goneSince = Date.now();
      if (Date.now() - goneSince >= 600) return true;
    } else {
      goneSince = 0;
      const skip = page.getByText("跳过引导").first();
      if (await skip.count()) await skip.click({ force: true }).catch(() => {});
      await page.evaluate(() => {
        document.querySelectorAll(".driver-overlay, .driver-popover").forEach((el) => el.remove());
        document.body.classList.remove("driver-active", "driver-fade");
      });
    }
    await page.waitForTimeout(200);
  }
  return false;
}

const token = await loginToken();
const columnsNow = async () => (await api("GET", `/board/${PROJECT_ID}`, null, token))?.data?.columns || [];
const originalOrder = (await columnsNow()).map((c) => c.id);

let restored = false;
const browser = await chromium.launch({ headless: true });
try {
  // hasTouch：让页面进入"有触摸屏"的状态（SortableJS 会按触摸设备走 fallback 手势）
  const context = await browser.newContext({
    viewport: { width: 1280, height: 900 },
    hasTouch: true,
    isMobile: false,
  });
  const page = await context.newPage();
  page.setDefaultTimeout(30000);

  await page.goto(`${BASE}/login`, { waitUntil: "domcontentloaded" });
  await page.getByPlaceholder("请输入用户名").fill(ACCOUNT.username);
  await page.getByPlaceholder("请输入密码").fill(ACCOUNT.password);
  await page.getByRole("button", { name: /登\s*录/ }).click();
  await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 30000 });

  await page.goto(`${BASE}/projects/${PROJECT_ID}/board`, { waitUntil: "domcontentloaded" });
  const COLUMN = '[data-test="columns-sortable"] .board__column';
  await page.waitForSelector(COLUMN, { timeout: 25000 });
  // 引导不关掉，触摸事件会被遮罩吃掉（见 killTour 的注释）
  await killTour(page);
  await page.waitForTimeout(600);
  const tourGone = await page.locator(".driver-overlay, .driver-popover").count();
  record("探针前提：新手引导已关掉（否则手势会被遮罩吃掉）", tourGone === 0, `遮罩残留 ${tourGone}`);

  const uiOrder = () =>
    page.$$eval(`${COLUMN} .board__column-name`, (els) => els.map((e) => (e.textContent || "").trim()));

  const before = await uiOrder();
  record("触屏上下文能打开看板（列 = " + before.length + "）", before.length >= 2, before.join(" | "));

  // ---- 真的用触摸事件拖第一列到第二列右侧 ----
  const box0 = await page.locator(COLUMN).nth(0).locator(".board__column-header").first().boundingBox();
  const box1 = await page.locator(COLUMN).nth(1).locator(".board__column-header").first().boundingBox();
  const client = await context.newCDPSession(page);
  const from = { x: Math.round(box0.x + box0.width / 2), y: Math.round(box0.y + box0.height / 2) };
  const to = { x: Math.round(box1.x + box1.width / 2 + 40), y: from.y };

  await client.send("Input.dispatchTouchEvent", { type: "touchStart", touchPoints: [from] });
  await page.waitForTimeout(200); // 长按（SortableJS 的 delay 语义）
  for (let i = 1; i <= 12; i++) {
    const x = Math.round(from.x + ((to.x - from.x) * i) / 12);
    const y = Math.round(from.y + ((to.y - from.y) * i) / 12);
    await client.send("Input.dispatchTouchEvent", { type: "touchMove", touchPoints: [{ x, y }] });
    await page.waitForTimeout(30);
  }
  await client.send("Input.dispatchTouchEvent", { type: "touchEnd", touchPoints: [] });
  await page.waitForTimeout(1200);

  const after = await uiOrder();
  const movedOnScreen = JSON.stringify(before) !== JSON.stringify(after);
  record("长按列头 + 触摸拖动 → 界面顺序变了", movedOnScreen, `${before.join(" | ")}  →  ${after.join(" | ")}`);

  const afterDb = await columnsNow();
  const dbOrder = afterDb.map((c) => c.name);
  record(
    "库里的 sort_order 也跟着变了（以库为准）",
    JSON.stringify(dbOrder) !== JSON.stringify(originalOrder.map((id) => afterDb.find((c) => c.id === id)?.name) || []),
    `库=${dbOrder.join(" | ")}`
  );

  // 收尾：写回原顺序
  const restore = await api("PUT", "/board/column/sort", { columnIds: originalOrder }, token);
  restored = restore?.code === 200;
  const finalOrder = (await columnsNow()).map((c) => c.id);
  record("收尾：原顺序已写回", restored && JSON.stringify(finalOrder) === JSON.stringify(originalOrder), finalOrder.join(","));

  await context.close();
} finally {
  await browser.close();
  if (!restored) {
    const r = await api("PUT", "/board/column/sort", { columnIds: originalOrder }, token).catch(() => null);
    console.log(`（兜底写回列顺序：${r?.code === 200 ? "成功" : "失败"}）`);
  }
}

const failed = results.filter((r) => !r.ok);
console.log(`\n=== ${results.length - failed.length}/${results.length} 通过 ===`);
if (failed.length) process.exitCode = 1;
