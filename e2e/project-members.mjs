/**
 * 项目成员闭环探针（v2.22.35 新增）。
 *
 * 起因：`project_members` 表一直有数据，但界面上**没有这块**——
 *   列表没有接口（看不见项目里有谁）、移除没有接口（加进来就请不出去）、
 *   `role` 字段写进去后从来没人读（设了项目管理员等于没设）、
 *   加人之后对方收不到任何通知、操作日志里也没有痕迹。
 * 也就是「把人拉进项目」这件事有头无尾：能开始，收不了场。
 *
 * 这个探针把闭环的每一段都量一遍，判据全部是用户能看到的东西：
 *   1. 成员列表带「未完成工作项」数量 —— 这个数字必须是真的（用户靠它决定要不要强移）；
 *   2. 他还有活时移除会被拒绝（409，且说清几个），**拒绝时一行数据都不许动**；
 *   3. 确认强制移除后：工作项真的变成「未指派」，并回报改派条数；
 *   4. 移除后不能再给他派活（400 + 让他知道该怎么做），历史工作项还在；
 *   5. 重新加回项目后又能指派（避免"把门焊死"）；
 *   6. 项目负责人不能移除、不能降级；
 *   7. 被加/被移/被改角色的人**各自收到通知**，操作日志里留了 ADD/REMOVE 记录；
 *   8. 界面上「成员」页签真的能看到这些人；普通成员看不到「添加成员」按钮（按钮不许撒谎）。
 *
 * 用法：node e2e/project-members.mjs [baseUrl]
 * 自建 `zz成员团队…/zz成员项目…` + `zzpm…` 临时账号，收尾自己删（删不干净会红）。
 */

import { createRequire } from "node:module";

const BASE = (process.argv[2] || "http://localhost:5173").replace(/\/$/, "");
const API = (process.env.MIMO_API || "http://localhost:8080/api").replace(/\/$/, "");
const PLAYWRIGHT = process.env.PLAYWRIGHT_MODULE || "playwright";
const require_ = createRequire(import.meta.url);
const { chromium } = require_(PLAYWRIGHT);

const STAMP = Date.now().toString().slice(-6);
const ADMIN = { username: "admin", password: "123456" };
const MEMBER = {
  username: `zzpm${STAMP}`,
  password: "123456",
  email: `zzpm${STAMP}@mimo.dev`,
};

const results = [];
function record(name, ok, detail) {
  results.push({ name, ok, detail });
  // 失败详情必须和 FAIL 在同一行：CI 注解只捞以 FAIL 开头的行
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? " — " + detail : ""}`);
}

async function call(method, path, { token, body } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  let payload;
  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
    payload = JSON.stringify(body);
  }
  const res = await fetch(API + path, { method, headers, body: payload });
  const text = await res.text();
  let json = null;
  try {
    json = JSON.parse(text);
  } catch {
    /* 非 JSON */
  }
  return { status: res.status, json, text };
}

async function login(who) {
  const r = await call("POST", "/auth/login", { body: who });
  if (r.json?.code !== 200) throw new Error(`登录失败 ${who.username}: ${r.text.slice(0, 160)}`);
  return { token: r.json.data.token, id: r.json.data.userInfo.id };
}

const SKIP_TOUR = () => {
  try {
    const done = { status: "done", v: 2, at: new Date().toISOString() };
    localStorage.setItem("mimo_tour_state", JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))));
  } catch {
    /* 隐私模式下不可用 */
  }
};

/**
 * 等登录真的落地：token 写进 localStorage、并且已经离开 /login。
 *
 * 第一版用 `waitForURL(/\/$|\/projects/)` 判断，登录页本身也可能瞬时匹配，
 * 结果后面直接 goto 项目页时被路由守卫弹回登录页 —— 界面检查全错在"页面上根本没有那个页签"。
 */
async function loginAs(page, who) {
  await page.goto(`${BASE}/login`, { waitUntil: "domcontentloaded" });
  await page.getByPlaceholder("请输入用户名").fill(who.username);
  await page.getByPlaceholder("请输入密码").fill(who.password);
  await page.getByRole("button", { name: /登\s*录/ }).click();
  await page.waitForFunction(() => !!localStorage.getItem("token"), null, { timeout: 20000 });
  await page.waitForFunction(() => !location.pathname.startsWith("/login"), null, { timeout: 20000 });
}

async function main() {
  const admin = await login(ADMIN);

  // ═══════════ 准备：临时团队 + 项目 + 一个临时成员 ═══════════
  const team = await call("POST", "/teams", {
    token: admin.token,
    body: { name: `zz成员团队${STAMP}`, description: "项目成员闭环探针" },
  });
  if (team.json?.code !== 200) throw new Error("建团队失败: " + team.text.slice(0, 200));
  const teamId = team.json.data.id;

  const project = await call("POST", "/projects", {
    token: admin.token,
    body: { name: `zz成员项目${STAMP}`, key: `ZP${STAMP.slice(-5)}`, teamId, description: "项目成员闭环探针" },
  });
  if (project.json?.code !== 200) throw new Error("建项目失败: " + project.text.slice(0, 200));
  const projectId = project.json.data.id;

  const board = await call("GET", `/board/${projectId}`, { token: admin.token });
  const columnId = board.json?.data?.columns?.[0]?.id;
  if (!columnId) throw new Error("找不到临时项目的看板列");

  const reg = await call("POST", "/auth/register", { body: MEMBER });
  if (reg.json?.code !== 200) throw new Error("注册临时账号失败: " + reg.text.slice(0, 200));
  const member = await login({ username: MEMBER.username, password: MEMBER.password });

  let issueId = null;
  let cleanupOk = true;

  try {
    // 邀请进团队（会自动加入该团队下的项目 —— v2.22.30/BUG-214 的行为）
    const invite = await call("POST", "/teams/invite", {
      token: admin.token,
      body: { teamId, userId: member.id },
    });
    if (invite.json?.code !== 200) throw new Error("邀请临时成员失败: " + invite.text.slice(0, 200));

    // ---------- 1. 列表：能看见人，且「未完成工作项」是真的 ----------
    {
      const list = await call("GET", `/projects/${projectId}/members`, { token: admin.token });
      const rows = list.json?.data || [];
      const row = rows.find((m) => m.userId === member.id);
      record(
        "1a. 项目成员列表能列出刚邀请进来的人",
        !!row && row.username === MEMBER.username,
        `共 ${rows.length} 人：${rows.map((m) => m.username).join("、") || "（空）"}`
      );
      record(
        "1b. 负责人被标出来（前端要显示「项目负责人」）",
        rows.some((m) => m.owner && m.userId === admin.id),
        `owner 行=${rows.filter((m) => m.owner).map((m) => m.username).join("、") || "无"}`
      );
      record("1c. 新人手上没有活时 openIssueCount=0", row?.openIssueCount === 0, `openIssueCount=${row?.openIssueCount}`);
    }

    // ---------- 2. 指派：项目成员可以被派活 ----------
    {
      const created = await call("POST", "/issues", {
        token: admin.token,
        body: {
          projectId,
          type: "TASK",
          title: `成员闭环靶子-${STAMP}`,
          status: "TODO",
          columnId,
          priority: "MEDIUM",
          assigneeId: member.id,
        },
      });
      issueId = created.json?.data?.id || null;
      record(
        "2a. 项目成员可以被指派",
        created.json?.code === 200 && created.json?.data?.assigneeId === member.id,
        `http=${created.status} msg=${(created.json?.message || "").slice(0, 60)}`
      );

      const list = await call("GET", `/projects/${projectId}/members`, { token: admin.token });
      const row = (list.json?.data || []).find((m) => m.userId === member.id);
      record("2b. 派活之后 openIssueCount 变成 1（数字跟着数据走）", row?.openIssueCount === 1, `openIssueCount=${row?.openIssueCount}`);
    }

    // ---------- 3. 移除：有活时拒绝，且一行数据都不动 ----------
    {
      const before = await call("GET", `/issues/${issueId}`, { token: admin.token });
      const del = await call("DELETE", `/projects/${projectId}/members/${member.id}`, { token: admin.token });
      record(
        "3a. 他手上还有未完成工作项时，移除被拒绝（409）",
        del.status === 409 && (del.json?.message || "").includes("未完成的工作项"),
        `http=${del.status} msg=${(del.json?.message || "").slice(0, 80)}`
      );
      record(
        "3b. 拒绝文案里带着真实数量（「还有 1 个」）",
        (del.json?.message || "").includes("还有 1 个"),
        `msg=${(del.json?.message || "").slice(0, 80)}`
      );
      const afterList = await call("GET", `/projects/${projectId}/members`, { token: admin.token });
      const stillThere = (afterList.json?.data || []).some((m) => m.userId === member.id);
      const after = await call("GET", `/issues/${issueId}`, { token: admin.token });
      record(
        "3c. 被拒绝时成员和工作项都没被动过",
        stillThere && after.json?.data?.assigneeId === before.json?.data?.assigneeId,
        `成员还在=${stillThere} 负责人未变=${after.json?.data?.assigneeId === before.json?.data?.assigneeId}`
      );
    }

    // ---------- 4. 强制移除：工作项真的变成未指派 ----------
    {
      const del = await call("DELETE", `/projects/${projectId}/members/${member.id}?force=true`, { token: admin.token });
      const body = del.json?.data || {};
      record(
        "4a. 确认强制移除后能移除成功，并回报改派条数",
        del.json?.code === 200 && body.unassignedCount === 1,
        `http=${del.status} unassignedCount=${body.unassignedCount} openIssueCount=${body.openIssueCount}`
      );
      const issue = await call("GET", `/issues/${issueId}`, { token: admin.token });
      record(
        "4b. 那些工作项真的变成「未指派」（不是只嘴上说说）",
        issue.json?.data?.assigneeId == null,
        `assigneeId=${issue.json?.data?.assigneeId ?? "null"}`
      );
      const list = await call("GET", `/projects/${projectId}/members`, { token: admin.token });
      record(
        "4c. 他不在成员名单里了",
        !(list.json?.data || []).some((m) => m.userId === member.id),
        `剩下 ${(list.json?.data || []).map((m) => m.username).join("、")}`
      );
    }

    // ---------- 5. 移除之后不能再派活（闭环的关键一段） ----------
    {
      const created = await call("POST", "/issues", {
        token: admin.token,
        body: {
          projectId,
          type: "TASK",
          title: `移除后再派活-${STAMP}`,
          status: "TODO",
          columnId,
          priority: "MEDIUM",
          assigneeId: member.id,
        },
      });
      record(
        "5a. 移除后指派给他会被拒绝，并说清该怎么办",
        created.json?.code === 400 && (created.json?.message || "").includes("项目成员"),
        `http=${created.status} msg=${(created.json?.message || "").slice(0, 90)}`
      );
    }

    // ---------- 6. 加回来 → 又能指派（不把门焊死） ----------
    {
      const add = await call("POST", `/projects/${projectId}/members`, {
        token: admin.token,
        body: { userId: member.id, role: "ROLE_MEMBER" },
      });
      record(
        "6a. 可以把他重新加回项目",
        add.json?.code === 200 && add.json?.data?.userId === member.id,
        `http=${add.status} role=${add.json?.data?.role}`
      );
      const again = await call("POST", `/projects/${projectId}/members`, {
        token: admin.token,
        body: { userId: member.id },
      });
      record(
        "6b. 重复添加给的是 409 +「已经在项目里」，而不是悄悄插一行",
        again.status === 409,
        `http=${again.status} msg=${(again.json?.message || "").slice(0, 60)}`
      );
      const created = await call("POST", "/issues", {
        token: admin.token,
        body: {
          projectId,
          type: "TASK",
          title: `加回来再派活-${STAMP}`,
          status: "TODO",
          columnId,
          priority: "MEDIUM",
          assigneeId: member.id,
        },
      });
      record(
        "6c. 加回来之后又能指派给他",
        created.json?.code === 200 && created.json?.data?.assigneeId === member.id,
        `http=${created.status} msg=${(created.json?.message || "").slice(0, 60)}`
      );
      if (created.json?.data?.id) await call("DELETE", `/issues/${created.json.data.id}`, { token: admin.token });
    }

    // ---------- 7. 项目管理员：role 真的算数 ----------
    {
      const setAdmin = await call("PUT", `/projects/${projectId}/members/${member.id}/role`, {
        token: admin.token,
        body: { role: "ADMIN" },
      });
      record(
        "7a. 能把成员设成项目管理员（role 不是摆设）",
        setAdmin.json?.code === 200 && setAdmin.json?.data?.role === "ROLE_ADMIN",
        `http=${setAdmin.status} role=${setAdmin.json?.data?.role}`
      );
      // 他现在是项目管理员：改项目信息应该放行（以前只认团队管理员）
      const upd = await call("PUT", `/projects/${projectId}`, {
        token: member.token,
        body: { name: `zz成员项目${STAMP}（改过）`, description: "项目管理员改的" },
      });
      record(
        "7b. 项目管理员真的能改项目信息（以前只有团队管理员能）",
        upd.json?.code === 200,
        `http=${upd.status} msg=${(upd.json?.message || "").slice(0, 70)}`
      );
      // 但他不能移除负责人
      const del = await call("DELETE", `/projects/${projectId}/members/${admin.id}?force=true`, { token: member.token });
      record(
        "7c. 项目管理员也不能移除项目负责人",
        del.status === 403 && (del.json?.message || "").includes("负责人"),
        `http=${del.status} msg=${(del.json?.message || "").slice(0, 80)}`
      );
      // 负责人不能被降级
      const demote = await call("PUT", `/projects/${projectId}/members/${admin.id}/role`, {
        token: admin.token,
        body: { role: "MEMBER" },
      });
      record(
        "7d. 负责人不能被降级为成员（要换人只能转交项目）",
        demote.status === 403,
        `http=${demote.status} msg=${(demote.json?.message || "").slice(0, 80)}`
      );
      const back = await call("PUT", `/projects/${projectId}/members/${member.id}/role`, {
        token: admin.token,
        body: { role: "MEMBER" },
      });
      record("7e. 能把他再降回普通成员", back.json?.data?.role === "ROLE_MEMBER", `role=${back.json?.data?.role}`);
    }

    // ---------- 8. 通知与审计：事情做完了得有人知道、有地方查 ----------
    {
      const notes = await call("GET", "/notifications?limit=50", { token: member.token });
      const types = (notes.json?.data || []).map((n) => n.type);
      record(
        "8a. 被加进项目的人收到了通知",
        types.includes("PROJECT_MEMBER_ADDED"),
        `最近通知类型=${types.slice(0, 6).join("、") || "（无）"}`
      );
      record("8b. 被移除时他也收到了通知", types.includes("PROJECT_MEMBER_REMOVED"), `类型=${types.join("、")}`);
      record("8c. 角色变化也通知了本人", types.includes("PROJECT_MEMBER_ROLE"), `类型=${types.join("、")}`);

      const audit = await call("GET", `/audit-logs/target?targetType=PROJECT_MEMBER&targetId=${projectId}`, {
        token: admin.token,
      });
      const actions = (audit.json?.data || []).map((a) => a.action);
      record(
        "8d. 操作日志里能查到「谁把谁移出了项目」",
        actions.includes("REMOVE") && actions.includes("ADD"),
        `actions=${actions.join("、") || "（无）"}`
      );
      const detail = (audit.json?.data || []).find((a) => a.action === "REMOVE")?.detail || "";
      record("8e. 那条日志里写着改派了几条", detail.includes("未指派"), `detail=${detail.slice(0, 80)}`);
    }

    // ---------- 9. 界面：成员页签真的在，且按钮不撒谎 ----------
    {
      const browser = await chromium.launch({ headless: true });
      const ctx = await browser.newContext({ viewport: { width: 1280, height: 900 } });
      await ctx.addInitScript(SKIP_TOUR);
      const page = await ctx.newPage();
      try {
        // 管理员视角
        await loginAs(page, ADMIN);
        await page.goto(`${BASE}/projects/${projectId}`, { waitUntil: "domcontentloaded" });
        await page.waitForSelector(".overview__tabs", { timeout: 20000 });
        const tab = page.locator(".overview__tabs .el-tabs__item", { hasText: "成员" }).first();
        const hasTab = (await tab.count()) > 0;
        record("9a. 项目概览里真的有「成员」页签（以前这块界面上不存在）", hasTab, hasTab ? "" : "没找到页签");
        if (hasTab) {
          await tab.click();
          await page.waitForSelector(".members__table", { timeout: 15000 }).catch(() => {});
          const rowsText = await page.locator(".members__table").innerText().catch(() => "");
          record(
            "9b. 页签里能看到成员用户名",
            rowsText.includes(ADMIN.username),
            rowsText.replace(/\s+/g, " ").slice(0, 100)
          );
          record(
            "9c. 列表里写着「未完成工作项」这一列（移除前必须让人看见）",
            rowsText.includes("未完成工作项"),
            ""
          );
          const addBtn = page.getByRole("button", { name: /添加成员/ });
          record("9d. 管理员能看到「添加成员」按钮", (await addBtn.count()) > 0, "");
          record(
            "9e. 负责人那一行不给「移除」按钮，并说明原因",
            rowsText.includes("负责人不能移除"),
            ""
          );
        }

        // 普通成员视角：按钮必须藏起来（不给按了才报错的按钮）
        const page2 = await ctx.newPage();
        await page2.goto(`${BASE}/login`, { waitUntil: "domcontentloaded" });
        await page2.evaluate(() => localStorage.clear());
        await loginAs(page2, MEMBER);
        await page2.goto(`${BASE}/projects/${projectId}`, { waitUntil: "domcontentloaded" });
        await page2.waitForSelector(".overview__tabs", { timeout: 20000 });
        const tab2 = page2.locator(".overview__tabs .el-tabs__item", { hasText: "成员" }).first();
        let memberView = "";
        if ((await tab2.count()) > 0) {
          await tab2.click();
          // 等他真的把名单拉到（表格出现），而不是抢在加载前读一眼"说明文字"
          await page2.waitForSelector(".members__table", { timeout: 20000 }).catch(() => {});
          memberView = await page2.locator(".members").innerText().catch(() => "");
        }
        record(
          "9h. 普通成员也能看到完整名单（名单对成员可见，只是不能改）",
          memberView.includes(ADMIN.username) && memberView.includes(MEMBER.username),
          memberView.replace(/\s+/g, " ").slice(0, 100)
        )
        const addBtn2 = page2.getByRole("button", { name: /添加成员/ });
        record(
          "9f. 普通成员看不到「添加成员」按钮（不能按了才报错）",
          (await addBtn2.count()) === 0,
          `按钮数=${await addBtn2.count()}`
        );
        record(
          "9g. 普通成员看到的是「只有…能调整成员」的说明，而不是空白",
          memberView.includes("只有") && memberView.includes("能调整成员"),
          memberView.replace(/\s+/g, " ").slice(0, 100)
        );
      } finally {
        await browser.close();
      }
    }
  } finally {
    // ---------- 收尾：自己造的项目/团队自己删 ----------
    if (issueId) await call("DELETE", `/issues/${issueId}`, { token: admin.token });
    const delProject = await call("DELETE", `/projects/${projectId}`, { token: admin.token });
    const delTeam = await call("DELETE", `/teams/${teamId}`, { token: admin.token });
    cleanupOk = delProject.json?.code === 200 && delTeam.json?.code === 200;
    record(
      "10. 收尾：临时项目与团队都删干净了",
      cleanupOk,
      `project=${delProject.json?.code} team=${delTeam.json?.code}`
    );
  }

  const passed = results.filter((r) => r.ok).length;
  console.log(`\n成员闭环：${passed}/${results.length} 通过`);
  if (passed !== results.length) {
    console.log("失败项：");
    for (const r of results.filter((x) => !x.ok)) console.log(`  - ${r.name} ${r.detail || ""}`);
    process.exitCode = 1;
  }
}

main().catch((e) => {
  console.error("探针异常：", e?.stack || e?.message || e);
  process.exitCode = 1;
});
