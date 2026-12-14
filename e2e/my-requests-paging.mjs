/**
 * v2.22.46 探针：「我的申请」两个页签到底分不分页、页签上的数字是不是真的。
 *
 * 修之前实测（`measure-2246.py`，一个人提了 25 条变更申请、25 条审批申请）：
 *   · `GET /issue-change-requests/my?page=1&size=2` → **25 条**（参数收下就丢），约 13 KB / 0.5~1.1s；
 *   · `GET /approvals/my?page=2&size=2`         → 同样 **25 条**；
 *   · `?page=0&size=0`                          → **200**（不校验，静默忽略）；
 *   · `/issue-change-requests/my/counts`、`/approvals/my/counts` → **404**。
 * 于是界面上「变更申请 25」这个角标其实等于"这一页有几条"——一页永远是全部。
 *
 * 这一套守的事实：
 *   1. page/size 真的生效：一页 10 条、三页不重叠、翻过头给空页；
 *   2. 越界页给空页但 total 照给（不能因为"这页没有"就说"你没提过"）；
 *   3. 参数越界是 400 并说清规则（不再静默忽略）；
 *   4. counts 由后端 GROUP BY 算：全部 / 待处理 / 已通过 / 已驳回 / 已撤回 / 已作废；
 *   5. 撤回一条之后列表与计数一起动（pending 少 1、withdrawn 多 1，总数不变）；
 *   6. 界面上：页签角标是总数、状态栏带条数、分页器写「共 N 条」、翻页真的换内容。
 *
 * 两个刻意的写法：
 *   · 变更申请用**新注册的成员**造，数字从 0 起，断言可以写成绝对值；
 *   · 审批申请只能用团队成员身份造，这里用 admin，所以断言写成**相对量**（先读基线）。
 *     e2e 共用开发库，任何"admin 一共几条"的绝对断言都会随历史数据漂。
 *   · 清理放在 finally 里：探针中途崩了也不把 25 张卡 / 25 条审批留在库里。
 *
 * 用法：node e2e/my-requests-paging.mjs http://localhost:5173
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

async function login(username, password = "123456") {
  const r = await api(null, "POST", "/api/auth/login", { username, password })
  if (r.status !== 200) throw new Error(`登录失败 ${username}: ${r.status} ${r.text.slice(0, 120)}`)
  return r.body.data.token
}

const pageOf = (resp) => resp.body?.data || {}
const recs = (resp) => pageOf(resp).records || []
const uniq = (arr) => [...new Set(arr)]

async function main() {
  console.log("\n=== 我的申请：真分页 + 真计数（v2.22.46）===\n")
  const admin = await login("admin")

  const team = await api(admin, "POST", "/api/teams", { name: `zzpg2${stamp}`, description: "分页" })
  const teamId = team.body?.data?.id
  ok("建临时团队", team.status === 200, `status=${team.status}`)

  const proj = await api(admin, "POST", "/api/projects", {
    name: `zzpg2项目${stamp}`, key: `PG2${stamp.slice(-3)}`, teamId, template: "SCRUM",
  })
  const projectId = proj.body?.data?.id
  ok("建项目", proj.status === 200, `status=${proj.status}`)
  const board = await api(admin, "GET", `/api/board/${projectId}`)
  const col = board.body?.data?.columns?.[0]?.id

  // 申请人：新注册的成员（数字从 0 起，断言可以用绝对值）
  const memberName = `zzpg2m${stamp}`
  await api(admin, "POST", "/api/auth/register", {
    username: memberName, password: "123456", email: `${memberName}@mimo.local`, nickname: memberName,
  })
  const found = await api(admin, "GET", `/api/admin/users?keyword=${memberName}`)
  const memberId = (found.body?.data?.records || [])[0]?.id
  const mtoken = await login(memberName)
  const joined = await api(admin, "POST", `/api/projects/${projectId}/members`, { userId: memberId, role: "MEMBER" })
  ok("成员进项目", joined.status === 200, `status=${joined.status}`)

  // 25 张卡，成员各提一条变更申请
  const crIds = []
  for (let i = 0; i < 25; i++) {
    const issue = await api(admin, "POST", "/api/issues", {
      projectId, title: `zzpg2卡${i}-${stamp}`, type: "TASK", status: "TODO", priority: "LOW",
      columnId: col, assigneeId: memberId,
    })
    const cr = await api(mtoken, "POST", `/api/issues/${issue.body?.data?.id}/change-requests`, {
      baseVersion: 1, proposedChanges: { priority: "HIGH" }, changeReason: `分页探针${stamp}`,
    })
    if (cr.status === 200) crIds.push(cr.body.data.id)
    else if (i === 0) console.log("   建申请失败的样本：", cr.status, cr.text.slice(0, 160))
  }
  ok("造了 25 条变更申请", crIds.length === 25, `实际 ${crIds.length}`)

  // 审批申请只能由团队成员身份提；这里用 admin，断言写成相对量
  const baseCounts = await api(admin, "GET", "/api/approvals/my/counts")
  const baseAll = baseCounts.body?.data?.all ?? 0
  const apBody = {
    teamId, projectId, targetType: "PROJECT_DELETE",
    title: `删除项目: ${stamp}`, description: "分页探针", dataJson: JSON.stringify({ projectId }),
  }
  const apIds = []
  for (let i = 0; i < 25; i++) {
    const ap = await api(admin, "POST", "/api/approvals", { ...apBody, title: `删除项目: ${stamp}-${i}` })
    if (ap.status === 200) apIds.push(ap.body.data.id)
  }
  ok("造了 25 条审批申请", apIds.length === 25, `实际 ${apIds.length}`)

  let browser = null
  try {
    // ═══════════ 一、变更申请：分页真的生效 ═══════════
    console.log("\n一、变更申请分页")
    const d1 = await api(mtoken, "GET", "/api/issue-change-requests/my")
    ok("不传参数时默认一页 20 条", recs(d1).length === 20, `本页=${recs(d1).length}`)
    ok("total 是全部 25 条（不是本页条数）", pageOf(d1).total === 25, `total=${pageOf(d1).total}`)
    ok("页码/页数由后端算", pageOf(d1).current === 1 && pageOf(d1).pages === 2,
      `current=${pageOf(d1).current} pages=${pageOf(d1).pages}`)

    const p1 = await api(mtoken, "GET", "/api/issue-change-requests/my?page=1&size=10")
    const p2 = await api(mtoken, "GET", "/api/issue-change-requests/my?page=2&size=10")
    const p3 = await api(mtoken, "GET", "/api/issue-change-requests/my?page=3&size=10")
    ok("size=10 第 1 页 10 条", recs(p1).length === 10, `本页=${recs(p1).length}`)
    ok("第 2 页也就 10 条（修前：第 2 页还是那 25 条）", recs(p2).length === 10, `本页=${recs(p2).length}`)
    ok("第 3 页是剩下的 5 条", recs(p3).length === 5, `本页=${recs(p3).length}`)
    const ids1 = recs(p1).map((r) => r.id)
    const ids2 = recs(p2).map((r) => r.id)
    const ids3 = recs(p3).map((r) => r.id)
    ok("第 1 页与第 2 页没有重叠", ids1.every((id) => !ids2.includes(id)),
      `交集=${JSON.stringify(ids1.filter((id) => ids2.includes(id)))}`)
    ok("三页合起来正好 25 条，一条不漏", uniq([...ids1, ...ids2, ...ids3]).length === 25,
      `去重后 ${uniq([...ids1, ...ids2, ...ids3]).length}`)
    ok("按提交时间倒序（本页内 id 递减）",
      recs(p1).every((r, i, arr) => i === 0 || arr[i - 1].id > r.id), JSON.stringify(recs(p1).map((r) => r.id)))

    const p4 = await api(mtoken, "GET", "/api/issue-change-requests/my?page=4&size=10")
    ok("翻过头给空页", recs(p4).length === 0, `本页=${recs(p4).length}`)
    ok("但 total 照给 25（不能说成「你没提过」）", pageOf(p4).total === 25, `total=${pageOf(p4).total}`)
    const tail = await api(mtoken, "GET", "/api/issue-change-requests/my?page=13&size=2")
    ok("尾页：size=2&page=13 正好 1 条", recs(tail).length === 1, `本页=${recs(tail).length}`)

    const bad = [
      ["size=0", await api(mtoken, "GET", "/api/issue-change-requests/my?size=0"), "size 至少 1"],
      ["size=101", await api(mtoken, "GET", "/api/issue-change-requests/my?size=101"), "最多看 100 条"],
      ["page=0", await api(mtoken, "GET", "/api/issue-change-requests/my?page=0"), "page 从 1 开始"],
    ]
    for (const [label, resp, msg] of bad) {
      ok(`${label} → 400 且说清规则`, resp.status === 400 && String(resp.body?.message || "").includes(msg),
        `status=${resp.status} msg=${resp.body?.message}`)
    }

    // ═══════════ 二、计数 ═══════════
    console.log("\n二、计数（页签上的数字从哪来）")
    const c0 = await api(mtoken, "GET", "/api/issue-change-requests/my/counts")
    ok("counts 接口存在（修前 404）", c0.status === 200, `status=${c0.status}`)
    ok("全部 25 / 待处理 25", c0.body?.data?.all === 25 && c0.body?.data?.pending === 25,
      JSON.stringify(c0.body?.data))
    ok("已撤回 / 已作废都是 0（有格子但不是编的）",
      c0.body?.data?.withdrawn === 0 && c0.body?.data?.voided === 0, JSON.stringify(c0.body?.data))

    const wd = await api(mtoken, "PUT", `/api/issue-change-requests/${crIds[0]}/withdraw`)
    ok("撤回一条", wd.status === 200, `status=${wd.status}`)
    const c1 = await api(mtoken, "GET", "/api/issue-change-requests/my/counts")
    ok("撤回之后 待处理 24 / 已撤回 1，总数仍是 25",
      c1.body?.data?.pending === 24 && c1.body?.data?.withdrawn === 1 && c1.body?.data?.all === 25,
      JSON.stringify(c1.body?.data))
    const pend = await api(mtoken, "GET", "/api/issue-change-requests/my?status=PENDING&page=1&size=10")
    ok("按状态筛 + 分页一起用：待处理 total=24",
      pageOf(pend).total === 24 && recs(pend).length === 10, `total=${pageOf(pend).total} 本页=${recs(pend).length}`)
    const wdl = await api(mtoken, "GET", "/api/issue-change-requests/my?status=WITHDRAWN&page=1&size=10")
    ok("筛「已撤回」只剩那 1 条", pageOf(wdl).total === 1 && recs(wdl).length === 1,
      `total=${pageOf(wdl).total} 本页=${recs(wdl).length}`)

    // ═══════════ 三、审批申请分页（相对量） ═══════════
    console.log("\n三、审批申请分页")
    const a1 = await api(admin, "GET", "/api/approvals/my")
    ok("默认一页 20 条", recs(a1).length === 20, `本页=${recs(a1).length}`)
    ok("total = 基线 + 25", pageOf(a1).total === baseAll + 25, `total=${pageOf(a1).total} 基线=${baseAll}`)
    const aTotal = pageOf(a1).total
    const a3 = await api(admin, "GET", "/api/approvals/my?page=3&size=10")
    const expectA3 = aTotal > 20 ? Math.min(10, aTotal - 20) : 0
    ok(`第 3 页是剩下的 ${expectA3} 条（修前：每次都是全部）`, recs(a3).length === expectA3,
      `本页=${recs(a3).length}`)
    const ap1 = recs(await api(admin, "GET", "/api/approvals/my?page=1&size=10")).map((r) => r.id)
    const ap2 = recs(await api(admin, "GET", "/api/approvals/my?page=2&size=10")).map((r) => r.id)
    ok("第 1 页与第 2 页不重叠", ap1.every((id) => !ap2.includes(id)),
      `交集=${JSON.stringify(ap1.filter((id) => ap2.includes(id)))}`)
    const aFar = await api(admin, "GET", "/api/approvals/my?page=999&size=10")
    ok("越界空页 + total 不变",
      recs(aFar).length === 0 && pageOf(aFar).total === baseAll + 25,
      `本页=${recs(aFar).length} total=${pageOf(aFar).total}`)
    const abad = await api(admin, "GET", "/api/approvals/my?size=0")
    ok("审批申请 size=0 → 400", abad.status === 400 && String(abad.body?.message || "").includes("size 至少 1"),
      `status=${abad.status} msg=${abad.body?.message}`)
    const ac = await api(admin, "GET", "/api/approvals/my/counts")
    ok("审批 counts：全部 = 基线 + 25，待处理也在里面",
      ac.status === 200 && ac.body?.data?.all === baseAll + 25 && ac.body?.data?.pending >= 25,
      JSON.stringify(ac.body?.data))
    const mc = await api(mtoken, "GET", "/api/approvals/my/counts")
    ok("成员自己没提过审批：counts 全是 0（不是把别人的算进来）",
      mc.status === 200 && mc.body?.data?.all === 0, JSON.stringify(mc.body?.data))

    // ═══════════ 四、界面：我的申请（成员视角，数字能对账） ═══════════
    console.log("\n四、界面：我的申请")
    browser = await chromium.launch()
    const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
    const page = await ctx.newPage()
    await page.goto(`${WEB}/login`, { waitUntil: "domcontentloaded" })
    await page.evaluate(([t]) => {
      localStorage.setItem("token", t)
      localStorage.setItem("mimo_tour_state", JSON.stringify(Object.fromEntries(
        ["welcome", "board", "collab"].map((k) => [k, { status: "done", v: 2, at: "2020-01-01T00:00:00.000Z" }]))))
    }, [mtoken])
    const stripOverlay = async () => {
      await page.evaluate(() => {
        document.querySelectorAll(".driver-overlay, .driver-popover").forEach((n) => n.remove())
        document.body.classList.remove("driver-active", "driver-fade")
      })
    }

    await page.goto(`${WEB}/my-requests`, { waitUntil: "domcontentloaded" })
    await page.waitForSelector(".req-page .el-table__row", { timeout: 25000 })
    await stripOverlay()
    await page.waitForTimeout(800)

    const tabLabel = await page.locator(".el-tabs__item", { hasText: "变更申请" }).first().innerText()
    ok("「变更申请」页签角标是总数 25（不是本页 20）", tabLabel.includes("25"), `文案=${tabLabel.replace(/\n/g, " ")}`)

    const rows1 = await page.locator(".req-page .el-table__row").count()
    ok("第 1 页渲染 20 行（默认页大小）", rows1 === 20, `行数=${rows1}`)

    const pagerText = await page.locator(".req-pager").first().innerText()
    ok("分页器写「共 25 条」（数字由后端给）", pagerText.includes("25"), `文案=${pagerText.replace(/\n/g, " ")}`)

    const allRadio = await page.locator(".req-filters .el-radio-button").first().innerText()
    const pendingRadio = await page.locator(".req-filters .el-radio-button", { hasText: "待处理" }).first().innerText()
    ok("状态栏第一格是「全部 25」", allRadio.includes("25"), `文案=${allRadio.replace(/\n/g, " ")}`)
    ok("「待处理」那格写着 24（撤回一条之后的真实数）", pendingRadio.includes("24"),
      `文案=${pendingRadio.replace(/\n/g, " ")}`)

    const firstPageKeys = await page.locator(".req-page .el-table__row .req-issue__key").allInnerTexts()
    const pager2 = page.locator(".req-pager .number", { hasText: "2" }).first()
    ok("分页器上有第 2 页", (await pager2.count()) > 0, "没找到页码 2")
    if ((await pager2.count()) > 0) {
      await pager2.click()
      await page.waitForTimeout(1500)
      const rows2 = await page.locator(".req-page .el-table__row").count()
      const secondPageKeys = await page.locator(".req-page .el-table__row .req-issue__key").allInnerTexts()
      ok("点第 2 页之后只剩 5 行（修前永远等于全部的行数）", rows2 === 5, `行数=${rows2}`)
      ok("第 2 页的内容和第 1 页不重复",
        secondPageKeys.length > 0 && secondPageKeys.every((k) => !firstPageKeys.includes(k)),
        `重复=${JSON.stringify(secondPageKeys.filter((k) => firstPageKeys.includes(k)))}`)
      const pagerText2 = await page.locator(".req-pager").first().innerText()
      ok("翻到第 2 页「共 25 条」不变（总数不跟着页走）", pagerText2.includes("25"),
        `文案=${pagerText2.replace(/\n/g, " ")}`)
    }

    await page.locator(".req-filters .el-radio-button", { hasText: "已撤回" }).first().click()
    await page.waitForTimeout(1500)
    const withdrawnRows = await page.locator(".req-page .el-table__row").count()
    ok("筛「已撤回」只剩 1 行", withdrawnRows === 1, `行数=${withdrawnRows}`)
    const withdrawnPager = await page.locator(".req-pager").first().innerText()
    ok("这时的分页器写「共 1 条」", withdrawnPager.includes("共 1 条"), `文案=${withdrawnPager.replace(/\n/g, " ")}`)

    // ═══════════ 五、界面：审批管理页的「我的申请」（admin 视角，用 API 的总数对账） ═══════════
    console.log("\n五、界面：审批管理页的「我的申请」")
    const adminTotal = (await api(admin, "GET", "/api/approvals/my/counts")).body?.data?.all ?? 0
    const ctx2 = await browser.newContext({ viewport: { width: 1440, height: 900 } })
    const page2 = await ctx2.newPage()
    await page2.goto(`${WEB}/login`, { waitUntil: "domcontentloaded" })
    await page2.evaluate(([t]) => {
      localStorage.setItem("token", t)
      localStorage.setItem("mimo_tour_state", JSON.stringify(Object.fromEntries(
        ["welcome", "board", "collab"].map((k) => [k, { status: "done", v: 2, at: "2020-01-01T00:00:00.000Z" }]))))
    }, [admin])
    await page2.goto(`${WEB}/admin/approvals`, { waitUntil: "domcontentloaded" })
    await page2.waitForTimeout(1800)
    await page2.evaluate(() => {
      document.querySelectorAll(".driver-overlay, .driver-popover").forEach((n) => n.remove())
      document.body.classList.remove("driver-active", "driver-fade")
    })
    await page2.locator(".el-tabs__item", { hasText: "我的申请" }).first().click()
    await page2.waitForTimeout(1800)
    const mgrPagerCount = await page2.locator(".approval-page__pager").count()
    ok("审批管理页的「我的申请」也有分页器", mgrPagerCount > 0, `count=${mgrPagerCount}`)
    if (mgrPagerCount > 0) {
      const txt = await page2.locator(".approval-page__pager").first().innerText()
      ok(`分页器里的总数对得上 API（${adminTotal}）`, txt.includes(String(adminTotal)),
        `文案=${txt.replace(/\n/g, " ")} 期望含 ${adminTotal}`)
    }
  } finally {
    if (browser) await browser.close().catch(() => {})
    // 清理放 finally：探针中途崩了也不能把 25 张卡 / 25 条审批留在库里
    const dp = await api(admin, "DELETE", `/api/projects/${projectId}`).catch(() => ({ status: 0 }))
    const purge = await api(admin, "DELETE", `/api/recycle-bin/PROJECT/${projectId}`).catch(() => ({ status: 0 }))
    ok("清理：临时项目已删除并彻底删除", dp.status === 200 && purge.status === 200,
      `del=${dp.status} purge=${purge.status}`)
    // 顺序有讲究：先确认"申请跟着项目一起没了"，再删账号 —— 账号删了就没 token 去问这条了
    const leftCr = await api(mtoken, "GET", "/api/issue-change-requests/my/counts")
    ok("清理：成员的申请跟着项目一起没了（不是留在库里）",
      (leftCr.body?.data?.all ?? -1) === 0, JSON.stringify(leftCr.body?.data))
    if (memberId) await api(admin, "DELETE", `/api/admin/users/${memberId}?force=true`).catch(() => {})
    // 团队是软删（打墓碑）：接口 200 就算清干净，物理残留由 e2e/cleanup-residue.sql 统一扫。
    // 别在这里 .catch(() => {}) 一口气吞掉 —— 吞掉的错误最后都会变成"库里怎么多了几个团队"。
    const dt = await api(admin, "DELETE", `/api/teams/${teamId}`).catch(() => ({ status: 0 }))
    ok("清理：临时团队已删除（打墓碑，靠 cleanup-residue.sql 物理清）", dt.status === 200, `status=${dt.status}`)
  }

  console.log(`\n=== 结果：${pass}/${pass + fail} ===`)
  if (fail) {
    console.log("失败项：")
    failures.forEach((f) => console.log("  - " + f))
    process.exitCode = 1
  }
}

main().catch((e) => {
  console.error("\n探针崩了：", e)
  process.exitCode = 1
})
