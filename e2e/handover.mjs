/**
 * 离职交接探针（v2.22.39 新增，BUG-233）。
 *
 * 起因：v2.22.38 把「停用 / 删除账号」补上了，但那只是**关掉登录门**。
 * 探针先量了两件没人管的事：
 *   1. 一个已被停用的账号，**还能继续被指派新工作项**（实测 200）—— 卡在他手上永远不会有人动；
 *   2. 他名下已有的未完成工作项**没人接**：删除时只能"改成未指派"，等于把一堆卡丢在地上。
 *
 * 所以这一版要闭的环是「**交接**」：把某人名下的活一次性转给另一个人，并且保证接手人
 * **真的看得见**（不在项目里就先加进项目成员 —— v2.22.37 起能不能进项目看的就是成员表）。
 *
 * 断言分六段：停用后不可指派 / 搜索口径 / 交接的三条护栏 / 交接真的转过去了 /
 * 接手人看得见也能继续干活 / 双方通知 + 审计 + 界面。
 *
 * 用法：node e2e/handover.mjs http://localhost:5173
 */
import { createRequire } from "node:module"

const PLAYWRIGHT = process.env.PLAYWRIGHT_MODULE || "playwright"
const require_ = createRequire(import.meta.url)
const { chromium } = require_(PLAYWRIGHT)

const WEB = (process.argv[2] || "http://localhost:5173").replace(/\/$/, "")
const API = (process.env.MIMO_API || "http://localhost:8080/api").replace(/\/api\/?$/, "")
const STAMP = Date.now().toString().slice(-6)

let pass = 0
let fail = 0
const failures = []

function ok(name, cond, extra = "") {
  if (cond) {
    pass++
    console.log(`  PASS  ${name}${extra ? " — " + extra : ""}`)
  } else {
    fail++
    failures.push(name + (extra ? ` — ${extra}` : ""))
    console.log(`  FAIL  ${name}${extra ? " — " + extra : ""}`)
  }
}

async function api(token, method, path, body) {
  const res = await fetch(`${API}${path}`, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const text = await res.text()
  let json = null
  try { json = text ? JSON.parse(text) : null } catch { /* 非 JSON 不算契约 */ }
  return { status: res.status, body: json, text }
}

async function login(username, password = "123456") {
  const r = await api(null, "POST", "/api/auth/login", { username, password })
  return { ok: r.status === 200 && !!r.body?.data?.token, token: r.body?.data?.token, id: r.body?.data?.userInfo?.id }
}

async function register(name) {
  return api(null, "POST", "/api/auth/register", { username: name, password: "123456", email: `${name}@mimo.dev` })
}

async function loginAs(page, username) {
  await page.goto(`${WEB}/login`, { waitUntil: "domcontentloaded" })
  await page.evaluate(() => localStorage.clear())
  await page.evaluate((u) => localStorage.setItem("mimo_tour_state", "done"), username)
  const r = await api(null, "POST", "/api/auth/login", { username, password: "123456" })
  await page.evaluate((t) => localStorage.setItem("token", t), r.body.data.token)
}

const LEAVER = `zzhv${STAMP}`     // 要离职的人
const HEIR = `zzhr${STAMP}`       // 接手人
const FROZEN = `zzhf${STAMP}`     // 同样被停用的人（不能接手）

async function main() {
  console.log("\n=== 离职交接（v2.22.39）===\n")

  const admin = await login("admin")
  if (!admin.ok) throw new Error("管理员登录失败")

  // ── 准备 ──
  const team = await api(admin.token, "POST", "/api/teams", { name: `zz交接${STAMP}`, description: "离职交接探针" })
  const teamId = team.body?.data?.id
  ok("建临时团队", team.status === 200 && !!teamId, `status=${team.status}`)

  const project = await api(admin.token, "POST", "/api/projects", {
    name: `zz交接项目${STAMP}`, key: `ZH${STAMP.slice(-4)}`, teamId, template: "SCRUM",
  })
  const projectId = project.body?.data?.id
  ok("建临时项目", project.status === 200 && !!projectId, `status=${project.status}`)

  const board = await api(admin.token, "GET", `/api/board/${projectId}`)
  const columnId = board.body?.data?.columns?.[0]?.id
  ok("拿到看板第一列", !!columnId)

  for (const name of [LEAVER, HEIR, FROZEN]) {
    ok(`注册 ${name}`, (await register(name)).status === 200)
    const lo = await login(name)
    await api(admin.token, "POST", "/api/teams/invite", { teamId, userId: lo.id })
    await api(admin.token, "POST", `/api/projects/${projectId}/members`, { userId: lo.id })
  }
  const leaver = await login(LEAVER)
  const heir = await login(HEIR)
  const frozen = await login(FROZEN)
  ok("三个账号都进了团队与项目", !!leaver.id && !!heir.id && !!frozen.id)

  // ── 第一段：他名下两张未完成的卡 ──
  const made = []
  for (const title of ["交接前遗留的卡一", "交接前遗留的卡二"]) {
    const r = await api(admin.token, "POST", "/api/issues", {
      projectId, title, type: "TASK", status: "TODO", priority: "MEDIUM",
      columnId, assigneeId: leaver.id,
    })
    made.push(r.body?.data?.id)
  }
  ok("造两张指派给他的未完成工作项", made.filter(Boolean).length === 2, `ids=${made.join(",")}`)

  // ── 第二段：停用之后不能再接新活（第一件以前没人管的事） ──
  const dis = await api(admin.token, "PUT", `/api/admin/users/${leaver.id}/disable`, { reason: "已离职（探针）" })
  ok("先把他停用", dis.status === 200, `status=${dis.status}`)

  const assignAfterDisable = await api(admin.token, "POST", "/api/issues", {
    projectId, title: "停用之后还想塞给他的活", type: "TASK", status: "TODO",
    priority: "LOW", columnId, assigneeId: leaver.id,
  })
  ok(
    "停用的账号不能再被指派新工作项（以前是 200，卡会永远没人动）",
    assignAfterDisable.status >= 400,
    `http=${assignAfterDisable.status} code=${assignAfterDisable.body?.code} msg=${(assignAfterDisable.body?.message || "").slice(0, 60)}`
  )
  ok(
    "拒绝的时候说清是谁、也指了路（交接）",
    String(assignAfterDisable.body?.message || "").includes("已被停用")
      && String(assignAfterDisable.body?.message || "").includes("交接"),
    assignAfterDisable.body?.message || ""
  )

  // 已经存在的卡：把**别人的**卡改指派给停用的他，也必须被拦住
  // （注意：把卡"再指派给同一个人"是空操作，后端会跳过校验 —— 探针第一版就写错在这里，量到了 200）
  const others = await api(admin.token, "POST", "/api/issues", {
    projectId, title: "另一张属于管理员的卡", type: "TASK", status: "TODO",
    priority: "LOW", columnId, assigneeId: admin.id,
  })
  const reopen = await api(admin.token, "PUT", `/api/issues`, {
    id: others.body?.data?.id, assigneeId: leaver.id,
  })
  ok(
    "把已有工作项改指派给停用的人也会被拒",
    reopen.status >= 400,
    `http=${reopen.status} code=${reopen.body?.code} msg=${(reopen.body?.message || "").slice(0, 50)}`
  )

  // ── 第三段：搜索口径（下拉里不该出现进不来的人） ──
  const searchDefault = await api(admin.token, "GET", `/api/user/search?keyword=${LEAVER}`)
  const inDefault = (searchDefault.body?.data || []).some((u) => u.username === LEAVER)
  ok("默认搜索里没有已停用的人（下拉选不到他，界面不撒谎）", !inDefault, `status=${searchDefault.status}`)

  const searchAll = await api(admin.token, "GET", `/api/user/search?keyword=${LEAVER}&includeDisabled=true`)
  const found = (searchAll.body?.data || []).find((u) => u.username === LEAVER)
  ok("要看历史时可以显式带上已停用的账号", !!found, `status=${searchAll.status}`)
  ok("带上之后 status 字段如实说是 DISABLED", found?.status === "DISABLED", `status=${found?.status}`)

  // ── 第四段：三条护栏 ──
  const self = await api(admin.token, "POST", `/api/admin/users/${leaver.id}/handover`, { toUserId: leaver.id })
  ok("交接给自己被拒（400）", self.status === 400, `http=${self.status} msg=${(self.body?.message || "").slice(0, 40)}`)

  // ── 第五段：真正的交接 ──
  const handover = await api(admin.token, "POST", `/api/admin/users/${leaver.id}/handover`, {
    toUserId: heir.id, moveIssues: true,
  })
  ok("把活交接给接手人成功", handover.status === 200, `http=${handover.status} msg=${(handover.body?.message || "").slice(0, 40)}`)
  ok(
    "交接回报的真实条数就是那两张卡（不是「操作成功」）",
    handover.body?.data?.movedIssueCount === 2,
    `movedIssueCount=${handover.body?.data?.movedIssueCount}`
  )
  ok(
    "还说了交的是哪个项目里的活",
    (handover.body?.data?.projectNames || []).length >= 1,
    (handover.body?.data?.projectNames || []).join(",")
  )
  ok(
    "接手人本来就在项目里时不会重复加（addedProjectCount=0）",
    handover.body?.data?.addedProjectCount === 0,
    `addedProjectCount=${handover.body?.data?.addedProjectCount}`
  )

  // 交给一个同样被停用的人：必须拦住（否则"交接"等于把活丢给另一个进不来的人）
  await api(admin.token, "PUT", `/api/admin/users/${frozen.id}/disable`, { reason: "同样离职（探针）" })
  const toDisabled = await api(admin.token, "POST", `/api/admin/users/${leaver.id}/handover`, { toUserId: frozen.id })
  ok(
    "不能把活交接给另一个已停用的人（那等于没交接）",
    toDisabled.status === 409,
    `http=${toDisabled.status} msg=${(toDisabled.body?.message || "").slice(0, 50)}`
  )

  const detail = await api(admin.token, "GET", `/api/admin/users/${leaver.id}`)
  ok("交接之后他名下不再有未完成工作项", detail.body?.data?.openIssueCount === 0, `openIssueCount=${detail.body?.data?.openIssueCount}`)

  const heirDetail = await api(admin.token, "GET", `/api/admin/users/${heir.id}`)
  ok("接手人名下多出了这两张卡", heirDetail.body?.data?.openIssueCount === 2, `openIssueCount=${heirDetail.body?.data?.openIssueCount}`)

  // 交接前接手人其实已经在项目里（准备阶段加的），所以这一遍看"活真的转了"
  const boardAfter = await api(admin.token, "GET", `/api/board/${projectId}`)
  const allIssues = (boardAfter.body?.data?.columns || []).flatMap((c) => c.issues || [])
  const moved = allIssues.filter((i) => made.includes(i.id))
  ok(
    "看板上那两张卡的指派人已经变成接手人",
    moved.length === 2 && moved.every((i) => i.assigneeId === heir.id),
    moved.map((i) => `${i.id}:${i.assigneeId}`).join(" ")
  )
  ok(
    "卡片上的指派人状态是 ACTIVE（接手人能干活，不是又指给一个进不来的人）",
    moved.every((i) => !i.assigneeStatus || i.assigneeStatus === "ACTIVE"),
    moved.map((i) => i.assigneeStatus).join(" ")
  )

  // 接手人自己能不能打开这个看板 / 处理这些卡（交接不能只是数据库里改了字段）
  const heirBoard = await api(heir.token, "GET", `/api/board/${projectId}`)
  ok("接手人能打开这个项目的看板", heirBoard.status === 200, `http=${heirBoard.status}`)

  const heirMove = await api(heir.token, "PUT", `/api/issues`, { id: made[0], status: "IN_PROGRESS" })
  ok("接手人真的能推进这张卡（交接后他有权处理）", heirMove.status === 200, `http=${heirMove.status} code=${heirMove.body?.code}`)

  // ── 第六段：通知 + 审计 ──
  const nOfLeaver = await api(leaver.token, "GET", "/api/notifications")
  void nOfLeaver // 他被停用了，读接口本来就该 403，这里不断言（账号生命周期那套里有）

  const nOfHeir = await api(heir.token, "GET", "/api/notifications")
  const heirTypes = (nOfHeir.body?.data?.records || nOfHeir.body?.data || []).map((n) => n.type)
  ok("接手人收到「工作交接给你」的通知", heirTypes.includes("HANDOVER_RECEIVED"), heirTypes.slice(0, 6).join(","))

  const audit = await api(admin.token, "GET", "/api/audit-logs?size=50")
  const audits = audit.body?.data?.records || audit.body?.data || []
  const handoverLog = audits.find((a) => a.action === "HANDOVER")
  ok("审计里有一条 HANDOVER（谁把谁的活交给了谁）", !!handoverLog, `actions=${audits.slice(0, 6).map((a) => a.action).join(",")}`)
  ok(
    "那条审计写着真实条数（不是一句「操作成功」）",
    String(handoverLog?.detail || "").includes("工作项"),
    String(handoverLog?.detail || "").slice(0, 70)
  )

  // ── 第七段：接手人不在项目里时，会自动被加进来（否则他看不见这些活） ──
  const outsider = `zzho${STAMP}`
  await register(outsider)
  const outLo = await login(outsider)
  await api(admin.token, "POST", "/api/teams/invite", { teamId, userId: outLo.id })
  // 注意：**没有**把他加进项目成员
  const heir2 = `zzhx${STAMP}`
  await register(heir2)
  const h2 = await login(heir2)
  await api(admin.token, "POST", "/api/teams/invite", { teamId, userId: h2.id })

  // 让 outsoder 担一张活（他得先进项目才能被指派）→ 再把他从成员里移除？简化：直接让他进项目当"离职的人"
  await api(admin.token, "POST", `/api/projects/${projectId}/members`, { userId: outLo.id })
  const lastIssue = await api(admin.token, "POST", "/api/issues", {
    projectId, title: "交给一个还不在项目里的人", type: "TASK", status: "TODO",
    priority: "LOW", columnId, assigneeId: outLo.id,
  })
  ok("造一张属于 outsider 的卡", lastIssue.status === 200, `status=${lastIssue.status}`)

  // 关键设定：**离职的人**（outsider）在这个项目里、有活；**接手人**（h2）不在这个项目里。
  // 两个坑都在这一小段里踩过，记下来：
  //   ① 不能先把"离职的人"移出项目 —— 移除成员会顺手把他的活改成「未指派」，于是没东西可交接；
  //   ② 也不能只"邀请进团队"就以为他不是项目成员 —— v2.22.35 起邀请成员会**回填项目成员**，
  //      所以他其实已经在项目里了，`addedProjectCount` 量到 0 不是没生效，是本来就不需要加。
  // 所以这里显式把他从项目成员里摘掉（他没有活，摘掉不会连带改派）。
  const stripH2 = await api(admin.token, "DELETE", `/api/projects/${projectId}/members/${h2.id}?force=true`)
  ok("把他先从项目成员里摘掉，好让「自动补进来」这条真的被走到", stripH2.status === 200, `http=${stripH2.status}`)
  const preAccess = await api(h2.token, "GET", `/api/board/${projectId}`)
  ok("摘掉之后他真的进不来了（403）—— 这才证明后面的 200 是交接给的", preAccess.status === 403, `http=${preAccess.status}`)

  const handover2 = await api(admin.token, "POST", `/api/admin/users/${outLo.id}/handover`, {
    toUserId: h2.id, moveIssues: true,
  })
  ok("接手人不在项目里时交接也能成功", handover2.status === 200, `http=${handover2.status} msg=${(handover2.body?.message || "").slice(0, 50)}`)
  ok(
    "并且把接手人补进了那个项目（addedProjectCount ≥ 1）",
    (handover2.body?.data?.addedProjectCount || 0) >= 1,
    `addedProjectCount=${handover2.body?.data?.addedProjectCount}`
  )
  ok(
    "这一单也真的转了 1 个工作项过去",
    handover2.body?.data?.movedIssueCount === 1,
    `movedIssueCount=${handover2.body?.data?.movedIssueCount}`
  )
  const h2Board = await api(h2.token, "GET", `/api/board/${projectId}`)
  ok("接手人现在真的能打开这个项目（补进成员表才算数）", h2Board.status === 200, `http=${h2Board.status}`)

  // ── 第八段：界面上有「交接」，而且点得开 ──
  const browser = await chromium.launch({ headless: true })
  const ctx = await browser.newContext()
  const page = await ctx.newPage()
  try {
    await loginAs(page, "admin")
    await page.goto(`${WEB}/admin/users`, { waitUntil: "domcontentloaded" })
    await page.waitForSelector(".user-manage-page", { timeout: 20000 })
    await page.evaluate(() => window.scrollTo(0, 0))
    const bodyText = await page.locator("body").innerText()
    ok("账号管理页打得开", bodyText.includes("停用") && bodyText.includes("删除"))

    const rows = page.locator(".el-table__row")
    const n = await rows.count()
    let handoverBtn = null
    for (let i = 0; i < n; i++) {
      const row = rows.nth(i)
      const text = await row.innerText()
      if (text.includes(OUTSIDER_NAME)) {
        handoverBtn = row.getByRole("button", { name: "交接" })
        ok("有一行是他，并且带「交接」按钮", (await handoverBtn.count()) > 0)
        break
      }
    }
    if (handoverBtn && (await handoverBtn.count()) > 0) {
      await handoverBtn.first().click()
      await page.waitForSelector(".handover", { timeout: 10000 })
      const dlg = await page.locator(".handover").innerText()
      ok("交接弹窗说清「交给谁」「多少个」", dlg.includes("未完成工作项"), dlg.replace(/\s+/g, " ").slice(0, 80))
      ok(
        "弹窗里解释了接手人会被自动加进项目（不然他看不见这些活）",
        dlg.includes("自动") || dlg.includes("加进项目成员"),
        dlg.replace(/\s+/g, " ").slice(0, 120)
      )
      await page.keyboard.press("Escape")
    }
  } finally {
    await browser.close()
  }

  // ── 收尾：把自己造的东西删干净 ──
  await api(admin.token, "DELETE", `/api/projects/${projectId}`)
  await api(admin.token, "DELETE", `/api/teams/${teamId}`)
  for (const uid of [leaver.id, heir.id, frozen.id, outLo.id, h2.id]) {
    await api(admin.token, "DELETE", `/api/admin/users/${uid}?force=true`)
  }
  const after = await api(admin.token, "GET", `/api/admin/users?keyword=zzh&size=100`)
  const left = (after.body?.data?.records || []).filter((u) => u.username.startsWith("zzh") && u.username.endsWith(STAMP))
  ok("收尾：临时账号都清掉了", left.length === 0, `残留=${left.map((u) => u.username).join(",")}`)

  console.log(`\n离职交接：${pass}/${pass + fail} 通过`)
  if (fail) {
    console.log("失败项：")
    failures.forEach((f) => console.log("  - " + f))
    process.exitCode = 1
  }
}

const OUTSIDER_NAME = `zzho${STAMP}`

main().catch((e) => {
  console.error("探针崩了：", e)
  process.exitCode = 1
})
