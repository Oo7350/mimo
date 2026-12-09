#!/usr/bin/env node
/**
 * 图标墨迹范围实测：把每张 SVG 丢进浏览器，用 `getBBox()` 量真实几何。
 *
 * 为什么要用浏览器量：路径 `d` 里的数字既可能是绝对坐标也可能是相对偏移（`m` / `a`），
 * 自己按数字解析会给出假警报（`tools/check-icons.py` 第一版就这么误报过 14 条）。
 * `getBBox()` 是渲染器自己算的，只差一个描边宽度。
 *
 * 判据（对应 README 里的「安全区」与「视觉尺寸」）：
 *   - 墨迹（几何 ± 1px 半描边）落在 1..23 之内 —— 24 网格上留得住边
 *   - 视觉尺寸（max(宽, 高)）≥ 13 —— 太小说明图形没吃满格子，和其它图标并排会显小
 *
 * 跑法：
 *   node tools/icon-bbox.mjs
 *   node tools/icon-bbox.mjs --dir frontend/src/assets/icons
 *
 * 依赖 playwright（和 e2e 同一个来源）：`PLAYWRIGHT_MODULE` / `PLAYWRIGHT_BROWSERS_PATH`。
 */

import fs from "node:fs";
import path from "node:path";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || "playwright");

const argv = process.argv.slice(2);
const dirArg = argv.indexOf("--dir");
const DIR = dirArg >= 0 ? argv[dirArg + 1] : path.join("frontend", "src", "assets", "icons");

if (!fs.existsSync(DIR)) {
  console.error(`✗ 目录不存在：${DIR}`);
  process.exit(1);
}

const files = fs.readdirSync(DIR).filter((f) => f.endsWith(".svg")).sort();
if (!files.length) {
  console.error(`✗ ${DIR} 下没有 .svg`);
  process.exit(1);
}

const browser = await chromium.launch({ headless: true });
const page = await browser.newPage();
const rows = [];

for (const file of files) {
  const markup = fs.readFileSync(path.join(DIR, file), "utf8");
  const box = await page.evaluate((svg) => {
    const host = document.createElement("div");
    host.style.cssText = "position:absolute;left:-9999px;top:0";
    host.innerHTML = svg;
    document.body.appendChild(host);
    const el = host.querySelector("svg");
    el.setAttribute("width", "24");
    el.setAttribute("height", "24");
    const bb = el.getBBox();
    host.remove();
    return { x: bb.x, y: bb.y, w: bb.width, h: bb.height };
  }, markup);
  rows.push({ name: file.replace(/\.svg$/, ""), ...box });
}

await browser.close();

let bad = 0;
console.log("图标                几何范围            墨迹（含半描边）        视觉尺寸  判定");
for (const r of rows) {
  const x0 = r.x - 1;
  const x1 = r.x + r.w + 1;
  const y0 = r.y - 1;
  const y1 = r.y + r.h + 1;
  const size = Math.max(r.w, r.h);
  const inside = x0 >= 1 && y0 >= 1 && x1 <= 23 && y1 <= 23;
  const bigEnough = size >= 13;
  const flag = !inside ? "出界" : !bigEnough ? "偏小" : "OK";
  if (!inside || !bigEnough) bad += 1;
  const geo = `${r.x.toFixed(1)}..${(r.x + r.w).toFixed(1)} × ${r.y.toFixed(1)}..${(r.y + r.h).toFixed(1)}`;
  const ink = `${x0.toFixed(1)}..${x1.toFixed(1)} × ${y0.toFixed(1)}..${y1.toFixed(1)}`;
  console.log(
    `${r.name.padEnd(20)}${geo.padEnd(20)}${ink.padEnd(24)}${size.toFixed(1).padStart(6)}    ${flag}`
  );
}

console.log(bad ? `\n✗ ${bad} 个图标需要调（出界或偏小）` : `\n✓ ${rows.length} 个图标全部在网格内，视觉尺寸 13+`);
process.exit(bad ? 1 : 0);
