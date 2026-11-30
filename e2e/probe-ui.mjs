/**
 * UI 体检探针（v2.22.5）。
 *
 * 为什么再加一把尺子：`probe-layout.mjs` 只判"整页横向溢出"和"文字被裁且没有省略号"，
 * 这两项长期是 0——但用户眼睛看到的不是这两项。他们说的是：
 *   ① 按钮里的字超出了按钮；② 两个按钮挨得太近，容易点错；
 *   ③ 管理员标签渲染不对（被压扁/换行/图标压字）；④ 按钮和控件本身不好看。
 * ①②③ 都能量，④ 只能靠截图看，所以这个探针同时出数字和截图。
 *
 * 判据（每条都写清为什么这么定）：
 *   A. 内容溢出控件：`scrollWidth > clientWidth + 1`，且没有 `text-overflow: ellipsis`
 *      —— 有省略号是"故意截断"，没有就是"挤爆了"。
 *      **排除装饰性伪元素**：`.admin-badge::after` 那道入场微光是 `position:absolute` 且
 *      动画到 `translateX(120%)`，会把父元素的 `scrollWidth` 撑大 77px——第一版探针就是被它骗了，
 *      报了 16 处"徽标被截"的假阳性（徽标实际宽 67px，内容 65px，一个字都没截）。
 *   B. 相邻点击目标间距 < 8px：鼠标误点的经验阈值，也是 8px 间距栅格的下限。
 *      **排除连体控件**（分段控件 / 按钮组 / 单选组）：它们的 0 间距是设计，不是缺陷，
 *      单独计数为「连体组」。
 *   C. 点击目标高 < 28px：低于这个值在触控板/触屏上都难受（WCAG 2.2 目标尺寸下限是 24px）。
 *   D. 徽标异常：被截断 / 折成多行 / 图标与文字重叠。
 *
 * 跑法：
 *   node e2e/probe-ui.mjs                      # 默认 http://127.0.0.1:5173
 *   node e2e/probe-ui.mjs http://127.0.0.1:5173 C:\\mimo-env\\shots
 */
import { createRequire } from "node:module";
import fs from "node:fs";
import path from "node:path";

const require = createRequire(import.meta.url);
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || "playwright");

const BASE = process.argv[2] || "http://127.0.0.1:5173";
const SHOT_DIR = process.argv[3] || "";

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

const browser = await chromium.launch({ headless: true });
const context = await browser.newContext({ viewport: { width: 1440, height: 900 } });
await context.addInitScript(() => {
  const done = { status: "done", v: 2, at: new Date().toISOString() };
  localStorage.setItem("mimo_tour_state", JSON.stringify({ welcome: done, board: done, collab: done }));
});
const page = await context.newPage();
page.setDefaultTimeout(25000);

await page.goto(`${BASE}/login`, { waitUntil: "domcontentloaded" });
await page.getByPlaceholder("请输入用户名").fill("admin");
await page.getByPlaceholder("请输入密码").fill("123456");
await page.getByRole("button", { name: /登\s*录/ }).click();
await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 20000 });

const report = [];

for (const [label, url] of PAGES) {
  try {
    await page.goto(`${BASE}${url}`, { waitUntil: "domcontentloaded" });
    await page.waitForTimeout(1400);
    if (SHOT_DIR) {
      const file = path.join(SHOT_DIR, `${label}.png`);
      await page.screenshot({ path: file, fullPage: false });
    }

    const result = await page.evaluate(() => {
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

      // 装饰性伪元素：position:absolute 的微光/光晕会把 scrollWidth 撑大，不算内容溢出
      const decorative = (el) => {
        for (const pe of ["::after", "::before"]) {
          const cs = getComputedStyle(el, pe);
          if (cs.content && cs.content !== "none" && cs.position === "absolute") return true;
        }
        // 绝对定位的子元素是"浮层"（例如按钮右上角的计数角标）——它本来就该压在边框上
        for (const child of el.querySelectorAll("*")) {
          const cs = getComputedStyle(child);
          if (cs.position === "absolute" || cs.position === "fixed") return true;
        }
        return false;
      };

      // 连体控件：分段控件 / 按钮组 / 单选组的 0 间距是设计
      const SEGMENTED = ["admin-scope", "el-button-group", "el-radio-group", "segmented", "btn-group", "profile-tabs", "role-tabs", "report-page__tabs"];
      const inSegmented = (el) => {
        let p = el.parentElement;
        for (let i = 0; i < 3 && p; i++, p = p.parentElement) {
          const cls = String(p.className || "");
          if (SEGMENTED.some((s) => cls.includes(s))) return true;
        }
        return false;
      };

      // A. 内容溢出控件（无省略号，排除装饰伪元素）
      const squeezed = [];
      for (const el of document.querySelectorAll(`${CLICKABLE}, ${BADGE}`)) {
        if (!vis(el)) continue;
        const cs = getComputedStyle(el);
        if (cs.textOverflow === "ellipsis") continue;
        if (decorative(el)) continue;
        const cut = el.scrollWidth - el.clientWidth;
        if (cut > 1) squeezed.push({ el: describe(el), cut });
      }

      // B. 同一行相邻点击目标间距 < 8px（连体控件单独计数）
      const tight = [];
      let segmented = 0;
      const groups = new Map();
      for (const el of document.querySelectorAll(CLICKABLE)) {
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
          if (rowOverlap < Math.min(a.height, b.height) * 0.5) continue; // 不在同一行
          const gap = b.left - a.right;
          if (gap < 0 || gap >= 8) continue;
          if (inSegmented(boxes[i].el)) { segmented++; continue; }
          tight.push({ a: describe(boxes[i - 1].el), b: describe(boxes[i].el), gap: Math.round(gap) });
        }
      }

      // C. 点击目标太矮（文字链按钮走 xs 档 24px，单独记数：它们是"看起来像文字"的按钮，属设计选择）
      const short = [];
      const textBtn = [];
      for (const el of document.querySelectorAll(CLICKABLE)) {
        if (!vis(el)) continue;
        const h = el.getBoundingClientRect().height;
        if (h <= 0 || h >= 28) continue;
        const isTextBtn = el.classList.contains("is-link") || el.classList.contains("is-text");
        if (isTextBtn && h >= 24) { textBtn.push({ el: describe(el), h: Math.round(h) }); continue; }
        short.push({ el: describe(el), h: Math.round(h) });
      }

      // D. 徽标异常：被截 / 折行 / 图标压字
      const badges = [];
      for (const el of document.querySelectorAll(BADGE)) {
        if (!vis(el)) continue;
        const r = el.getBoundingClientRect();
        const cs = getComputedStyle(el);
        const lh = parseFloat(cs.lineHeight) || parseFloat(cs.fontSize) * 1.5;
        const wrapped = r.height > lh * 1.9 + 8;
        // 同一个坑：装饰伪元素会把 scrollWidth 撑大，先排除再判"被截"
        const clipped = !decorative(el) && el.scrollWidth - el.clientWidth > 1;
        const svg = el.querySelector("svg");
        const text = el.querySelector(".admin-badge__text, .user-badge__text, span");
        let overlap = false;
        if (svg && text) {
          const sr = svg.getBoundingClientRect();
          const tr = text.getBoundingClientRect();
          overlap = sr.right > tr.left + 0.5 && tr.width > 0;
        }
        // 高度 < 20px 的徽标在 12px 字下等于"贴纸"，也算异常
        const cramped = r.height > 0 && r.height < 20 && !!(el.textContent || "").trim();
        if (wrapped || clipped || overlap || cramped) {
          badges.push({ el: describe(el), wrapped, clipped, overlap, cramped, h: Math.round(r.height), lh: Math.round(lh) });
        }
      }

      return { squeezed, tight, segmented, short, textBtn, badges };
    });

    report.push({ label, url, ...result });
    const tag = (r) =>
      `溢出控件 ${r.squeezed.length} ｜ 间距<8px ${r.tight.length} ｜ 连体组 ${r.segmented || 0} ｜ 过矮 ${r.short.length} ｜ 文字链 ${r.textBtn?.length || 0} ｜ 徽标异常 ${r.badges.length}`;
    console.log(`${label.padEnd(6, "　")} ${tag(result)}`);
  } catch (e) {
    console.log(`${label} 失败：${String(e).slice(0, 120)}`);
    report.push({ label, url, error: String(e).slice(0, 200) });
  }
}

const sum = (k) => report.reduce((n, r) => n + (Array.isArray(r[k]) ? r[k].length : r[k] || 0), 0);
console.log(`\n合计：溢出控件 ${sum("squeezed")} 处，间距<8px ${sum("tight")} 处（连体组 ${sum("segmented")} 处，设计允许），过矮 ${sum("short")} 处（另有文字链按钮 ${sum("textBtn")} 处 24px，属 xs 档），徽标异常 ${sum("badges")} 处`);

// 明细（每类最多 8 条，够定位就行）
const dump = (key, fmt) => {
  const all = report.flatMap((r) => (r[key] || []).map((x) => ({ page: r.label, ...x })));
  if (!all.length) return;
  console.log(`\n--- ${key} 明细（前 ${Math.min(8, all.length)}/${all.length}）---`);
  for (const x of all.slice(0, 8)) console.log(`  ${x.page}｜${fmt(x)}`);
};
dump("squeezed", (x) => `${x.el} 超出 ${x.cut}px`);
dump("tight", (x) => `${x.a} ↔ ${x.b} 间距 ${x.gap}px`);
dump("short", (x) => `${x.el} 高 ${x.h}px`);
dump("badges", (x) => `${x.el} 高 ${x.h}px（行高 ${x.lh}）${x.clipped ? " 被截" : ""}${x.wrapped ? " 折行" : ""}${x.overlap ? " 图标压字" : ""}${x.cramped ? " 太扁" : ""}`);

await browser.close();
