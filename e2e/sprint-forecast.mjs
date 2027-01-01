// 仅供一次性演示库使用。通过真实接口创建团队、项目、迭代和工作项。
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'

const base = process.env.MIMO_TEST_BASE
assert.ok(base && process.argv.includes('--demo'), '请对独立演示环境设置 MIMO_TEST_BASE 并指定 --demo')
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const browser = await chromium.launch()
const cleanup = []
try {
  const page = await browser.newPage({ viewport: { width: 1280, height: 900 }, reducedMotion: 'reduce' })
  const errors = []
  page.on('pageerror', error => errors.push(error.message))
  page.setDefaultTimeout(15000)
  let token
  async function api(method, path, data, actor = token) {
    const res = await page.request.fetch(base + '/api' + path, {
      method, data, headers: actor ? { Authorization: 'Bearer ' + actor } : {},
    })
    const body = await res.json()
    assert.ok(res.ok() && body.code === 200, method + ' ' + path + ' ' + body.message)
    return body.data
  }
  const login = await api('POST', '/auth/login', {
    username: process.env.MIMO_SEED_ADMIN_USERNAME || 'admin',
    password: process.env.MIMO_SEED_ADMIN_PASSWORD || '123456',
  })
  token = login.token
  await page.addInitScript(t => {
    localStorage.setItem('token', t)
    for (const topic of ['welcome', 'board', 'collab']) sessionStorage.setItem('mimo_tour_session_' + topic, '1')
  }, token)
  const stamp = Date.now().toString(36).slice(-6).toUpperCase()
  const team = await api('POST', '/teams', { name: '预测' + stamp })
  cleanup.push(() => api('DELETE', '/teams/' + team.id))
  const adjust = process.argv.includes('--adjust')
  if (adjust) {
    for (const userId of [2, 3]) await api('POST', '/teams/invite', { teamId: team.id, userId })
  }
  const project = await api('POST', '/projects', {
    name: '交付预测' + stamp, key: 'FC' + stamp, teamId: team.id, template: 'SCRUM',
  })
  const projectId = project.id
  cleanup.unshift(() => api('DELETE', '/projects/' + projectId))
  const url = base + '/projects/' + projectId
  const { columns } = await api('GET', '/board/' + projectId)
  const day = offset => {
    const d = new Date()
    d.setDate(d.getDate() + offset)
    return [d.getFullYear(), d.getMonth() + 1, d.getDate()].map(n => String(n).padStart(2, '0')).join('-')
  }
  const sprint = await api('POST', '/sprints', { projectId, name: '交付验证', startDate: day(-2), endDate: day(4) })
  const health = () => api('GET', '/sprints/' + sprint.id + '/health')
  await api('PUT', '/sprints/' + sprint.id + '/start')
  const issue = (title, extra = {}) => api('POST', '/issues', {
    projectId, title, type: 'TASK', priority: 'MEDIUM', columnId: columns[0].id, sprintId: sprint.id, ...extra,
  })
  const source = await issue('准备设计稿', { sprintId: null })
  const blocked = { dependencies: JSON.stringify([source.id, source.id]), dueDate: day(-1), assigneeId: login.userInfo.id }
  await issue('接入导航', blocked)
  await issue('接入导航的窄屏版本', blocked)
  await issue('验收演示', { dueDate: day(5) })
  const done = await issue('确认范围', { storyPoints: 8 })
  const before = await health()
  assert.equal(before.forecast.status, 'INSUFFICIENT')
  assert.equal(before.estimatedDelayDays, 0)
  assert.equal(before.blockedCount, 2)
  await page.goto(url)
  await page.locator('.risks').getByText('待估算').waitFor()
  await page.goto(url + '/sprints')
  const panel = page.locator('.forecast')
  await panel.getByText(/尚无已完成工作/).first().waitFor()
  const move = targetColumnId => api('PUT', '/board/issue/move', { issueId: done.id, targetColumnId, sortOrder: 0 })
  await move(columns[1].id)
  await move(columns.find(c => c.isTerminal).id)
  const after = await health()
  assert.equal(after.trackingBasis, 'ISSUE_COUNT')
  assert.equal(after.workProgress, 25)
  assert.equal(after.forecast.items.length, 3)
  assert.equal(after.forecast.unestimatedCount, 3)
  assert.equal(after.forecast.projectedFinish, day(9))
  assert.equal(after.estimatedDelayDays, 5)
  await panel.getByText('预计 ' + day(9) + ' 完成').waitFor()
  assert.match(await panel.innerText(), /按期完成还需日均 0.75 项/)
  const expand = async title => {
    const group = panel.locator('details').filter({ has: page.locator('summary').filter({ hasText: title }) })
    await group.locator('summary').click()
    return group
  }
  const blockers = await expand('阻塞来源')
  assert.equal(await blockers.locator('a').count(), 3)
  assert.match(await blockers.innerText(), /影响 2 项/)
  assert.equal(await (await expand('已逾期')).locator('a').count(), 2)
  assert.equal(await (await expand('截止日晚于')).locator('a').count(), 1)
  assert.equal(await (await expand('未指派 ·')).locator('a').count(), 1)
  assert.match(await (await expand('本迭代负载')).innerText(), /未完成 2 项，逾期 2 项/)
  for (const width of [1280, 390]) {
    await page.setViewportSize({ width, height: 900 })
    assert.ok(await panel.evaluate(el => el.scrollWidth <= el.clientWidth + 1 && el.getBoundingClientRect().right <= innerWidth + 1))
    if (process.env.SHOTS) await panel.screenshot({ path: process.env.SHOTS + '/forecast-' + width + '.png' })
  }
  await blockers.getByText(/准备设计稿/).click()
  await page.locator('.issue-dialog:visible').waitFor()
  assert.equal(new URL(page.url()).searchParams.get('issue'), String(source.id))
  if (adjust) {
    const member = await api('POST', '/auth/login', { username: 'zhangsan', password: '123456' })
    const third = await api('POST', '/auth/login', { username: 'lisi', password: '123456' })
    const next = await api('POST', '/sprints', { projectId, name: '下期交付', startDate: day(6), endDate: day(14) })
    const user = await browser.newPage({ viewport: { width: 390, height: 850 }, reducedMotion: 'reduce' })
    user.setDefaultTimeout(10000)
    user.on('pageerror', e => errors.push(e.message))
    await user.addInitScript(t => {
      localStorage.setItem('token', t)
      for (const topic of ['welcome', 'board', 'collab']) sessionStorage.setItem('mimo_tour_session_' + topic, '1')
    }, member.token)
    await user.goto(url + '/sprints')
    const dialog = user.locator('.adjust-dialog:visible')
    const open = async (name, assign = false) => {
      await user.getByText('预演迭代调整').click()
      if (assign) await dialog.getByText('改派成员').click()
      await dialog.locator('.el-select').click()
      await user.locator('.el-select-dropdown__item:visible').filter({ hasText: name }).click()
      await dialog.getByPlaceholder('填写调整原因').fill('分担本期工作')
    }
    const choose = title => dialog.locator('label').filter({ hasText: title }).locator('input[type=checkbox]').check()
    const submit = async name => {
      await dialog.getByText(name).click()
      await user.getByText('确认执行', { exact: true }).click()
      await dialog.getByRole('status').waitFor()
    }
    const close = async () => {
      await dialog.getByText('完成', { exact: true }).click()
      await dialog.waitFor({ state: 'hidden' })
    }
    const row = after.forecast.items.find(i => i.title === '验收演示')
    const plan = { issueId: row.id, version: row.version, reason: '改期', targetSprintId: next.id }
    const path = '/sprints/' + sprint.id + '/adjustments'
    const approve = id => '/issue-change-requests/' + id + '/approve'
    const rejected = async (method, route, data, expected) => {
      const r = await page.request.fetch(base + '/api' + route, {
        method, data, headers: { Authorization: 'Bearer ' + member.token },
      })
      assert.equal(r.status(), expected, await r.text())
    }
    assert.ok(row.version > 0)
    await rejected('POST', path, { ...plan, assigneeId: 3 }, 400)
    await rejected('POST', path, { ...plan, targetSprintId: sprint.id }, 409)
    await open('下期交付')
    await choose('验收演示')
    assert.match(await dialog.innerText(), /延期 5 天 → 延期 2 天/)
    assert.match(await dialog.innerText(), /截止日早于/)
    assert.ok(await dialog.evaluate(el => el.scrollWidth <= el.clientWidth + 1))
    if (process.env.SHOTS) await dialog.screenshot({ path: process.env.SHOTS + '/adjust-390.png' })
    await dialog.getByText('提交移期申请').click()
    await user.getByText('返回预演').click()
    const requests = () => api('GET', '/issues/' + row.id + '/change-requests')
    assert.equal((await requests()).length, 0)
    await submit('提交移期申请')
    assert.match(await dialog.innerText(), /待审批 1 项/)
    const request = (await requests())[0]
    assert.equal((await health()).estimatedDelayDays, 5)
    await dialog.getByText(/当前迭代还剩 3 项.*预计延期 5 天/).waitFor()
    await rejected('POST', path, plan, 409)
    await rejected('PUT', approve(request.id), { note: '自审' }, 403)
    await api('PUT', approve(request.id), { note: '确认排期' })
    assert.equal((await health()).estimatedDelayDays, 2)
    assert.equal((await api('GET', '/issues/' + row.id)).sprintId, next.id)
    await close()
    console.log('预演、取消、重复申请、自审拦截、跨账号审批及实际延期回读通过')
    await user.setViewportSize({ width: 1280, height: 900 })
    await user.reload()
    await open('lisi', true)
    await choose('接入导航的窄屏版本')
    await dialog.locator('.adjust-list input').first().check()
    assert.match(await dialog.innerText(), /lisi · 0 → 2 项/)
    const [a,b] = (await health()).forecast.items
    await api('PUT', '/issues', { id: a.id, assigneeId: 2 })
    await submit('确认改派')
    assert.match(await dialog.innerText(), /已改派 1 项 · 待审批 0 项 · 失败 1 项/)
    assert.equal((await api('GET', '/issues/' + a.id)).assigneeId, 2)
    assert.equal((await api('GET', '/issues/' + b.id)).assigneeId, 3)
    const history = await api('GET', '/issues/' + b.id + '/versions')
    assert.ok(history.some(v => v.changeSummary?.includes('分担本期工作')))
    const notified = async (actor, text) => {
      const list = await api('GET', '/notifications', undefined, actor)
      assert.ok((list.records || list).some(n => n.relatedId === b.id && n.content.includes(text)), text)
    }
    await notified(token, '已改派')
    await notified(third.token, '你被分配')
    await close()
    const fresh = (await health()).forecast.items.find(i => i.id === b.id)
    const last = await api('POST', path, { ...plan, issueId: b.id, version: fresh.version, previousAssigneeId: 3 }, member.token)
    await api('PUT', '/sprints/' + sprint.id + '/complete', { moveTo: 'BACKLOG' })
    const afterClose = await api('GET', '/issues/' + b.id + '/versions')
    assert.equal(afterClose[0].versionNo, fresh.version)
    const conflict = await page.request.put(base + '/api' + approve(last.requestId), {
      data: { note: '已结项' }, headers: { Authorization: 'Bearer ' + token },
    })
    assert.equal(conflict.status(), 409, await conflict.text())
    assert.match((await conflict.json()).message, /排期已变化/)
    assert.equal((await api('GET', '/issues/' + b.id)).sprintId ?? null, null)
    console.log('并发冲突、逐项结果、版本记录、双方通知、结项后审批保护通过')
  }
  assert.deepEqual(errors, [])
  console.log('迭代预测通过 · 零完成、部分估点、日期、负载、跨迭代阻塞、桌面与窄屏、打开前置卡')
} finally {
  try {
    for (const remove of cleanup) await remove()
  } finally {
    await browser.close()
  }
}
