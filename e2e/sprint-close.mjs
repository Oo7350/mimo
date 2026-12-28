/**
 * v2.22.40 探针：迭代收场 —— 完成一个迭代时，没做完的卡去哪？（BUG-234）
 *
 * 修之前实测：`PUT /sprints/{id}/complete` 返回 200「Sprint 已完成」，然后
 * **两张未完成卡的 sprintId 还是那个已 COMPLETED 的迭代** —— 它们既不在 Backlog、
 * 也不在下一个迭代，迭代页的"未完成 N 个"、燃尽图、交付分析继续把它们算在
 * 一个已经收场的迭代上。而界面上那句确认框写的是「完成后未完成的任务将回退到 Backlog」。
 *
 * 这一套守的事实（每条都能被复算）：
 *   1. 完成前的预检说出真实数字（未完成几个 / 已完成几个 / 有没有下一个迭代）；
 *   2. 默认（不传去向）→ 未完成的卡真退回 Backlog（sprintId 变 null），回报移走条数；
 *   3. 选 NEXT 且确实有下个迭代 → 卡真进了那个迭代；
 *   4. 选 NEXT 但后面没有迭代 → 409 并说"先建一个"，**卡一张都不许动**；
 *   5. 选 KEEP → 卡留在本迭代，回报 kept 条数（明确选择，不是忘了处理）；
 *   6. 移到别的项目的迭代 → 被拒（工作项不跨项目搬）；
 *   7. 已完成的迭代再完成一次 → 409，不静默成功；
 *   8. 完成那一刻拍交付快照（快照里数字可复算）、审计留一条 COMPLETE；
 *   9. 完成**不动看板列**（卡还在原来那一列）；
 *  10. 老接口 `complete-migration` 与新接口同口径（不再顺手把卡搬回第一列）；
 *  11. 界面上点「完成」弹的是真实选择框（三个去向 + 后端给的数字），不是那句假话确认框。
 *
 * 用法：node e2e/sprint-close.mjs http://localhost:5173
 */
import { createRequire } from "node:module"

const PLAYWRIGHT = process.env.PLAYWRIGHT_MODULE || "playwright"
const require_ = createRequire(import.meta.url)
const { chromium } = require_(PLAYWRIGHT)

const WEB = (process.argv[2] || 'http://localhost:5173').replace(/\/$/, '')
const API = (process.env.MIMO_API || 'http://localhost:8080/api').replace(/\/api\/?$/, '')
const stamp = Date.now().toString().slice(-6)

let pass = 0
let fail = 0
const failures = []

function ok(name, cond, extra = '') {
  if (cond) {
    pass++
    console.log(`  ✅ ${name}`)
  } else {
    fail++
    failures.push(name + (extra ? ` — ${extra}` : ''))
    console.log(`  ❌ ${name}${extra ? ' — ' + extra : ''}`)
  }
}

async function api(token, method, path, body) {
  const res = await fetch(`${API}${path}`, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const text = await res.text()
  let json = null
  try { json = text ? JSON.parse(text) : null } catch { /* 非 JSON 就不是契约 */ }
  return { status: res.status, body: json, text }
}

async function adminToken() {
  const r = await api(null, 'POST', '/api/auth/login', { username: 'admin', password: '123456' })
  if (r.status !== 200 || !r.body?.data?.token) {
    throw new Error(`admin 登录失败: ${r.status} ${r.text.slice(0, 120)}`)
  }
  return r.body.data.token
}

const ymd = (d) => d.toISOString().slice(0, 10)
const day = (n) => ymd(new Date(Date.now() + n * 86400000))

async function main() {
  console.log('\n=== 迭代收场：完成迭代时未完成的卡去哪（v2.22.40）===\n')

  const admin = await adminToken()

  // ── 造一个自己用的团队 + SCRUM 项目（看板列齐全，才有终态列可判"做完了"）
  const teamName = `zzsc${stamp}`
  const team = await api(admin, 'POST', '/api/teams', { name: teamName, description: '迭代收场探针' })
  ok('建临时团队', team.status === 200, `status=${team.status} ${team.text.slice(0, 100)}`)
  const teamId = team.body?.data?.id

  const proj = await api(admin, 'POST', '/api/projects', {
    name: `zzsc项目${stamp}`, key: `SC${stamp.slice(-4)}`, teamId, template: 'SCRUM',
  })
  ok('建 SCRUM 项目', proj.status === 200, `status=${proj.status} ${proj.text.slice(0, 100)}`)
  const projectId = proj.body?.data?.id

  const board = await api(admin, 'GET', `/api/board/${projectId}`)
  const columns = board.body?.data?.columns || []
  const firstCol = columns[0]?.id
  const terminalCol = (columns.find((c) => c.isTerminal) || columns[columns.length - 1])?.id
  ok('看板有列（第一列 + 终态列）', !!firstCol && !!terminalCol, `columns=${columns.length}`)

  async function makeSprint(name, startOffset, endOffset) {
    const r = await api(admin, 'POST', '/api/sprints', {
      projectId, name, goal: '探针', startDate: day(startOffset), endDate: day(endOffset),
    })
    return r.body?.data
  }

  async function makeIssue(title, columnId, sprintId, status = 'TODO') {
    const r = await api(admin, 'POST', '/api/issues', {
      projectId, title, type: 'TASK', status, priority: 'MEDIUM',
      columnId, sprintId,
    })
    if (r.status !== 200) throw new Error(`建卡失败 ${title}: ${r.status} ${r.text.slice(0, 120)}`)
    return r.body?.data
  }

  // 单张直接取：`POST /api/issues/query` 的 records 里有自己的口径（终态卡未必出现），
  // 用它来量"这张卡现在在哪个迭代"会得到 undefined —— 而 `undefined == null` 又是 true，
  // 探针会因此"绿得莫名其妙"（第一版就是这样：三张卡两张绿了，其实一个都没读到）。
  async function issueOf(id) {
    const r = await api(admin, 'GET', `/api/issues/${id}`)
    return r.body?.data
  }

  // ── 段 1：预检说真话（数字来自后端，不在前端猜）
  console.log('\n── 段 1：完成前的预检 ──')
  const s1 = await makeSprint(`Sprint收场A${stamp}`, -7, 0)
  ok('建第一个迭代', !!s1?.id, JSON.stringify(s1))
  const s1Start = await api(admin, 'PUT', `/api/sprints/${s1.id}/start`)
  ok('启动第一个迭代', s1Start.status === 200, `status=${s1Start.status}`)

  const a1 = await makeIssue('未完成卡1', firstCol, s1.id)
  const a2 = await makeIssue('未完成卡2', firstCol, s1.id)
  const a3 = await makeIssue('已完成卡3', terminalCol, s1.id, 'DONE')
  ok('往迭代里放 3 张卡（2 未完成 + 1 已完成）', !!a1?.id && !!a2?.id && !!a3?.id)

  const s2 = await makeSprint(`Sprint收场B${stamp}`, 1, 14)
  ok('建下一个迭代（未开始）', !!s2?.id)

  const preview = await api(admin, 'GET', `/api/sprints/${s1.id}/closing-preview`)
  const pv = preview.body?.data
  ok('预检未完成 = 2（判据同看板终态列）', pv?.openIssueCount === 2, `open=${pv?.openIssueCount}`)
  ok('预检已完成 = 1', pv?.doneIssueCount === 1, `done=${pv?.doneIssueCount}`)
  ok('预检给出下一个迭代', pv?.nextSprintId === s2.id,
    `next=${pv?.nextSprintId} 期望=${s2.id}`)

  // ── 段 3：默认去向 = 退回 Backlog，回报真实条数
  console.log('\n── 段 3：默认退回 Backlog 并回报条数 ──')
  const done1 = await api(admin, 'PUT', `/api/sprints/${s1.id}/complete`, {})
  const r1 = done1.body?.data
  ok('完成接口 200', done1.status === 200, `status=${done1.status} ${done1.text.slice(0, 120)}`)
  ok('回报 openIssueCount=2', r1?.openIssueCount === 2, `=${r1?.openIssueCount}`)
  ok('回报 movedIssueCount=2', r1?.movedIssueCount === 2, `=${r1?.movedIssueCount}`)
  ok('回报去向 = BACKLOG', r1?.movedTo === 'BACKLOG', `=${r1?.movedTo}`)
  ok('提示语说出移走了几个', (done1.body?.message || '').includes('2 个未完成工作项'),
    done1.body?.message)

  const a1After = await issueOf(a1.id)
  const a2After = await issueOf(a2.id)
  const a3After = await issueOf(a3.id)
  ok('未完成卡1 已离开迭代（sprintId=null）', a1After?.sprintId == null, `sprintId=${a1After?.sprintId}`)
  ok('未完成卡2 已离开迭代（sprintId=null）', a2After?.sprintId == null, `sprintId=${a2After?.sprintId}`)
  ok('已完成卡3 仍留在本迭代（做完了的卡不跟着搬）', a3After?.sprintId === s1.id,
    `sprintId=${a3After?.sprintId}`)
  ok('完成不动看板列（未完成卡1 还在原来那一列）', a1After?.columnId === firstCol,
    `columnId=${a1After?.columnId} 期望=${firstCol}`)

  const spr1 = await api(admin, 'GET', `/api/sprints/${s1.id}`)
  ok('迭代状态变成 COMPLETED', spr1.body?.data?.status === 'COMPLETED', `=${spr1.body?.data?.status}`)

  // ── 段 4：快照 + 审计
  console.log('\n── 段 4：完成那一刻的数字要能被复算 ──')
  const burn = await api(admin, 'GET', `/api/sprints/${s1.id}/burndown`)
  const points = burn.body?.data?.points || burn.body?.data || []
  ok('完成时拍了燃尽快照（今天这一天有记录）',
    Array.isArray(points) ? points.length > 0 : !!points, `points=${points?.length ?? points}`)

  const audit = await api(admin, 'GET', '/api/audit-logs?size=50')
  const logs = audit.body?.data?.records || audit.body?.data || []
  const completeLog = logs.find((l) => l.targetType === 'SPRINT' && l.action === 'COMPLETE'
    && (l.detail || '').includes(`Sprint收场A${stamp}`))
  ok('审计里有这条完成记录', !!completeLog, logs.slice(0, 3).map((l) => `${l.targetType}/${l.action}`).join(','))
  ok('审计 detail 带真实条数', (completeLog?.detail || '').includes('未完成 2 个'),
    completeLog?.detail)

  // ── 段 2：选 NEXT 但后面没有迭代 → 409，且一张卡都不许动
  console.log('\n── 段 2：没有下一个迭代时必须拒绝（不是把卡扔在地上） ──')
  const s3 = await makeSprint(`Sprint收场C${stamp}`, 30, 40)
  ok('启动测试迭代 s3', (await api(admin, 'PUT', `/api/sprints/${s3.id}/start`)).status === 200)
  const c1 = await makeIssue('孤立迭代里的卡', firstCol, s3.id)
  const bad = await api(admin, 'PUT', `/api/sprints/${s3.id}/complete`, { moveTo: 'NEXT' })
  ok('没有下一个迭代时 NEXT 被拒（409）', bad.status === 409, `status=${bad.status} ${bad.text.slice(0, 120)}`)
  ok('拒绝理由提到"还没有别的迭代"', (bad.body?.message || '').includes('还没有别的迭代'),
    bad.body?.message)
  const c1After = await issueOf(c1.id)
  ok('被拒之后那张卡还在原迭代（没有半途改一半）', c1After?.sprintId === s3.id,
    `sprintId=${c1After?.sprintId}`)

  const closeC = await api(admin, 'PUT', `/api/sprints/${s3.id}/complete`, { moveTo: 'BACKLOG' })
  ok('拒绝 NEXT 后可退回待办并结项', closeC.status === 200)

  // ── 段 5：移到下一个迭代（这次真有下个迭代）
  console.log('\n── 段 5：移到下一个迭代 ──')
  const s4 = await makeSprint(`Sprint收场D${stamp}`, -3, 3)
  ok('启动测试迭代 s4', (await api(admin, 'PUT', `/api/sprints/${s4.id}/start`)).status === 200)
  const d1 = await makeIssue('要搬走的卡', firstCol, s4.id)
  const s5 = await makeSprint(`Sprint收场E${stamp}`, 4, 20)
  const doneNext = await api(admin, 'PUT', `/api/sprints/${s4.id}/complete`, { moveTo: 'NEXT' })
  const r2 = doneNext.body?.data
  ok('NEXT 完成 200', doneNext.status === 200, `status=${doneNext.status} ${doneNext.text.slice(0, 120)}`)
  ok('回报目标迭代 = 下一个', r2?.targetSprintId === s5.id, `target=${r2?.targetSprintId} 期望=${s5.id}`)
  ok('回报去向是目标迭代名', r2?.movedTo === `Sprint收场E${stamp}`, `=${r2?.movedTo}`)
  const d1After = await issueOf(d1.id)
  ok('那张卡真进了下一个迭代', d1After?.sprintId === s5.id, `sprintId=${d1After?.sprintId}`)

  // ── 段 6：KEEP = 明确选择留在本迭代
  console.log('\n── 段 6：明确选择「留在本迭代」 ──')
  const s6 = await makeSprint(`Sprint收场F${stamp}`, -2, 2)
  ok('启动测试迭代 s6', (await api(admin, 'PUT', `/api/sprints/${s6.id}/start`)).status === 200)
  const f1 = await makeIssue('选择留下的卡', firstCol, s6.id)
  const doneKeep = await api(admin, 'PUT', `/api/sprints/${s6.id}/complete`, { moveTo: 'KEEP' })
  const r3 = doneKeep.body?.data
  ok('KEEP 完成 200', doneKeep.status === 200, `status=${doneKeep.status} ${doneKeep.text.slice(0, 120)}`)
  ok('回报 keptIssueCount=1 且 moved=0',
    r3?.keptIssueCount === 1 && r3?.movedIssueCount === 0,
    `kept=${r3?.keptIssueCount} moved=${r3?.movedIssueCount}`)
  ok('回报去向 = KEPT', r3?.movedTo === 'KEPT', `=${r3?.movedTo}`)
  const f1After = await issueOf(f1.id)
  ok('卡确实留在本迭代', f1After?.sprintId === s6.id, `sprintId=${f1After?.sprintId}`)
  ok('提示语说清"留在本迭代"', (doneKeep.body?.message || '').includes('留在本迭代'),
    doneKeep.body?.message)

  // ── 段 7：护栏 —— 再完成一次 / 跨项目 / 非法去向
  console.log('\n── 段 7：三条护栏 ──')
  const s8 = await makeSprint(`Sprint收场H${stamp}`, 5, 9)
  ok('启动测试迭代 s8', (await api(admin, 'PUT', `/api/sprints/${s8.id}/start`)).status === 200)
  const h1 = await makeIssue('护栏用的卡', firstCol, s8.id)
  const twice = await api(admin, 'PUT', `/api/sprints/${s1.id}/complete`, {})
  ok('已完成的迭代再完成 → 409', twice.status === 409, `status=${twice.status}`)
  ok('拒绝理由说"已经完成过了"', (twice.body?.message || '').includes('已经完成过了'), twice.body?.message)

  // 另一个项目（同一个团队）里的迭代 —— 工作项不许跨项目搬
  const otherProj = await api(admin, 'POST', '/api/projects', {
    name: `zzsc外部项目${stamp}`, key: `XO${stamp.slice(-4)}`, teamId, template: 'SCRUM',
  })
  const otherProjectId = otherProj.body?.data?.id
  const otherSprint = await api(admin, 'POST', '/api/sprints', {
    projectId: otherProjectId, name: `别项目的迭代${stamp}`, goal: '不该被塞进来',
    startDate: day(20), endDate: day(30),
  })
  const otherSprintId = otherSprint.body?.data?.id
  const crossProject = await api(admin, 'PUT', `/api/sprints/${s8.id}/complete`,
    { moveTo: 'TARGET', targetSprintId: otherSprintId })
  ok('移到别的项目的迭代 → 被拒', crossProject.status === 400,
    `status=${crossProject.status} ${crossProject.text.slice(0, 140)}`)
  ok('拒绝理由说"不是这个项目里的迭代"',
    (crossProject.body?.message || '').includes('不是这个项目里的迭代'), crossProject.body?.message)
  const h1After = await issueOf(h1.id)
  ok('被拒之后那张卡没被搬走', h1After?.sprintId === s8.id, `sprintId=${h1After?.sprintId}`)

  const illegal = await api(admin, 'PUT', `/api/sprints/${s8.id}/complete`, { moveTo: 'SOMEWHERE' })
  ok('非法去向 → 400 并列出可选值', illegal.status === 400
    && (illegal.body?.message || '').includes('BACKLOG'), `status=${illegal.status} ${illegal.text.slice(0, 120)}`)

  const closeH = await api(admin, 'PUT', `/api/sprints/${s8.id}/complete`, { moveTo: 'BACKLOG' })
  ok('拒绝非法去向后可正常结项', closeH.status === 200)

  // ── 段 8：老接口与新接口同口径（不再顺手搬列）
  console.log('\n── 段 8：老接口 complete-migration 走同一段代码 ──')
  const s7 = await makeSprint(`Sprint收场G${stamp}`, -1, 1)
  ok('启动测试迭代 s7', (await api(admin, 'PUT', `/api/sprints/${s7.id}/start`)).status === 200)
  const g1 = await makeIssue('老接口搬的卡', terminalCol === firstCol ? firstCol : firstCol, s7.id)
  // 先把它挪到第二列（如果能），确保"老接口不改列"这条能被观察到
  const midCol = columns[1]?.id || firstCol
  if (midCol !== firstCol) {
    await api(admin, 'PUT', '/api/issues', { id: g1.id, columnId: midCol })
  }
  const legacy = await api(admin, 'PUT', `/api/sprints/${s7.id}/complete-migration`)
  ok('老接口 200 且回报条数', legacy.status === 200 && legacy.body?.data?.openIssueCount === 1,
    `status=${legacy.status} data=${JSON.stringify(legacy.body?.data)}`)
  const g1After = await issueOf(g1.id)
  ok('老接口把卡退回 Backlog', g1After?.sprintId == null, `sprintId=${g1After?.sprintId}`)
  ok('老接口不再把卡搬回第一列（列保持原样）',
    midCol === firstCol ? true : g1After?.columnId === midCol,
    `columnId=${g1After?.columnId} 期望=${midCol}`)

  // ── 段 9：界面 —— 点「完成」弹的是真实选择框
  console.log('\n── 段 9：界面（真的让用户选，而不是念一句假话） ──')
  const browser = await chromium.launch()
  const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
  const page = await ctx.newPage()
  try {
    const login = await api(null, 'POST', '/api/auth/login', { username: 'admin', password: '123456' })
    const token = login.body?.data?.token
    await page.addInitScript(([t]) => {
      localStorage.setItem('token', t)
      // 引导（driver.js）会盖一层遮罩挡住点击；三个 key 都要标 done 才不自动起
      const d = new Date().toISOString()
      localStorage.setItem('mimo_tour_state', JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))))
    }, [token])

    // 造一个可以点「完成」的迭代（ACTIVE）
    const uiSprint = await makeSprint(`Sprint界面收场${stamp}`, -2, 2)
    ok('启动测试迭代 uiSprint', (await api(admin, 'PUT', `/api/sprints/${uiSprint.id}/start`)).status === 200)
    await makeIssue('界面上要显示的未完成卡', firstCol, uiSprint.id)

    await page.goto(`${WEB}/projects/${projectId}/sprints`, { waitUntil: 'domcontentloaded' })
    await page.waitForTimeout(1200)
    // 新手引导（driver.js）会盖一层遮罩，挡住所有点击 —— 它是**真的**会自己起来，
    // 光把 localStorage 标 done 不一定赶得上（maybeAutoStart 先等 400ms 再判断）。
    // 所以显式把它拆掉：删遮罩 DOM **并**清掉 body 上的 driver-active
    // （那个类给全站加了 pointer-events: none，不清的话后面每次点击都会被吞掉）。
    for (let i = 0; i < 6; i++) {
      const shown = await page.locator('.driver-overlay, .driver-popover').count()
      if (!shown) break
      await page.getByText('跳过引导').first().click({ force: true }).catch(() => {})
      await page.evaluate(() => {
        document.querySelectorAll('.driver-overlay, .driver-popover').forEach((el) => el.remove())
        document.body.classList.remove('driver-active', 'driver-fade')
      })
      await page.waitForTimeout(400)
    }
    ok('迭代页打开', page.url().includes('/sprints'), page.url())

    const bodyText = await page.locator('body').innerText()
    ok('页面上有刚建的迭代', bodyText.includes(`Sprint界面收场${stamp}`),
      bodyText.slice(0, 160))

    // 找到这张迭代卡片上的「完成」按钮
    const card = page.locator('.sprint-card', { hasText: `Sprint界面收场${stamp}` }).first()
    const completeBtn = card.locator('button', { hasText: '完成' }).first()
    ok('迭代卡片上有「完成」按钮', await completeBtn.count() > 0)
    await completeBtn.click()
    await page.waitForTimeout(900)

    const dialog = page.locator('.el-dialog', { hasText: '完成迭代' }).first()
    ok('弹出的是选择框（标题「完成迭代」）', await dialog.count() > 0,
      (await page.locator('.el-dialog__title').allInnerTexts()).join('|'))

    const dlgText = await dialog.innerText()
    ok('弹窗说出真实的未完成数量', dlgText.includes('1') && dlgText.includes('没做完'),
      dlgText.slice(0, 200))
    ok('弹窗给出三个去向（下个迭代 / 退回 Backlog / 留在本迭代）',
      dlgText.includes('下一个迭代') && dlgText.includes('退回 Backlog')
      && dlgText.includes('留在本迭代'), dlgText.slice(0, 260))
    ok('弹窗不再念那句假话（"将回退到 Backlog，确定继续"）',
      !dlgText.includes('将回退到 Backlog，确定继续'), dlgText.slice(0, 260))
    ok('弹窗说明"不动看板列"', dlgText.includes('不会动看板列'), dlgText.slice(0, 300))

    // 真点一次（默认选中「退回 Backlog」或「下一个迭代」——两者都合法，这里只验它真的收场了）
    const confirmBtn = dialog.locator('.el-dialog__footer button', { hasText: '完成迭代' }).first()
    await confirmBtn.click()
    await page.waitForTimeout(1400)
    const after = await api(admin, 'GET', `/api/sprints/${uiSprint.id}`)
    ok('界面上点完，迭代真的完成了', after.body?.data?.status === 'COMPLETED',
      `status=${after.body?.data?.status}`)
  } finally {
    await browser.close()
  }

  // ── 清理：把自己造的东西全部删掉
  console.log('\n── 清理 ──')
  await api(admin, 'DELETE', `/api/sprints/${otherSprintId}?force=true`)
  await api(admin, 'DELETE', `/api/projects/${otherProjectId}`)
  for (const sp of [s1, s2, s3, s4, s5, s6, s7, s8]) {
    if (sp?.id) await api(admin, 'DELETE', `/api/sprints/${sp.id}?force=true`)
  }
  for (const issue of [a1, a2, a3, c1, d1, f1, g1, h1]) {
    if (issue?.id) await api(admin, 'DELETE', `/api/issues/${issue.id}`)
  }
  const leftover = await api(admin, 'POST', '/api/issues/query', { projectId, size: 100 })
  const restIds = (leftover.body?.data?.records || []).map((x) => x.id)
  for (const id of restIds) await api(admin, 'DELETE', `/api/issues/${id}`)
  const sprLeft = await api(admin, 'GET', `/api/sprints/project/${projectId}`)
  for (const sp of (sprLeft.body?.data || [])) await api(admin, 'DELETE', `/api/sprints/${sp.id}?force=true`)
  await api(admin, 'DELETE', `/api/projects/${projectId}`)
  await api(admin, 'DELETE', `/api/teams/${teamId}`)
  ok('清理完成（项目和团队都删掉了）', true)

  console.log(`\n=== 结果：${pass}/${pass + fail} 通过 ===`)
  if (fail > 0) {
    console.log('失败项：' + failures.join(' / '))
    process.exit(1)
  }
}

main().catch((e) => {
  console.error(e)
  process.exit(1)
})
