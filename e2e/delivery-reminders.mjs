// 只读真实概览，边界条件使用模拟响应。
import { createRequire } from 'node:module'
import assert from 'node:assert/strict'
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const base = process.env.MIMO_TEST_BASE
const path = process.env.MIMO_STORY_PATH
assert.ok(base && /^\/projects\/\d+\/board\?issue=\d+$/.test(path))
const browser = await chromium.launch()
const page = await browser.newPage({ viewport:{width:1046,height:909}, reducedMotion:'reduce' })
page.setDefaultTimeout(20000)
const errors = []
page.on('pageerror', e=>errors.push(e.message))
page.on('console', m=>{if(m.type()==='error') errors.push(m.text())})
const shot = async name => {
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/reminders-'+name+'.png',animations:'disabled'})
}
try {
  const login = await page.request.post(base+'/api/auth/login',{data:{
    username:process.env.MIMO_SEED_ADMIN_USERNAME || 'admin',
    password:process.env.MIMO_SEED_ADMIN_PASSWORD || '123456',
  }})
  assert.ok(login.ok())
  const session = (await login.json()).data
  await page.addInitScript(token=>{
    localStorage.setItem('token',token)
    for(const topic of ['welcome','board','collab']) sessionStorage.setItem('mimo_tour_session_'+topic,'1')
  },session.token)
  const url = base + path.split('/board')[0]
  const bell = page.locator('.mimo-header__bell')
  const risk = page.locator('.notif-tabs button').filter({hasText:'风险'})
  const pane = page.locator('.risk-queue')
  const press = name => pane.getByRole('button',{name,exact:true}).click()
  let writes = 0, resolved = false, mock = false, fail = false
  const task = {id:Number(path.split('issue=')[1]), code:'QA-12',project:'移动端改版',title:'登录页兼容性验证',
    kind:'TASK',recipient:'qa',recipientId:12,reason:'逾期 · 受阻 · 等待 QA-11'}
  await page.route('**/api/notifications/risks**', async route=>{
    if(route.request().method()==='POST'){
      assert.ok(mock)
      assert.ok(route.request().url().endsWith('/'+task.id+'/TASK?recipientId=12'))
      writes++
      return route.fulfill({json:{code:200,data:true}})
    }
    if(!mock) return route.continue()
    if(fail) return route.fulfill({json:{code:500,message:'模拟清单失败'}})
    const data=[{...task,reason:resolved?'':task.reason,canRemind:!writes,resolved,lastSent:writes?'2026-12-31T09:00:00':null},
      {...task,kind:'REVIEW',reason:'待验收',canRemind:false,resolved:false}]
    return route.fulfill({json:{code:200,data}})
  })
  await page.goto(url)
  await page.waitForLoadState('networkidle')
  await bell.click()
  await risk.click()
  await pane.locator('p').first().waitFor()
  assert.equal(await pane.locator('[role=alert]').count(),0)
  await shot('live')
  mock=true
  await press('刷新')
  await pane.getByText(/QA-12/).first().waitFor()
  await press('提醒指派人')
  await press('取消')
  assert.equal(writes,0)
  await press('提醒指派人')
  await press('确认发送')
  await pane.getByText(/已提醒/).waitFor()
  assert.equal(writes,1)
  assert.equal(await pane.getByText('提醒指派人').count(),0)
  resolved=true
  await press('刷新')
  await risk.locator('.risk-total').filter({hasText:/^1$/}).waitFor()
  await press('已解除')
  await pane.getByText('已无逾期或阻塞').waitFor()
  await page.setViewportSize({width:390,height:844})
  await shot('phone')
  assert.ok(await pane.evaluate(el=>el.scrollWidth<=el.clientWidth+1))
  fail=true
  await press('刷新')
  await pane.locator('[role=alert]').waitFor()
  fail=false
  await press('刷新')
  await press('待跟进')
  await pane.locator('.open').filter({hasText:'待验收'}).click()
  await page.locator('[role=tab][aria-selected=true]').filter({hasText:'验收'}).waitFor()
  assert.equal(writes,1)
  assert.deepEqual(errors,[])
  console.log('PASS risk list, cancel, confirm, cooldown, resolution, retry, review routing')
} finally {
  await browser.close()
}
