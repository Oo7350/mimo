<template>
  <section class="writer">
    <header :inert="uploading">
      <button type="button" :aria-pressed="!source" @click="source=false;preview=false">富文本</button>
      <button type="button" :aria-pressed="source" @click="source=true;preview=false">Markdown</button>
      <span v-if="complex" class="hint">特殊语法建议使用源码编辑</span>
      <button type="button" class="mode" @click="preview=!preview">{{ preview?'继续编辑':'预览' }}</button>
    </header>
    <header v-if="source && !preview">
      <button v-for="tool in tools" :key="tool.label" type="button" :disabled="preview" @click="insert(tool)">{{ tool.label }}</button>
    </header>
    <WikiContent v-if="preview" :content="modelValue || '暂无正文'" />
    <RichWriter v-if="!source" v-show="!preview" :model-value="modelValue" :page-id="pageId"
      @update:model-value="value=>emit('update:modelValue',value)" @busy="setBusy" />
    <textarea v-else-if="!preview" ref="editor" aria-label="正文" :value="modelValue"
      placeholder="写下正文，支持 Markdown…" @paste="$emit('pasteImage',$event)"
      @input="$emit('update:modelValue',($event.target as HTMLTextAreaElement).value)" />
    <footer>{{source ? "Markdown" : "富文本"}} · {{ modelValue.trim().length }} 字符</footer>
  </section>
</template>
<script setup lang="ts">
import { ref, computed, defineAsyncComponent, watch } from 'vue'
const RichWriter=defineAsyncComponent(()=>import('./WikiRichWriter.vue'))
import WikiContent from './WikiContent.vue'
const props=defineProps<{modelValue:string;pageId?:number}>()
const complex=computed(()=>/<[a-z][^>]*>|\[\^.+?\]|^- \[[ x]\]|^---\n|^\[[^\]]+\]:/im.test(props.modelValue))
const source=ref(complex.value)
watch(()=>props.pageId,()=>source.value=complex.value)
const emit = defineEmits<{'update:modelValue':[value:string],pasteImage:[event:ClipboardEvent],busy:[value:boolean]}>()
const editor = ref<HTMLTextAreaElement>()
const uploading=ref(false)
function setBusy(value:boolean){uploading.value=value;emit('busy',value)}
const preview = ref(false)
const tools = [
  {label:'标题',prefix:'## ',sample:'小节标题'},
  {label:'加粗',prefix:'**',sample:'重点',suffix:'**'},
  {label:'列表',prefix:'- ',sample:'列表项'},
  {label:'引用',prefix:'> ',sample:'引用内容'},
  {label:'链接',prefix:'[',sample:'链接文字',suffix:'](https://)'},
]
function insert(tool:typeof tools[number]){
  const el = editor.value
  if (!el) return
  const start = el.selectionStart
  const text = el.value.slice(start,el.selectionEnd) || tool.sample
  const prefix = (!tool.suffix && start && el.value[start-1]!=='\n'?'\n':'')+tool.prefix
  el.setRangeText(prefix+text+(tool.suffix || ''))
  emit('update:modelValue',el.value)
  el.focus()
  el.setSelectionRange(start+prefix.length,start+prefix.length+text.length)
}
</script>
<style scoped>
.writer {border:1px solid var(--el-border-color);border-radius:12px;overflow:hidden;margin:14px 0}
.writer:focus-within {border-color:var(--el-color-primary)}
header {display:flex;flex-wrap:wrap;background:var(--el-fill-color-light);gap:4px;padding:8px}
button {color:inherit;background:none;cursor:pointer;font-weight:600;padding:6px;border:none;border-radius:6px}
button:hover,button[aria-pressed=true],.mode {background:var(--el-bg-color);color:var(--el-color-primary)}
.hint {color:var(--el-color-warning);font-size:12px;align-self:center}
.mode {margin-left:auto}
button:disabled {opacity:.5;cursor:default}
textarea,article {box-sizing:border-box;width:100%;display:block;min-height:clamp(210px,35vh,520px);border:0;padding:16px;resize:vertical;background:transparent;color:inherit}
textarea {font-family:inherit;font-size:15px;line-height:1.8;outline:none!important}
footer {padding:8px 14px;color:var(--el-text-color-secondary);font-size:12px;text-align:right}
</style>
