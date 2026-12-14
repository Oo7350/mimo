/**
 * v2.22.36 探针：迭代删除 + 「我的申请」
 *
 * 两件事都是"能开始、收不了场"的断点：
 *   1. `sprints` 只有建/改/开始/完成，**没有删除** —— 建错了的迭代只能一直挂着；
 *   2. 变更申请提完之后**没有任何"我提交的"入口**（只有单张工作项的「版本与变更」页签），
 *      审批申请的「我的申请」页签又藏在管理员的「审批管理」里，普通成员菜单上看不见。
 *
 * 用法：node e2e/sprint-delete-my-requests.mjs http://localhost:8080 http://localhost:5173
 */
import { createRequire } from "node:module"

const PLAYWRIGHT = process.env.PLAYWRIGHT_MODULE || "playwright"
const require_ = createRequire(import.meta.url)
const { chromium } = require_(PLAYWRIGHT)

// run-all 只传一个参数（BASE）；后端地址走 MIMO_API（和别的探针同一套约定）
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
  try { json = text ? JSON.parse(text) : null } catch { /* 非 JSON 就不是契约的一部分 */ }
  return { status: res.status, body: json, text }
}

async function login(username) {
  const r = await api(null, 'POST', '/api/auth/login', { username, password: '123456' })
  if (r.status !== 200 || !r.body?.data?.token) {
    throw new Error(`登录失败 ${username}: ${r.status} ${r.text.slice(0, 120)}`)
  }
  return r.body.data.token
}

async function loginWithId(username) {
  const r = await api(null, 'POST', '/api/auth/login', { username, password: '123456' })
  if (r.status !== 200 || !r.body?.data?.token) {
    throw new Error(`登录失败 ${username}: ${r.status} ${r.text.slice(0, 120)}`)
  }
  return { token: r.body.data.token, id: r.body.data.userInfo?.id }
}

async function main() {
  console.log('\n=== 迭代删除 + 我的申请（v2.22.36）===\n')

  const admin = await login('admin')

  // 普通成员必须是"这个团队的人"，否则连项目都进不去（那是正确行为，不是这里的考点）
  const memberName = `zzmr${stamp}`
  const reg = await api(null, 'POST', '/api/auth/register', {
    username: memberName, password: '123456', email: `${memberName}@mimo.dev`,
  })
  ok('注册临时成员账号', reg.status === 200, `status=${reg.status} ${reg.text.slice(0, 100)}`)
  const memberLogin = await loginWithId(memberName)
  const lisi = memberLogin.token
  const memberId = memberLogin.id

  // ── 准备：临时团队 + 项目（结束自己删） ──
  const team = await api(admin, 'POST', '/api/teams', { name: `zzsd${stamp}团队`, description: '探针自建' })
  ok('建临时团队', team.status === 200, `status=${team.status}`)
  const teamId = team.body?.data?.id

  const proj = await api(admin, 'POST', '/api/projects', {
    name: `zzsd${stamp}项目`, key: `ZS${stamp.slice(-4)}`, teamId, template: 'SCRUM',
  })
  ok('建临时项目', proj.status === 200, `status=${proj.status} ${proj.text.slice(0, 100)}`)
  const projectId = proj.body?.data?.id

  // ══════════════ 一、迭代删除 ══════════════
  console.log('\n-- 迭代删除 --')

  const sp = await api(admin, 'POST', '/api/sprints', {
    projectId,
    name: `zzsd${stamp}迭代`,
    goal: '探针：删除测试',
    startDate: '2026-12-10',
    endDate: '2026-12-24',
  })
  ok('建迭代', sp.status === 200, `status=${sp.status} ${sp.text.slice(0, 100)}`)
  const sprintId = sp.body?.data?.id

  // 1a 进行中的迭代不能删（先启动）
  const started = await api(admin, 'PUT', `/api/sprints/${sprintId}/start`)
  ok('启动迭代', started.status === 200, `status=${started.status}`)

  const delActive = await api(admin, 'DELETE', `/api/sprints/${sprintId}`)
  ok('1a 进行中的迭代删除被 409 挡住', delActive.status === 409, `status=${delActive.status}`)
  ok('1b 并且告诉他先「完成」', /完成/.test(delActive.body?.message || ''), delActive.body?.message)

  const stillThere = await api(admin, 'GET', `/api/sprints/${sprintId}`)
  ok('1c 拒绝时迭代还在（一行没动）', stillThere.status === 200, `status=${stillThere.status}`)

  // 完成它 → 变成一个干净的、可删的迭代
  const done = await api(admin, 'PUT', `/api/sprints/${sprintId}/complete`)
  ok('完成迭代（完成之后才允许删）', done.status === 200, `status=${done.status}`)

  // 1d 里面还有工作项时，默认拒绝并说出真实数量
  const issue = await api(admin, 'POST', '/api/issues', {
    projectId,
    title: `zzsd${stamp} 挂进迭代的任务`,
    type: 'TASK',
    status: 'TODO',
    priority: 'MEDIUM',
    sprintId,
  })
  ok('建一张挂在这个迭代里的工作项', issue.status === 200, `status=${issue.status} ${issue.text.slice(0, 120)}`)
  const issueId = issue.body?.data?.id

  const delBusy = await api(admin, 'DELETE', `/api/sprints/${sprintId}`)
  ok('1d 有工作项时删除被 409 挡住', delBusy.status === 409, `status=${delBusy.status}`)
  ok('1e 拒绝文案里有真实数量「1 个工作项」', /1 个工作项/.test(delBusy.body?.message || ''), delBusy.body?.message)

  const sprintAfterReject = await api(admin, 'GET', `/api/sprints/${sprintId}`)
  const issueAfterReject = await api(admin, 'GET', `/api/issues/${issueId}`)
  ok('1f 拒绝时迭代还在', sprintAfterReject.status === 200, `status=${sprintAfterReject.status}`)
  ok('1g 拒绝时工作项还挂在迭代里（数据没动）',
    issueAfterReject.body?.data?.sprintId === sprintId,
    `sprintId=${issueAfterReject.body?.data?.sprintId}`)

  // 1h 强制删除：工作项退回 Backlog，并回报条数
  const delForce = await api(admin, 'DELETE', `/api/sprints/${sprintId}?force=true`)
  ok('1h 强制删除成功', delForce.status === 200, `status=${delForce.status} ${delForce.text.slice(0, 120)}`)
  ok('1i 回报「退回 Backlog 1 个」', delForce.body?.data?.detachedIssueCount === 1,
    `detached=${delForce.body?.data?.detachedIssueCount}`)

  const gone = await api(admin, 'GET', `/api/sprints/${sprintId}`)
  ok('1j 迭代真的没了（404）', gone.status === 404, `status=${gone.status}`)

  const issueBacklog = await api(admin, 'GET', `/api/issues/${issueId}`)
  ok('1k 那张工作项还在，只是退回 Backlog',
    issueBacklog.status === 200 && issueBacklog.body?.data?.sprintId == null,
    `status=${issueBacklog.status} sprintId=${issueBacklog.body?.data?.sprintId}`)

  const listAfter = await api(admin, 'GET', `/api/sprints/project/${projectId}`)
  const names = (listAfter.body?.data || []).map(s => s.name)
  ok('1l 迭代列表里不再出现它', !names.includes(`zzsd${stamp}迭代`), `列表=${JSON.stringify(names)}`)

  // 1m 权限：普通成员删不动
  const invite = await api(admin, 'POST', '/api/teams/invite', { teamId, userId: memberId })
  ok('把临时成员邀请进团队（同时会进项目成员）', invite.status === 200,
    `status=${invite.status} ${invite.text.slice(0, 120)}`)
  const sp2 = await api(admin, 'POST', '/api/sprints', {
    projectId, name: `zzsd${stamp}迭代2`, startDate: '2026-12-10', endDate: '2026-12-24',
  })
  const sprint2Id = sp2.body?.data?.id
  const delByMember = await api(lisi, 'DELETE', `/api/sprints/${sprint2Id}`)
  ok('1m 普通成员不能删迭代（403）', delByMember.status === 403, `status=${delByMember.status}`)

  // ══════════════ 二、我的申请 ══════════════
  console.log('\n-- 我的申请 --')

  // 2a 变更申请：普通成员改别人负责的工作项 → 提交 → 出现在「我的申请」里
  const own = await api(admin, 'POST', '/api/issues', {
    projectId, title: `zzsd${stamp} 被申请变更的任务`, type: 'TASK', status: 'TODO', priority: 'MEDIUM',
  })
  const ownId = own.body?.data?.id

  const versions = await api(lisi, 'GET', `/api/issues/${ownId}/versions`)
  ok('2a 能读到工作项版本（提交申请要先有基线）', versions.status === 200, `status=${versions.status}`)

  const submitChange = await api(lisi, 'POST', `/api/issues/${ownId}/change-requests`, {
    baseVersion: 1,
    proposedChanges: { title: `zzsd${stamp} 改后的标题` },
    changeReason: '探针：我的申请列表要能看到这一条',
  })
  ok('2b 提交变更申请', submitChange.status === 200, `status=${submitChange.status} ${submitChange.text.slice(0, 140)}`)
  const changeId = submitChange.body?.data?.id

  const mine = await api(lisi, 'GET', '/api/issue-change-requests/my')
  ok('2c GET /issue-change-requests/my 可用', mine.status === 200, `status=${mine.status}`)
  // v2.22.46：/my 改成**分页对象**（records / total / current / size / pages）——以前是裸数组，
  // 参数收下就丢、一页永远等于全部（BUG-250）。这里按新契约读，不是"改断言让 bug 过"。
  const mineRows = mine.body?.data?.records || []
  const mineRow = mineRows.find(r => r.id === changeId)
  ok('2d 列表里能看到刚提交的那一条', !!mineRow, `条数=${mineRows.length}`)
  ok('2e 带着工作项标识与标题', !!mineRow?.issueKey && !!mineRow?.issueTitle,
    `key=${mineRow?.issueKey} title=${mineRow?.issueTitle}`)
  ok('2f 带着项目名（跨项目列表要能分辨）', !!mineRow?.projectName, `projectName=${mineRow?.projectName}`)
  ok('2g 状态是待处理', mineRow?.status === 'PENDING', `status=${mineRow?.status}`)
  ok('2h 带着申请理由', /探针/.test(mineRow?.changeReason || ''), mineRow?.changeReason)

  const mineAdmin = await api(admin, 'GET', '/api/issue-change-requests/my')
  ok('2i 别人的申请不会混进我的列表',
    !(mineAdmin.body?.data?.records || []).some(r => r.id === changeId),
    `admin 条数=${(mineAdmin.body?.data?.records || []).length}`)

  // 2j 撤回
  const withdraw = await api(lisi, 'PUT', `/api/issue-change-requests/${changeId}/withdraw`)
  ok('2j 撤回变更申请', withdraw.status === 200, `status=${withdraw.status} ${withdraw.text.slice(0, 120)}`)
  const mineAfter = await api(lisi, 'GET', '/api/issue-change-requests/my')
  const withdrawn = (mineAfter.body?.data?.records || []).find(r => r.id === changeId)
  ok('2k 撤回后状态变 WITHDRAWN（不是消失）', withdrawn?.status === 'WITHDRAWN', `status=${withdrawn?.status}`)

  // 2l 审批申请我的列表（这条早就存在，但菜单里够不着 —— 这里守住接口本身）
  const myApprovals = await api(lisi, 'GET', '/api/approvals/my')
  ok('2l GET /approvals/my 可用', myApprovals.status === 200, `status=${myApprovals.status}`)

  // ══════════════ 三、界面 ══════════════
  console.log('\n-- 界面（真实浏览器）--')
  const browser = await chromium.launch()
  const page = await browser.newPage({ viewport: { width: 1440, height: 900 } })
  try {
    await page.goto(`${WEB}/login`, { waitUntil: 'domcontentloaded' })
    await page.evaluate(() => {
      const d = { status: 'done', v: 2, at: new Date().toISOString() }
      localStorage.setItem('mimo_tour_state', JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))))
    })
    await page.getByPlaceholder('请输入用户名').fill(memberName)
    await page.getByPlaceholder('请输入密码').fill('123456')
    await page.getByRole('button', { name: /登\s*录/ }).click()
    await page.waitForFunction(() => !!localStorage.getItem('token'), null, { timeout: 20000 })
    await page.waitForFunction(() => !location.pathname.startsWith('/login'), null, { timeout: 20000 })

    // 3a 侧边栏入口：普通成员也看得见（侧边栏用的是 el-menu-item）
    const menuItem = page.locator('.mimo-sidebar .el-menu-item:has-text("我的申请")').first()
    // count() 不会等：登录刚跳转完侧边栏可能还没渲染，先等可见再数（等不到就是真的没有）
    await menuItem.waitFor({ state: 'visible', timeout: 15000 }).catch(() => {})
    ok('3a 侧边栏有「我的申请」入口（普通成员可见）', (await menuItem.count()) > 0)

    // 3a2 光有入口不算数：点下去真的要能到这一页
    await menuItem.click()
    await page.waitForFunction(() => location.pathname.includes('/my-requests'), null, { timeout: 15000 })
      .catch(() => {})
    ok('3a2 点菜单能进到「我的申请」页', page.url().includes('/my-requests'), page.url())

    // 3b 直接访问页面
    await page.goto(`${WEB}/my-requests`, { waitUntil: 'domcontentloaded' })
    await page.waitForSelector('.req-page', { timeout: 20000 })
    ok('3b 页面能打开', await page.locator('.req-page').isVisible())
    ok('3c 标题是「我的申请」', (await page.locator('.req-page h2').innerText()).includes('我的申请'))

    const tabs = page.locator('.req-tabs .el-tabs__item')
    ok('3d 两个页签都在（变更申请 / 审批申请）',
      (await tabs.count()) >= 2 &&
      (await tabs.nth(0).innerText()).includes('变更申请') &&
      (await tabs.nth(1).innerText()).includes('审批申请'),
      `count=${await tabs.count()}`)

    // 3e 变更申请页签里能看到刚才那条（撤回后仍在，状态已撤回）
    // 先等行渲染出来再读文本：`.req-page` 出现不等于数据到了（异步拉列表 + 骨架屏），
    // 直接读 innerText 会在"表格还是空的"那一刻拿到标题和提示语 —— 这不是产品问题，是探针没同步。
    await page
      .waitForSelector('.req-page .el-table__row', { timeout: 15000 })
      .catch(() => {})
    const tableText = await page.locator('.req-page').innerText()
    ok('3e 列表里能看到自己提交过的记录', tableText.includes(`zzsd${stamp}`) || tableText.includes('被申请变更'),
      tableText.slice(0, 120).replace(/\n/g, ' '))
    ok('3f 已撤回的显示「已撤回」', tableText.includes('已撤回'))

    // 3g 审批申请页签能切换
    await tabs.nth(1).click()
    await page.waitForTimeout(600)
    const apprText = await page.locator('.req-page').innerText()
    ok('3g 切到「审批申请」页签有内容或明确的空状态',
      /审批|申请|还没有/.test(apprText), apprText.slice(0, 100).replace(/\n/g, ' '))
  } finally {
    await page.close()
    await browser.close()
  }

  // ══════════════ 四、自清理 ══════════════
  console.log('\n-- 自清理 --')
  if (issueId) await api(admin, 'DELETE', `/api/issues/${issueId}`)
  if (ownId) await api(admin, 'DELETE', `/api/issues/${ownId}`)
  if (sprint2Id) await api(admin, 'DELETE', `/api/sprints/${sprint2Id}?force=true`)
  const delProj = await api(admin, 'DELETE', `/api/projects/${projectId}`)
  ok('清掉临时项目', delProj.status === 200, `status=${delProj.status}`)
  const delTeam = await api(admin, 'DELETE', `/api/teams/${teamId}`)
  ok('清掉临时团队', delTeam.status === 200, `status=${delTeam.status}`)

  console.log(`\n结果：${pass} 通过 / ${fail} 失败（共 ${pass + fail} 条）`)
  if (fail > 0) {
    console.log('失败项：')
    failures.forEach(f => console.log('  - ' + f))
    process.exit(1)
  }
}

main().catch(e => {
  console.error('探针自己崩了：', e)
  process.exit(1)
})
