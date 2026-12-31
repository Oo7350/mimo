// Only disposable databases. No write requests are mocked.
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const base = process.argv[2] || 'http://localhost:5173'
assert.equal(process.env.MIMO_ISOLATED_BATCH, '1', '请使用独立演示库')
const browser = await chromium.launch()
const page = await browser.newPage({reducedMotion:'reduce'})
page.setDefaultTimeout(12000)
let token, projectId
async function api(method,path,data) {
  const res = await page.request.fetch(base+'/api'+path, {
    method, data, headers:token ? {Authorization:'Bearer '+token} : {}
  })
  const body = await res.json()
  assert.equal(res.status(),200,path+' '+body.message)
  return body.data
}
try {
  token=(await api('POST','/auth/login',{username:'admin',password:'123456'})).token
  await page.addInitScript(t=>{
    localStorage.setItem('token',t)
    for(const topic of ['welcome','board','collab']) sessionStorage.setItem('mimo_tour_session_'+topic,'1')
  },token)
  const key='BX'+Date.now().toString().slice(-6)
  projectId=(await api('POST','/projects',{teamId:1,key,name:key})).id
  const [todo,doing,done]=(await api('GET','/board/'+projectId)).columns
  const create=async title=>(await api('POST','/issues',{title,projectId,columnId:todo.id,type:'TASK',priority:'LOW'})).id
  const a=await create('待排期'), b=await create('另一人先排期')
  const read=id=>api('GET','/issues/'+id)
  const sprint=name=>api('POST','/sprints',{projectId,name,startDate:'2027-01-01',endDate:'2027-01-14'})
  const first=await sprint('先排期'), target=await sprint('批量目标')
  const dialog=page.locator('.batch-dialog:visible')
  const click=(el,name)=>el.getByRole('button',{name,exact:true}).first().click()
  async function select(n,name) {
    const box=dialog.locator('.el-select').nth(n)
    await box.locator('input:enabled').waitFor()
    await box.click()
    await page.getByRole('option',{name,exact:true}).click()
  }
  async function choose(action,name) {
    await page.goto(base+'/projects/'+projectId+'/board')
    await click(page,'批量操作')
    if(action) await select(0,action)
    await select(1,name)
    await dialog.getByText('全选当前结果').click()
  }
  async function apply(retry=false) {
    await click(dialog,retry?'重试失败项':'应用到 2 项')
    await click(page.locator('.el-message-box:visible'),'确认应用')
    await dialog.locator('.el-dialog__footer button:enabled').filter({hasText:'关闭'}).waitFor()
  }
  for(const [action,name,field,value] of [
    ['', 'admin','assigneeId',1],['调整优先级','最高','priority','HIGHEST'],['移动到列',doing.name,'columnId',doing.id]
  ]) {
    await choose(action,name)
    await apply()
    for(const id of [a,b]) assert.equal((await read(id))[field],value)
    console.log('PASS',field)
  }
  await api('PUT','/issues',{id:b,status:'DONE',columnId:done.id})
  await choose('加入迭代',target.name)
  // 模拟另一个人先给已完成卡排期。它不受未完成卡的审批限制。
  await api('PUT','/issues',{id:b,sprintId:first.id})
  const writes=[]
  page.on('request',r=>{
    if(r.method()==='PUT' && r.url().endsWith('/api/issues')) writes.push(r.postDataJSON().id)
  })
  await apply()
  assert.equal((await read(a)).sprintId,target.id)
  assert.equal((await read(b)).sprintId,first.id,'批量加入覆盖了另一人的排期')
  await dialog.getByText('成功 1 · 跳过 0 · 失败 1').waitFor()
  await api('DELETE','/sprints/'+first.id+'?force=true')
  await apply(true)
  await dialog.getByText('成功 2 · 跳过 0 · 失败 0').waitFor()
  assert.deepEqual(writes.slice(0,2).sort(),[a,b].sort())
  assert.deepEqual(writes.slice(2),[b])
  assert.equal((await read(b)).sprintId,target.id)
  console.log('PASS 并发排期保留，解除后只重试失败项')
} finally {
  try {
    if(projectId) {
      await api('DELETE','/projects/'+projectId)
      await api('DELETE','/recycle-bin/PROJECT/'+projectId)
    }
  } finally {await browser.close()}
}
