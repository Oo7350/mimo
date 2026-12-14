/**
 * v2.22.44 探针：被驳回 / 撤回 / 作废之后，"基于这条重提"这条路。
 *
 * 修前实测（`measure-2244.py`）：
 *   · 三个可能的草稿端点全 404 —— 想再提一次只能自己记住当初要改哪几项，回那张卡手打一遍；
 *   · 那条申请的可操作字段 `canApprove/canWithdraw/canVoid` 全 false、`reviewerHint` 是 null ——
 *     卡片上一个按钮都没有（"操作"那一列是空的），没人告诉你下一步能做什么；
 *   · 这期间别人可能已经改过同样的字段：照记忆重提，就是拿一份过时的心智提交上去。
 *
 * 这一套守的事实：
 *   1. 草稿把原字段原样带回来，并给出**现在该基于的版本**（拿它提交不会 409）；
 *   2. 逐项说清"现在是什么值"：`UNCHANGED` / `DRIFTED`（被人改过）/ `ALREADY_APPLIED`（已经是目标值）；
 *   3. 要改的字段都已经生效时**不给点不动的按钮**，直接说"不用重提"；
 *   4. 这张卡又有待审申请时明说"等那条处理完"；
 *   5. 还在等审批 / 已经通过的申请不谈重提（400，说清为什么）；
 *   6. 工作项被删了指路「回收站」，没权限的人 403；
 *   7. 界面上真的能点：卡片上有「基于这条重提」，「我的申请」能跳回那张卡、弹窗里写着"现在是什么值"。
 *
 * 用法：node e2e/change-request-resubmit.mjs http://localhost:5173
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
  try { json = text ? JSON.parse(text) : null } catch { /* 非 JSON */ }
  return { status: res.status, body: json, text }
}

async function login(username, password = '123456') {
  const r = await api(null, 'POST', '/api/auth/login', { username, password })
  if (r.status !== 200) throw new Error(`登录失败 ${username}: ${r.status} ${r.text.slice(0, 120)}`)
  return r.body.data.token
}

function listOf(resp) {
  const d = resp.body?.data
  return Array.isArray(d) ? d : (d?.records || [])
}

async function main() {
  console.log('\n=== 基于这条重提（v2.22.44）===\n')
  const admin = await login('admin')

  const team = await api(admin, 'POST', '/api/teams', { name: `zzrs${stamp}`, description: '重提' })
  const teamId = team.body?.data?.id
  ok('建临时团队', team.status === 200, `status=${team.status}`)

  async function makeUser(tag) {
    const name = `zzrs${tag}${stamp}`
    await api(admin, 'POST', '/api/auth/register', {
      username: name, password: '123456', email: `${name}@mimo.local`, nickname: name,
    })
    const found = await api(admin, 'GET', `/api/admin/users?keyword=${name}`)
    const id = (found.body?.data?.records || [])[0]?.id
    await api(admin, 'POST', `/api/teams/${teamId}/members`, { userId: id, role: 'MEMBER' })
    return { id, name, token: await login(name) }
  }
  const m = await makeUser('m')
  const n = await makeUser('n')
  ok('两个临时账号都能登录', !!m.token && !!n.token)

  const proj = await api(admin, 'POST', '/api/projects', {
    name: `zzrs项目${stamp}`, key: `RS${stamp.slice(-4)}`, teamId, template: 'SCRUM',
  })
  const projectId = proj.body?.data?.id
  for (const u of [m, n]) {
    await api(admin, 'POST', `/api/projects/${projectId}/members`, { userId: u.id, role: 'MEMBER' })
  }
  const board = await api(admin, 'GET', `/api/board/${projectId}`)
  const firstCol = (board.body?.data?.columns || [])[0]?.id
  async function makeIssue(title, extra = {}) {
    const r = await api(admin, 'POST', '/api/issues', {
      projectId, title, type: 'TASK', status: 'TODO', priority: 'MEDIUM',
      columnId: firstCol, reporterId: m.id, ...extra,
    })
    return r.body?.data
  }
  const i1 = await makeIssue(`重提靶子${stamp}`)
  ok('建两张卡（报告人 = M）', !!i1?.id, JSON.stringify(i1 || {}).slice(0, 100))

  async function submit(req) {
    return api(m.token, 'POST', `/api/issues/${i1.id}/change-requests`, req)
  }
  async function draft(id, token = m.token) {
    return api(token, 'GET', `/api/issue-change-requests/${id}/resubmit-draft`)
  }

  // ══════════ 一、草稿内容：原样带回 + 用现在的版本 ══════════
  console.log('── 一、草稿内容 ──')
  const r1 = await submit({ baseVersion: 1, proposedChanges: { priority: 'HIGH' }, changeReason: `赶不上就降级${stamp}` })
  const r1Id = r1.body?.data?.id
  const rej1 = await api(admin, 'PUT', `/api/issue-change-requests/${r1Id}/reject`, { note: `先别改${stamp}` })
  ok('M 提一条、管理员驳回', rej1.status === 200 && rej1.body?.data?.status === 'REJECTED',
    `status=${rej1.status}`)

  const d1 = await draft(r1Id)
  ok('被驳回的申请能拿到草稿 → 200', d1.status === 200, `status=${d1.status} ${d1.text.slice(0, 120)}`)
  ok('草稿给出"现在该基于的版本"', d1.body?.data?.baseVersion === 1, `baseVersion=${d1.body?.data?.baseVersion}`)
  ok('也记住原申请基于哪个版本', d1.body?.data?.originalBaseVersion === 1,
    `originalBaseVersion=${d1.body?.data?.originalBaseVersion}`)
  ok('原字段原样带回来', d1.body?.data?.resubmitFields?.priority === 'HIGH',
    JSON.stringify(d1.body?.data?.resubmitFields))
  ok('带上上次的驳回说明（重提得知道自己为什么没过）',
    (d1.body?.data?.previousReviewNote || '').includes(stamp), `note=${d1.body?.data?.previousReviewNote}`)
  ok('逐项说清现在是 UNCHANGED（没人动过）', d1.body?.data?.fields?.[0]?.status === 'UNCHANGED',
    JSON.stringify(d1.body?.data?.fields?.[0]))
  ok('可以重提', d1.body?.data?.canResubmit === true, `canResubmit=${d1.body?.data?.canResubmit}`)

  // 拿着草稿直接提交：不 409，且真的能过
  const fromDraft = await submit({
    baseVersion: d1.body.data.baseVersion,
    proposedChanges: d1.body.data.resubmitFields,
    changeReason: `按草稿重提${stamp}`,
  })
  ok('拿草稿直接重提 → 200（baseVersion 是现在的版本）', fromDraft.status === 200,
    `status=${fromDraft.status} ${fromDraft.text.slice(0, 120)}`)
  const r2Id = fromDraft.body?.data?.id
  const appr2 = await api(admin, 'PUT', `/api/issue-change-requests/${r2Id}/approve`, { note: '可以' })
  ok('重提的那条通过了，卡上的优先级真的变了',
    appr2.status === 200 && appr2.body?.data?.status === 'APPROVED', `status=${appr2.status}`)
  const issueAfter = await api(admin, 'GET', `/api/issues/${i1.id}`)
  ok('优先级现在就是 HIGH', issueAfter.body?.data?.priority === 'HIGH',
    `priority=${issueAfter.body?.data?.priority}`)

  // ══════════ 二、"要改的都生效了"就不给点不动的按钮 ══════════
  console.log('── 二、已经生效的申请 ──')
  const d1b = await draft(r1Id)
  ok('同一份草稿现在说"已经是目标值"', d1b.body?.data?.fields?.[0]?.status === 'ALREADY_APPLIED',
    JSON.stringify(d1b.body?.data?.fields?.[0]))
  ok('并明确说不用重提', d1b.body?.data?.canResubmit === false && (d1b.body?.data?.why || '').includes('已经是那个值'),
    `why=${d1b.body?.data?.why}`)
  ok('建议提交的字段为空（免得提交被 400"内容与当前版本一致"）',
    Object.keys(d1b.body?.data?.resubmitFields || {}).length === 0,
    JSON.stringify(d1b.body?.data?.resubmitFields))

  // ══════════ 三、被改过的字段要标出来 ══════════
  console.log('── 三、期间被别人改过 ──')
  const r3 = await submit({ baseVersion: 2, proposedChanges: { title: `我想改成${stamp}` }, changeReason: `标题先不动${stamp}` })
  const r3Id = r3.body?.data?.id
  await api(admin, 'PUT', `/api/issue-change-requests/${r3Id}/reject`, { note: '标题再议' })
  const r4 = await submit({ baseVersion: 2, proposedChanges: { title: `别人改成${stamp}` }, changeReason: `我先改${stamp}` })
  const r4Id = r4.body?.data?.id
  await api(admin, 'PUT', `/api/issue-change-requests/${r4Id}/approve`, { note: '过' })

  const d3 = await draft(r3Id)
  const drift = d3.body?.data?.fields?.[0]
  ok('被改过的字段标成 DRIFTED', drift?.status === 'DRIFTED', JSON.stringify(drift))
  ok('并写清"现在"是什么值（不是当初的基线值）',
    String(drift?.atNow || '').includes(stamp) && String(drift?.atNow || '').includes('别人改成'),
    `atNow=${drift?.atNow}`)
  ok('基线值也还在（看得出变化方向）', String(drift?.atBase || '').includes('重提靶子'),
    `atBase=${drift?.atBase}`)
  ok('仍然可以重提，但提醒核对', d3.body?.data?.canResubmit === true
    && /改过/.test(d3.body?.data?.why || ''), `why=${d3.body?.data?.why}`)

  // ══════════ 四、又有待审申请时不给按钮 ══════════
  console.log('── 四、又有一条在审 ──')
  const r5 = await submit({ baseVersion: 3, proposedChanges: { description: `新描述${stamp}` }, changeReason: `补描述${stamp}` })
  const r5Id = r5.body?.data?.id
  const d3b = await draft(r3Id)
  ok('又有一条待审时不建议重提', d3b.body?.data?.canResubmit === false, `why=${d3b.body?.data?.why}`)
  ok('并说清等那条处理完', (d3b.body?.data?.why || '').includes('待审批'), `why=${d3b.body?.data?.why}`)

  const d5 = await draft(r5Id)
  ok('待审的那条本身不谈重提 → 400', d5.status === 400, `status=${d5.status}`)
  ok('并说清"还在等审批"', (d5.body?.message || '').includes('还在等审批'), `message=${d5.body?.message}`)

  await api(admin, 'PUT', `/api/issue-change-requests/${r5Id}/approve`, { note: '过' })
  const d5b = await draft(r5Id)
  ok('通过之后再说重提 → 400', d5b.status === 400, `status=${d5b.status}`)
  ok('并说清"已经通过了"', (d5b.body?.message || '').includes('已经通过了'), `message=${d5b.body?.message}`)

  // ══════════ 五、工作项被删 / 没权限 ══════════
  console.log('── 五、边界 ──')
  const i2 = await makeIssue(`会被删掉的卡${stamp}`)
  const r6 = await api(m.token, 'POST', `/api/issues/${i2.id}/change-requests`,
    { baseVersion: 1, proposedChanges: { priority: 'LOW' }, changeReason: `要被删${stamp}` })
  const r6Id = r6.body?.data?.id
  await api(admin, 'PUT', `/api/issue-change-requests/${r6Id}/reject`, { note: '不做' })
  const del = await api(admin, 'DELETE', `/api/issues/${i2.id}`)
  ok('把那张卡删了（软删）', del.status === 200, `status=${del.status}`)
  // v2.22.45（BUG-245）之后口径变了：删卡**不再**把这卡身上的申请/评论/附件物理删掉
  // （否则"恢复"出来的卡就没有审批经过了）。所以这里能查到的是一条"卡在墓碑里"的 404：
  // 不是"这条申请不存在"，而是"它那张卡被删了 —— 去回收站恢复就能接着提"。
  const d6 = await draft(r6Id)
  ok('工作项在墓碑里时草稿接口 404（不给一份指向已删卡的草稿）', d6.status === 404, `status=${d6.status}`)
  ok('并说清不是"申请没了"，而是"卡被删了、先去回收站恢复"',
    (d6.body?.message || '').includes('工作项') && (d6.body?.message || '').includes('回收站'),
    `message=${d6.body?.message}`)
  // 恢复那张卡之后，这条申请连同草稿都还在 —— 这就是"删卡没砍数据"的正向证据
  const restoreIssue = await api(admin, 'POST', `/api/recycle-bin/ISSUE/${i2.id}/restore`)
  ok('把那张卡从回收站恢复回来', restoreIssue.status === 200, `status=${restoreIssue.status}`)
  const d6b = await draft(r6Id)
  ok('恢复之后草稿又能拿到了（申请没被删掉过）', d6b.status === 200, `status=${d6b.status}`)

  await api(admin, 'DELETE', `/api/projects/${projectId}/members/${n.id}`)
  const dAsOutsider = await draft(r1Id, n.token)
  ok('被请出项目的人拿不到草稿 → 403', dAsOutsider.status === 403,
    `status=${dAsOutsider.status} ${dAsOutsider.text.slice(0, 100)}`)

  // ══════════ 六、界面 ══════════
  console.log('── 六、界面 ──')
  const browser = await chromium.launch()
  const ctx = await browser.newContext({ viewport: { width: 1440, height: 950 } })
  const page = await ctx.newPage()
  try {
    await page.goto(`${WEB}/login`, { waitUntil: 'domcontentloaded' })
    await page.evaluate(([t]) => {
      localStorage.setItem('token', t)
      localStorage.setItem('mimo_tour_state', JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab']
        .map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))))
    }, [m.token])
    const stripOverlay = async () => {
      await page.evaluate(() => {
        document.querySelectorAll('.driver-overlay, .driver-popover').forEach((node) => node.remove())
        document.body.classList.remove('driver-active', 'driver-fade')
      })
    }

    // ① 工作项里那张被驳回的卡片：有「基于这条重提」
    await page.goto(`${WEB}/issues/${i1.id}`, { waitUntil: 'domcontentloaded' })
    await page.waitForTimeout(2200)
    await stripOverlay()
    await page.getByText('版本与变更', { exact: true }).first().click()
    await page.waitForTimeout(1500)
    const rejectedCard = page.locator('.request-card', { hasText: '标题先不动' }).first()
    ok('被驳回的卡片上出现「基于这条重提」',
      (await rejectedCard.locator('button', { hasText: '重提' }).count()) >= 1,
      (await rejectedCard.innerText()).replace(/\n/g, ' | ').slice(0, 200))

    // ② 「我的申请」→ 重提 → 跳回那张卡并弹窗
    await page.goto(`${WEB}/my-requests`, { waitUntil: 'domcontentloaded' })
    await page.waitForSelector('.req-page', { timeout: 20000 })
    await stripOverlay()
    await page.waitForTimeout(1200)
    await page.getByText('已驳回', { exact: true }).first().click()
    await page.waitForTimeout(1200)
    const row = page.locator('.req-page tr', { hasText: '标题先不动' }).first()
    ok('「我的申请」筛已驳回能看到这条', (await row.count()) >= 1)
    await row.locator('button', { hasText: '重提' }).first().click()
    await page.waitForTimeout(2500)
    ok('点了重提会跳回那张卡（带着 resubmit 意图，没被中转吞掉）',
      page.url().includes(`issue=${i1.id}`) && page.url().includes('resubmit='), page.url())
    await stripOverlay()
    const dialog = page.locator('.el-dialog', { hasText: '提交需求变更' }).first()
    ok('弹窗自己打开了', (await dialog.isVisible().catch(() => false)), 'dialog 没出现')
    const dlgText = (await dialog.innerText().catch(() => '')).replace(/\n/g, ' | ')
    ok('弹窗里写明"基于哪条申请重提"', /基于/.test(dlgText) && /被驳回/.test(dlgText), dlgText.slice(0, 240))
    ok('也写明"现在是什么值"（被人改过）', /之后被人改过/.test(dlgText), dlgText.slice(0, 240))
    const inputValues = await dialog.locator('input').evaluateAll((ns) => ns.map((n) => n.value))
    ok('标题框里带的是这条申请当初想改的值', inputValues.includes(`我想改成${stamp}`),
      JSON.stringify(inputValues).slice(0, 200))
    ok('"现在是什么值"那一列写的是别人改的值', dlgText.includes(`别人改成${stamp}`), dlgText.slice(0, 260))
  } finally {
    await browser.close().catch(() => {})
  }

  // ══════════ 七、自清理 ══════════
  console.log('── 七、自清理 ──')
  await api(admin, 'DELETE', `/api/projects/${projectId}`)
  await api(admin, 'DELETE', `/api/recycle-bin/PROJECT/${projectId}`)
  await api(admin, 'DELETE', `/api/teams/${teamId}`)
  for (const u of [m, n]) {
    const found = await api(admin, 'GET', `/api/admin/users?keyword=${u.name}`)
    const id = (found.body?.data?.records || [])[0]?.id
    if (id) await api(admin, 'DELETE', `/api/admin/users/${id}?force=true`)
  }
  const left = await api(admin, 'GET', '/api/recycle-bin?type=PROJECT&size=100')
  const mineLeft = (left.body?.data?.records || []).filter((r) => (r.name || '').includes(stamp))
  ok('自己造的项目墓碑清干净了', mineLeft.length === 0,
    `还留着：${mineLeft.map((r) => r.name).join(', ')}`)

  console.log(`\n=== 结果：${pass}/${pass + fail} 通过 ===`)
  if (fail) {
    console.log('\n失败项：')
    failures.forEach((f) => console.log(`  · ${f}`))
    process.exit(1)
  }
}

main().catch((e) => {
  console.error('探针自己崩了：', e)
  process.exit(1)
})
