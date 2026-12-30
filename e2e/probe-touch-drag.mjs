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
/** 卡片段自己建的卡，收尾必须删掉（探针不许在演示库里留数据） */
let probeCardId = null;
let probeBugId = null;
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

  // ==================== 移动视口：横划该滚动，不该换列（v2.22.22） ====================
  // 看板 `.board__columns` 是 overflow-x: auto（手机上一屏放不下 3 列）。
  // 列把手就是整个列头，而 SortableJS 默认没有 delay/touchStartThreshold：
  // 手指按在列头上一横划，到底算"滚动看看板"还是"换列顺序"？**没量过就是不知道。**
  // 视口用 820：**刻意不用 isMobile: true** —— 本页没有 viewport meta，
  // 开 isMobile 会把布局视口按 980 缩放，量出来的坐标和真实手感都不一样；
  // 390 又太窄（左侧栏固定 262px，看板只剩 120px，连列头中心都落在视口外，
  // 触摸事件会被当成视口外事件直接丢掉——第一版就是这样量出"什么都没发生"的）。
  // 820 = 触摸设备 + 桌面布局的诚实取值：看板真的需要横向滚动，列头也在视口里。
  const mobile = await browser.newContext({
    viewport: { width: 820, height: 1000 },
    hasTouch: true,
    isMobile: false,
  });
  const mobilePage = await mobile.newPage();
  mobilePage.setDefaultTimeout(30000);
  await mobilePage.goto(`${BASE}/login`, { waitUntil: "domcontentloaded" });
  await mobilePage.getByPlaceholder("请输入用户名").fill(ACCOUNT.username);
  await mobilePage.getByPlaceholder("请输入密码").fill(ACCOUNT.password);
  await mobilePage.getByRole("button", { name: /登\s*录/ }).click();
  await mobilePage.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 30000 });
  await mobilePage.goto(`${BASE}/projects/${PROJECT_ID}/board`, { waitUntil: "domcontentloaded" });
  await mobilePage.waitForSelector(COLUMN, { timeout: 25000 });
  await killTour(mobilePage);
  await mobilePage.waitForTimeout(600);

  const mOrder = () =>
    mobilePage.$$eval(`${COLUMN} .board__column-name`, (els) => els.map((e) => (e.textContent || "").trim()));
  const scrollLeft = () => mobilePage.$eval('[data-test="columns-sortable"]', (el) => el.scrollLeft);
  const mobileClient = await mobile.newCDPSession(mobilePage);

  const mBefore = await mOrder();
  const canScroll = await mobilePage.$eval(
    '[data-test="columns-sortable"]',
    (el) => el.scrollWidth > el.clientWidth + 20
  );
  record(
    "移动视口：看板真的需要横向滚动（否则这条量不出东西）",
    canScroll,
    `列=${mBefore.join(" | ")}，可横向滚动=${canScroll}`
  );

  // 手指按在**列头**上，快速横划 220px —— 这是用户"想看右边那一列"的常见动作
  // 先再确认一次引导没回来：820 视口首帧更慢，引导会在数据回来之后才长出来
  // （BUG-185 那件事），遮罩一盖上，触摸事件就一个都到不了页面。
  await killTour(mobilePage);
  await mobilePage.waitForTimeout(400);
  const mobileTour = await mobilePage.locator(".driver-overlay, .driver-popover").count();
  record("移动视口：引导已关掉（遮罩会把触摸吃掉）", mobileTour === 0, `遮罩残留 ${mobileTour}`);
  const hBox = await mobilePage.locator(COLUMN).nth(0).locator(".board__column-header").first().boundingBox();
  const sBefore = await scrollLeft();
  const sx = Math.round(hBox.x + hBox.width / 2);
  const sy = Math.round(hBox.y + hBox.height / 2);
  await mobileClient.send("Input.dispatchTouchEvent", { type: "touchStart", touchPoints: [{ x: sx, y: sy }] });
  for (let i = 1; i <= 10; i++) {
    await mobileClient.send("Input.dispatchTouchEvent", {
      type: "touchMove",
      touchPoints: [{ x: Math.round(sx - (220 * i) / 10), y: sy }],
    });
    await mobilePage.waitForTimeout(16);
  }
  await mobileClient.send("Input.dispatchTouchEvent", { type: "touchEnd", touchPoints: [] });
  await mobilePage.waitForTimeout(900);

  const sAfter = await scrollLeft();
  const mAfterSwipe = await mOrder();
  record(
    "移动视口：横划列头 → 看板滚动了（scrollLeft 变大）",
    sAfter > sBefore + 40,
    `scrollLeft ${sBefore} → ${sAfter}`
  );
  record(
    "移动视口：横划没有把列顺序改掉（滚动 ≠ 换列）",
    JSON.stringify(mAfterSwipe) === JSON.stringify(mBefore),
    `${mBefore.join(" | ")}  →  ${mAfterSwipe.join(" | ")}`
  );

  // 反过来也要成立：**长按**再拖，仍然能换列（别为了滚动把手势拖死）
  await killTour(mobilePage);
  await mobilePage.waitForTimeout(300);
  await mobilePage.$eval('[data-test="columns-sortable"]', (el) => {
    el.scrollLeft = 0;
  });
  await mobilePage.waitForTimeout(300);
  const h0 = await mobilePage.locator(COLUMN).nth(0).locator(".board__column-header").first().boundingBox();
  const h1 = await mobilePage.locator(COLUMN).nth(1).locator(".board__column-header").first().boundingBox();
  const holdX = Math.round(h0.x + h0.width / 2);
  const holdY = Math.round(h0.y + h0.height / 2);
  await mobileClient.send("Input.dispatchTouchEvent", { type: "touchStart", touchPoints: [{ x: holdX, y: holdY }] });
  await mobilePage.waitForTimeout(300); // 长按（比 delay 长，确认"按住不放"能进拖拽）
  for (let i = 1; i <= 10; i++) {
    await mobileClient.send("Input.dispatchTouchEvent", {
      type: "touchMove",
      touchPoints: [{ x: Math.round(holdX + ((h1.x + h1.width / 2 + 60 - holdX) * i) / 10), y: holdY }],
    });
    await mobilePage.waitForTimeout(30);
  }
  await mobileClient.send("Input.dispatchTouchEvent", { type: "touchEnd", touchPoints: [] });
  await mobilePage.waitForTimeout(1200);
  const mAfterHold = await mOrder();
  record(
    "移动视口：长按 300ms 再拖 → 仍然能换列",
    JSON.stringify(mAfterHold) !== JSON.stringify(mBefore),
    `${mBefore.join(" | ")}  →  ${mAfterHold.join(" | ")}`
  );

  // 卡片段之前先把列顺序写回去：上面那条"长按换列"把待办挪到了第二位，
  // 卡片段要是沿用这个顺序去点 nth(1)，目标列就是卡片自己所在的列（第一版就这么红的）。
  const restoreBeforeCards = await api("PUT", "/board/column/sort", { columnIds: originalOrder }, token);
  const orderBeforeCards = (await columnsNow()).map((c) => c.id);
  record(
    "卡片段之前：列顺序已写回原样",
    restoreBeforeCards?.code === 200 && JSON.stringify(orderBeforeCards) === JSON.stringify(originalOrder),
    orderBeforeCards.join(",")
  );

  // ==================== 卡片上的手势（v2.22.24 / BUG-197） ====================
  // 卡片本身也是拖拽把手，而页面/列体是能上下滚的。轻扫一下到底是"翻卡"还是"把卡挪走"？
  // 这条是回归断言：修之前轻扫 180px 会把第 1 张卡静默挪到最后一张（而且落了库）。
  const CARD_TITLE = `探针触屏卡-${Date.now().toString().slice(-6)}`;
  const createdCard = await api(
    "POST",
    "/issues",
    {
      projectId: PROJECT_ID,
      type: "TASK",
      title: CARD_TITLE,
      status: "TODO",
      columnId: originalOrder[0],
      priority: "LOW",
    },
    token
  );
  probeCardId = createdCard?.data?.id || null;
  record("卡片段前提：探针建了一张卡（收尾会删）", Boolean(probeCardId), `卡 id=${probeCardId}`);

  if (probeCardId) {
    await mobilePage.reload({ waitUntil: "domcontentloaded" });
    await mobilePage.waitForSelector(COLUMN, { timeout: 25000 });
    await killTour(mobilePage);
    await mobilePage.waitForTimeout(700);

    const cardSel = `${COLUMN} .issue-card-wrapper:has-text("${CARD_TITLE}")`;
    const cardTitles = () =>
      mobilePage.$$eval(`${COLUMN} .issue-card-wrapper`, (els) =>
        els.map((e) => (e.textContent || "").trim().slice(0, 14))
      );
    const columnOfCard = async () => {
      const b = await api("GET", `/issues/${probeCardId}`, null, token);
      return b?.data?.columnId ?? null;
    };

    // ① 轻扫（不按住）→ 不该被拖走
    const cardBox = await mobilePage.locator(cardSel).first().boundingBox();
    if (!cardBox) {
      record("卡片段：能在看板上找到刚建的卡", false, "找不到卡片");
    } else {
      const orderBefore = await cardTitles();
      const cx = Math.round(cardBox.x + cardBox.width / 2);
      const cy = Math.round(cardBox.y + cardBox.height / 2);
      await mobileClient.send("Input.dispatchTouchEvent", { type: "touchStart", touchPoints: [{ x: cx, y: cy }] });
      for (let i = 1; i <= 10; i++) {
        await mobileClient.send("Input.dispatchTouchEvent", {
          type: "touchMove",
          touchPoints: [{ x: cx, y: Math.round(cy + (180 * i) / 10) }],
        });
        await mobilePage.waitForTimeout(16);
      }
      await mobileClient.send("Input.dispatchTouchEvent", { type: "touchEnd", touchPoints: [] });
      await mobilePage.waitForTimeout(900);
      const orderAfter = await cardTitles();
      const colAfter = await columnOfCard();
      record(
        "移动视口：轻扫卡片（不按住）→ 卡片没被拖走、顺序没变",
        JSON.stringify(orderBefore) === JSON.stringify(orderAfter) && colAfter === originalOrder[0],
        `顺序变了=${JSON.stringify(orderBefore) !== JSON.stringify(orderAfter)}，卡还在列 ${colAfter}`
      );

      // ② 长按 300ms 再拖到"右边那一列" → 仍然能换列（别为了滚动把手势拖死）
      // 目标列按**渲染位置**取：卡片所在列的下一列（最后一列就取左边那列），
      // 别写死 nth(1)——列顺序会被上面的用例改过（第一版就是这么误判成红的）。
      await mobilePage.$eval('[data-test="columns-sortable"]', (el) => {
        el.scrollLeft = 0;
      });
      await mobilePage.waitForTimeout(200);
      const renderedNames = await mobilePage.$$eval(`${COLUMN} .board__column-name`, (els) =>
        els.map((e) => (e.textContent || "").trim())
      );
      const cardColIdx = await mobilePage.$$eval(
        COLUMN,
        (els, title) => els.findIndex((e) => (e.textContent || "").includes(title)),
        CARD_TITLE
      );
      const targetIdx = cardColIdx >= 0 && cardColIdx + 1 < renderedNames.length ? cardColIdx + 1 : Math.max(0, cardColIdx - 1);
      const boardNow = await api("GET", `/board/${PROJECT_ID}`, null, token);
      const expectTargetId =
        (boardNow?.data?.columns || []).find((c) => c.name === renderedNames[targetIdx])?.id ?? null;
      record(
        "卡片段：找到了卡片所在列与右边那一列",
        cardColIdx >= 0 && expectTargetId != null,
        `卡片在第 ${cardColIdx + 1} 列（${renderedNames[cardColIdx]}），目标第 ${targetIdx + 1} 列（${renderedNames[targetIdx]}，id=${expectTargetId}）`
      );
      const box2 = await mobilePage.locator(cardSel).first().boundingBox();
      // 落点取目标列的**列表本体**（v2.22.29，BUG-204）：整列里只有列表能收 drop，
      // 拿整列的 box 去算落点会落到列表外面（尤其空列），拖了等于白拖。
      const target = await mobilePage.locator(COLUMN).nth(targetIdx).locator(".board__column-body").first().boundingBox();
      const targetLane = await mobilePage.locator(COLUMN).nth(targetIdx).boundingBox();
      record(
        "移动视口：目标列的投放区（列表）覆盖了整列的大部分",
        target != null && target.height >= 100,
        `列表 ${target ? Math.round(target.height) : "?"}px / 整列 ${Math.round(targetLane.height)}px`
      );
      // 高度恰好 120px 时，y + 120 已在列表外。短列表取中点，长列表保留原来的可见落点。
      const dropY = target.y + Math.min(120, target.height / 2);
      const hx = Math.round(box2.x + box2.width / 2);
      const hy = Math.round(box2.y + box2.height / 2);
      await mobileClient.send("Input.dispatchTouchEvent", { type: "touchStart", touchPoints: [{ x: hx, y: hy }] });
      await mobilePage.waitForTimeout(300); // 比 delay(120) 长：确认"按住不放"能进拖拽
      for (let i = 1; i <= 12; i++) {
        await mobileClient.send("Input.dispatchTouchEvent", {
          type: "touchMove",
          touchPoints: [
            {
              x: Math.round(hx + ((target.x + target.width / 2 - hx) * i) / 12),
              y: Math.round(hy + ((dropY - hy) * i) / 12),
            },
          ],
        });
        await mobilePage.waitForTimeout(30);
      }
      await mobileClient.send("Input.dispatchTouchEvent", { type: "touchEnd", touchPoints: [] });
      await mobilePage.waitForTimeout(1600);
      const colAfterHold = await columnOfCard();
      record(
        "移动视口：长按卡片 300ms 再拖 → 卡片换到了右边那一列（以库为准）",
        expectTargetId != null && colAfterHold === expectTargetId,
        `卡现在在列 ${colAfterHold}（期望 ${expectTargetId}）`
      );
    }
  }

  // ==================== 缺陷泳道的卡片（v2.22.29） ====================
  // 上一轮（BUG-197）给两个卡片 draggable 都加了 delay，但**缺陷泳道那一组没单独量过**，
  // 只在计划书里写着"没单独量过"。这轮补上：它和任务卡片是两份配置，量过才算数。
  // 缺陷泳道是另一套列（`.board__column--bug`，6 个固定状态），卡片拖动改的是 `bugStatus`。
  const BUG_TITLE = `探针缺陷卡-${Date.now().toString().slice(-6)}`;
  const BUG_STATUS_BY_LABEL = {
    新建: "NEW", 已确认: "CONFIRMED", 处理中: "IN_PROGRESS",
    已解决: "RESOLVED", 已验证: "VERIFIED", 已关闭: "CLOSED",
  };
  const createdBug = await api(
    "POST",
    "/issues",
    {
      projectId: PROJECT_ID,
      type: "BUG",
      title: BUG_TITLE,
      status: "TODO",
      columnId: originalOrder[0],
      priority: "LOW",
      bugStatus: "NEW",
    },
    token
  );
  probeBugId = createdBug?.data?.id || null;
  record("缺陷段前提：探针建了一张缺陷卡（收尾会删）", Boolean(probeBugId), `卡 id=${probeBugId}`);

  if (probeBugId) {
    await mobilePage.reload({ waitUntil: "domcontentloaded" });
    await mobilePage.waitForSelector(COLUMN, { timeout: 25000 });
    // 引导会在数据回来之后再长出来（BUG-185），所以每次动手之前都要再确认一次遮罩没了，
    // 否则触摸/点击全被 `.driver-overlay` 吃掉（第一次跑就红在这：点了 Tab 但没切过去）
    await killTour(mobilePage);
    await mobilePage.waitForTimeout(400);
    await killTour(mobilePage);
    const overlayLeft = await mobilePage.locator(".driver-overlay, .driver-popover").count();
    record("缺陷段前提：引导已关掉（遮罩会把点击/触摸吃掉）", overlayLeft === 0, `遮罩残留 ${overlayLeft}`);
    // 缺陷泳道在第二个 Tab 里（`v-show` 藏着，看不见就没法摸）
    await mobilePage.locator(".board__tab", { hasText: "缺陷" }).first().click();
    const BUG_COL = ".board__column--bug";
    await mobilePage.waitForSelector(`${BUG_COL} .board__column-name`, { timeout: 20000 });
    await mobilePage.waitForTimeout(600);
    await killTour(mobilePage);

    const bugStatusOf = async () => {
      const b = await api("GET", `/issues/${probeBugId}`, null, token);
      return b?.data?.bugStatus ?? null;
    };
    const bugColNames = await mobilePage.$$eval(`${BUG_COL} .board__column-name`, (els) =>
      els.map((e) => (e.textContent || "").trim())
    );
    record(
      "缺陷段前提：缺陷泳道的 6 列都渲染出来了",
      bugColNames.length === 6,
      bugColNames.join(" | ")
    );

    const bugCardSel = `${BUG_COL}:has-text("${BUG_TITLE}") .issue-card-wrapper`;
    const bugCard = mobilePage.locator(bugCardSel).first();
    const bugBox = (await bugCard.count()) ? await bugCard.boundingBox() : null;
    record("缺陷段：能在缺陷泳道里找到刚建的卡", Boolean(bugBox), `卡盒=${bugBox ? "有" : "没找到"}`);

    if (bugBox) {
      // ① 轻扫（不按住）→ 不该被拖走（否则手机上滑一下就把缺陷状态改了）
      const bx = Math.round(bugBox.x + bugBox.width / 2);
      const by = Math.round(bugBox.y + bugBox.height / 2);
      await mobileClient.send("Input.dispatchTouchEvent", { type: "touchStart", touchPoints: [{ x: bx, y: by }] });
      for (let i = 1; i <= 10; i++) {
        await mobileClient.send("Input.dispatchTouchEvent", {
          type: "touchMove",
          touchPoints: [{ x: bx, y: Math.round(by + (180 * i) / 10) }],
        });
        await mobilePage.waitForTimeout(16);
      }
      await mobileClient.send("Input.dispatchTouchEvent", { type: "touchEnd", touchPoints: [] });
      await mobilePage.waitForTimeout(900);
      const bugAfterSwipe = await bugStatusOf();
      record(
        "移动视口：轻扫缺陷卡（不按住）→ 状态没被改（以库为准）",
        bugAfterSwipe === "NEW",
        `bugStatus=${bugAfterSwipe}（期望 NEW）`
      );

      // ② 长按 300ms 再拖到右边那一列 → 状态跟着变（别为了滚动把手势拖死）
      const bugColIdx = await mobilePage.$$eval(
        BUG_COL,
        (els, title) => els.findIndex((e) => (e.textContent || "").includes(title)),
        BUG_TITLE
      );
      const targetBugIdx = bugColIdx + 1 < bugColNames.length ? bugColIdx + 1 : bugColIdx - 1;
      const targetLabel = bugColNames[targetBugIdx] || "";
      const expectBugStatus = BUG_STATUS_BY_LABEL[targetLabel] || null;
      record(
        "缺陷段：找到了卡片所在列与右边那一列",
        bugColIdx >= 0 && Boolean(expectBugStatus),
        `卡片在第 ${bugColIdx + 1} 列（${bugColNames[bugColIdx]}），目标第 ${targetBugIdx + 1} 列（${targetLabel} → ${expectBugStatus}）`
      );
      const box3 = await mobilePage.locator(bugCardSel).first().boundingBox();
      const targetCol = await mobilePage
        .locator(BUG_COL)
        .nth(targetBugIdx)
        .locator(".bug-column-body")
        .boundingBox();
      const targetLaneBox = await mobilePage.locator(BUG_COL).nth(targetBugIdx).boundingBox();
      record(
        "缺陷段：目标泳道的投放区（列表）覆盖了整条泳道的大部分",
        targetCol != null && targetCol.height >= 100,
        `列表 ${targetCol ? Math.round(targetCol.height) : "?"}px / 整列 ${Math.round(targetLaneBox.height)}px`
      );
      const bugDropY = targetCol.y + Math.min(100, targetCol.height / 2);
      const hx2 = Math.round(box3.x + box3.width / 2);
      const hy2 = Math.round(box3.y + box3.height / 2);
      await mobileClient.send("Input.dispatchTouchEvent", { type: "touchStart", touchPoints: [{ x: hx2, y: hy2 }] });
      await mobilePage.waitForTimeout(300); // 比 delay(120) 长：确认"按住不放"能进拖拽
      for (let i = 1; i <= 12; i++) {
        await mobileClient.send("Input.dispatchTouchEvent", {
          type: "touchMove",
          touchPoints: [
            {
              x: Math.round(hx2 + ((targetCol.x + targetCol.width / 2 - hx2) * i) / 12),
              y: Math.round(hy2 + ((bugDropY - hy2) * i) / 12),
            },
          ],
        });
        await mobilePage.waitForTimeout(30);
      }
      await mobileClient.send("Input.dispatchTouchEvent", { type: "touchEnd", touchPoints: [] });
      await mobilePage.waitForTimeout(1600);
      const bugAfterHold = await bugStatusOf();
      record(
        "移动视口：长按缺陷卡 300ms 再拖 → 状态换到了右边那一列（以库为准）",
        expectBugStatus != null && bugAfterHold === expectBugStatus,
        `bugStatus=${bugAfterHold}（期望 ${expectBugStatus}）`
      );

      // 收尾不做"状态写回"：缺陷状态是单向门禁（CONFIRMED 回不到 NEW，接口会 400），
      // 这张探针卡在 finally 里直接删掉，不留脏数据。
    }
  }

  // 收尾：不管上面红没红，写回原顺序
  const restoreMobile = await api("PUT", "/board/column/sort", { columnIds: originalOrder }, token);
  const finalMobile = (await columnsNow()).map((c) => c.id);
  record(
    "收尾（移动视口这一段）：原顺序已写回",
    restoreMobile?.code === 200 && JSON.stringify(finalMobile) === JSON.stringify(originalOrder),
    finalMobile.join(",")
  );
  await mobile.close();
} finally {
  await browser.close();
  if (!restored) {
    const r = await api("PUT", "/board/column/sort", { columnIds: originalOrder }, token).catch(() => null);
    console.log(`（兜底写回列顺序：${r?.code === 200 ? "成功" : "失败"}）`);
  }
  if (probeBugId) {
    const delBug = await api("DELETE", `/issues/${probeBugId}`, null, token).catch(() => null);
    const stillBug = await api("GET", `/issues/${probeBugId}`, null, token).catch(() => null);
    const goneBug = delBug?.code === 200 && (stillBug?.code !== 200 || stillBug?.data == null);
    console.log(`（收尾删探针建的缺陷卡 ${probeBugId}：${goneBug ? "成功" : "失败——请手动清"}）`);
  }
  // 探针自己建的卡必须删掉——删不掉就直说，别留脏数据在演示库里
  if (probeCardId) {
    const del = await api("DELETE", `/issues/${probeCardId}`, null, token).catch(() => null);
    const still = await api("GET", `/issues/${probeCardId}`, null, token).catch(() => null);
    const gone = del?.code === 200 && (still?.code !== 200 || still?.data == null);
    console.log(`（收尾删探针建的卡 ${probeCardId}：${gone ? "成功" : "失败——请手动清"}）`);
  }
}

const failed = results.filter((r) => !r.ok);
console.log(`\n=== ${results.length - failed.length}/${results.length} 通过 ===`);
if (failed.length) process.exitCode = 1;
