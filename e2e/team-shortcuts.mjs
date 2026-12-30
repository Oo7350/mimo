// 使用演示管理员。项目与迭代写入在浏览器内拦截，邀请只测试搜索。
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
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/team-'+name+'.png',animations:'disabled'})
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
  const button = name => page.getByRole('button',{name,exact:true}).first()
  const dialog = name => page.getByRole('dialog',{name,exact:true})
  const teams = (await (await page.request.get(base+'/api/teams/my',{headers:{Authorization:'Bearer '+session.token}})).json()).data
  assert.ok(teams.length)
  let selection = teams
  await page.route('**/api/teams/my',route=>route.fulfill({json:{code:200,data:selection}}))
  for (const count of [0,1,2]) {
    selection = count===2 ? [teams[0],{...teams[0],id:-1,name:'备选团队'}] : teams.slice(0,count)
    await page.goto(base+'/projects')
    await button('创建项目').click()
    if (!count) {
      await dialog('创建团队').getByText(/项目需要归属团队/).waitFor()
      continue
    }
    if (count===2) {
      await dialog('在哪个团队创建项目？').locator('.el-select').click()
      await page.locator('.el-select-dropdown__item:visible').first().click()
    }
    await dialog('创建项目').waitFor()
    await page.waitForURL(url=>!url.searchParams.has('action'))
  }
  const project = dialog('创建项目')
  const name = project.getByPlaceholder(/Mimo敏捷管理/)
  const key = project.getByPlaceholder('如: MIMO',{exact:true})
  await name.fill('Mobile Design')
  assert.equal(await key.inputValue(),'MD')
  await key.fill('APP')
  await name.fill('Mobile Redesign')
  assert.equal(await key.inputValue(),'APP')
  await project.getByText('恢复自动生成').click()
  assert.equal(await key.inputValue(),'MR')
  await key.fill('APP')
  await project.getByText('Kanban · 看板').click()
  assert.ok(await project.locator('input[value=KANBAN]').isChecked())
  await project.getByText('APP-1').waitFor()
  await shot('project')
  let writes = 0
  let applications = 0
  await page.route('**/api/approvals',route=>{
    applications++
    return route.fulfill({json:{code:409,message:'模拟申请失败'}})
  })
  await page.route('**/api/projects',route=>{
    writes++
    return route.fulfill({json:writes===1 ? {code:409,message:'测试项目 Key 已被占用'} : {code:403,message:'模拟团队权限变化'}})
  })
  await project.getByRole('button',{name:'创建',exact:true}).click()
  await page.getByText('测试项目 Key 已被占用').first().waitFor()
  assert.equal(await project.locator('input').first().inputValue(),'Mobile Redesign')
  assert.equal(writes,1)
  assert.equal(await page.locator('.el-message--error').count(),1)
  await project.getByRole('button',{name:'创建',exact:true}).click()
  const apply = project.getByRole('button',{name:'提交申请',exact:true})
  await apply.waitFor()
  assert.equal(applications,0)
  await apply.click()
  await page.getByText('模拟申请失败').first().waitFor()
  assert.equal(applications,1)
  assert.equal(await key.inputValue(),'APP')
  console.log('PASS team routing, key suggestion, conflict and approval failure retain draft')
  await page.goto(base+'/teams')
  await button('邀请成员').click()
  const invite = dialog('邀请成员')
  await invite.locator('input').first().fill(session.userInfo.username)
  await page.locator('.el-select-dropdown__item.is-disabled:visible').filter({hasText:'已加入'}).first().waitFor()
  assert.ok(await page.locator('.td-grid').evaluate(el=>el.scrollWidth<=el.clientWidth+1))
  await shot('invite')
  console.log('PASS existing member disabled')
  await page.goto(base+path.split('/board')[0]+'/sprints')
  await button('新建 Sprint').click()
  const sprint = dialog('新建 Sprint')
  await sprint.getByText('今天起两周').click()
  const dates = sprint.locator('.el-range-input')
  const duration = async()=> (Date.parse(await dates.last().inputValue())-Date.parse(await dates.first().inputValue()))/86400000+1
  assert.equal(await duration(),14)
  const sprintName = sprint.getByPlaceholder('例如：Sprint 12')
  assert.match(await sprintName.inputValue(),/^Sprint [0-9]+$/)
  await sprintName.fill('保留自定名称')
  await sprint.getByText('今天起一周').click()
  assert.equal(await duration(),7)
  if (await sprint.getByText('接上期两周').isVisible()) {
    await sprint.getByText('接上期两周').click()
    assert.equal(await duration(),14)
  }
  assert.equal(await sprintName.inputValue(),'保留自定名称')
  await sprint.locator('.schedule-note').getByText(/14 天/).waitFor()
  await shot('sprint')
  const listUrl = '**/api/sprints/project/'+path.split('/')[2]
  const prior = (await (await page.request.get(base+'/api/sprints/project/'+path.split('/')[2],{headers:{Authorization:'Bearer '+session.token}})).json()).data
  assert.ok(prior.length>=2)
  const active = (prior.find(s=>s.status==='ACTIVE') || prior[0]).id
  const alternative = prior.find(s=>s.id!==active)
  let created
  await page.route('**/api/sprints',route=>{
    created = {...alternative,...route.request().postDataJSON(),status:'PLANNING'}
    return route.fulfill({json:{code:200,data:created}})
  })
  await page.route(listUrl,route=>route.fulfill({json:{code:200,data:[...prior.filter(s=>s.id!==alternative.id),created]}}))
  await sprint.getByRole('button',{name:'创建',exact:true}).click()
  await page.locator('.sprint-card--active').filter({hasText:'保留自定名称'}).waitFor()
  await page.locator('.health-metrics').first().waitFor()
  assert.ok(await page.locator('.sprint-page__grid').evaluate(el=>el.scrollWidth<=el.clientWidth+1))
  await page.waitForTimeout(900)
  assert.equal(await page.locator('.driver-popover').count(),0)
  await shot('selected')
  console.log('PASS sprint dates, name, simulated creation, selection and console')
  assert.deepEqual(errors,[])
} catch(e) {
  await shot('error')
  console.log(page.url(),errors)
  throw e
} finally {await browser.close()}
