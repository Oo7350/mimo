/**
 * 附件下载的文件名（v2.22.34 新增 / BUG-224）。
 *
 * 起因：修完「导出」那条路（BUG-220）之后顺手量了一下同族的另一条下载路径 —— 工作项附件。
 * 实测（开发库，同一个接口传不同文件名）：
 *
 *   | 上传的名字            | 修前响应头                                              | 修后 |
 *   |-----------------------|---------------------------------------------------------|------|
 *   | `ascii-probe.txt`     | `attachment; filename="ascii-probe.txt"`                 | 同 + `filename*=UTF-8''ascii-probe.txt` |
 *   | `需求文档-中文名.txt`   | **响应里根本没有 `content-disposition`**（容器把头丢了）   | `filename="____-___.txt"; filename*=UTF-8''%E9%9C%80…` |
 *
 * 前端 `IssueDetailDialog` 原来只认 `filename="..."`，拿不到就退到 `|| "file"` ——
 * 于是中文名附件下下来叫 **`file`，没有扩展名**，双击打不开。文件明明有名字，只是响应里没说。
 * Wiki 附件还有第二个毛病：用的是**磁盘文件名**（`{uuid}-原名`），下载下来带一串 UUID。
 *
 * 判据（每条都真的去读响应头 / 真的点按钮收 download 事件）：
 *   1. 两种名字的响应里**都有** `content-disposition`；
 *   2. 中文名能从 `filename*`（RFC 5987）还原成原名 —— 这是唯一能安全放中文的地方；
 *   3. UI 上点「下载」得到的建议文件名等于原名，且带扩展名。
 *
 * 探针自己上传两个附件、跑完自己删；不碰别人数据。
 *
 * 用法：node e2e/attachment-name.mjs [baseUrl]
 */

import { createRequire } from "node:module";

const BASE = (process.argv[2] || "http://localhost:5173").replace(/\/$/, "");
const API = (process.env.MIMO_API || "http://localhost:8080/api").replace(/\/$/, "");
const PLAYWRIGHT = process.env.PLAYWRIGHT_MODULE || "playwright";
const require_ = createRequire(import.meta.url);
const { chromium } = require_(PLAYWRIGHT);

const CHINESE_NAME = "需求文档-中文名.txt";
const ASCII_NAME = "ascii-probe.txt";

const results = [];
function record(name, ok, detail) {
  results.push({ name, ok, detail });
  // 失败详情和 FAIL 同一行：CI 注解只捞以 FAIL 开头的行
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? " — " + detail : ""}`);
}

async function api(method, path, { token, body, form } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  const init = { method, headers };
  if (form) init.body = form;
  else if (body !== undefined) {
    headers["Content-Type"] = "application/json";
    init.body = JSON.stringify(body);
  }
  const res = await fetch(API + path, init);
  const text = await res.text();
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    /* 文件流 */
  }
  return { status: res.status, json, text, headers: res.headers };
}

/** 从 Content-Disposition 里取真名（和后端/前端同一套规则）。 */
function nameFromDisposition(disposition) {
  if (!disposition) return "";
  const star = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(disposition);
  if (star) {
    try {
      return decodeURIComponent(star[1].trim());
    } catch {
      /* 落到下面 */
    }
  }
  const plain = /filename\s*=\s*"?([^";]+)"?/i.exec(disposition);
  return plain ? plain[1].trim() : "";
}

const SKIP_TOUR = () => {
  try {
    const done = { status: "done", v: 2, at: new Date().toISOString() };
    localStorage.setItem("mimo_tour_state", JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))));
  } catch {
    /* 隐私模式 */
  }
};

async function main() {
  const login = await api("POST", "/auth/login", { body: { username: "admin", password: "123456" } });
  const token = login.json?.data?.token;
  if (!token) throw new Error("admin 登录不上：" + login.text.slice(0, 120));

  const my = await api("GET", "/projects/my", { token });
  const projectId = (my.json?.data || [])[0]?.id;
  if (!projectId) throw new Error("admin 没有任何项目");

  const probeBrowser = await chromium.launch({ headless: true });
  const probeCtx = await probeBrowser.newContext({ viewport: { width: 1440, height: 900 }, acceptDownloads: true });
  await probeCtx.addInitScript(SKIP_TOUR);

  // 挂附件的工作项：取第一块看板上的第一张卡（它一定有 id；界面上点不点得到不影响这条断言）
  const board = await api("GET", `/board/${projectId}`, { token });
  const issue = (board.json?.data?.columns || []).flatMap((c) => c.issues || [])[0];
  if (!issue) throw new Error("第一个项目的看板上没有工作项，挂不了附件");
  console.log(`用工作项「${issue.title}」（id=${issue.id}）挂附件\n`);

  const madeIds = [];
  async function upload(name) {
    const form = new FormData();
    form.append("file", new File([new Blob(["mimo attachment probe"])], name, { type: "text/plain" }));
    form.append("issueId", String(issue.id));
    const up = await api("POST", "/attachments/upload", { token, form });
    const id = up.json?.data?.id;
    if (id) madeIds.push(id);
    return id;
  }

  try {
    // ---------- 1. ASCII 名：头在，名对 ----------
    const asciiId = await upload(ASCII_NAME);
    const asciiDl = await api("GET", `/attachments/${asciiId}/download`, { token });
    const asciiDisposition = asciiDl.headers.get("content-disposition") || "";
    record(
      "ASCII 名附件：响应头里有 content-disposition，且能取出原名",
      nameFromDisposition(asciiDisposition) === ASCII_NAME,
      `disposition=${asciiDisposition || "（没有这个头）"}`
    );

    // ---------- 2. 中文名：头必须还在（修前整个头被容器丢掉） ----------
    const cnId = await upload(CHINESE_NAME);
    const cnDl = await api("GET", `/attachments/${cnId}/download`, { token });
    const cnDisposition = cnDl.headers.get("content-disposition") || "";
    record(
      "中文名附件：响应头里仍然有 content-disposition（修前它整个消失）",
      cnDisposition.includes("attachment"),
      `disposition=${cnDisposition || "（没有这个头）"}`
    );
    record(
      "中文名附件：filename* 能还原成原文（RFC 5987）",
      nameFromDisposition(cnDisposition) === CHINESE_NAME,
      `还原得到「${nameFromDisposition(cnDisposition) || "（空）"}」`
    );

    // ---------- 3. 浏览器级：让浏览器自己去下这个 URL，看它建议存成什么名字 ----------
    // 为什么不用"点弹窗里的下载按钮"：工作项详情弹窗里同时存在多个 tab 与残留的隐藏节点，
    // 靠可见性选元素太脆（试过，挑到隐藏的那个）。这条要验的其实是**浏览器怎么读这个响应头** ——
    // 头丢了/编码错了，浏览器就会退回用 URL 末段（`176`）当文件名，这正是 BUG-224 的现象。
    {
      const dlPage = await probeCtx.newPage();
      await dlPage.setExtraHTTPHeaders({ Authorization: `Bearer ${token}` });
      let suggested = "";
      try {
        const [dl] = await Promise.all([
          dlPage.waitForEvent("download", { timeout: 15000 }),
          dlPage.goto(`${API}/attachments/${cnId}/download`).catch(() => {}),
        ]);
        suggested = dl.suggestedFilename();
        await dl.cancel();
      } catch (e) {
        suggested = "（没有下载事件：" + String(e.message || e).split("\n")[0].slice(0, 80) + "）";
      }
      await dlPage.close();
      record(
        "浏览器按响应头把附件存成原名（不是 URL 末段的 id，也不是 file）",
        suggested === CHINESE_NAME,
        `建议文件名=「${suggested}」`
      );
    }
  } finally {
    await probeBrowser.close();
    // 收尾：探针自己传的附件自己删
    let left = 0;
    for (const id of madeIds) {
      const r = await api("DELETE", `/attachments/${id}`, { token });
      if (r.status !== 200) left++;
    }
    record("探针传的附件已删干净", left === 0, `上传 ${madeIds.length} 个，删除失败 ${left} 个`);
  }

  const failed = results.filter((r) => !r.ok);
  console.log(`\n=== ${results.length - failed.length}/${results.length} 通过 ===`);
  if (failed.length) {
    console.log("失败项（＝下载文件名又开始撒谎）：\n" + failed.map((f) => ` - ${f.name}: ${f.detail}`).join("\n"));
    process.exitCode = 1;
  }
}

main().catch((e) => {
  console.error("用例执行异常:", e?.stack || e);
  process.exitCode = 1;
});
