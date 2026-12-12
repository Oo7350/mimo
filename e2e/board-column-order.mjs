/**
 * 看板列顺序用例（v2.22.17）：列可以拖。
 *
 * v2.22.16 把"列的属性"补齐了（改名 / 终态 / 新建 / 删），但**顺序**还是只有后端：
 * `PUT /api/board/column/sort` 前端一次都没调过，列序只能去工作流设计器里排。
 * 这一套盯住六件事：
 *   1. 每个任务列头都是把手（有 grip 图标、cursor 是 grab）；
 *   2. 拖动之后界面的顺序变了，**库里的 `sort_order` 也跟着变**（以库为准）；
 *   3. 刷新页面顺序仍在（落库，不是只改了内存）；
 *   4. 拖列没把卡片拖拽抢走 —— 拖一张卡仍然落到别的列（加了 draggable 包一层最大的风险）；
 *   5. 列头上的「左移 / 右移」按钮也能换位（v2.22.19）：拖动只有鼠标和触屏手势，键盘够不着；
 *   6. 边界上的按钮是 disabled —— 不制造"看着能点、点了没反应"的操作。
 *
 * 收尾：不管哪条红了，都按跑之前的列顺序写回去（`PUT /column/sort`）；
 * 第 6 条动过的卡也用 `PUT /board/issue/move` 挪回原列。
 *
 * 踩过的坑（写在这儿，下次别再踩）：
 *   - 卡片拖拽的落点**不能选终态列**：演示库里那张卡还没过验收，后端会明确拒绝
 *     （HTTP 200 + `code:409`「最新验收轮次尚未通过，不能将任务移到完成列」）。
 *     第一版就是把卡往「已完成」拖，于是"没落进去"，差点被写成"把手抢了卡片的手势"。
 *   - `check(...)` 的第二参必须是真判据。第一版写成 `cardMoved !== null`（布尔 !== null 恒真），
 *     等于这条断言从来没验过任何东西。
 *
 * 跑法：node e2e/board-column-order.mjs http://localhost:5173
 */
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || "playwright");

const BASE = process.argv[2] || "http://localhost:5173";
const API = process.env.MIMO_API || "http://localhost:8080/api";
const ACCOUNT = { username: "admin", password: "123456" };
const PROJECT_ID = 1;

const passed = [];
const failed = [];
function check(name, ok, detail = "") {
  (ok ? passed : failed).push(name);
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? " — " + detail : ""}`);
}

// ---- 接口侧（"以库为准"）----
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

async function board(token) {
  const json = await api("GET", `/board/${PROJECT_ID}`, null, token);
  return json?.data?.columns || [];
}

async function saveOrder(token, ids) {
  const json = await api("PUT", "/board/column/sort", { columnIds: ids }, token);
  if (json?.code !== 200) throw new Error("写回列顺序失败: " + JSON.stringify(json).slice(0, 160));
}

// ---- 页面侧 ----
async function login(page) {
  await page.goto(`${BASE}/login`, { waitUntil: "domcontentloaded", timeout: 45000 });
  await page.getByPlaceholder("请输入用户名").fill(ACCOUNT.username);
  await page.getByPlaceholder("请输入密码").fill(ACCOUNT.password);
  await page.getByRole("button", { name: /登\s*录/ }).click();
  await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 30000 });
}

async function openBoard(page) {
  await page.goto(`${BASE}/projects/${PROJECT_ID}/board`, { waitUntil: "domcontentloaded", timeout: 45000 });
  await page.waitForSelector('[data-test="columns-sortable"] .board__column', { timeout: 25000 });
  await page.waitForTimeout(900);
}

/** 界面上任务列的名字，从左到右 */
async function uiOrder(page) {
  return page.$$eval('[data-test="columns-sortable"] .board__column .board__column-name', (els) =>
    els.map((e) => (e.textContent || "").trim()),
  );
}

const COLUMN = '[data-test="columns-sortable"] .board__column';

async function headerBox(page, idx) {
  return page.locator(COLUMN).nth(idx).locator(".board__column-header--draggable").boundingBox();
}

/**
 * 把第 fromIdx 列拖到第 toIdx 列（SortableJS 只认鼠标事件序列，`dragTo` 不触发）。
 * `side` 决定落在目标列的哪一侧：`right` = 排到目标后面，`left` = 排到目标前面。
 */
async function dragColumn(page, fromIdx, toIdx, side = "right") {
  const src = await headerBox(page, fromIdx);
  const dst = await headerBox(page, toIdx);
  if (!src || !dst) throw new Error(`量不到列头位置（from=${fromIdx} to=${toIdx}）`);
  const startX = src.x + src.width / 2;
  const startY = src.y + src.height / 2;
  const targetX = side === "right" ? dst.x + dst.width * 0.85 : dst.x + dst.width * 0.15;
  await page.mouse.move(startX, startY);
  await page.mouse.down();
  // 先走 8px 让 Sortable 认定"开始拖了"，再分多步挪到目标（一步到位它算不出落点）
  await page.mouse.move(startX + 8, startY + 6, { steps: 5 });
  await page.waitForTimeout(120);
  await page.mouse.move(targetX, dst.y + dst.height / 2, { steps: 24 });
  await page.waitForTimeout(200);
  await page.mouse.up();
  await page.waitForTimeout(1200);
}

async function main() {
  const token = await loginToken();
  const colsBefore = await board(token);
  if (colsBefore.length < 3) throw new Error(`项目 ${PROJECT_ID} 的看板列只有 ${colsBefore.length} 个，用例假定 3 个`);
  const idsBefore = colsBefore.map((c) => c.id);

  const browser = await chromium.launch();
  const context = await browser.newContext({ viewport: { width: 1600, height: 950 } });
  await context.addInitScript(() => {
    try {
      const done = { status: "done", v: 2, at: new Date().toISOString() };
      localStorage.setItem("mimo_tour_state", JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))));
    } catch {
      /* 忽略 */
    }
  });
  const page = await context.newPage();
  page.setDefaultTimeout(25000);

  // 记下最近一次移动接口的返回：失败时把后端那句话原样带进结论
  const moveResp = { status: null, code: null, message: "" };
  page.on("response", async (r) => {
    if (!r.url().includes("/api/board/issue/move")) return;
    moveResp.status = r.status();
    moveResp.code = null;
    moveResp.message = "";
    try {
      const j = await r.json();
      moveResp.code = j?.code ?? null;
      moveResp.message = j?.message || "";
    } catch {
      /* 忽略 */
    }
  });

  let restored = false;
  let movedCard = null;
  try {
    await login(page);
    await openBoard(page);

    const orderAtStart = await uiOrder(page);

    // 1. 把手
    const grips = await page.locator('[data-test="columns-sortable"] .board__column-grip').count();
    check("每个任务列头都有拖动把手", grips === colsBefore.length, `把手 ${grips} 个 / 列 ${colsBefore.length} 个`);
    const cursor = await page
      .locator('[data-test="columns-sortable"] .board__column-header--draggable')
      .first()
      .evaluate((el) => getComputedStyle(el).cursor);
    check("列头的鼠标形状是「能抓」（grab）", cursor === "grab", `cursor=${cursor}`);

    // 2. 把第 1 列拖到最后一列右边 → 顺序左移一位
    await dragColumn(page, 0, colsBefore.length - 1, "right");
    const orderAfterDrag = await uiOrder(page);
    const expected = [...orderAtStart.slice(1), orderAtStart[0]];
    check(
      "拖动第 1 列到最右：界面顺序左移一位",
      JSON.stringify(orderAfterDrag) === JSON.stringify(expected),
      `${JSON.stringify(orderAtStart)} → ${JSON.stringify(orderAfterDrag)}`,
    );

    // 3. 库里也跟着变（以库为准）
    const dbAfterDrag = await board(token);
    const expectedIds = [...idsBefore.slice(1), idsBefore[0]];
    check(
      "库里 sort_order 也变了：列 id 顺序 == 界面顺序",
      JSON.stringify(dbAfterDrag.map((c) => c.id)) === JSON.stringify(expectedIds),
      `库里 ${JSON.stringify(dbAfterDrag.map((c) => c.id))} / 应为 ${JSON.stringify(expectedIds)}`,
    );
    const sortOrders = dbAfterDrag.map((c) => c.sortOrder);
    check(
      "库里的 sort_order 是 0..n-1 连续递增",
      sortOrders.every((v, i) => v === i),
      `sort_order=${JSON.stringify(sortOrders)}`,
    );

    // 4. 刷新之后还在（真落库）
    await page.reload({ waitUntil: "domcontentloaded" });
    await page.waitForSelector(COLUMN, { timeout: 25000 });
    await page.waitForTimeout(900);
    const orderAfterReload = await uiOrder(page);
    check(
      "刷新页面后新顺序还在",
      JSON.stringify(orderAfterReload) === JSON.stringify(expected),
      JSON.stringify(orderAfterReload),
    );

    // 5. 把顺序拖回原位（拖最后一列到第 1 列左边）
    await dragColumn(page, colsBefore.length - 1, 0, "left");
    const orderBack = await uiOrder(page);
    const dbBack = await board(token);
    check(
      "拖回原位：界面与库都回到跑之前的顺序",
      JSON.stringify(orderBack) === JSON.stringify(orderAtStart) &&
        JSON.stringify(dbBack.map((c) => c.id)) === JSON.stringify(idsBefore),
      `界面 ${JSON.stringify(orderBack)} / 库 ${JSON.stringify(dbBack.map((c) => c.id))}`,
    );
    restored = true;

    // 6. 卡片拖拽没被抢走（加 draggable 包一层最大的风险）
    //    判据"以库为准"：拖之前记下起点列有哪些卡，拖完问库——那张卡是不是真的换了列。
    //    落点必须选**非终态列**，否则后端会以"验收没过"为由拒绝，看起来像拖拽坏了。
    const snapBefore = await board(token);
    const rendered = await page.$$eval(COLUMN, (cols) =>
      cols.map((c) => c.querySelectorAll(".issue-card-wrapper").length),
    );
    // 起点列要选**非终态列里的任务卡**（v2.22.29）：终态列（已完成）里的卡拖不出来 ——
    // 验收门禁会以「最新验收轮次尚未通过」拒绝，看起来像"把手抢了卡片手势"，其实是数据选错了。
    // 演示库干净时可能一张能拖的卡都没有，那就如实跳过（由预热脚本负责基线卡）。
    const srcIdx = snapBefore.findIndex(
      (c, i) => rendered[i] > 0 && !c.isTerminal && (c.issues || []).some((it) => it.type !== "BUG"),
    );
    if (srcIdx < 0 && rendered.some((n) => n > 0)) {
      console.log("（没有「非终态列里的任务卡」，这条按跳过记——预热脚本 e2e/seed-fresh-db.mjs 会补基线卡）");
    }
    const dstIdx = snapBefore.findIndex((c, i) => i !== srcIdx && !c.isTerminal);
    if (srcIdx < 0) {
      check("拖列没抢走卡片拖拽（这张看板上没有渲染出来的卡，跳过）", true, "没有可拖的卡");
    } else if (dstIdx < 0) {
      check("拖列没抢走卡片拖拽（没有非终态列可落，跳过）", true, "看板上只有一个非终态列");
    } else {
      const srcId = snapBefore[srcIdx].id;
      const dstId = snapBefore[dstIdx].id;
      const srcTaskIssues = (snapBefore[srcIdx].issues || []).filter((i) => i.type !== "BUG");
      const cardBox = await page.locator(COLUMN).nth(srcIdx).locator(".issue-card-wrapper").first().boundingBox();
      const dstBox = await page.locator(COLUMN).nth(dstIdx).boundingBox();
      if (!cardBox || !dstBox) throw new Error("量不到卡片 / 目标列的位置");
      await page.mouse.move(cardBox.x + cardBox.width / 2, cardBox.y + 12);
      await page.mouse.down();
      await page.mouse.move(cardBox.x + cardBox.width / 2 + 8, cardBox.y + 20, { steps: 5 });
      await page.mouse.move(dstBox.x + dstBox.width / 2, dstBox.y + 80, { steps: 20 });
      await page.waitForTimeout(300);
      await page.mouse.up();
      await page.waitForTimeout(2200);

      const snapAfter = await board(token);
      const dstIdsAfter = (snapAfter.find((c) => c.id === dstId)?.issues || []).map((i) => i.id);
      const movedId = srcTaskIssues.map((i) => i.id).find((id) => dstIdsAfter.includes(id));
      check(
        "拖列用的把手没抢走卡片拖拽（拖一张卡，库里那张卡真的换了列）",
        !!movedId && moveResp.code === 200,
        movedId
          ? `卡 ${movedId}：列 ${srcId} → ${dstId}（接口 ${moveResp.status}/${moveResp.code}）`
          : `没换列（接口 ${moveResp.status}/${moveResp.code}${moveResp.message ? "：" + moveResp.message : ""}）`,
      );

      // 用接口把这张卡挪回原列（比再拖一次稳），别给别的套件留脏数据
      const backId = movedId ?? srcTaskIssues[0]?.id ?? null;
      if (backId) {
        const idxInSrc = (snapBefore[srcIdx].issues || []).findIndex((i) => i.id === backId);
        movedCard = { issueId: backId, columnId: srcId, sortOrder: idxInSrc < 0 ? 0 : idxInSrc };
      }
    }

    // 7. 左移按钮：不用拖也能换位（v2.22.19，键盘可达）。判据同样是"以库为准"。
    {
      const before = await uiOrder(page);
      const beforeIds = (await board(token)).map((c) => c.id);
      await page.locator(COLUMN).nth(1).locator('[data-test="column-move-left"]').click();
      await page.waitForTimeout(1400);
      const after = await uiOrder(page);
      const afterIds = (await board(token)).map((c) => c.id);
      const expectNames = [before[1], before[0], ...before.slice(2)];
      const expectIds = [beforeIds[1], beforeIds[0], ...beforeIds.slice(2)];
      check(
        "点列头上的「左移」按钮就能换位（不用拖，键盘也够得着）",
        JSON.stringify(after) === JSON.stringify(expectNames) &&
          JSON.stringify(afterIds) === JSON.stringify(expectIds),
        `界面 ${JSON.stringify(before)} → ${JSON.stringify(after)} / 库 ${JSON.stringify(afterIds)}`,
      );

      // 8. 边界按钮 disabled
      const firstLeftDisabled = await page
        .locator(COLUMN)
        .first()
        .locator('[data-test="column-move-left"]')
        .isDisabled();
      const lastRightDisabled = await page
        .locator(COLUMN)
        .last()
        .locator('[data-test="column-move-right"]')
        .isDisabled();
      check(
        "第一列的「左移」和最后一列的「右移」是禁用的（不制造点了没反应的按钮）",
        firstLeftDisabled && lastRightDisabled,
        `第一列左移 disabled=${firstLeftDisabled} / 最后一列右移 disabled=${lastRightDisabled}`,
      );

      // 顺序已经不是开跑前的样子了：让 finally 按原顺序写回去
      restored = false;
    }
  } finally {
    if (movedCard) {
      try {
        await api(
          "PUT",
          "/board/issue/move",
          { issueId: movedCard.issueId, targetColumnId: movedCard.columnId, sortOrder: movedCard.sortOrder },
          token,
        );
        console.log("（收尾）已把第 6 条动过的卡挪回原列");
      } catch (e) {
        console.error("（收尾失败：卡片）", e.message);
      }
    }
    if (!restored) {
      try {
        await saveOrder(token, idsBefore);
        console.log("（收尾）已把列顺序写回跑之前的样子");
      } catch (e) {
        console.error("（收尾失败：列顺序）", e.message);
      }
    }
    await browser.close();
  }

  console.log(`\n=== ${passed.length}/${passed.length + failed.length} 通过 ===`);
  if (failed.length) {
    console.log("失败项：" + failed.join(" / "));
    process.exit(1);
  }
}

main().catch((error) => {
  console.error("执行异常：", error.message);
  process.exit(1);
});
