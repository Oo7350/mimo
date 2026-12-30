// 在已加载演示账号和团队的隔离实例运行。新建专用项目，保留测试数据供复核。
import { createRequire } from 'node:module'
import assert from 'node:assert/strict'
const base = process.env.MIMO_TEST_BASE
assert.ok(base, '请显式设置隔离前端 MIMO_TEST_BASE')
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
let token
async function call(method, path, body, code = 200) {
  const res = await fetch(base + '/api' + path, {
    method,
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: 'Bearer ' + token } : {}) },
    body: JSON.stringify(body),
  })
  const result = await res.json()
  if (code !== null) assert.equal(result.code, code, path + ' ' + result.message)
  return result
}
token = (await call('POST', '/auth/login', {
  username: process.env.MIMO_SEED_ADMIN_USERNAME || 'admin',
  password: process.env.MIMO_SEED_ADMIN_PASSWORD || '123456',
})).data.token
const key = 'IT' + String(Date.now()).slice(-6)
const {id} = (await call('POST','/projects', {
  teamId: 1, key, name: '迭代交付验证 ' + key, template:'SCRUM',
})).data
const create = async name => (await call('POST','/sprints',{
  projectId:id, name, startDate:'2027-01-01', endDate:'2027-01-14',
})).data.id
const sprint = await create('待删除迭代')
const title = '恢复验证 ' + key
const column = (await call('POST','/board/column',{projectId:id,name:title,isTerminal:false})).data
const issue = (await call('POST','/issues',{projectId:id,columnId:column,type:'TASK',title,priority:'MEDIUM'})).data
const path = '/issues/'+issue.id
const bin = '/recycle-bin/ISSUE/'+issue.id
await call('PUT','/sprints/'+issue.id+'/add-to-sprint/'+sprint)
await call('DELETE',path)
await call('DELETE','/board/column/'+column)
await call('DELETE','/sprints/'+sprint+'?force=true')
const opts = (await call('GET',bin+'/restore-options')).data
assert.ok(opts.columnMissing && opts.sprintMissing && opts.columns.length, JSON.stringify(opts))
const target = opts.columns[0].id
await call('POST',bin+'/restore',undefined,409)
await call('POST',bin+'/restore?columnId='+target,undefined,409)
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
  await page.goto(base+'/admin/recycle-bin')
  await page.getByRole('tab',{name:/工作项/}).click()
  const row = page.getByRole('row').filter({hasText:title})
  await row.getByRole('button',{name:'恢复'}).click()
  const dialog = page.getByRole('dialog')
  const confirm=dialog.getByRole('button',{name:'确认恢复'})
  assert.equal(await confirm.isDisabled(),true)
  await dialog.getByText('退回 Backlog',{exact:true}).click()
  await dialog.locator('.el-select').click()
  await page.getByRole('option',{name:opts.columns[0].name,exact:true}).first().click()
  if(process.env.SHOTS) await page.screenshot({animations:'disabled',path:process.env.SHOTS+'/restore-card.png'})
  await confirm.click()
  await row.waitFor({state:'detached'})
  const restored = (await call('GET',path)).data
  assert.equal(restored.columnId,target)
  assert.equal(restored.sprintId ?? null,null)
  await call('PUT','/issues',{id:issue.id,title:title+'已修改'})
  assert.equal((await call('GET',path)).data.title,title+'已修改')
  const next = await create('重新排期')
  await call('PUT','/sprints/'+issue.id+'/add-to-sprint/'+next)
  assert.equal((await call('GET',path)).data.sprintId,next)
  const board = (await call('GET','/board/'+id)).data
  assert.equal(JSON.stringify(board).split(title+'已修改').length-1,1)
  await page.goto(base+'/projects/'+id+'/board')
  const card = page.getByText(title+'已修改',{exact:true})
  await card.waitFor()
  await page.reload()
  await card.waitFor()
  assert.equal(await card.count(),1)
  assert.deepEqual(errors,[])
  console.log('PASS', key, 'restore, edit, schedule, board')
} finally { await browser.close() }
