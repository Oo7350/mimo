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
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/detail-'+name+'.png',animations:'disabled'})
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
  const related = []
  page.on('request',req=>{
    if (/\/(comments|attachments)\/issue\//.test(req.url())) related.push(req.url())
  })
  const id = path.split('issue=')[1]
  const dialog = page.locator('.issue-dialog:visible')
  const body = dialog.locator(':scope > .el-dialog__body')
  const footer = dialog.locator(':scope > .el-dialog__footer')
  const tab = name=>dialog.getByRole('tab',{name,exact:true})
  for (const endpoint of ['issues','comments/issue','attachments/issue']) {
    await page.route('**/api/'+endpoint+'/'+id,route=>route.fulfill({json:{
      code:500,message:'模拟加载失败 '+endpoint
    }}),{times:1})
  }
  await page.goto(base+path)
  await dialog.getByText('重新加载').click()
  const title = dialog.getByPlaceholder(/用户故事标题/)
  await title.waitFor()
  await title.fill('未提交的测试标题')
  await dialog.locator('.issue-dialog__gantt-title').click()
  const deps = dialog.getByPlaceholder(/逗号分隔/)
  await deps.fill('21,22')
  await body.evaluate(el=>el.scrollTop=el.scrollHeight)
  await page.waitForTimeout(200)
  assert.equal(related.length,0)
  await shot('bottom')
  assert.ok(await dialog.evaluate(el=>{
    const rect = sel=>el.querySelector(sel).getBoundingClientRect()
    return rect('.el-dialog__footer').bottom<=innerHeight &&
      rect('.el-tabs__header').top>=rect('.el-dialog__header').bottom-2
  }))
  for(const name of ['评论','附件']) {
    await tab(name).click()
    await dialog.getByText(name+'加载失败',{exact:false}).first().waitFor()
    await dialog.getByRole('button',{name:'重试',exact:true}).click()
    await dialog.getByRole('button',{name:'重试',exact:true}).waitFor({state:'hidden'})
    assert.equal(await body.evaluate(el=>el.scrollTop),0)
    assert.equal(await footer.getByText('申请变更').count(),0)
  }
  assert.equal(related.length,4)
  await footer.getByText('返回未保存的修改').click()
  assert.equal(await title.inputValue(),'未提交的测试标题')
  assert.equal(await deps.inputValue(),'21,22')
  await dialog.locator('.issue-dialog__gantt-title').click()
  await deps.waitFor({state:'hidden'})
  assert.ok((await dialog.locator('.schedule-summary').innerText()).includes('有前置任务'))
  console.log('PASS retry, sticky controls, schedule summary and draft')
  await page.locator('.el-message--error').first().waitFor({state:'hidden'})
  await body.evaluate(el=>el.scrollTop=0)
  for (const width of [390, 320]) {
    await page.setViewportSize({width,height:720})
    await page.waitForTimeout(350)
    await shot('tabs-'+width)
    assert.ok(await dialog.evaluate(el=>{
      const r=el.getBoundingClientRect()
      return [...el.querySelectorAll('.issue-dialog__tabs > .el-tabs__header .el-tabs__item')].every(tab=>{
        const b=tab.getBoundingClientRect()
        return b.left>=r.left && b.right<=r.right && tab.scrollWidth<=tab.clientWidth+1
      }) && r.bottom<=innerHeight && el.scrollWidth<=el.clientWidth+1
    }))
    await tab('验收').click()
    await dialog.locator('.review-panel').waitFor()
    await tab('基本信息').click()
  }
  await page.setViewportSize({width:1046,height:768})
  await page.addInitScript(()=>sessionStorage.setItem('mimo_tour_session_board','1'))
  await page.goto(base+path.split('?')[0])
  for (const type of ['task','bug']) {
    if (type==='bug') await page.locator('.board__tab').nth(1).click()
    await page.locator('.'+type+'-card:visible').first().click()
    await dialog.locator('.'+type+'-form').waitFor()
    assert.ok(await dialog.evaluate(el=>el.getBoundingClientRect().bottom<=innerHeight))
    if (type==='bug') {
      const status = dialog.locator('.bug-form .el-select').nth(1)
      assert.match(await status.innerText(),/新建|已确认|修复中|已解决|已验证|已关闭|重新打开/)
      await status.click()
      await page.locator('.el-select-dropdown__item.is-disabled.is-selected:visible').first().waitFor()
      await page.keyboard.press('Escape')
    }
    await shot(type)
    await dialog.locator('.el-dialog__headerbtn').click()
    await dialog.waitFor({state:'hidden'})
  }
  assert.deepEqual(errors,[])
  console.log('PASS phone tabs and console')
} catch(e) {
  await shot('error')
  console.log(page.url(),errors)
  throw e
} finally {await browser.close()}
