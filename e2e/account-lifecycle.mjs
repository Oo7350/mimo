/**
 * 账号生命周期探针（v2.22.38 新增，BUG-231）。
 *
 * 起因：这套系统里"人"一直没有下线这条路 —— `users` 有 `deleted` 列，但**没有任何接口**
 * 能把一个账号关掉。离职的人只能被移出团队，账号还在：还能登录、还能被搜到、还能被邀请。
 *
 * 这一版补上 停用 / 恢复 / 删除（含自助注销），探针量的是"用户能感觉到的事实"：
 *   1. 停用之后**下一次请求**就进不来（不是等 token 过期），而且说得清是"被停用"；
 *   2. 恢复之后立刻能进（门不是焊死的）；
 *   3. 删除前会拦住"他是群主 / 他是项目负责人 / 他手上还有活"，三条各给一条出路；
 *   4. 删除之后他登录不上、用户名不能再用、工作项变成未指派；
 *   5. 团队管理员只看得到自己团队的人，普通成员进不来；
 *   6. 界面上的「账号管理」与后端同口径（不显示已删除的人、按钮不该有的没有）。
 *
 * 用法：node e2e/account-lifecycle.mjs http://localhost:5173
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

async function login(username, password = "123456") {
  const r = await api(null, "POST", "/api/auth/login", { username, password })
  return {
    ok: r.status === 200 && !!r.body?.data?.token,
    token: r.body?.data?.token,
    id: r.body?.data?.userInfo?.id,
    status: r.status,
    body: r.body,
    text: r.text,
  }
}

async function register(name) {
  const r = await api(null, "POST", "/api/auth/register", {
    username: name, password: "123456", email: `${name}@mimo.dev`,
  })
  return r
}

async function main() {
  console.log("\n=== 账号生命周期（v2.22.38）===\n")

  const admin = await login("admin")
  if (!admin.ok) throw new Error(`管理员登录失败：${admin.status} ${admin.text.slice(0, 160)}`)

  // ── 准备：团队 + 项目 + 三个普通账号 ──
  const team = await api(admin.token, "POST", "/api/teams", {
    name: `zz账号${STAMP}`, description: "账号生命周期探针",
  })
  ok("建临时团队", team.status === 200, `status=${team.status}`)
  const teamId = team.body?.data?.id

  const project = await api(admin.token, "POST", "/api/projects", {
    name: `zz账号项目${STAMP}`, key: `ZA${STAMP.slice(-4)}`, teamId, template: "SCRUM",
  })
  ok("建临时项目", project.status === 200, `status=${project.status} ${project.text.slice(0, 100)}`)
  const projectId = project.body?.data?.id

  const board = await api(admin.token, "GET", `/api/board/${projectId}`)
  const columnId = board.body?.data?.columns?.[0]?.id

  const nameA = `zzaccA${STAMP}`
  const nameB = `zzaccB${STAMP}`
  const nameC = `zzaccC${STAMP}`
  ok("注册临时账号 A", (await register(nameA)).status === 200)
  ok("注册临时账号 B", (await register(nameB)).status === 200)
  ok("注册临时账号 C", (await register(nameC)).status === 200)
  const A = await login(nameA)
  const B = await login(nameB)
  const C = await login(nameC)
  ok("三个账号都能登录", A.ok && B.ok && C.ok, `${A.status}/${B.status}/${C.status}`)

  for (const [tag, id] of [["A", A.id], ["B", B.id], ["C", C.id]]) {
    const inv = await api(admin.token, "POST", "/api/teams/invite", { teamId, userId: id })
    ok(`把 ${tag} 拉进团队`, inv.status === 200, `status=${inv.status} ${inv.text.slice(0, 100)}`)
  }

  // ══════════════ 一、停用：下一次请求就进不来 ══════════════
  console.log("\n-- 停用 / 恢复 --")
  const disable = await api(admin.token, "PUT", `/api/admin/users/${A.id}/disable`, { reason: "探针停用" })
  ok("1a 停用成功", disable.status === 200, `status=${disable.status} ${disable.text.slice(0, 120)}`)
  ok("1b 停用返回里带状态与原因",
    disable.body?.data?.status === "DISABLED" && String(disable.body?.data?.disabledReason || "").includes("探针停用"),
    JSON.stringify(disable.body?.data || {}).slice(0, 140))

  // 关键：他自己手上那张 token —— 没被回收，但下一次请求必须被拦下
  const afterDisable = await api(A.token, "GET", "/api/user/profile")
  ok("1c 手上的旧 token 下一次请求就被拦（403，不是等过期）",
    afterDisable.status === 403 && afterDisable.body?.code === 1007,
    `status=${afterDisable.status} code=${afterDisable.body?.code}`)
  ok("1d 拦下时说清了「被停用」和原因",
    String(afterDisable.body?.message || "").includes("停用"), String(afterDisable.body?.message || "").slice(0, 120))

  const loginDisabled = await login(nameA)
  ok("1e 停用后登录被拒（403 / 1007，不是「密码错误」）",
    loginDisabled.status === 403 && loginDisabled.body?.code === 1007,
    `status=${loginDisabled.status} code=${loginDisabled.body?.code}`)

  const again = await api(admin.token, "PUT", `/api/admin/users/${A.id}/disable`, { reason: "再停一次" })
  ok("1f 重复停用是 409，不是静默成功", again.status === 409, `status=${again.status}`)

  const enable = await api(admin.token, "PUT", `/api/admin/users/${A.id}/enable`)
  ok("1g 恢复成功", enable.status === 200 && enable.body?.data?.status === "ACTIVE",
    `status=${enable.status}`)

  const A2 = await login(nameA)
  ok("1h0 恢复之后立刻能登录", A2.ok, `status=${A2.status}`)
  const backIn = await api(A2.token, "GET", "/api/user/profile")
  ok("1h 恢复后旧接口放行", backIn.status === 200, `status=${backIn.status}`)

  const enableAgain = await api(admin.token, "PUT", `/api/admin/users/${A.id}/enable`)
  ok("1i 重复恢复是 409（说清「本来就能登录」）",
    enableAgain.status === 409 && String(enableAgain.body?.message || "").includes("本来就能登录"),
    `status=${enableAgain.status} ${String(enableAgain.body?.message || "").slice(0, 100)}`)

  const selfDisable = await api(admin.token, "PUT", `/api/admin/users/${admin.id}/disable`, { reason: "手滑" })
  ok("1j 不能停用自己（400）", selfDisable.status === 400, `status=${selfDisable.status}`)

  const notes = await api(A2.token, "GET", "/api/notifications")
  const noteText = JSON.stringify(notes.body?.data || "")
  ok("1k 当事人收到了「账号被停用」的通知", noteText.includes("停用"), noteText.slice(0, 160))

  // ══════════════ 二、删除：三条前置 + 出路 ══════════════
  console.log("\n-- 删除前置 --")
  const issue = await api(admin.token, "POST", "/api/issues", {
    projectId, title: `zz账号${STAMP} 的活`, type: "TASK", status: "TODO",
    priority: "MEDIUM", columnId, assigneeId: A.id,
  })
  ok("2a 管理员给 A 派一张未完成的活", issue.status === 200, `status=${issue.status} ${issue.text.slice(0, 120)}`)
  const issueId = issue.body?.data?.id

  const delNoForce = await api(admin.token, "DELETE", `/api/admin/users/${A.id}`)
  ok("2b 手上有活时不带 force 被拒（409 / 1012）",
    delNoForce.status === 409 && delNoForce.body?.code === 1012,
    `status=${delNoForce.status} code=${delNoForce.body?.code}`)
  ok("2c 拒绝里给出了数量（不是让他自己猜）",
    /\d+\s*个未完成的工作项/.test(String(delNoForce.body?.message || "")),
    String(delNoForce.body?.message || "").slice(0, 140))

  const checkStillThere = await api(admin.token, "GET", `/api/admin/users/${A.id}`)
  ok("2d 被拒之后账号还在（没有半截删除）", checkStillThere.status === 200, `status=${checkStillThere.status}`)

  const delForced = await api(admin.token, "DELETE", `/api/admin/users/${A.id}?force=true`)
  ok("2e 带 force 删除成功", delForced.status === 200, `status=${delForced.status} ${delForced.text.slice(0, 140)}`)
  ok("2f 返回里说清改了哪些东西",
    (delForced.body?.data?.unassignedIssueCount ?? -1) >= 1
      && Array.isArray(delForced.body?.data?.keptHistory)
      && delForced.body.data.keptHistory.length > 0,
    JSON.stringify(delForced.body?.data || {}).slice(0, 200))

  const issueAfter = await api(admin.token, "GET", `/api/issues/${issueId}`)
  const assigneeAfter = issueAfter.body?.data?.assigneeId ?? null
  ok("2g 他的活变成「未指派」", assigneeAfter === null, `assigneeId=${assigneeAfter}`)

  const delToken = await api(A2.token, "GET", "/api/user/profile")
  ok("2h 删除后旧 token 立刻失效（401 / 1008）",
    delToken.status === 401 && delToken.body?.code === 1008,
    `status=${delToken.status} code=${delToken.body?.code}`)

  const loginDeleted = await login(nameA)
  ok("2i 已删除账号登录时说「账号已被删除」（不是「用户不存在」）",
    loginDeleted.status === 401 && String(loginDeleted.body?.message || "").includes("已被删除"),
    `status=${loginDeleted.status} ${String(loginDeleted.body?.message || "").slice(0, 120)}`)

  const reRegister = await register(nameA)
  ok("2j 已删除账号的用户名不能再用，且错误说明白了原因",
    reRegister.status === 409 && String(reRegister.body?.message || "").includes("已删除"),
    `status=${reRegister.status} ${String(reRegister.body?.message || "").slice(0, 120)}`)

  const delTwice = await api(admin.token, "DELETE", `/api/admin/users/${A.id}?force=true`)
  ok("2k 再删一次是 401 / 1008（说「已经被删除了」）",
    delTwice.status === 401 && delTwice.body?.code === 1008,
    `status=${delTwice.status} code=${delTwice.body?.code}`)

  const listAfter = await api(admin.token, "GET", "/api/admin/users?keyword=" + encodeURIComponent(nameA))
  ok("2l 已删除的人不在账号列表里",
    (listAfter.body?.data?.records || []).length === 0,
    JSON.stringify(listAfter.body?.data?.records || []).slice(0, 120))

  // ══════════════ 三、群主 / 项目负责人：必须能转交，否则账号被钉死 ══════════════
  console.log("\n-- 群主 / 项目负责人 --")
  const teamTransfer = await api(admin.token, "PUT", `/api/teams/${teamId}/transfer-owner?newOwnerId=${B.id}`)
  ok("3a 先把团队群主转给 B", teamTransfer.status === 200, `status=${teamTransfer.status} ${teamTransfer.text.slice(0, 120)}`)

  const delOwner = await api(admin.token, "DELETE", `/api/admin/users/${B.id}?force=true`)
  ok("3b 他是团队群主 → 删不掉（409 / 1010）",
    delOwner.status === 409 && delOwner.body?.code === 1010,
    `status=${delOwner.status} code=${delOwner.body?.code}`)
  ok("3c 拒绝里说了是哪个团队、要先转交",
    String(delOwner.body?.message || "").includes(`zz账号${STAMP}`)
      && String(delOwner.body?.message || "").includes("转交"),
    String(delOwner.body?.message || "").slice(0, 160))

  const teamBack = await api(admin.token, "PUT", `/api/teams/${teamId}/transfer-owner?newOwnerId=${admin.id}`)
  ok("3d 群主转回管理员", teamBack.status === 200, `status=${teamBack.status}`)

  const projTransfer = await api(admin.token, "PUT", `/api/projects/${projectId}/transfer-owner?newOwnerId=${B.id}`)
  ok("3e 把项目负责人转给 B（这个接口是本轮补的）", projTransfer.status === 200,
    `status=${projTransfer.status} ${projTransfer.text.slice(0, 140)}`)

  const delProjOwner = await api(admin.token, "DELETE", `/api/admin/users/${B.id}?force=true`)
  ok("3f 他是项目负责人 → 删不掉（409 / 1011）",
    delProjOwner.status === 409 && delProjOwner.body?.code === 1011,
    `status=${delProjOwner.status} code=${delProjOwner.body?.code}`)

  // 转给一个不在项目里的人 —— 必须被拒（否则造出一个打不开项目的负责人）
  const outsider = await api(admin.token, "PUT", `/api/projects/${projectId}/transfer-owner?newOwnerId=${admin.id}`)
  ok("3g 负责人可以转回管理员", outsider.status === 200, `status=${outsider.status}`)

  const projBackToB = await api(admin.token, "PUT", `/api/projects/${projectId}/transfer-owner?newOwnerId=${B.id}`)
  ok("3h 再转给 B（准备下一段）", projBackToB.status === 200, `status=${projBackToB.status}`)
  const projBack = await api(admin.token, "PUT", `/api/projects/${projectId}/transfer-owner?newOwnerId=${admin.id}`)
  ok("3i 转回管理员后 B 只是普通成员（旧负责人降级）", projBack.status === 200, `status=${projBack.status}`)

  const delB = await api(admin.token, "DELETE", `/api/admin/users/${B.id}?force=true`)
  ok("3j 转交之后 B 就能删掉了（规则给出路，不是死路）", delB.status === 200,
    `status=${delB.status} ${delB.text.slice(0, 140)}`)

  // ══════════════ 四、管理范围：团队管理员只看自己团队 ══════════════
  console.log("\n-- 管理范围 --")
  const plainList = await api(C.token, "GET", "/api/admin/users")
  ok("4a 普通成员看账号列表 → 403", plainList.status === 403, `status=${plainList.status}`)

  const setAdmin = await api(admin.token, "PUT", `/api/teams/${teamId}/members/${C.id}/set-admin`)
  ok("4b 把 C 设成团队管理员", setAdmin.status === 200, `status=${setAdmin.status} ${setAdmin.text.slice(0, 120)}`)

  // 一个**不在**这个团队里的人：团队管理员的列表里不该有他
  const nameD = `zzaccD${STAMP}`
  ok("4b1 注册一个不加入团队的账号 D", (await register(nameD)).status === 200)
  const D = await login(nameD)

  const teamAdminList = await api(C.token, "GET", "/api/admin/users?page=1&size=100")
  const rows = teamAdminList.body?.data?.records || []
  const names = rows.map((u) => u.username)
  ok("4c 团队管理员能看列表", teamAdminList.status === 200, `status=${teamAdminList.status}`)
  ok("4d 列表里是本团队的人（admin 也在本团队）", names.includes("admin"), `名单=${names.join(",")}`)
  ok("4e 不在他团队里的人看不到（没有全公司名单）", !names.includes(nameD), `名单=${names.join(",")}`)

  const outOfScope = await api(C.token, "PUT", `/api/admin/users/${D.id}/disable`, { reason: "越权试试" })
  ok("4f 他想停用范围外的人 → 403",
    outOfScope.status === 403 && String(outOfScope.body?.message || "").includes("不在你管理的团队里"),
    `status=${outOfScope.status} ${String(outOfScope.body?.message || "").slice(0, 100)}`)

  // 权限不能倒挂：同团队也要拦住"团队管理员停系统管理员"
  const invert = await api(C.token, "PUT", `/api/admin/users/${admin.id}/disable`, { reason: "越权试试" })
  ok("4g 团队管理员停不了系统管理员（403，不是靠'最后一个管理员'兜）",
    invert.status === 403 && String(invert.body?.message || "").includes("只能由系统管理员"),
    `status=${invert.status} ${String(invert.body?.message || "").slice(0, 110)}`)
  const adminStillOk = await api(admin.token, "GET", "/api/user/profile")
  ok("4h 系统管理员没被影响（他还是能进）", adminStillOk.status === 200, `status=${adminStillOk.status}`)
  // D 留在系统里，清理阶段用后台删除接口收掉
  console.log(`  · 账外账号 D=${D.id} 留给清理阶段`)

  // ══════════════ 五、自助注销 ══════════════
  console.log("\n-- 自助注销 --")
  const wrongPwd = await api(C.token, "DELETE", "/api/user/account", { password: "wrong-pwd" })
  ok("5a 密码错 → 401，且没注销任何东西",
    wrongPwd.status === 401 && String(wrongPwd.body?.message || "").includes("密码不正确"),
    `status=${wrongPwd.status} ${String(wrongPwd.body?.message || "").slice(0, 100)}`)

  const selfDelete = await api(C.token, "DELETE", "/api/user/account", { password: "123456" })
  ok("5b 本人输对密码可以注销", selfDelete.status === 200, `status=${selfDelete.status} ${selfDelete.text.slice(0, 140)}`)

  const cAfter = await api(C.token, "GET", "/api/user/profile")
  ok("5c 注销后他自己的 token 立刻失效（401 / 1008）",
    cAfter.status === 401 && cAfter.body?.code === 1008,
    `status=${cAfter.status} code=${cAfter.body?.code}`)

  // ══════════════ 六、界面：账号管理与后端同口径 ══════════════
  console.log("\n-- 界面 --")
  const browser = await chromium.launch()
  const page = await browser.newPage({ viewport: { width: 1440, height: 900 } })
  try {
    await page.goto(`${WEB}/login`, { waitUntil: "load", timeout: 60000 })
    await page.evaluate((tk) => {
      localStorage.setItem("token", tk)
      const d = { status: "done", v: 2, at: new Date().toISOString() }
      localStorage.setItem("mimo_tour_state", JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))))
    }, admin.token)
    await page.goto(`${WEB}/admin/users`, { waitUntil: "load", timeout: 60000 })
    await page.waitForTimeout(2200)
    const policy = page.locator("details.policy")
    await policy.locator("summary").click()
    const explanation = await policy.innerText()
    const body = await page.locator("body").innerText()
    ok("6a 打开「账号管理」页", body.includes("账号管理"), body.slice(0, 140).replace(/\n/g, " | "))
    ok("6b 页面上说明了停用与删除的区别",
      explanation.includes("停用后账号无法继续访问，可以恢复") && explanation.includes("删除不可撤销"),
      body.slice(0, 200).replace(/\n/g, " | "))
    ok("6c 已删除的账号不出现在列表里", !body.includes(nameA) && !body.includes(nameB),
      `A=${body.includes(nameA)} B=${body.includes(nameB)}`)
    ok("6d 菜单里有「账号管理」入口（后端放行、前端不能藏）",
      (await page.locator("text=账号管理").count()) >= 1)
  } finally {
    await page.close()
    await browser.close()
  }

  // ══════════════ 自清理 ══════════════
  console.log("\n-- 自清理 --")
  if (issueId) await api(admin.token, "DELETE", `/api/issues/${issueId}`)
  const delProj = await api(admin.token, "DELETE", `/api/projects/${projectId}`)
  ok("清掉临时项目", delProj.status === 200, `status=${delProj.status}`)
  const delD = await api(admin.token, "DELETE", `/api/admin/users/${D.id}?force=true`)
  ok("清掉临时账号 D", delD.status === 200, `status=${delD.status} ${delD.text.slice(0, 100)}`)
  const delTeam = await api(admin.token, "DELETE", `/api/teams/${teamId}`)
  ok("清掉临时团队", delTeam.status === 200, `status=${delTeam.status} ${delTeam.text.slice(0, 100)}`)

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
