import { ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { approveRequest, rejectRequest, retryExecution } from '@/api/approval'
import { wasReported } from '@/api/request'

interface RequestRow {
  id: number
  title: string
  requesterUsername?: string
  teamName?: string
  projectName?: string
  targetType: string
  dataJson?: string
}

export function approvalImpact(row: RequestRow) {
  let data
  try { data = JSON.parse(row.dataJson || '{}') } catch { data = null }
  switch (row.targetType) {
    case 'PROJECT_DELETE':
      return Number.isSafeInteger(data?.projectId) && data.projectId > 0
        ? `高风险 · 删除项目 #${data.projectId}${row.projectName ? "「"+row.projectName+"」" : ""}，关联工作项和迭代将移入回收站`
        : '高风险 · 缺少有效项目编号，请核对申请'
    case 'PROJECT_CREATE':
      return `创建项目「${data?.name || '未填写'}」 · ${data?.key || '无编号'} · ${data?.template || 'SCRUM'}`
    case 'ISSUE_CLAIM':
      return `工作项 #${data?.issueId || '未知'} 将指派给 ${row.requesterUsername || '申请人'}`
    default:
      return '仅记录审批结论，需另行办理'
  }
}

export function useApprovalDecision(refresh: () => Promise<void>) {
  const actingId = ref<number | null>(null)
  const failures = ref<RequestRow[]>([])

  async function handleDecision(row: RequestRow, approve: boolean, retry = false) {
    if (actingId.value !== null) return
    actingId.value = row.id
    const destructive = row.targetType === 'PROJECT_DELETE'
    const context = [`申请 #${row.id}`,row.teamName,row.requesterUsername].filter(Boolean).join(' · ')
    try {
      if (approve) {
        if (retry || row.targetType !== 'ISSUE_CLAIM') {
          await ElMessageBox.confirm(`${context}\n${approvalImpact(row)}\n${row.title}`,
            retry ? '确认重新执行' : destructive ? '确认通过删除申请' : '确认通过申请', {
              confirmButtonText: destructive ? '确认删除项目' : retry ? '重新执行' : '通过',
              cancelButtonText: '取消', type: destructive ? 'warning' : 'info',
            })
        }
        const result = retry ? await retryExecution(row.id) : await approveRequest(row.id)
        failures.value = failures.value.filter(r => r.id !== row.id)
        if (result.data === 'FAILED') failures.value.push(row)
        else ElMessage.success(retry ? '已重新执行' : '已通过')
      } else {
        const result = await ElMessageBox.prompt(`${context} · ${row.title}`, '拒绝审批', {
          confirmButtonText:'确定拒绝', cancelButtonText:'取消', inputPlaceholder:'拒绝原因（可选）',
        })
        await rejectRequest(row.id, result.value?.trim() || '管理员拒绝')
        ElMessage.success('已拒绝')
      }
      await refresh()
    } catch (error: any) {
      if (error === 'cancel' || error === 'close') return
      if (!wasReported(error)) ElMessage.error(error?.message || '处理失败，请刷新后重试')
      if ([error?.response?.status, error?.response?.data?.code].includes(409)) await refresh()
    } finally {
      actingId.value = null
    }
  }
  return { actingId, failures, handleDecision }
}
