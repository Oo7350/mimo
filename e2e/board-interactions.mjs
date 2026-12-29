// 只读检查，目标为已有的、已排入迭代的故事。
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
  if(process.env.SHOTS) await page.screenshot({path:process.env.SHOTS+'/board-'+name+'.png',animations:'disabled'})
}
try {
  const login = await page.request.post(base+'/api/auth/login',{data:{
    username:process.env.MIMO_SEED_ADMIN_USERNAME || 'admin',
    password:process.env.MIMO_SEED_ADMIN_PASSWORD || '123456',
  }})
  assert.ok(login.ok())
  const session = (await login.json()).data
  await page.addInitScript(token=>{
    sessionStorage.setItem('mimo_tour_session_board','1')
    localStorage.setItem('token',token)
    sessionStorage.setItem('mimo_tour_session_welcome','1')
  },session.token)
  const board = base+path.split('?')[0]
  let moves = 0
  await page.route('**/api/board/issue/move',route=>{
    moves++
    return route.fulfill({json:moves===1 ? {code:409,message:'模拟移动冲突'} : {code:200,data:null}})
  })
  await page.goto(board)
  const cards = page.locator('.board__drag-item:not(.is-hidden) .issue-card-wrapper:visible')
  await cards.first().waitFor()
  const search = page.locator('.board__search input')
  const tabs = page.locator('.board__tab')
  const button = name=>page.getByRole('button',{name,exact:true}).first()
  const key = await cards.first().locator('[class$="-card__key"]').first().innerText()
  await shot('default')
  await search.fill(' '+key.toLowerCase()+' ')
  await cards.first().waitFor()
  assert.ok((await cards.first().innerText()).includes(key))
  await button('只看我的').click()
  assert.equal(await search.inputValue(),' '+key.toLowerCase()+' ')
  assert.equal(await button('只看我的').getAttribute('aria-pressed'),'true')
  await button('清空筛选').click()
  await button('筛选').click()
  await button('全员泳道').click()
  await page.locator('.board__lane').first().waitFor()
  await button('全员泳道').click()
  await button('筛选').click()
  await cards.first().locator('.issue-card__open').press('Enter')
  const dialog = page.locator('.issue-dialog:visible')
  await dialog.locator('.el-dialog__title').filter({hasText:key}).waitFor()
  await dialog.locator('.el-dialog__headerbtn').click()
  await dialog.waitFor({state:'hidden'})
  await tabs.nth(1).click()
  await cards.first().waitFor()
  const bug = await cards.first().locator('[class$="-card__key"]').first().innerText()
  await search.fill('missing-999999')
  assert.equal(await cards.count(),0)
  assert.equal(await tabs.nth(1).locator('.board__tab-count').innerText(),'0')
  await search.fill(bug)
  await cards.first().waitFor()
  await shot('bug')
  await page.locator('.board__view-switcher button').nth(1).click()
  await page.locator('.bug-table-view .el-table__row').filter({hasText:bug}).first().waitFor()
  await button('新建缺陷').click()
  await dialog.getByPlaceholder(/缺陷标题/).waitFor()
  console.log('PASS filters, swimlanes, keyboard detail, defect search and creation')
  await page.goto(board)
  await cards.first().waitFor()
  const source = cards.first()
  const sourceId = await source.getAttribute('data-issue-id')
  const target = page.locator('.board__columns:not(.board__columns--bugs) .board__column-body').nth(1)
  const from = await source.boundingBox()
  const to = await target.boundingBox()
  async function drag() {
    await page.mouse.move(from.x+40,from.y+34)
    await page.mouse.down()
    await page.mouse.move(to.x+80,to.y+30,{steps:24})
    await page.waitForTimeout(300)
  }
  await drag()
  await page.locator('.column-drop-target').waitFor({timeout:2500})
  await shot('drag')
  await page.mouse.up()
  await page.getByText('模拟移动冲突').first().waitFor()
  await page.locator('.board__column-body').first().locator('[data-issue-id="'+sourceId+'"]').waitFor()
  assert.equal(moves,1)
  assert.equal(await page.locator('.el-message--error').count(),1)
  assert.equal(await page.locator('.column-drop-target').count(),0)
  console.log('PASS drag preview, single error and rollback')
  await page.locator('.el-message--error').waitFor({state:'hidden'})
  await drag()
  await page.mouse.up()
  await target.locator('[data-issue-id="'+sourceId+'"]').waitFor()
  await button('筛选').click()
  await button('全员泳道').click()
  await target.locator('[data-issue-id="'+sourceId+'"]').waitFor()
  assert.equal(moves,2)
  await button('筛选 · 1').click()
  console.log('PASS simulated move followed by swimlane grouping')
  await page.setViewportSize({width:390,height:844})
  await shot('mobile')
  assert.ok(await page.locator('.board').evaluate(el=>el.scrollWidth<=el.clientWidth+1))
  assert.deepEqual(errors,[])
  console.log('PASS narrow board and console')
} catch(e) {
  await shot('error')
  console.log(page.url(),errors)
  throw e
} finally {await browser.close()}
