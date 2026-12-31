<template>
  <main class="hub">
    <header>
      <div><small>MIMO / KNOWLEDGE</small><h1>总知识库</h1></div>
      <el-button type="primary" :icon="Plus" @click="edit()">新建个人文档</el-button>
    </header>
    <nav aria-label="知识库范围">
      <button v-for="item in sections" :key="item" :aria-pressed="section===item" @click="section=item">{{item}}</button>
      <div class="hub-search">
      <el-input v-model="query" :prefix-icon="Search" :placeholder="projectScope?'标题、作者、项目或正文':'搜索文档标题或作者'" clearable @keyup.enter="searchProjects"/>
      <el-button v-if="projectScope" :loading="searching" :disabled="!query.trim() || projectsBusy || projectsFailed" @click="searchProjects">搜项目正文</el-button>
      </div>
    </nav>
    <section v-if="searched && projectScope">
      <h2>项目文档匹配 <small>{{hits.length}} 篇 · {{searchedCount}} / {{projects.length}} 个项目</small></h2>
      <p v-if="searchFailed">查询中断，已保留前面的结果。<el-button link @click="searchProjects">重新查询</el-button></p>
      <p v-else-if="searching">正在检索可访问的项目…</p>
      <p v-else-if="!hits.length">没有匹配的项目文档</p>
      <router-link v-for="hit in hits" class="row hit" :key="hit.id" :to="'/projects/'+hit.pid+'/wiki?page='+hit.id">
        <el-icon><Document/></el-icon>
        <div class="title"><strong>{{hit.title}}</strong><small>{{hit.project}} · {{hit.authorName}}</small></div>
        <el-icon><ArrowRight/></el-icon>
      </router-link>
    </section>
    <section v-if="projectScope" v-loading="projectsBusy">
      <h2>项目知识库 <small>{{projectRows.length}}</small></h2>
      <el-alert v-if="projectsFailed" type="error" :closable="false">项目加载失败 <el-button link @click="loadProjects">重试</el-button></el-alert>
      <div class="projects">
        <router-link v-for="p in projectRows" :key="p.id" :to="'/projects/'+p.id+'/wiki'">
          <el-icon><Collection/></el-icon><span>{{p.name}}</span><el-icon><ArrowRight/></el-icon>
        </router-link>
      </div>
      <p v-if="!projectRows.length && !projectsBusy && !projectsFailed">{{query?'未找到匹配项目':'加入或创建项目后，这里会自动出现对应知识库。'}}</p>
    </section>
    <section v-if="section!=='项目知识库'" v-loading="loading">
      <h2>{{trash?'个人文档回收站':section==='全部'?'个人与共享文档':section}} <small>{{filtered.length}}</small></h2>
      <el-alert v-if="failed" type="error" :closable="false">文档加载失败 <el-button link @click="load">重试</el-button></el-alert>
      <p v-else-if="!loading && !filtered.length">{{query?'没有找到匹配的文档':trash?'回收站为空':'还没有文档'}}</p>
      <div v-for="note in filtered" :key="note.id" class="row">
        <el-icon><Document/></el-icon>
        <div class="title">
          <strong v-if="trash">{{note.title}}</strong>
          <button v-else @click="read(note.id)">{{note.title}}</button>
          <small>{{note.authorName}} · {{note.updatedAt?.replace('T',' ').slice(0,16)}}</small>
        </div>
        <el-tag :type="note.visibility==='ALL'?'success':'info'">{{labels[note.visibility]}}</el-tag>
        <el-button v-if="trash" link type="primary" :disabled="working" @click="move(note,true)">恢复</el-button>
        <el-button v-else-if="note.mine" link type="danger" :disabled="working" @click="move(note,false)">移入回收站</el-button>
      </div>
    </section>
    <el-dialog class="note-dialog" v-model="visible" :title="editing?(form.id?'编辑个人文档':'新建个人文档'):'阅读文档'" width="min(920px,96vw)" top="5vh"
      destroy-on-close :close-on-click-modal="false" :before-close="close">
      <template v-if="editing">
        <div :inert="working">
          <el-input v-model="form.title" placeholder="文档标题" maxlength="200" size="large"/>
          <div class="scope">谁可以查看
            <el-radio-group v-model="form.visibility">
              <el-radio-button v-for="(label,key) in labels" :key="key" :value="key">{{label}}</el-radio-button>
            </el-radio-group>
          </div>
          <small>{{tips[form.visibility]}}。只有你可以编辑和删除。</small>
          <WikiWriter v-model="form.content" @busy="uploading=$event"/>
        </div>
      </template>
      <template v-else>
        <h2>{{form.title}}</h2>
        <small>{{form.authorName}} · {{labels[form.visibility]}}</small>
        <WikiContent :content="form.content"/>
      </template>
      <template #footer>
        <el-button :disabled="working" @click="close(()=>visible=false)">关闭</el-button>
        <el-button v-if="editing" type="primary" :loading="working" :disabled="uploading || !form.title.trim()" @click="save">保存</el-button>
        <el-button v-else-if="form.mine" type="primary" @click="editing=true">编辑</el-button>
      </template>
    </el-dialog>
  </main>
</template>
<script setup lang="ts">
import {ref,computed,onMounted,watch,onBeforeUnmount} from 'vue'
import {onBeforeRouteLeave,onBeforeRouteUpdate,useRoute,useRouter} from 'vue-router'
import {ElMessage,ElMessageBox} from 'element-plus'
import {Search,Plus,Collection,Document,ArrowRight} from '@element-plus/icons-vue'
import {searchWiki} from '@/api/wiki'
import {getMyProjects} from '@/api/project'
import request from '@/api/request'
import WikiWriter from './WikiWriter.vue'
import WikiContent from './WikiContent.vue'
import {stripTokens} from '@/utils/wikiFiles'
const labels={PRIVATE:'仅自己',ALL:'所有人',ADMIN:'仅自己与管理员'}
const tips={PRIVATE:'只有你可以查看，管理员也不可见',ALL:'所有已登录用户均可查看',ADMIN:'仅你与系统管理员可以查看'}
interface Note {id?:number;title:string;content:string;visibility:keyof typeof labels;mine?:boolean;authorName?:string;updatedAt?:string;version?:number}
const empty=():Note=>({title:'',content:'',visibility:'PRIVATE'})
const form=ref<Note>(empty())
const sections=['全部','我的文档','共享给我','项目知识库','回收站']
const section=ref('全部'),query=ref('')
const trash=computed(()=>section.value==='回收站')
const notes=ref<Note[]>([]),projects=ref<{id:number;name:string}[]>([])
const loading=ref(false),failed=ref(false),projectsBusy=ref(false),projectsFailed=ref(false)
const editing=ref(false),visible=ref(false),working=ref(false),uploading=ref(false)
const original=ref('')
const dirty=computed(()=>visible.value && editing.value && original.value!==JSON.stringify(form.value))
const matches=(s:string)=>s.toLowerCase().includes(query.value.trim().toLowerCase())
const projectRows=computed(()=>projects.value.filter(p=>matches(p.name)))
const filtered=computed(()=>notes.value.filter(n=>matches(n.title+' '+n.authorName) &&
  (section.value==='我的文档'?n.mine:section.value==='共享给我'?!n.mine:true)))
const projectScope=computed(()=>section.value==='全部'||section.value==='项目知识库')
const hits=ref<{id:number;pid:number;title:string;project:string;authorName?:string}[]>([])
const searching=ref(false),searched=ref(false),searchFailed=ref(false),searchedCount=ref(0)
let generation=0
function clearHits(){
  generation++
  hits.value=[]
  searching.value=false
  searched.value=false
  searchFailed.value=false
  searchedCount.value=0
}
watch([query,section],clearHits)
onBeforeUnmount(clearHits)
async function searchProjects(){
  const q=query.value.trim()
  if(!projectScope.value || !q || searching.value || projectsBusy.value || projectsFailed.value)return
  clearHits()
  const ticket=generation
  searching.value=true
  searched.value=true
  try{
    for(const project of projects.value){
      const result=await searchWiki(project.id,q)
      if(ticket!==generation)return
      hits.value.push(...result.data.map(({id,title,authorName})=>({id,title,authorName,pid:project.id,project:project.name})))
      searchedCount.value++
    }
  }catch{if(ticket===generation)searchFailed.value=true}
  finally{if(ticket===generation)searching.value=false}
}
let seq=0,reading=0
async function loadProjects(){
  projectsBusy.value=true
  projectsFailed.value=false
  try{projects.value=(await getMyProjects()).data || []}
  catch{projectsFailed.value=true}
  finally{projectsBusy.value=false}
}
async function load(){
  const id=++seq
  loading.value=true
  failed.value=false
  notes.value=[]
  try{
    const result=await request.get('/knowledge',{params:{trash:trash.value}})
    if(seq===id)notes.value=result.data
  }catch{if(seq===id)failed.value=true}
  finally{if(seq===id)loading.value=false}
}
function edit(){
  reading++
  form.value=empty()
  original.value=JSON.stringify(form.value)
  editing.value=true
  visible.value=true
}
async function read(id?:number){
  const ticket=++reading
  const result=await request.get('/knowledge/'+id)
  if(ticket!==reading)return
  form.value=result.data
  original.value=JSON.stringify(form.value)
  editing.value=false
  visible.value=true
}
async function save(){
  if(working.value || uploading.value)return
  working.value=true
  try{
    const {id,version,title,content,visibility}=form.value
    const data={version,title,content:stripTokens(content),visibility}
    if(id)await request.put('/knowledge/'+id,data)
    else await request.post('/knowledge',data)
    visible.value=false
    ElMessage.success('文档已保存')
    query.value=''
    if(trash.value)section.value='我的文档'
    else {section.value='我的文档';await load()}
  }finally{working.value=false}
}
async function move(n:Note,restore:boolean){
  if(working.value)return
  if(!await ElMessageBox.confirm(restore?'恢复后将重新按原来的可见范围开放。':'文档将停止共享，可在个人回收站恢复。',restore?'恢复文档':'移入回收站').then(()=>true,()=>false))return
  working.value=true
  try{
    const url='/knowledge/'+n.id
    const params={version:n.version}
    if(restore)await request.post(url+'/restore',null,{params})
    else await request.delete(url,{params})
    await load()
  }finally{working.value=false}
}
async function canLeave(){
  if(working.value)return false
  return !dirty.value || await ElMessageBox.confirm('未保存的内容将丢失。','放弃修改？').then(()=>true,()=>false)
}
async function close(done:()=>void){if(await canLeave())done()}
function unload(e:BeforeUnloadEvent){if(dirty.value){e.preventDefault();e.returnValue=true}}
const route=useRoute(),router=useRouter()
onBeforeRouteLeave(canLeave)
onBeforeRouteUpdate((to,from)=>to.query.note!==from.query.note ? canLeave() : true)
watch(()=>route.query.note,async value=>{
  const id=Number(value)
  if(!Number.isSafeInteger(id)||id<=0)return
  await read(id)
},{immediate:true})
watch(visible,open=>{
  if(!open && route.query.note) {
    const query={...route.query}
    delete query.note
    void router.replace({query})
  }
})
watch(section,()=>reading++)
watch(trash,load)
onMounted(()=>{load();loadProjects();window.addEventListener('beforeunload',unload)})
onBeforeUnmount(()=>window.removeEventListener('beforeunload',unload))
</script>
<style scoped>
.hub{max-width:1140px;margin:auto;padding:clamp(8px,2vw,30px);color:var(--el-text-color-primary)}
header,nav,.row,.scope,.projects a{display:flex;align-items:center;gap:12px;flex-wrap:wrap}
header{justify-content:space-between;padding-bottom:22px}
header small{color:var(--el-color-primary);letter-spacing:2px;font-weight:700}
h1{margin:4px 0 0;font-size:28px}
nav{border-bottom:1px solid var(--el-border-color);padding-bottom:12px;gap:4px}
button:not(.el-button){cursor:pointer;border:none;background:none;color:inherit;font-weight:600;font-size:14px;text-align:left}
nav button:not(.el-button){padding:9px 12px;border-radius:9px}
nav button[aria-pressed=true],nav button:not(.el-button):hover{background:var(--el-color-primary-light-9);color:var(--el-color-primary)}
.hub-search{display:flex;align-items:center;gap:6px;flex:1 0 min(300px,100%);max-width:420px;margin-left:auto}
.hub-search .el-input{flex:1;min-width:0}
@media(max-width:1130px){.hub-search{max-width:none;flex-basis:100%;margin-top:6px}}
h2{font-size:18px;margin:0 0 14px;overflow-wrap:anywhere}
small,p{color:var(--el-text-color-secondary);font-size:13px}
section{margin-top:26px}
.projects{display:grid;grid-template-columns:repeat(auto-fill,minmax(min(220px,100%),1fr));gap:10px}
.projects a,.row{background:var(--el-bg-color);padding:16px;border:1px solid var(--el-border-color-lighter)}
.projects a{flex-wrap:nowrap;border-radius:12px;color:inherit;text-decoration:none}
.projects span,.title{flex:1;overflow-wrap:anywhere}
.projects a:hover,.row button:hover{color:var(--el-color-primary);border-color:var(--el-color-primary)}
.hit {color:inherit;text-decoration:none}.hit:hover{color:var(--el-color-primary)}
.row+.row{border-top:0}
.title small{display:block;margin-top:6px}
.title button{padding:0}
.scope{margin:14px 0}
@media(max-width:640px){nav .el-input{max-width:none}.row{gap:8px}.title{min-width:70%}}
.hub :deep(.note-dialog){display:flex;flex-direction:column;max-height:90dvh;margin-bottom:0}
.hub :deep(.note-dialog .el-dialog__body){overflow-y:auto;min-height:0}
.hub :deep(.note-dialog .el-dialog__footer){flex-shrink:0}
</style>
