// 仅登录和读取项目使用本地服务，工作项、附件和文档写入由浏览器模拟。
import { createRequire } from 'node:module'
import assert from 'node:assert/strict'
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const base = process.env.MIMO_TEST_BASE
const path = process.env.MIMO_STORY_PATH
assert.ok(base && /^\/projects\/\d+\/board\?issue=\d+$/.test(path))
const browser = await chromium.launch()
const page = await browser.newPage({ viewport:{width:1046,height:909}, reducedMotion:'reduce' })
page.setDefaultTimeout(40000)
const errors = []
page.on('pageerror', e=>errors.push(e.message))
page.on('console', m=>{if(m.type()==='error') errors.push(m.text())})
const shot = async name => {
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/workspace-'+name+'.png',animations:'disabled'})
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
  const root = base+path.split('/board')[0]
  const reply = (route,data,code=200)=>route.fulfill({json:{code,data,message:code===200?'ok':'测试上传失败'}})
  let cards=0,uploads=0
  await page.route('**/api/issues',route=>{
    if(route.request().method()!=='POST')return route.continue()
    cards++
    return reply(route,{id:810})
  })
  await page.route('**/api/attachments/upload',route=>{
    uploads++
    assert.match(route.request().postDataBuffer().toString(),/810/)
    return reply(route,{id:uploads},uploads===2?500:200)
  })
  const click = name=>page.getByRole('button',{name,exact:true}).last().click()
  const file = {name:'proof.txt',mimeType:'text/plain',buffer:Buffer.from('proof')}
  const paste = locator=>locator.evaluate(el=>{
    const transfer=new DataTransfer()
    transfer.items.add(new File(['image'],'example.png',{type:'image/png'}))
    el.dispatchEvent(new ClipboardEvent('paste',{clipboardData:transfer,bubbles:true,cancelable:true}))
  })
  await page.goto(root+'/board?create=1')
  const dialog=page.locator('.issue-dialog')
  await dialog.getByText('缺陷',{exact:true}).click()
  const title=dialog.locator('input[type=text]').first()
  await title.fill('附件回归')
  await dialog.locator('.file-zone input').setInputFiles(file)
  await paste(title)
  await dialog.locator('.file-zone').getByText(/2\/9/).waitFor()
  await dialog.locator('.file-zone').dispatchEvent('drop',{dataTransfer:await page.evaluateHandle(()=>{
    const transfer = new DataTransfer()
    transfer.items.add(new File(['log'],'output.txt'))
    return transfer
  })})
  await dialog.getByText(/3\/9/).waitFor()
  await dialog.getByText('移除').last().click()
  await shot('create')
  await click('创建')
  await click('重试上传')
  await dialog.waitFor({state:'hidden'})
  assert.equal(cards,1)
  assert.equal(uploads,3)
  console.log('PASS one issue and retry remaining attachment')
  const id=Number(path.split('issue=')[1])
  await page.route('**/api/gantt/project/*',route=>reply(route,[
    {id,title:'设计检查',planStartDate:'2026-12-01',planEndDate:'2026-12-01',type:'TASK',status:'DONE'},
    {id:id+1,title:'交付验收',planStartDate:'2026-12-02',planEndDate:'2026-12-05',type:'BUG',dependencies:JSON.stringify([id])}]))
  await page.evaluate(()=>sessionStorage.setItem('mimo_tour_session_collab','1'))
  await page.goto(root+'/gantt')
  await page.locator('.timeline line').waitFor({state:'attached'})
  await shot('gantt')
  await clickFilter()
  async function clickFilter(){
    const group=page.locator('.gantt-page__hero-extra')
    await group.getByText('任务',{exact:true}).click()
    assert.equal(await page.locator('.timeline button').count(),1)
  }
  await page.locator('.timeline button').first().click()
  await dialog.waitFor()
  console.log('PASS dependency and board link')
  let doc={id:901,title:'演示文档',content:'## 正文',version:1}
  const second={id:902,title:'迭代计划',content:'## 里程碑\n\n'+'计划说明\n\n'.repeat(70),version:1}
  let files=[]
  await page.route('**/api/wiki/**',route=>{
    const url=new URL(route.request().url()).pathname
    const method=route.request().method()
    if(url.endsWith('/tree'))return reply(route,[doc,second])
    if(url.endsWith('/902'))return reply(route,second)
    if(url.endsWith('/902/attachments'))return reply(route,[])
    if(url.endsWith('/download'))return route.fulfill({body:Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=','base64'),contentType:'image/png'})
    if(url.endsWith('/attachments/22')){files=[];return reply(route,null)}
    if(url.endsWith('/901/attachments')){
      if(method==='POST'){files=[{id:22,fileName:'example.png'}];return reply(route,files[0])}
      return reply(route,files)
    }
    if(method==='POST'||method==='PUT')doc={...doc,...route.request().postDataJSON()}
    return reply(route,doc)
  })
  await page.evaluate(()=>sessionStorage.removeItem('mimo_tour_session_collab'))
  await page.goto(root+'/wiki')
  await page.locator('.library-home').click()
  await page.waitForTimeout(950)
  assert.equal(await page.locator('.driver-overlay').count(),0)
  await page.locator('.recent').first().waitFor()
  await shot('home')
  await page.locator('.templates button').nth(2).click()
  await page.getByPlaceholder('页面标题').fill('周会')
  const rich=page.locator('.writer .tiptap')
  await rich.locator('th').first().click()
  await click('加一列')
  await click('加一行')
  assert.equal(await rich.locator('tr').count(),3)
  assert.equal(await rich.locator('th').count(),4)
  await rich.locator('h2').first().click()
  await page.keyboard.press('End')
  await click('加粗')
  await page.keyboard.insertText('会议 Notes')
  await rich.locator('strong').waitFor()
  await shot('rich')
  await page.locator('.rich input[type=file]').setInputFiles({name:'inline.png',mimeType:'image/png',buffer:Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=','base64')})
  await rich.locator('img[src^="data:"]').waitFor({state:'attached'})
  await click('Markdown')
  assert.ok((await page.locator('.writer textarea').inputValue()).includes('**会议 Notes**'))
  await click('富文本')
  await rich.locator('strong').waitFor()
  await click('预览')
  await page.locator('.writer article table').waitFor()
  await shot('wiki')
  await click('创建')
  await page.locator('.wiki__page-title').getByText('周会').waitFor()
  await page.locator('.reading-body img[src^="data:"]').waitFor({state:'attached'})
  assert.equal(await page.locator('.reading-body tr').count(),3)
  await click('编辑')
  await rich.locator('h2').first().click()
  await paste(rich)
  await rich.locator('img[alt="example.png"]').waitFor()
  await click('Markdown')
  await page.waitForFunction(()=>document.querySelector('.writer textarea')?.value.includes('/22/download'))
  await click('保存')
  await page.locator('article img[src^="blob:"]').waitFor()
  assert.ok(!doc.content.includes('token='))
  await page.locator('.wiki__attachment-actions button').last().click()
  await page.locator('.el-message-box__btns button').last().click()
  await page.locator('.wiki__attachment').waitFor({state:'detached'})
  const split=page.locator('.divider')
  const box=await split.boundingBox()
  await page.mouse.move(box.x+3,box.y+20)
  await page.mouse.down()
  await page.mouse.move(box.x+60,box.y+20,{steps:5})
  await page.mouse.up()
  assert.ok((await split.boundingBox()).x>box.x+30)
  await split.dblclick()
  assert.ok(Math.abs((await split.boundingBox()).x-box.x)<2)
  await click('编辑')
  await click('Markdown')
  await page.locator('.writer textarea').fill('未保存的会议纪要')
  await page.locator('.wiki__tree-label').getByText('迭代计划').click()
  const reader=page.locator('.wiki__content')
  await reader.locator('h2.wiki__page-title').getByText('迭代计划').waitFor()
  await reader.evaluate(el=>el.scrollTop=320)
  const tabs=page.locator('.doc-tabs')
  await tabs.getByTitle('周会').click()
  await click('Markdown')
  await page.locator('.writer textarea').waitFor()
  assert.equal(await page.locator('.writer textarea').inputValue(),'未保存的会议纪要')
  await shot('tabs')
  await click('关闭 周会')
  await page.locator('.el-message-box__btns button').first().click()
  await tabs.getByTitle('迭代计划').click()
  await reader.locator('h2.wiki__page-title').getByText('迭代计划').waitFor()
  assert.ok(await reader.evaluate(el=>el.scrollTop>=300))
  doc.version++
  await tabs.getByTitle('周会').click()
  await page.getByText(/原文已有新版本/).waitFor()
  assert.ok(await page.locator('.wiki__editor-actions button').first().isDisabled())
  await click('关闭 周会')
  await page.locator('.el-message-box__btns button').last().click()
  await reader.locator('h2.wiki__page-title').getByText('迭代计划').waitFor()
  await page.locator('.toggle-dir').click()
  assert.ok(!await page.locator('.wiki__sidebar').isVisible())
  await page.locator('.toggle-dir').click()
  await tabs.getByTitle('迭代计划').click({button:'middle'})
  await page.locator('.templates').waitFor()
  console.log('PASS wiki resize, tabs, reading position, unsaved draft and conflict')
  await page.setViewportSize({width:390,height:844})
  await page.locator('.library-home').click()
  await page.locator('.wiki__tree-label').getByText('周会').click()
  await tabs.getByTitle('周会').waitFor()
  await page.locator('.wiki__tree-label').getByText('迭代计划').click()
  await tabs.getByTitle('迭代计划').waitFor()
  await click('标签管理')
  await page.getByText('关闭其他标签',{exact:true}).click()
  await tabs.getByTitle('周会').waitFor({state:'detached'})
  await click('标签管理')
  await page.getByText('关闭全部标签',{exact:true}).click()
  await page.locator('.templates button').first().click()
  await page.waitForTimeout(350)
  await shot('mobile')
  assert.ok(await page.locator('.el-dialog:visible').last().evaluate(el=>el.scrollWidth<=el.clientWidth+1))
  assert.deepEqual(errors,[])
  console.log('PASS wiki template, preview, authenticated image, deletion, phone and console')
} catch(e){
  await shot('error')
  console.log(errors)
  throw e
} finally {await browser.close()}
