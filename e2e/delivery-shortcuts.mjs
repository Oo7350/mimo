// 仅登录和读取项目使用本地服务，工作项、变更和验收写入由浏览器模拟。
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
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/delivery-'+name+'.png',animations:'disabled'})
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
    for (const topic of ['welcome','collab','board']) sessionStorage.setItem('mimo_tour_session_'+topic,'1')
  },session.token)
  const root = base+path.split('/board')[0]
  const reply = (route,data,code=200)=>route.fulfill({json:{code,data,message:code===200?'ok':'测试上传失败'}})
  const creates = []
  const dialog = page.locator('.issue-dialog')
  const title = dialog.locator('input[type=text]').first()
  const click = (scope, name) => scope.getByRole('button',{name,exact:true}).first().click()
  await page.route('**/api/issues', route=>{
    if(route.request().method() !== 'POST') return route.continue()
    creates.push(route.request().postDataJSON())
    return reply(route,{id:810})
  })
  await page.goto(root+'/sprints')
  const card = page.locator('.sprint-card').filter({hasText:'新建工作项'}).first()
  await click(card,'新建工作项')
  const name = await dialog.locator('.issue-placement span').first().innerText()
  assert.ok((await card.innerText()).includes(name))
  await title.fill('迭代内建卡')
  await shot('sprint')
  await click(dialog,'创建')
  await dialog.waitFor({state:'hidden'})
  assert.ok(creates[0].sprintId)
  await page.goto(root+'/board?create=1')
  const select = dialog.locator('.issue-placement .el-select')
  await select.click()
  await page.locator('.el-select-dropdown__item:visible').filter({hasText:name}).first().click()
  await title.fill('看板指定迭代')
  await click(dialog,'创建')
  await dialog.waitFor({state:'hidden'})
  assert.equal(creates.length,2)
  assert.equal(creates[1].sprintId, creates[0].sprintId)
  console.log('PASS create from sprint and board')
  const url = '**/api/issues/'+path.split('issue=')[1]
  const criteria = [{id:'a',text:'验证导出文件',done:false}]
  let review
  await page.route(url,async route=>{
    const res=await route.fetch()
    const json=await res.json()
    json.data.acceptanceCriteria=criteria
    return route.fulfill({response:res,json})
  })
  await page.route(url+'/reviews',route=>{
    if(route.request().method()==='POST'){
      review=route.request().postDataJSON()
      return reply(route,{id:1})
    }
    return reply(route,[])
  })
  await page.route(url+'/change-requests',route=>reply(route,[]))
  await page.goto(base+path)
  await title.fill('保留编辑中的标题')
  const tab = name=>dialog.getByRole('tab',{name,exact:true}).click()
  await tab('验收')
  await click(dialog.locator('.review-panel'),'提交验收')
  const panel=page.getByRole('dialog',{name:'提交任务验收'})
  const note=panel.locator('textarea').first()
  await note.fill('手工验证')
  await click(panel,'将标准追加到完成说明')
  assert.equal(await note.inputValue(),'手工验证\n• 验证导出文件')
  assert.ok(await panel.getByText('已写入完成说明').isDisabled())
  await shot('review')
  await click(panel,'提交验收')
  await panel.waitFor({state:'hidden'})
  assert.equal(review.completionNote,'手工验证\n• 验证导出文件')
  await tab('基本信息')
  assert.equal(await title.inputValue(),'保留编辑中的标题')
  await tab('版本与变更')
  await click(dialog.locator('.governance-panel'),'申请变更')
  await page.locator('.change-preview summary').click()
  await page.locator('.change-preview span').filter({hasText:'保留编辑中的标题'}).first().waitFor()
  await shot('changes')
  await page.setViewportSize({width:390,height:844})
  const box=await page.locator('.issue-submission:visible .el-dialog__footer').boundingBox()
  assert.ok(box && box.y+box.height<=844 && box.x>=0 && box.x+box.width<=390)
  await shot('phone')
  await page.route(url+'/change-requests',route=>{
    if(route.request().method()==='POST') change=route.request().postDataJSON()
    return reply(route,[])
  })
  let change
  const changePanel=page.getByRole('dialog',{name:'提交需求变更'})
  await changePanel.locator('textarea').first().fill('修正标题')
  const refreshed=page.waitForResponse(response=>response.url().endsWith('/api/issues/'+path.split('issue=')[1]))
  await click(changePanel,'提交审批')
  await refreshed
  await changePanel.waitFor({state:'hidden'})
  assert.deepEqual(change.proposedChanges,{title:'保留编辑中的标题'})
  assert.deepEqual(errors,[])
  console.log('PASS review, unsaved title and change preview')
} finally {
  if(errors.length) console.log(errors)
  await page.unrouteAll({behavior:'wait'})
  await browser.close()
}
