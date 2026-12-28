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
  teamId: 1, key, name: '字段清空验证 ' + key, template:'SCRUM',
})).data
const create = async name => (await call('POST','/sprints',{
  projectId:id, name, startDate:'2027-01-01', endDate:'2027-01-14',
})).data.id
const title = '清空字段 ' + key
const parent = (await call('POST','/issues',{projectId:id,type:'STORY',title:'上级 '+key})).data
const fields = {assigneeId:1, dueDate:'2027-01-10', parentId:parent.id}
const issue = (await call('POST','/issues',{projectId:id,type:'TASK',title,...fields})).data
const get = async () => (await call('GET','/issues/'+issue.id)).data
const update = (data,code=200) => call('PUT','/issues',{id:issue.id,...data},code)
await update({title, clearFields:Object.keys(fields)})
const unchanged = await get()
for(const [field,value] of Object.entries(fields)) assert.equal(unchanged[field],value,field)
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
  await page.goto(base+'/projects/'+id+'/board')
  const card = page.getByText(title,{exact:true})
  await card.click()
  const form = page.locator('.issue-dialog .task-form')
  for(const control of [form.locator('.el-select').first(),form.locator('.el-date-editor').first(),form.locator('.el-select').nth(1)]) {
    await control.hover()
    await control.locator('.el-select__clear, .clear-icon').click()
  }
  const saved = page.waitForRequest(r=>r.method()==='PUT' && r.url().endsWith('/api/issues'))
  await page.locator('.issue-dialog').getByRole('button',{name:/保\s*存/}).click()
  const payload = (await saved).postDataJSON()
  for(const field of Object.keys(fields)) assert.equal(payload[field],null,field)
  await form.waitFor({state:'hidden'})
  await page.reload()
  await card.waitFor()
  const cleared = await get()
  for(const field of Object.keys(fields)) assert.equal(cleared[field] ?? null,null,field)
  await call('POST','/issues/'+issue.id+'/claim')
  assert.equal((await get()).assigneeId,1)
  await update({dueDate:fields.dueDate})
  const sprint = await create('审批保护')
  await call('PUT','/sprints/'+issue.id+'/add-to-sprint/'+sprint)
  await update({dueDate:null,assigneeId:null},409)
  const protectedIssue = await get()
  assert.equal(protectedIssue.dueDate,fields.dueDate)
  assert.equal(protectedIssue.assigneeId,1)
  assert.deepEqual(errors,[])
  console.log('PASS',key,'omitted fields, clear in UI, reload, claim, sprint guard')
} finally { await browser.close() }
