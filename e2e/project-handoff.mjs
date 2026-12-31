// 仅登录和读取项目使用本地服务，工作项、变更和验收写入由浏览器模拟。
import { createRequire } from 'node:module'
import assert from 'node:assert/strict'
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const base = process.env.MIMO_TEST_BASE
const path = process.env.MIMO_STORY_PATH
assert.ok(base && /^\/projects\/\d+\/board\?issue=\d+$/.test(path))
const browser = await chromium.launch()
const page = await browser.newPage({ viewport:{width:1046,height:909}, reducedMotion:'reduce' })
page.setDefaultTimeout(10000)
const errors = []
page.on('pageerror', e=>errors.push(e.message))
page.on('console', m=>{if(m.type()==='error') errors.push(m.text())})
const shot = async name => {
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/handoff-'+name+'.png',animations:'disabled'})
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
  const project = path.split('/board')[0]
  const projectId = Number(project.split('/').pop())
  const read = async suffix => (await (await page.request.get(base+'/api'+suffix,{headers:{Authorization:'Bearer '+session.token}})).json()).data
  const info = await read(project)
  const members = await read(project+'/members')
  let projects=0, uploads=0, generations=0
  await page.route('**/api/projects',r=>{
    if(r.request().method()!=='POST') return r.continue()
    projects++
    return reply(r,{id:projectId})
  })
  await page.route('**/api/attachments/upload',r=>reply(r,{},++uploads===1?500:200))
  await page.route('**/api/reports/generate',r=>{generations++;return reply(r,{})})
  await page.goto(base+'/teams/'+info.teamId+'?action=project')
  const creator=page.locator('.project-creator')
  await creator.locator('input').first().fill('QA Sprint')
  await click(creator,'创建并建卡')
  await title.waitFor()
  assert.equal(projects,1)
  assert.ok(page.url().includes(project+'/board?create=1'))
  await click(dialog,'取消')
  await page.goto(root)
  await page.getByRole('tab',{name:'成员',exact:true}).click()
  const member = members.find(m=>!m.owner) || members[0]
  const row=page.locator('.members__table .el-table__row').filter({has:page.getByText(member.username,{exact:true})}).first()
  await click(row,'派发任务')
  await title.fill('第一条')
  const sprint=dialog.locator('.issue-placement .el-select')
  await sprint.click()
  await page.locator('.el-select-dropdown__item:visible').first().click()
  await dialog.locator('.file-zone input').setInputFiles({name:'a.txt',mimeType:'text/plain',buffer:Buffer.from('QA')})
  await shot('first')
  await click(dialog,'创建并继续')
  await click(dialog,'重试上传')
  await title.waitFor()
  assert.equal(await title.inputValue(),'')
  assert.equal(creates.length,1)
  assert.equal(uploads,2)
  assert.equal(creates[0].assigneeId,member.userId)
  assert.ok(creates[0].sprintId)
  assert.ok(await title.evaluate(el=>el===document.activeElement))
  await title.fill('第二条')
  await page.setViewportSize({width:390,height:844})
  await page.locator('.el-message--error').waitFor({state:'hidden'})
  await shot('phone')
  await click(dialog,'创建')
  await dialog.waitFor({state:'hidden'})
  assert.equal(creates.length,2)
  assert.equal(creates[1].assigneeId,member.userId)
  assert.equal(creates[1].sprintId,creates[0].sprintId)
  assert.equal(uploads,2)
  await page.setViewportSize({width:1046,height:909})
  await click(page,'新建工作项')
  await title.fill('常规入口')
  await click(dialog,'创建')
  await dialog.waitFor({state:'hidden'})
  assert.ok(!creates[2].assigneeId && !creates[2].sprintId)
  console.log('PASS project, member assignment, attachment retry, continue and reset')
  const url = '**/api/issues/'+path.split('issue=')[1]
  let done=false
  await page.route(url,async r=>{
    const res=await r.fetch()
    const json=await res.json()
    json.data.status=done?'DONE':'IN_PROGRESS'
    return r.fulfill({response:res,json})
  })
  await page.goto(base+path)
  await dialog.locator('.next-step').waitFor()
  const status=dialog.locator('.el-form-item').filter({hasText:/^状态/}).locator('.el-select').first()
  await status.click()
  await page.locator('.el-select-dropdown__item:visible').filter({hasText:'已完成'}).first().click()
  await dialog.getByText('状态尚未保存').waitFor()
  assert.equal(await dialog.getByText('起草报告').count(),0)
  done=true
  await page.reload()
  await click(dialog,'起草报告')
  const draft=page.getByRole('dialog',{name:'生成报告'})
  await draft.waitFor()
  await shot('draft')
  await click(draft,'取消')
  await page.reload()
  await page.waitForLoadState('networkidle')
  assert.ok(!await draft.isVisible())
  assert.equal(generations,0)
  assert.deepEqual(errors,[])
  console.log('PASS unsaved status guard and explicit draft confirmation')
} catch(error) {
  await shot('failure')
  throw error
} finally {await browser.close()}
