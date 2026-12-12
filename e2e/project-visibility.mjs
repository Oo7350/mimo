/**
 * 项目级可见性探针（v2.22.37 新增）。
 *
 * 起因：**两套口径并存**。能不能进一个项目，一直看的是 `team_members`；
 * 而 `project_members` 只有首页统计、仪表盘在用。于是 v2.22.35 补上「移除项目成员」之后，
 * 这个动作**不产生任何实际效果** —— 被移除的人只要还在团队里，照样能进项目、照样能被指派。
 *
 * 这一版把口径收到 `project_members`（加上系统管理员 / 项目负责人 / 团队管理员三个必须能管的人），
 * 并且把「项目列表」也一起收 —— 不然会出现"列表里看得见、点进去 403"，那是另一种撒谎。
 *
 * 探针只量用户能看到的事实：
 *   1. 移除前：他能进项目、能看工作项、能看看板、能看迭代，项目列表里也有它；
 *   2. 移除后：以上**全部 403**，项目列表里**没有它**，但**他仍然是团队成员**（团队页还进得去）；
 *   3. 加回来：又能进了（门不是焊死的）；
 *   4. 系统管理员、团队管理员不受影响（这两个人必须永远能管）。
 *
 * 用法：node e2e/project-visibility.mjs http://localhost:5173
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
    console.log(`  ✅ ${name}`)
  } else {
    fail++
    failures.push(name + (extra ? ` — ${extra}` : ""))
    console.log(`  ❌ ${name}${extra ? " — " + extra : ""}`)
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
  try { json = text ? JSON.parse(text) : null } catch { /* 非 JSON 不是契约的一部分 */ }
  return { status: res.status, body: json, text }
}

async function login(username) {
  const r = await api(null, "POST", "/api/auth/login", { username, password: "123456" })
  if (r.status !== 200 || !r.body?.data?.token) {
    throw new Error(`登录失败 ${username}: ${r.status} ${r.text.slice(0, 120)}`)
  }
  return { token: r.body.data.token, id: r.body.data.userInfo?.id }
}

async function main() {
  console.log("\n=== 项目级可见性（v2.22.37）===\n")

  const admin = await login("admin")

  // ── 准备：临时团队 + 项目 + 一个普通成员 ──
  const team = await api(admin.token, "POST", "/api/teams", {
    name: `zz可见性${STAMP}`, description: "项目级可见性探针",
  })
  ok("建临时团队", team.status === 200, `status=${team.status}`)
  const teamId = team.body?.data?.id

  const project = await api(admin.token, "POST", "/api/projects", {
    name: `zz可见性项目${STAMP}`, key: `ZV${STAMP.slice(-4)}`, teamId, template: "SCRUM",
  })
  ok("建临时项目", project.status === 200, `status=${project.status} ${project.text.slice(0, 100)}`)
  const projectId = project.body?.data?.id

  const board = await api(admin.token, "GET", `/api/board/${projectId}`)
  const columnId = board.body?.data?.columns?.[0]?.id

  const memberName = `zzvis${STAMP}`
  const reg = await api(null, "POST", "/api/auth/register", {
    username: memberName, password: "123456", email: `${memberName}@mimo.dev`,
  })
  ok("注册临时成员", reg.status === 200, `status=${reg.status} ${reg.text.slice(0, 100)}`)
  const member = await login(memberName)

  const invite = await api(admin.token, "POST", "/api/teams/invite", { teamId, userId: member.id })
  ok("邀请进团队（同时自动进项目成员）", invite.status === 200, `status=${invite.status} ${invite.text.slice(0, 120)}`)

  const issue = await api(admin.token, "POST", "/api/issues", {
    projectId, title: `zz可见性${STAMP} 的任务`, type: "TASK", status: "TODO",
    priority: "MEDIUM", columnId,
  })
  ok("管理员建一张工作项", issue.status === 200, `status=${issue.status} ${issue.text.slice(0, 120)}`)
  const issueId = issue.body?.data?.id

  // ══════════════ 一、移除前：他确实进得去 ══════════════
  console.log("\n-- 移除前 --")
  const before = {
    project: await api(member.token, "GET", `/api/projects/${projectId}`),
    issues: await api(member.token, "POST", "/api/issues/query", { projectId, page: 1, size: 20 }),
    board: await api(member.token, "GET", `/api/board/${projectId}`),
    sprints: await api(member.token, "GET", `/api/sprints/project/${projectId}`),
    my: await api(member.token, "GET", "/api/projects/my"),
  }
  ok("1a 能看项目详情", before.project.status === 200, `status=${before.project.status}`)
  ok("1b 能看工作项列表", before.issues.status === 200, `status=${before.issues.status}`)
  ok("1c 能看看板", before.board.status === 200, `status=${before.board.status}`)
  ok("1d 能看迭代列表", before.sprints.status === 200, `status=${before.sprints.status}`)
  const myIdsBefore = (before.my.body?.data || []).map((p) => p.id)
  ok("1e 项目列表里有这个项目", myIdsBefore.includes(projectId), `列表=${JSON.stringify(myIdsBefore)}`)

  // ══════════════ 二、移除之后：进不去，但还在团队里 ══════════════
  console.log("\n-- 移除项目成员之后 --")
  const remove = await api(admin.token, "DELETE", `/api/projects/${projectId}/members/${member.id}`)
  ok("2a 移除成功（他没活，不用 force）", remove.status === 200, `status=${remove.status} ${remove.text.slice(0, 120)}`)

  const after = {
    project: await api(member.token, "GET", `/api/projects/${projectId}`),
    issues: await api(member.token, "POST", "/api/issues/query", { projectId, page: 1, size: 20 }),
    board: await api(member.token, "GET", `/api/board/${projectId}`),
    sprints: await api(member.token, "GET", `/api/sprints/project/${projectId}`),
    issueOne: await api(member.token, "GET", `/api/issues/${issueId}`),
    my: await api(member.token, "GET", "/api/projects/my"),
    team: await api(member.token, "GET", `/api/teams/${teamId}`),
    dashboard: await api(member.token, "GET", "/api/dashboard"),
  }
  ok("2b 项目详情 403", after.project.status === 403, `status=${after.project.status}`)
  ok("2c 403 的话要说得清：不是你被踢出团队，是项目进不去",
    /不属于|不是这个项目的成员|无权访问该项目/.test(after.project.body?.message || ""),
    after.project.body?.message)
  ok("2d 工作项列表 403", after.issues.status === 403, `status=${after.issues.status}`)
  ok("2e 看板 403", after.board.status === 403, `status=${after.board.status}`)
  ok("2f 迭代列表 403", after.sprints.status === 403, `status=${after.sprints.status}`)
  ok("2g 单条工作项 403（换条路也进不去）", after.issueOne.status === 403, `status=${after.issueOne.status}`)

  const myIdsAfter = (after.my.body?.data || []).map((p) => p.id)
  ok("2h 项目列表里**不再**出现它（看得见=点得进）",
    !myIdsAfter.includes(projectId), `列表=${JSON.stringify(myIdsAfter)}`)

  ok("2i 但他**还是团队成员**：团队页进得去", after.team.status === 200, `status=${after.team.status}`)
  ok("2j 首页统计不再把这个项目算进去（totalIssues 归零）",
    (after.dashboard.body?.data?.totalIssues ?? -1) === 0,
    `totalIssues=${after.dashboard.body?.data?.totalIssues}`)

  // ══════════════ 三、加回来：门不是焊死的 ══════════════
  console.log("\n-- 加回来 --")
  const readd = await api(admin.token, "POST", `/api/projects/${projectId}/members`, { userId: member.id })
  ok("3a 重新加进项目", readd.status === 200, `status=${readd.status} ${readd.text.slice(0, 120)}`)
  const backProject = await api(member.token, "GET", `/api/projects/${projectId}`)
  const backMy = await api(member.token, "GET", "/api/projects/my")
  ok("3b 又能看项目了", backProject.status === 200, `status=${backProject.status}`)
  ok("3c 项目列表里又出现了", (backMy.body?.data || []).some((p) => p.id === projectId))

  // ══════════════ 四、三个人必须永远能管 ══════════════
  console.log("\n-- 必须放行的三个人 --")
  const adminView = await api(admin.token, "GET", `/api/projects/${projectId}`)
  ok("4a 系统管理员不受影响", adminView.status === 200, `status=${adminView.status}`)

  // 团队管理员：他不在项目成员表里，但他是这个团队的管理员 —— 必须能管
  const again = await api(admin.token, "DELETE", `/api/projects/${projectId}/members/${member.id}`)
  ok("4b 再次移除（为下一步腾位置）", again.status === 200, `status=${again.status}`)
  const memberViewAgain = await api(member.token, "GET", `/api/projects/${projectId}`)
  ok("4c 移除后确实进不去", memberViewAgain.status === 403, `status=${memberViewAgain.status}`)

  const setAdmin = await api(admin.token, "PUT", `/api/teams/${teamId}/members/${member.id}/set-admin`)
  ok("4d 把他设成团队管理员", setAdmin.status === 200, `status=${setAdmin.status} ${setAdmin.text.slice(0, 100)}`)
  const asTeamAdmin = await api(member.token, "GET", `/api/projects/${projectId}`)
  ok("4e 团队管理员即使不在项目成员表里也能进（要管得着）",
    asTeamAdmin.status === 200, `status=${asTeamAdmin.status} ${asTeamAdmin.body?.message || ""}`)

  const unsetAdmin = await api(admin.token, "PUT", `/api/teams/${teamId}/members/${member.id}/unset-admin`)
  ok("4f 取消团队管理员", unsetAdmin.status === 200, `status=${unsetAdmin.status}`)
  const afterUnset = await api(member.token, "GET", `/api/projects/${projectId}`)
  ok("4g 只是团队成员、不在项目里 → 又进不去了", afterUnset.status === 403, `status=${afterUnset.status}`)

  // ══════════════ 五、界面：项目列表不再撒谎 ══════════════
  console.log("\n-- 界面 --")
  const browser = await chromium.launch()
  const page = await browser.newPage({ viewport: { width: 1440, height: 900 } })
  try {
    // 让他"不在项目里"再看列表页
    await api(admin.token, "DELETE", `/api/projects/${projectId}/members/${member.id}`)
    const login2 = await login(memberName)
    await page.goto(`${WEB}/login`, { waitUntil: "load", timeout: 60000 })
    await page.evaluate((tk) => {
      localStorage.setItem("token", tk)
      const d = { status: "done", v: 2, at: new Date().toISOString() }
      localStorage.setItem("mimo_tour_state", JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))))
    }, login2.token)
    await page.goto(`${WEB}/projects`, { waitUntil: "load", timeout: 60000 })
    await page.waitForTimeout(1800)
    const listText = await page.locator("body").innerText()
    ok("5a 项目列表页上找不到这个项目（不会点进去 403）",
      !listText.includes(`zz可见性项目${STAMP}`), listText.slice(0, 120).replace(/\n/g, " | "))
    ok("5b 页面没有因为过滤而崩（还是那个列表页）",
      await page.locator(".project-list, .projects-page, .page-container, main").count() > 0,
      page.url())
  } finally {
    await page.close()
    await browser.close()
  }

  // ══════════════ 自清理 ══════════════
  console.log("\n-- 自清理 --")
  if (issueId) await api(admin.token, "DELETE", `/api/issues/${issueId}`)
  const delProj = await api(admin.token, "DELETE", `/api/projects/${projectId}`)
  ok("清掉临时项目", delProj.status === 200, `status=${delProj.status}`)
  const delTeam = await api(admin.token, "DELETE", `/api/teams/${teamId}`)
  ok("清掉临时团队", delTeam.status === 200, `status=${delTeam.status}`)

  console.log(`\n结果：${pass} 通过 / ${fail} 失败（共 ${pass + fail} 条）`)
  if (fail > 0) {
    console.log("失败项：")
    failures.forEach((f) => console.log("  - " + f))
    process.exit(1)
  }
}

main().catch((e) => {
  console.error("探针自己崩了：", e)
  process.exit(1)
})
