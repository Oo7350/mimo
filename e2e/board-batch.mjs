// 真实项目只读，模拟看板列表及所有写入。
import { createRequire } from 'node:module'
import assert from 'node:assert/strict'
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const base = process.env.MIMO_TEST_BASE
const path = process.env.MIMO_STORY_PATH
assert.ok(base && /^\/projects\/\d+\/board\?issue=\d+$/.test(path))
const browser = await chromium.launch()
const page = await browser.newPage({ viewport:{width:1046,height:909}, reducedMotion:'reduce' })
page.setDefaultTimeout(8000)
const errors = []
page.on('pageerror', e=>errors.push(e.message))
page.on('console', m=>{if(m.type()==='error') errors.push(m.text())})
const shot = async name => {
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/batch-'+name+'.png',animations:'disabled'})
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
    for(const topic of ['welcome','board','collab']) sessionStorage.setItem('mimo_tour_session_'+topic,'1')
  },session.token)
  const issueId=Number(path.split('=')[1])
  const id=path.split('/')[2]
  const writes=[]
  const reply=(r,data,code=200)=>r.fulfill({json:{code,data,message:'工作流不允许此操作'}})
  await page.route('**/api/board/'+id,async r=>{
    const res=await r.fetch()
    const board=(await res.json()).data
    const source=board.columns.flatMap(c=>c.issues).find(i=>i.id===issueId)
    assert.ok(source)
    for(const c of board.columns) c.issues=[]
    const col=board.columns[0]
    col.issues=[1,2,3].map(n=>({...source,id:n,issueKey:'QA-'+n,title:'批量测试 '+n,columnId:col.id,
      status:'TODO',priority:'LOW',assigneeId:null,assigneeName:null,sprintId:n===3?1:null,type:'TASK'}))
    await reply(r,board)
  })
  for(const url of ['**/api/issues','**/api/board/issue/move']) await page.route(url,r=>{
    if(r.request().method()!=='PUT') return r.continue()
    writes.push(r.request().postDataJSON())
    return reply(r,{},writes.length===2?409:200)
  })
  await page.goto(base+path.split('?')[0])
  const d=page.locator('.batch-dialog:visible')
  const click=(scope,name)=>scope.getByRole('button',{name,exact:true}).first().click()
  const option=async (n,index)=>{
    await page.locator('.el-select-dropdown__item:visible').first().waitFor({state:'hidden'})
    await d.locator('.el-select').nth(n).locator('input:enabled').waitFor()
    await d.locator('.el-select').nth(n).click()
    await page.locator('.el-select-dropdown__item:visible').nth(index).click()
  }
  const confirm=()=>click(page.locator('.el-message-box:visible'),'确认应用')
  for(const action of [0,1,2,3]){
    await click(page,'批量操作')
    if(action) await option(0,action)
    await option(1,action===3?1:0)
    await d.getByText('全选当前结果').click()
    if(action===1) await page.setViewportSize({width:390,height:844})
    await click(d,'应用到 3 项')
    await confirm()
    await d.getByText('关闭',{exact:true}).waitFor()
    if(!action){
      await d.getByText('工作流不允许此操作').waitFor()
      assert.equal(await page.locator('.el-message--error').count(),0)
      await shot('partial')
      await click(d,'重试失败项')
      await confirm()
      await d.getByText(/成功 3/).waitFor()
      assert.deepEqual(writes.map(i=>i.id),[1,2,3,2])
    }else if(action===1 || action===2){
      await d.getByText(/成功 2 · 跳过 1/).waitFor()
      if(action===1) await shot('phone')
    }else await d.getByText(/成功 3/).waitFor()
    await click(d,'关闭')
    await d.waitFor({state:'hidden'})
    await page.setViewportSize({width:1046,height:909})
  }
  assert.equal(writes.length,11)
  assert.ok(writes.slice(0,4).every(i=>i.assigneeId))
  assert.ok(writes.slice(4,6).every(i=>i.priority==='HIGHEST' && i.id!==3))
  assert.ok(writes.slice(6,8).every(i=>i.sprintId && i.id!==3))
  assert.ok(writes.slice(8).every(i=>i.targetColumnId))
  assert.deepEqual(errors,[])
  console.log('PASS four actions, skipped governed fields, partial failure and retry only failed items')
} catch(e){await shot('failure');throw e} finally{await browser.close()}
