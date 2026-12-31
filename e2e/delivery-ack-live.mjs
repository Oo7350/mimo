// 仅用于独立演示库，真实写入。项目负责人、指派人、报告人分别登录。
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'

assert.equal(process.env.MIMO_ISOLATED_RISK, '1', '请使用独立演示库')
const base = process.env.MIMO_TEST_BASE
assert.ok(base)
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const browser = await chromium.launch()
const http = await browser.newContext()
let owner, projectId

async function call(session, method, path, data, expected = 200) {
  const res = await http.request.fetch(base + '/api' + path, {
    method, data, headers: session ? { Authorization: 'Bearer ' + session.token } : {}
  })
  const body = await res.json()
  assert.equal(res.status(), expected, method + ' ' + path + ' ' + body.message)
  return body.data
}

const login = username => call(null, 'POST', '/auth/login', { username, password: '123456' })
const press = (scope, name) => scope.getByRole('button', { name, exact: true }).click()
const entry = async (session, id, kind) =>
  (await call(session, 'GET', '/notifications/risks')).find(r => r.id === id && r.kind === kind)
const notices = async (session, id, type) =>
  (await call(session, 'GET', '/notifications?limit=200')).filter(n => n.relatedId === id && n.type === type)

async function openQueue(session, width, reminderCode, kind = '任务跟进') {
  const page = await browser.newPage({ viewport: { width, height: 900 }, reducedMotion: 'reduce' })
  page.setDefaultTimeout(15000)
  await page.addInitScript(token => {
    localStorage.setItem('token', token)
    for (const topic of ['welcome','board','collab']) sessionStorage.setItem('mimo_tour_session_' + topic, '1')
  }, session.token)
  await page.goto(base + '/projects/' + projectId)
  await page.locator('.mimo-header__bell').click()
  if (reminderCode) {
    await press(page.locator('.notif-item').filter({ hasText: reminderCode }).filter({ hasText: kind }), '查看跟进')
    await page.getByRole('button', { name: '返回全部风险' }).waitFor()
  } else {
    await page.locator('.notif-tabs button').filter({ hasText: '风险' }).click()
  }
  return page.locator('.risk-queue')
}

try {
  owner = await login('admin')
  const member = await login('zhangsan')
  const reporter = await login('lisi')
  const key = 'RA' + Date.now().toString().slice(-6)
  projectId = (await call(owner, 'POST', '/projects', { teamId: 1, name: key, key })).id
  const [todo] = (await call(owner, 'GET', '/board/' + projectId)).columns
  const create = title => call(reporter, 'POST', '/issues', {
    title, projectId, columnId: todo.id, type: 'TASK', priority: 'MEDIUM',
    assigneeId: member.userInfo.id, dueDate: '2020-01-01'
  })
  const task = await create(key + ' 确认提醒')
  const queue = await openQueue(owner, 1120)
  const card = queue.locator('article').filter({ hasText: task.title })
  await press(card, '提醒指派人')
  await press(card, '确认发送')
  await card.getByText('待确认跟进').waitFor()
  const row = await entry(member, task.id, 'TASK')
  assert.ok(row.canAcknowledge && row.reminderId)
  const ack = '/notifications/risks/' + task.id + '/TASK/acknowledge?reminderId=' + row.reminderId
  await call(reporter, 'POST', ack, null, 403)
  await call(member, 'PUT', '/notifications/' + row.reminderId + '/read')
  assert.ok((await entry(owner, task.id, 'TASK')).acknowledgedAt == null)
  const mobile = await openQueue(member, 390, task.issueKey)
  await mobile.getByText('这条提醒仍待跟进').waitFor()
  const mine = mobile.locator('article').filter({ hasText: task.title })
  await press(mine, '我来跟进')
  await press(mine, '取消')
  assert.equal((await notices(owner, task.id, 'DELIVERY_TASK_ACK')).length, 0)
  await press(mine, '我来跟进')
  await press(mine, '确认跟进')
  await mine.getByText(/已确认跟进/).waitFor()
  await card.getByText(/已确认跟进/).waitFor()
  assert.ok(await mobile.evaluate(el => el.scrollWidth <= el.clientWidth + 1))
  await press(mobile, '返回全部风险')
  await mine.getByText(/已确认跟进/).waitFor()
  assert.equal((await entry(owner, task.id, 'TASK')).resolved, false)
  assert.equal(await call(member, 'POST', ack), false)
  assert.equal((await notices(owner, task.id, 'DELIVERY_TASK_ACK')).length, 1)
  await call(owner, 'PUT', '/issues', { id: task.id, dueDate: '2099-01-01' })
  await call(member, 'POST', ack, null, 409)
  await press(queue, '刷新')
  await press(queue, '已解除')
  await card.getByText('已无逾期或阻塞').waitFor()
  await card.getByText(/已确认跟进/).waitFor()
  console.log('PASS 已读与确认分开、取消、手机确认、负责人实时回执、重复提交、解除记录')

  const other = await create(key + ' 验收跟进')
  const submit = () => call(member, 'POST', '/issues/' + other.id + '/reviews', { completionNote: '自测完成' })
  const review = await submit()
  const risk = '/notifications/risks/' + other.id + '/REVIEW'
  await call(owner, 'POST', risk + '?recipientId=' + reporter.userInfo.id)
  const reminder = await entry(reporter, other.id, 'REVIEW')
  const confirm = () => call(reporter, 'POST', risk + '/acknowledge?reminderId=' + reminder.reminderId)
  const results = await Promise.all([confirm(), confirm()])
  assert.deepEqual(results.sort(), [false, true])
  assert.equal((await notices(owner, other.id, 'TASK_REVIEW_ACK')).length, 1)
  assert.equal((await notices(reporter, other.id, 'TASK_REVIEW_NUDGE'))[0].isRead, 1)
  await call(owner, 'PUT', '/issue-reviews/' + review.id + '/reject', { note: '补充自测材料' })
  await submit()
  const fresh = await entry(reporter, other.id, 'REVIEW')
  assert.ok(fresh.previousReview && !fresh.canAcknowledge && !fresh.acknowledgedAt)
  await call(reporter, 'POST', risk + '/acknowledge?reminderId=' + reminder.reminderId, null, 409)
  const old = await openQueue(reporter, 390, other.issueKey, '验收跟进')
  await old.getByText(/已过期或不再适用/).waitFor()
  assert.equal(await old.getByRole('button', { name: '我来跟进' }).count(), 0)
  await press(old, '返回全部风险')
  await old.getByText('本轮验收尚未提醒').waitFor()
  console.log('PASS 验收并发确认只回执一次，打回重提不继承旧确认')
} finally {
  try {
    for (const context of browser.contexts()) if (context !== http) await context.close()
    if (projectId) {
      await call(owner, 'DELETE', '/projects/' + projectId)
      await call(owner, 'DELETE', '/recycle-bin/PROJECT/' + projectId)
    }
  } finally {
    await browser.close()
  }
}
