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
const teamId = (await request(owner,'POST','/teams',{name:'通知验证'+key})).id
await request(owner,'POST','/teams/invite',{teamId,userId:dev.userInfo.id})
const projectId = (await request(owner,'POST','/projects',{teamId,key,name:'消息中心 '+key,template:'SCRUM'})).id
const [todo] = (await request(owner,'GET','/board/'+projectId)).columns
const browser = await chromium.launch()
const errors = []
const pop = p=>p.locator('.notification-dropdown')
const click = (scope,name)=>scope.getByRole('button',{name,exact:true}).click()
async function open(user,width) {
  const p=await browser.newPage({viewport:{width,height:844},reducedMotion:'reduce'})
  p.setDefaultTimeout(15000)
  p.on('pageerror',e=>errors.push(e.message))
  p.on('console',m=>{if(m.type()==='error')errors.push(m.text())})
  await p.addInitScript(token=>{
    localStorage.setItem('token',token)
    for(const topic of ['welcome','board','collab'])sessionStorage.setItem('mimo_tour_session_'+topic,'1')
  },user.token)
  await p.goto(base)
  await click(p,'查看通知')
  await pop(p).locator('.notification-dropdown__header').waitFor()
  return p
}
const shot=async(p,name)=>{
  if(process.env.SHOTS)await p.screenshot({path:process.env.SHOTS+'/center-'+name+'.png',animations:'disabled'})
}
try {
  await request(dev,'PUT','/notifications/read-all')
  const desktop=await open(dev,1046)
  const mobile=await open(dev,390)
  await click(pop(mobile),'免打扰')
  await mobile.reload()
  await click(mobile,'查看通知')
  await pop(mobile).getByText('免打扰中',{exact:true}).waitFor()
  const card=await request(owner,'POST','/issues',{projectId,columnId:todo.id,type:'TASK',title:'修复导出日期',assigneeId:dev.userInfo.id,dueDate:'2025-01-02'})
  for(const p of [desktop,mobile])await pop(p).getByText('新任务分配',{exact:true}).waitFor()
  await request(owner,'POST','/comments',{issueId:card.id,content:'请核对日期列'})
  await pop(mobile).getByText('新评论',{exact:true}).waitFor()
  await pop(desktop).getByText('2 未读',{exact:true}).waitFor()
  await click(pop(desktop),'按工作项合并')
  await pop(desktop).locator('.thread-toggle').click()
  assert.equal(await pop(desktop).locator('.notif-item--unread').count(),2)
  await shot(desktop,'thread')
  await shot(mobile,'mobile')
  const bounds=await pop(mobile).boundingBox()
  assert.ok(bounds.x>=0 && bounds.x+bounds.width<=390 && bounds.y+bounds.height<=844)
  await pop(desktop).getByRole('textbox').fill('新评论')
  await click(pop(desktop),'标已读')
  await pop(mobile).getByText('1 未读',{exact:true}).waitFor()
  assert.equal(await pop(mobile).locator('.notif-item--unread').count(),1)
  console.log('PASS delivery, grouped search, quiet mode and read sync')
  await click(pop(mobile),'指派')
  await pop(mobile).getByText('新任务分配',{exact:true}).waitFor()
  assert.equal(await pop(mobile).locator('.notif-item').count(),1)
  await click(pop(mobile),'全部已读')
  await click(mobile.locator('.el-message-box:visible'),'全部已读')
  await pop(desktop).getByText('0 未读',{exact:true}).waitFor()
  if (!await pop(mobile).isVisible()) await click(mobile,'查看通知')
  await click(pop(mobile),'逾期')
  await pop(mobile).getByText('修复导出日期',{exact:true}).waitFor()
  await shot(mobile,'due')
  await pop(mobile).locator('.queue-row').click()
  await mobile.locator('.issue-dialog:visible').waitFor()
  await click(pop(desktop),'评论')
  await pop(desktop).locator('.notif-item__title').click()
  await desktop.locator('.issue-dialog .el-tabs__item.is-active').filter({hasText:'评论'}).waitFor()
  const manager=await open(owner,1046)
  await click(pop(manager),'待处理')
  await request(dev,'POST','/issues/'+card.id+'/reviews',{completionNote:'日期列已核对'})
  await pop(manager).getByText('去验收 →',{exact:true}).waitFor()
  await shot(manager,'pending')
  await pop(manager).locator('.queue-row').click()
  await manager.locator('.issue-dialog .el-tabs__item.is-active').filter({hasText:'验收'}).waitFor()
  await request(dev,'POST','/notifications',{type:'APPROVAL_APPROVED',title:'账号审批通过',content:'免打扰验证',relatedType:'APPROVAL_REQUEST',relatedId:1})
  for (const p of [mobile,desktop]) {
    const response=p.waitForResponse(r=>r.url().includes('/api/notifications?'))
    await p.goto(base)
    await response
  }
  await desktop.locator('.el-notification').filter({hasText:'账号审批通过'}).waitFor()
  assert.equal(await mobile.locator('.el-notification').count(),0)
  await click(mobile,'查看通知')
  await pop(mobile).getByText('账号审批通过',{exact:true}).waitFor()
  console.log('PASS read-all sync and quiet mode with retained approval')
  assert.deepEqual(errors,[])
  console.log('PASS overdue, comment link and live pending review',key)
} finally { await browser.close() }
