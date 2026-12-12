/**
 * 会话与登录失败的尺子（v2.22.34 新增 / BUG-223）。
 *
 * 起因：后端开始按语义回状态码后，"401 到底该怎么办"变成了真问题。以前谁都说不清，因为业务失败全回 200。
 * 实测（headless Chromium，v2.22.34 动手前）暴露出两个界面层面的谎：
 *
 *   1. **密码打错**：后端回 401 + code 1004，前端老逻辑一律当"会话过期"，
 *      于是在登录页也提示「登录已过期，请重新登录」——人家根本没登录过；
 *   2. **会话真的过期**：清掉 localStorage 后 `router.push("/login")`，被路由守卫挡回去
 *      （守卫看的是 Pinia 里的 token，那份没清），结果停在首页 `/`、一句原因都没有；
 *      同时一个页面并发 6 个请求一起 401，弹出 **7 条**提示。
 *
 * 判据：
 *   - 密码错 → 提示里是「密码错误」，**不许**出现「登录已过期」，人还留在登录页；
 *   - 会话过期 → 真的到 `/login`、token 已清、提示里是「登录已过期」、**只弹一条**。
 *
 * 只动 localStorage 和页面，不写业务数据。
 *
 * 用法：node e2e/session-401.mjs [baseUrl]
 */

import { createRequire } from "node:module";

const BASE = (process.argv[2] || "http://localhost:5173").replace(/\/$/, "");
const PLAYWRIGHT = process.env.PLAYWRIGHT_MODULE || "playwright";
const require_ = createRequire(import.meta.url);
const { chromium } = require_(PLAYWRIGHT);

const results = [];
function record(name, ok, detail) {
  results.push({ name, ok, detail });
  // 失败详情和 FAIL 同一行：CI 注解只捞以 FAIL 开头的行
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? " — " + detail : ""}`);
}

const SKIP_TOUR = () => {
  try {
    const done = { status: "done", v: 2, at: new Date().toISOString() };
    localStorage.setItem("mimo_tour_state", JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))));
  } catch {
    /* 隐私模式下不可用 */
  }
};

async function readToasts(page) {
  return (await page.locator(".el-message").allInnerTexts()).join(" / ").trim();
}

async function clearToasts(page) {
  await page.evaluate(() => document.querySelectorAll(".el-message").forEach((n) => n.remove()));
}

async function main() {
  const browser = await chromium.launch({ headless: true });
  const ctx = await browser.newContext({ viewport: { width: 1280, height: 860 } });
  await ctx.addInitScript(SKIP_TOUR);
  const page = await ctx.newPage();

  try {
    // ---------- 1. 密码错：说真话，且别踢 ----------
    await page.goto(`${BASE}/login`, { waitUntil: "domcontentloaded" });
    await page.getByPlaceholder("请输入用户名").fill("admin");
    await page.getByPlaceholder("请输入密码").fill("definitely-wrong");
    await page.getByRole("button", { name: /登\s*录/ }).click();
    await page.waitForSelector(".el-message", { timeout: 10000 }).catch(() => {});
    const wrongPwdToast = await readToasts(page);
    record(
      "密码错时提示的是「密码错误」",
      wrongPwdToast.includes("密码错误"),
      `提示=「${wrongPwdToast || "（无提示）"}」`
    );
    record(
      "密码错时不许说「登录已过期」（人还没登录过）",
      !wrongPwdToast.includes("登录已过期"),
      `提示=「${wrongPwdToast || "（无提示）"}」`
    );
    record(
      "密码错之后人还留在登录页",
      new URL(page.url()).pathname.startsWith("/login"),
      "现在的路径=" + new URL(page.url()).pathname
    );

    // ---------- 2. 会话过期：说清楚原因、只弹一条、真的到登录页 ----------
    await clearToasts(page);
    await page.getByPlaceholder("请输入密码").fill("123456");
    await page.getByRole("button", { name: /登\s*录/ }).click();
    await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 30000 });
    // 把 token 换成垃圾，模拟"会话过期"（后端会回 401）
    await page.evaluate(() => localStorage.setItem("token", "definitely.not.a.jwt"));
    await page.goto(`${BASE}/projects/1`, { waitUntil: "domcontentloaded" });
    await page.waitForSelector(".el-message", { timeout: 15000 }).catch(() => {});
    await page.waitForTimeout(1200);
    const expiredToast = await readToasts(page);
    const path = new URL(page.url()).pathname;
    record("会话过期后落在登录页", path.startsWith("/login"), "现在的路径=" + path);
    record(
      "会话过期时说了原因（登录已过期）",
      expiredToast.includes("登录已过期"),
      `提示=「${expiredToast || "（无提示）"}」`
    );
    record(
      "会话过期的提示只弹一条（一个页面会并发好几个 401）",
      expiredToast.split(" / ").filter(Boolean).length === 1,
      `提示=「${expiredToast}」`
    );
    const tokenLeft = await page.evaluate(() => !!localStorage.getItem("token"));
    record("会话过期后本地 token 被清掉", !tokenLeft, `localStorage.token=${tokenLeft ? "还在" : "已清"}`);
  } finally {
    await browser.close();
  }

  const failed = results.filter((r) => !r.ok);
  console.log(`\n=== ${results.length - failed.length}/${results.length} 通过 ===`);
  if (failed.length) {
    console.log("失败项（＝401 这条路又开始撒谎）：\n" + failed.map((f) => ` - ${f.name}: ${f.detail}`).join("\n"));
    process.exitCode = 1;
  }
}

main().catch((e) => {
  console.error("用例执行异常:", e?.stack || e);
  process.exitCode = 1;
});
