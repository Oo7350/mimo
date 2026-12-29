// 默认使用隔离演示环境，--fresh 使用两个新注册的普通账号。新建专用项目，保留测试数据供复核。
import { createRequire } from 'node:module'
import assert from 'node:assert/strict'
const base = process.env.MIMO_TEST_BASE
assert.ok(base, '请显式设置隔离前端 MIMO_TEST_BASE')
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const api = process.env.MIMO_API || base + '/api'
if (base === 'http://localhost:5197') assert.ok(['http://127.0.0.1:8097/api',base+'/api'].includes(api))
let token
async function call(method, path, body, code = 200) {
  const res = await fetch(api + path, {
    method,
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) },
    body: JSON.stringify(body),
  })
  const result = await res.json()
  if (code !== null) assert.equal(result.code, code, path + ' ' + result.message)
  return result
}
const key = 'IT' + String(Date.now()).slice(-6)
const fresh = process.argv.includes('--fresh')
let teamId = 1, developer, sprintId, review
if (fresh) {
  assert.ok(!process.env.MIMO_REPORT_MYSQL)
  assert.equal(base, 'http://localhost:5197')
  const { randomUUID } = await import('node:crypto')
  async function signup(username) {
    const password = randomUUID()
    await call('POST','/auth/register',{username,password,email:username+'@example.test'})
    const user = (await call('POST','/auth/login',{username,password})).data
    assert.equal(user.userInfo.role, 'ROLE_MEMBER')
    return user
  }
  const owner = await signup('owner'+key)
  developer = await signup('dev'+key)
  token = owner.token
  teamId = (await call('POST','/teams',{name:'交付团队'+key})).data.id
  await call('POST','/teams/invite',{teamId,userId:developer.userInfo.id})
} else {
  token = (await call('POST', '/auth/login', {
    username: process.env.MIMO_SEED_ADMIN_USERNAME || 'admin',
    password: process.env.MIMO_SEED_ADMIN_PASSWORD || '123456',
  })).data.token
}
const {id} = (await call('POST','/projects', {
  teamId, key, name: '报告验证 ' + key, template:'SCRUM',
})).data
const generate = async (reportDate,type='DAILY') =>
  (await call('POST','/reports/generate',{projectId:id,type,reportDate})).data
const { columns } = (await call('GET','/board/'+id)).data
const [todo, doing, done] = columns.map(c=>c.id)
if (fresh) {
  const day = n => new Date(Date.now()+86400000*n).toISOString().slice(0,10)
  sprintId = (await call('POST','/sprints',{projectId:id,name:'首期',startDate:day(0),endDate:day(7)})).data.id
  await call('PUT','/sprints/'+sprintId+'/start')
}
const create = async (title, iteration) => (await call('POST','/issues',{
  projectId:id, columnId:todo, title, type:'TASK', sprintId:iteration, assigneeId:developer?.userInfo.id,
})).data
const task = await create('原始任务',sprintId)
const move = targetColumnId => call('PUT','/board/issue/move',{issueId:task.id,targetColumnId,sortOrder:0})
await move(doing)
if (fresh) {
  const ownerToken = token
  token = developer.token
  review = (await call('POST','/issues/'+task.id+'/reviews',{completionNote:'自测通过'})).data
  token = ownerToken
  if (process.argv.includes('--governance')) {
    const blocked = async () => {
      await call('PUT','/board/issue/move',{issueId:task.id,targetColumnId:done,sortOrder:0},409)
      await call('PUT','/issues',{id:task.id,status:'DONE'},409)
      await call('PUT','/issues',{id:task.id,columnId:done},409)
      assert.equal((await call('GET','/issues/'+task.id)).data.columnId,doing)
    }
    await blocked()
    await call('PUT','/issue-reviews/'+review.id+'/reject',{note:'补充用例'})
    await blocked()
    token = developer.token
    review = (await call('POST','/issues/'+task.id+'/reviews',{completionNote:'复测通过'})).data
    token = ownerToken
    assert.equal(review.roundNo,2)
    console.log('PASS pending and rejected reviews block all three completion paths')
  }
  await call('PUT','/issue-reviews/'+review.id+'/approve',{note:'验收通过'})
}
await call('PUT','/board/column',{id:done,name:'交付确认'})
await move(done)
await call('PUT','/board/column',{id:done,name:'已归档'})
if (fresh) await call('PUT','/sprints/'+sprintId+'/complete',{})

if (fresh) {
  await call('PUT','/issues',{id:task.id,columnId:doing,title:'越过审批'},409)
  const unchanged = (await call('GET','/issues/'+task.id)).data
  assert.equal(unchanged.title,'原始任务')
  assert.equal(unchanged.status,'DONE')
  await call('POST','/issues',{projectId:id,columnId:todo,sprintId,title:'已结项'},409)
}
await call('PUT','/issues',{id:task.id,title:'后来的标题'})
await move(doing)
await create('后来的任务')
const today = await generate()
assert.match(today.content,/已完成任务 \(1\)/)
assert.match(today.content,/进行中任务 \(1\)/)
assert.match(today.content,/原始任务/)
assert.doesNotMatch((await generate('2001-01-01')).content,/原始任务|后来/)
if (process.env.MIMO_REPORT_MYSQL) {
  // Only shift timestamps of this freshly created card on the isolated local instance.
  const {execFileSync} = await import('node:child_process')
  assert.equal(base,'http://localhost:5197')
  assert.ok(Number.isSafeInteger(task.id) && Number.isSafeInteger(id) && /^IT\d+$/.test(key))
  execFileSync(process.env.MIMO_REPORT_MYSQL,['--no-defaults','-h127.0.0.1','-P3398','-uroot','sprint_031','-e',
    `UPDATE issues SET created_at='2020-12-30' WHERE id=${task.id} AND project_id=${id} AND issue_key='${task.issueKey}';
     UPDATE issue_versions v JOIN issues i ON i.id=v.issue_id
     SET v.created_at=CASE v.version_no WHEN 1 THEN '2020-12-30' WHEN 2 THEN '2020-12-31'
        WHEN 3 THEN '2021-01-01 00:00:00' WHEN 4 THEN '2021-01-02' ELSE '2021-01-03' END
     WHERE i.id=${task.id} AND i.project_id=${id} AND i.issue_key='${task.issueKey}';`])
  const before = await generate('2020-12-31')
  assert.match(before.content,/进行中任务 \(1\)/)
  assert.doesNotMatch(before.content,/后来/)
  const edited = await generate('2021-01-02')
  assert.match(edited.content,/已完成任务 \(0\)/)
  assert.match(edited.content,/完成: \*\*1/)
  const week = await generate('2021-01-07','WEEKLY')
  assert.match(week.content,/已完成任务 \(1\)/)
  assert.match(week.content,/进行中任务 \(1\)/)
  assert.doesNotMatch(week.content,/后来的任务/)
  assert.match((await generate('2021-01-08','WEEKLY')).content,/已完成任务 \(0\)/)
}
const path = '/reports/'+today.id
const evidence = async () => (await call('GET',path+'/evidence')).data
const original = await evidence()
const entry = original.find(item=>item.id===task.id)
assert.equal(entry.status,'IN_PROGRESS')
assert.equal(entry.completionTitle,'原始任务')
assert.equal(entry.title,'后来的标题')
assert.equal(entry.completionColumnName,'交付确认')
assert.equal(entry.completionColumnId,done)
if (fresh) {
  assert.equal(entry.approvedRound,review.roundNo)
  assert.equal(entry.sprintId,sprintId)
  assert.equal(entry.assigneeId,developer.userInfo.id)
  const ownerToken = token
  token = developer.token
  await call('GET',path+'/evidence',undefined,403)
  await call('POST',path+'/retrospective',undefined,403)
  await call('GET',path+'/actions',undefined,403)
  await call('POST',path+'/actions',{code:'REOPENED',title:'改进',criterion:'验收'},403)
  token = ownerToken
}
assert.ok(entry.completedAt && entry.completionVersion)
const title = '生成后再次改名'
if (fresh) {
  await call('PUT','/issues',{id:task.id,title},409)
  const ownerToken = token
  token = developer.token
  const versions = (await call('GET','/issues/'+task.id+'/versions')).data
  const change = (await call('POST','/issues/'+task.id+'/change-requests',{
    baseVersion:Math.max(...versions.map(v=>v.versionNo)),
    proposedChanges:{title}, changeReason:'补充交付说明',
  })).data
  token = ownerToken
  await call('PUT','/issue-change-requests/'+change.id+'/approve',{note:'同意更新'})
} else {
  await call('PUT','/issues',{id:task.id,title})
}
const submit = () => call('PUT',path+'/submit',undefined,null)
const edit = () => call('PUT','/reports',{id:today.id,content:'并发草稿'},null)
const results = await Promise.all([submit(),submit(),edit()])
assert.deepEqual(results.slice(0,2).map(r=>r.code).sort(),[200,409])
const final = (await call('GET',path)).data
assert.equal(final.status,'SUBMITTED')
assert.equal(final.content,results[2].code===200?'并发草稿':today.content)
assert.equal((await edit()).code,409)
assert.equal((await call('GET',path)).data.content,final.content)
assert.deepEqual(await evidence(),original)
console.log('PASS history and submit',key)
const browser = await chromium.launch()
try {
  const page = await browser.newPage({viewport:{width:1440,height:950}})
  page.setDefaultTimeout(10000)
  const errors = []
  page.on('pageerror',e=>errors.push(e.message))
  await page.addInitScript(value=>{
    localStorage.setItem('token',value)
    for (const name of ['welcome','board','collab']) sessionStorage.setItem('mimo_tour_session_'+name,'1')
  },token)
  page.on('console',msg=>{ if(msg.type()==='error') errors.push(msg.text()) })
  await page.goto(base+'/projects/'+id+'/reports')
  await page.getByRole('button',{name:'生成报告'}).click()
  await page.locator('.el-dialog:visible .el-button--primary').click()
  const editor = page.locator('.el-dialog:visible textarea')
  await editor.fill('## 交付说明 '+key)
  await page.getByText('预览',{exact:true}).click()
  await page.locator('.markdown-body h2').waitFor()
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/report-preview.png',animations:'disabled'})
  await page.getByText('保存草稿',{exact:true}).click()
  await page.getByText('草稿已保存').waitFor()
  await page.reload()
  const list = (await call('GET','/reports?projectId='+id)).data
  const saved = list.find(r=>r.content==='## 交付说明 '+key)
  assert.ok(saved)
  const row = page.getByRole('row').filter({hasText:'交付说明 '+key})
  await row.getByRole('button',{name:/提\s*交/}).click()
  await page.getByText('提交定稿',{exact:true}).click()
  await row.getByText('已提交',{exact:true}).waitFor()
  await row.getByRole('button',{name:/查\s*看/}).click()
  await page.locator('.markdown-body h2').waitFor()
  assert.equal(await editor.count(),0)
  await page.getByText('统计依据',{exact:true}).click()
  const drawer = page.locator('.evidence-drawer')
  if (process.argv.includes('--retro-stub')) {
    assert.ok(fresh)
    // 仅供后端已明确指向本地测试替身的隔离环境。
    const {createServer} = await import('node:http')
    const savedEvidence = (await call('GET','/reports/'+saved.id+'/evidence')).data
    const requests = []
    const stub = createServer(async (req,res)=>{
      let body = ''
      for await (const chunk of req) body += chunk
      requests.push(JSON.parse(body))
      const code = requests.length === 1 ? 'BUG' : 'REOPENED'
      const content = JSON.stringify([{code,question:'重开后应怎样补充验收条件？'}])
      res.writeHead(200,{'Content-Type':'application/json'})
      res.end(JSON.stringify({choices:[{message:{content}}]}))
    })
    await new Promise((resolve,reject)=>stub.once('error',reject).listen(8197,'127.0.0.1',resolve))
    try {
      assert.equal((await call('POST','/reports/'+(await generate('2001-01-01')).id+'/retrospective')).data.mode,'EMPTY')
      assert.equal(requests.length,0)
      await drawer.getByRole('button',{name:'AI 复盘'}).click()
      await drawer.getByText('规则核对清单').waitFor()
      await drawer.getByText(/未通过格式或来源校验/).waitFor()
      await drawer.getByRole('button',{name:'重试 AI'}).click()
      await drawer.getByText(/REPORT_RETRO@v1/).waitFor()
      assert.equal(requests.length,2)
      for (const body of requests) {
        const groups = JSON.parse(body.messages[1].content)
        assert.ok(groups.some(g=>g.code==='REOPENED' && g.count===1))
        for (const group of groups) assert.deepEqual(Object.keys(group).sort(),['code','count','label'])
      }
      await drawer.getByRole('button',{name:/重开后应怎样/}).click()
      assert.equal(await drawer.locator('.entry').count(),1)
      await drawer.locator('.entry').click()
      await drawer.getByText('完成列 · 交付确认 #'+done,{exact:true}).waitFor()
      await drawer.getByRole('link',{name:/打开工作项/}).waitFor()
      if (process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/retro-demo.png',animations:'disabled'})
      await page.setViewportSize({width:390,height:844})
      await page.evaluate(()=>document.documentElement.setAttribute('data-theme','dark'))
      await drawer.getByRole('button',{name:/重开后应怎样/}).scrollIntoViewIfNeeded()
      assert.ok(await drawer.locator('.el-drawer__body').evaluate(el=>el.scrollWidth<=el.clientWidth))
      if (process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/retro-mobile.png',animations:'disabled'})
      await page.evaluate(()=>document.documentElement.setAttribute('data-theme','light'))
      await page.setViewportSize({width:1440,height:950})
      const actionPath = '/reports/'+saved.id+'/actions'
      const input = {code:'REOPENED',title:'补齐回归用例',criterion:'重开后重新验收通过'}
      await call('POST',actionPath,{...input,code:'BUG'},400)
      await call('POST',actionPath,{...input,sprintId},409)
      await call('POST',actionPath,{...input,criterion:' '},400)
      assert.deepEqual((await call('GET',actionPath)).data,[])
      const day = n => new Date(Date.now()+86400000*n).toISOString().slice(0,10)
      const next = (await call('POST','/sprints',{projectId:id,name:'下一期',startDate:day(8),endDate:day(15)})).data
      const panel = drawer.locator('.actions')
      await panel.getByRole('button',{name:'创建改进任务'}).click()
      const confirm = panel.getByRole('button',{name:'确认创建'})
      assert.ok(await confirm.isDisabled())
      await panel.getByPlaceholder('例如，为重开任务补充回归用例').fill(input.title)
      await panel.locator('textarea').fill(input.criterion)
      await panel.locator('.el-select').first().click()
      await page.getByRole('option',{name:developer.userInfo.username,exact:true}).click()
      await panel.locator('.el-select').last().click()
      await page.getByRole('option',{name:'下一期',exact:true}).click()
      await page.setViewportSize({width:390,height:844})
      await confirm.scrollIntoViewIfNeeded()
      assert.ok(await drawer.locator('.el-drawer__body').evaluate(el=>el.scrollWidth<=el.clientWidth))
      assert.ok(await page.evaluate(()=>{
        const trigger = document.querySelector('.ai-chat-panel__trigger')
        if (!trigger) return true
        const box = trigger.getBoundingClientRect()
        return !trigger.contains(document.elementFromPoint(box.left+box.width/2,box.top+box.height/2))
      }))
      if (process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/action-mobile.png',animations:'disabled'})
      await page.setViewportSize({width:1440,height:950})
      if (process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/action-form.png',animations:'disabled'})
      await confirm.click()
      const taskLink = panel.getByRole('link',{name:/补齐回归用例/})
      await taskLink.waitFor()
      const [progress] = (await call('GET',actionPath)).data
      assert.equal(progress.task.sprint,next.name)
      assert.equal(progress.task.assignee,developer.userInfo.username)
      assert.deepEqual(progress.issueIds,[task.id])
      assert.equal(progress.baselineDone,0)
      assert.equal(progress.currentDone,0)
      const action = (await call('GET','/issues/'+progress.task.issueId)).data
      assert.equal(action.sprintId,next.id)
      assert.equal(action.columnId,todo)
      assert.match(action.description,/重开后重新验收通过/)
      await call('POST',actionPath,input,409)
      await call('PUT','/sprints/'+next.id+'/start')
      await call('PUT','/board/issue/move',{issueId:action.id,targetColumnId:doing,sortOrder:0})
      await panel.getByRole('button',{name:'刷新进度'}).click()
      await panel.getByText('进行中',{exact:true}).waitFor()
      await call('PUT','/board/issue/move',{issueId:action.id,targetColumnId:done,sortOrder:0})
      await page.keyboard.press('Escape')
      await drawer.waitFor({state:'hidden'})
      await page.getByText('统计依据',{exact:true}).click()
      await panel.getByText('已完成',{exact:true}).waitFor()
      await move(done)
      await panel.getByRole('button',{name:'刷新进度'}).click()
      await panel.getByText(/期末 0 → 现在 1/).waitFor()
      await panel.getByRole('button',{name:/查看 1 项依据/}).click()
      assert.equal(await drawer.locator('.entry').count(),1)
      if (process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/action-progress.png',animations:'disabled'})
      await drawer.getByRole('button',{name:'返回统计'}).click()
      const race = await Promise.all([1,2].map(()=>call('POST',path+'/actions',input,null)))
      assert.deepEqual(race.map(r=>r.code).sort(),[200,409])
      assert.equal((await call('GET',path+'/actions')).data.length,1)
      console.log('PASS action assignment, sprint, progress, permissions and duplicate prevention')
      assert.deepEqual((await call('GET','/reports/'+saved.id+'/evidence')).data,savedEvidence)
      assert.equal((await call('GET','/reports/'+saved.id)).data.content,saved.content)
      console.log('PASS local model fixture, fallback, retry, sources and unchanged report')
    } finally { stub.close() }
  }
  await drawer.getByRole('button',{name:/进行中/}).click()
  await drawer.getByText('生成后再次改名',{exact:true}).click()
  const link = drawer.getByRole('link',{name:/打开工作项/})
  await link.waitFor()
  await drawer.getByText('完成列 · 交付确认 #'+done,{exact:true}).waitFor()
  assert.equal(await link.getAttribute('href'),'/projects/'+id+'/board?issue='+task.id)
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/report-evidence.png',animations:'disabled'})
  const popup = page.waitForEvent('popup')
  await link.click()
  const board = await popup
  board.on('pageerror',e=>errors.push(e.message))
  await board.locator('.el-dialog:visible').first().waitFor({timeout:15000})
  await board.waitForFunction(t=>Array.from(document.querySelectorAll('.el-dialog input, .el-dialog textarea')).some(el=>el.value===t),title,{timeout:10000})
  await board.close()
  await page.keyboard.press('Escape')
  await drawer.waitFor({state:'hidden'})
  const download = page.waitForEvent('download',{timeout:20000})
  await page.getByText('导出 PDF',{exact:true}).click()
  assert.equal(await (await download).failure(),null)
  assert.deepEqual(errors,[])
  console.log('PASS browser editor, preview and reload')
} finally { await browser.close() }

if (fresh && process.argv.includes('--governance')) {
  const owner = token
  const other = (await call('POST','/projects',{teamId,key:'G'+key.slice(2),name:'治理验证 '+key,template:'SCRUM'})).data
  const foreign = (await call('GET','/board/'+other.id)).data.columns[0].id
  const day = n => new Date(Date.now()+86400000*n).toISOString().slice(0,10)
  const iteration = (await call('POST','/sprints',{projectId:other.id,name:'治理验证',startDate:day(0),endDate:day(7)})).data
  await call('POST','/issues',{projectId:id,columnId:todo,title:'跨项目',sprintId:iteration.id},400)
  const sample = await create('未排期')
  await call('PUT','/issues',{id:sample.id,sprintId:iteration.id},400)
  assert.equal((await call('GET','/issues/'+sample.id)).data.sprintId ?? null,null)
  token = developer.token
  const stale = (await call('POST','/issues/'+sample.id+'/change-requests',
    {baseVersion:1,proposedChanges:{title:'过时的修改'},changeReason:'版本校验'})).data
  token = owner
  await call('PUT','/issues',{id:sample.id,title:'新版本'})
  await call('PUT','/issue-change-requests/'+stale.id+'/approve',{note:'过时'},409)
  assert.equal((await call('GET','/issues/'+sample.id)).data.title,'新版本')
  const created = []
  for (const decision of ['reject','withdraw','void','approve']) {
    const card = (await call('POST','/issues',{projectId:other.id,columnId:foreign,
      sprintId:iteration.id,title:'原文',type:'TASK',assigneeId:developer.userInfo.id})).data
    const changes = '/issues/'+card.id+'/change-requests'
    token = developer.token
    const submit = () => call('POST',changes,{baseVersion:1,proposedChanges:{title:'已变更'},changeReason:'审批竞争'},null)
    const submitted = await Promise.all([submit(),submit()])
    assert.deepEqual(submitted.map(x=>x.code).sort(),[200,409])
    const cr = submitted.find(x=>x.code===200).data
    const decide = action => call('PUT','/issue-change-requests/'+cr.id+'/'+action,{note:'核对',reason:'作废'},null)
    token = owner
    const first = decide('approve')
    if (decision==='withdraw') token = developer.token
    const results = await Promise.all([first,decide(decision)])
    token = owner
    assert.deepEqual(results.map(x=>x.code).sort(),[200,400])
    const history = (await call('GET',changes)).data
    assert.equal(history.length,1)
    const approved = history[0].status === 'APPROVED'
    const expected = results[0].code===200 ? 'APPROVED' :
      {reject:'REJECTED',withdraw:'WITHDRAWN',void:'VOIDED',approve:'APPROVED'}[decision]
    assert.equal(history[0].status,expected)
    assert.equal((await call('GET','/issues/'+card.id)).data.title,approved?'已变更':'原文')
    assert.equal((await call('GET','/issues/'+card.id+'/versions')).data.length,approved?2:1)
    created.push({changes,expected})
  }
  console.log('PASS reopening, sprint boundaries and four concurrent change decisions')
  await call('DELETE','/projects/'+other.id)
  const restored = (await call('POST','/recycle-bin/PROJECT/'+other.id+'/restore')).data
  assert.equal(restored.restoredIssues,4)
  assert.equal(restored.restoredSprints,1)
  for (const {changes,expected} of created) assert.equal((await call('GET',changes)).data[0].status,expected)
  console.log('PASS project restore retains decisions')
}
