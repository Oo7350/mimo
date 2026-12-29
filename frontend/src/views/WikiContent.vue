<template>
  <article ref="body" class="markdown-body" v-html="html"></article>
</template>

<script setup lang="ts">
import { computed,ref,watchEffect } from 'vue'
import { renderMarkdown } from '@/utils/markdown'
import { downloadWikiAttachment } from '@/api/wiki'
const props = defineProps<{content:string}>()
const body = ref<HTMLElement>()
// 受保护的图片只通过已认证的附件接口读取，不将令牌写入文档或图片地址。
const html = computed(()=>renderMarkdown(props.content.replace(/\/api\/wiki\/attachments\/(\d+)\/download(?:\?token=[^)\s"']*)?/g,'/api/wiki/attachments/$1/download'))
  .replace(/<img\b[^>]*>/gi,tag=>tag.replace(/ src="\/api\/wiki\/attachments\/(\d+)\/download"/,' data-file="$1"')))
watchEffect(onCleanup=>{
  const urls:string[] = []
  let active = true
  onCleanup(()=>{active=false; urls.forEach(url=>URL.revokeObjectURL(url))})
  if (!html.value) return
  body.value?.querySelectorAll<HTMLImageElement>('img[data-file]').forEach(async image=>{
    try {
      const file = (await downloadWikiAttachment(Number(image.dataset.file))).data
      if (!active) return
      const url = URL.createObjectURL(file)
      urls.push(url)
      image.src = url
    } catch { image.alt = '图片加载失败，请检查附件权限' }
  })
},{flush:'post'})
</script>
<style scoped>
.markdown-body {line-height:1.8;overflow-wrap:anywhere;overflow-x:auto}
.markdown-body :deep(pre) {
  background: var(--el-fill-color-light);
  padding: 12px;
  border-radius: 6px;
  overflow-x: auto;
}

.markdown-body :deep(code) {
  background: var(--el-fill-color-light);
  padding: 2px 5px;
  border-radius: 3px;
  font-size: 0.92em;
}

.markdown-body :deep(pre code) {
  background: none;
  padding: 0;
}

.markdown-body :deep(blockquote) {
  border-left: 3px solid var(--el-color-primary);
  margin: 8px 0;
  padding: 4px 12px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-lighter);
  border-radius: 0 6px 6px 0;
}

.markdown-body :deep(table) {
  border-collapse: collapse;
  margin: 12px 0;
}

.markdown-body :deep(th),
.markdown-body :deep(td) {
  border: 1px solid var(--el-border-color);
  padding: 6px 12px;
}

.markdown-body :deep(img) {
  max-width: 100%;
}

</style>
