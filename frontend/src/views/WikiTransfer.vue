<template>
  <el-dialog v-model="visible" title="文档导入与导出" width="min(700px,96vw)" top="6vh" destroy-on-close
    :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy">
    <div class="transfer" :inert="busy">
      <el-radio-group v-model="mode">
        <el-radio-button value="in">导入文件</el-radio-button>
        <el-radio-button value="out">批量导出</el-radio-button>
      </el-radio-group>
      <template v-if="mode==='in'">
        <button class="drop" @click="picker?.click()" @dragover.prevent @drop.prevent="add($event.dataTransfer?.files)">
          <el-icon size="24"><UploadFilled/></el-icon>
          <strong>选择或拖入多份文档</strong>
          <span>Word (.docx) · Markdown · HTML · TXT</span>
          <small>每份最多 10 MB，文本请使用 UTF-8 编码</small>
        </button>
        <input ref="picker" type="file" accept=".docx,.md,.markdown,.html,.htm,.txt" multiple hidden @change="choose">
        <label>导入到
          <el-select v-model="parent" clearable placeholder="项目知识库根目录" :disabled="rows.some(r=>r.done)">
            <el-option v-for="node in pages" :key="node.id" :value="node.id" :label="path(node).join(' / ')"/>
          </el-select>
        </label>
        <small>每份文件新建一页，不覆盖已有内容。复杂排版可能简化，网页外链图片不会下载。</small>
        <section v-for="(row,index) in rows" :key="row.key">
          <div class="line">
            <el-input v-model="row.title" :disabled="row.done || !row.content" maxlength="200" aria-label="导入标题" />
            <el-tag v-if="row.done" type="success">已导入</el-tag>
            <el-button v-else link type="danger" @click="rows.splice(index,1)">移除</el-button>
          </div>
          <small>{{ row.file }} · {{ row.content.length }} 字符</small>
          <div class="warn" v-if="row.error">{{ row.error }}</div>
          <div class="warn" v-else-if="!row.done && duplicate(row)">标题重复，请修改后导入</div>
          <details v-if="row.content && !row.done"><summary>预览正文</summary><pre>{{ row.content.slice(0,2500) }}{{ row.content.length>2500?'…':'' }}</pre></details>
        </section>
      </template>
      <template v-else>
        <strong>按目录打包为 Markdown 压缩包</strong>
        <small>仅导出已保存的正文。保留站内附件链接，不含附件文件、历史版本或草稿。读取页面可能增加浏览计数。</small>
        <el-checkbox :model-value="!!pages.length && selected.length===pages.length" :indeterminate="selected.length>0 && selected.length<pages.length"
          @change="checked=>selected=checked?pages.map(p=>p.id):[]">全选 · {{selected.length}} / {{pages.length}}</el-checkbox>
        <el-checkbox-group v-model="selected">
          <el-checkbox v-for="node in pages" :key="node.id" :value="node.id">{{ path(node).join(' / ') }}</el-checkbox>
        </el-checkbox-group>
        <el-empty v-if="!pages.length" description="暂无可导出的文档"/>
      </template>
    </div>
    <template #footer>
      <div class="line">
        <small role="status">{{ status }}</small>
        <el-button :disabled="busy" @click="visible=false">关闭</el-button>
        <el-button v-if="mode==='in'" type="primary" :loading="busy" :disabled="!canImport" @click="commit">确认导入 {{ pending.length }} 篇</el-button>
        <el-button v-else type="primary" :loading="busy" :disabled="!selected.length" @click="archive">下载 ZIP</el-button>
      </div>
    </template>
  </el-dialog>
</template>
<script setup lang="ts">
import {ref,computed,watch} from 'vue'
import {UploadFilled} from '@element-plus/icons-vue'
import {createWikiPage,getWikiPage,type WikiTreeVO} from '@/api/wiki'
import {fileStem,stripTokens,parseFile,download} from '@/utils/wikiFiles'
const props=defineProps<{projectId:number;pages:WikiTreeVO[]}>()
const emit=defineEmits<{refresh:[]}>()
const visible=ref(false)
const busy=ref(false)
const status=ref('')
const mode=ref<'in'|'out'>('in')
const picker=ref<HTMLInputElement>()
const parent=ref<number>()
const selected=ref<number[]>([])
let key=0
interface Row {key:number;file:string;title:string;content:string;done:boolean;error:string}
const rows=ref<Row[]>([])
const pending=computed(()=>rows.value.filter(r=>!r.done))
const byId=computed(()=>new Map(props.pages.map(p=>[p.id,p])))
function path(node:WikiTreeVO){
  const names=[node.title]
  let id=node.parentId
  while(id && names.length<=props.pages.length){
    const ancestor=byId.value.get(id)
    if(!ancestor) break
    names.unshift(ancestor.title)
    id=ancestor.parentId
  }
  return names
}
function open(view:'in'|'out',parentId?:number){
  if (busy.value) return
  mode.value=view
  parent.value=parentId
  rows.value=[]
  selected.value=props.pages.map(p=>p.id)
  status.value=''
  visible.value=true
}
defineExpose({open})
watch(mode,()=>status.value='')
function duplicate(row:Row){
  const title=row.title.trim()
  return rows.value.some(other=>other.key!==row.key && other.title.trim()===title) ||
    props.pages.some(p=>(p.parentId||undefined)===(parent.value||undefined)&&p.title.trim()===title)
}
const canImport=computed(()=>pending.value.length>0 && pending.value.every(r=>r.title.trim() && r.content && !duplicate(r)))
function choose(e:Event){
  const el=e.target as HTMLInputElement
  if(el.files) add(el.files)
  el.value=''
}
async function add(files?:FileList){
  if(!files?.length || busy.value)return
  const items=Array.from(files)
  busy.value=true
  try {
    for(const file of items){
      status.value='解析 '+file.name
      const row={key:key++,file:file.name,title:file.name.replace(/\.[^.]+$/,'').slice(0,200),content:'',error:'',done:false}
      try {row.content=await parseFile(file)}
      catch(e){row.error=e instanceof Error ? e.message : '无法读取，请检查文件格式'}
      rows.value.push(row)
    }
    status.value=rows.value.some(r=>!r.content)?'请移除无法读取的文件':'请核对文档标题'
  } finally {busy.value=false}
}
async function commit(){
  if(busy.value || !canImport.value)return
  busy.value=true
  let completed=0
  try{
    for(const row of pending.value){
      status.value='正在导入 '+row.title
      row.error=''
      try{
        await createWikiPage({projectId:props.projectId,parentId:parent.value||null,title:row.title.trim(),content:row.content})
        row.done=true
        completed++
      }catch{
        row.error='提交未确认，请核对目录后重试'
        status.value='导入中断，已成功的文档不会重复提交'
        return
      }
    }
    status.value='已导入 '+rows.value.length+' 篇'
  }finally{
    busy.value=false
    if(completed) emit('refresh')
  }
}
async function archive(){
  if(busy.value || !selected.value.length)return
  busy.value=true
  try{
    const {zip,strToU8}=await import('fflate')
    const entries:Record<string,Uint8Array>={}
    for(const id of selected.value){
      const node=byId.value.get(id)
      if(!node) throw new Error('目录已变化')
      status.value='读取 '+node.title
      const page=(await getWikiPage(id)).data
      const stem=path(node).map(fileStem).join('/')
      entries[stem+'-'+id+'.md']=strToU8(stripTokens(page.content||''))
    }
    status.value='正在打包'
    const file=await new Promise<Blob>((resolve,reject)=>zip(entries,(err,data)=>err?reject(err):resolve(new Blob([new Uint8Array(data)],{type:'application/zip'}))))
    download(file,'Mimo-知识库-'+props.projectId+'.zip')
    status.value='已打包 '+selected.value.length+' 篇'
  }catch{status.value='导出失败，未生成不完整的压缩包，请重试'}
  finally{busy.value=false}
}
</script>
<style scoped>
.transfer {display:grid;gap:14px;max-height:60vh;overflow:auto;padding:2px 8px 4px 2px;grid-template-columns:minmax(0,1fr)}
.drop {display:grid;justify-items:center;gap:7px;padding:20px 8px;border:1px dashed var(--el-color-primary);color:var(--el-color-primary);background:var(--el-color-primary-light-9);border-radius:12px;cursor:pointer}
.drop:hover {background:var(--el-color-primary-light-8)}
.line {display:flex;align-items:center;gap:10px;flex-wrap:wrap}
.line small,.line .el-input {flex:1;min-width:100px;text-align:left}
.line .el-button {margin-left:0}
section {border-top:1px solid var(--el-border-color);padding-top:12px;overflow-wrap:anywhere}
small {color:var(--el-text-color-secondary);line-height:1.7;overflow-wrap:anywhere}
summary {cursor:pointer;color:var(--el-color-primary);font-size:13px}
pre {white-space:pre-wrap;max-height:180px;overflow:auto;background:var(--el-fill-color-light);padding:10px}
.warn {color:var(--el-color-danger)}
.el-checkbox-group {display:grid}
.el-checkbox {white-space:normal;overflow-wrap:anywhere;height:auto;padding:6px 0}
</style>
