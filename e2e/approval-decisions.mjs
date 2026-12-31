// 仅用于独立的 seed-demo 测试库。创建临时团队、项目和认领申请。
import assert from 'node:assert/strict'
import { createRequire } from 'node:module'
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const base = process.argv[2]
const api = process.env.MIMO_API
assert.ok(base && api && process.env.MIMO_ISOLATED_APPROVAL === '1', '请使用独立演示库')
const stamp = Date.now().toString().slice(-6)
let admin, dev, teamId, projectId, browser, page
async function call(method,path,body,token=admin) {
  const response = await fetch(api+path,{method,headers:{'Content-Type':'application/json',Authorization:'Bearer '+(token||'')},body:body?JSON.stringify(body):undefined})
  return await response.json()
}
async function data(...args) {
  const r = await call(...args)
  assert.equal(r.code,200,args[1]+' '+r.message)
  return r.data
}
const login = async username => (await data('POST','/auth/login',{username,password:'123456'})).token
const shot = async name => {
  if (page && process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/approval-'+name+'.png',animations:'disabled'})
}
try {
  admin=await login('admin')
  dev=await login('zhangsan')
  teamId=(await data('POST','/teams',{name:'审批回归'+stamp})).id
  await data('POST','/teams/invite',{teamId,userId:2})
  const project={name:'审批回归'+stamp,key:'Q'+stamp,teamId}
  projectId=(await data('POST','/projects',project)).id
  const columnId=(await data('GET','/board/'+projectId)).columns[0].id
  const issue=(await data('POST','/issues',{projectId,columnId,title:'并发认领',type:'TASK',priority:'MEDIUM'})).id
  const claim=()=>data('POST','/issues/'+issue+'/claim',null,dev)
  const pair=await Promise.all([claim(),claim()])
  const id=pair[0].approvalRequestId
  assert.ok(id && id===pair[1].approvalRequestId)
  const approve=id=>call('PUT','/approvals/'+id+'/approve')
  const results=await Promise.all([approve(id),approve(id)])
  assert.equal(results.filter(r=>r.data==='SUCCESS').length,1,JSON.stringify(results))
  assert.equal(results.filter(r=>r.code!==200).length,1)
  assert.equal((await data('GET','/issues/'+issue)).assigneeId,2)
  console.log('PASS concurrent claim reuse, single execution and assignee')
  const submit=(targetType,title,payload)=>data('POST','/approvals',{teamId,targetType,title,dataJson:JSON.stringify(payload)},dev)
  const duplicate=await submit('PROJECT_CREATE','重复编号',project)
  const deletion=await submit('PROJECT_DELETE','删除回归项目',{projectId})
  browser=await chromium.launch()
  page=await browser.newPage({viewport:{width:1046,height:909},reducedMotion:'reduce'})
  const errors=[]
  page.on('pageerror',e=>errors.push(e.message))
  page.on('console',m=>{if(m.type()==='error') errors.push(m.text())})
  page.setDefaultTimeout(12000)
  await page.addInitScript(token=>{
    localStorage.setItem('token',token)
    sessionStorage.setItem('mimo_tour_session_welcome','1')
  },admin)
  const click=(scope,name)=>scope.getByRole('button',{name,exact:true}).first().click()
  await page.goto(base+'/admin/approvals')
  const row=page.locator('.request-line').filter({hasText:'重复编号'})
  await click(row,'通过')
  await click(page.locator('.el-message-box:visible'),'通过')
  const alert=page.locator('.el-alert').filter({hasText:'执行失败'})
  await alert.waitFor()
  await page.locator('.el-loading-mask:visible').first().waitFor({state:'hidden'})
  await shot('failed')
  const searchPath='/approvals/history?filter=FAILED&id='+duplicate.id
  assert.equal((await data('GET',searchPath)).total,1)
  assert.equal((await data('GET','/approvals/history?id='+deletion.id)).total,0)
  const scoped=await call('GET',searchPath,null,dev)
  assert.ok(scoped.code!==200 || scoped.data.total===0)
  await page.getByRole('tab',{name:'审批历史'}).click()
  await page.waitForURL('**/admin/approvals?tab=history')
  await page.reload()
  const history=page.locator('.history')
  await history.locator('.el-select').click()
  await page.locator('.el-select-dropdown__item:visible').filter({hasText:'执行失败'}).click()
  await history.getByLabel('申请编号').fill('#'+duplicate.id)
  await click(history,'查询')
  const item=history.locator('article').filter({hasText:'#'+duplicate.id+' ·'})
  await item.locator('summary').click()
  await item.getByText(/累计 1 次/).waitFor()
  await shot('history')
  await click(item,'重新执行')
  await click(page.locator('.el-message-box:visible'),'重新执行')
  await page.waitForLoadState('networkidle')
  await item.getByText(/累计 2 次/).waitFor()
  await page.setViewportSize({width:390,height:844})
  assert.ok(await item.evaluate(el=>el.scrollWidth<=el.clientWidth+1))
  await page.locator('.el-message').first().waitFor({state:'hidden'})
  await shot('history-phone')
  await page.setViewportSize({width:1046,height:909})
  console.log('PASS history scope, pending exclusion, reload, search, timeline and retry')
  const mine=await data('GET','/approvals/my',null,dev)
  assert.equal(mine.records.find(r=>r.id===duplicate.id).execAttempts,2)
  console.log('PASS failed action and explicit retry')
  await page.goto(base+'/teams/'+teamId)
  let submitted=0, deletes=0
  await page.route('**/api/approvals',r=>{
    if(r.request().method()!=='POST') return r.continue()
    submitted++
    return r.fulfill({json:{code:200,data:{}}})
  })
  await page.route('**/api/projects/'+projectId,r=>{
    if(r.request().method()!=='DELETE') return r.continue()
    deletes++
    return r.fulfill({json:{code:500,message:'模拟删除服务异常'}})
  })
  await page.locator('.td-project-card').first().hover()
  await page.locator('.td-project-card__del').first().click()
  await click(page.locator('.el-message-box:visible'),'确认删除')
  await page.getByText('模拟删除服务异常').waitFor()
  assert.equal(await page.locator('.el-message--error').count(),1)
  await page.waitForLoadState('networkidle')
  assert.equal(deletes,1)
  assert.equal(submitted,0)
  console.log('PASS no automatic approval after failed deletion')
  await page.setViewportSize({width:390,height:844})
  await click(page,'审批')
  const entry=page.locator('.approval-item').filter({hasText:'删除回归项目'})
  await click(entry,'审核删除')
  const box=page.locator('.el-message-box:visible')
  assert.ok((await box.innerText()).includes('#'+projectId))
  await click(box,'取消')
  await box.waitFor({state:'hidden'})
  await page.locator('.el-message--error').waitFor({state:'hidden'})
  assert.ok(await entry.evaluate(el=>el.scrollWidth<=el.clientWidth+1))
  await shot('team')
  await click(entry,'审核删除')
  await click(box,'确认删除项目')
  await entry.waitFor({state:'hidden'})
  assert.equal((await data('GET','/approvals/my',null,dev)).records.find(r=>r.id===deletion.id).execStatus,'SUCCESS')
  projectId=null
  assert.deepEqual(errors,[])
  console.log('PASS deletion impact, cancel, confirm and completion')
} catch (e) {
  await shot('failure')
  throw e
} finally {
  await browser?.close()
  if(projectId) await call('DELETE','/projects/'+projectId)
  if(teamId) await call('DELETE','/teams/'+teamId)
}
