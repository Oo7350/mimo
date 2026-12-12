/**
 * v2.22.42 探针：保留期策略与到期清理 —— "到期会不会有人替我删东西"。
 *
 * v2.22.41 的回收站只在界面上写「还剩 N 天 · 不自动清理」，因为**确实没有清理**。
 * 这一轮把它做成真的，于是这套探针要守住"自动删数据"必须先有的三件事：
 *   1. **默认不删**：开关默认关，关着时策略接口如实说 `autoPurgeEnabled=false`、不给"下次执行时间"；
 *      界面上也必须写"未开启 · 数据不会自己消失" —— 一边关着一边说"到期自动清理"就是界面在撒谎。
 *   2. **删之前能看清**：`purge-plan` 返回真实清单（哪一条、过期几天、提醒过没有），
 *      `run-purge?dryRun=true` 只算不删 —— 预览完再去回收站里看，东西还在。
 *   3. **真删了能追账**：`purge-ledger` 里一条墓碑一行，写清"提醒过没有 / 什么时候删的 /
 *      谁（自动还是手动）/ 连带删了多少行"；同一条不会被清第二次。
 *
 * 时间怎么压缩：保留期 30 天，探针不可能等 30 天。所以手动清理接口支持
 * `olderThanDays`（**只给系统管理员**），传 0 就等于"把保留期按 0 天算"。
 * 这不是作弊：它走的是同一段代码（同一张台账、同一套跳过规则），只是把判据挪到"现在就到期"。
 *
 * 用法：node e2e/recycle-retention.mjs http://localhost:5173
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

const day = (n) => new Date(Date.now() + n * 86400000).toISOString().slice(0, 10)

async function main() {
  console.log('\n=== 保留期策略：到期会不会有人替我删东西（v2.22.42）===\n')

  const admin = await adminToken()

  // ── 造一套自己的数据，然后把它删进回收站（后面要拿它当清理靶子）
  const team = await api(admin, 'POST', '/api/teams', { name: `zzrt${stamp}`, description: '保留期探针' })
  ok('建临时团队', team.status === 200, `status=${team.status} ${team.text.slice(0, 100)}`)
  const teamId = team.body?.data?.id

  const proj = await api(admin, 'POST', '/api/projects', {
    name: `zzrt项目${stamp}`, key: `RT${stamp.slice(-4)}`, teamId, template: 'SCRUM',
  })
  ok('建 SCRUM 项目', proj.status === 200, `status=${proj.status} ${proj.text.slice(0, 100)}`)
  const projectId = proj.body?.data?.id

  const board = await api(admin, 'GET', `/api/board/${projectId}`)
  const firstCol = (board.body?.data?.columns || [])[0]?.id
  const sprint = await api(admin, 'POST', '/api/sprints', {
    projectId, name: `zzrt迭代${stamp}`, goal: '保留期探针', startDate: day(-3), endDate: day(4),
  })
  const sprintId = sprint.body?.data?.id
  ok('迭代建好了', sprint.status === 200, `status=${sprint.status}`)

  async function makeIssue(title) {
    const r = await api(admin, 'POST', '/api/issues', {
      projectId, title, type: 'TASK', status: 'TODO', priority: 'MEDIUM',
      columnId: firstCol, sprintId,
    })
    if (r.status !== 200) throw new Error(`建卡失败 ${title}: ${r.status} ${r.text.slice(0, 120)}`)
    return r.body.data.id
  }
  await makeIssue(`zzrt卡A${stamp}`)
  await makeIssue(`zzrt卡B${stamp}`)
  ok('两张卡都建好了', true)

  ok('把项目删进回收站（当靶子）', (await api(admin, 'DELETE', `/api/projects/${projectId}`)).status === 200)

  // ══════════ 一、策略如实：现在到底开没开 ══════════
  console.log('── 一、策略如实 ──')
  const policy = await api(admin, 'GET', '/api/recycle-bin/purge-policy')
  ok('管理员能读到策略', policy.status === 200, `status=${policy.status} ${policy.text.slice(0, 100)}`)
  // 开发环境默认关：升级之后自己开始删数据不是特性
  ok('默认没开自动清理', policy.body?.data?.autoPurgeEnabled === false,
    `autoPurgeEnabled=${policy.body?.data?.autoPurgeEnabled}`)
  ok('保留期 30 天（和回收站里"还剩几天"是同一个数）', policy.body?.data?.retentionDays === 30,
    `retentionDays=${policy.body?.data?.retentionDays}`)
  ok('没开的时候不给"下次执行时间"', policy.body?.data?.nextRunAt == null,
    `nextRunAt=${policy.body?.data?.nextRunAt}`)
  ok('提前 3 天提醒', policy.body?.data?.noticeDays === 3, `noticeDays=${policy.body?.data?.noticeDays}`)
  ok('过期条数是个真数字（不做假）', typeof policy.body?.data?.overdueCount === 'number',
    `overdueCount=${policy.body?.data?.overdueCount}`)

  // ══════════ 二、计划：删之前先看得见 ══════════
  console.log('── 二、清理计划 ──')
  const planDefault = await api(admin, 'GET', '/api/recycle-bin/purge-plan')
  ok('默认保留期下的计划里没有我刚删的那条（它是新的）',
    !(planDefault.body?.data || []).some((i) => i.id === projectId),
    `plan=${(planDefault.body?.data || []).length}`)

  const planZero = await api(admin, 'GET', '/api/recycle-bin/purge-plan?olderThanDays=0')
  const mine = (planZero.body?.data || []).find((i) => i.id === projectId)
  ok('把保留期按 0 天算，它就出现在计划里', !!mine, `plan=${(planZero.body?.data || []).length}`)
  ok('计划里写明它是项目、名字对得上', mine?.type === 'PROJECT' && mine?.name === `zzrt项目${stamp}`,
    `type=${mine?.type} name=${mine?.name}`)
  ok('写明过期了几天', mine?.overdueDays === 0, `overdueDays=${mine?.overdueDays}`)
  ok('写明还剩几天能恢复', mine?.daysLeft === 30, `daysLeft=${mine?.daysLeft}`)
  ok('写明这条还没提醒过', mine?.noticed === false, `noticed=${mine?.noticed}`)

  // ══════════ 三、预览：只算不删 ══════════
  console.log('── 三、预览（dry-run）──')
  const dry = await api(admin, 'POST', '/api/recycle-bin/run-purge?dryRun=true&olderThanDays=0')
  ok('预览返回 200', dry.status === 200, `status=${dry.status} ${dry.text.slice(0, 120)}`)
  ok('预览报出"会清几条"', (dry.body?.data?.planned ?? 0) >= 1, `planned=${dry.body?.data?.planned}`)
  ok('预览一条都没删', (dry.body?.data?.purged ?? -1) === 0, `purged=${dry.body?.data?.purged}`)
  ok('摘要里写明这是预览', (dry.body?.data?.summary || '').includes('预览'),
    `summary=${dry.body?.data?.summary}`)
  const stillThere = await api(admin, 'GET', '/api/recycle-bin?type=PROJECT&size=100')
  const stillMine = (stillThere.body?.data?.records || []).find((r) => r.id === projectId)
  ok('预览完回收站里那条还在（预览真的没删东西）', !!stillMine && stillMine.restorable === true,
    `found=${!!stillMine}`)

  // ══════════ 四、权限：谁能看策略、谁能真删 ══════════
  console.log('── 四、权限 ──')
  const outsiderName = `zzrtu${stamp}`
  const reg = await api(null, 'POST', '/api/auth/register', {
    username: outsiderName, password: '123456', email: `${outsiderName}@mimo.local`, nickname: outsiderName,
  })
  ok('注册一个普通账号', reg.status === 200, `status=${reg.status} ${reg.text.slice(0, 100)}`)
  const outsider = await api(null, 'POST', '/api/auth/login', { username: outsiderName, password: '123456' })
  const outsiderToken = outsider.body?.data?.token
  ok('他拿到了 token', !!outsiderToken)

  const policyForbidden = await api(outsiderToken, 'GET', '/api/recycle-bin/purge-policy')
  ok('普通成员看不到保留期策略 → 403', policyForbidden.status === 403,
    `status=${policyForbidden.status}`)
  ok('并说清要什么身份', /管理员/.test(policyForbidden.body?.message || ''),
    `message=${policyForbidden.body?.message}`)

  const runForbidden = await api(outsiderToken, 'POST', '/api/recycle-bin/run-purge?dryRun=true')
  ok('普通成员点"现在清理一次" → 403', runForbidden.status === 403, `status=${runForbidden.status}`)
  ok('并说清它为什么只给系统管理员', /系统管理员/.test(runForbidden.body?.message || ''),
    `message=${runForbidden.body?.message}`)

  const badSize = await api(admin, 'GET', '/api/recycle-bin?size=0')
  ok('参数越界真的被挡住（400，而不是默默按默认值跑）', badSize.status === 400,
    `status=${badSize.status} ${badSize.text.slice(0, 100)}`)

  // ══════════ 五、真跑：删了，而且删干净 ══════════
  console.log('── 五、真删一次 ──')
  const run = await api(admin, 'POST', '/api/recycle-bin/run-purge?dryRun=false&olderThanDays=0')
  ok('清理返回 200', run.status === 200, `status=${run.status} ${run.text.slice(0, 120)}`)
  ok('至少清掉一条', (run.body?.data?.purged ?? 0) >= 1, `purged=${run.body?.data?.purged}`)
  ok('摘要写的是"彻底删除"而不是含糊的"已处理"',
    (run.body?.data?.summary || '').includes('彻底删除'), `summary=${run.body?.data?.summary}`)
  const afterRun = await api(admin, 'GET', '/api/recycle-bin?type=PROJECT&size=100')
  ok('回收站里那条没了', !(afterRun.body?.data?.records || []).some((r) => r.id === projectId))
  const restoreGone = await api(admin, 'POST', `/api/recycle-bin/PROJECT/${projectId}/restore`)
  ok('想恢复也恢复不了了（404）', restoreGone.status === 404, `status=${restoreGone.status}`)
  ok('项目彻底查不到', (await api(admin, 'GET', `/api/projects/${projectId}`)).status === 404)
  ok('迭代也跟着没了', (await api(admin, 'GET', `/api/sprints/${sprintId}`)).status === 404)

  // ══════════ 六、台账：删了能追账 ══════════
  console.log('── 六、台账 ──')
  // 台账是个只增不减的历史账本（别的探针、别的删除都会往里写），所以按名字查自己那一条 ——
  // 直接抓"最近 50 条"会在库里攒了几百条之后把自己的行挤出去（第一次跑就是这么红的）
  const ledger = await api(admin, 'GET',
    `/api/recycle-bin/purge-ledger?size=50&keyword=${encodeURIComponent(`zzrt项目${stamp}`)}`)
  ok('能查台账', ledger.status === 200, `status=${ledger.status} ${ledger.text.slice(0, 120)}`)
  const row = (ledger.body?.data?.records || []).find((r) => r.targetId === projectId)
  ok('台账里有这一条', !!row, `rows=${(ledger.body?.data?.records || []).length}`)
  ok('记了什么时候真删的', !!row?.purgedAt, `purgedAt=${row?.purgedAt}`)
  ok('记了是手动还是自动', row?.triggerType === 'MANUAL', `triggerType=${row?.triggerType}`)
  ok('记了是谁点的（管理员）', row?.operatorName === 'admin', `operatorName=${row?.operatorName}`)
  ok('记了连带删掉多少工作项（2 张）', (row?.removedIssues ?? 0) === 2, `removedIssues=${row?.removedIssues}`)
  ok('记了连带删掉多少看板列', (row?.removedColumns ?? 0) >= 3, `removedColumns=${row?.removedColumns}`)
  ok('没提前通知过的会如实写"未提前通知"，不假装通知过',
    (row?.noticeReason || '').includes('未提前通知'), `noticeReason=${row?.noticeReason}`)

  const runAudits = await api(admin, 'GET', '/api/audit-logs?targetType=RECYCLE_BIN&action=PURGE_RUN&size=20')
  ok('审计里留了运行级的一条 PURGE_RUN',
    (runAudits.body?.data?.records || []).length >= 1,
    `rows=${(runAudits.body?.data?.records || []).length}`)
  ok('审计明细里写清是手动清理且删了几条',
    /MANUAL/.test(runAudits.body?.data?.records?.[0]?.detail || '')
      && /彻底删除/.test(runAudits.body?.data?.records?.[0]?.detail || ''),
    `detail=${runAudits.body?.data?.records?.[0]?.detail}`)

  // ══════════ 七、幂等：不会清第二次 ══════════
  console.log('── 七、幂等 ──')
  const again = await api(admin, 'POST', '/api/recycle-bin/run-purge?dryRun=true&olderThanDays=0')
  ok('再跑一次，计划里已经没有它了',
    !(again.body?.data?.items || []).some((i) => i.id === projectId),
    `planned=${again.body?.data?.planned}`)

  // ══════════ 八、界面：提示条按配置说话 ══════════
  console.log('── 八、界面 ──')
  const browser = await chromium.launch()
  const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
  const page = await ctx.newPage()
  try {
    await page.goto(`${WEB}/login`, { waitUntil: 'domcontentloaded' })
    await page.evaluate(([t]) => {
      localStorage.setItem('token', t)
      localStorage.setItem('mimo_tour_state', JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))))
    }, [admin])
    await page.goto(`${WEB}/admin/recycle-bin`, { waitUntil: 'domcontentloaded' })
    const stripOverlay = async () => {
      await page.evaluate(() => {
        document.querySelectorAll('.driver-overlay, .driver-popover').forEach((n) => n.remove())
        document.body.classList.remove('driver-active', 'driver-fade')
      })
    }
    await page.waitForSelector('.recycle-page', { timeout: 20000 })
    await stripOverlay()
    await page.waitForTimeout(1500)
    const alertText = await page.locator('.policy-alert').first().innerText()
    ok('页面上有保留期提示条', (await page.locator('.policy-alert').count()) >= 1)
    ok('提示条说"自动清理未开启"', alertText.includes('未开启'), `alert=${alertText.slice(0, 120)}`)
    ok('提示条说"数据不会自己消失"（关着的时候不承诺会删）',
      alertText.includes('数据不会自己消失'), `alert=${alertText.slice(0, 120)}`)
    ok('提示条带上保留期天数', /30 天/.test(alertText), `alert=${alertText.slice(0, 120)}`)
    ok('有"看清理计划"入口', alertText.includes('看清理计划'))
    // 用按钮选择器而不是 getByText：getByText 会先匹配到 <span>，被 Vite HMR 重渲染一次就
    // 变成"元素已脱离文档"→ 点到超时（第一次跑就是这么崩的）
    const planBtn = page.locator('.policy-actions button', { hasText: '看清理计划' }).first()
    await planBtn.waitFor({ state: 'visible', timeout: 15000 })
    await planBtn.click({ timeout: 15000 })
    await page.waitForSelector('.plan-dlg .el-dialog__body', { timeout: 15000 })
    const dlgText = await page.locator('.plan-dlg .el-dialog__body').first().innerText()
    ok('点开能看到清理计划的弹窗', dlgText.length > 0, `dlg=${dlgText.slice(0, 120)}`)
    ok('弹窗里说清"清掉之后就没了"', /彻底删掉|一起没/.test(dlgText), `dlg=${dlgText.slice(0, 160)}`)
  } finally {
    await browser.close().catch(() => {})
  }

  // ══════════ 九、自清理 ══════════
  console.log('── 九、自清理 ──')
  await api(admin, 'DELETE', `/api/teams/${teamId}`)
  const users = await api(admin, 'GET', `/api/admin/users?keyword=${outsiderName}`)
  const outsiderId = (users.body?.data?.records || [])[0]?.id
  if (outsiderId) await api(admin, 'DELETE', `/api/admin/users/${outsiderId}?force=true`)
  const left = await api(admin, 'GET', '/api/recycle-bin?type=PROJECT&size=100')
  const mineLeft = (left.body?.data?.records || []).filter((r) => (r.name || '').includes(stamp))
  ok('自己造的墓碑清干净了（台账里的历史行留着是故意的）', mineLeft.length === 0,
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
