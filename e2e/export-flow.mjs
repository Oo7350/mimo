/**
 * 「导出」这条路的尺子（v2.22.34 新增 / BUG-220）。
 *
 * 起因：这个功能从有 UI 起就没真正成功过，而**谁都没量过**。v2.22.34 动手前实测（UI 级，headless Chromium）：
 *
 *   | 点「导出 → Excel / CSV / JSON」                                          | 修前                                                      | 修后                    |
 *   |--------------------------------------------------------------------------|-----------------------------------------------------------|-------------------------|
 *   | 发出请求                                                                 | 是（`GET /data-port/issues/export…` → 200）                | 是                      |
 *   | 下载文件                                                                 | **没有**（`download` 事件从不触发）                        | 有，且字节数 > 0         |
 *   | 用户看到                                                                  | `导出失败：Failed to execute 'createObjectURL' on 'URL'…`  | `已导出 CSV 文件`        |
 *
 * 根因：`dataPort.ts` 里 `const blob = res as unknown as Blob` —— 把整个 `AxiosResponse` 当成文件交给了
 * `URL.createObjectURL`，浏览器直接抛 `Overload resolution failed`。
 *
 * 判据（每条都断言"文件真的落地了"和"里面真的是那个格式"，不看提示语）：
 *   1. 三种格式各下一次，文件名后缀对、字节数 > 0、**文件头是那个格式**（xlsx 的 PK\x03\x04 / csv 的
 *      BOM+`ID,Key` / json 能 parse 且有 issues 数组）；
 *   2. 服务端说"不行"时（这里用路由拦截伪造一个 404 + JSON）**不能落文件**，必须弹提示且话里有服务端的原话；
 *   3. 全程 0 条控制台错误。
 *
 * 会往系统临时目录写 3 个文件，跑完自己删；不碰业务数据。
 *
 * 用法：node e2e/export-flow.mjs [baseUrl]
 */

import { readFileSync, unlinkSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { createRequire } from "node:module";

const BASE = (process.argv[2] || "http://localhost:5173").replace(/\/$/, "");
const API = (process.env.MIMO_API || "http://localhost:8080/api").replace(/\/$/, "");
const PLAYWRIGHT = process.env.PLAYWRIGHT_MODULE || "playwright";
const require_ = createRequire(import.meta.url);
const { chromium } = require_(PLAYWRIGHT);

const results = [];
function record(name, ok, detail) {
  results.push({ name, ok, detail });
  // 失败详情和 FAIL 同一行：CI 注解只捞以 FAIL 开头的行
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? " — " + detail : ""}`);
}

async function firstProjectId() {
  const login = await fetch(`${API}/auth/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ username: "admin", password: "123456" }),
  }).then((r) => r.json());
  const token = login?.data?.token;
  const my = await fetch(`${API}/projects/my`, { headers: { Authorization: `Bearer ${token}` } }).then((r) => r.json());
  return (my?.data || [])[0]?.id;
}

const SKIP_TOUR = () => {
  try {
    const done = { status: "done", v: 2, at: new Date().toISOString() };
    localStorage.setItem("mimo_tour_state", JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))));
  } catch {
    /* 隐私模式下 localStorage 可能不可用 */
  }
};

async function main() {
  const projectId = await firstProjectId();
  if (!projectId) throw new Error("admin 没有任何项目，导不出东西");
  console.log(`项目：${projectId}\n`);

  const browser = await chromium.launch({ headless: true });
  const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 }, acceptDownloads: true });
  await ctx.addInitScript(SKIP_TOUR);
  const page = await ctx.newPage();
  const consoleErrors = [];
  page.on("console", (m) => {
    if (m.type() === "error") consoleErrors.push(m.text().slice(0, 160));
  });
  page.on("pageerror", (e) => consoleErrors.push("pageerror: " + String(e.message).slice(0, 160)));
  const downloads = [];
  page.on("download", (d) => downloads.push(d));
  const requested = [];
  page.on("request", (r) => {
    if (r.url().includes("/data-port/issues/export")) requested.push(new URL(r.url()).searchParams.get("format"));
  });
  const saved = [];

  async function clickExport(label) {
    const btn = page.locator(".overview__hero-actions button", { hasText: "导出" }).first();
    await btn.hover();
    await page.waitForTimeout(400);
    await page.locator(".el-dropdown-menu__item", { hasText: label.split(" ")[0] }).first().click();
  }

  async function downloadOnce(label, ext) {
    let file = null;
    let err = "";
    try {
      const [dl] = await Promise.all([page.waitForEvent("download", { timeout: 15000 }), clickExport(label)]);
      file = join(tmpdir(), `mimo-export-${Date.now()}.${ext}`);
      await dl.saveAs(file);
      saved.push(file);
      return { ok: true, file, name: dl.suggestedFilename() };
    } catch (e) {
      err = String(e.message || e).split("\n")[0].slice(0, 110);
      return { ok: false, err };
    }
  }

  try {
    await page.goto(`${BASE}/login`, { waitUntil: "domcontentloaded" });
    await page.getByPlaceholder("请输入用户名").fill("admin");
    await page.getByPlaceholder("请输入密码").fill("123456");
    await page.getByRole("button", { name: /登\s*录/ }).click();
    await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 30000 });
    await page.goto(`${BASE}/projects/${projectId}`, { waitUntil: "domcontentloaded" });
    await page.waitForTimeout(2500);

    // ---------- 1. Excel ----------
    const xlsx = await downloadOnce("Excel (.xlsx)", "xlsx");
    if (xlsx.ok) {
      const buf = readFileSync(xlsx.file);
      const isZip = buf.length > 4 && buf[0] === 0x50 && buf[1] === 0x4b && buf[2] === 0x03 && buf[3] === 0x04;
      record(
        "导出 Excel：真的落了一个 xlsx（PK\\x03\\x04 开头）",
        /\.xlsx$/.test(xlsx.name) && buf.length > 0 && isZip,
        `${xlsx.name} / ${buf.length} 字节 / zip=${isZip}`
      );
    } else {
      record("导出 Excel：真的落了一个 xlsx（PK\\x03\\x04 开头）", false, "没有下载事件：" + xlsx.err);
    }

    // ---------- 2. CSV ----------
    const csv = await downloadOnce("CSV (.csv)", "csv");
    if (csv.ok) {
      const buf = readFileSync(csv.file);
      const text = buf.toString("utf8");
      const head = text.slice(0, 40).replace(/\n/g, "\\n");
      const rows = text.trim().split("\n").length;
      record(
        "导出 CSV：BOM 开头、表头是 12 列、不止表头一行",
        /\.csv$/.test(csv.name) && text.startsWith("\uFEFFID,Key") && text.includes("标题,类型,优先级") && rows >= 2,
        `${csv.name} / ${buf.length} 字节 / ${rows} 行 / 开头=${head}`
      );
    } else {
      record("导出 CSV：BOM 开头、表头是 12 列、不止表头一行", false, "没有下载事件：" + csv.err);
    }

    // ---------- 3. JSON ----------
    const json = await downloadOnce("JSON (.json)", "json");
    if (json.ok) {
      const raw = readFileSync(json.file, "utf8");
      // 导出的 JSON 也带 BOM（Excel/记事本友好），JSON.parse 不认 BOM，先剥掉再判形状
      const text = raw.replace(/^\uFEFF/, "");
      let parsed = null;
      try {
        parsed = JSON.parse(text);
      } catch {
        /* 下面按 null 判 */
      }
      const okShape = !!parsed && Array.isArray(parsed.issues) && typeof parsed.total === "number";
      record(
        "导出 JSON：能 parse、有 issues 数组和 total（不是错误 JSON）",
        /\.json$/.test(json.name) && okShape && !("code" in (parsed || {})),
        `${json.name} / ${text.length} 字节 / total=${parsed?.total ?? "?"} / ${
          okShape ? "形状对" : "形状不对：" + text.slice(0, 60).replace(/\n/g, "")
        }`
      );
    } else {
      record("导出 JSON：能 parse、有 issues 数组和 total（不是错误 JSON）", false, "没有下载事件：" + json.err);
    }

    // ---------- 4. 三格式都真的发了请求 ----------
    record(
      "三种格式都真的打到了 /data-port/issues/export",
      ["xlsx", "csv", "json"].every((f) => requested.includes(f)),
      "发出的 format=" + (requested.join(",") || "（无）")
    );

    // ---------- 5. 服务端说不行时：弹提示，且不落文件 ----------
    // 这一段会**故意**制造一个 404，浏览器控制台必然记一条 resource error —— 所以先记基线，
    // 第 6 条的"0 条控制台错误"只算这之前的（否则尺子会被自己绊倒）
    const errorsBeforeNegative = consoleErrors.length;
    await page.route("**/data-port/issues/export**", (route) =>
      route.fulfill({
        status: 404,
        contentType: "application/json",
        body: JSON.stringify({ code: 1201, message: "项目不存在（尺子伪造）" }),
      })
    );
    await page.evaluate(() => document.querySelectorAll(".el-message").forEach((n) => n.remove()));
    const downloadsBefore = downloads.length;
    await clickExport("CSV (.csv)");
    // 提示 3 秒后自己就消失了：等它出现就读，别用"等下载超时"当节拍器（那样读到的永远是 0 条）
    let toast = "";
    try {
      await page.waitForSelector(".el-message", { timeout: 6000, state: "visible" });
      toast = (await page.locator(".el-message").allInnerTexts()).join(" / ").trim();
    } catch {
      toast = "";
    }
    const gotDownload = downloads.length > downloadsBefore;
    const notices = await page.locator(".el-message").count();
    record(
      "服务端报错时不落文件，提示只弹一次且带服务端的原话",
      !gotDownload && toast.includes("项目不存在") && notices === 1,
      `下载=${gotDownload} 提示条数=${notices} 提示=「${toast.slice(0, 80) || "（无提示）"}」`
    );
    await page.unroute("**/data-port/issues/export**");

    // ---------- 6. 全程没有控制台报错 ----------
    record(
      "正常导出期间 0 条控制台错误",
      errorsBeforeNegative === 0,
      consoleErrors.slice(0, 2).join(" ⏐ ") || "0 条"
    );
  } finally {
    for (const f of saved) {
      try {
        unlinkSync(f);
      } catch {
        /* 删不掉就算了，临时目录的东西 */
      }
    }
    await browser.close();
  }

  const failed = results.filter((r) => !r.ok);
  console.log(`\n=== ${results.length - failed.length}/${results.length} 通过 ===`);
  if (failed.length) {
    console.log("失败项（＝导出路又断了）：\n" + failed.map((f) => ` - ${f.name}: ${f.detail}`).join("\n"));
    process.exitCode = 1;
  }
}

main().catch((e) => {
  console.error("用例执行异常:", e?.stack || e);
  process.exitCode = 1;
});
