/**
 * v2.22.45 探针：删卡是不是真的能撤销 —— 历史（评论/附件/版本/变更申请/验收）还在不在？
 *
 * 修之前实测（dev 库，project 807 / story 13786 / 子任务 13787）：
 *   删卡前  评论 1 / 附件 1 / 版本 1 / 变更申请 1 / 验收 1
 *   删卡后  评论 0 / 附件 0 / 版本 0 / 变更申请 0 / 验收 0   ← IssueService.delete 把子表物理删了
 *   恢复后  评论 0 / 附件 0 / 版本 0 / 变更申请 0 / 验收 0   ← "恢复"出来是一张空壳
 * 也就是说删卡弹窗上那句「会先落到「回收站」，在那里可以恢复」是假的：卡能回来，
 * 但它身上的讨论、附件、审批经过回不来。同一段代码还顺手删了磁盘文件，并把子任务的
 * parentId 置空（后者因为 updateById 跳过 null，其实从来没生效过）。
 *
 * 这一套守的事实：
 *   1. 删卡只打墓碑：五类从属记录 + 通知一行不少，磁盘文件也还在；
 *   2. 墓碑期间接口全 404（看不见），但数据在；
 *   3. 恢复之后原样回来：条数对得上、附件能下载出原来的内容、子任务还挂在原来的父卡下；
 *   4. 只有「彻底删除」才真删：行清空、磁盘文件消失、指向它的通知清空；
 *   5. 彻底删除会把「删了几个文件」报出来，并在清理台账里留一行（手动也留痕）；
 *   6. 界面上：删卡确认框说的是实话、恢复提示会说"连同从属记录 N 条一起回来"、
 *      落地页 404 不再让被删的卡变成死路（指路回收站）。
 *
 * 用法：node e2e/delete-restore-history.mjs http://localhost:5173
 */
import { createRequire } from "node:module"

const PLAYWRIGHT = process.env.PLAYWRIGHT_MODULE || "playwright"
const require_ = createRequire(import.meta.url)
const { chromium } = require_(PLAYWRIGHT)

const WEB = (process.argv[2] || "http://localhost:5173").replace(/\/$/, "")
const API = (process.env.MIMO_API || "http://localhost:8080/api").replace(/\/api\/?$/, "")
const stamp = Date.now().toString().slice(-6)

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
  try { json = text ? JSON.parse(text) : null } catch { /* 非 JSON 就不是契约 */ }
  return { status: res.status, body: json, text }
}

async function upload(token, issueId, filename, content) {
  const fd = new FormData()
  fd.append("file", new Blob([content], { type: "text/plain" }), filename)
  const res = await fetch(`${API}/api/attachments/upload?issueId=${issueId}`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}` },
    body: fd,
  })
  const text = await res.text()
  let json = null
  try { json = text ? JSON.parse(text) : null } catch { /* ignore */ }
  return { status: res.status, body: json, text }
}

async function download(token, attachmentId) {
  const res = await fetch(`${API}/api/attachments/${attachmentId}/download`, {
    headers: { Authorization: `Bearer ${token}` },
  })
  const text = await res.text()
  return { status: res.status, text }
}

async function adminToken() {
  const r = await api(null, "POST", "/api/auth/login", { username: "admin", password: "123456" })
  if (r.status !== 200 || !r.body?.data?.token) {
    throw new Error(`admin 登录失败: ${r.status} ${r.text.slice(0, 120)}`)
  }
  return r.body.data.token
}

async function main() {
  console.log("\n=== 删卡能不能撤销：历史还在不在（v2.22.45）===\n")

  const admin = await adminToken()

  // ── 造自己的团队 / 项目 / 故事 / 子任务 ──
  const team = await api(admin, "POST", "/api/teams", { name: `zzdh${stamp}`, description: "删卡恢复探针" })
  ok("建临时团队", team.status === 200, `status=${team.status} ${team.text.slice(0, 100)}`)
  const teamId = team.body?.data?.id

  const proj = await api(admin, "POST", "/api/projects", {
    name: `zzdh项目${stamp}`, key: `DH${stamp.slice(-4)}`, teamId, template: "SCRUM",
  })
  ok("建 SCRUM 项目", proj.status === 200, `status=${proj.status} ${proj.text.slice(0, 100)}`)
  const projectId = proj.body?.data?.id

  const board = await api(admin, "GET", `/api/board/${projectId}`)
  const columns = board.body?.data?.columns || []
  const col = columns[0]?.id
  ok("看板有列", columns.length >= 3, `columns=${columns.length}`)

  const story = await api(admin, "POST", "/api/issues", {
    projectId, title: `zzdh故事${stamp}`, type: "STORY", status: "TODO", priority: "MEDIUM",
    columnId: col, description: "带全套从属记录，用来验「恢复是不是空壳」",
  })
  ok("建故事（要删的那张）", story.status === 200, `status=${story.status} ${story.text.slice(0, 120)}`)
  const storyId = story.body?.data?.id

  const child = await api(admin, "POST", "/api/issues", {
    projectId, title: `zzdh子任务${stamp}`, type: "TASK", status: "TODO", priority: "LOW",
    columnId: col, parentId: storyId,
  })
  ok("建一张子任务挂在它下面", child.status === 200, `status=${child.status} ${child.text.slice(0, 120)}`)
  const childId = child.body?.data?.id

  // ══════════ 一、先把历史攒齐 ══════════
  console.log("── 一、把历史攒齐 ──")
  const c1 = await api(admin, "POST", "/api/comments", { issueId: storyId, content: `删卡之后还应该看到这条评论${stamp}` })
  ok("评论写进去了", c1.status === 200, `status=${c1.status} ${c1.text.slice(0, 100)}`)

  const up = await upload(admin, storyId, `zzdh-${stamp}.txt`, `封存于 ${stamp} 的附件正文`)
  ok("附件传上去了", up.status === 200, `status=${up.status} ${up.text.slice(0, 120)}`)

  // 变更申请要**别人**提，admin 才能驳回（产品规则：不能审批自己提交的变更申请 —— 403）
  const memberName = `zzdhm${stamp}`
  await api(null, "POST", "/api/auth/register", {
    username: memberName, password: "123456", email: `${memberName}@mimo.local`, nickname: memberName,
  })
  const memberToken = (await api(null, "POST", "/api/auth/login", { username: memberName, password: "123456" }))
    .body?.data?.token
  const memberId = ((await api(admin, "GET", `/api/admin/users?keyword=${memberName}`)).body?.data?.records || [])[0]?.id
  await api(admin, "POST", `/api/teams/${teamId}/members`, { userId: memberId, role: "MEMBER" })
  const addMember = await api(admin, "POST", `/api/projects/${projectId}/members`, { userId: memberId, role: "MEMBER" })
  ok("拉了一个成员进项目（变更申请要别人提，才好被驳回）",
    addMember.status === 200, `status=${addMember.status} ${addMember.text.slice(0, 120)}`)
  const cr = await api(memberToken, "POST", `/api/issues/${storyId}/change-requests`, {
    baseVersion: 1, proposedChanges: { priority: "HIGH" }, changeReason: `删卡探针变更${stamp}`,
  })
  ok("变更申请提上去了", cr.status === 200, `status=${cr.status} ${cr.text.slice(0, 120)}`)
  const crId = cr.body?.data?.id
  const crReject = await api(admin, "PUT", `/api/issue-change-requests/${crId}/reject`, { note: `删卡探针驳回${stamp}` })
  ok("并把它驳回（留一条审批经过）", crReject.status === 200, `status=${crReject.status} ${crReject.text.slice(0, 120)}`)

  const rv = await api(admin, "POST", `/api/issues/${storyId}/reviews`, { completionNote: `删卡探针验收${stamp}` })
  ok("验收提交了", rv.status === 200, `status=${rv.status} ${rv.text.slice(0, 120)}`)

  const before = {
    comments: (await api(admin, "GET", `/api/comments/issue/${storyId}`)).body?.data?.length ?? 0,
    attachments: (await api(admin, "GET", `/api/attachments/issue/${storyId}`)).body?.data?.length ?? 0,
    versions: (await api(admin, "GET", `/api/issues/${storyId}/versions`)).body?.data?.length ?? 0,
    requests: (await api(admin, "GET", `/api/issues/${storyId}/change-requests`)).body?.data?.length ?? 0,
    reviews: (await api(admin, "GET", `/api/issues/${storyId}/reviews`)).body?.data?.length ?? 0,
  }
  ok("五类从属记录都齐了（各至少 1 条）",
    Object.values(before).every((n) => n >= 1), JSON.stringify(before))
  const attId = ((await api(admin, "GET", `/api/attachments/issue/${storyId}`)).body?.data || [])[0]?.id
  const dl1 = await download(admin, attId)
  ok("附件能下载出原来的内容", dl1.status === 200 && dl1.text.includes(`封存于 ${stamp}`), `status=${dl1.status}`)

  // ══════════ 二、删卡 = 打墓碑 ══════════
  console.log("── 二、删卡（墓碑）──")
  const del = await api(admin, "DELETE", `/api/issues/${storyId}`)
  ok("删卡返回 200", del.status === 200, `status=${del.status} ${del.text.slice(0, 100)}`)
  ok("业务视角查不到了（404）", (await api(admin, "GET", `/api/issues/${storyId}`)).status === 404)
  const hiddenComments = await api(admin, "GET", `/api/comments/issue/${storyId}`)
  const hiddenAtts = await api(admin, "GET", `/api/attachments/issue/${storyId}`)
  const hiddenVers = await api(admin, "GET", `/api/issues/${storyId}/versions`)
  ok("墓碑期间：评论 / 附件 / 版本接口全 404（看不见）",
    hiddenComments.status === 404 && hiddenAtts.status === 404 && hiddenVers.status === 404,
    `${hiddenComments.status}/${hiddenAtts.status}/${hiddenVers.status}`)
  // 墓碑期间下载接口也会被挡（requireIssue 先 404）——这不算"文件没了"，
  // 文件还在不在由下面「恢复之后还能下载原内容」来证。
  ok("墓碑期间连附件下载也被挡住（404，不是把文件删了）",
    (await download(admin, attId)).status === 404,
    `status=${(await download(admin, attId)).status}`)
  const binRow = ((await api(admin, "GET", "/api/recycle-bin?type=ISSUE&size=100")).body?.data?.records || [])
    .find((r) => r.id === storyId)
  ok("回收站里能找到这张卡", !!binRow, "回收站里没有它")
  ok("并标明可以恢复", binRow?.restorable === true)
  const childAfter = await api(admin, "GET", `/api/issues/${childId}`)
  ok("子任务自己没被删（照常在看板上）", childAfter.status === 200, `status=${childAfter.status}`)
  ok("子任务还挂在原来那张（墓碑）卡下 —— 没有偷偷解除挂靠",
    childAfter.body?.data?.parentId === storyId, `parentId=${childAfter.body?.data?.parentId}`)

  // ══════════ 三、恢复：历史原样回来 ══════════
  console.log("── 三、恢复 ──")
  const restore = await api(admin, "POST", `/api/recycle-bin/ISSUE/${storyId}/restore`)
  ok("恢复返回 200", restore.status === 200, `status=${restore.status} ${restore.text.slice(0, 120)}`)
  ok("并说清「连同从属记录 N 条一起回来」（不是只说恢复成功）",
    (restore.body?.data?.restoredRelated ?? 0) >= 5, `restoredRelated=${restore.body?.data?.restoredRelated}`)

  const afterComments = (await api(admin, "GET", `/api/comments/issue/${storyId}`)).body?.data || []
  ok("评论回来了，而且是原来那条", afterComments.length === before.comments
    && afterComments[0]?.content?.includes(`删卡之后还应该看到这条评论${stamp}`),
    `条数=${afterComments.length} 内容=${afterComments[0]?.content}`)
  const afterAtts = (await api(admin, "GET", `/api/attachments/issue/${storyId}`)).body?.data || []
  ok("附件回来了，而且下载得到原来的内容",
    afterAtts.length === before.attachments && (await download(admin, attId)).text.includes(`封存于 ${stamp}`),
    `条数=${afterAtts.length}`)
  const afterVers = (await api(admin, "GET", `/api/issues/${storyId}/versions`)).body?.data || []
  ok("版本历史还在", afterVers.length >= before.versions, `条数=${afterVers.length}`)
  const afterReqs = (await api(admin, "GET", `/api/issues/${storyId}/change-requests`)).body?.data || []
  ok("变更申请还在，而且还是驳回状态（审批经过没被抹掉）",
    afterReqs.length === before.requests && afterReqs.some((r) => r.status === "REJECTED"),
    JSON.stringify(afterReqs.map((r) => r.status)))
  const afterReviews = (await api(admin, "GET", `/api/issues/${storyId}/reviews`)).body?.data || []
  ok("验收记录还在", afterReviews.length === before.reviews, `条数=${afterReviews.length}`)
  ok("卡本身查得到了", (await api(admin, "GET", `/api/issues/${storyId}`)).status === 200)

  // ══════════ 四、彻底删除才真删 ══════════
  console.log("── 四、彻底删除 ──")
  ok("再删一次（先进回收站）", (await api(admin, "DELETE", `/api/issues/${storyId}`)).status === 200)
  const purge = await api(admin, "DELETE", `/api/recycle-bin/ISSUE/${storyId}`)
  ok("彻底删除返回 200", purge.status === 200, `status=${purge.status} ${purge.text.slice(0, 120)}`)
  ok("回报真的删掉了磁盘文件（1 个）", purge.body?.data?.removedFiles === 1,
    `removedFiles=${purge.body?.data?.removedFiles}`)
  ok("回报连带删掉的从属记录（含通知）不少于 5 条", (purge.body?.data?.removedRelated ?? 0) >= 5,
    `removedRelated=${purge.body?.data?.removedRelated}`)
  ok("彻底删除后再恢复 → 404（真没了）",
    (await api(admin, "POST", `/api/recycle-bin/ISSUE/${storyId}/restore`)).status === 404)
  const dl2 = await download(admin, attId)
  ok("附件下载不到原来的内容了（文件真删了）",
    dl2.status !== 200 || !dl2.text.includes(`封存于 ${stamp}`), `status=${dl2.status}`)
  const ledger = await api(admin, "GET", "/api/recycle-bin/purge-ledger?size=100")
  const ledgerRow = (ledger.body?.data?.records || []).find((r) => r.targetId === storyId && r.type === "ISSUE")
  ok("清理台账里有这一行（手动删除也留痕）", !!ledgerRow,
    `status=${ledger.status} rows=${(ledger.body?.data?.records || []).length}`)
  ok("台账记的是「手动」删的", ledgerRow?.triggerType === "MANUAL", `triggerType=${ledgerRow?.triggerType}`)
  ok("台账记下了删掉的文件数", (ledgerRow?.removedFiles ?? 0) >= 0 && ledgerRow?.removedFiles !== undefined,
    `removedFiles=${ledgerRow?.removedFiles}`)
  ok("台账说清「没有提前提醒」", /手动/.test(ledgerRow?.noticeReason || ""), `noticeReason=${ledgerRow?.noticeReason}`)

  // ══════════ 五、界面 ══════════
  console.log("── 五、界面 ──")
  // 界面上要用的靶子：一张只有 1 条评论的卡（恢复提示里的条数好算）
  const uiIssue = await api(admin, "POST", "/api/issues", {
    projectId, title: `zzdh界面卡${stamp}`, type: "TASK", status: "TODO", priority: "LOW", columnId: col,
  })
  const uiId = uiIssue.body?.data?.id
  const uiIssue2 = await api(admin, "POST", "/api/issues", {
    projectId, title: `zzdh落地页卡${stamp}`, type: "TASK", status: "TODO", priority: "LOW", columnId: col,
  })
  const uiId2 = uiIssue2.body?.data?.id
  await api(admin, "POST", "/api/comments", { issueId: uiId, content: `界面恢复时应该看到这条${stamp}` })

  const browser = await chromium.launch()
  const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
  const page = await ctx.newPage()
  try {
    await page.goto(`${WEB}/login`, { waitUntil: "domcontentloaded" })
    await page.evaluate(([t]) => {
      localStorage.setItem("token", t)
      localStorage.setItem("mimo_tour_state", JSON.stringify(Object.fromEntries(
        ["welcome", "board", "collab"].map((k) => [k, { status: "done", v: 2, at: "2020-01-01T00:00:00.000Z" }]))))
    }, [admin])
    const stripOverlay = async () => {
      await page.evaluate(() => {
        document.querySelectorAll(".driver-overlay, .driver-popover").forEach((n) => n.remove())
        document.body.classList.remove("driver-active", "driver-fade")
      })
    }

    // 5a. 删卡确认框说的是实话（弹窗里点删除 → 读确认文案 → 取消）
    await page.goto(`${WEB}/projects/${projectId}/board?issue=${uiId2}`, { waitUntil: "domcontentloaded" })
    await page.waitForSelector(".el-dialog", { timeout: 20000 })
    await stripOverlay()
    await page.waitForTimeout(900)
    const delBtn = page.locator(".el-dialog .el-button", { hasText: /^删除$/ }).first()
    const hasDelBtn = await delBtn.count()
    ok("详情弹窗里有「删除」按钮", hasDelBtn > 0, `count=${hasDelBtn}`)
    let boxText = ""
    if (hasDelBtn > 0) {
      await delBtn.click()
      await page.waitForSelector(".el-message-box", { timeout: 10000 })
      boxText = await page.locator(".el-message-box__message").innerText()
      ok('删卡确认框写明"会先落到「回收站」、在那里可以恢复"',
        boxText.includes("回收站") && boxText.includes("恢复"), `文案=${boxText}`)
      await page.locator(".el-message-box__btns .el-button", { hasText: "取消" }).first().click()
      await page.waitForTimeout(400)
    }

    // 5b. 回收站页恢复：提示里说清"连同 N 条一起回来"
    await api(admin, "DELETE", `/api/issues/${uiId}`)
    await page.goto(`${WEB}/admin/recycle-bin`, { waitUntil: "domcontentloaded" })
    await page.waitForSelector(".recycle-page", { timeout: 20000 })
    await stripOverlay()
    await page.locator(".el-tabs__item", { hasText: "工作项" }).first().click()
    await page.waitForTimeout(1200)
    const row = page.locator(".el-table__row", { hasText: `zzdh界面卡${stamp}` }).first()
    ok("回收站的工作项页签里能看到刚删的卡", (await row.count()) > 0, "列表里没找到")
    // 两个坑：① 表格够宽时 Element Plus 不会生成 `.el-table__fixed-right`（按钮就在主表体的行里）；
    // ② el-button 的 textContent 带换行缩进，所以 hasText 只能用子串，用 /^恢复$/ 会永远匹配不到。
    const btnTexts = await row.locator("button").allInnerTexts()
    ok("行里有「恢复」和「彻底删除」两个按钮",
      btnTexts.some((x) => x.includes("恢复")) && btnTexts.some((x) => x.includes("彻底删除")),
      JSON.stringify(btnTexts))
    if (btnTexts.some((x) => x.includes("恢复"))) {
      await row.locator("button", { hasText: "恢复" }).first().click()
      await page.waitForTimeout(600)
      const confirmVisible = await page.locator(".el-message-box").count()
      ok("恢复前会先问一句（不是点了就动数据）", confirmVisible > 0, "没有确认框")
      if (confirmVisible > 0) {
        const boxText = await page.locator(".el-message-box__message").innerText()
        ok("确认框里说了恢复到哪、会带回什么", boxText.includes("恢复"), `文案=${boxText}`)
        await page.locator(".el-message-box__btns .el-button", { hasText: "恢复" }).first().click()
      }
      await page.waitForTimeout(2500)
      const toast = (await page.locator(".el-message").allInnerTexts()).join(" | ")
      ok("恢复提示说清「连同从属记录 N 条一起回来」",
        toast.includes("连同从属记录") && /连同从属记录\s*\d+\s*条/.test(toast), `toast=${toast}`)
      // 数字是真数：1 条评论 + 1 条初始版本快照 = 2（版本也算"跟着一起回来的记录"）
      ok("恢复提示里那句话带着真数字（1 条评论 + 1 条版本快照 = 2 条）",
        /连同从属记录\s*2\s*条/.test(toast), `toast=${toast}`)
    }

    // 5c. 台账抽屉里能看到「文件」和「手动」
    const ledgerBtn = page.locator(".recycle-page .el-button", { hasText: "清理台账" }).first()
    if ((await ledgerBtn.count()) > 0) {
      await ledgerBtn.click()
      await page.waitForTimeout(1500)
      const drawer = (await page.locator(".el-drawer").allInnerTexts()).join(" | ")
      ok("台账抽屉能打开", drawer.includes("台账") || drawer.includes("提醒"), `drawer=${drawer.slice(0, 120)}`)
      ok("台账里能看到「文件 N」（删了几个附件文件）", /文件\s*\d+/.test(drawer),
        drawer.slice(0, 200))
      ok("台账里能区分出手动删除的那几行", drawer.includes("手动"), drawer.slice(0, 200))
      await page.keyboard.press("Escape")
      await page.waitForTimeout(500)
    } else {
      ok("台账抽屉能打开", false, "页面上找不到「清理台账」按钮")
    }

    // 5d. 落地页 404 不再让被删的卡变成死路
    await api(admin, "DELETE", `/api/issues/${uiId2}`)
    await page.goto(`${WEB}/issues/${uiId2}`, { waitUntil: "domcontentloaded" })
    await page.waitForTimeout(2500)
    const redirectText = await page.locator("body").innerText()
    ok("落地页 404 会指路「回收站」（不再只说「不存在」）",
      redirectText.includes("回收站"), redirectText.slice(0, 200))
    const binLink = page.locator("button, .el-button", { hasText: "去回收站看看" })
    ok("并给了一个「去回收站看看」的按钮", (await binLink.count()) > 0, "没有这个按钮")
  } finally {
    await ctx.close()
    await browser.close()
  }

  // ══════════ 六、收尾：自己造的东西清干净 ══════════
  console.log("── 六、收尾 ──")
  await api(admin, "DELETE", `/api/issues/${childId}`)
  await api(admin, "DELETE", `/api/projects/${projectId}`)
  const purged = await api(admin, "DELETE", `/api/recycle-bin/PROJECT/${projectId}`)
  ok("把自己造的项目彻底删掉", purged.status === 200, `status=${purged.status} ${purged.text.slice(0, 120)}`)
  const leftover = await api(admin, "GET", "/api/recycle-bin?type=PROJECT&size=100")
  const mineLeft = (leftover.body?.data?.records || []).filter((r) => (r.name || "").includes(stamp))
  ok("回收站里自己造的墓碑清干净了", mineLeft.length === 0,
    `还留着：${mineLeft.map((r) => r.name).join(", ")}`)
  await api(admin, "DELETE", `/api/admin/users/${memberId}?force=true`)
  const delTeam = await api(admin, "DELETE", `/api/teams/${teamId}`)
  ok("临时团队也删掉了", delTeam.status === 200, `status=${delTeam.status}`)

  console.log(`\n=== 结果：${pass}/${pass + fail} 通过 ===`)
  if (fail) {
    console.log("\n失败项：")
    failures.forEach((f) => console.log(`  · ${f}`))
    process.exit(1)
  }
}

main().catch((e) => {
  console.error("探针自己崩了：", e)
  process.exit(1)
})
