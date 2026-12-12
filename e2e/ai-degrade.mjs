/**
 * AI 降级（未配置 Key）的浏览器验证：
 * 1) 打开 AI 面板能看到"未配置"提示条，而不是让用户点一次失败一次；
 * 2) 发一条消息，气泡里是给人看的中文说明，不是异常堆栈 / 上游原文；
 * 3) 任务详情「AI 润色」失败时只弹错误，不改写描述框里的正文。
 *
 * 用法: node e2e/ai-degrade.mjs [baseUrl]
 *
 * v2.22.9（BUG-157）：CI run #37 只报了一句 `locator.click: Timeout 30000ms exceeded.`，
 * 而这条用例里有两处 click，读报告分不清是哪一处。改成 `clickStep(步骤名, locator)`，
 * 并先 `waitBoardReady()` 等看板真渲染完（CI runner 比开发机慢，原来的 2.5 秒固定等待
 * 正好卡在"卡片还没画出来"的边界上）。
 */
import fs from "node:fs";
import path from "node:path";
import { createRequire } from "node:module";
import { fileURLToPath } from "node:url";

const require_ = createRequire(import.meta.url);
const HERE = path.dirname(fileURLToPath(import.meta.url));

function loadPlaywright() {
  const candidates = [];
  if (process.env.PLAYWRIGHT_MODULE) candidates.push(process.env.PLAYWRIGHT_MODULE);
  candidates.push("playwright");
  const tried = [];
  for (const c of candidates) {
    try {
      return require_(c);
    } catch (e) {
      tried.push(`  - ${c} → ${e.code || e.message}`);
    }
  }
  console.error("找不到 playwright，试过：\n" + tried.join("\n"));
  process.exit(2);
}

const { chromium } = loadPlaywright();

const BASE = process.argv[2] || "http://localhost:5173";
const SHOTS = path.join(HERE, "shots-suite");
fs.mkdirSync(SHOTS, { recursive: true });

const results = [];
function rec(name, ok, detail) {
  results.push({ name, ok, detail });
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? " — " + detail : ""}`);
}

const browser = await chromium.launch({ headless: true });
const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
/**
 * 一开始就把三个主题的引导标成「已完成」（v2.22.13，BUG-172）。
 *
 * 为什么：其余 15 套用例都是这么干的，只有这套是"登录 → 杀掉引导 → 干活"。
 * 杀引导靠的是"连续 0.6 秒看不到遮罩"，而看板引导是**数据回来之后**才启动的
 * （`maybeAutoStart` 先等 400ms 再 `startTour`）。先在 /board 之外杀完引导、
 * 再跳看板，遮罩就会在杀完之后重新长出来，`.driver-overlay` 把卡片盖住，
 * 点卡片一路重试到超时。写进 localStorage 是确定的，不再和时序赛跑。
 */
await context.addInitScript(() => {
  try {
    const done = { status: "done", v: 2, at: new Date().toISOString() };
    localStorage.setItem("mimo_tour_state", JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))));
  } catch {
    /* 忽略 */
  }
});
const page = await context.newPage();

/**
 * 关掉新手引导（v2.22.9 加固，BUG-157）。
 *
 * 原来的写法是"等一会儿 → 杀一次"：引导如果在等待之后才出现（CI runner 慢，实测量到的
 * 就是这个），那一次就杀空了，随后引导自己弹出来，`.driver-overlay` 盖在页面上，
 * 之后所有点击都在等"元素可点"，30 秒后报一句看不出所以然的 Timeout。
 * 现在改成"杀掉之后再确认它没再出现"，最多等 8 秒；没有引导时约 0.6 秒返回。
 */
async function killTour({ timeout = 8000 } = {}) {
  const deadline = Date.now() + timeout;
  let goneSince = 0;
  while (Date.now() < deadline) {
    const shown = await page.locator(".driver-overlay, .driver-popover").count();
    if (!shown) {
      if (!goneSince) goneSince = Date.now();
      if (Date.now() - goneSince >= 600) return true; // 连续 0.6 秒没出现，认为它不会来了
    } else {
      goneSince = 0;
      const skip = page.getByText("跳过引导").first();
      if (await skip.count()) await skip.click({ force: true }).catch(() => {});
      // driver.js 会在 body 上留 driver-active，它给全站加了 pointer-events: none，
      // 只删遮罩 DOM 不清这个类的话，后面所有点击都会被吞掉。
      await page.evaluate(() => {
        document.querySelectorAll(".driver-overlay, .driver-popover").forEach((el) => el.remove());
        document.body.classList.remove("driver-active", "driver-fade");
      });
    }
    await page.waitForTimeout(200);
  }
  return false;
}

/**
 * 失败现场：光一句 "waiting for locator …" 什么也看不出来——2026-11-27 这套用例整组 0/3 时，
 * 真实原因是本机 Vite dev server 卡住、页面根本没渲染，但报错信息不会告诉你这一点。
 * 所以把"当时停在哪个 URL、页面上有什么字"一起打出来。
 */
async function ctxNote() {
  const url = page.url().replace(BASE, "") || "/";
  const text = await page
    .evaluate(() => document.body.innerText.replace(/\s+/g, " ").slice(0, 60))
    .catch(() => "(取不到页面文本)");
  return `url=${url} 页面="${text}"`;
}

/**
 * 把失败压成一行（v2.22.10）。
 *
 * 为什么：Playwright 的异常消息是多行的（`TimeoutError: … exceeded.` 换行 `  - waiting for locator…`），
 * 写进日志后 CI 的「失败原因写进注解」是 `grep` 逐行取，只拿到第一行——run #54 的注解里就只剩
 * `TimeoutError: page.waitForSelector: Timeout 20000ms exceeded.`，`｜ url=… 页面="…"` 那段现场
 * 正好被切掉，于是"红了但看不见为什么"。压成一行之后，细节能完整活到注解里。
 */
const oneLine = (e, max = 600) => String(e).replace(/\s+/g, " ").trim().slice(0, max);

/**
 * 带步骤名的点击（v2.22.9，BUG-157）。
 *
 * 为什么需要它：CI run #37 只报了一句 `locator.click: Timeout 30000ms exceeded.`，
 * 这条用例里有**两处** click（点看板卡片、点润色按钮），读报告的人根本分不清是哪一处、
 * 也看不出当时点在哪个元素上。Playwright 的默认超时消息对"两处点击"是同一句话。
 * 包一层之后消息里带步骤名与选择器，30 秒的等待也不会白等。
 */
async function clickStep(step, locator, opts = {}) {
  const timeout = opts.timeout ?? 20000;
  try {
    await locator.click({ timeout, ...opts });
  } catch (e) {
    const shown = String(e.message || e).split("\n")[0];
    throw new Error(`${step}点击失败（${timeout}ms）：${shown} ｜ ${await ctxNote()}`);
  }
}

/**
 * 等看板真的画出来（v2.22.9，BUG-157）。
 *
 * `/projects/1/board` 是异步拉数据后渲染的：`waitUntil: "load"` 只等文档，
 * 数据还没回来时卡片在 DOM 里没影，`.el-loading-mask` 也可能盖在上面——
 * 那时点卡片会被 Playwright 判成"元素不可点"并重试满 30 秒。
 * CI 的 runner 比开发机慢，2.5 秒的固定等待正好卡在这条边界上。
 */
async function waitBoardReady() {
  await page.waitForSelector(".issue-card-wrapper", { timeout: 20000 });
  await page
    .waitForFunction(() => !document.querySelector(".el-loading-mask"), null, { timeout: 20000 })
    .catch(() => {}); // 没有遮罩也算满足；这里只排除"遮罩常驻挡住点击"
  await page.waitForTimeout(300);
}

/**
 * 登录：点完要**等它真的离开 /login**（v2.22.18，BUG-187）。
 *
 * 以前是「填 → 点 → `waitForTimeout(2200)` 就往下走」，登录成没成没人管。CI run #79 上
 * 三次断言全红，注解里只剩三句超时 + `url=/login`：其实是**根本没登进去**，
 * 后面每条断言都在登录页上找一个不存在的元素。这跟 BUG-170（用例不检查前置返回码，
 * 真因被拖成一句超时）是同一类毛病——**前置条件没验，后面的失败就全是噪音**。
 *
 * 现在：最多点 3 次，每次等真的跳走；三次都没走，就把「页面提示了什么」和
 * 「直接调 /api/auth/login 是什么结果」一起报出来，让读注解的人一眼分清是账号问题、
 * 后端问题，还是界面没提交。
 */
async function login() {
  await page.goto(`${BASE}/login`, { waitUntil: "load" });
  const userBox = page.locator('input[placeholder="请输入用户名"]');
  const passBox = page.locator('input[placeholder="请输入密码"]');
  await userBox.waitFor({ state: "visible", timeout: 20000 });
  await userBox.fill("admin");
  await passBox.fill("123456");

  const leftLogin = () =>
    page
      .waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 15000 })
      .then(() => true)
      .catch(() => false);

  let stuckNote = "";
  for (let attempt = 1; attempt <= 3; attempt++) {
    await page
      .getByRole("button", { name: /登\s*录/ })
      .first()
      .click({ timeout: 15000 })
      .catch((e) => {
        stuckNote = `点不动登录按钮：${oneLine(e, 60)}`;
      });
    if (await leftLogin()) {
      // driver.js 的 driver-active 会给全站加 pointer-events: none
      await killTour();
      return;
    }
    stuckNote = (await page.locator(".el-message").allInnerTexts().catch(() => [])).join(" | ");
    await page.waitForTimeout(1000);
  }

  const probe = await page.evaluate(async () => {
    try {
      const r = await fetch("/api/auth/login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username: "admin", password: "123456" }),
      });
      const j = await r.json().catch(() => null);
      return `HTTP ${r.status} code=${j?.code ?? "?"} msg=${j?.message ?? ""}`;
    } catch (e) {
      return "fetch 失败：" + (e && e.message);
    }
  });
  throw new Error(
    `登录没成功：点了 3 次仍停在登录页（页面提示=「${stuckNote || "无"}」；直接调 /api/auth/login → ${probe}）｜ ${await ctxNote()}`
  );
}

try {
  // 登录是三条断言的前置条件：登不进去，后面每条都只会在登录页上白白等 20~30 秒。
  // 所以它失败时先以 FAIL 行报到台面上（run-all 与 CI 注解都只认 FAIL 开头的行，见 BUG-170/177），
  // 再退出——不要让它变成一句看不见来源的异常。
  try {
    await login();
  } catch (e) {
    rec("0.登录（前置条件）", false, oneLine(e, 300));
    await browser.close();
    console.log(`\n通过 0/${results.length}`);
    process.exit(1);
  }

  // ---- 用例 1：面板顶部提示条 ----
  try {
    await page.locator(".ai-chat-panel__trigger").click({ force: true });
    await page.waitForSelector(".ai-chat-panel__body", { timeout: 8000 });
    const notice = page.locator(".ai-chat-panel__notice");
    // v2.22.33（尺子修一次）：这条原来是"面板一出现就读 count()"，而提示条是 getAiUsage()
    // 回来之后才渲染的（AiChatPanel.vue：aiConfigured 初值 true，请求回来才置 false）。
    // 单跑 3 次全过；25 套连跑时机器一忙，读到的就是 count=0 —— 红的是尺子的时序，不是功能。
    // 改成"等它出现（≤8 秒）"，并把实际等了多久写进详情，下次再红能一眼看出是晚到还是真没有。
    const t0 = Date.now();
    let count = 0;
    try {
      await notice.first().waitFor({ state: "visible", timeout: 8000 });
      count = await notice.count();
    } catch {
      count = 0;
    }
    const waited = Date.now() - t0;
    const text = count ? (await notice.first().innerText()).trim() : "";
    rec(
      "1.AI 未配置提示条",
      count === 1 && text.includes("未配置"),
      `count=${count} 等待=${waited}ms text=${text.slice(0, 40)}`
    );
  } catch (e) {
    await page.screenshot({ path: path.join(SHOTS, "ai-1-notice.png") });
    rec("1.AI 未配置提示条", false, `${oneLine(e)} ｜ ${await ctxNote()}`);
  }

  // ---- 用例 2：发消息得到中文说明 ----
  try {
    const box = page.locator(".ai-chat-panel__textarea textarea, .ai-chat-panel__input textarea").first();
    await box.fill("你好");
    await box.press("Enter");
    await page.waitForTimeout(3000);
    const bubbles = page.locator(".ai-chat-panel__msg--assistant .ai-chat-panel__msg-bubble");
    const n = await bubbles.count();
    const reply = n ? (await bubbles.last().innerText()).trim() : "";
    const friendly = reply.includes("未配置") || reply.includes("不可用");
    const leaked = /Exception|java\.|at com\.|DEEPSEEK_API_KEY 环境变量/.test(reply);
    rec("2.对话返回友好说明", n > 0 && friendly && !leaked, `bubbles=${n} reply=${reply.slice(0, 50)}`);
  } catch (e) {
    await page.screenshot({ path: path.join(SHOTS, "ai-2-chat.png") });
    rec("2.对话返回友好说明", false, `${oneLine(e)} ｜ ${await ctxNote()}`);
  }

  // ---- 用例 3：润色失败不改写描述 ----
  try {
    await page.goto(`${BASE}/projects/1/board`, { waitUntil: "load" });
    await waitBoardReady();
    // 顺序也换过来（BUG-172）：先等看板画出来、再确认引导不在，别在"还没渲染"时就宣布杀干净了
    await killTour();
    const card = page.locator(".issue-card-wrapper").first();
    await clickStep("看板卡片", card);
    await page.waitForSelector(".el-dialog", { timeout: 8000 });
    await page.waitForTimeout(800);

    // 切到「基本信息」页签（描述框在这里）
    const detailTab = page.locator(".el-dialog .el-tabs__item", { hasText: "基本信息" }).first();
    if (await detailTab.count()) await detailTab.dispatchEvent("click");
    await page.waitForTimeout(500);

    const desc = page.locator(".el-dialog textarea").first();
    // 描述为空时润色按钮是禁用的，先填一段草稿
    await desc.fill("做个登录 白屏了 看下");
    const before = await desc.inputValue();
    // 点「AI 润色描述」——未配置 Key 时应只弹错误提示
    const polishBtn = page.locator(".el-dialog button", { hasText: "润色" }).first();
    if (!(await polishBtn.count())) throw new Error("找不到「润色」按钮");
    await clickStep("润色按钮", polishBtn);
    await page.waitForTimeout(2500);

    const after = await desc.inputValue();
    const preview = await page.locator(".ai-polish-preview").count();
    const toast = await page.locator(".el-message").first().innerText().catch(() => "");
    rec(
      "3.润色失败不改写正文",
      before === after && preview === 0 && /未配置|不可用/.test(toast),
      `unchanged=${before === after} preview=${preview} toast=${toast.slice(0, 40)}`
    );
  } catch (e) {
    await page.screenshot({ path: path.join(SHOTS, "ai-3-polish.png") });
    rec("3.润色失败不改写正文", false, `${oneLine(e)} ｜ ${await ctxNote()}`);
  }
} finally {
  await page.screenshot({ path: path.join(SHOTS, "ai-final.png") });
  await browser.close();
}

const passed = results.filter((r) => r.ok).length;
console.log(`\n通过 ${passed}/${results.length}`);
process.exit(passed === results.length ? 0 : 1);
