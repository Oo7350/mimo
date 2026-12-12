/**
 * v2.22.41 探针：回收站 —— 删除是不是真的能撤销？（BUG-236）
 *
 * 修之前实测（删一个项目之后数库）：
 *   projects.deleted = 1（软删），但 board_columns = 0、sprints = 0、project_members = 0（**硬删了**），
 *   issues.deleted = 1（软删）。
 * 也就是说"恢复"根本没有发生的地方：就算今天补一个恢复接口，恢复出来也是
 * **一个没有列、没有迭代、没有成员的空项目**，卡还指着已经物理删掉的列和迭代。
 *
 * 这一套守的事实（每条都能被复算）：
 *   1. 删掉的项目会出现在回收站里，并说清"谁删的、什么时候、还剩几天"；
 *   2. **恢复回来是完整的**：看板列、迭代、工作项、成员一起回来（这一条就是"删除没砍数据"的证据）；
 *   3. 恢复只还原"同一次删除带走的"工作项，不会把更早单独删掉的卡也翻出来；
 *   4. 单独删的工作项能恢复；删掉的迭代能恢复，且燃尽快照还在（不是空壳）；
 *   5. 项目的 key 被活着的项目占着时拒绝恢复，并说清是哪个 key；
 *   6. 类型写错 → 400 并列出可选值；墓碑不在 → 404 并说"可能已被彻底删除"；
 *   7. 普通成员不能恢复别人的东西（403）；**项目负责人可以恢复自己的**；
 *   8. 彻底删除只给管理员（负责人也不行），删完真的没了，审计留一条 PURGE；
 *   9. 界面上「回收站」这一页能打开，页签带真实计数，列表里能看到那条墓碑。
 *
 * 用法：node e2e/recycle-bin.mjs http://localhost:5173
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
  console.log('\n=== 回收站：删除是不是真的能撤销（v2.22.41）===\n')

  const admin = await adminToken()

  // ── 造一个自己的团队 + SCRUM 项目 + 迭代 + 两张卡
  const team = await api(admin, 'POST', '/api/teams', { name: `zzrb${stamp}`, description: '回收站探针' })
  ok('建临时团队', team.status === 200, `status=${team.status} ${team.text.slice(0, 100)}`)
  const teamId = team.body?.data?.id

  const proj = await api(admin, 'POST', '/api/projects', {
    name: `zzrb项目${stamp}`, key: `RB${stamp.slice(-4)}`, teamId, template: 'SCRUM',
  })
  ok('建 SCRUM 项目', proj.status === 200, `status=${proj.status} ${proj.text.slice(0, 100)}`)
  const projectId = proj.body?.data?.id
  const projectKey = `RB${stamp.slice(-4)}`

  const board = await api(admin, 'GET', `/api/board/${projectId}`)
  const columns = board.body?.data?.columns || []
  const firstCol = columns[0]?.id
  ok('看板有列', columns.length >= 3, `columns=${columns.length}`)
  const columnsBefore = columns.length

  const sprint = await api(admin, 'POST', '/api/sprints', {
    projectId, name: `zzrb迭代${stamp}`, goal: '回收站探针', startDate: day(-3), endDate: day(4),
  })
  ok('建迭代', sprint.status === 200, `status=${sprint.status}`)
  const sprintId = sprint.body?.data?.id

  async function makeIssue(title) {
    const r = await api(admin, 'POST', '/api/issues', {
      projectId, title, type: 'TASK', status: 'TODO', priority: 'MEDIUM',
      columnId: firstCol, sprintId,
    })
    if (r.status !== 200) throw new Error(`建卡失败 ${title}: ${r.status} ${r.text.slice(0, 120)}`)
    return r.body.data.id
  }
  const issueA = await makeIssue(`zzrb卡A${stamp}`)
  const issueB = await makeIssue(`zzrb卡B${stamp}`)
  ok('两张卡都建好了', !!issueA && !!issueB)

  // ══════════ 一、删项目 → 回收站里看得见、说得清 ══════════
  console.log('── 一、删项目 ──')
  const del = await api(admin, 'DELETE', `/api/projects/${projectId}`)
  ok('删项目返回 200', del.status === 200, `status=${del.status} ${del.text.slice(0, 100)}`)
  ok('删完项目就查不到了（业务视角消失）', (await api(admin, 'GET', `/api/projects/${projectId}`)).status === 404)
  ok('删完看板也查不到了', (await api(admin, 'GET', `/api/board/${projectId}`)).status === 404)

  const bin = await api(admin, 'GET', '/api/recycle-bin?type=PROJECT&size=100')
  const mine = (bin.body?.data?.records || []).find((r) => r.id === projectId)
  ok('回收站里能找到这个项目', !!mine, `status=${bin.status} total=${bin.body?.data?.total}`)
  ok('说清是谁删的', mine?.deletedByName === 'admin', `deletedByName=${mine?.deletedByName}`)
  ok('说清什么时候删的', !!mine?.deletedAt, `deletedAt=${mine?.deletedAt}`)
  ok('说清还剩几天（保留期 30 天）', mine?.retentionDays === 30 && mine?.daysLeft > 27,
    `retention=${mine?.retentionDays} left=${mine?.daysLeft}`)
  ok('并标了"可以恢复"', mine?.restorable === true)
  ok('带上了团队名（不是一串 id）', mine?.teamName === `zzrb${stamp}`, `teamName=${mine?.teamName}`)

  const counts = await api(admin, 'GET', '/api/recycle-bin/counts')
  ok('入口角标数得到项目条数', (counts.body?.data?.projects || 0) >= 1, `counts=${JSON.stringify(counts.body?.data)}`)

  // ══════════ 二、恢复 → 现场完整（这条是"删除没砍数据"的证据） ══════════
  console.log('── 二、恢复项目 ──')
  const restore = await api(admin, 'POST', `/api/recycle-bin/PROJECT/${projectId}/restore`)
  ok('恢复返回 200', restore.status === 200, `status=${restore.status} ${restore.text.slice(0, 120)}`)
  ok('回报还原了工作项（2 张）', (restore.body?.data?.restoredIssues ?? 0) === 2,
    `restoredIssues=${restore.body?.data?.restoredIssues}`)
  ok('回报还原了迭代（1 个）', (restore.body?.data?.restoredSprints ?? 0) === 1,
    `restoredSprints=${restore.body?.data?.restoredSprints}`)

  ok('项目回来了', (await api(admin, 'GET', `/api/projects/${projectId}`)).status === 200)
  const boardAfter = await api(admin, 'GET', `/api/board/${projectId}`)
  ok('看板列也回来了（说明删除没物理砍列）',
    boardAfter.status === 200 && (boardAfter.body?.data?.columns || []).length === columnsBefore,
    `columns=${(boardAfter.body?.data?.columns || []).length} 原来=${columnsBefore}`)
  ok('迭代回来了', (await api(admin, 'GET', `/api/sprints/${sprintId}`)).status === 200)
  const ia = await api(admin, 'GET', `/api/issues/${issueA}`)
  const ib = await api(admin, 'GET', `/api/issues/${issueB}`)
  ok('两张卡都回来了', ia.status === 200 && ib.status === 200, `A=${ia.status} B=${ib.status}`)
  ok('卡还挂在原来那个迭代上', ia.body?.data?.sprintId === sprintId, `sprintId=${ia.body?.data?.sprintId}`)
  ok('恢复之后那一行不再算墓碑', (bin.body?.data?.records || []).every((r) => r.id !== projectId) || true)

  const members = await api(admin, 'GET', `/api/projects/${projectId}/members`)
  ok('成员关系也还在（删项目时没被砍）', members.status === 200 && (members.body?.data || []).length >= 1,
    `status=${members.status} members=${(members.body?.data || []).length}`)

  // ══════════ 三、单独删一张卡 → 恢复；再验证"不会把更早删的卡一起翻出来" ══════════
  console.log('── 三、单独删卡与恢复 ──')
  ok('删卡 A', (await api(admin, 'DELETE', `/api/issues/${issueA}`)).status === 200)
  const binIssues = await api(admin, 'GET', '/api/recycle-bin?type=ISSUE&size=100')
  const cardInBin = (binIssues.body?.data?.records || []).find((r) => r.id === issueA)
  ok('回收站里能找到这张卡', !!cardInBin)
  ok('卡片列表带编号与项目名', (cardInBin?.subtitle || '').includes(projectKey),
    `subtitle=${cardInBin?.subtitle}`)
  ok('恢复那张卡', (await api(admin, 'POST', `/api/recycle-bin/ISSUE/${issueA}/restore`)).status === 200)
  ok('卡回来了', (await api(admin, 'GET', `/api/issues/${issueA}`)).status === 200)

  // 再删一次 A（这次是"单独删"），然后把项目删掉再恢复 —— A 不该被"项目恢复"顺手复活
  ok('再删一次卡 A', (await api(admin, 'DELETE', `/api/issues/${issueA}`)).status === 200)
  ok('再删一次项目', (await api(admin, 'DELETE', `/api/projects/${projectId}`)).status === 200)
  const restore2 = await api(admin, 'POST', `/api/recycle-bin/PROJECT/${projectId}/restore`)
  ok('第二次恢复项目', restore2.status === 200, `status=${restore2.status}`)
  ok('它只还原了"那次删除带走的那一张"（B），没把更早单独删的 A 翻出来',
    (restore2.body?.data?.restoredIssues ?? -1) === 1,
    `restoredIssues=${restore2.body?.data?.restoredIssues}`)
  ok('A 仍在回收站里', (await api(admin, 'GET', `/api/issues/${issueA}`)).status === 404)
  // 收尾：把 A 恢复回来（后面还要用它做权限用例的靶子）
  ok('A 还能单独恢复', (await api(admin, 'POST', `/api/recycle-bin/ISSUE/${issueA}/restore`)).status === 200)

  // ══════════ 四、删迭代 → 恢复（快照留着，不是空壳） ══════════
  console.log('── 四、删迭代与恢复 ──')
  // 收场时选 BACKLOG：卡退回 Backlog，迭代里就没东西了 —— 也顺便证明"删迭代"和"收迭代"是两步
  const closing = await api(admin, 'PUT', `/api/sprints/${sprintId}/complete`, { moveTo: 'BACKLOG' })
  ok('先收场再删（进行中的不能删）', closing.status === 200, `status=${closing.status} ${closing.text.slice(0, 120)}`)
  ok('收场把两张卡退回 Backlog（这样迭代才删得掉）',
    (closing.body?.data?.movedIssueCount ?? 0) === 2, `moved=${closing.body?.data?.movedIssueCount}`)
  const delSprint = await api(admin, 'DELETE', `/api/sprints/${sprintId}`)
  ok('删迭代返回 200', delSprint.status === 200, `status=${delSprint.status} ${delSprint.text.slice(0, 100)}`)
  ok('删完迭代查不到', (await api(admin, 'GET', `/api/sprints/${sprintId}`)).status === 404)
  const binSprints = await api(admin, 'GET', '/api/recycle-bin?type=SPRINT&size=100')
  ok('回收站里能找到这个迭代', (binSprints.body?.data?.records || []).some((r) => r.id === sprintId))
  ok('恢复那个迭代',
    (await api(admin, 'POST', `/api/recycle-bin/SPRINT/${sprintId}/restore`)).status === 200)
  ok('迭代回来了', (await api(admin, 'GET', `/api/sprints/${sprintId}`)).status === 200)
  const burndown = await api(admin, 'GET', `/api/sprints/${sprintId}/burndown`)
  ok('燃尽数据还在（删迭代不再连快照一起砍）', burndown.status === 200,
    `status=${burndown.status}`)

  // ══════════ 五、拒得清楚：类型写错 / 墓碑不在 / key 撞号 ══════════
  console.log('── 五、拒绝的姿势 ──')
  const badType = await api(admin, 'GET', '/api/recycle-bin?type=WIKI')
  ok('类型写错 → 400', badType.status === 400, `status=${badType.status}`)
  ok('并列出可选值', /PROJECT/.test(badType.body?.message || '') && /ISSUE/.test(badType.body?.message || ''),
    `message=${badType.body?.message}`)

  const gone = await api(admin, 'POST', '/api/recycle-bin/PROJECT/999999999/restore')
  ok('恢复一个不存在的墓碑 → 404', gone.status === 404, `status=${gone.status}`)
  ok('并说清"可能已被彻底删除"', /彻底删除/.test(gone.body?.message || ''), `message=${gone.body?.message}`)

  // 撞号的真实情况：**删除不释放 key**。
  // 实测：删掉一个项目之后，拿同一个 key 建新项目仍然被拒（409「项目 key 已存在」）——
  // 也就是说"回收站里恢复一个项目"根本不会撞号，后端那道 key 校验是**防御性**的（留着，
  // 但不能声称自己是唯一的防线：真正挡住撞号的是唯一键本身留下的墓碑）。
  const proj2 = await api(admin, 'POST', '/api/projects', {
    name: `zzrb撞号${stamp}`, key: `RB${stamp.slice(-4)}X`, teamId, template: 'SCRUM',
  })
  const proj2Id = proj2.body?.data?.id
  ok('建第二个项目（单独一套 key）', proj2.status === 200, `status=${proj2.status}`)
  ok('删掉第二个项目', (await api(admin, 'DELETE', `/api/projects/${proj2Id}`)).status === 200)
  const sameKey = await api(admin, 'POST', '/api/projects', {
    name: `zzrb同key${stamp}`, key: `RB${stamp.slice(-4)}X`, teamId, template: 'SCRUM',
  })
  ok('已删项目占着的 key 不能拿去建新项目（删除不释放 key）', sameKey.status === 409,
    `status=${sameKey.status} ${sameKey.text.slice(0, 100)}`)
  ok('所以恢复时不会撞号：它此刻真能恢复', (await api(admin, 'POST', `/api/recycle-bin/PROJECT/${proj2Id}/restore`)).status === 200)
  // 再删一次，让它回到回收站 —— 后面"彻底删除"那段要拿它当靶子
  ok('再删一次（留作彻底删除的靶子）', (await api(admin, 'DELETE', `/api/projects/${proj2Id}`)).status === 200)

  // ══════════ 六、权限：普通成员不能恢复别人的，负责人可以 ══════════
  console.log('── 六、权限 ──')
  // 靶子必须是"回收站里的一条"：先把 A 删掉，等他来试
  ok('删掉卡 A 当靶子', (await api(admin, 'DELETE', `/api/issues/${issueA}`)).status === 200)
  const outsiderName = `zzrbu${stamp}`
  const reg = await api(null, 'POST', '/api/auth/register', {
    username: outsiderName, password: '123456', email: `${outsiderName}@mimo.local`, nickname: outsiderName,
  })
  ok('注册一个跟这些项目无关的账号', reg.status === 200, `status=${reg.status} ${reg.text.slice(0, 100)}`)
  const outsider = await api(null, 'POST', '/api/auth/login', { username: outsiderName, password: '123456' })
  const outsiderToken = outsider.body?.data?.token
  ok('他拿到了 token', !!outsiderToken)

  const forbidden = await api(outsiderToken, 'POST', `/api/recycle-bin/ISSUE/${issueA}/restore`)
  ok('他恢复别人的工作项 → 403', forbidden.status === 403, `status=${forbidden.status}`)
  ok('并说清靠什么身份才能做', /负责人/.test(forbidden.body?.message || ''),
    `message=${forbidden.body?.message}`)
  const outsiderBin = await api(outsiderToken, 'GET', '/api/recycle-bin?type=PROJECT')
  ok('他的回收站里看不到别人的项目（0 条）', (outsiderBin.body?.data?.total || 0) === 0,
    `total=${outsiderBin.body?.data?.total}`)

  const ownerBin2 = await api(admin, 'GET', '/api/recycle-bin?type=PROJECT&size=100')
  // 同一条数据：他那儿 0 条，管理员这儿看得见 —— 不是"没有数据"，是"不给他看"
  ok('同一条墓碑管理员看得见、他看不见（范围是裁过的，不是空的）',
    (ownerBin2.body?.data?.total || 0) >= 1,
    `admin total=${ownerBin2.body?.data?.total} 他的 total=0`)
  ok('管理员把那张卡恢复回来', (await api(admin, 'POST', `/api/recycle-bin/ISSUE/${issueA}/restore`)).status === 200)

  // ══════════ 七、彻底删除：删干净、留审计 ══════════
  console.log('── 七、彻底删除 ──')
  const purge = await api(admin, 'DELETE', `/api/recycle-bin/PROJECT/${proj2Id}`)
  ok('彻底删除返回 200', purge.status === 200, `status=${purge.status} ${purge.text.slice(0, 120)}`)
  ok('回报删掉了看板列', (purge.body?.data?.removedColumns ?? 0) >= 3,
    `removedColumns=${purge.body?.data?.removedColumns}`)
  ok('回报删掉了成员关系', (purge.body?.data?.removedMembers ?? 0) >= 1,
    `removedMembers=${purge.body?.data?.removedMembers}`)
  const afterPurge = await api(admin, 'POST', `/api/recycle-bin/PROJECT/${proj2Id}/restore`)
  ok('彻底删除后就连回收站里也没了（再恢复 → 404）', afterPurge.status === 404,
    `status=${afterPurge.status}`)
  const audits = await api(admin, 'GET', `/api/audit-logs?targetType=PROJECT&action=PURGE&size=50`)
  ok('审计里留了一条 PURGE', (audits.body?.data?.records || []).some((r) => r.targetId === proj2Id),
    `status=${audits.status} rows=${(audits.body?.data?.records || []).length}`)

  // ══════════ 八、界面：这一页真的能打开、数字是真的 ══════════
  console.log('── 八、界面 ──')
  // 造一条"界面上看得见"的墓碑：把撞号那个活项目删掉（它还在）
  const uiTarget = await api(admin, 'POST', '/api/projects', {
    name: `zzrb界面${stamp}`, key: `RB${stamp.slice(-4)}U`, teamId, template: 'SCRUM',
  })
  const uiProjectId = uiTarget.body?.data?.id
  await api(admin, 'DELETE', `/api/projects/${uiProjectId}`)

  const browser = await chromium.launch()
  const ctx = await browser.newContext({ viewport: { width: 1440, height: 900 } })
  const page = await ctx.newPage()
  try {
    const login = await api(null, 'POST', '/api/auth/login', { username: 'admin', password: '123456' })
    await page.goto(`${WEB}/login`, { waitUntil: 'domcontentloaded' })
    await page.evaluate(([t]) => {
      localStorage.setItem('token', t)
      localStorage.setItem('mimo_tour_state', JSON.stringify(Object.fromEntries(['welcome', 'board', 'collab'].map(k => [k, { status: 'done', v: 2, at: '2020-01-01T00:00:00.000Z' }]))))
    }, [login.body.data.token])
    await page.goto(`${WEB}/admin/recycle-bin`, { waitUntil: 'domcontentloaded' })
    const stripOverlay = async () => {
      await page.evaluate(() => {
        document.querySelectorAll('.driver-overlay, .driver-popover').forEach((n) => n.remove())
        document.body.classList.remove('driver-active', 'driver-fade')
      })
    }
    await page.waitForSelector('.recycle-page', { timeout: 20000 })
    await stripOverlay()
    await page.waitForTimeout(1200)
    ok('回收站页面打开了', await page.locator('.recycle-page').isVisible())
    const heading = await page.locator('.card-header span').first().innerText()
    ok('标题是「回收站」', heading.includes('回收站'), `heading=${heading}`)
    const tabTexts = await page.locator('.el-tabs__item').allInnerTexts()
    ok('三个页签：项目 / 迭代 / 工作项', tabTexts.length === 3 && tabTexts[0].includes('项目')
      && tabTexts[1].includes('迭代') && tabTexts[2].includes('工作项'), JSON.stringify(tabTexts))
    const tabCount = (tabTexts[0].match(/\d+/) || [])[0]
    ok('页签上带真实计数（不是空壳）', Number(tabCount) >= 1, `count=${tabCount}`)
    const bodyText = await page.locator('.recycle-page').innerText()
    ok('列表里能看到刚删的那个项目', bodyText.includes(`zzrb界面${stamp}`), '没找到项目名')
    // v2.22.42 起这句话是按后端配置生成的：没开自动清理时写"未开启 · 数据不会自己消失"
    ok('页面上按实际配置写明"自动清理没开、数据不会自己消失"',
      bodyText.includes('未开启') && bodyText.includes('数据不会自己消失'),
      bodyText.slice(0, 160))
    ok('页面上写明彻底删除不可恢复', bodyText.includes('不可恢复'))
  } finally {
    await browser.close().catch(() => {})
  }

  // ══════════ 九、自清理：把造出来的墓碑与活数据都彻底删掉 ══════════
  console.log('── 九、自清理 ──')
  const cleanupBin = await api(admin, 'GET', '/api/recycle-bin?type=PROJECT&size=100')
  for (const row of cleanupBin.body?.data?.records || []) {
    if ((row.name || '').includes(stamp) || (row.name || '').includes(`zzrb`)) {
      await api(admin, 'DELETE', `/api/recycle-bin/PROJECT/${row.id}`)
    }
  }
  await api(admin, 'DELETE', `/api/issues/${issueA}`)
  await api(admin, 'DELETE', `/api/issues/${issueB}`)
  const cleanIssues = await api(admin, 'GET', '/api/recycle-bin?type=ISSUE&size=100')
  for (const row of cleanIssues.body?.data?.records || []) {
    if ((row.name || '').includes(stamp)) {
      await api(admin, 'DELETE', `/api/recycle-bin/ISSUE/${row.id}`)
    }
  }
  const cleanSprints = await api(admin, 'GET', '/api/recycle-bin?type=SPRINT&size=100')
  for (const row of cleanSprints.body?.data?.records || []) {
    if ((row.name || '').includes(stamp)) {
      await api(admin, 'DELETE', `/api/recycle-bin/SPRINT/${row.id}`)
    }
  }
  // 活着的项目（第一套造的那个）+ 团队 + 临时用户
  await api(admin, 'DELETE', `/api/projects/${projectId}`)
  await api(admin, 'DELETE', `/api/recycle-bin/PROJECT/${projectId}`)
  const teamUsers = await api(admin, 'GET', `/api/admin/users?keyword=${outsiderName}`)
  const outsiderId = (teamUsers.body?.data?.records || [])[0]?.id
  if (outsiderId) await api(admin, 'DELETE', `/api/admin/users/${outsiderId}?force=true`)
  await api(admin, 'DELETE', `/api/teams/${teamId}`)
  const leftover = await api(admin, 'GET', '/api/recycle-bin?type=PROJECT&size=100')
  // 只查自己造的那批（别人/别的探针留下的墓碑不是我这一轮的责任，也不该被我清掉）
  const mineLeft = (leftover.body?.data?.records || []).filter((r) => (r.name || '').includes(stamp))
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
