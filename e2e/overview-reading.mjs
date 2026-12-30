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
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/overview-'+name+'.png',animations:'disabled'})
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
  await page.addInitScript(()=>{for(const n of ['board','sprint','collab'])sessionStorage.setItem('mimo_tour_session_'+n,'1')})
  const project=base+path.split('/board')[0]
  const team=Number(process.env.MIMO_TEAM_ID || 1)
  assert.ok(Number.isInteger(team) && team>0)
  let transfers=0
  // 绝不发送真实权限变更。
  await page.route('**/api/teams/**',route=>{
    const req=route.request()
    if(req.method()==='GET')return route.continue()
    assert.equal(new URL(req.url()).pathname,'/api/teams/'+team+'/transfer-owner')
    assert.equal(req.method(),'PUT')
    transfers++
    return route.fulfill({json:{code:200,data:null}})
  })
  await page.goto(base+'/teams/'+team)
  await page.locator('.td-member').first().waitFor()
  const search=page.getByLabel('搜索团队成员')
  await search.fill('nonexistent-member-932881')
  await button('清空筛选').click()
  await search.fill('zhangsan')
  const manage=button('管理 zhangsan')
  for(const choice of ['取消','确定转让']){
    await manage.click()
    await page.getByRole('menuitem',{name:'转让群主'}).click()
    await page.locator('.el-message-box').getByRole('button',{name:choice}).click()
    if(choice==='取消')assert.equal(transfers,0)
  }
  await page.getByText('转让群主成功').first().waitFor()
  assert.equal(transfers,1)
  await search.clear()
  await shot('members')
  console.log('PASS member search, empty state, simulated transfer cancel and confirm')
  await page.goto(project)
  const filters=page.locator('.due-filter button')
  await filters.first().waitFor()
  const counts=(await filters.locator('b').allTextContents()).map(Number)
  assert.equal(counts[0],counts[1]+counts[2])
  for(const n of [1,2,0]){
    await filters.nth(n).click()
    assert.equal(await page.locator('.ov-task').count(),counts[n])
  }
  await page.setViewportSize({width:390,height:844})
  await page.waitForTimeout(500)
  await shot('phone')
  assert.ok(await page.locator('.stat-pill').evaluateAll(els=>els.every(e=>e.scrollWidth<=e.clientWidth+1)))
  console.log('PASS due groups',counts)
  await page.setViewportSize({width:1046,height:909})
  await page.goto(project+'/reports')
  await page.locator('.report-entry').first().waitFor()
  await page.getByRole('tab',{name:'数据看板'}).click()
  await page.locator('.distribution').first().waitFor()
  await page.waitForTimeout(900)
  await shot('live-stats')
  let loads=0
  await page.route('**/api/reports/stats/*',route=>{
    loads++
    if(loads===1)return route.fulfill({json:{code:500,message:'统计模拟失败'}})
    const empty=loads===2
    return route.fulfill({json:{code:200,data:{
      statusOverview:empty?{totalCount:0}:{totalCount:10,todoCount:2,inProgressCount:3,doneCount:5},
      typeDistribution:[{label:'任务',count:empty?0:10}],
      weeklyActivity:empty?[]:[{date:'2026-12-28',created:3,updated:4},{date:'2026-12-29',created:1,updated:2}],
      memberDistribution:empty?[]:[{username:'test',count:5}],
      weeklyCompleted:empty?[]:[{date:'2026-12-29',count:5}],
      sprintVelocity:empty?[]:[{sprintName:'本周',totalPoints:12,completedPoints:9}]
    }}})
  })
  await button('刷新数据').click()
  await button('重试').click()
  await page.getByText('共 0 项',{exact:true}).waitFor()
  await page.locator('.no-activity').waitFor()
  await button('刷新数据').click()
  await page.locator('.stats-chart canvas').nth(3).waitFor()
  for (const width of [390,1046]){
    await page.setViewportSize({width,height:844})
    await page.waitForTimeout(650)
    assert.ok(await page.locator('.stats-chart canvas').evaluateAll(nodes=>nodes.length>=4 && nodes.every(n=>n.clientWidth>0 && Math.abs(n.clientWidth-n.closest('.stats-chart').clientWidth)<2)))
  }
  await page.getByRole('tab',{name:'报告列表'}).click()
  await page.getByRole('tab',{name:'数据看板'}).click()
  await page.locator('.stats-chart canvas').nth(3).waitFor()
  assert.deepEqual(errors,[])
  console.log('PASS real stats, simulated failure, retry, zero, charts, resize and tab switch')
}finally{await browser.close()}
