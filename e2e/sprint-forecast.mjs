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
  async function api(method, path, data) {
    const res = await page.request.fetch(base + '/api' + path, {
      method, data, headers: token ? { Authorization: 'Bearer ' + token } : {},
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
  assert.deepEqual(errors, [])
  console.log('迭代预测通过 · 零完成、部分估点、日期、负载、跨迭代阻塞、桌面与窄屏、打开前置卡')
} finally {
  try {
    for (const remove of cleanup) await remove()
  } finally {
    await browser.close()
  }
}
