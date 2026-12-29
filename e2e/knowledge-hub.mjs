// Run only against a disposable, seeded local database. Creates test data.
import assert from 'node:assert/strict'
import {createRequire} from 'node:module'
const api=process.env.MIMO_ISOLATED_API
assert.ok(/^http:\/\/127\.0\.0\.1:\d+\/api$/.test(api) && !api.includes(':8080/'))
const accounts={}
async function call(user,path,method='GET',data,deny=false){
  const res=await fetch(api+path,{method,headers:{'Content-Type':'application/json',...(accounts[user]?{Authorization:'Bearer '+accounts[user]}:{})},body:data===undefined?undefined:JSON.stringify(data)})
  const json=await res.json()
  if(deny)assert.ok([403,404,400].includes(json.code),path+' denial '+json.code)
  else assert.equal(json.code,200,path+' '+json.message)
  return json.data
}
for(const username of ['admin','zhangsan','lisi']){
  accounts[username]=(await call(username,'/auth/login','POST',{username,password:process.env.MIMO_SEED_ADMIN_PASSWORD ||'123456'})).token
}
const author='zhangsan'
const stamp=String(Date.now()).slice(-7)
const title='验收笔记'+stamp
await call(author,'/knowledge','POST',{title,content:'仅个人可读'})
const note=(await call(author,'/knowledge')).find(n=>n.title===title)
assert.equal(note.visibility,'PRIVATE')
const url='/knowledge/'+note.id
const verify=async (user,allowed)=>{
  assert.equal((await call(user,'/knowledge')).some(d=>d.id===note.id),allowed)
  await call(user,url,'GET',undefined,!allowed)
}
for (const [version,visibility] of ['PRIVATE','ADMIN','ALL'].entries()){
  if(version)await call(author,url,'PUT',{version,title,visibility,content:'版本'+version})
  await verify('admin',visibility!=='PRIVATE')
  await verify('lisi',visibility==='ALL')
  await verify(author,true)
}
await call('admin',url,'PUT',{title,version:3,visibility:'ALL'},true)
await call('lisi',url+'?version=3','DELETE',undefined,true)
await call(author,url,'PUT',{title,version:1},true)
await call(author,url+'?version=3','DELETE')
await verify('lisi',false)
assert.ok((await call(author,'/knowledge?trash=true')).some(n=>n.id===note.id))
await call(author,url+'/restore?version=4','POST')
await verify('lisi',true)
console.log('PASS three scopes, owner-only writes, stale update, private trash and restore')
const project=await call('admin','/projects','POST',{name:'文档协作'+stamp,key:'K'+stamp.slice(-5),teamId:1})
const pid=project.id
assert.ok((await call('admin','/projects/my')).some(p=>p.id===pid))
if(!(await call('admin','/projects/'+pid+'/members')).some(m=>m.userId===2))
  await call('admin','/projects/'+pid+'/members','POST',{userId:2,role:'ROLE_MEMBER'})
const create=(title,parentId)=>call('admin','/wiki/pages','POST',{title,projectId:pid,parentId,content:'正文'})
const parent=await create('首页')
const child=await create('计划',parent.id)
const path='/wiki/pages/'+child.id
await call(author,path+'/subscription?enabled=true','PUT')
await call('admin',path,'PUT',{title:'项目计划',content:'新正文'})
assert.ok((await call(author,'/notifications')).some(n=>n.relatedType==='WIKI'&&n.relatedId===child.id))
await call('admin','/wiki/pages/'+parent.id,'DELETE')
await call(author,path,'GET',undefined,true)
assert.equal((await call(author,'/wiki/tree?projectId='+pid)).length,0)
assert.equal((await call(author,'/wiki/trash?projectId='+pid))[0].total,2)
await call('admin','/wiki/pages/'+parent.id+'/recover','POST')
assert.equal((await call(author,path)).content,'新正文')
assert.ok((await call(author,path+'/versions')).length)
console.log('PASS project auto-listing, subscription, subtree recovery and version history')
const {chromium}=createRequire(import.meta.url)(process.env.PLAYWRIGHT_MODULE || 'playwright')
const browser=await chromium.launch()
try {
  const page=await browser.newPage({viewport:{width:1046,height:909}})
  const errors=[]
  page.on('pageerror',e=>errors.push(e.message))
  await page.addInitScript(token=>{
    localStorage.setItem('token',token)
    sessionStorage.setItem('mimo_tour_session_welcome','1')
    sessionStorage.setItem('mimo_tour_session_collab','1')
  },accounts[author])
  await page.route(process.env.MIMO_TEST_BASE+'/api/**',async route=>{
    const url=new URL(route.request().url())
    await route.continue({url:api+url.pathname.slice(4)+url.search})
  })
  await page.goto(process.env.MIMO_TEST_BASE+'/knowledge')
  await page.locator('.hub .row').getByText(title).waitFor({timeout:20000})
  await page.locator('.hub .projects a[href="/projects/'+pid+'/wiki"]').waitFor()
  const shot=async name=>{if(process.env.SHOTS)await page.screenshot({path:process.env.SHOTS+'/hub-'+name+'.png',animations:'disabled'})}
  await shot('desktop')
  const search=page.locator('.hub nav input')
  await search.fill('新正文')
  await search.press('Enter')
  await page.locator('.hit[href="/projects/'+pid+'/wiki?page='+child.id+'"]').waitFor()
  await search.fill('')
  console.log('PASS cross-project body search')
  await page.getByText('新建个人文档',{exact:true}).click()
  await page.getByPlaceholder('文档标题').fill('浏览器新建'+stamp)
  await page.locator('.tiptap').fill('操作测试')
  await page.locator('.scope').getByText('仅自己与管理员').click()
  await shot('create')
  await page.getByRole('button',{name:'保存',exact:true}).click()
  await page.locator('.hub .row').getByText('浏览器新建'+stamp).waitFor()
  await page.setViewportSize({width:390,height:844})
  await shot('mobile')
  await page.getByText('新建个人文档',{exact:true}).click()
  await page.locator('.scope').waitFor()
  await page.waitForTimeout(400)
  assert.ok(await page.locator('.scope').evaluate(el=>el.scrollWidth<=el.clientWidth+1))
  assert.ok(await page.locator('.note-dialog .el-dialog__footer').evaluate(el=>el.getBoundingClientRect().bottom<=innerHeight))
  await shot('scope')
  assert.deepEqual(errors,[])
  console.log('PASS real browser create, project link, mobile and console')
}finally{await browser.close()}
