// 仅用于本地隔离实例，保留新建账号和项目供复核。业务请求均使用真实后端。
import { randomUUID } from 'node:crypto'
import { createRequire } from 'node:module'
import assert from 'node:assert/strict'

const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const base = process.env.MIMO_TEST_BASE
assert.equal(base, 'http://localhost:5197')
assert.equal(process.env.MIMO_API, 'http://127.0.0.1:8097/api')
const key = 'QA' + String(Date.now()).slice(-7)
async function request(user, method, path, body, expected = 200) {
  const res = await fetch(process.env.MIMO_API + path, {
    method, body: JSON.stringify(body),
    headers: { 'Content-Type':'application/json', ...(user && {Authorization:'Bearer '+user.token}) }
  })
  const result = await res.json()
  assert.equal(result.code, expected, method+' '+path+' '+result.code+' '+result.message)
  return result.data
}
async function register(prefix) {
  const username = prefix + key
  const password = randomUUID()
  await request(null,'POST','/auth/register',{username,password,email:username+'@example.test'})
  const session = await request(null,'POST','/auth/login',{username,password})
  assert.equal(session.userInfo.role,'ROLE_MEMBER')
  return session
}
const owner = await register('owner')
const dev = await register('dev')
const qa = await register('qa')
const teamId = (await request(owner,'POST','/teams',{name:'协作验证'+key})).id
for (const user of [dev,qa]) await request(owner,'POST','/teams/invite',{teamId,userId:user.userInfo.id})
const projectId = (await request(owner,'POST','/projects',{teamId,key,name:'三人交付 '+key,template:'SCRUM'})).id
const day = n => new Date(Date.now()+8*3600000+86400000*n).toISOString().slice(0,10)
const sprintId = (await request(owner,'POST','/sprints',{projectId,name:'交付验证',startDate:day(0),endDate:day(7)})).id
await request(owner,'PUT','/sprints/'+sprintId+'/start')
const [todo,doing,done] = (await request(owner,'GET','/board/'+projectId)).columns
const card = await request(qa,'POST','/issues',{
  projectId,sprintId,type:'TASK',columnId:todo.id,title:'导出任务',assigneeId:dev.userInfo.id
})
const issue = '/issues/'+card.id
const getCard = () => request(owner,'GET',issue)
assert.equal((await getCard()).reporterId,qa.userInfo.id)
await request(dev,'PUT','/board/issue/move',{issueId:card.id,targetColumnId:doing.id,sortOrder:0})
const title = '导出任务并保留中文列名'
const versions = await request(dev,'GET',issue+'/versions')
const cr = await request(dev,'POST',issue+'/change-requests',{
  baseVersion:Math.max(...versions.map(v=>v.versionNo)),proposedChanges:{title},changeReason:'核对中文兼容性'
})
const approvePath = '/issue-change-requests/'+cr.id+'/approve'
await request(dev,'PUT',approvePath,{note:'自审应被拒绝'},403)
assert.equal((await getCard()).title,'导出任务')
console.log('PASS register, assign, move and prevent self approval',key,projectId,card.id)

const browser = await chromium.launch()
const errors = []
const url = base+'/projects/'+projectId+'/board?issue='+card.id
const click = (scope,name) => scope.getByRole('button',{name,exact:true}).click()
async function open(user,tab) {
  const page = await browser.newPage({viewport:{width:1046,height:909},reducedMotion:'reduce'})
  page.setDefaultTimeout(15000)
  page.on('pageerror',err=>errors.push(err.message))
  page.on('console',m=>{ if(m.type()==='error') errors.push(m.text()) })
  await page.addInitScript(token=>{
    // Track only the project subscription, never the STOMP authentication frame.
    window.boardSubscriptions = 0
    window.WebSocket = class extends WebSocket {
      send(frame) {
        super.send(frame)
        if (this.url.includes('/api/ws/') && typeof frame === 'string' && frame.includes('SUBSCRIBE') && frame.includes('/topic/board/')) {
          window.boardSubscriptions++
          window.boardSocket = this
        }
      }
    }
    localStorage.setItem('token',token)
    for(const topic of ['welcome','board','collab']) sessionStorage.setItem('mimo_tour_session_'+topic,'1')
  },user.token)
  await page.goto(url+'&tab='+tab)
  await page.waitForFunction(()=>window.boardSubscriptions > 0)
  return page
}
async function shot(page,name) {
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/trio-'+name+'.png',animations:'disabled'})
}
async function decide(page,selector,button,note,path) {
  await click(page.locator(selector),button)
  const box = page.locator('.el-message-box:visible')
  await box.locator('input').fill(note)
  const response = page.waitForResponse(r=>r.url().endsWith(path) && r.request().method()==='PUT')
  await click(box,button)
  assert.equal((await (await response).json()).code,200)
  await box.waitFor({state:'hidden'})
}
try {
  const manager = await open(owner,'governance')
  const developer = await open(dev,'basic')
  const reviewer = await open(qa,'reviews')
  const input = page => page.locator('.issue-dialog input[type=text]').first()
  await input(developer).fill('未提交草稿')
  await reviewer.locator('.review-panel__header').waitFor()
  await developer.evaluate(()=>window.boardSocket.close())
  await decide(manager,'.request-card__actions','通过','保留中文列名',approvePath)
  assert.equal((await getCard()).title,title)
  await developer.waitForFunction(()=>window.boardSubscriptions === 2)
  console.log('PASS owner approved change')
  await reviewer.getByRole('tab',{name:'基本信息',exact:true}).click()
  await reviewer.waitForFunction(t=>Array.from(document.querySelectorAll('.issue-dialog input')).some(i=>i.value===t),title)
  await reviewer.getByRole('tab',{name:'验收',exact:true}).click()
  await developer.getByText(/已保留你正在编辑的字段/).waitFor()
  assert.equal(await input(developer).inputValue(),'未提交草稿')
  await developer.getByRole('tab',{name:'版本与变更',exact:true}).click()
  await developer.locator('.request-card').filter({hasText:'已通过'}).first().waitFor()
  await developer.getByRole('tab',{name:'基本信息',exact:true}).click()
  await shot(developer,'draft')
  await input(developer).fill(title)
  await developer.getByRole('tab',{name:'验收',exact:true}).click()
  console.log('PASS live approval preserved unsaved title')
  const panel = developer.locator('.review-panel')
  const submit = async retry => {
    await click(developer.locator('.issue-dialog'),retry?'重新提交验收':'提交验收')
    const dialog = developer.getByRole('dialog',{name:'提交任务验收'})
    const note = dialog.locator('textarea').first()
    if(retry) {
      await click(dialog,'复用上次说明和证据')
      assert.equal(await note.inputValue(),'完成导出')
      await note.fill('完成导出，已补充中文测试')
    } else await note.fill('完成导出')
    const response = developer.waitForResponse(r=>r.url().endsWith(issue+'/reviews') && r.request().method()==='POST')
    await click(dialog,'提交验收')
    const result = await (await response).json()
    assert.equal(result.code,200)
    await dialog.waitFor({state:'hidden'})
    return result.data
  }
  const first = await submit(false)
  assert.equal(first.roundNo,1)
  const reviewPath = id => '/issue-reviews/'+id
  await request(dev,'PUT',reviewPath(first.id)+'/approve',{note:'不能自验'},403)
  await reviewer.getByText('第 1 轮验收',{exact:true}).waitFor()
  await decide(reviewer,'.review-card__actions','打回','请补充中文测试',reviewPath(first.id)+'/reject')
  assert.equal((await getCard()).status,'IN_PROGRESS')
  await request(dev,'PUT','/issues',{id:card.id,status:'DONE'},409)
  await panel.getByText('第 1 轮验收',{exact:true}).waitFor()
  assert.equal(await developer.getByText('去验收处理',{exact:true}).count(),0)
  await developer.getByText('验收意见：请补充中文测试',{exact:true}).waitFor()
  await shot(developer,'rejected')
  const second = await submit(true)
  assert.equal(second.roundNo,2)
  await reviewer.getByText('第 2 轮验收',{exact:true}).waitFor()
  await decide(reviewer,'.review-card__actions','通过','中文导出通过',reviewPath(second.id)+'/approve')
  const history = await request(owner,'GET',issue+'/reviews')
  assert.deepEqual(history.sort((a,b)=>a.roundNo-b.roundNo).map(r=>[r.status,r.submitterId,r.reviewerId]),
    ['REJECTED','APPROVED'].map(state=>[state,dev.userInfo.id,qa.userInfo.id]))
  console.log('PASS independent reviewer rejection, retry and approval')
  await click(developer.locator('.next-step'),'标记完成')
  await developer.getByText('已标记完成',{exact:true}).waitFor()
  const result = await getCard()
  assert.equal(result.status,'DONE')
  assert.equal(result.columnId,done.id)
  await developer.locator('.next-step__title').getByText('已完成',{exact:true}).waitFor()
  await developer.getByText('第 2 轮验收',{exact:true}).waitFor()
  await reviewer.locator('.next-step__title').getByText('已完成',{exact:true}).waitFor()
  await shot(developer,'done')
  await request(owner,'PUT','/sprints/'+sprintId+'/complete',{})
  for (const type of ['DAILY','WEEKLY']) {
    const report = await request(owner,'POST','/reports/generate',{projectId,type})
    assert.ok(report.content.includes(title))
    const path = '/reports/'+report.id
    const evidence = await request(owner,'GET',path+'/evidence')
    const items = evidence.filter(i=>i.id===card.id)
    assert.equal(items.length,1)
    const item = items[0]
    assert.equal(item.approvedRound,2)
    assert.equal(item.completionTitle,title)
    assert.equal(item.assigneeId,dev.userInfo.id)
    assert.equal(item.sprintId,sprintId)
    await request(owner,'PUT',path+'/submit')
    assert.equal((await request(owner,'GET',path)).status,'SUBMITTED')
    assert.deepEqual(await request(owner,'GET',path+'/evidence'),evidence)
    console.log('PASS',type,'submitted with second round evidence',report.id)
  }
  assert.deepEqual(errors,[])
} finally {
  await browser.close()
}
