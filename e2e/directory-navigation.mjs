import { createRequire } from 'node:module'
import assert from 'node:assert/strict'
const { chromium } = createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const base = process.env.MIMO_TEST_BASE
const path = process.env.MIMO_BOARD_PATH
assert.ok(base && /^\/projects\/\d+\/board$/.test(path))
const browser = await chromium.launch()
const page = await browser.newPage({ viewport:{width:1046,height:909}, reducedMotion:'reduce' })
page.setDefaultTimeout(12000)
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
    for (const name of ['welcome','board','collab']) sessionStorage.setItem('mimo_tour_session_'+name,'1')
  },session.token)
  const button = name => page.getByRole('button',{name,exact:true})
  const mobile = async name => {
    await page.setViewportSize({width:390,height:844})
    await page.waitForTimeout(400)
    assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth))
    await shot(name+'-mobile')
    await page.setViewportSize({width:1046,height:909})
  }
  await page.goto(base+'/admin/users')
  await page.locator('.row-main').first().waitFor()
  await shot('directory')
  await mobile('directory')
  await button('已停用').click()
  await page.locator('.status-filter [aria-pressed=true]').filter({hasText:'已停用'}).waitFor()
  await button('重置').click()
  await page.getByPlaceholder('用户名或邮箱').fill('admin')
  await button('查询').click()
  await page.locator('.row-main b').getByText('admin',{exact:true}).first().waitFor()
  console.log('PASS account filter and search')

  // 用受控候选集验证远程搜索。仅打开确认框，不提交。
  const person = {id:901,username:'测试成员',status:'ACTIVE',email:'test@example.org',manageable:true,
    openIssueCount:3,teamCount:1,projectCount:1,ownedTeamCount:0,ownedProjectCount:0}
  let failOnce = true
  await page.route('**/api/admin/users?*',async route=>{
    const q = new URL(route.request().url()).searchParams
    if (failOnce) {
      failOnce = false
      return route.fulfill({json:{code:500,message:'模拟账号读取失败'}})
    }
    if (q.get('keyword')==='empty') return route.fulfill({json:{code:200,data:{total:0,records:[]}}})
    const records = q.get('keyword')==='target'
      ? [{...person,id:1101,username:'target'}] : [person]
    return route.fulfill({json:{code:200,data:{total:records.length,records}}})
  })
  await button('重置').click()
  await page.getByText('账号列表加载失败',{exact:false}).first().waitFor()
  assert.equal(await page.locator('.el-message--error').count(),1)
  assert.equal(await page.getByText('没有匹配的账号').count(),0)
  await button('重试').click()
  await page.locator('.row-main').getByText('测试成员').waitFor()
  await page.getByPlaceholder('用户名或邮箱').fill('empty')
  await button('查询').click()
  await page.getByText('没有匹配的账号').waitFor()
  await button('重置').click()
  await page.locator('.row-main').getByText('测试成员').waitFor()
  console.log('PASS single error, retry and empty state')
  await button('交接').click()
  await page.locator('.handover input[role=combobox]').fill('target')
  await page.getByRole('option',{name:/target/}).click()
  await button('确认交接').click()
  await page.locator('.el-message-box').getByText(/target/).waitFor()
  await page.locator('.el-message-box').getByRole('button',{name:'取消'}).click()
  console.log('PASS remote candidate and cancel')

  await page.goto(base+'/')
  await page.locator('.dash-next__item-title').first().waitFor()
  const titles = await page.locator('.dash-next__item-title').allTextContents()
  assert.equal(new Set(titles).size,titles.length)
  await page.waitForTimeout(1600)
  await shot('home')
  await mobile('home')
  await page.locator('.dash-stat').nth(1).click()
  await page.locator('#dash-tasks').waitFor()
  await page.locator('.dash-hero__actions').getByText('创建团队').click()
  await page.getByRole('dialog',{name:'创建团队'}).waitFor()
  await page.getByRole('dialog').getByText('取消').click()
  await page.waitForURL(url=>url.pathname==='/teams'&&!url.searchParams.has('action'))
  console.log('PASS dashboard and team creation shortcut',titles.length)

  await page.goto(base+path)
  const columns = page.locator('[data-stage]')
  await columns.nth(2).waitFor()
  await shot('stages')
  await mobile('stages')
  await button('跳到列').click()
  await page.locator('.el-dropdown-menu:visible .el-dropdown-menu__item').last().click()
  await page.waitForTimeout(400)
  assert.ok(await columns.last().evaluate(e => e.getBoundingClientRect().right<=innerWidth+1))
  await page.locator('[data-test="column-add"]').click()
  await page.locator('.column-settings').waitFor()
  console.log('PASS stage navigation and create dialog')
  assert.deepEqual(errors,[])
} finally { await browser.close() }
