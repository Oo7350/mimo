// 读取演示项目与迭代，模拟审批列表及验收记录。所有决定在确认前取消。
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
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/review-'+name+'.png',animations:'disabled'})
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
  await page.route('**/api/approvals/pending', r=>r.fulfill({json:{code:200,data:[
    {id:441,title:'同名申请',requesterId:35,teamId:8,targetType:'PROJECT_CREATE',createdAt:'2026-12-01T12:00:00'},
    {id:442,title:'同名申请',requesterUsername:'申请测试',teamName:'测试团队',targetType:'PROJECT_DELETE',createdAt:'2026-12-01T12:00:00'},
  ]}}))
  let writes=0
  await page.route('**/api/approvals/*/*',r=>{
    if(r.request().method()==='GET') return r.continue()
    writes++
    return r.fulfill({json:{code:409,message:'不应写入'}})
  })
  await page.goto(base+'/admin/approvals?id=441')
  await page.locator('.approval-row--highlight').getByText('#441',{exact:true}).waitFor()
  const search=page.getByPlaceholder('搜索编号、请求、申请人、团队或类型')
  await search.fill('#441')
  assert.equal(await page.locator('.decision').count(),1)
  await button('通过').click()
  const box=page.locator('.el-message-box')
  await box.getByText(/申请人 #35/).waitFor()
  await box.getByRole('button',{name:'取消'}).click()
  await search.fill('')
  await page.locator('.approval-search .el-select').click()
  await page.getByRole('option',{name:'删除项目'}).click()
  assert.equal(await page.locator('.decision').count(),1)
  await button('拒绝').click()
  await box.getByText(/#442/).waitFor()
  await box.getByRole('button',{name:'取消'}).click()
  assert.equal(writes,0)
  console.log('PASS approval ID, highlight, filter and cancel both decisions')

  let failed=false
  await page.route('**/api/issues/'+path.split('=')[1]+'/reviews',r=>{
    if(r.request().method()!=='GET') writes++
    if(!failed){
      failed=true
      return r.fulfill({json:{code:500,message:'模拟验收读取失败'}})
    }
    return r.fulfill({json:{code:200,data:[{id:801,status:'APPROVED',roundNo:1,evidenceUrls:[],submitterName:'演示成员',completionNote:'已自测'}]}})
  })
  await page.goto(base+path)
  await page.getByText(/验收记录加载失败/).first().waitFor()
  assert.equal(await page.locator('.next-step').count(),0)
  assert.equal(await page.locator('.el-message--error').count(),1)
  await page.locator('.issue-dialog .el-alert').getByText('重试').click()
  await page.locator('.next-step').getByRole('button',{name:'标记完成',exact:true}).waitFor()
  await page.getByRole('tab',{name:'验收',exact:true}).click()
  await button('发起新一轮验收').click()
  await dialog('提交任务验收').getByText('取消').click()
  assert.equal(writes,0)
  console.log('PASS review failure, retry, next action, cancel new round')
  await page.goto(base+path.split('/board')[0]+'/sprints')
  const filters=page.locator('.phase-filter')
  await filters.getByRole('button',{name:/规划中/}).click()
  await page.locator('.sprint-card--active .sprint-card__status').filter({hasText:'规划中'}).waitFor()
  await filters.getByRole('button',{name:/全部/}).click()
  await page.locator('.phase-jump').click()
  const option=page.getByRole('option').last()
  const title=(await option.innerText()).trim()
  await option.click()
  await page.locator('.sprint-card--active').getByText(title,{exact:true}).waitFor()
  await page.setViewportSize({width:390,height:844})
  await page.waitForTimeout(600)
  await shot('mobile-sprint')
  assert.ok(await page.locator('.sprint-card--active').evaluate(el=>{
    const card=el.getBoundingClientRect(), list=el.parentElement.getBoundingClientRect()
    return card.left>=list.left-1 && card.right<=list.right+1
  }))
  assert.ok(await page.locator('.sprint-page__grid').evaluate(e=>e.scrollWidth<=e.clientWidth+1))
  assert.deepEqual(errors,[])
  console.log('PASS filter and jump to sprint, phone width and console')
} finally {await browser.close()}
