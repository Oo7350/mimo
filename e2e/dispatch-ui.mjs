/** Run against the local development server. Uses a new browser context.
 * No business writes. Error responses are injected for this browser only.
 */
import { createRequire } from 'node:module'
import assert from 'node:assert/strict'
const require = createRequire(import.meta.url)
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright')
const base = process.argv[2] || 'http://localhost:5173'
const browser = await chromium.launch()
try {
  const page = await browser.newPage({ viewport: { width: 1440, height: 920 } })
  const errors = []
  page.on('pageerror', e => errors.push(e.message))
  await page.addInitScript(() => {
    for (const topic of ['welcome', 'board', 'collab']) sessionStorage.setItem('mimo_tour_session_' + topic, '1')
  })
  const login = await page.request.post(base + '/api/auth/login', { data: {
    username: process.env.MIMO_SEED_ADMIN_USERNAME || 'admin',
    password: process.env.MIMO_SEED_ADMIN_PASSWORD || '123456'
  } })
  const token = (await login.json()).data?.token
  assert.ok(token, 'A local test administrator is required')
  await page.goto(base + '/login')
  await page.evaluate(value => localStorage.setItem('token',value), token)
  const snap = async name => {
    if (process.env.SHOTS) await page.screenshot({path:process.env.SHOTS + '/' + name + '.png'})
  }
  for (const status of [500,200]) {
    let count = 0
    const route = '**/api/webhooks**'
    await page.route(route, r => {
      count++
      return r.fulfill({status,json:{code:500,message:'加载服务不可用'}})
    })
    await page.goto(base + '/admin/webhooks')
    await page.getByText('重试',{exact:true}).first().waitFor()
    await page.waitForTimeout(250)
    assert.equal(count,1)
    assert.deepEqual(await page.locator('.el-message__content').allTextContents(), ['加载服务不可用'])
    await page.unroute(route)
    await page.getByText('重试',{exact:true}).first().click()
    await page.locator('.webhooks-page .el-table').first().waitFor()
    console.log('PASS single error + retry HTTP ' + status)
  }
  await page.route('**/api/webhooks**', r => r.fulfill({json:{code:200,data:{total:1,records:[
    {id:77,name:'Delivery test',url:'https://example.invalid',enabled:0,events:'ISSUE_CREATED'}
  ]}}}))
  await page.goto(base + '/admin/webhooks')
  await page.getByText('Delivery test').first().waitFor()
  console.log('PASS webhook records')
  await page.route('**/api/email-send-logs/stats**', r => r.fulfill({
    json:{code:200,data:{total:9,success:7,failed:2,deliveryRate:77.78}}
  }))
  await page.goto(base + '/admin/email-send-logs')
  await page.getByText('77.8%', {exact:true}).waitFor()
  console.log('PASS mail stats')
  await page.route('**/api/notifications?*', r => r.fulfill({
    json:{code:200,data:[981,982,983].map(id=>({
      id,type:'APPROVAL_REQUEST',title:'审批 '+id,content:'检查通知',isRead:0,createdAt:'2026-12-28T11:00:00'
    }))}
  }))
  await page.goto(base + '/projects')
  await page.getByText('有 3 条未读审批通知',{exact:true}).waitFor()
  await page.waitForTimeout(1150)
  assert.equal(await page.locator('.el-notification').count(),1)
  await page.locator('.el-notification').click()
  await page.locator('.notif-item').first().waitFor()
  assert.equal(await page.locator('.notif-item--unread').count(),3)
  await page.reload()
  await page.locator('.list-card').first().waitFor()
  await page.waitForTimeout(600)
  assert.equal(await page.locator('.el-notification').count(),0)
  console.log('PASS approvals grouped, unread preserved, no replay on reload')
  await page.unroute('**/api/notifications?*')
  await page.locator('.list-card').first().waitFor()
  await page.getByText('列表',{exact:true}).last().click()
  await page.locator('.project-list__grid.rows').waitFor()
  await snap('project-rows')
  await page.getByPlaceholder('搜索项目名、编号或团队').fill('__no_match__')
  await page.getByText('清除搜索',{exact:true}).click()
  await page.locator('.list-card').first().waitFor()
  console.log('PASS project layout and search reset')
  await page.goto(base)
  await page.locator('.dash-next').waitFor()
  await page.waitForTimeout(1400)
  await snap('home')
  await page.locator('.mimo-header__theme-toggle').click()
  await page.mouse.move(10,10)
  await page.waitForTimeout(800)
  await snap('dark')
  await page.setViewportSize({width:390,height:844})
  await page.waitForTimeout(650)
  await snap('mobile')
  assert.ok(await page.locator('.mimo-content').evaluate(el => el.scrollWidth <= el.clientWidth + 1))
  await page.locator('.mimo-sidebar__toggle').click()
  await page.waitForTimeout(450)
  await page.locator('.mimo-sidebar .el-menu-item').filter({hasText:'项目列表'}).first().click()
  await page.waitForURL('**/projects')
  await page.locator('.list-card').first().waitFor()
  await page.mouse.move(180,5)
  await page.waitForTimeout(650)
  await snap('mobile-projects')
  assert.deepEqual(errors,[])
  console.log('PASS narrow navigation and no uncaught page errors')
} finally {
  await browser.close()
}
