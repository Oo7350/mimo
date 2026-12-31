// 通知与邮箱请求全部使用浏览器模拟，工作项只读。
import { createRequire } from 'node:module'
import assert from 'node:assert/strict'
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const base = process.env.MIMO_TEST_BASE
const path = process.env.MIMO_STORY_PATH
assert.ok(base && /^\/projects\/\d+\/board\?issue=\d+$/.test(path))
const browser = await chromium.launch()
const page = await browser.newPage({ viewport:{width:1046,height:909}, reducedMotion:'reduce' })
page.setDefaultTimeout(12000)
const errors = []
page.on('pageerror', e=>errors.push(e.message))
page.on('console', m=>{if(m.type()==='error') errors.push(m.text())})
const shot = async name => {
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/inbox-'+name+'.png',animations:'disabled'})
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
  const issueId=Number(path.split('issue=')[1])
  const notes=['ASSIGNED','STATUS_CHANGED','MENTION','TASK_REVIEW_PENDING','ISSUE_CHANGE_REQUESTED'].map((type,i)=>({
    id:i+1,type,isRead:0,relatedType:'ISSUE',relatedId:issueId,createdAt:'2026-12-29T08:00:00',
    title:['新任务已指派','任务状态改变','有人提到了你','等待验收','需求变更'][i],content:'登录流程回归'
  }))
  const writes=[]
  let fail=true
  const ok=(r,data)=>r.fulfill({json:{code:200,data}})
  const fault=r=>r.fulfill({json:{code:500,message:'模拟连接失败'}})
  await page.route('**/api/notifications**',async r=>{
    const url=new URL(r.request().url()).pathname
    if(url.endsWith('/risks')) return ok(r,[])
    if(url.endsWith('unread-count')) return ok(r,{count:notes.filter(n=>!n.isRead).length})
    if(url.endsWith('read-all')) {
      writes.push('all')
      notes.forEach(n=>n.isRead=1)
      return ok(r,null)
    }
    if(url.endsWith('/read')) {
      const id=Number(url.split('/').at(-2))
      writes.push(id)
      if(id===2 && fail){fail=false;return fault(r)}
      notes.find(n=>n.id===id).isRead=1
      return ok(r,null)
    }
    return ok(r,notes)
  })
  let listFails=true, detailFails=true
  const accounts=[{id:1,emailAddress:'team@example.org',isDefault:1},{id:2,emailAddress:'dev@example.org'}]
  const emails=[{messageSeq:1,subject:'会议纪要',from:'team@example.org',seen:true},
    {messageSeq:2,subject:'版本验收',from:'dev@example.org',seen:false,snippet:'测试已完成'}]
  await page.route('**/api/email/**',async r=>{
    const {pathname,searchParams}=new URL(r.request().url())
    if(pathname.endsWith('/accounts')) return ok(r,accounts)
    if(pathname.endsWith('/inbox')){
      if(listFails){listFails=false;return fault(r)}
      if(searchParams.get('accountId')==='2') return ok(r,{account:accounts[1],messages:[]})
      return ok(r,{account:accounts[0],messages:emails})
    }
    if(pathname.endsWith('/messages/1')) {
      await new Promise(done=>setTimeout(done,750))
      return ok(r,{...emails[0],textBody:'慢响应'})
    }
    if(detailFails){detailFails=false;return fault(r)}
    return ok(r,{...emails[1],textBody:'新版本已验证'})
  })
  const bell=page.locator('.mimo-header__bell')
  const pop=page.locator('.notification-dropdown')
  const btn=(root,name)=>root.getByRole('button',{name,exact:true})
  await page.goto(base)
  await bell.click()
  await pop.getByText('新任务已指派').waitFor()
  await shot('notifications')
  assert.ok(!(await pop.locator('.notif-item__time').first().innerText()).includes('T08:00'))
  await btn(pop,'全部已读').click()
  await btn(page.locator('.el-message-box:visible'),'取消').click()
  assert.deepEqual(writes,[])
  if (!await pop.isVisible()) await bell.click()
  await pop.getByText('新任务已指派').waitFor()
  await btn(pop,'任务').click()
  await pop.getByText('只看未读').click()
  await btn(pop,'全选未读').click()
  await pop.getByText(/标为已读.*2/).click()
  await pop.getByText(/标为已读.*1/).waitFor()
  await page.getByText('模拟连接失败').first().waitFor()
  assert.deepEqual(writes,[1,2])
  await pop.getByText(/标为已读.*1/).click()
  await pop.getByText('已加载的通知中没有匹配项').waitFor()
  assert.deepEqual(writes,[1,2,2])
  for (const [group,tab] of [['提及','评论'],['验收','验收'],['审批','版本与变更']]) {
    if(!await pop.isVisible()) await bell.click()
    await btn(pop,group).click()
    await pop.locator('.notif-item__title').first().click()
    await page.locator('.issue-dialog:visible .el-tabs__item.is-active').filter({hasText:tab}).waitFor()
    await page.locator('.issue-dialog:visible .el-dialog__headerbtn').click()
    await page.locator('.issue-dialog:visible').waitFor({state:'hidden'})
  }
  assert.deepEqual(writes,[1,2,2,3,4,5])
  console.log('PASS selected notifications, partial failure retry and three routing targets')
  notes.forEach(n=>n.isRead=0)
  await page.goto(base+'/email/inbox')
  const inbox=page.locator('.inbox-page')
  await btn(inbox,'重试').click()
  const search=inbox.getByPlaceholder('搜索发件人、主题或摘要')
  await search.fill('测试已完成')
  assert.equal(await inbox.locator('.mail-item').count(),1)
  await search.clear()
  await inbox.getByText('只看未读').click()
  assert.equal(await inbox.locator('.mail-item').count(),1)
  await inbox.getByText('只看未读').click()
  await inbox.getByText('会议纪要').first().click()
  await inbox.getByText('版本验收').first().click()
  await btn(inbox,'重试').click()
  await inbox.getByText('新版本已验证').waitFor()
  await page.waitForTimeout(950)
  assert.equal(await inbox.locator('.mail-detail__text').innerText(),'新版本已验证')
  await shot('desktop')
  await page.setViewportSize({width:390,height:844})
  await btn(inbox,'返回邮件列表').click()
  await inbox.getByText('版本验收').first().waitFor()
  await shot('phone')
  assert.ok(await inbox.evaluate(el=>el.scrollWidth<=el.clientWidth+1))
  await inbox.locator('.account-picker').click()
  await page.locator('.el-select-dropdown__item:visible').filter({hasText:'dev@example.org'}).click()
  await inbox.getByText('收件箱为空').waitFor()
  await bell.click()
  await pop.getByText('新任务已指派').waitFor()
  assert.ok(await pop.evaluate(el=>el.getBoundingClientRect().left>=0 && el.getBoundingClientRect().right<=innerWidth))
  await shot('bell-phone')
  await btn(pop,'全部已读').click()
  await btn(page.locator('.el-message-box:visible'),'全部已读').click()
  await page.locator('.mimo-header__notification-badge .el-badge__content').waitFor({state:'hidden'})
  assert.equal(writes.filter(v=>v==='all').length,1)
  assert.deepEqual(errors,[])
  console.log('PASS email search, unread filter, retries, stale response, empty mailbox and phone')
} catch(e) {
  await shot('error')
  console.log(page.url(),errors)
  throw e
} finally {await browser.close()}
