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
  const pages=[{id:1,title:'交付计划',content:'## 目标\n\n验证中文内容',version:1},{id:2,title:'子文档',parentId:1,content:'正文'}]
  const writes=[]
  await page.route('**/api/wiki/**',route=>{
    const url=new URL(route.request().url()).pathname
    if(url.endsWith('/tree'))return reply(route,pages)
    if(url.endsWith('/attachments'))return reply(route,[])
    if(route.request().method()==='POST'){
      const doc=route.request().postDataJSON()
      writes.push(doc)
      if(writes.length===2)return reply(route,null,500)
      pages.push({...doc,id:pages.length+1})
      return reply(route,pages.at(-1))
    }
    return reply(route,pages[0])
  })

  await page.addInitScript(()=>sessionStorage.setItem('mimo_tour_session_collab','1'))
  await page.goto(root+'/wiki')
  await page.locator('.recent').first().click()
  const click=name=>page.getByRole('button',{name,exact:true}).last().click()
  await page.locator('.wiki__page-actions').getByText('收藏').click()
  await page.locator('.library-tools').getByText('收藏').click()
  await page.locator('.star-link').waitFor()
  await shot('files')
  const download=async fn=>{
    const [d]=await Promise.all([page.waitForEvent('download',{timeout:25000}),fn()])
    return (await import('node:fs/promises')).readFile(await d.path())
  }
  let word
  for(const [name,ext] of [['Word','docx'],['PDF','pdf'],['Markdown','md'],['网页','html'],['纯文本','txt']]){
    await page.locator('.wiki__page-actions').getByText('导出',{exact:true}).click()
    const data=await download(()=>page.getByText(name+' (.'+ext+')',{exact:true}).click())
    if(ext==='docx')word=data
    else if(ext==='pdf')assert.ok(data.toString().startsWith('%PDF')&&data.length>4000)
    else assert.ok(data.toString().includes('验证中文内容'))
    console.log('PASS',ext,data.length)
  }
  await click('批量导出')
  const zip=await download(()=>click('下载 ZIP'))
  const {unzipSync}=createRequire(new URL('../frontend/package.json',import.meta.url))('fflate')
  assert.ok(Object.keys(unzipSync(zip)).includes('交付计划/子文档-2.md'))
  await page.locator('.transfer').getByText('导入文件').click()
  await page.locator('.transfer input[type=file]').setInputFiles([['计划.docx',word],['周报.md','# 报告'],['需求.html','<h2>目标</h2><script>bad()</script>'],['笔记.txt','笔记']].map(([name,data])=>({name,buffer:Buffer.from(data),mimeType:'application/octet-stream'})))
  const commit=page.locator('.el-dialog:visible .el-dialog__footer .el-button--primary')
  await page.getByText('请核对文档标题').waitFor()
  await shot('import')
  await commit.click()
  await page.getByText(/导入中断/).waitFor()
  await commit.click()
  await page.getByText('已导入 4 篇').waitFor()
  assert.equal(writes.length,5)
  assert.ok(writes[0].content.includes('验证中文内容'))
  assert.equal(writes[3].content,'## 目标')
  assert.deepEqual(errors,[])
  console.log('PASS ZIP, DOCX roundtrip, batch retry and sanitized HTML')
} catch(e){await shot('files-error');console.log(errors);throw e}
finally{await browser.close()}
