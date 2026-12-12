/**
 * 普通成员主流程走查（v2.22.31）。
 *
 * 为什么单独加这一套：仓库里 17 套用例用的账号是 `admin`（系统管理员）和 `zhangsan` / `lisi`
 * （**在开发库里都是团队管理员**）—— 也就是说"普通成员"这条路一直是用"管理者账号"验证的。
 * v2.22.30 就是这么翻车的：审批页加了 `requiresManager`，本机绿（本机 lisi 是团队管理员），
 * CI 新库红（新库里 lisi 是普通成员）。所以"普通成员走一遍主流程"要成为一条**固定**的用例。
 *
 * 它自己造账号、自己造数据、自己删（本仓库的规矩）：
 *   1. 注册 `zzmember<时间戳>` → 管理员把他邀请进团队 1（普通成员角色）；
 *   2. 管理员在本项目里造两张卡：一张**指派给他**（给他"我的任务"用），一张**指派给管理员自己**
 *      （用来验"普通成员删不掉别人的卡"）；
 *   3. 他以普通成员身份登录，走：工作台 → 项目 → 看板 → 新建任务 → 详情里评论 → 提交验收
 *      → 收件箱 → 日历 → 团队页（没有「邀请成员」可用入口）；
 *   4. 用接口验四条"不该能做"的事（全员视角 / 邀请成员 / 删别人的卡 / 手打管理页），
 *      再看一眼别人那张卡的详情里**数不数得到「删除」按钮**（界面和后端一个口径）；
 *   5. 删掉自己刚建的那张（应该成功），收尾再删管理员造的两张，断言真的都没了。
 *
 * 断言 22 条。跑法：node e2e/member-flow.mjs http://localhost:5173
 */
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || "playwright");

const BASE = process.argv[2] || "http://localhost:5173";
// 加 /api：本文件所有接口调用都写成 `/auth/...` 这种相对路径（和 cross-team-guard 一个口径）
const API = (process.env.MIMO_API || "http://localhost:8080/api").replace(/\/$/, "");
const ADMIN = { username: "admin", password: "123456" };

const STAMP = Date.now().toString().slice(-6);
const PLAIN = {
  username: `zzmember${STAMP}`,
  password: "123456",
  email: `zzmember${STAMP}@mimo.dev`,
};
const TITLE_OWN = `走查任务·我的${STAMP}`;
const TITLE_OTHER = `走查任务·别人的${STAMP}`;

let passed = 0;
let failed = 0;
function check(name, ok, detail) {
  console.log(`${ok ? "PASS" : "FAIL"}  ${name}${detail ? " — " + detail : ""}`);
  if (ok) passed++;
  else failed++;
}

// ---------- 接口杂活（node 侧，不走浏览器） ----------
async function api(method, path, body, token) {
  const res = await fetch(`${API}${path}`, {
    method,
    headers: { "Content-Type": "application/json", ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  });
  const json = await res.json().catch(() => null);
  return { http: res.status, code: json?.code, message: json?.message || json?.msg, data: json?.data };
}

const adminLogin = await api("POST", "/auth/login", ADMIN);
const adminToken = adminLogin.data?.token;
if (!adminToken) {
  console.error("拿不到管理员 token，停在这里（CI 上说明后端没起来或 admin 没建出来）");
  process.exit(1);
}

// 1) 造账号并邀请进团队 1
const reg = await api("POST", "/auth/register", {
  username: PLAIN.username,
  password: PLAIN.password,
  email: PLAIN.email,
});
const plainLogin0 = await api("POST", "/auth/login", PLAIN);
const plainId = plainLogin0.data?.userInfo?.id;
const invited = await api(
  "POST",
  "/teams/invite",
  { teamId: 1, userId: plainId, role: "ROLE_MEMBER" },
  adminToken,
);
console.log(
  `准备：${PLAIN.username}（id=${plainId}）注册 code=${reg.code} 邀请 code=${invited.code}${
    invited.code === 1104 ? "（已在团队里）" : ""
  }`,
);
if (plainId == null) {
  console.error(`造不出普通成员账号：${JSON.stringify(reg).slice(0, 200)}`);
  process.exit(1);
}

// 2) 管理员造两张卡：一张给他，一张给自己
const board = await api("GET", "/board/1", null, adminToken);
const columns = board.data?.columns || [];
const col = columns.find((c) => !c.isTerminal && c.name.includes("进行中")) || columns.find((c) => !c.isTerminal);
if (!col) {
  console.error("项目 1 没有可用的非终态列，停在这里");
  process.exit(1);
}
const mkIssue = (title, assigneeId, status) =>
  api(
    "POST",
    "/issues",
    {
      projectId: 1,
      title,
      type: "TASK",
      priority: "MEDIUM",
      assigneeId,
      columnId: col.id,
      status,
    },
    adminToken,
  );
const issueOwn = await mkIssue(TITLE_OWN, plainId, "TODO");
const issueOther = await mkIssue(TITLE_OTHER, adminLogin.data.userInfo.id, "TODO");
console.log(
  `准备：造卡 ${issueOwn.data?.issueKey}（指派给 ${PLAIN.username}）/ ${issueOther.data?.issueKey}（指派给 admin）`,
);

const cleanup = async () => {
  const codes = [];
  for (const id of [issueOwn.data?.id, issueOther.data?.id].filter(Boolean)) {
    const r = await api("DELETE", `/issues/${id}`, null, adminToken);
    codes.push(`${id}→${r.code}`);
  }
  console.log(`\n收尾删掉走查卡片：${codes.join(" ") || "（没造出来，跳过）"}`);
};

// ---------- 浏览器 ----------
const tourSkip = () => {
  const done = { status: "done", v: 2, at: new Date().toISOString() };
  localStorage.setItem("mimo_tour_state", JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))));
};

const browser = await chromium.launch({ headless: true });
const context = await browser.newContext({ viewport: { width: 1440, height: 960 } });
await context.addInitScript(tourSkip);
const page = await context.newPage();
page.setDefaultTimeout(25000);

try {
  // ---------- 1. 登录 ----------
  await page.goto(`${BASE}/login`, { waitUntil: "domcontentloaded" });
  await page.getByPlaceholder("请输入用户名").fill(PLAIN.username);
  await page.getByPlaceholder("请输入密码").fill(PLAIN.password);
  await page.getByRole("button", { name: /登\s*录/ }).click();
  await page.waitForURL((u) => !u.pathname.startsWith("/login"), { timeout: 20000 });
  await page.waitForTimeout(1800);
  check("普通成员能登录并进到工作台", new URL(page.url()).pathname === "/", page.url().replace(BASE, ""));

  // ---------- 2. 身份：不该有的徽标与切换 ----------
  const badgeCount = await page.locator(".mimo-header__user .admin-badge").count();
  const scopeCount = await page.locator(".admin-scope").count();
  check(
    "顶栏没有管理员徽标、没有「我的/全员」切换",
    badgeCount === 0 && scopeCount === 0,
    `徽标=${badgeCount} 切换=${scopeCount}`,
  );

  // ---------- 3. 侧边栏：管理入口一个都不该有 ----------
  const sidebarText = await page.locator(".el-menu, .mimo-sidebar, aside").first().innerText().catch(() => "");
  const adminEntries = ["等级管理", "角色权限", "操作审计", "Webhook", "邮件发送日志", "审批管理"];
  const leaked = adminEntries.filter((label) => sidebarText.includes(label));
  check("侧边栏没有管理类入口", leaked.length === 0, leaked.length ? `漏了：${leaked.join("/")}` : "6 个入口都没出现");
  const memberEntries = ["工作台", "项目", "团队"];
  const missing = memberEntries.filter((label) => !sidebarText.includes(label));
  check("侧边栏有他要用的入口（工作台/项目/团队）", missing.length === 0, missing.length ? `缺：${missing.join("/")}` : "三个都在");

  // ---------- 4. 工作台能看到被指派的卡 ----------
  const mineVisible = await page.locator(`text=${TITLE_OWN}`).count();
  check("工作台「我的任务」里能看到指派给自己的卡", mineVisible > 0, `命中 ${mineVisible} 处`);

  // ---------- 5. 项目列表 → 看板 ----------
  await page.goto(`${BASE}/projects`, { waitUntil: "domcontentloaded" });
  await page.waitForTimeout(1600);
  // .list-card 是 ProjectList.vue 里真实的卡片类名（v2.22.31：第一版写的是 .project-card，量到 0 张，
  // 差点当成"普通成员看不到项目"报上去 —— 尺子自己的错，先量再改）
  const projectCards = await page.locator(".project-list__grid .list-card").count();
  check("项目列表能看到自己的项目", projectCards > 0, `卡片=${projectCards}`);

  await page.goto(`${BASE}/projects/1/board`, { waitUntil: "domcontentloaded" });
  await page.waitForSelector(".board__column, .board-column", { timeout: 15000 });
  await page.waitForTimeout(1200);
  const cols = await page.locator(".board__column, .board-column").count();
  check("看板能看到列", cols > 0, `列=${cols}`);

  // ---------- 6. 用界面新建一张任务 ----------
  let createdId = null;
  try {
    const title = `走查自建${STAMP}`;
    await page.locator("#create-task-btn").click({ force: true });
    const dialog = page.locator(".el-dialog:visible").last();
    await dialog.waitFor({ state: "visible", timeout: 8000 });
    await dialog.locator('input[placeholder*="标题"]').first().fill(title);
    await dialog.getByRole("button", { name: /^创\s*建$/ }).first().click({ force: true });
    await page.waitForTimeout(2200);
    const shown = await page.locator(`text=${title}`).count();
    // 看板列里的卡是精简视图（没有 assigneeId），真值去详情接口拿
    const found = await page.evaluate(async (want) => {
      const t = localStorage.getItem("token");
      const b = await (await fetch("/api/board/1", { headers: { Authorization: "Bearer " + t } })).json();
      const all = (b?.data?.columns || []).flatMap((c) => c.issues || []);
      const hit = all.find((i) => i.title === want);
      if (!hit) return null;
      const d = await (await fetch(`/api/issues/${hit.id}`, { headers: { Authorization: "Bearer " + t } })).json();
      return d?.data || hit;
    }, title);
    createdId = found?.id || null;
    const assignee = found?.assigneeId ?? null;
    // 口径：新卡要么未指派（详情里会出现「认领」），要么直接是自己；只要不是"指派给别人"就算对
    const assigneeOk = assignee === null || Number(assignee) === plainId;
    check(
      "普通成员能在看板上新建任务（负责人不是别人）",
      shown > 0 && createdId != null && assigneeOk,
      `卡片可见=${shown > 0} id=${createdId} 负责人=${assignee === null ? "未指派" : found?.assigneeName || assignee}`,
    );
  } catch (e) {
    check("普通成员能在看板上新建任务（并且默认自己负责）", false, String(e).slice(0, 160));
  }

  // ---------- 7. 详情抽屉：改状态 / 评论 / 提交验收 ----------
  if (createdId) {
    await page.goto(`${BASE}/projects/1/board?issue=${createdId}`, { waitUntil: "domcontentloaded" });
    await page.waitForTimeout(1800);
    const dialog = page.locator(".el-dialog:visible").last();
    await dialog.waitFor({ state: "visible", timeout: 10000 }).catch(() => {});
    // 弹窗头部写的是「编辑任务」，卡标题在第一个输入框里 —— 第一版读头部，量出来永远是「编辑任务」
    const headText = await page.locator(".el-dialog__title:visible").first().innerText().catch(() => "");
    const titleInForm = await dialog.locator('input[placeholder*="标题"]').first().inputValue().catch(() => "");
    check(
      "深链能打开自己那张卡的详情",
      headText.length > 0 && titleInForm.includes("走查自建"),
      `头部「${headText.slice(0, 12)}」标题框「${titleInForm.slice(0, 20)}」`,
    );

    // 评论在「评论」标签页里（切页用 .el-tabs__item，比 getByRole('tab') 稳）
    const clickTab = async (label) => {
      const tab = dialog.locator(".el-tabs__item", { hasText: label }).first();
      if ((await tab.count()) > 0) {
        await tab.click({ force: true });
        await page.waitForTimeout(600);
      }
    };
    await clickTab(/评论/);
    const textarea = page.locator('.el-textarea__inner[placeholder*="评论"]:visible').last();
    const hasComment = (await textarea.count()) > 0;
    let commentOk = false;
    let commentDetail = "没有评论输入框";
    if (hasComment) {
      const content = `走查评论 ${STAMP}`;
      await textarea.fill(content);
      await page.getByRole("button", { name: /发送/ }).last().click({ force: true });
      await page.waitForTimeout(1800);
      const shown = await page.locator(`text=${content}`).count();
      const list = await api("GET", `/comments/issue/${createdId}`, null, adminToken);
      const has = (Array.isArray(list.data) ? list.data : list.data?.records || []).some((c) =>
        String(c.content || "").includes(content),
      );
      commentOk = shown > 0 && has;
      commentDetail = `界面可见=${shown > 0} 接口有=${has}`;
    }
    check("普通成员能对自己的卡发表评论", commentOk, commentDetail);

    // 提交验收在「验收」标签页里（自己负责的卡应该能点）
    await clickTab(/验收/);
    const reviewBtn = page.getByRole("button", { name: /提交验收/ }).first();
    const hasReview = (await reviewBtn.count()) > 0;
    let reviewOk = false;
    let reviewDetail = "没有「提交验收」按钮";
    if (hasReview) {
      await reviewBtn.click({ force: true });
      await page.waitForTimeout(900);
      const box = page.locator(".el-dialog:visible").last();
      const ta = box.locator('textarea[placeholder*="说明完成内容"]').last();
      if ((await ta.count()) > 0) await ta.fill("走查自测通过");
      await box.getByRole("button", { name: /^提交验收$/ }).last().click({ force: true });
      await page.waitForTimeout(1800);
      const reviews = await api("GET", `/issues/${createdId}/reviews`, null, adminToken);
      const list = Array.isArray(reviews.data) ? reviews.data : reviews.data?.records || [];
      reviewOk = list.length > 0;
      reviewDetail = `按钮=${hasReview} 验收记录=${list.length} 条`;
    }
    check("普通成员能对自己负责的卡提交验收", reviewOk, reviewDetail);
  } else {
    check("深链能打开自己那张卡的详情", false, "上一步没造出卡，跳过");
    check("普通成员能对自己的卡发表评论", false, "上一步没造出卡，跳过");
    check("普通成员能对自己负责的卡提交验收", false, "上一步没造出卡，跳过");
  }

  // ---------- 8. 收件箱 / 日历 / 团队 ----------
  // 路由是 /email/inbox（写 /inbox 会撞 catch-all，被弹回首页 —— 第一版就是这么红的）
  await page.goto(`${BASE}/email/inbox`, { waitUntil: "domcontentloaded" }).catch(() => {});
  await page.waitForTimeout(1600);
  const inboxPath = new URL(page.url()).pathname;
  const inboxHasBody = (await page.locator("body").innerText()).length > 80;
  check("收件箱能打开（不是白屏）", inboxPath.startsWith("/email/inbox") && inboxHasBody, `${inboxPath} 文本长度=${(await page.locator("body").innerText()).length}`);

  await page.goto(`${BASE}/calendar`, { waitUntil: "domcontentloaded" }).catch(() => {});
  await page.waitForTimeout(1600);
  const calendarGrid = await page.locator(".calendar-page").count();
  const calTitle = await page.locator(".cal-title").first().innerText().catch(() => "");
  check("日历能打开并渲染出日历本体", calendarGrid > 0 && calTitle.length > 0,
    `容器=${calendarGrid} 标题「${calTitle.slice(0, 20)}」`);

  await page.goto(`${BASE}/teams`, { waitUntil: "domcontentloaded" }).catch(() => {});
  await page.waitForTimeout(1600);
  const teamBody = await page.locator("body").innerText();
  const seesTeam = teamBody.includes("Mimo") || teamBody.includes("团队");
  const inviteCtl = await page.locator('button:has-text("邀请")').count();
  check("团队页能看到团队与成员", seesTeam, `页面文本长度=${teamBody.length}`);
  check("团队页上「邀请成员」入口对普通成员不可用（按钮不存在或禁用）", inviteCtl === 0, `邀请按钮=${inviteCtl}`);

  // ---------- 9. 四条"不该能做"的（接口真值） ----------
  const token = await page.evaluate(() => localStorage.getItem("token"));

  const othersIssue = issueOther.data?.id;
  const delOther = othersIssue ? await api("DELETE", `/issues/${othersIssue}`, null, token) : { code: "无卡" };
  check(
    "删不掉别人的卡（接口拒绝，不是静默成功）",
    String(delOther.code) !== "200",
    `DELETE /issues/${othersIssue} → code=${delOther.code} ${delOther.message || ""}`,
  );

  // 同一把尺子的另一半：自己负责的卡应该删得掉（不然上面那条 403 可能只是"全都删不了"）
  if (createdId) {
    const delOwn = await api("DELETE", `/issues/${createdId}`, null, token);
    check(
      "删得掉自己负责的卡（同一个接口，人不一样结果就不一样）",
      String(delOwn.code) === "200",
      `DELETE /issues/${createdId} → code=${delOwn.code} ${delOwn.message || ""}`,
    );
    createdId = null; // 已经没了，收尾不用再删
  } else {
    check("删得掉自己负责的卡（同一个接口，人不一样结果就不一样）", false, "前面没造出卡，跳过");
  }

  // 界面上也不该给他这个按钮：别人那张卡的详情里，"删除"应该一个都数不到
  if (issueOther.data?.id) {
    await page.goto(`${BASE}/projects/1/board?issue=${issueOther.data.id}`, { waitUntil: "domcontentloaded" });
    await page.waitForTimeout(2000);
    const delButtons = await page.locator('.el-dialog:visible button:has-text("删除")').count();
    check(
      "别人那张卡的详情里不给「删除」按钮（界面不撒谎）",
      delButtons === 0,
      `删除按钮=${delButtons}`,
    );
  } else {
    check("别人那张卡的详情里不给「删除」按钮（界面不撒谎）", false, "没造出别人的卡，跳过");
  }

  const invite = await api("POST", "/teams/invite", { teamId: 1, userId: plainId, role: "ROLE_MEMBER" }, token);
  check("普通成员不能邀请成员（除非他是团队管理员）", String(invite.code) !== "200", `POST /teams/invite → code=${invite.code} ${invite.message || ""}`);

  const team = await api("GET", "/workbench/team", null, token);
  check("拿不到全员视角（/workbench/team 被拒并带说明）", String(team.code) !== "200" && !!team.message, `code=${team.code} ${team.message || ""}`);

  await page.goto(`${BASE}/admin/roles`, { waitUntil: "domcontentloaded" }).catch(() => {});
  await page.waitForTimeout(1500);
  const rolesPath = new URL(page.url()).pathname;
  check("手打 /admin/roles 会被弹回工作台", rolesPath !== "/admin/roles", `落在 ${rolesPath}`);
} finally {
  // ---------- 10. 收尾：自己造的卡自己删，并断言真的没了 ----------
  await cleanup();
  const stillThere = await api("GET", "/issues/" + (issueOwn.data?.id ?? 0), null, adminToken);
  check(
    "收尾后走查卡片确实不在了（不给自己留残渣）",
    String(stillThere.code) !== "200",
    `GET /issues/${issueOwn.data?.id} → code=${stillThere.code}`,
  );
  console.log(`\n=== ${passed}/${passed + failed} 通过 ===`);
  console.log(`普通成员账号（清理用）：${PLAIN.username}`);
  await context.close();
  await browser.close();
  if (failed > 0) process.exitCode = 1;
}
