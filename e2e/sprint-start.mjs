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
const list = async () => (await call('GET','/sprints/project/' + id)).data
const start = (s, code = 200) => call('PUT','/sprints/' + s + '/start',undefined,code)
const quick = code => call('POST','/sprints/quick/' + id,undefined,code)
const a = await create('需求梳理')
const b = await create('验收与交付')
const race = await Promise.all([start(a,null),start(b,null)])
assert.deepEqual(race.map(r=>r.code).sort(),[200,409])
const active = race[0].code === 200 ? a : b
const next = active === a ? b : a
await quick(409)
await start(active,409)
const first = await list()
assert.equal(first.length,2)
assert.deepEqual(first.filter(s=>s.status==='ACTIVE' || s.isActive).map(s=>s.id),[active])
assert.equal(first.find(s=>s.id===next).status,'PLANNING')
console.log('PASS parallel start, repeated start, quick conflict, no extra sprint')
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
  await page.goto(base+'/projects/'+id+'/sprints')
  const btn = page.getByRole('button',{name:'启动',exact:true})
  await btn.waitFor()
  assert.ok(await btn.isDisabled())
  await page.waitForTimeout(800)
  if (process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/sprint-guard.png'})
  await page.getByText('结项确认',{exact:true}).click()
  await page.locator('.el-message-box .el-button--primary').click()
  await page.locator('.running').waitFor({state:'hidden'})
  await btn.click()
  await page.locator('.running').waitFor()
  const second = await list()
  assert.equal(second.find(s=>s.id===active).status,'COMPLETED')
  assert.equal(second.find(s=>s.id===next).status,'ACTIVE')
  await call('PUT','/sprints/'+next+'/complete',{})
  await start(active,409)
  const c = await create('并发验证')
  const mixed = await Promise.all([start(c,null),quick(null)])
  assert.deepEqual(mixed.map(r=>r.code).sort(),[200,409])
  assert.equal((await list()).filter(s=>s.isActive || s.status==='ACTIVE').length,1)
  assert.deepEqual(errors,[])
  console.log('PASS closing confirmation, next start, completed protection and mixed race')
} finally { await browser.close() }
