// 审批、验收写入仅由浏览器本地模拟。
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
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/pending-'+name+'.png',animations:'disabled'})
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
  const button = (root,name)=>root.getByRole('button',{name,exact:true})
  const panel = page.locator('#dash-pending')
  const dialog = page.locator('.pending-decision:visible')
  const prompt = page.locator('.el-message-box:visible')
  const confirm = name=>button(prompt,name).click()
  const issueId = Number(path.split('issue=')[1])
  const id = 77001
  const data = {id,issueId,issueKey:'QA-1',issueTitle:'登录流程回归',projectName:'示例团队',projectId:Number(path.split('/')[2])}
  const reply = (route,data)=>route.fulfill({json:{code:200,data}})
  let changes = [{...data,kind:'CHANGE'}]
  let reviews = [{...data,kind:'REVIEW'}]
  let impactFailed = true
  let canApprove = false
  let conflict = false
  let requests = [{id:8,teamName:'产品组',title:'新建项目',targetType:'PROJECT_CREATE',requesterUsername:'QA',createdAt:'2026-12-01T00:00:00'}]
  const writes = []
  await page.route('**/api/**',async route=>{
    const req = route.request()
    const url = new URL(req.url()).pathname.slice(4)
    if (req.method()==='PUT' || req.method()==='DELETE' || (req.method()==='POST' && /approvals|issue-reviews|issue-change-requests/.test(url))) {
      writes.push([url,req.postData()])
      if(url==='/issue-change-requests/'+id+'/approve') changes=[]
      if(url==='/issue-reviews/'+id+'/reject') reviews=[]
      if(url==='/approvals/8/approve') requests=[]
      return reply(route,null)
    }
    if(url==='/workbench/my') {
      const response = await route.fetch()
      const json = await response.json()
      Object.assign(json.data,{pendingChangeReviews:changes,pendingTaskReviews:reviews})
      return route.fulfill({response,json})
    }
    if(url==='/issues/'+issueId+'/change-requests') return reply(route,[{...data,canApprove,status:'PENDING',versionConflict:conflict,applicantName:'产品经理',baseVersion:3,changeReason:'调整交付范围',diffs:[{field:'storyPoints',before:3,after:5}]}])
    if(url==='/issue-change-requests/'+id+'/impact' && impactFailed) {
      impactFailed=false
      return route.fulfill({json:{code:500,message:'模拟影响分析失败'}})
    }
    if(url==='/issue-change-requests/'+id+'/impact') return reply(route,{requestId:id,issueId,riskLevel:'HIGH',affectedIssueCount:2,completedTaskCount:1,workloadDelta:2,riskReasons:['存在返工风险'],affectedIssues:[]})
    if(url==='/issues/'+issueId+'/reviews') return reply(route,[{...data,roundNo:2,submitterId:-1,status:'PENDING',submitterName:'张三',completionNote:'已回归登录流程',evidenceUrls:['https://example.org/qa']}])
    if(url==='/approvals/pending') return reply(route,requests)
    return route.continue()
  })
  await page.goto(base)
  const inspect = async()=>{
    await button(panel,'审阅变更').click()
    await dialog.getByText('存在返工风险').waitFor()
  }
  await button(panel,'审阅变更').click()
  await button(dialog,'重试').waitFor()
  assert.equal(await button(dialog,'通过').count(),0)
  await button(dialog,'重试').click()
  await dialog.getByText('存在返工风险').waitFor()
  assert.equal(await button(dialog,'通过').count(),0)
  await button(dialog,'关闭').click()
  canApprove=true
  conflict=true
  await inspect()
  assert.ok(await button(dialog,'通过').isDisabled())
  await button(dialog,'关闭').click()
  conflict=false
  await inspect()
  await shot('change')
  await button(dialog,'通过').click()
  await confirm('取消')
  assert.equal(writes.length,0)
  await button(dialog,'通过').click()
  await confirm('通过')
  await button(panel,'查看证据').click()
  await dialog.getByText('已回归登录流程').waitFor()
  assert.equal(await dialog.locator('a').getAttribute('href'),'https://example.org/qa')
  await page.setViewportSize({width:390,height:844})
  await shot('review')
  assert.ok(await dialog.evaluate(el=>el.scrollWidth<=el.clientWidth+1))
  await button(dialog,'打回').click()
  await confirm('打回')
  await prompt.getByText('打回原因不能为空').waitFor()
  assert.equal(writes.length,1)
  await prompt.locator('input').fill('请补充截图')
  await confirm('打回')
  await panel.getByText('暂无待审批或待验收事项').waitFor()
  assert.equal(new URL(page.url()).pathname,'/')
  assert.deepEqual(writes.map(w=>w[0]),['/issue-change-requests/'+id+'/approve','/issue-reviews/'+id+'/reject'])
  assert.equal(JSON.parse(writes[1][1]).note,'请补充截图')
  console.log('PASS pending permissions, version conflict, cancel, evidence, rejection, refresh')
  await page.setViewportSize({width:1046,height:909})
  await page.goto(base+'/admin/approvals')
  const input=page.locator('.approval-search input')
  await input.fill('没有匹配')
  await page.getByText('无匹配结果，清空搜索').click()
  await input.fill('产品组')
  const accept = button(page.locator('.approval-page'),'通过').first()
  await accept.click()
  await confirm('取消')
  assert.equal(writes.length,2)
  await accept.click()
  await confirm('通过')
  await input.waitFor({state:'hidden'})
  assert.equal(writes.length,3)
  assert.equal(writes[2][0],'/approvals/8/approve')
  assert.deepEqual(errors,[])
  console.log('PASS approval search, single write, confirmation and console')
} catch(e) {
  await shot('error')
  console.log(page.url(),errors)
  throw e
} finally {await browser.close()}
