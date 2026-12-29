// 只读检查，目标为已有的、已排入迭代的故事。
import { createRequire } from 'node:module'
import assert from 'node:assert/strict'
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const base = process.env.MIMO_TEST_BASE
const path = process.env.MIMO_STORY_PATH
assert.ok(base && /^\/projects\/\d+\/board\?issue=\d+$/.test(path))
const browser = await chromium.launch()
const page = await browser.newPage({ viewport:{width:1046,height:909}, reducedMotion:'reduce' })
page.setDefaultTimeout(12000)
const errors = []
page.on('pageerror', e=>errors.push(e.message))
page.on('console', m=>{if(m.type()==='error') errors.push(m.text())})
const shot = async name => {
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/shortcuts-'+name+'.png',animations:'disabled'})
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
    sessionStorage.setItem('mimo_tour_session_welcome','1')
  },session.token)
  await page.goto(base)
  await page.locator('.dash-stat:enabled').first().waitFor()
  await page.waitForTimeout(1600)
  await shot('home')
  for (const [idx,target,filter] of [[1,'tasks','今日到期'],[0,'tasks','全部'],[2,'pending'],[3,'week']]) {
    const button = page.locator('.dash-stat').nth(idx)
    await button.focus()
    await button.press('Enter')
    await page.waitForFunction(id=>document.activeElement.id===id,'dash-'+target)
    if (filter) assert.ok((await page.locator('.task-tab--active').innerText()).includes(filter))
  }
  console.log('PASS shortcuts')
  const pending = page.locator('#dash-pending .dash-row').first()
  if (await pending.count()) {
    const label = (await pending.innerText()).includes('变更审批') ? '版本与变更' : '验收'
    await pending.getByRole('button',{name:label==='验收' ? '查看证据' : '审阅变更'}).click()
    const decision = page.locator('.pending-decision:visible')
    await decision.getByText(label==='验收' ? '验收证据' : /影响分析/).first().waitFor()
    await shot('decision')
    await decision.getByRole('button',{name:'关闭',exact:true}).click()
    await decision.waitFor({state:'hidden'})
    await pending.locator('.dash-row__info').click()
    await page.locator('.issue-dialog .el-tabs__item.is-active').filter({hasText:label}).waitFor()
    console.log('PASS pending',label)
  }
  await page.goto(base+path)
  const dialog = page.locator('.issue-dialog:visible')
  const input = dialog.getByPlaceholder(/用户角色/)
  await input.waitFor()
  await input.focus()
  await page.waitForTimeout(1100)
  await shot('story')
  assert.equal(await page.locator('.driver-popover').count(),0)
  assert.equal(await input.evaluate(e=>getComputedStyle(e).outlineStyle),'none')
  const select = dialog.locator('.issue-fields .el-select').first()
  assert.ok((await select.boundingBox()).width>=92)
  await dialog.getByText('去申请变更').click()
  await dialog.locator('.el-tabs__item.is-active').filter({hasText:'版本与变更'}).waitFor()
  await page.getByRole('dialog',{name:'提交需求变更'}).waitFor()
  console.log('PASS dialog and change shortcut')
  await page.goto(base+path)
  const title = dialog.getByPlaceholder(/用户故事标题/)
  await title.fill('测试草稿，不提交')
  await dialog.getByRole('button',{name:'申请变更',exact:true}).click()
  const change = page.getByRole('dialog',{name:'提交需求变更'})
  await change.waitFor()
  assert.equal(await change.locator('input').first().inputValue(),'测试草稿，不提交')
  console.log('PASS prefilled change')
  await page.goto(base+'/projects')
  await page.getByRole('button',{name:'新建任务'}).first().click()
  const task = dialog.getByPlaceholder('任务标题')
  await task.waitFor()
  await page.waitForTimeout(800)
  assert.ok(await task.evaluate(el=>document.activeElement===el))
  assert.equal(await page.locator('.driver-popover').count(),0)
  assert.ok(!await dialog.locator('.issue-fields').isVisible())
  await task.fill('快速建卡草稿')
  const self = dialog.getByText('指派给我')
  if (await self.isVisible()) {
    await self.click()
    await self.waitFor({state:'hidden'})
    assert.ok((await dialog.locator('.task-form .el-select').innerText()).includes(session.userInfo.username))
  }
  await shot('create')
  await dialog.getByText(/更多选项/).click()
  await dialog.locator('.issue-fields').waitFor()
  assert.equal(await task.inputValue(),'快速建卡草稿')
  await dialog.getByRole('button',{name:'取消',exact:true}).click()
  await page.waitForURL(url=>!url.searchParams.has('create'))
  console.log('PASS project quick create and cleanup')
  await page.setViewportSize({width:390,height:844})
  await page.goto(base+path)
  await input.waitFor()
  await page.waitForTimeout(750)
  await shot('mobile')
  assert.ok(await dialog.evaluate(el=>el.scrollWidth<=el.clientWidth+1))
  await page.setViewportSize({width:1046,height:909})
  await page.goto(base+path+'&tab=reviews')
  await dialog.locator('.el-tabs__item.is-active').filter({hasText:'验收'}).waitFor()
  // 只替换验收列表响应，避免对真实项目提交或打回。
  let submitterId = session.userInfo.id
  await page.route('**/issues/*/reviews', async route=>{
    const response = await route.fetch()
    const json = await response.json()
    json.data = [{id:1,roundNo:1,status:'REJECTED',submitterId,submitterName:'QA',
      completionNote:'上轮说明',evidenceUrls:['https://example.org/qa'],submittedAt:'2026-12-28T12:00:00'}]
    await route.fulfill({response,json})
  })
  for (const mine of [true,false]) {
    if (!mine) submitterId = -1
    await page.goto(base+path+'&tab=reviews')
    await dialog.getByText('上轮说明').waitFor()
    await dialog.locator('.review-panel__header button').click()
    const review = page.getByRole('dialog',{name:'提交任务验收'})
    await review.waitFor()
    const reuse = review.getByText('复用上次说明和证据')
    assert.equal(await reuse.count(),mine ? 1 : 0)
    if (mine) {
      await reuse.click()
      assert.equal(await review.locator('textarea').first().inputValue(),'上轮说明')
      assert.equal(await review.locator('textarea').last().inputValue(),'https://example.org/qa')
      assert.equal(await reuse.count(),0)
    }
  }
  console.log('PASS review draft reuse and submitter isolation (mock list)')
  await page.goto(base+path.split('?')[0])
  await page.locator('.driver-popover').waitFor()
  console.log('PASS review tab and normal onboarding')
  assert.deepEqual(errors,[])
  console.log('PASS mobile and console')
} catch(e) {
  await shot('error')
  console.log(page.url(),errors)
  throw e
} finally {await browser.close()}
