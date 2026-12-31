<template>
  <Teleport to="body">
    <Transition name="cmd-fade">
      <div v-if="visible" class="cmd-palette" @click.self="close">
        <div class="cmd-palette__panel" role="dialog" aria-label="全局搜索" @keydown.esc.stop="close" @click.stop>
          <div class="cmd-palette__input-wrap">
            <el-icon class="cmd-palette__search-icon"><Search /></el-icon>
            <input
              ref="inputRef"
              v-model="query"
              class="cmd-palette__input"
              aria-label="全局搜索" :placeholder="choosing ? '选择工作项所属项目' : '搜索项目、任务、文档、成员或操作'"
              @keydown.down.prevent="moveSelection(1)"
              @keydown.up.prevent="moveSelection(-1)"
              @keydown.enter="!$event.isComposing && executeSelected()"
              @keydown.esc.stop="close"
            />
            <kbd class="cmd-palette__kbd">ESC</kbd>
          </div>

          <div class="cmd-scopes">
            <button v-if="choosing" @click="reset">← 返回操作</button>
            <template v-else>
              <button v-for="name in scopes" :key="name" :aria-pressed="scope === name"
                @click="scope = name; inputRef?.focus()">{{ name }}</button>
            </template>
          </div>
          <div v-if="failures.length" class="cmd-warning" role="alert">{{ failures.join('、') }}加载不完整
            <el-button link type="primary" @click="retry">重试</el-button>
          </div>
          <div v-if="!filteredItems.length" class="cmd-palette__hint">
            {{ busy ? '正在查找…' : choosing && !projects.length ? '暂无可用项目，请先创建项目' : !query.trim() ? '输入关键词开始搜索' : '未找到匹配结果' }}
          </div>
          <div v-else ref="results" class="cmd-palette__results">
            <template v-for="group in groupedResults" :key="group.label">
              <div class="cmd-palette__group-label">{{ group.label }}</div>
              <button
                v-for="item in group.items"
                :key="item.id"
                :class="['cmd-palette__item', { 'is-active': (item.globalIndex ?? 0) === selectedIndex }]"
                @click="execute(item)"
                @mouseenter="selectedIndex = item.globalIndex ?? 0"
              >
                <div class="cmd-palette__item-icon" :style="item.iconStyle">
                  <el-icon v-if="item.icon"><component :is="item.icon" /></el-icon>
                  <span v-else-if="item.emoji">{{ item.emoji }}</span>
                </div>
                <div class="cmd-palette__item-body">
                  <div class="cmd-palette__item-title">{{ item.title }}</div>
                  <div v-if="item.subtitle" class="cmd-palette__item-sub">{{ item.subtitle }}</div>
                </div>
                <kbd v-if="item.shortcut" class="cmd-palette__item-kbd">{{ item.shortcut }}</kbd>
              </button>
            </template>
          </div>

          <div class="cmd-palette__footer">
            <span><kbd>↑↓</kbd> 选择</span>
            <span><kbd>Enter</kbd> 确认</span>
            <span role="status">{{ busy ? "搜索中…" : filteredItems.length + " 项" }}</span>
          </div>
        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<script setup lang="ts">
import { ref, computed, watch, nextTick, onUnmounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { queryIssues } from '@/api/issue'
import { getMyProjects } from '@/api/project'
import { getMyTeams, getMembers } from '@/api/team'
import { getWikiTree, type WikiTreeVO } from '@/api/wiki'
import request from '@/api/request'
import { TYPE_LABEL, PRIORITY_LABEL } from '@/utils/constants'
import type { IssueType, IssuePriority } from '@/types'
import {
  Search, HomeFilled, Folder, UserFilled, Setting, Plus, Grid, Document, Calendar,
} from '@element-plus/icons-vue'
import { useCommandPalette } from '@/composables/useCommandPalette'

export interface CommandItem {
  id: string
  group: string
  title: string
  subtitle?: string
  icon?: any
  emoji?: string
  iconStyle?: Record<string, string>
  shortcut?: string
  action: () => void
  globalIndex?: number
}

const { visible, close: paletteClose } = useCommandPalette()

const router = useRouter()
const route = useRoute()

const query = ref('')
const scopes = ['全部','项目','任务','文档','成员','操作']
const scope = ref('全部')
const choosing = ref(false)
const results = ref<HTMLElement>()
const directory = ref<CommandItem[]>([])
const failures = ref<string[]>([])
const pending = ref(0)
const searching = ref(false)
const busy = computed(() => pending.value > 0 || searching.value)
let session = 0
let sequence = 0
const started = new Set<string>()
const selectedIndex = ref(0)
const inputRef = ref<HTMLInputElement>()
const issueResults = ref<any[]>([])
const projects = ref<any[]>([])

let searchTimer: ReturnType<typeof setTimeout> | null = null

function close() {
  paletteClose()
  query.value = ''
  issueResults.value = []
  selectedIndex.value = 0
}

function nav(path: string) {
  close()
  router.push(path)
}

const staticItems = computed<CommandItem[]>(() => {
  const pid = route.path.startsWith('/projects/') ? Number(route.params.id) : null
  const items: CommandItem[] = [
    { id: 'nav-home', group: '导航', title: '工作台', icon: HomeFilled, iconStyle: { background: 'rgba(99,102,241,0.15)', color: 'var(--color-primary)' }, action: () => nav('/') },
    { id: 'nav-projects', group: '导航', title: '项目列表', icon: Folder, iconStyle: { background: 'rgba(16,185,129,0.15)', color: 'var(--color-success)' }, action: () => nav('/projects') },
    { id: 'nav-teams', group: '导航', title: '团队管理', icon: UserFilled, iconStyle: { background: 'rgba(245,158,11,0.15)', color: 'var(--color-warning)' }, action: () => nav('/teams') },
    { id: 'nav-profile', group: '导航', title: '个人设置', icon: Setting, iconStyle: { background: 'rgba(148,163,184,0.2)', color: 'var(--text-secondary)' }, action: () => nav('/profile') },
    { id: 'nav-calendar', group: '导航', title: '日历', icon: Calendar, iconStyle: { background: 'rgba(64,158,255,0.15)', color: '#409EFF' }, action: () => nav('/calendar') },
    { id:'act-issue', group:'快捷操作', title:'新建工作项', subtitle:pid?'在当前项目创建':'选择项目后创建', icon:Plus,
      action:()=>{ if(pid) return nav('/projects/'+pid+'/board?create=1')
        choosing.value=true; query.value=''; selectedIndex.value=0; inputRef.value?.focus() } },
    { id:'act-approval', group:'快捷操作', title:'审批管理', subtitle:'查看审批与申请', icon:Document, action:()=>nav('/admin/approvals') },
    { id:'act-mine', group:'快捷操作', title:'我的申请', icon:Document, action:()=>nav('/my-requests') },
    { id:'nav-knowledge', group:'导航', title:'总知识库', icon:Document, action:()=>nav('/knowledge') },
    { id: 'act-create-team', group: '快捷操作', title: '创建团队', icon: Plus, iconStyle: { background: 'rgba(139,92,246,0.15)', color: 'var(--color-accent)' }, action: () => nav('/teams?action=create') },
  ]
  if (pid) {
    items.push(
      { id: 'act-board', group: '当前项目', title: '打开看板', icon: Grid, iconStyle: { background: 'rgba(99,102,241,0.15)', color: 'var(--color-primary)' }, action: () => nav(`/projects/${pid}/board`) },
      { id: 'act-reports', group: '当前项目', title: '打开报告', icon: Document, iconStyle: { background: 'rgba(6,182,212,0.15)', color: '#06b6d4' }, action: () => nav(`/projects/${pid}/reports`) },
    )
  }
  projects.value.forEach(p => {
    items.push({
      id: `proj-${p.id}`,
      group: '项目',
      title: p.name,
      subtitle: p.key,
      emoji: p.name.charAt(0).toUpperCase(),
      iconStyle: { background: 'rgba(99,102,241,0.12)', color: 'var(--color-primary)' },
      action: () => nav('/projects/'+p.id+'/board'+(choosing.value?'?create=1':'')),
    })
  })
  return items
})

const issueItems = computed<CommandItem[]>(() =>
  issueResults.value.map(issue => ({
    id: `issue-${issue.id}`,
    group: '任务',
    title: `${issue.issueKey} · ${issue.title}`,
    subtitle: [TYPE_LABEL[issue.type as IssueType], issue.assigneeName, PRIORITY_LABEL[issue.priority as IssuePriority]].filter(Boolean).join(' · '),
    icon: Document,
    iconStyle: {
      background: issue.type === 'BUG' ? 'rgba(239,68,68,0.12)' : issue.type === 'STORY' ? 'rgba(16,185,129,0.12)' : 'rgba(99,102,241,0.12)',
    },
    action: () => nav('/issues/'+issue.id),
  }))
)

const filteredItems = computed(() => {
  const term = query.value.trim().toLowerCase()
  const kind = choosing.value ? '项目' : scope.value
  const local = [...staticItems.value, ...directory.value].filter(item =>
    (!term || [item.title,item.subtitle].some(t => t?.toLowerCase().includes(term))) &&
    (kind === '全部' || item.group === kind || (kind === '操作' && ['导航','快捷操作','当前项目'].includes(item.group))))
  const order = kind === '操作' ? ['快捷操作','当前项目','导航'] : ['导航','快捷操作','当前项目','项目','任务','文档','成员']
  const items = [...local,...(kind === '任务' || kind === '全部' ? issueItems.value : [])]
  return items.sort((a,b)=>order.indexOf(a.group)-order.indexOf(b.group))
    .map((item,globalIndex)=>({...item,globalIndex}))
})
const groupedResults = computed(() => {
  const groups = new Map<string,CommandItem[]>()
  for(const item of filteredItems.value) {
    if(!groups.has(item.group)) groups.set(item.group,[])
    groups.get(item.group)!.push(item)
  }
  return Array.from(groups,([label,items])=>({label,items}))
})

function fail(name:string) {
  if(!failures.value.includes(name)) failures.value.push(name)
}
async function loadProjects(ticket:number) {
  pending.value++
  try {
    const response = await getMyProjects()
    if(ticket === session) projects.value = response.data || []
  } catch { if(ticket === session) fail('项目') }
  finally { if(ticket === session) pending.value-- }
}
let projectLoad:Promise<void>
async function indexGroup(kind:string,ticket:number) {
  if(started.has(kind)) return
  started.add(kind)
  pending.value++
  try {
    if(kind === '个人文档') {
      const res = await request.get('/knowledge',{params:{trash:false}})
      if(ticket !== session) return
      for(const n of res.data) directory.value.push({id:'note-'+n.id,group:'文档',icon:Document,
        title:n.title,subtitle:'总知识库 · '+n.authorName,action:()=>nav('/knowledge?note='+n.id)})
      return
    }
    const members = kind === '成员'
    if(!members) await projectLoad
    const sources = members ? (await getMyTeams()).data : projects.value
    if(ticket !== session) return
    const queue = [...sources]
    // Index once per opening, with at most two in-flight reads per category.
    async function append(source: {id:number;name:string}) {
        if(members) {
          const res = await getMembers(source.id)
          if(ticket !== session) return
          for(const m of res.data) directory.value.push({id:'member-'+source.id+'-'+m.userId,group:'成员',
            title:m.username,subtitle:source.name+' · '+(m.email || ''),icon:UserFilled,
            action:()=>nav('/teams/'+source.id+'?member='+encodeURIComponent(m.username))})
        } else {
          const res = await getWikiTree(source.id)
          if(ticket !== session) return
          const nodes:WikiTreeVO[] = [...res.data]
          while(nodes.length) {
            const w = nodes.pop()!
            nodes.push(...(w.children || []))
            directory.value.push({id:'wiki-'+w.id,group:'文档',title:w.title,subtitle:source.name+' · '+(w.authorName || ''),
              icon:Document,action:()=>nav('/projects/'+source.id+'/wiki?page='+w.id)})
          }
        }
    }
    async function worker() {
      while(ticket === session && queue.length) {
        try { await append(queue.shift()!) }
        catch { if(ticket === session) fail(kind) }
      }
    }
    await Promise.all([worker(),worker()])
  } catch { if(ticket === session) fail(kind) }
  finally { if(ticket === session) pending.value-- }
}
function schedule() {
  const seq = ++sequence
  if(searchTimer) clearTimeout(searchTimer)
  issueResults.value = []
  searching.value = false
  selectedIndex.value = 0
  if(results.value) results.value.scrollTop = 0
  failures.value = failures.value.filter(name=>name !== '任务')
  const term = query.value.trim()
  if(!visible.value || choosing.value || !term) return
  searching.value = true
  searchTimer = setTimeout(async ()=>{
    if(['全部','文档'].includes(scope.value)) {
      void indexGroup('个人文档',session)
      void indexGroup('项目文档',session)
    }
    if(['全部','成员'].includes(scope.value)) void indexGroup('成员',session)
    try {
      if(['全部','任务'].includes(scope.value)) {
        const res = await queryIssues({keyword:term,page:1,size:15})
        if(seq === sequence) issueResults.value = res.data || []
      }
    } catch { if(seq === sequence) fail('任务') }
    finally { if(seq === sequence) searching.value = false }
  },260)
}
function invalidate() {
  session++; sequence++
  if(searchTimer) clearTimeout(searchTimer)
  started.clear()
  projects.value=[]; directory.value=[]; failures.value=[]; pending.value=0
}
function retry() {
  invalidate()
  projectLoad = loadProjects(session)
  schedule()
}
function reset() {
  scope.value='全部'; query.value=''; choosing.value=false; selectedIndex.value=0
  nextTick(()=>inputRef.value?.focus())
}
watch([query,scope,choosing],schedule)
watch(visible, open=>{
  invalidate()
  reset()
  if(open) projectLoad = loadProjects(session)
})
onUnmounted(invalidate)
watch(selectedIndex,async()=>{
  await nextTick()
  results.value?.querySelector('.is-active')?.scrollIntoView({block:'nearest'})
})

function moveSelection(delta: number) {
  const len = filteredItems.value.length
  if (!len) return
  selectedIndex.value = (selectedIndex.value + delta + len) % len
}

function execute(item: CommandItem) {
  item.action()
}

function executeSelected() {
  const item = filteredItems.value[selectedIndex.value]
  if (item) execute(item)
}
</script>

<style scoped lang="scss">
.cmd-scopes,.cmd-warning { display:flex; align-items:center; gap:4px; padding:10px 12px; flex-wrap:wrap; }
.cmd-warning { font-size:13px; color:var(--el-color-danger); }
.cmd-scopes button { color:var(--text-secondary); background:none; font:inherit; font-size:13px; border:none; border-radius:8px; padding:6px 8px; cursor:pointer; }
.cmd-scopes button[aria-pressed=true] { color:white; background:var(--color-primary); }
.cmd-palette {
  position: fixed;
  inset: 0;
  z-index: 9999;
  display: flex;
  align-items: flex-start;
  justify-content: center;
  padding-top: 12vh;
  background: rgba(15, 23, 42, 0.5);
  backdrop-filter: blur(6px);

  &__panel {
    width: 600px;
    max-height: 82dvh;
    display:flex;
    flex-direction:column;
    max-width: calc(100vw - 32px);
    background: var(--bg-card);
    border: 1px solid var(--border-color);
    border-radius: var(--border-radius-xl);
    box-shadow: var(--shadow-dialog);
    overflow: hidden;
  }

  &__input-wrap {
    display: flex;
    align-items: center;
    gap: 10px;
    padding: 16px 18px;
    border-bottom: 1px solid var(--border-color-light);
  }

  &__search-icon {
    color: var(--text-secondary);
    font-size: 18px;
    flex-shrink: 0;
  }

  &__input {
    flex: 1;
    border: none;
    outline: none;
    background: transparent;
    font-size: 15px;
    color: var(--text-primary);
    font-family: var(--font-family);

    &::placeholder { color: var(--text-placeholder); }
  }

  &__kbd {
    font-size: 12px;
    padding: 2px 6px;
    border-radius: 5px;
    background: var(--bg-page);
    border: 1px solid var(--border-color);
    color: var(--text-secondary);
    font-family: inherit;
  }

  &__hint {
    padding: 32px 18px;
    text-align: center;
    color: var(--text-secondary);
    font-size: 13px;
  }

  &__results {
    max-height: min(420px, 52dvh);
    overflow-y: auto;
    padding: 8px;
  }

  &__group-label {
    padding: 8px 10px 4px;
    font-size: 12px;
    font-weight: 700;
    color: var(--text-placeholder);
    text-transform: uppercase;
    letter-spacing: 0.5px;
  }

  &__item {
    display: flex;
    align-items: center;
    gap: 12px;
    width: 100%;
    padding: 10px 12px;
    border: none;
    border-radius: var(--border-radius-md);
    background: transparent;
    cursor: pointer;
    text-align: left;
    transition: background var(--transition-fast);

    &:hover, &.is-active {
      background: var(--bg-hover);
    }
  }

  &__item-icon {
    width: 32px;
    height: 32px;
    border-radius: 8px;
    display: flex;
    align-items: center;
    justify-content: center;
    font-size: 14px;
    flex-shrink: 0;
  }

  &__item-body { flex: 1; min-width: 0; }

  &__item-title {
    font-size: 14px;
    font-weight: 600;
    color: var(--text-primary);
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__item-sub {
    font-size: 12px;
    color: var(--text-secondary);
    margin-top: 2px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  &__item-kbd {
    font-size: 12px;
    padding: 2px 5px;
    border-radius: 4px;
    background: var(--bg-page);
    border: 1px solid var(--border-color);
    color: var(--text-placeholder);
  }

  &__footer {
    display: flex;
    gap: 16px;
    padding: 10px 18px;
    border-top: 1px solid var(--border-color-light);
    font-size: 12px;
    color: var(--text-placeholder);

    kbd {
      padding: 1px 4px;
      border-radius: 3px;
      background: var(--bg-page);
      border: 1px solid var(--border-color);
      margin-right: 4px;
    }
  }
}

.cmd-fade-enter-active,
.cmd-fade-leave-active {
  transition: opacity 0.15s ease;
  .cmd-palette__panel {
    transition: transform 0.15s ease, opacity 0.15s ease;
  }
}
.cmd-fade-enter-from,
.cmd-fade-leave-to {
  opacity: 0;
  .cmd-palette__panel {
    transform: scale(0.96) translateY(-8px);
    opacity: 0;
  }
}
</style>
