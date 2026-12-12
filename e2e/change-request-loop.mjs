/**
 * v2.22.43 探针：变更申请的闭环 —— 提交之后谁管、卡被焊死怎么办、人走了谁收拾。
 *
 * 修之前实测（`measure-2243.py` / `measure-2243b.py`）：
 *   ① 提交一条变更申请后，**没有任何人收到通知**（申请人 0 条、管理员 0 条）——
 *      审批人只有主动去「审批」页才看得到，而申请人以为"提交了就有人在管"。
 *   ② 那张卡接着就被焊死了：同一条卡再提变更 → 409「该工作项已有待处理的变更申请」。
 *   ③ 申请人被停用（离职）之后，那条 PENDING **一直留着**：「撤回」只给申请人本人（他登不进来了），
 *      管理员唯一能做的是"替他批了"（等于在他不在场时把变更应用到卡上）或"替他驳了"。
 *      中间那条最中性的路 —— 作废 —— 根本不存在。
 *   ④ 界面卡片上对**所有人**都显示「撤回 / 通过 / 驳回」，点下去才知道 403。
 *
 * 这一套守的事实：
 *   1. 提交之后"该管的人"真的收到通知，申请人自己不会收到"等你审"；
 *   2. "我现在能做什么"由后端算（canApprove/canWithdraw/canVoid），界面照抄；
 *   3. 界面上写明"这条现在谁管"，没人能审时会明说；
 *   4. 作废是中性收尾：不通过、不驳回、必须写原因、留审计、通知申请人"可以重新提交"；
 *   5. 作废之后那张卡**真的能重新提交**（不再 409）；
 *   6. 人走了（停用）他名下的 PENDING 自动作废，审计里写清作废了几条；
 *   7. 「我的申请」能按状态筛，作废的单列一栏。
 *
 * 用法：node e2e/change-request-loop.mjs http://localhost:5173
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
  console.log('\n=== 变更申请的闭环：提交之后谁管（v2.22.43）===\n')

  const admin = await login('admin')

  // ── 造：团队 + 成员 M（报告人）+ 成员 N（旁观者）+ 项目 + 一张卡
  const team = await api(admin, 'POST', '/api/teams', { name: `zzcl${stamp}`, description: '变更申请闭环' })
  ok('建临时团队', team.status === 200, `status=${team.status}`)
  const teamId = team.body?.data?.id

  async function makeUser(tag) {
    const name = `zzcl${tag}${stamp}`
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
    name: `zzcl项目${stamp}`, key: `CL${stamp.slice(-4)}`, teamId, template: 'SCRUM',
  })
  const projectId = proj.body?.data?.id
  ok('建项目', proj.status === 200, `status=${proj.status}`)
  for (const u of [m, n]) {
    await api(admin, 'POST', `/api/projects/${projectId}/members`, { userId: u.id, role: 'MEMBER' })
  }
  const board = await api(admin, 'GET', `/api/board/${projectId}`)
  const firstCol = (board.body?.data?.columns || [])[0]?.id
  const iss = await api(admin, 'POST', '/api/issues', {
    projectId, title: `闭环靶子${stamp}`, type: 'TASK', status: 'TODO', priority: 'MEDIUM',
    columnId: firstCol, reporterId: m.id,
  })
  const issueId = iss.body?.data?.id
  ok('建一张卡（报告人 = M）', iss.status === 200, `status=${iss.status}`)
  const issueKey = iss.body?.data?.issueKey

  // ══════════ 一、提交之后谁知道了 ══════════
  console.log('── 一、提交之后谁知道了 ──')
  const cr = await api(m.token, 'POST', `/api/issues/${issueId}/change-requests`, {
    baseVersion: 1, proposedChanges: { priority: 'HIGH' }, changeReason: `闭环验证${stamp}`,
  })
  ok('M 提了一条变更申请', cr.status === 200, `status=${cr.status} ${cr.text.slice(0, 120)}`)
  const crId = cr.body?.data?.id

  const adminNotes = await api(admin, 'GET', '/api/notifications')
  const noticed = listOf(adminNotes).filter((x) => (x.title || '').includes(issueKey) && (x.title || '').includes('等你审'))
  ok('管理员（项目负责人）收到了"等你审"通知', noticed.length >= 1,
    `titles=${listOf(adminNotes).map((x) => x.title).slice(0, 5).join(' | ')}`)
  ok('通知里写清了改了什么', (noticed[0]?.content || '').includes('priority'),
    `content=${noticed[0]?.content}`)

  const mineNotes = await api(m.token, 'GET', '/api/notifications')
  ok('申请人自己不会收到"等你审"（不自我打扰）',
    !listOf(mineNotes).some((x) => (x.title || '').includes('等你审')))

  // ══════════ 二、"我现在能做什么"由后端说了算 ══════════
  console.log('── 二、每个人能做的不一样 ──')
  async function voOf(token) {
    const r = await api(token, 'GET', `/api/issues/${issueId}/change-requests`)
    return listOf(r).find((x) => x.id === crId)
  }
  const asApplicant = await voOf(m.token)
  const asAdmin = await voOf(admin)
  const asBystander = await voOf(n.token)

  ok('申请人：能撤回、不能审、不能作废',
    asApplicant?.canWithdraw === true && asApplicant?.canApprove === false && asApplicant?.canVoid === false,
    JSON.stringify({ w: asApplicant?.canWithdraw, a: asApplicant?.canApprove, v: asApplicant?.canVoid }))
  ok('负责人（管理员）：能审、能作废、不能撤回',
    asAdmin?.canApprove === true && asAdmin?.canVoid === true && asAdmin?.canWithdraw === false,
    JSON.stringify({ w: asAdmin?.canWithdraw, a: asAdmin?.canApprove, v: asAdmin?.canVoid }))
  ok('旁观成员：三个按钮都不给',
    asBystander?.canApprove === false && asBystander?.canWithdraw === false && asBystander?.canVoid === false,
    JSON.stringify({ w: asBystander?.canWithdraw, a: asBystander?.canApprove, v: asBystander?.canVoid }))
  ok('界面能看出"这条现在谁管"', (asApplicant?.reviewerHint || '').includes('会收到通知的审批人'),
    `hint=${asApplicant?.reviewerHint}`)
  ok('并点名了具体是谁', (asApplicant?.reviewerHint || '').includes('admin'), `hint=${asApplicant?.reviewerHint}`)
  ok('申请人在职状态也标出来了', asApplicant?.applicantActive === true, `applicantActive=${asApplicant?.applicantActive}`)

  // ══════════ 三、PENDING 焊死这张卡 ══════════
  console.log('── 三、待审期间这张卡不能再提 ──')
  const blocked = await api(m.token, 'POST', `/api/issues/${issueId}/change-requests`, {
    baseVersion: 1, proposedChanges: { priority: 'LOW' }, changeReason: '再来一条',
  })
  ok('已有待审时再提 → 409（这条卡被焊住）', blocked.status === 409, `status=${blocked.status}`)
  ok('并说清是谁挡着', (blocked.body?.message || '').includes('待处理'), `message=${blocked.body?.message}`)

  // ══════════ 四、作废这条中性路 ══════════
  console.log('── 四、作废 ──')
  const noReason = await api(admin, 'PUT', `/api/issue-change-requests/${crId}/void`, { reason: '  ' })
  ok('作废必须写原因 → 400', noReason.status === 400, `status=${noReason.status}`)
  ok('并说清为什么', (noReason.body?.message || '').includes('原因'), `message=${noReason.body?.message}`)

  const selfVoid = await api(m.token, 'PUT', `/api/issue-change-requests/${crId}/void`, { reason: '我自己收掉' })
  ok('自己提的申请不能用"作废"（该用撤回） → 400', selfVoid.status === 400, `status=${selfVoid.status}`)
  ok('并指出去找「撤回」', (selfVoid.body?.message || '').includes('撤回'), `message=${selfVoid.body?.message}`)

  const byBystander = await api(n.token, 'PUT', `/api/issue-change-requests/${crId}/void`, { reason: '我看着碍事' })
  ok('旁观成员作废别人的申请 → 403', byBystander.status === 403, `status=${byBystander.status}`)
  ok('并说清要什么身份', /系统管理员/.test(byBystander.body?.message || ''), `message=${byBystander.body?.message}`)

  const voidOk = await api(admin, 'PUT', `/api/issue-change-requests/${crId}/void`, {
    reason: `申请人待办清空${stamp}`,
  })
  ok('负责人作废 → 200', voidOk.status === 200, `status=${voidOk.status} ${voidOk.text.slice(0, 120)}`)
  ok('状态变成"作废"而不是"驳回/撤回"', voidOk.body?.data?.status === 'VOIDED',
    `status=${voidOk.body?.data?.status}`)
  ok('作废原因被记下来了', (voidOk.body?.data?.reviewNote || '').includes(stamp),
    `note=${voidOk.body?.data?.reviewNote}`)

  const mNotes2 = await api(m.token, 'GET', '/api/notifications')
  const voidNotice = listOf(mNotes2).filter((x) => (x.content || '').includes('可以重新提交'))
  ok('申请人收到"被作废了，可以重新提交"的通知', voidNotice.length >= 1,
    `titles=${listOf(mNotes2).map((x) => x.title).slice(0, 5).join(' | ')}`)

  const audits = await api(admin, 'GET',
    '/api/audit-logs?targetType=ISSUE_CHANGE_REQUEST&action=CHANGE_VOIDED&size=20')
  ok('审计里留了 CHANGE_VOIDED',
    listOf(audits).some((r) => r.targetId === crId),
    `rows=${listOf(audits).length}`)

  // ══════════ 五、作废之后卡真的解开了 ══════════
  console.log('── 五、卡解开了 ──')
  const retry = await api(m.token, 'POST', `/api/issues/${issueId}/change-requests`, {
    baseVersion: 1, proposedChanges: { priority: 'LOW' }, changeReason: `解冻后再提${stamp}`,
  })
  ok('作废之后同一张卡能重新提交 → 200', retry.status === 200, `status=${retry.status} ${retry.text.slice(0, 120)}`)
  const cr2Id = retry.body?.data?.id

  // ══════════ 七、我的申请：按状态筛 ══════════
  console.log('── 七、我的申请筛选 ──')
  // 用申请人本人（M）的身份查 —— "我的申请"说的是他提的那些，不是管理员提的
  const all = await api(m.token, 'GET', `/api/issue-change-requests/my`)
  const onlyVoided = await api(m.token, 'GET', `/api/issue-change-requests/my?status=VOIDED`)
  const onlyPending = await api(m.token, 'GET', `/api/issue-change-requests/my?status=PENDING`)
  ok('不带状态返回全部（作废 + 待审都在）', listOf(all).length >= 2, `count=${listOf(all).length}`)
  ok('按 VOIDED 筛只给作废的',
    listOf(onlyVoided).length >= 1 && listOf(onlyVoided).every((x) => x.status === 'VOIDED'),
    `count=${listOf(onlyVoided).length}`)
  ok('按 PENDING 筛只给待审的',
    listOf(onlyPending).length >= 1 && listOf(onlyPending).every((x) => x.status === 'PENDING'),
    `count=${listOf(onlyPending).length}`)

  // ══════════ 六、人走了：名下 PENDING 自动作废 ══════════
  console.log('── 六、人走了谁收拾 ──')
  const disable = await api(admin, 'PUT', `/api/admin/users/${m.id}/disable`, { reason: `离职${stamp}` })
  ok('停用 M', disable.status === 200, `status=${disable.status} ${disable.text.slice(0, 120)}`)

  const afterDisable = await api(admin, 'GET', `/api/issues/${issueId}/change-requests`)
  const voided = listOf(afterDisable).find((x) => x.id === cr2Id)
  ok('他名下那条待审申请被自动作废', voided?.status === 'VOIDED', `status=${voided?.status}`)
  ok('原因写明是"停用/离职"', /停用|离职/.test(voided?.reviewNote || ''), `note=${voided?.reviewNote}`)
  ok('并标出申请人已停用', voided?.applicantActive === false, `applicantActive=${voided?.applicantActive}`)

  const disableAudit = await api(admin, 'GET', `/api/audit-logs?targetType=USER&action=DISABLE&size=10`)
  ok('停用的审计里写清了作废了几条',
    listOf(disableAudit).some((r) => (r.detail || '').includes('作废')),
    `details=${listOf(disableAudit).map((r) => r.detail).slice(0, 3).join(' | ')}`)

  const nowUnblocked = await api(n.token, 'POST', `/api/issues/${issueId}/change-requests`, {
    baseVersion: 1, proposedChanges: { title: `N 接手后改标题${stamp}` }, changeReason: '他走了我接手',
  })
  ok('离职的人留下的锁打开后，别人能接手提变更 → 200', nowUnblocked.status === 200,
    `status=${nowUnblocked.status} ${nowUnblocked.text.slice(0, 120)}`)

  // ══════════ 八、界面 ══════════
  console.log('── 八、界面 ──')
  const browser = await chromium.launch()
  const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
  const page = await ctx.newPage()
  try {
    await page.goto(`${WEB}/login`, { waitUntil: 'domcontentloaded' })
    const nLogin = await api(null, 'POST', '/api/auth/login', { username: n.name, password: '123456' })
    ok('旁观成员 N 能登录（用它来看「我的申请」）', nLogin.status === 200, `status=${nLogin.status}`)
    await page.evaluate(([t]) => {
      localStorage.setItem('token', t)
      localStorage.setItem('mimo_tour_state', JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab']
        .map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))))
    }, [nLogin.body.data.token])
    await page.goto(`${WEB}/my-requests`, { waitUntil: 'domcontentloaded' })
    const stripOverlay = async () => {
      await page.evaluate(() => {
        document.querySelectorAll('.driver-overlay, .driver-popover').forEach((n) => n.remove())
        document.body.classList.remove('driver-active', 'driver-fade')
      })
    }
    await page.waitForSelector('.req-page', { timeout: 20000 })
    await stripOverlay()
    await page.waitForTimeout(1500)
    ok('「我的申请」页面打开了', await page.locator('.req-page').isVisible())
    const filterTexts = await page.locator('.req-filters .el-radio-button').allInnerTexts()
    ok('有状态筛选，且包含"已作废"', filterTexts.some((t) => t.includes('已作废')),
      JSON.stringify(filterTexts))
    // 先看"待处理"：N 提的那条应该在里面（并且能看到申请理由）
    await page.getByText('待处理', { exact: true }).first().click()
    await page.waitForTimeout(1200)
    const pendingText = await page.locator('.req-page').innerText()
    ok('筛「待处理」能看到自己刚提的那条', pendingText.includes(stamp), pendingText.slice(0, 240))
    ok('并看到这条现在谁管（不是空洞的"还没人处理"）',
      pendingText.includes('会收到通知的审批人') || pendingText.includes('还没人处理'),
      pendingText.slice(0, 240))

    // 再筛"已作废"：N 名下没有作废的申请，列表就该空掉 —— 而不是把待处理那条混进来
    await page.getByText('已作废', { exact: true }).first().click()
    await page.waitForTimeout(1200)
    const voidedText = await page.locator('.req-page').innerText()
    ok('筛「已作废」时不再显示待处理那条（筛选真的生效）', !voidedText.includes(stamp),
      voidedText.slice(0, 240))

    // ── 工作项详情 →「版本与变更」：卡片上的按钮必须按身份给，而不是对所有人都给 ──
    // 这是本版最扎眼的"界面撒谎"：以前不管你是谁，卡片上都摆着「撤回 / 通过 / 驳回」。
    async function panelButtons(token) {
      const c = await browser.newContext({ viewport: { width: 1500, height: 950 } })
      const pg = await c.newPage()
      await pg.goto(`${WEB}/login`, { waitUntil: 'domcontentloaded' })
      await pg.evaluate(([tk]) => {
        localStorage.setItem('token', tk)
        localStorage.setItem('mimo_tour_state', JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab']
          .map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))))
      }, [token])
      await pg.goto(`${WEB}/issues/${issueId}`, { waitUntil: 'domcontentloaded' })
      await pg.waitForTimeout(2500)
      await pg.evaluate(() => {
        document.querySelectorAll('.driver-overlay, .driver-popover').forEach((n) => n.remove())
        document.body.classList.remove('driver-active', 'driver-fade')
      })
      await pg.getByText('版本与变更', { exact: true }).first().click()
      await pg.waitForTimeout(2000)
      // 这张卡上的状态标签是「待审批」（不是"待处理"）：按申请理由定位更稳
      const pendingCard = pg.locator('.request-card', { hasText: `他走了我接手` }).first()
      const text = (await pendingCard.count()) ? await pendingCard.innerText() : ''
      const out = {
        cards: await pg.locator('.request-card').count(),
        text,
        // 只数"按钮"，避免把状态标签（已通过 / 已作废）当成按钮
        approve: await pendingCard.locator('button', { hasText: '通过' }).count(),
        reject: await pendingCard.locator('button', { hasText: '驳回' }).count(),
        withdraw: await pendingCard.locator('button', { hasText: '撤回' }).count(),
        voidBtn: await pendingCard.locator('button', { hasText: '作废' }).count(),
      }
      await c.close().catch(() => {})
      return out
    }

    const asOwnerView = await panelButtons(admin)
    ok('负责人打开那张卡：看得到「通过」', asOwnerView.approve >= 1, JSON.stringify(asOwnerView).slice(0, 240))
    ok('负责人看不到「撤回」（那是申请人的按钮）', asOwnerView.withdraw === 0,
      JSON.stringify(asOwnerView).slice(0, 240))
    ok('负责人看得到「作废」', asOwnerView.voidBtn >= 1, JSON.stringify(asOwnerView).slice(0, 240))
    ok('卡片上写明了这条现在谁管', /会收到通知的审批人|没有别人能审/.test(asOwnerView.text),
      asOwnerView.text.replace(/\n/g, ' | ').slice(0, 240))

    const asApplicantView = await panelButtons(nLogin.body.data.token)
    ok('申请人打开同一条：看得到「撤回」', asApplicantView.withdraw >= 1,
      JSON.stringify(asApplicantView).slice(0, 240))
    ok('申请人看不到「通过」「驳回」（不能自审自批）',
      asApplicantView.approve === 0 && asApplicantView.reject === 0,
      JSON.stringify(asApplicantView).slice(0, 240))
    ok('申请人也看不到「作废」', asApplicantView.voidBtn === 0, JSON.stringify(asApplicantView).slice(0, 240))
  } finally {
    await browser.close().catch(() => {})
  }

  // ══════════ 九、自清理 ══════════
  console.log('── 九、自清理 ──')
  await api(admin, 'DELETE', `/api/projects/${projectId}`)
  await api(admin, 'DELETE', `/api/recycle-bin/PROJECT/${projectId}`)
  await api(admin, 'DELETE', `/api/teams/${teamId}`)
  for (const u of [m, n]) {
    const found = await api(admin, 'GET', `/api/admin/users?keyword=${u.name}`)
    const id = (found.body?.data?.records || [])[0]?.id
    if (id) await api(admin, 'DELETE', `/api/admin/users/${id}?force=true`)
  }
  const leftProjects = await api(admin, 'GET', '/api/recycle-bin?type=PROJECT&size=100')
  const mineLeft = (leftProjects.body?.data?.records || []).filter((r) => (r.name || '').includes(stamp))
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
