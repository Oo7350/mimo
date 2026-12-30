<template>
  <div class="wiki" ref="workspace" :style="{'--directory-width':directoryWidth+'px'}">
    <WikiTransfer ref="transfer" :pages="flatTree" :project-id="projectId" @refresh="loadTree" />
    <!-- 左栏：目录树 -->
    <aside v-show="!collapsed" class="wiki__sidebar" :inert="saving || imageBusy">
      <button class="library-home" @click="goHome">项目知识库 <small>{{ flatTree.length }} 篇</small></button>
      <div class="wiki__sidebar-head">
        <el-input v-model="keyword" placeholder="搜索页面..." clearable size="small" @clear="clearSearch" @keyup.enter="doSearch">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-button type="primary" size="small" @click="openCreateDialog()">
          <el-icon><Plus /></el-icon>新建
        </el-button>
      </div>

      <div class="library-tools">
        <button @click="transfer?.open('in')"><el-icon><Upload/></el-icon>导入</button>
        <button @click="transfer?.open('out')"><el-icon><Download/></el-icon>批量导出</button>
        <button :aria-pressed="onlyStars" @click="clearSearch(); onlyStars=!onlyStars"><el-icon><Star/></el-icon>收藏</button>
      </div>
      <div class="library-tools">
        <button @click="$router.push('/knowledge')">总知识库</button>
        <button @click="showBin">项目回收站</button>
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

      <div v-else-if="onlyStars" class="wiki__search-results">
        <button v-for="node in favorites" :key="node.id" class="star-link" @click="openPage(node.id)">{{node.title}}</button>
        <el-empty v-if="!favorites.length" description="尚未收藏文档" :image-size="52" />
      </div>
      <!-- 目录树 -->
      <el-scrollbar v-else class="wiki__tree-scroll">
        <el-tree
          :data="tree"
          node-key="id"
          :current-node-key="currentPage?.id"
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
                <el-icon class="wiki__tree-more" @click.stop><MoreFilled /></el-icon>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="create">新建子页面</el-dropdown-item>
                    <el-dropdown-item command="import">导入子页面</el-dropdown-item>
                    <el-dropdown-item command="star">{{stars.includes(data.id)?'取消收藏':'收藏'}}</el-dropdown-item>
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
    <div v-show="!collapsed" class="divider" role="separator" tabindex="0" aria-label="目录宽度"
      aria-orientation="vertical" :aria-valuenow="directoryWidth" aria-valuemin="200" aria-valuemax="460"
      title="拖动调整目录宽度，双击恢复" @pointerdown="beginResize" @pointermove="resizeDirectory"
      @dblclick="directoryWidth=244" @keydown.home.prevent="directoryWidth=244"
      @keydown.left.prevent="resizeBy(-20)" @keydown.right.prevent="resizeBy(20)"></div>
    <div class="reading" :inert="saving">
      <nav class="doc-nav" :inert="imageBusy" aria-label="打开的文档">
        <button class="toggle-dir" :title="collapsed?'展开目录':'收起目录'" @click="collapsed=!collapsed">
          <el-icon><Fold v-if="!collapsed"/><Expand v-else/></el-icon>目录
        </button>
        <div class="doc-tabs" ref="tabStrip">
          <button :aria-current="!currentPage?'page':undefined" @click="goHome">首页</button>
          <div v-for="tab in tabs" :key="tab.id" :data-page="tab.id" :class="{active:currentPage?.id===tab.id}"
            @mousedown.middle.prevent="closeTab(tab.id)">
            <button :aria-current="currentPage?.id===tab.id?'page':undefined" :title="tab.title" @click="openPage(tab.id)">
              <i v-if="dirty(tab.id)" aria-label="未保存"></i>{{ tab.title }}
            </button>
            <button class="close-tab" :aria-label="'关闭 '+tab.title" @click="closeTab(tab.id)"><el-icon><Close /></el-icon></button>
          </div>
        </div>
        <el-dropdown v-if="tabs.length" trigger="click" @command="closeGroup">
          <button class="tab-menu" aria-label="标签管理"><el-icon><MoreFilled/></el-icon></button>
          <template #dropdown><el-dropdown-menu>
            <el-dropdown-item command="others" :disabled="!currentPage || tabs.length===1">关闭其他标签</el-dropdown-item>
            <el-dropdown-item command="all">关闭全部标签</el-dropdown-item>
          </el-dropdown-menu></template>
        </el-dropdown>
      </nav>
      <div class="reading-tools" v-if="currentPage && !editing">
        <select v-if="outline.length" aria-label="跳转到章节" :value="sectionIndex"
          @change="goSection(Number(($event.target as HTMLSelectElement).value))">
          <option value="-1">文章开头</option>
          <option v-for="(item,index) in outline" :key="index" :value="index">
            {{ '　'.repeat(item.depth - 1) }}{{ item.title }}
          </option>
        </select>
        <span v-else>正文</span>
        <span class="read-position">{{ progress }}%</span>
        <button type="button" @click="goSection(-1)">回到开头</button>
        <div class="read-track"><i :style="{width:progress+'%'}" /></div>
      </div>
      <main class="wiki__content" ref="reader" @scroll.passive="updatePosition">
      <el-alert v-if="readError" type="error" :closable="false">文档未能打开 <el-button link @click="openPage(readError)">重试</el-button></el-alert>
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
              <el-button size="small" @click="toggleStar(currentPage.id)" :type="stars.includes(currentPage.id)?'warning':'default'">
                <el-icon><Star/></el-icon>{{ stars.includes(currentPage.id)?'已收藏':'收藏' }}
              </el-button>
              <el-dropdown trigger="click" :disabled="!!exporting" @command="exportCurrent">
                <el-button size="small" :loading="!!exporting"><el-icon><Download/></el-icon>导出</el-button>
                <template #dropdown><el-dropdown-menu>
                  <el-dropdown-item command="docx">Word (.docx)</el-dropdown-item>
                  <el-dropdown-item command="pdf">PDF (.pdf)</el-dropdown-item>
                  <el-dropdown-item command="md">Markdown (.md)</el-dropdown-item>
                  <el-dropdown-item command="html">网页 (.html)</el-dropdown-item>
                  <el-dropdown-item command="txt">纯文本 (.txt)</el-dropdown-item>
                  <el-dropdown-item divided command="batch">批量导出</el-dropdown-item>
                </el-dropdown-menu></template>
              </el-dropdown>
              <el-popover trigger="click" width="230" placement="bottom">
                <template #reference><el-button size="small">阅读设置</el-button></template>
                <strong>正文字号 · {{fontSize}} px</strong>
                <el-slider v-model="fontSize" :min="14" :max="24" :step="1"/>
                <el-switch v-model="narrow" active-text="限制行宽"/>
                <el-button link type="primary" @click="fontSize=16;narrow=false">恢复默认</el-button>
              </el-popover>
              <el-button size="small" @click="copyLink(currentPage.id)">复制链接</el-button>
              <el-button size="small" :loading="watching" @click="toggleWatch">{{currentPage.subscribed?'取消订阅':'订阅更新'}}</el-button>
              <el-button size="small" type="primary" @click="startEdit">
                <el-icon><Edit /></el-icon>编辑
              </el-button>
              <el-button size="small" @click="openVersionsDrawer">
                <el-icon><Clock /></el-icon>历史
              </el-button>
              <el-button size="small" @click="uploadRef?.click()">
                <el-icon><Upload /></el-icon>附件
              </el-button>
              <input ref="uploadRef" type="file" hidden @change="handleUpload" />
              <el-button size="small" type="danger" plain aria-label="删除当前页面" @click="handleDeletePage()">
                <el-icon><Delete /></el-icon>
              </el-button>
            </div>
          </div>
          <WikiContent class="reading-body" :style="{fontSize:fontSize+'px',maxWidth:narrow?'38em':'none'}" :content="currentPage.content || ''" />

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
          <el-alert v-if="staleDraft" type="warning" :closable="false">原文已有新版本。请先复制草稿，再取消编辑并核对最新正文。</el-alert>
          <small v-else>切换标签可保留草稿，离开知识库前请保存。</small>
          <WikiWriter :page-id="currentPage?.id" @busy="imageBusy=$event" :key="currentPage?.id" v-model="editForm.content" @paste-image="handlePaste" />
          <el-input v-model="editForm.changeSummary" placeholder="变更摘要（可选，会记录在版本历史中）" size="small" />
          <div class="wiki__editor-actions">
            <el-button type="primary" :loading="saving" :disabled="!!staleDraft || imageBusy" @click="saveEdit">
              <el-icon><Check /></el-icon>保存
            </el-button>
            <el-button @click="cancelEdit">取消</el-button>
          </div>
        </div>
      </template>
      </main>
    </div>

    <!-- 新建页面弹窗 -->
    <el-dialog v-model="createDialogVisible" title="新建页面" width="min(900px, 96vw)" top="5vh" :close-on-click-modal="false" :show-close="!creating" :close-on-press-escape="!creating" destroy-on-close>
      <el-form label-position="top" :disabled="creating" :inert="creating">
        <div class="template-row" :inert="imageBusy">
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
        <WikiWriter @busy="imageBusy=$event" v-model="createForm.content" />
      </el-form>
      <template #footer>
        <el-button :disabled="creating" @click="createDialogVisible = false">取消</el-button>
        <el-button type="primary" :disabled="imageBusy" :loading="creating" @click="handleCreate">创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="binVisible" title="项目知识库回收站" width="min(600px,94vw)">
      <p>恢复时将一并还原子页面、历史和附件。原父页面仍在回收站时，恢复至根目录。</p>
      <el-skeleton v-if="binLoading" :rows="3" />
      <el-alert v-else-if="binFailed" type="error">读取失败 <el-button link @click="showBin">重试</el-button></el-alert>
      <el-empty v-else-if="!bin.length" description="回收站为空" />
      <div class="bin-row" v-for="entry in bin" :key="entry.id">
        <div>{{ entry.title }} · {{ entry.total }} 页 <small>{{formatTime(entry.deletedAt)}}</small></div>
        <el-button :disabled="recovering" @click="recover(entry.id)">恢复</el-button>
      </div>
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
import { ref, computed, onMounted, nextTick, onBeforeUnmount } from "vue"
import request from '@/api/request'
import {watch} from 'vue'
import WikiTransfer from './WikiTransfer.vue'
import {exportPage,stripTokens,type Format} from '@/utils/wikiFiles'
import {useUserStore} from '@/store/user'
import {useStorage} from '@vueuse/core'
import {Star} from '@element-plus/icons-vue'
import WikiWriter from "./WikiWriter.vue"
import WikiContent from "./WikiContent.vue"
import { useRoute, onBeforeRouteLeave, onBeforeRouteUpdate } from "vue-router"
import { ElMessage, ElMessageBox } from "element-plus"
import {
  Search,
  Plus,
  Fold, Expand, Close,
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
const currentPage = ref<(WikiPageVO & {subscribed?:boolean}) | null>(null)
const watching=ref(false),binVisible=ref(false),binLoading=ref(false),binFailed=ref(false),recovering=ref(false)
const bin=ref<{id:number;title:string;total:number;deletedAt:string}[]>([])
async function toggleWatch(){
  const page=currentPage.value
  if(!page || watching.value)return
  const enabled=!page.subscribed
  watching.value=true
  try{
    await request.put('/wiki/pages/'+page.id+'/subscription',null,{params:{enabled}})
    if(currentPage.value?.id===page.id)currentPage.value.subscribed=enabled
    ElMessage.success(enabled?'他人更新时将收到站内通知':'已取消订阅')
  }finally{watching.value=false}
}
async function showBin(){
  binVisible.value=true
  binLoading.value=true
  binFailed.value=false
  bin.value=[]
  try{bin.value=(await request.get('/wiki/trash',{params:{projectId}})).data}
  catch{binFailed.value=true}
  finally{binLoading.value=false}
}
async function recover(id:number){
  if(recovering.value)return
  recovering.value=true
  try{
    await request.post('/wiki/pages/'+id+'/recover')
    bin.value=bin.value.filter(item=>item.id!==id)
    await loadTree()
    ElMessage.success('已恢复到项目目录')
  }finally{recovering.value=false}
}
watch(()=>route.query.page,id=>{if(Number(id)>0)openPage(Number(id))})
const attachments = ref<WikiAttachmentVO[]>([])
const editing = ref(false)
const saving = ref(false)
const imageBusy=ref(false)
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
const transfer=ref<InstanceType<typeof WikiTransfer>>()
const exporting=ref('')
const onlyStars=ref(false)
const fontSize=ref(16)
const narrow=ref(false)
const account=useUserStore()
const starData=useStorage<Record<string,number[]>>('mimo:wiki:stars',{})
const starKey=computed(()=>String(account.userInfo?.id)+':'+projectId)
const stars=computed({
  get:()=>starData.value[starKey.value] || [],
  set:(ids:number[])=>{starData.value[starKey.value]=ids},
})
const favorites=computed(()=>flatTree.value.filter(node=>stars.value.includes(node.id)))
function toggleStar(id:number){
  stars.value=stars.value.includes(id)?stars.value.filter(item=>item!==id):[...stars.value,id]
}
async function copyLink(id:number){
  const url=new URL(location.href)
  url.searchParams.set('page',String(id))
  try{
    await navigator.clipboard.writeText(url.href)
    ElMessage.success('链接已复制，仅项目成员可访问')
  }catch{
    await ElMessageBox.prompt('请手动复制此项目内链接','文档链接',{inputValue:url.href,showCancelButton:false}).catch(()=>{})
  }
}
async function exportCurrent(format:Format|'batch'){
  if(format==='batch')return transfer.value?.open('out')
  if(!currentPage.value || exporting.value)return
  exporting.value=format
  try{await exportPage(currentPage.value,format)}
  catch(error:any){if(!error?.mimoHandled)ElMessage.error('导出失败，请检查图片和文档内容后重试')}
  finally{exporting.value=''}
}
const recent = computed(()=>[...flatTree.value].sort((a,b)=>(b.updatedAt || "").localeCompare(a.updatedAt || "")).slice(0,8))
async function applyTemplate(body:string) {
  if (createForm.value.content === body) return
  if (createForm.value.content.trim() && !await ElMessageBox.confirm("切换模板将替换当前正文，继续吗？","切换模板").then(()=>true,()=>false)) return
  createForm.value.content = body
}
const workspace = ref<HTMLElement>()
const reader = ref<HTMLElement>()
const outline = ref<{title:string;depth:number}[]>([])
const sectionIndex = ref(-1)
const progress = ref(0)
let headings: HTMLElement[] = []

function updatePosition() {
  const container = reader.value
  if (!container || editing.value || !currentPage.value) return
  const distance = container.scrollHeight - container.clientHeight
  const y = container.scrollTop
  progress.value = distance <= 1 ? 100 : Math.min(100, Math.max(0, Math.round(y * 100 / distance)))
  const top = container.getBoundingClientRect().top + 24
  let active = -1
  for (const [index, heading] of headings.entries()) {
    if (heading.getBoundingClientRect().top > top) break
    active = index
  }
  sectionIndex.value = active
}

function goSection(index: number) {
  const container = reader.value
  if (!container) return
  const heading = headings[index]
  container.scrollTop = heading
    ? container.scrollTop + heading.getBoundingClientRect().top - container.getBoundingClientRect().top - 12
    : 0
  updatePosition()
  if (heading) {
    heading.tabIndex = -1
    heading.focus({preventScroll:true})
    sectionIndex.value = index
  }
}

// 直接读取渲染后的标题，避免把代码块里的 Markdown 当成章节。
watch([reader, currentPage, editing, () => currentPage.value?.content], (_, __, cleanup) => {
  const container = reader.value
  const article = container?.querySelector<HTMLElement>('.reading-body')
  headings = []
  outline.value = []
  sectionIndex.value = -1
  progress.value = 0
  if (!article || !container || editing.value) return
  headings = Array.from(article.querySelectorAll<HTMLElement>('h1,h2,h3,h4,h5,h6'))
  outline.value = headings.map(h => ({title:h.textContent?.trim() || '未命名章节', depth:Number(h.tagName[1])}))
  const observer = new ResizeObserver(updatePosition)
  observer.observe(container)
  observer.observe(article)
  cleanup(() => observer.disconnect())
  updatePosition()
}, {flush:'post'})
const tabStrip = ref<HTMLElement>()
const directoryWidth = ref(244)
const collapsed = ref(false)
const tabs = ref<{id:number;title:string}[]>([])
const readError = ref(0)
const positions = new Map<number,number>()
const drafts = ref<Record<number,{version:number;original:string;title:string;form:typeof editForm.value}>>({})
const staleDraft = computed(()=>!!currentPage.value && editing.value &&
  drafts.value[currentPage.value.id]?.version !== currentPage.value.version)
let readSequence = 0
let origin = 0
function beginResize(e:PointerEvent) {
  if (e.button !== 0) return
  origin = (e.currentTarget as HTMLElement).getBoundingClientRect().left - e.clientX
  ;(e.currentTarget as HTMLElement).setPointerCapture(e.pointerId)
}
function resizeBy(delta:number) {
  directoryWidth.value = Math.max(200,Math.min(460,directoryWidth.value+delta))
}
function resizeDirectory(e:PointerEvent) {
  if (!(e.currentTarget as HTMLElement).hasPointerCapture(e.pointerId) || !workspace.value) return
  const box = workspace.value.getBoundingClientRect()
  directoryWidth.value = Math.round(Math.max(200,Math.min(460,box.width*.48,e.clientX+origin-box.left)))
}
function dirty(id:number) {
  const d = drafts.value[id]
  return !!d && (d.form.content!==d.original || d.form.title!==d.title || !!d.form.changeSummary)
}
function hasDrafts() {return tabs.value.some(tab=>dirty(tab.id))}
function confirmDiscard(message:string) {
  return ElMessageBox.confirm(message,"有未保存的修改",{confirmButtonText:"放弃修改",cancelButtonText:"继续保留",type:"warning"}).then(()=>true,()=>false)
}
function guardLeave() {return !hasDrafts() || confirmDiscard("离开知识库将丢失未保存的草稿。")}
onBeforeRouteLeave(guardLeave)
onBeforeRouteUpdate((to,from)=>to.path===from.path || guardLeave())
function preventLoss(e:BeforeUnloadEvent) {
  if (hasDrafts()) {e.preventDefault(); e.returnValue=true}
}
onMounted(()=>window.addEventListener("beforeunload",preventLoss))
onBeforeUnmount(()=>window.removeEventListener("beforeunload",preventLoss))
function rememberPosition() {
  if (currentPage.value && reader.value && !editing.value) positions.set(currentPage.value.id,reader.value.scrollTop)
}
function goHome(){
  rememberPosition()
  readSequence++
  readError.value=0
  editing.value=false
  currentPage.value = null
  attachments.value = []
  clearSearch()
  if (reader.value) reader.value.scrollTop=0
  if (tabStrip.value) tabStrip.value.scrollLeft=0
}
function forget(id:number) {
  delete drafts.value[id]
  positions.delete(id)
  tabs.value=tabs.value.filter(tab=>tab.id!==id)
}
async function closeTab(id:number) {
  if (dirty(id) && !await confirmDiscard("关闭此标签将丢失这篇文档的修改。")) return
  const index=tabs.value.findIndex(tab=>tab.id===id)
  const active=currentPage.value?.id===id
  if (active) goHome()
  else readSequence++
  forget(id)
  const next=tabs.value[index] || tabs.value[index-1]
  if (active && next) await openPage(next.id)
}
async function closeGroup(command:string) {
  const ids=tabs.value.filter(tab=>command==="all" || tab.id!==currentPage.value?.id).map(tab=>tab.id)
  if (ids.some(dirty) && !await confirmDiscard("关闭这些标签将丢失其中未保存的草稿。")) return
  if (command==="all") goHome()
  else readSequence++
  ids.forEach(forget)
}
const cleanLinks = stripTokens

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
  readError.value=0
  let page:WikiPageVO
  try {page = (await getWikiPage(id)).data}
  catch {
    if (seq===readSequence) readError.value=id
    return
  }
  if (seq !== readSequence) return
  rememberPosition()
  currentPage.value = page
  const tab=tabs.value.find(item=>item.id===id)
  if (tab) tab.title=page.title
  else tabs.value.push({id,title:page.title})
  if (drafts.value[id]?.version!==page.version && !dirty(id)) delete drafts.value[id]
  const draft=drafts.value[id]
  editing.value=!!draft
  if (draft) editForm.value=draft.form
  attachments.value = []
  await nextTick()
  if (seq!==readSequence) return
  if (reader.value) reader.value.scrollTop=draft ? 0 : positions.get(id) || 0
  tabStrip.value?.querySelector('[data-page="'+id+'"]')?.scrollIntoView({block:"nearest",inline:"nearest"})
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
  rememberPosition()
  editForm.value = {
    title: currentPage.value.title,
    content: cleanLinks(currentPage.value.content ?? ""),
    changeSummary: "",
  }
  drafts.value[currentPage.value.id]={version:currentPage.value.version,original:editForm.value.content,title:editForm.value.title,form:editForm.value}
  editing.value = true
}

async function saveEdit() {
  if (!currentPage.value) return
  if (saving.value || staleDraft.value) return
  if (!editForm.value.title.trim()) {
    ElMessage.warning("标题不能为空")
    return
  }
  readSequence++
  saving.value = true
  try {
    const page = (await updateWikiPage(currentPage.value.id, {
      title: editForm.value.title.trim(),
      content: cleanLinks(editForm.value.content),
      changeSummary: editForm.value.changeSummary || undefined,
    })).data
    delete drafts.value[page.id]
    ElMessage.success("已保存")
    editing.value = false
    await loadTree()
    await openPage(page.id)
  } finally {
    saving.value = false
  }
}

async function cancelEdit() {
  const id=currentPage.value?.id
  if (!id || (dirty(id) && !await confirmDiscard("取消编辑会丢失本次修改。"))) return
  delete drafts.value[id]
  editing.value = false
  await nextTick()
  if (reader.value) reader.value.scrollTop=positions.get(id) || 0
}

async function handleDeletePage(id = currentPage.value?.id) {
  if (!id) return
  if (!await ElMessageBox.confirm("此页面和子页面将移入项目回收站，保留历史版本与附件。继续吗？", "删除页面", {
    type: "warning",
    confirmButtonText: "删除",
    cancelButtonText: "取消",
  }).then(()=>true,()=>false)) return
  const removed = new Set<number>()
  function collect(node:WikiTreeVO) {
    removed.add(node.id)
    node.children?.forEach(collect)
  }
  const target=flatTree.value.find(node=>node.id===id)
  if (target) collect(target)
  else removed.add(id)
  if ([...removed].some(dirty) && !await confirmDiscard("要删除的页面中有未保存的草稿，继续删除吗？")) return
  await deleteWikiPage(id)
  ElMessage.success("已移入项目回收站")
  readSequence++
  if (currentPage.value && removed.has(currentPage.value.id)) goHome()
  removed.forEach(forget)
  await loadTree()
}

function handleTreeCommand(cmd: string, node: WikiTreeVO) {
  if (cmd === "star") toggleStar(node.id)
  if (cmd === "import") transfer.value?.open("in",node.id)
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
  if (!editing.value || currentPage.value?.id !== pageId || !(e.target as HTMLTextAreaElement).isConnected) return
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

/* 文档工作区 */
.reading {flex:1;min-width:0;display:flex;flex-direction:column}
.divider {position:relative;width:6px;cursor:col-resize;touch-action:none;flex-shrink:0}
.divider::after {content:"";position:absolute;inset:46% 1px;border-radius:6px;background:var(--el-border-color)}
.divider:hover::after,.divider:focus-visible::after {background:var(--el-color-primary)}
.doc-nav,.doc-tabs,.doc-tabs>div,.doc-nav button {display:flex;align-items:center}
.doc-nav {border-bottom:1px solid var(--el-border-color-light);background:var(--el-fill-color-lighter);min-height:46px;flex-shrink:0}
.doc-tabs {flex:1;overflow-x:auto;scrollbar-width:thin;min-width:0}
.doc-nav button {font:inherit;font-size:13px;cursor:pointer;color:var(--el-text-color-regular);background:none;border:0;padding:0 12px;min-height:42px;white-space:nowrap;gap:6px}
.doc-tabs>div {border-left:1px solid var(--el-border-color-light);flex-shrink:0}
.doc-tabs>div.active,.doc-tabs>button[aria-current] {background:var(--el-bg-color);box-shadow:inset 0 -3px var(--el-color-primary)}
.doc-tabs button[aria-current],.doc-nav button:hover {color:var(--el-color-primary);font-weight:600}
.doc-tabs>div button:first-child {display:block;max-width:174px;text-overflow:ellipsis;overflow:hidden;padding-right:4px}
.doc-tabs .close-tab {padding:0 9px}
.doc-tabs button>i:not(.el-icon) {display:inline-block;background:#e18132;width:7px;height:7px;border-radius:50%;margin-right:6px}
.doc-nav .toggle-dir {color:var(--el-color-primary);font-weight:600}
.doc-nav .tab-menu {padding-inline:14px}
 .library-tools {display:flex;align-items:center;gap:3px;padding:4px 6px 8px;border-bottom:1px solid var(--el-border-color-lighter)}
.library-tools button,.star-link {display:flex;align-items:center;justify-content:center;gap:3px;flex:1;white-space:nowrap;font-size:12px;background:none;color:var(--el-text-color-regular);border:none;border-radius:6px;cursor:pointer;padding:8px 2px}
.library-tools button:hover,.library-tools button[aria-pressed=true],.star-link:hover {color:var(--el-color-primary);background:var(--el-color-primary-light-9)}
.star-link {width:100%;justify-content:flex-start;white-space:normal;overflow-wrap:anywhere;padding:10px;font-size:14px}
.reading-body {margin:auto}
.wiki__page-actions :deep(.el-button) {margin-left:0}
.wiki__page-head .wiki__page-actions {justify-content:flex-start}
@media(max-width:740px){.wiki .wiki__sidebar {max-height:312px}}
.bin-row {display:flex;justify-content:space-between;align-items:center;gap:8px;overflow-wrap:anywhere;padding:14px 0;border-bottom:1px solid var(--el-border-color)}
.bin-row small {display:block;color:var(--el-text-color-secondary)}
/* 左栏 */
.wiki__sidebar {
  width:min(48%,var(--directory-width));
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
 .divider {display:none}
 .wiki__content {padding:18px 14px}
 .reading {min-height:460px}
 .wiki__tree-more {opacity:1}
}

.reading-tools { position:relative; display:flex; gap:12px; align-items:center; padding:8px 14px; flex:none; font-size:12px; color:var(--text-regular) }
.reading-tools select { min-width:0; max-width:65%; flex:1; border:0; color:var(--text-primary); background:var(--bg-card); font:inherit; cursor:pointer; text-overflow:ellipsis }
.read-position { margin-left:auto; font-variant-numeric:tabular-nums }
.reading-tools button { padding:4px 0; border:none; background:none; color:var(--el-color-primary); cursor:pointer; font:inherit; white-space:nowrap }
.read-track { position:absolute; bottom:0; left:0; right:0; height:2px; background:var(--bg-subtle) }
.read-track i { display:block; height:100%; background:var(--el-color-primary) }
.wiki__page-head { flex-direction:column; gap:14px }
.wiki__page-title { font-size:24px; line-height:1.35; margin-bottom:8px }
.wiki__page-actions { padding:8px; background:var(--bg-subtle); border-radius:10px; gap:6px; width:100% }
.reading-body :deep(:is(h1,h2,h3,h4,h5,h6)) { margin:1.5em 0 .5em; line-height:1.4; color:var(--text-primary) }
.reading-body :deep(h1) { font-size:1.42em }
.reading-body :deep(h2) { font-size:1.25em }
.reading-body :deep(:first-child) { margin-top:0 }
.reading-body :deep(p) { margin:0 0 1em }
.reading-body :deep(th) { background:var(--bg-subtle) }
.reading-body :deep(table) { display:block; max-width:100%; overflow:auto }
@media(max-width:740px) {
  .reading:has(.reading-tools) { height:75dvh; min-height:380px }
  .reading-tools { gap:8px; padding-inline:10px }
}
</style>
