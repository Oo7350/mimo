<template>
  <div class="wiki">
    <!-- 左栏：目录树 -->
    <aside class="wiki__sidebar" :inert="editing">
      <button class="library-home" @click="goHome">项目知识库 <small>{{ flatTree.length }} 篇</small></button>
      <div class="wiki__sidebar-head">
        <el-input v-model="keyword" placeholder="搜索页面..." clearable size="small" @clear="clearSearch" @keyup.enter="doSearch">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-button type="primary" size="small" @click="openCreateDialog()">
          <el-icon><Plus /></el-icon>新建
        </el-button>
      </div>

      <!-- 搜索结果 -->
      <div v-if="searching" class="wiki__search-results">
        <div v-for="r in searchResults" :key="r.id" class="wiki__search-item" @click="openPage(r.id)">
          <div class="wiki__search-title">{{ r.title }}</div>
          <div class="wiki__search-meta">v{{ r.version }} · {{ r.authorName || "-" }} · {{ formatTime(r.updatedAt) }}</div>
        </div>
        <el-empty v-if="searchResults.length === 0" description="无匹配结果" :image-size="60" />
        <div class="wiki__search-back" @click="clearSearch">
          <el-icon><ArrowLeft /></el-icon>返回目录
        </div>
      </div>

      <!-- 目录树 -->
      <el-scrollbar v-else class="wiki__tree-scroll">
        <el-tree
          :data="tree"
          node-key="id"
          default-expand-all
          :expand-on-click-node="false"
          :props="{ label: 'title', children: 'children' }"
          highlight-current
          draggable
          :allow-drop="allowDrop"
          @node-click="handleNodeClick"
          @node-drop="handleNodeDrop"
        >
          <template #default="{ data }">
            <div class="wiki__tree-node" @contextmenu.prevent.stop="openContextMenu($event, data)">
              <span class="wiki__tree-label">{{ data.title }}</span>
              <el-dropdown trigger="click" @command="(cmd: string) => handleTreeCommand(cmd, data as WikiTreeVO)">
                <el-icon class="wiki__tree-more"><MoreFilled /></el-icon>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="create">新建子页面</el-dropdown-item>
                    <el-dropdown-item command="delete" divided>删除页面</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </template>
        </el-tree>
      </el-scrollbar>
    </aside>

    <!-- 右栏：内容区 -->
    <main class="wiki__content">
      <section v-if="!currentPage && !editing" class="library">
        <small>项目知识库 · {{ flatTree.length }} 篇文档</small>
        <h2>从一份文档开始</h2>
        <div class="templates">
          <button v-for="item in templates" :key="item.name" @click="openCreateDialog(undefined,item.body)">
            <el-icon><component :is="item.icon" /></el-icon><strong>{{ item.name }}</strong><span>{{ item.tip }}</span>
          </button>
        </div>
        <h3>最近更新</h3>
        <button class="recent" v-for="item in recent" :key="item.id" @click="openPage(item.id)">
          <span>{{ item.title }}</span><small>{{ item.editorName || item.authorName || "项目成员" }} {{ item.updatedAt ? "· "+formatTime(item.updatedAt) : "" }}</small>
        </button>
        <p v-if="!recent.length">还没有页面。选择上面的模板，写下第一份项目记录。</p>
      </section>
      <template v-else>
        <!-- 查看模式 -->
        <template v-if="!editing && currentPage">
          <div class="wiki__page-head">
            <div>
              <h2 class="wiki__page-title">{{ currentPage.title }}</h2>
              <div class="wiki__page-meta">
                <span>版本 v{{ currentPage.version }}</span>
                <span v-if="currentPage.authorName">作者 {{ currentPage.authorName }}</span>
                <span v-if="currentPage.updatedAt">更新于 {{ formatTime(currentPage.updatedAt) }}</span>
                <span>浏览 {{ currentPage.viewCount }}</span>
              </div>
            </div>
            <div class="wiki__page-actions">
              <el-button size="small" @click="startEdit">
                <el-icon><Edit /></el-icon>编辑
              </el-button>
              <el-button size="small" @click="openVersionsDrawer">
                <el-icon><Clock /></el-icon>历史
              </el-button>
              <el-button size="small" @click="uploadRef?.click()">
                <el-icon><Upload /></el-icon>附件
              </el-button>
              <input ref="uploadRef" type="file" hidden @change="handleUpload" />
              <el-button size="small" type="danger" plain @click="handleDeletePage()">
                <el-icon><Delete /></el-icon>
              </el-button>
            </div>
          </div>
          <WikiContent :content="currentPage.content || ''" />

          <!-- 附件区 -->
          <div v-if="attachments.length" class="wiki__attachments">
            <div class="wiki__attachments-title">
              <el-icon><Paperclip /></el-icon>附件 ({{ attachments.length }})
            </div>
            <div v-for="a in attachments" :key="a.id" class="wiki__attachment">
              <div class="wiki__attachment-info">
                <span class="wiki__attachment-name">{{ a.fileName }}</span>
                <span class="wiki__attachment-meta">{{ formatSize(a.fileSize) }} · {{ a.uploaderName || "-" }} · {{ formatTime(a.createdAt) }}</span>
              </div>
              <div class="wiki__attachment-actions">
                <el-button size="small" text type="primary" @click="downloadAttachment(a.id, a.fileName)">
                  <el-icon><Download /></el-icon>下载
                </el-button>
                <el-button size="small" text type="danger" @click="removeAttachment(a.id)">
                  <el-icon><Delete /></el-icon>
                </el-button>
              </div>
            </div>
          </div>
        </template>

        <!-- 编辑模式 -->
        <div v-else-if="editing" class="wiki__editor" :inert="saving">
          <el-input v-model="editForm.title" placeholder="页面标题" size="large" class="wiki__editor-title" />
          <WikiWriter v-model="editForm.content" @paste-image="handlePaste" />
          <el-input v-model="editForm.changeSummary" placeholder="变更摘要（可选，会记录在版本历史中）" size="small" />
          <div class="wiki__editor-actions">
            <el-button type="primary" :loading="saving" @click="saveEdit">
              <el-icon><Check /></el-icon>保存
            </el-button>
            <el-button @click="cancelEdit">取消</el-button>
          </div>
        </div>
      </template>
    </main>

    <!-- 新建页面弹窗 -->
    <el-dialog v-model="createDialogVisible" title="新建页面" width="min(900px, 96vw)" top="5vh" :close-on-click-modal="false" :show-close="!creating" :close-on-press-escape="!creating" destroy-on-close>
      <el-form label-position="top" :disabled="creating" :inert="creating">
        <div class="template-row">
          <el-button v-for="item in templates" :key="item.name" size="small" @click="applyTemplate(item.body)">{{ item.name }}</el-button>
        </div>
        <el-form-item label="父页面">
          <el-select v-model="createForm.parentId" clearable placeholder="无（顶级页面）" style="width: 100%">
            <el-option v-for="n in flatTree" :key="n.id" :label="'\u3000'.repeat(depthMap[n.id] ?? 0) + n.title" :value="n.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="标题">
          <el-input v-model="createForm.title" placeholder="页面标题" maxlength="200" />
        </el-form-item>
        <WikiWriter v-model="createForm.content" />
      </el-form>
      <template #footer>
        <el-button :disabled="creating" @click="createDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="handleCreate">创建</el-button>
      </template>
    </el-dialog>

    <!-- 版本历史抽屉 -->
    <el-drawer v-model="versionsDrawer" title="版本历史" size="400px">
      <div v-if="currentVersion" class="wiki__version-preview">
        <div class="wiki__version-preview-head">
          <span>v{{ currentVersion.version }} · {{ currentVersion.title }}</span>
          <div>
            <el-button size="small" @click="currentVersion = null">返回列表</el-button>
            <el-button size="small" type="primary" :loading="restoring" @click="handleRestore(currentVersion)">
              回滚到此版本
            </el-button>
          </div>
        </div>
        <div class="wiki__version-preview-meta">
          {{ currentVersion.editorName || "-" }} · {{ formatTime(currentVersion.createdAt) }}
          <span v-if="currentVersion.changeSummary"> · {{ currentVersion.changeSummary }}</span>
        </div>
        <WikiContent :content="currentVersion.content || ''" />
      </div>
      <div v-else class="wiki__versions">
        <div class="wiki__diff-open-row">
          <el-button size="small" text type="primary" :disabled="versions.length === 0" @click="openDiffDialog">
            <el-icon><DataAnalysis /></el-icon>版本对比
          </el-button>
        </div>
        <div v-for="v in versions" :key="v.id" class="wiki__version-item" @click="previewVersion(v)">
          <div class="wiki__version-item-title">v{{ v.version }} · {{ v.title }}</div>
          <div class="wiki__version-item-meta">
            {{ v.editorName || "-" }} · {{ formatTime(v.createdAt) }}
            <span v-if="v.changeSummary"> · {{ v.changeSummary }}</span>
          </div>
        </div>
        <el-empty v-if="versions.length === 0" description="暂无历史版本" :image-size="60" />
      </div>
    </el-drawer>

    <!-- 版本对比弹窗 -->
    <el-dialog v-model="diffDialogVisible" title="版本对比" width="760px" destroy-on-close>
      <div class="wiki__diff-toolbar">
        <el-select v-model="diffFrom" size="small" style="width: 240px" @change="loadDiffContents">
          <el-option label="当前内容" :value="0" />
          <el-option v-for="v in versions" :key="'f' + v.version" :label="`v${v.version}${v.changeSummary ? ' · ' + v.changeSummary : ''}`" :value="v.version" />
        </el-select>
        <span class="wiki__diff-arrow">→</span>
        <el-select v-model="diffTo" size="small" style="width: 240px" @change="loadDiffContents">
          <el-option v-for="v in versions" :key="'t' + v.version" :label="`v${v.version}${v.changeSummary ? ' · ' + v.changeSummary : ''}`" :value="v.version" />
        </el-select>
      </div>
      <div class="wiki__diff-view">
        <div v-for="(line, idx) in diffResult" :key="idx" :class="['wiki__diff-line', line.type]">
          <span class="wiki__diff-sign">{{ line.type === "added" ? "+" : line.type === "removed" ? "-" : " " }}</span>
          <span class="wiki__diff-text">{{ line.text || " " }}</span>
        </div>
        <el-empty v-if="diffResult.length === 0" description="无内容差异" :image-size="60" />
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from "vue"
import WikiWriter from "./WikiWriter.vue"
import WikiContent from "./WikiContent.vue"
import { useRoute } from "vue-router"
import { ElMessage, ElMessageBox } from "element-plus"
import {
  Search,
  Plus,
  MoreFilled,
  Edit,
  Document,
  ChatLineSquare,
  Clock,
  Upload,
  Delete,
  Download,
  Paperclip,
  Check,
  ArrowLeft,
  DataAnalysis,
} from "@element-plus/icons-vue"
import {
  getWikiTree,
  getWikiPage,
  createWikiPage,
  updateWikiPage,
  deleteWikiPage,
  searchWiki,
  getWikiVersions,
  getWikiVersion,
  restoreWikiVersion,
  getWikiAttachments,
  uploadWikiAttachment,
  deleteWikiAttachment,
  downloadWikiAttachment,
  moveWikiPage,
  type WikiTreeVO,
  type WikiPageVO,
  type WikiVersionVO,
  type WikiAttachmentVO,
} from "@/api/wiki"
import { diffLines } from "@/utils/diff"

const route = useRoute()
const projectId = Number(route.params.id)

const tree = ref<WikiTreeVO[]>([])
const flatTree = ref<WikiTreeVO[]>([])
const depthMap = ref<Record<number, number>>({})
const currentPage = ref<WikiPageVO | null>(null)
const attachments = ref<WikiAttachmentVO[]>([])
const editing = ref(false)
const saving = ref(false)
const creating = ref(false)
const restoring = ref(false)
const keyword = ref("")
const searching = ref(false)
const searchResults = ref<WikiPageVO[]>([])
const createDialogVisible = ref(false)
const versionsDrawer = ref(false)
const versions = ref<WikiVersionVO[]>([])
const currentVersion = ref<WikiVersionVO | null>(null)
const uploadRef = ref<HTMLInputElement>()

const editForm = ref({ title: "", content: "", changeSummary: "" })
const createForm = ref<{ parentId: number | null; title: string; content: string }>({
  parentId: null,
  title: "",
  content: "",
})

const templates = [
  { icon:Edit, name:"空白页面", tip:"自由记录", body:"" },
  { icon:Document, name:"需求说明", tip:"目标与验收", body:"## 背景与目标\n\n\n## 用户场景\n\n\n## 验收标准\n\n- " },
  { icon:ChatLineSquare, name:"会议纪要", tip:"决策与分工", body:"## 会议议题\n\n\n## 关键决策\n\n\n## 行动项\n\n| 事项 | 负责人 | 截止日期 |\n| --- | --- | --- |\n| | | |" },
  { icon:DataAnalysis, name:"迭代复盘", tip:"成果与改进", body:"## 交付成果\n\n\n## 问题与原因\n\n\n## 下轮改进\n\n- " },
]
const recent = computed(()=>[...flatTree.value].sort((a,b)=>(b.updatedAt || "").localeCompare(a.updatedAt || "")).slice(0,8))
async function applyTemplate(body:string) {
  if (createForm.value.content === body) return
  if (createForm.value.content.trim() && !await ElMessageBox.confirm("切换模板将替换当前正文，继续吗？","切换模板").then(()=>true,()=>false)) return
  createForm.value.content = body
}
let readSequence = 0
function goHome(){
  readSequence++
  currentPage.value = null
  attachments.value = []
  clearSearch()
}
function cleanLinks(body:string) {
  return body.replace(/(\/api\/wiki\/attachments\/\d+\/download)\?token=[^)\s"']*/g,"$1")
}

async function loadTree() {
  const res = await getWikiTree(projectId)
  tree.value = res.data
  flatTree.value = []
  depthMap.value = {}
  const walk = (nodes: WikiTreeVO[], depth: number) => {
    for (const n of nodes) {
      flatTree.value.push(n)
      depthMap.value[n.id] = depth
      walk(n.children ?? [], depth + 1)
    }
  }
  walk(res.data, 0)
}

async function handleNodeClick(data: WikiTreeVO) {
  await openPage(data.id)
}

function allowDrop(_dragging: unknown, _dropNode: unknown, type: string) {
  // Element Plus 已阻止拖入自身及后代（循环），其余位置全部允许
  return type !== "none"
}

// el-tree 的 node-drop 事件签名里节点类型是 Node（data 为 unknown），
// 且第四个参数是原生 DragEvent；这里按 Wiki 树节点的实际结构取值，故用 any 接收。
async function handleNodeDrop(
  draggingNode: any,
  dropNode: any,
  dropType: "before" | "after" | "inner"
) {
  const from = draggingNode.data as WikiTreeVO
  const to = dropNode.data as WikiTreeVO
  try {
    await moveWikiPage(from.id, {
      parentId: dropType === "inner" ? to.id : to.parentId,
      targetId: to.id,
      position: dropType,
    })
    ElMessage.success("目录已更新")
  } catch {
    // 失败时恢复原始树
  } finally {
    await loadTree()
  }
}

async function openPage(id: number) {
  const seq = ++readSequence
  const page = (await getWikiPage(id)).data
  if (seq !== readSequence) return
  currentPage.value = page
  editing.value = false
  attachments.value = []
  await refreshFiles(id)
}
async function refreshFiles(pageId:number) {
  const files = (await getWikiAttachments(pageId)).data
  if (currentPage.value?.id === pageId) attachments.value = files
}

function openCreateDialog(parent?: WikiTreeVO, content = "") {
  createForm.value = { parentId: parent?.id ?? null, title: "", content }
  createDialogVisible.value = true
}

async function handleCreate() {
  if (creating.value) return
  if (!createForm.value.title.trim()) {
    ElMessage.warning("请输入页面标题")
    return
  }
  creating.value = true
  try {
    const page = (await createWikiPage({
      projectId,
      parentId: createForm.value.parentId,
      title: createForm.value.title.trim(),
      content: cleanLinks(createForm.value.content),
    })).data
    createDialogVisible.value = false
    ElMessage.success("页面创建成功")
    await loadTree()
    await openPage(page.id)
  } finally {
    creating.value = false
  }
}

function startEdit() {
  if (!currentPage.value) return
  editForm.value = {
    title: currentPage.value.title,
    content: cleanLinks(currentPage.value.content ?? ""),
    changeSummary: "",
  }
  editing.value = true
}

async function saveEdit() {
  if (!currentPage.value) return
  if (saving.value) return
  if (!editForm.value.title.trim()) {
    ElMessage.warning("标题不能为空")
    return
  }
  saving.value = true
  try {
    const page = (await updateWikiPage(currentPage.value.id, {
      title: editForm.value.title.trim(),
      content: cleanLinks(editForm.value.content),
      changeSummary: editForm.value.changeSummary || undefined,
    })).data
    ElMessage.success("已保存")
    editing.value = false
    await loadTree()
    await openPage(page.id)
  } finally {
    saving.value = false
  }
}

function cancelEdit() {
  editing.value = false
}

async function handleDeletePage(id = currentPage.value?.id) {
  if (!id) return
  if (!await ElMessageBox.confirm("删除后子页面与历史版本将一并删除，确定删除该页面？", "删除页面", {
    type: "warning",
    confirmButtonText: "删除",
    cancelButtonText: "取消",
  }).then(()=>true,()=>false)) return
  await deleteWikiPage(id)
  ElMessage.success("页面已删除")
  currentPage.value = null
  attachments.value = []
  await loadTree()
}

function handleTreeCommand(cmd: string, node: WikiTreeVO) {
  if (cmd === "create") openCreateDialog(node)
  if (cmd === "delete") {
    handleDeletePage(node.id)
  }
}

function openContextMenu(_e: Event, _data: WikiTreeVO) {
  // 右键已通过 dropdown 处理，此函数保留防默认菜单
}

// ============ 搜索 ============

async function doSearch() {
  if (!keyword.value.trim()) return
  searching.value = true
  searchResults.value = (await searchWiki(projectId, keyword.value.trim())).data
}

function clearSearch() {
  searching.value = false
  searchResults.value = []
  keyword.value = ""
}

// ============ 版本历史 ============

const diffDialogVisible = ref(false)
const diffFrom = ref<number>(0)
const diffTo = ref<number | null>(null)
const diffFromContent = ref("")
const diffToContent = ref("")
const diffResult = computed(() => diffLines(cleanLinks(diffFromContent.value), cleanLinks(diffToContent.value)))

async function openDiffDialog() {
  diffDialogVisible.value = true
  // 默认对比：最近两个版本（无则当前内容 vs 单版本）
  if (versions.value.length >= 2) {
    diffFrom.value = versions.value[1].version
    diffTo.value = versions.value[0].version
  } else {
    diffFrom.value = 0
    diffTo.value = versions.value[0]?.version ?? null
  }
  await loadDiffContents()
}

async function loadDiffContents() {
  if (!currentPage.value) return
  diffFromContent.value =
    diffFrom.value === 0
      ? currentPage.value.content ?? ""
      : (await getWikiVersion(currentPage.value.id, diffFrom.value as number)).data.content ?? ""
  if (diffTo.value == null) {
    diffToContent.value = ""
  } else {
    diffToContent.value = (await getWikiVersion(currentPage.value.id, diffTo.value)).data.content ?? ""
  }
}

async function openVersionsDrawer() {
  if (!currentPage.value) return
  currentVersion.value = null
  versions.value = (await getWikiVersions(currentPage.value.id)).data
  versionsDrawer.value = true
}

async function previewVersion(v: WikiVersionVO) {
  if (!currentPage.value) return
  currentVersion.value = (await getWikiVersion(currentPage.value.id, v.version)).data
}

async function handleRestore(v: WikiVersionVO) {
  if (!currentPage.value) return
  await ElMessageBox.confirm(`确定回滚到版本 v${v.version}？当前内容会先保存为历史版本。`, "版本回滚", {
    type: "warning",
    confirmButtonText: "回滚",
    cancelButtonText: "取消",
  })
  restoring.value = true
  try {
    const page = (await restoreWikiVersion(currentPage.value.id, v.version)).data
    ElMessage.success("已回滚")
    versionsDrawer.value = false
    await loadTree()
    await openPage(page.id)
  } finally {
    restoring.value = false
  }
}

// ============ 附件 ============

/** 编辑区粘贴图片：自动上传为附件并插入 markdown 图片链接 */
async function handlePaste(e: ClipboardEvent) {
  const files = e.clipboardData?.files
  if (!files || files.length === 0) return
  const img = Array.from(files).find(f => f.type.startsWith("image/"))
  if (!img) return
  e.preventDefault()
  if (!currentPage.value) return
  const pageId = currentPage.value.id
  ElMessage.info("正在上传图片...")
  const att = (await uploadWikiAttachment(pageId, img)).data
  if (!editing.value || currentPage.value?.id !== pageId) return
  const md = `
![${att.fileName}](/api/wiki/attachments/${att.id}/download)
`
  const ta = e.target as HTMLTextAreaElement
  const start = ta.selectionStart ?? editForm.value.content.length
  ta.setRangeText(md, start, ta.selectionEnd ?? start, "end")
  editForm.value.content = ta.value
  ElMessage.success("图片已插入")
}

async function handleUpload(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ""
  if (!file || !currentPage.value) return
  const pageId = currentPage.value.id
  await uploadWikiAttachment(pageId, file)
  ElMessage.success("附件上传成功")
  await refreshFiles(pageId)
}

async function downloadAttachment(id: number, fileName: string) {
  const blob = (await downloadWikiAttachment(id)).data
  const url = URL.createObjectURL(blob)
  const a = document.createElement("a")
  a.href = url
  a.download = fileName
  a.click()
  URL.revokeObjectURL(url)
}

async function removeAttachment(id: number) {
  if (!await ElMessageBox.confirm("确定删除该附件？", "删除附件", { type: "warning" }).then(()=>true,()=>false)) return
  await deleteWikiAttachment(id)
  ElMessage.success("附件已删除")
  if (currentPage.value) await refreshFiles(currentPage.value.id)
}

// ============ 工具 ============

function formatTime(t?: string) {
  if (!t) return "-"
  return t.replace("T", " ").slice(0, 16)
}

function formatSize(bytes?: number) {
  if (bytes == null) return "-"
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

onMounted(async () => {
  await loadTree()
  const pageId = Number(route.query.page)
  if (Number.isFinite(pageId) && pageId > 0) {
    await openPage(pageId)
  }
})
</script>

<style scoped>
.wiki {
  display: flex;
  height: calc(100vh - 130px);
  min-height: 480px;
  background: var(--el-bg-color);
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid var(--el-border-color-lighter);
}

/* 左栏 */
.wiki__sidebar {
  width: clamp(220px,26%,310px);
  flex-shrink:0;
  border-right: 1px solid var(--el-border-color-lighter);
  display: flex;
  flex-direction: column;
}

.wiki__sidebar-head {
  display: flex;
  gap: 8px;
  padding: 12px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.wiki__tree-scroll {
  flex: 1;
  padding: 8px;
}

.wiki__tree-node {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding-right: 4px;
}

.wiki__tree-label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.wiki__tree-more {
  opacity: 0;
  transition: opacity 0.15s;
}

.wiki__tree-node:hover .wiki__tree-more {
  opacity: 1;
}

.wiki__search-results {
  flex: 1;
  overflow-y: auto;
  padding: 8px;
}

.wiki__search-item {
  padding: 8px 10px;
  border-radius: 6px;
  cursor: pointer;
}

.wiki__search-item:hover {
  background: var(--el-fill-color-light);
}

.wiki__search-title {
  font-size: 13px;
  color: var(--el-text-color-primary);
}

.wiki__search-meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-top: 2px;
}

.wiki__search-back {
  padding: 8px 10px;
  color: var(--el-color-primary);
  cursor: pointer;
  font-size: 13px;
  display: flex;
  align-items: center;
  gap: 4px;
}

/* 右栏 */
.wiki__content {
  flex: 1;
  overflow-y: auto;
  padding: 24px 32px;
}

.wiki__page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  border-bottom: 1px solid var(--el-border-color-lighter);
  padding-bottom: 16px;
  margin-bottom: 20px;
}

.wiki__page-title {
  margin: 0 0 6px;
  font-size: 22px;
  color: var(--el-text-color-primary);
}

.wiki__page-meta {
  display: flex;
  gap: 14px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

/* v2.22.8：静态体检（tools/check-unstyled.mjs）报这两个类"用了但没样式"。
   以前靠 `.el-button + .el-button` 的 8px 外边距勉强排开，窗口一窄就换行乱掉。 */
.wiki__page-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: var(--space-2);
  flex-shrink: 0;
}

.wiki__attachment-actions {
  display: flex;
  align-items: center;
  gap: var(--space-1);
  flex-shrink: 0;
}

.wiki__page-actions .el-button + .el-button,
.wiki__attachment-actions .el-button + .el-button {
  margin-left: 0;
}

.wiki__page-body {
  line-height: 1.75;
  color: var(--el-text-color-primary);
  word-break: break-word;
}

/* 附件 */
.wiki__attachments {
  margin-top: 28px;
  border-top: 1px dashed var(--el-border-color-lighter);
  padding-top: 16px;
}

.wiki__attachments-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
  margin-bottom: 10px;
}

.wiki__attachment {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 10px;
  border-radius: 6px;
}

.wiki__attachment:hover {
  background: var(--el-fill-color-light);
}

.wiki__attachment-name {
  font-size: 13px;
  color: var(--el-text-color-primary);
}

.wiki__attachment-meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-left: 10px;
}

/* 编辑器 */
.wiki__editor-title {
  margin-bottom: 8px;
}

.wiki__editor-tip {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-bottom: 8px;
}

.wiki__editor-actions {
  margin-top: 12px;
  display: flex;
  gap: 8px;
}

/* 版本抽屉 */
.wiki__version-preview-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-weight: 600;
  margin-bottom: 8px;
}

.wiki__version-preview-meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-bottom: 16px;
}

.wiki__version-item {
  padding: 10px 12px;
  border-radius: 6px;
  cursor: pointer;
  border: 1px solid var(--el-border-color-lighter);
  margin-bottom: 8px;
}

.wiki__version-item:hover {
  border-color: var(--el-color-primary);
}

.wiki__version-item-title {
  font-size: 13px;
  color: var(--el-text-color-primary);
}

.wiki__version-item-meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  margin-top: 4px;
}

/* 版本对比 */
.wiki__diff-open-row {
  margin-bottom: 8px;
}

.wiki__diff-toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
}

.wiki__diff-arrow {
  color: var(--el-text-color-secondary);
}

.wiki__diff-view {
  max-height: 460px;
  overflow-y: auto;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  font-family: "SFMono-Regular", Consolas, "Liberation Mono", Menlo, monospace;
  font-size: 12px;
  line-height: 1.6;
}

.wiki__diff-line {
  display: flex;
  padding: 1px 10px;
  white-space: pre-wrap;
  word-break: break-all;
}

.wiki__diff-line.added {
  background: rgba(103, 194, 58, 0.12);
}

.wiki__diff-line.removed {
  background: rgba(245, 108, 108, 0.12);
}

.wiki__diff-sign {
  width: 16px;
  flex-shrink: 0;
  color: var(--el-text-color-secondary);
  user-select: none;
}

.wiki__diff-line.added .wiki__diff-sign {
  color: var(--el-color-success);
}

.wiki__diff-line.removed .wiki__diff-sign {
  color: var(--el-color-danger);
}

.wiki__diff-text {
  flex: 1;
  color: var(--el-text-color-primary);
}
.library-home,.library button {cursor:pointer;border:0;background:none;text-align:left;color:inherit;font:inherit;overflow-wrap:anywhere}
.library-home {display:flex;justify-content:space-between;padding:18px 14px 6px;font-weight:700;color:var(--el-color-primary)}
.library small,.library span,.library-home small {font-size:13px;color:var(--el-text-color-secondary)}
.library h2 {margin:10px 0 22px;font-size:26px}
.library h3 {margin:32px 0 8px;font-size:15px}
.templates {display:grid;gap:12px;grid-template-columns:repeat(auto-fit,minmax(min(175px,100%),1fr))}
.templates button {display:grid;gap:6px;background:var(--el-fill-color-lighter);padding:16px;border:1px solid var(--el-border-color-lighter);border-radius:12px}
.templates .el-icon {color:var(--el-color-primary);font-size:20px;margin-bottom:8px}
.templates button:nth-child(2n) .el-icon {color:#ce7532}
.library button:hover {background:var(--el-color-primary-light-9);color:var(--el-color-primary)}
.library .recent {width:100%;padding:14px 0;border-bottom:1px solid var(--el-border-color-lighter);display:flex;justify-content:space-between;flex-wrap:wrap;gap:6px}
.recent span {color:inherit;font-size:15px;font-weight:600}
.template-row,.wiki__page-head,.wiki__page-meta,.wiki__attachment {display:flex;flex-wrap:wrap;gap:8px;overflow-wrap:anywhere}
.template-row {margin-bottom:18px}
.template-row .el-button {margin:0}
.wiki__content,.wiki__tree-node {min-width:0}
.wiki__page-actions {flex-shrink:1}
@media(max-width:740px){
 .wiki {flex-direction:column;height:auto}
 .wiki__sidebar {width:100%;max-height:210px;border-bottom:1px solid var(--el-border-color)}
 .wiki__sidebar[inert] {display:none}
 .wiki__content {padding:18px 14px}
 .wiki__tree-more {opacity:1}
}
</style>
