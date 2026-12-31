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
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/risks-'+name+'.png',animations:'disabled'})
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
  const project = path.split('/board')[0]
  const id = project.split('/').pop()
  const url = base + project
  const panel = page.locator('.risks')
  const metric = label => panel.locator('.metrics button').filter({hasText:label})
  const detail = panel.locator('.detail')
  const board = (await (await page.request.get(base+'/api/board/'+id, {headers:{Authorization:'Bearer '+session.token}})).json()).data
  assert.ok(Array.isArray(board.pendingReviewIssueIds))
  await page.goto(url)
  await panel.waitFor()
  await page.waitForLoadState('networkidle')
  await shot('desktop')
  if (board.pendingReviewIssueIds.length) {
    await metric('待验收').click()
    await detail.locator('a').first().click()
    await page.locator('[role=tab][aria-selected=true]').filter({hasText:'验收'}).waitFor()
    await shot('review')
    console.log('real review tab opened')
    await page.goto(url)
    await panel.waitFor()
  }
  const source = board.columns.flatMap(c=>c.issues).find(i=>i.id===Number(path.split('=')[1]))
  assert.ok(source)
  const issue = (n,extra={}) => ({...source,id:n,issueKey:'QA-'+n,assigneeId:12,status:'TODO',dependencies:null,dueDate:'2000-01-01',...extra})
  let failed = false
  let empty = false
  const respond = (route,data) => route.fulfill({json:{code:200,data}})
  await page.route('**/api/board/'+id,r=>respond(r,{...board,pendingReviewIssueIds:empty?[]:[2],
    columns:[{...board.columns[0],issues:empty?[]:[issue(1,{dependencies:'[2,2,3,99]'}),issue(2),issue(3,{status:'DONE'}),issue(4,{assigneeId:null,dueDate:null})]}]}))
  await page.route('**/api/sprints/project/'+id,r=>respond(r,empty?[]:[{id:112233,name:'QA',status:'ACTIVE'}]))
  await page.route('**/api/sprints/112233/burndown',r=>respond(r,{points:[]}))
  await page.route('**/api/sprints/112233/health',r=>failed ? r.fulfill({json:{code:500,message:'模拟迭代加载失败'}}) : respond(r,{sprintName:'QA',estimatedDelayDays:3,healthLevel:'WATCH',riskReasons:['进度落后'],timeProgress:80,workProgress:30}))
  await page.reload()
  await metric('3 天').waitFor()
  assert.match(await metric('已逾期').innerText(),/2/)
  await metric('受阻').click()
  assert.equal(await detail.locator('a').count(),2)
  assert.equal(await detail.locator('a').last().getAttribute('href'),project+'/board?issue=2')
  await metric('高负载').click()
  await detail.locator('summary').click()
  assert.equal(await detail.locator('a').count(),2)
  await metric('待验收').click()
  assert.equal(await detail.locator('.info').getAttribute('href'),project+'/board?issue=2&tab=reviews')
  await metric('预计延期').click()
  assert.match(await detail.innerText(),/进度落后/)
  assert.equal(await detail.locator('a').getAttribute('href'),project+'/sprints')
  await page.setViewportSize({width:390,height:844})
  await panel.scrollIntoViewIfNeeded()
  await shot('mobile')
  assert.ok(await panel.evaluate(el=>el.scrollWidth<=el.clientWidth+1))
  failed=true
  await panel.getByRole('button',{name:'刷新概览'}).click()
  await metric('加载失败').waitFor()
  await metric('预计延期').click()
  assert.match(await detail.innerText(),/刷新概览/)
  assert.match(await metric('受阻').innerText(),/1/)
  failed=false
  await panel.getByRole('button',{name:'刷新概览'}).click()
  await metric('3 天').waitFor()
  empty=true
  await panel.getByRole('button',{name:'刷新概览'}).click()
  await metric('无迭代').waitFor()
  assert.match(await detail.innerText(),/暂无/)
  assert.deepEqual(errors,[])
  console.log('delivery risks passed')
} finally {
  await browser.close()
}
