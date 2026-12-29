<template>
  <div v-if="editor" class="rich">
    <div class="bar" role="toolbar" aria-label="正文排版" @mousedown.prevent>
      <button v-for="tool in tools" :key="tool.label" type="button" :title="tool.label" :aria-label="tool.label"
        :aria-pressed="tool.active?.()" :disabled="busy" @click="tool.run()">{{ tool.text }}</button>
      <input ref="picker" hidden type="file" accept="image/png,image/jpeg,image/webp,image/gif" @change="pick">
    </div>
    <div v-if="editor.isActive('table')" class="bar table-tools" @mousedown.prevent>
      <button type="button" @click="editor.chain().focus().addRowAfter().run()">加一行</button>
      <button type="button" @click="editor.chain().focus().addColumnAfter().run()">加一列</button>
      <button type="button" @click="editor.chain().focus().deleteRow().run()">删行</button>
      <button type="button" @click="editor.chain().focus().deleteColumn().run()">删列</button>
      <button type="button" @click="editor.chain().focus().deleteTable().run()">删除表格</button>
    </div>
    <small v-if="busy" role="status">正在插入图片…</small>
    <EditorContent :editor="editor"/>
  </div>
</template>
<script setup lang="ts">
import {ref,watch,onBeforeUnmount,computed} from 'vue'
import {useEditor,EditorContent} from '@tiptap/vue-3'
import StarterKit from '@tiptap/starter-kit'
import {TableKit} from '@tiptap/extension-table'
import Image from '@tiptap/extension-image'
import {Markdown} from '@tiptap/markdown'
import {ElMessage,ElMessageBox} from 'element-plus'
import {uploadWikiAttachment,downloadWikiAttachment} from '@/api/wiki'

const props=defineProps<{modelValue:string;pageId?:number}>()
const emit=defineEmits<{'update:modelValue':[value:string],busy:[value:boolean]}>()
const picker=ref<HTMLInputElement>()
const busy=ref(false)
let alive=true
onBeforeUnmount(()=>{alive=false;if(busy.value)emit('busy',false)})

// Keep the canonical attachment path in Markdown. Resolve only the visual node to a blob.
const WikiImage=Image.extend({
  addNodeView(){
    return ({node})=>{
      const img=document.createElement('img')
      const src=String(node.attrs.src)
      img.alt=node.attrs.alt || '图片'
      const match=src.match(/^\/api\/wiki\/attachments\/(\d+)\/download$/)
      let url='',active=true
      if(match){
        downloadWikiAttachment(Number(match[1])).then(({data})=>{
          if(active){url=URL.createObjectURL(data);img.src=url}
        }).catch(()=>{img.alt='无法读取图片'})
      }else if(/^(https?:\/\/|data:image\/(png|gif|jpeg|webp);base64,)/i.test(src)){
        img.referrerPolicy='no-referrer'
        img.src=src
      }
      return {dom:img,destroy(){active=false;if(url)URL.revokeObjectURL(url)}}
    }
  }
})
const editor=useEditor({
  extensions:[StarterKit.configure({link:{openOnClick:false},underline:false}),TableKit,
    WikiImage.configure({allowBase64:true,inline:true}),Markdown.configure({markedOptions:{breaks:true}})],
  content:props.modelValue,contentType:'markdown',
  editorProps:{
    attributes:{'aria-label':'富文本正文',role:'textbox','aria-multiline':'true'},
    handlePaste:(_,event)=>{
      const file=event.clipboardData?.files[0]
      if(!file?.type.startsWith('image/'))return false
      void addImage(file)
      return true
    },
    handleDrop:(view,event)=>{
      const file=event.dataTransfer?.files[0]
      if(!file?.type.startsWith('image/'))return false
      const pos=view.posAtCoords({left:event.clientX,top:event.clientY})
      if(pos)editor.value?.commands.setTextSelection(pos.pos)
      void addImage(file)
      return true
    }
  },
  onUpdate:({editor:e})=>emit('update:modelValue',e.getMarkdown()),
})
watch(()=>props.modelValue,value=>{
  const e=editor.value
  if(e && e.getMarkdown()!==value)e.commands.setContent(value,{contentType:'markdown',emitUpdate:false})
})
async function addImage(file:File){
  const e=editor.value
  if(!e || busy.value)return
  if(!/^image\/(png|jpeg|gif|webp)$/.test(file.type)||!file.size||file.size>(props.pageId?10:2)*1024*1024){
    ElMessage.warning('请选择 PNG、JPEG、GIF 或 WebP，'+(props.pageId?'每张最多 10 MB':'新建时每张最多 2 MB'))
    return
  }
  busy.value=true
  emit('busy',true)
  try{
    const src=props.pageId ? '/api/wiki/attachments/'+(await uploadWikiAttachment(props.pageId,file)).data.id+'/download'
      :await new Promise<string>((resolve,reject)=>{
        const reader=new FileReader()
        reader.onload=()=>resolve(String(reader.result))
        reader.onerror=()=>reject(reader.error)
        reader.readAsDataURL(file)
      })
    if(alive)e.chain().focus().setImage({src,alt:file.name.replace(/[\[\]\\\r\n]/g,'_')}).run()
  }catch(error:any){if(!error?.mimoHandled)ElMessage.error('插入图片失败，请重试')}
  finally{busy.value=false;if(alive)emit('busy',false)}
}
function pick(event:Event){
  const input=event.target as HTMLInputElement
  if(input.files?.[0])void addImage(input.files[0])
  input.value=''
}
async function link(){
  const e=editor.value
  if(!e)return
  const result=await ElMessageBox.prompt('输入网页地址，留空可取消链接','插入链接',{
    inputValue:e.getAttributes('link').href || 'https://',
    inputPattern:/^(https?:\/\/[^\s]+)?$/i,inputErrorMessage:'请输入完整的 http 或 https 地址'
  }).catch(()=>null)
  if(!result || !alive)return
  const chain=e.chain().focus().extendMarkRange('link')
  if(!result.value)chain.unsetLink().run()
  else if(e.state.selection.empty)chain.insertContent({type:'text',text:result.value,marks:[{type:'link',attrs:{href:result.value}}]}).run()
  else chain.setLink({href:result.value}).run()
}
const tools=computed(()=>{
  const e=editor.value!
  const cmd=()=>e.chain().focus()
  return [
    {label:'撤销',text:'↶',run:()=>cmd().undo().run()},
    {label:'重做',text:'↷',run:()=>cmd().redo().run()},
    ...([1,2,3] as const).map(level=>({label:level+'级标题',text:'H'+level,active:()=>e.isActive('heading',{level}),run:()=>cmd().toggleHeading({level}).run()})),
    {label:'加粗',text:'B',active:()=>e.isActive('bold'),run:()=>cmd().toggleBold().run()},
    {label:'斜体',text:'I',active:()=>e.isActive('italic'),run:()=>cmd().toggleItalic().run()},
    {label:'删除线',text:'S',active:()=>e.isActive('strike'),run:()=>cmd().toggleStrike().run()},
    {label:'无序列表',text:'列表',active:()=>e.isActive('bulletList'),run:()=>cmd().toggleBulletList().run()},
    {label:'有序列表',text:'编号',active:()=>e.isActive('orderedList'),run:()=>cmd().toggleOrderedList().run()},
    {label:'引用',text:'引用',active:()=>e.isActive('blockquote'),run:()=>cmd().toggleBlockquote().run()},
    {label:'代码块',text:'代码',active:()=>e.isActive('codeBlock'),run:()=>cmd().toggleCodeBlock().run()},
    {label:'插入链接',text:'链接',active:()=>e.isActive('link'),run:link},
    {label:'插入图片',text:'图片',run:()=>picker.value?.click()},
    {label:'插入表格',text:'表格',run:()=>cmd().insertTable({rows:3,cols:3,withHeaderRow:true}).run()},
  ]
})
</script>
<style scoped>
.bar {display:flex;flex-wrap:wrap;gap:3px;padding:6px 9px;border-block:1px solid var(--el-border-color-lighter)}
button {font:600 13px system-ui;color:inherit;min-width:29px;padding:0 7px;height:30px;border:0;background:none;cursor:pointer;border-radius:5px}
button:hover,button[aria-pressed=true],.table-tools {background:var(--el-color-primary-light-9);color:var(--el-color-primary)}
button[aria-label="加粗"] {font-weight:900}
button[aria-label="斜体"] {font-style:italic}
button[aria-label="删除线"] {text-decoration:line-through}
.rich :deep(.tiptap) {outline:none!important;color:var(--el-text-color-primary);min-height:clamp(200px,34vh,540px);padding:12px 20px;font-size:15px;line-height:1.75;overflow-wrap:anywhere}
.rich :deep(.tiptap p) {margin:5px 0}
.rich :deep(.tiptap ul) {list-style:disc;padding-left:24px}
.rich :deep(.tiptap ol) {list-style:decimal;padding-left:24px}
.rich :deep(.tiptap blockquote),.rich :deep(.tiptap pre){padding:10px 16px;background:var(--el-fill-color-light);border-left:3px solid var(--el-color-primary);white-space:pre-wrap}
.rich :deep(img) {max-width:100%}
.rich :deep(table) {border-collapse:collapse;table-layout:fixed;width:100%;margin:12px 0}
.rich :deep(th),.rich :deep(td) {border:1px solid var(--el-border-color);padding:4px 8px}
.rich :deep(th),.rich :deep(.selectedCell){background:var(--el-color-primary-light-9)}
.rich :deep(.ProseMirror-selectednode) {outline:2px solid var(--el-color-primary)}
</style>
