// Only run against a disposable demo database. All writes are real.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'

assert.equal(process.env.MIMO_ISOLATED_TEAM, '1', '请使用独立演示库')
const base = process.env.MIMO_TEST_BASE
assert.ok(base)
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const browser = await chromium.launch()
const client = await browser.newContext()
const stamp = Date.now().toString(36)
const users = []
let admin, team

async function api(user, method, path, data, expected = 200) {
  const res = await client.request.fetch(base + '/api' + path, {
    method, data, headers: user ? { Authorization: 'Bearer ' + user.token } : {}
  })
  const body = await res.json()
  assert.equal(res.status(), expected, method + ' ' + path + ' ' + body.message)
  return body.data
}

async function login(username, register = false) {
  const credentials = { username, password: '123456' }
  if (register) await api(null, 'POST', '/auth/register', { ...credentials, email: username + '@mimo.dev' })
  const session = await api(null, 'POST', '/auth/login', credentials)
  const user = { username, id: session.userInfo.id, token: session.token }
  if (register) users.push(user)
  return user
}

async function open(user, path, width = 1120, sockets) {
  const page = await browser.newPage({ viewport: { width, height: 880 }, reducedMotion: 'reduce' })
  page.setDefaultTimeout(15000)
  if (sockets) {
    await page.routeWebSocket(/\/api\/ws\/.*\/websocket$/, socket => {
      socket.connectToServer()
      sockets.push(socket)
    })
  }
  await page.addInitScript(token => {
    localStorage.setItem('token', token)
    for (const name of ['welcome', 'board', 'collab']) sessionStorage.setItem('mimo_tour_session_' + name, '1')
  }, user.token)
  await page.goto(base + path)
  return page
}

const button = (page, name) => page.getByRole('button', { name, exact: true })
const owner = (page, user) => page.locator('.td-member').filter({ hasText: user.username }).getByText('群主', { exact: true })
async function notices(user) {
  return (await api(user, 'GET', '/notifications?limit=200'))
    .filter(n => n.type === 'TEAM_OWNER_TRANSFERRED' && n.relatedId === team.id)
}

try {
  admin = await login('admin')
  const a = await login('oa' + stamp, true)
  const b = await login('ob' + stamp, true)
  const c = await login('oc' + stamp, true)
  team = await api(a, 'POST', '/teams', { name: '交接' + stamp })
  const path = '/teams/' + team.id
  await api(a, 'POST', '/teams/invite', { teamId: team.id, userId: b.id })
  await api(a, 'POST', '/teams/invite', { teamId: team.id, userId: c.id })
  const sockets = []
  const first = await open(a, path, 1120, sockets)
  const next = await open(b, path, 390)
  await owner(first, a).waitFor()
  await owner(next, a).waitFor()
  await button(next, '退出团队').waitFor()
  const delegate = await open(admin, '/admin/users')
  await delegate.getByLabel('搜索账号').fill(a.username)
  await button(delegate, '查询').click()
  await delegate.getByRole('link', { name: '转交群主 · ' + team.name }).click()
  await owner(delegate, a).waitFor()
  assert.equal(await button(delegate, '退出团队').count(), 0)
  await button(delegate, '管理 ' + b.username).click()
  await delegate.getByRole('menuitem', { name: '转让群主' }).click()
  const box = delegate.locator('.el-message-box')
  assert.ok((await box.innerText()).includes(a.username))
  const request = delegate.waitForRequest(r => r.url().includes('/transfer-owner'))
  await button(box, '确定转让').click()
  assert.equal(new URL((await request).url()).searchParams.get('expectedOwnerId'), String(a.id))
  await Promise.all([first, next, delegate].map(page => owner(page, b).waitFor()))
  await button(first, '退出团队').waitFor()
  await button(next, '管理 ' + a.username).waitFor()
  assert.equal(await button(next, '退出团队').count(), 0)
  assert.equal(await button(first, '管理 ' + b.username).count(), 0)
  assert.equal((await api(a, 'GET', path)).canManageOwner, false)
  assert.equal((await api(b, 'GET', path)).canManageOwner, true)
  assert.equal((await notices(a)).length, 1)
  assert.equal((await notices(b)).length, 1)
  assert.equal((await notices(admin)).length, 0)
  console.log('PASS 账号目录直达、管理员代办、新旧群主页面同步和通知')

  const transfer = (to, from) => path + '/transfer-owner?newOwnerId=' + to.id + '&expectedOwnerId=' + from.id
  await api(admin, 'PUT', transfer(a, a), null, 409)
  await api(admin, 'PUT', transfer(b, b), null, 409)
  await api(a, 'PUT', transfer(a, b), null, 403)
  await api(admin, 'DELETE', path + '/members/' + b.id, null, 409)
  await api(admin, 'PUT', path + '/members/' + b.id + '/unset-admin', null, 409)
  assert.equal((await api(admin, 'GET', path)).ownerId, b.id)
  assert.equal((await notices(b)).length, 1)
  const directory = await api(a, 'GET', '/admin/users?keyword=' + b.username)
  const row = directory.records.find(item => item.id === b.id)
  assert.ok(row && row.ownedTeamCount === 1 && !row.ownedTeams?.length)
  console.log('PASS 过期确认、重复交接、原群主权限、群主成员保护和目录范围')

  await button(delegate, '管理 ' + c.username).click()
  await delegate.getByRole('menuitem', { name: '转让群主' }).click()
  await box.getByText(b.username, { exact: false }).waitFor()
  assert.ok(sockets.length)
  const connections = sockets.length
  await sockets.at(-1).close()
  await api(b, 'PUT', transfer(a, b))
  await owner(next, a).waitFor()
  await owner(delegate, a).waitFor()
  const stale = delegate.waitForResponse(r => r.url().includes('/transfer-owner'))
  await button(box, '确定转让').click()
  const rejected = await stale
  assert.equal(new URL(rejected.url()).searchParams.get('expectedOwnerId'), String(b.id))
  assert.equal(rejected.status(), 409)
  await owner(first, a).waitFor()
  assert.ok(sockets.length > connections)
  assert.equal((await notices(a)).length, 2)
  assert.equal((await notices(b)).length, 2)
  console.log('PASS 普通群主转回，旧确认框被拒绝，断线重连后自动补读')

  // 原群主无法登录后，两个代办窗口基于同一位群主同时提交。
  await first.close()
  await api(admin, 'PUT', '/admin/users/' + a.id + '/disable', { reason: '交接回归' })
  const results = await Promise.all([b, c].map(to =>
    client.request.put(base + '/api' + transfer(to, a), {
      headers: { Authorization: 'Bearer ' + admin.token }
    })
  ))
  assert.deepEqual(results.map(r => r.status()).sort(), [200, 409])
  const winner = results[0].ok() ? b : c
  assert.equal((await api(admin, 'GET', path)).ownerId, winner.id)
  await owner(next, winner).waitFor()
  assert.equal((await notices(b)).length + (await notices(c)).length, 3)
  await api(admin, 'PUT', transfer(a, winner), null, 409)
  await api(admin, 'PUT', '/admin/users/' + a.id + '/enable')
  assert.equal((await notices(a)).length, 3)
  console.log('PASS 群主停用后并发代办仅一笔成功，停用账号不能接手')
} finally {
  try {
    for (const context of browser.contexts()) if (context !== client) await context.close()
    if (team) await api(admin, 'DELETE', '/teams/' + team.id)
    for (const user of users) await api(admin, 'DELETE', '/admin/users/' + user.id)
  } finally {
    await browser.close()
  }
}
